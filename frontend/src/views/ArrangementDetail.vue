<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { arrangementApi } from '../api'
import { errorMessage } from '../api/http'
import StatusTag from '../components/StatusTag.vue'
import { candidateTagType } from '../utils/status'
import { formatDate, formatDateTime, formatTimeRange, progressPercent } from '../utils/format'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const loadError = ref('')
const detail = ref(null)
const autoLoading = ref(false)
const addingId = ref(null)
const removingId = ref(null)
const availableKeyword = ref('')
const unavailableKeyword = ref('')

const availableTeachers = computed(() => {
  const keyword = availableKeyword.value.trim().toLowerCase()
  const list = detail.value?.availableTeachers || []
  if (!keyword) return list
  return list.filter((item) =>
    `${item.name || ''} ${item.dept || ''} ${item.title || ''}`.toLowerCase().includes(keyword)
  )
})

const unavailableTeachers = computed(() => {
  const keyword = unavailableKeyword.value.trim().toLowerCase()
  const list = detail.value?.unavailableTeachers || []
  if (!keyword) return list
  return list.filter((item) =>
    `${item.name || ''} ${item.dept || ''} ${item.title || ''}`.toLowerCase().includes(keyword)
  )
})

const chief = computed(() => detail.value?.assigned?.find((item) => item.isChief) || null)
const timeConflicts = computed(() =>
  (detail.value?.conflicts || []).filter((item) => item.type === 'TIME_CONFLICT')
)
const batchConflicts = computed(() =>
  (detail.value?.conflicts || []).filter((item) => item.type === 'BATCH_ROOM_CONFLICT')
)
const progressPct = computed(() =>
  detail.value?.exam?.complete
    ? progressPercent(detail.value.assignedCount, detail.value.exam.needCount)
    : 0
)
const progressColor = computed(() => {
  if (detail.value?.hasConflict) return '#c64242'
  if (detail.value?.overstaffed) return '#b77a1d'
  if (detail.value?.status === 'FULL') return '#3d8a5b'
  return '#255f9f'
})

const autoDisabledTip = computed(() => {
  if (!detail.value) return ''
  if (!detail.value.exam.complete) return '请先完善考试信息'
  if (detail.value.overstaffed) return '本场已超额安排，请先删除多余监考人员'
  if (detail.value.status === 'FULL') return '本场已排满'
  return ''
})

async function load(scrollTeachers = false) {
  loading.value = true
  loadError.value = ''
  try {
    detail.value = await arrangementApi.detail(route.params.id)
    if (scrollTeachers || route.query.focus === 'teachers') {
      await nextTick()
      setTimeout(() => {
        document.getElementById('teacher-pool')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
      }, 80)
    }
  } catch (error) {
    detail.value = null
    loadError.value = errorMessage(error, '无法加载考试场次详情')
  } finally {
    loading.value = false
  }
}

async function handleAuto() {
  if (!detail.value || autoLoading.value) return
  autoLoading.value = true
  try {
    const result = await arrangementApi.autoArrange(detail.value.exam.id)
    if (result.success) {
      const names = result.newlyAssignedTeachers?.length
        ? `：${result.newlyAssignedTeachers.join('、')}`
        : ''
      ElMessage.success(`${result.message}${names}`)
    } else {
      ElMessage.warning(result.message)
    }
    await load()
  } catch {
    // 全局拦截器已展示具体错误
  } finally {
    autoLoading.value = false
  }
}

async function handleAdd(candidate) {
  if (addingId.value !== null || !detail.value) return
  addingId.value = candidate.teacherId
  try {
    const result = await arrangementApi.addInvigilator(detail.value.exam.id, candidate.teacherId)
    ElMessage.success(result.message)
    await load()
  } catch {
    // 后端再次校验失败时，拦截器会显示具体原因
  } finally {
    addingId.value = null
  }
}

async function handleRemove(row) {
  if (removingId.value !== null) return
  const chiefTip = row.isChief && detail.value.assignedCount > 1
    ? '\n删除后，剩余教师中第一位将自动成为主考。'
    : ''
  try {
    await ElMessageBox.confirm(
      `确定删除监考教师“${row.name}”吗？${chiefTip}`,
      '删除监考人员',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        customClass: 'multiline-confirm'
      }
    )
  } catch {
    return
  }
  removingId.value = row.invigilatorId
  try {
    const result = await arrangementApi.removeInvigilator(detail.value.exam.id, row.invigilatorId)
    ElMessage.success(result.message)
    await load()
  } catch {
    // 全局拦截器已展示具体错误
  } finally {
    removingId.value = null
  }
}

function goEdit() {
  if (!detail.value) return
  router.push({
    path: '/exams',
    query: { edit: detail.value.exam.id, returnTo: `/arrangements/${detail.value.exam.id}` }
  })
}

function goBack() {
  router.push('/arrangements')
}

function blockerReasons(row) {
  return (row.reasons || []).filter(
    (reason) => !['ALREADY_ASSIGNED', 'FULL', 'OVER'].includes(reason.type)
  )
}

watch(() => route.params.id, () => load())

onMounted(() => load())
</script>

<template>
  <div class="detail-page">
    <div v-if="loading && !detail" class="content-panel">
      <el-skeleton :rows="8" animated />
    </div>

    <div v-else-if="loadError" class="content-panel result-panel">
      <el-result icon="warning" title="考试场次无法查看" :sub-title="loadError">
        <template #extra>
          <el-button type="primary" @click="goBack">返回监考安排</el-button>
        </template>
      </el-result>
    </div>

    <template v-else-if="detail">
      <div class="detail-heading">
        <div class="detail-heading-main">
          <el-button link type="primary" class="back-link" @click="goBack">
            <el-icon><ArrowLeft /></el-icon><span>返回监考安排</span>
          </el-button>
          <div class="detail-title-row">
            <h2 class="page-title">{{ detail.exam.subject || '待编辑场次' }}</h2>
            <StatusTag :status="detail.status" :label="detail.statusLabel" />
          </div>
          <p class="page-description">
            {{ detail.exam.roundName || '未关联考试批次' }}
            <template v-if="detail.exam.complete">
              · {{ formatDate(detail.exam.examDate) }} {{ formatTimeRange(detail.exam.startTime, detail.exam.endTime) }}
              · {{ detail.exam.classroomName }}
            </template>
          </p>
        </div>
        <div class="page-actions">
          <el-button @click="goEdit">
            <el-icon><Edit /></el-icon><span>编辑考试信息</span>
          </el-button>
          <el-tooltip :content="autoDisabledTip" :disabled="!autoDisabledTip" placement="bottom">
            <span>
              <el-button
                type="primary"
                :loading="autoLoading"
                :disabled="!detail.canAutoArrange"
                @click="handleAuto"
              >
                <el-icon><MagicStick /></el-icon><span>自动排考</span>
              </el-button>
            </span>
          </el-tooltip>
        </div>
      </div>

      <el-alert
        v-if="!detail.exam.complete"
        class="soft-alert"
        type="warning"
        :closable="false"
        show-icon
        title="该场次尚未完善考试信息"
        description="请先填写考试科目、日期、时间、教室和监考人数，完善后才能进行排考。"
      />

      <div class="content-panel info-panel">
        <div class="panel-header">
          <div>
            <h3 class="panel-title">考试基本信息</h3>
            <div class="panel-subtitle">考试场次信息与当前排考概况</div>
          </div>
          <StatusTag :status="detail.status" :label="detail.statusLabel" />
        </div>
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="考试科目">{{ detail.exam.subject || '—' }}</el-descriptions-item>
          <el-descriptions-item label="所属批次">{{ detail.exam.roundName || '未关联批次' }}</el-descriptions-item>
          <el-descriptions-item label="考试日期">{{ formatDate(detail.exam.examDate) }}</el-descriptions-item>
          <el-descriptions-item label="考试时间">{{ formatTimeRange(detail.exam.startTime, detail.exam.endTime) }}</el-descriptions-item>
          <el-descriptions-item label="考试教室">
            {{ detail.exam.classroomName || '—' }}
            <span v-if="detail.exam.classroomCode" class="muted">（编号 {{ detail.exam.classroomCode }}）</span>
          </el-descriptions-item>
          <el-descriptions-item label="参考班级">{{ detail.exam.className || '—' }}</el-descriptions-item>
          <el-descriptions-item label="需监考人数">{{ detail.exam.needCount ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="已安排人数">{{ detail.assignedCount }}</el-descriptions-item>
          <el-descriptions-item label="主考教师">{{ chief ? chief.name : '未确定' }}</el-descriptions-item>
        </el-descriptions>
        <div v-if="detail.exam.complete" class="progress-strip">
          <span class="progress-strip-label">监考进度</span>
          <el-progress
            class="progress-strip-bar"
            :percentage="progressPct"
            :show-text="false"
            :stroke-width="7"
            :color="progressColor"
          />
          <span class="progress-strip-value">
            <strong>{{ detail.assignedCount }}</strong> / {{ detail.exam.needCount }}
            <template v-if="detail.missingCount > 0">（还差 {{ detail.missingCount }} 人）</template>
          </span>
        </div>
      </div>

      <template v-if="detail.exam.complete">
        <el-alert
          v-if="detail.overstaffed"
          class="soft-alert"
          type="warning"
          :closable="false"
          show-icon
          title="本场已超额安排"
          description="已安排人数超过需监考人数，请删除多余的监考人员，避免超额安排。"
        />

        <div class="content-panel">
          <div class="panel-header">
            <div>
              <h3 class="panel-title">
                已安排监考人员 <span class="count">{{ detail.assigned.length }} 人</span>
              </h3>
              <div class="panel-subtitle">
                第一位安排的教师默认为主考；删除主考后，剩余教师中安排记录最靠前的一位自动递补
              </div>
            </div>
          </div>
          <el-table
            :data="detail.assigned"
            row-key="invigilatorId"
            empty-text="本场暂未安排监考人员"
            style="width: 100%"
          >
            <el-table-column type="index" label="序号" width="56" />
            <el-table-column label="姓名" width="104">
              <template #default="{ row }"><span class="cell-main">{{ row.name }}</span></template>
            </el-table-column>
            <el-table-column label="院系" min-width="135">
              <template #default="{ row }">{{ row.dept || '—' }}</template>
            </el-table-column>
            <el-table-column label="职称" width="82">
              <template #default="{ row }">{{ row.title || '—' }}</template>
            </el-table-column>
            <el-table-column label="联系电话" width="125">
              <template #default="{ row }">{{ row.phone || '—' }}</template>
            </el-table-column>
            <el-table-column label="角色" width="72">
              <template #default="{ row }">
                <el-tag :type="row.isChief ? 'warning' : 'info'" effect="plain" size="small">
                  {{ row.isChief ? '主考' : '副考' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="安排状态" min-width="260">
              <template #default="{ row }">
                <span v-if="row.status === 'NORMAL'" class="text-success">正常</span>
                <div v-else class="reason-list">
                  <div v-for="(reason, index) in row.reasons" :key="index" class="reason-line">
                    <span class="reason-label">{{ reason.label }}</span>
                    <span>{{ reason.detail }}</span>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="66" fixed="right">
              <template #default="{ row }">
                <el-button
                  link
                  type="danger"
                  :loading="removingId === row.invigilatorId"
                  :disabled="removingId !== null && removingId !== row.invigilatorId"
                  @click="handleRemove(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div id="teacher-pool" class="teacher-pool-grid">
          <div class="content-panel teacher-panel">
            <div class="panel-header pool-header">
              <div>
                <h3 class="panel-title">
                  可用教师 <span class="count">{{ detail.availableTeachers.length }} 人</span>
                </h3>
                <div class="panel-subtitle">已通过请假、时间冲突与同批次同教室重复校验</div>
              </div>
              <el-input
                v-model="availableKeyword"
                size="small"
                clearable
                placeholder="筛选姓名 / 院系"
                style="width: 150px"
              />
            </div>
            <el-table
              :data="availableTeachers"
              row-key="teacherId"
              size="small"
              max-height="370"
              :empty-text="detail.status === 'FULL' ? '本场已排满，无可用教师' : '当前没有符合条件且可添加的教师'"
            >
              <el-table-column label="教师" min-width="138">
                <template #default="{ row }">
                  <div class="cell-main">{{ row.name }}</div>
                  <div class="cell-sub">{{ row.dept || '—' }}</div>
                </template>
              </el-table-column>
              <el-table-column label="职称" width="72">
                <template #default="{ row }">{{ row.title || '—' }}</template>
              </el-table-column>
              <el-table-column label="操作" width="64" align="right">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    :loading="addingId === row.teacherId"
                    :disabled="addingId !== null && addingId !== row.teacherId"
                    @click="handleAdd(row)"
                  >
                    添加
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="content-panel teacher-panel">
            <div class="panel-header pool-header">
              <div>
                <h3 class="panel-title">
                  不可用教师及原因 <span class="count">{{ detail.unavailableTeachers.length }} 人</span>
                </h3>
                <div class="panel-subtitle">含已在本场、排满或存在冲突的教师</div>
              </div>
              <el-input
                v-model="unavailableKeyword"
                size="small"
                clearable
                placeholder="筛选姓名 / 院系"
                style="width: 150px"
              />
            </div>
            <el-table
              :data="unavailableTeachers"
              row-key="teacherId"
              size="small"
              max-height="370"
              empty-text="暂无不可用教师"
            >
              <el-table-column label="教师" min-width="98">
                <template #default="{ row }">
                  <div class="cell-main">{{ row.name }}</div>
                  <div class="cell-sub">{{ row.dept || '—' }}</div>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="118">
                <template #default="{ row }">
                  <el-tag :type="candidateTagType(row.status)" effect="light" size="small">
                    {{ row.statusLabel }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="原因" min-width="205">
                <template #default="{ row }">
                  <div v-if="blockerReasons(row).length" class="reason-list compact">
                    <div v-for="(reason, index) in blockerReasons(row)" :key="index" class="reason-line">
                      <span class="reason-label">{{ reason.label }}</span>
                      <span>{{ reason.detail }}</span>
                    </div>
                  </div>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>

        <div class="content-panel conflict-panel">
          <div class="panel-header">
            <div>
              <h3 class="panel-title">异常与影响</h3>
              <div class="panel-subtitle">请假影响、时间冲突和同批次同教室重复情况均按当前数据实时计算</div>
            </div>
            <el-tag v-if="detail.hasConflict" type="danger" effect="light">
              存在 {{ detail.conflicts.length }} 项约束冲突
            </el-tag>
            <el-tag v-else type="success" effect="light">未发现约束冲突</el-tag>
          </div>

          <div class="conflict-grid">
            <div class="conflict-block">
              <h4>请假影响 <span>{{ detail.leaveImpacts.length }} 条</span></h4>
              <div v-if="detail.leaveImpacts.length === 0" class="empty-text">本场考试时间范围内无教师请假</div>
              <div
                v-for="item in detail.leaveImpacts"
                :key="item.leaveId"
                class="impact-item"
                :class="{ danger: item.assigned }"
              >
                <div class="impact-top">
                  <span class="impact-name">{{ item.teacherName }}</span>
                  <el-tag v-if="item.assigned" type="danger" size="small" effect="light">已安排 · 待调整</el-tag>
                  <el-tag v-else type="info" size="small" effect="plain">未安排</el-tag>
                </div>
                <div class="impact-time">{{ formatDateTime(item.startTime) }} 至 {{ formatDateTime(item.endTime) }}</div>
                <div class="impact-reason">事由：{{ item.reason || '未填写' }}</div>
              </div>
            </div>

            <div class="conflict-block">
              <h4>时间冲突 <span>{{ timeConflicts.length }} 项</span></h4>
              <div v-if="timeConflicts.length === 0" class="empty-text">无时间冲突</div>
              <div v-for="(item, index) in timeConflicts" :key="`time-${index}`" class="conflict-item">
                <div><span class="impact-name">{{ item.teacherName }}</span></div>
                <div class="impact-reason">{{ item.detail }}</div>
              </div>
            </div>

            <div class="conflict-block">
              <h4>同批次同教室重复 <span>{{ batchConflicts.length }} 项</span></h4>
              <div v-if="batchConflicts.length === 0" class="empty-text">无同批次同教室重复</div>
              <div v-for="(item, index) in batchConflicts" :key="`batch-${index}`" class="conflict-item">
                <div><span class="impact-name">{{ item.teacherName }}</span></div>
                <div class="impact-reason">{{ item.detail }}</div>
              </div>
            </div>
          </div>
        </div>
      </template>

      <div v-else class="content-panel draft-panel">
        <div class="empty-text">请先完善考试信息，完善后即可查看可用教师、异常情况并进行排考。</div>
        <div class="draft-action">
          <el-button type="primary" @click="goEdit">去完善考试信息</el-button>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.detail-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 16px;
}

.detail-heading-main {
  min-width: 0;
}

.back-link {
  margin-bottom: 4px;
  font-size: 13px;
}

.back-link .el-icon {
  margin-right: 4px;
}

.detail-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.info-panel {
  padding-bottom: 14px;
}

.progress-strip {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line-soft);
  color: var(--ink-2);
  font-size: 12px;
}

.progress-strip-label {
  flex-shrink: 0;
}

.progress-strip-bar {
  flex: 1;
  min-width: 100px;
}

.progress-strip-value {
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
}

.progress-strip-value strong {
  color: #21364e;
  font-size: 14px;
}

.teacher-pool-grid {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.1fr);
  gap: 14px;
  align-items: stretch;
}

.teacher-panel {
  min-width: 0;
}

.pool-header {
  align-items: flex-start;
  margin-bottom: 10px;
}

.pool-header .panel-subtitle {
  line-height: 1.45;
}

.reason-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
  line-height: 1.55;
}

.reason-list.compact {
  font-size: 12px;
  color: #6a788a;
}

.reason-line {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 0 5px;
}

.reason-label {
  flex-shrink: 0;
  color: #b54545;
  font-weight: 600;
}

.conflict-grid {
  display: grid;
  grid-template-columns: 1.15fr 1fr 1fr;
  gap: 14px;
}

.conflict-block {
  min-width: 0;
  min-height: 104px;
  padding: 12px 13px;
  border: 1px solid #e8edf3;
  border-radius: 4px;
  background: #fafbfd;
}

.conflict-block h4 {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0 0 9px;
  color: #30445e;
  font-size: 13px;
  font-weight: 600;
}

.conflict-block h4 span {
  color: var(--ink-3);
  font-size: 11px;
  font-weight: 400;
}

.conflict-block .empty-text {
  padding: 14px 0;
  text-align: left;
  font-size: 12px;
}

.impact-item,
.conflict-item {
  padding: 8px 9px;
  margin-bottom: 7px;
  border-radius: 3px;
  background: #fff;
  border: 1px solid #e8edf3;
  font-size: 12px;
  line-height: 1.6;
}

.impact-item:last-child,
.conflict-item:last-child {
  margin-bottom: 0;
}

.impact-item.danger {
  border-color: #f0cccc;
  background: #fffafa;
}

.impact-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  margin-bottom: 2px;
}

.impact-name {
  color: #24364c;
  font-weight: 600;
  font-size: 13px;
}

.impact-time {
  color: #4d6078;
  font-variant-numeric: tabular-nums;
}

.impact-reason {
  color: #6e7c8e;
  margin-top: 2px;
  word-break: break-word;
}

.draft-panel {
  padding: 30px 20px;
  text-align: center;
}

.draft-panel .empty-text {
  padding: 0 0 14px;
}

.draft-action {
  text-align: center;
}

.result-panel {
  padding: 36px 20px;
}

@media (max-width: 1280px) {
  .conflict-grid {
    grid-template-columns: 1fr 1fr;
  }
  .conflict-block:first-child {
    grid-column: 1 / -1;
  }
}
</style>

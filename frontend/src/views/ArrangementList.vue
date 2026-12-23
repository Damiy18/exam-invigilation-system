<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { arrangementApi, roundApi } from '../api'
import StatusTag from '../components/StatusTag.vue'
import { STATUS_OPTIONS } from '../utils/status'
import { formatDate, formatTimeRange, progressPercent } from '../utils/format'

const router = useRouter()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const rounds = ref([])
const autoLoadingId = ref(null)
const clearLoadingId = ref(null)

const filters = reactive({
  roundId: null,
  examDate: null,
  subject: '',
  status: ''
})
const pagination = reactive({ page: 1, size: 10 })
const summary = ref({
  totalCount: 0,
  fullCount: 0,
  unfilledCount: 0,
  abnormalCount: 0,
  draftCount: 0,
  conflictCount: 0,
  overstaffedCount: 0
})

async function loadRounds() {
  try {
    rounds.value = await roundApi.options()
  } catch {
    rounds.value = []
  }
}

async function loadData() {
  loading.value = true
  try {
    const data = await arrangementApi.page({
      page: pagination.page,
      size: pagination.size,
      roundId: filters.roundId || undefined,
      examDate: filters.examDate || undefined,
      subject: filters.subject.trim() || undefined,
      status: filters.status || undefined
    })
    rows.value = data.records
    total.value = data.total
    summary.value = data.summary
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadData()
}

function handleReset() {
  filters.roundId = null
  filters.examDate = null
  filters.subject = ''
  filters.status = ''
  pagination.page = 1
  loadData()
}

function handlePage(page) {
  pagination.page = page
  loadData()
}

function handleSize(size) {
  pagination.size = size
  pagination.page = 1
  loadData()
}

async function handleAuto(row) {
  if (autoLoadingId.value !== null) return
  autoLoadingId.value = row.id
  try {
    const result = await arrangementApi.autoArrange(row.id)
    if (result.success) {
      const names = result.newlyAssignedTeachers?.length
        ? `：${result.newlyAssignedTeachers.join('、')}`
        : ''
      ElMessage.success(`${result.message}${names}`)
    } else {
      ElMessage.warning(result.message)
    }
    await loadData()
  } catch {
    // 全局拦截器已展示具体错误
  } finally {
    autoLoadingId.value = null
  }
}

async function handleClear(row) {
  const subject = row.subject || '待编辑场次'
  try {
    await ElMessageBox.confirm(
      `确定清空《${subject}》的全部 ${row.assignedCount} 条监考安排吗？\n清空后主考信息将一并清除，需要重新安排监考人员。`,
      '清空监考安排',
      {
        type: 'warning',
        confirmButtonText: '确认清空',
        cancelButtonText: '取消',
        customClass: 'multiline-confirm'
      }
    )
  } catch {
    return
  }
  clearLoadingId.value = row.id
  try {
    const result = await arrangementApi.clear(row.id)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await loadData()
  } catch {
    // 全局拦截器已展示具体错误
  } finally {
    clearLoadingId.value = null
  }
}

function goDetail(row, focus) {
  router.push({ path: `/arrangements/${row.id}`, query: focus ? { focus } : {} })
}

function progressColor(row) {
  if (row.hasConflict) return '#c64242'
  if (row.overstaffed) return '#b77a1d'
  if (row.status === 'FULL') return '#3d8a5b'
  return '#255f9f'
}

onMounted(async () => {
  await loadRounds()
  await loadData()
})
</script>

<template>
  <div class="arrangement-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">监考安排</h2>
        <p class="page-description">统一查看考试场次的监考进度、实时异常与待调整安排</p>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card total">
        <div class="stat-icon"><el-icon><Tickets /></el-icon></div>
        <div class="stat-body">
          <div class="stat-label">考试场次总数</div>
          <div class="stat-value">{{ summary.totalCount }}</div>
          <div class="stat-note">含待编辑场次 {{ summary.draftCount }} 场</div>
        </div>
      </div>
      <div class="stat-card full">
        <div class="stat-icon"><el-icon><CircleCheck /></el-icon></div>
        <div class="stat-body">
          <div class="stat-label">已排满场次</div>
          <div class="stat-value">{{ summary.fullCount }}</div>
          <div class="stat-note">人数达标且无约束冲突</div>
        </div>
      </div>
      <div class="stat-card unfilled">
        <div class="stat-icon"><el-icon><Timer /></el-icon></div>
        <div class="stat-body">
          <div class="stat-label">未排满场次</div>
          <div class="stat-value">{{ summary.unfilledCount }}</div>
          <div class="stat-note">已安排人数小于需求人数</div>
        </div>
      </div>
      <div class="stat-card abnormal">
        <div class="stat-icon"><el-icon><Warning /></el-icon></div>
        <div class="stat-body">
          <div class="stat-label">异常场次</div>
          <div class="stat-value">{{ summary.abnormalCount }}</div>
          <div class="stat-note">约束冲突 {{ summary.conflictCount }} · 超额 {{ summary.overstaffedCount }}</div>
        </div>
      </div>
    </div>

    <div class="filter-panel">
      <el-form :model="filters" inline>
        <el-form-item label="考试批次">
          <el-select v-model="filters.roundId" clearable placeholder="全部批次" style="width: 190px">
            <el-option v-for="item in rounds" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="考试日期">
          <el-date-picker
            v-model="filters.examDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            style="width: 145px"
          />
        </el-form-item>
        <el-form-item label="考试科目">
          <el-input
            v-model="filters.subject"
            clearable
            placeholder="输入科目关键字"
            style="width: 175px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="安排状态">
          <el-select v-model="filters.status" clearable placeholder="全部状态" style="width: 130px">
            <el-option v-for="item in STATUS_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">
            <el-icon><Search /></el-icon><span>查询</span>
          </el-button>
          <el-button @click="handleReset">
            <el-icon><RefreshLeft /></el-icon><span>重置</span>
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="content-panel">
      <div class="panel-header">
        <div>
          <h3 class="panel-title">考试场次列表 <span class="count">共 {{ total }} 场</span></h3>
          <div class="panel-subtitle">状态按当前考试、请假与监考关系实时计算，异常状态优先于人数状态</div>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        empty-text="暂无符合条件的考试场次"
        style="width: 100%"
      >
        <el-table-column label="考试科目" min-width="195">
          <template #default="{ row }">
            <div class="cell-main">{{ row.subject || '待编辑场次' }}</div>
            <div class="cell-sub">
              {{ row.roundName ? `所属批次：${row.roundName}` : (row.complete ? '未关联批次' : '仅关联批次，待填写考试信息') }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="考试时间" width="142">
          <template #default="{ row }">
            <template v-if="row.complete">
              <div class="cell-main date-text">{{ formatDate(row.examDate) }}</div>
              <div class="cell-sub">{{ formatTimeRange(row.startTime, row.endTime) }}</div>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="考试教室" width="96">
          <template #default="{ row }">
            <template v-if="row.classroomName">
              <div>{{ row.classroomName }}</div>
              <div v-if="row.classroomCode" class="cell-sub">编号 {{ row.classroomCode }}</div>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="参考班级" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.className || '—' }}</template>
        </el-table-column>
        <el-table-column label="监考进度" width="110">
          <template #default="{ row }">
            <template v-if="row.complete">
              <div class="progress-label">
                <strong>{{ row.assignedCount }}</strong>
                <span class="muted"> / {{ row.needCount }}</span>
              </div>
              <el-progress
                :percentage="progressPercent(row.assignedCount, row.needCount)"
                :show-text="false"
                :stroke-width="5"
                :color="progressColor(row)"
              />
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag :status="row.status" :label="row.statusLabel" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="292" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
              <el-button
                link
                type="primary"
                :loading="autoLoadingId === row.id"
                :disabled="!row.complete || (autoLoadingId !== null && autoLoadingId !== row.id)"
                @click="handleAuto(row)"
              >
                自动安排
              </el-button>
              <el-button
                link
                type="danger"
                :loading="clearLoadingId === row.id"
                :disabled="!row.complete || row.assignedCount === 0 || (clearLoadingId !== null && clearLoadingId !== row.id)"
                @click="handleClear(row)"
              >
                清空安排
              </el-button>
              <el-button link type="primary" @click="goDetail(row)">查看详情</el-button>
              <el-button link type="primary" :disabled="!row.complete" @click="goDetail(row, 'teachers')">调整监考</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-row">
        <el-pagination
          :current-page="pagination.page"
          :page-size="pagination.size"
          :page-sizes="[10, 20, 50]"
          :total="total"
          background
          layout="total, sizes, prev, pager, next"
          @current-change="handlePage"
          @size-change="handleSize"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.date-text {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.progress-label {
  margin-bottom: 4px;
  font-size: 13px;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.progress-label strong {
  color: #263a52;
  font-size: 14px;
}

.progress-label + .el-progress {
  margin-top: 3px;
}
</style>

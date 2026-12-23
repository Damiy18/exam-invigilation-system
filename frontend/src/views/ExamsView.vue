<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { classroomApi, examApi, roundApi } from '../api'
import { errorMessage } from '../api/http'
import StatusTag from '../components/StatusTag.vue'
import {
  classroomOptionLabel,
  formatDate,
  formatTimeRange,
  parseLocalDate,
  progressPercent
} from '../utils/format'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const rounds = ref([])
const classrooms = ref([])
const filters = reactive({ roundId: null, examDate: null, subject: '' })
const pagination = reactive({ page: 1, size: 10 })

const dialogVisible = ref(false)
const dialogMode = ref('create')
const editingId = ref(null)
const editingRow = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = reactive({
  subject: '',
  roundId: null,
  examDate: null,
  startTime: '',
  endTime: '',
  classroomId: null,
  needCount: null,
  className: ''
})

function validateEndTime(rule, value, callback) {
  if (!value) {
    callback(new Error('请选择考试结束时间'))
  } else if (form.startTime && value <= form.startTime) {
    callback(new Error('考试结束时间必须晚于开始时间'))
  } else {
    callback()
  }
}

function validateNeedCount(rule, value, callback) {
  if (value === null || value === undefined) {
    callback(new Error('请输入需监考人数'))
  } else if (Number(value) <= 0) {
    callback(new Error('监考人数必须大于零'))
  } else {
    callback()
  }
}

const rules = {
  subject: [{ required: true, message: '请输入考试科目', trigger: 'blur' }],
  examDate: [{ required: true, message: '请选择考试日期', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, validator: validateEndTime, trigger: 'change' }],
  classroomId: [{ required: true, message: '请选择考试教室', trigger: 'change' }],
  needCount: [{ required: true, validator: validateNeedCount, trigger: 'change' }]
}

const conflictDialog = reactive({ visible: false, violations: [] })

const selectedRound = computed(() => rounds.value.find((item) => item.id === form.roundId) || null)
const selectedClassroom = computed(() =>
  classrooms.value.find((item) => item.id === form.classroomId) || null
)
const dialogTitle = computed(() => {
  if (dialogMode.value === 'create') return '新增考试场次'
  return editingRow.value?.complete === false ? '完善考试信息' : '编辑考试信息'
})

async function loadOptions() {
  try {
    const [roundList, classroomList] = await Promise.all([roundApi.options(), classroomApi.options()])
    rounds.value = roundList
    classrooms.value = classroomList
  } catch {
    rounds.value = []
    classrooms.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const data = await examApi.page({
      page: pagination.page,
      size: pagination.size,
      roundId: filters.roundId || undefined,
      examDate: filters.examDate || undefined,
      subject: filters.subject.trim() || undefined
    })
    rows.value = data.records
    total.value = data.total
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  load()
}

function handleReset() {
  filters.roundId = null
  filters.examDate = null
  filters.subject = ''
  pagination.page = 1
  load()
}

function handlePage(page) {
  pagination.page = page
  load()
}

function handleSize(size) {
  pagination.size = size
  pagination.page = 1
  load()
}

function resetForm() {
  Object.assign(form, {
    subject: '',
    roundId: filters.roundId || null,
    examDate: null,
    startTime: '',
    endTime: '',
    classroomId: null,
    needCount: null,
    className: ''
  })
  nextTick(() => formRef.value?.clearValidate())
}

function openCreate() {
  dialogMode.value = 'create'
  editingId.value = null
  editingRow.value = null
  resetForm()
  dialogVisible.value = true
}

function fillForm(row) {
  Object.assign(form, {
    subject: row.subject || '',
    roundId: row.roundId ?? null,
    examDate: row.examDate || null,
    startTime: row.startTime || '',
    endTime: row.endTime || '',
    classroomId: row.classroomId ?? null,
    needCount: row.needCount ?? null,
    className: row.className || ''
  })
}

function openEdit(row) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  editingRow.value = row
  fillForm(row)
  dialogVisible.value = true
  nextTick(() => formRef.value?.clearValidate())
}

async function openEditById(id) {
  try {
    const row = await examApi.get(id)
    openEdit(row)
  } catch {
    if (route.query.edit) {
      router.replace({ path: '/exams', query: filters.roundId ? { roundId: filters.roundId } : {} })
    }
  }
}

function disabledExamDate(time) {
  if (!selectedRound.value) return false
  const day = new Date(time.getFullYear(), time.getMonth(), time.getDate())
  const start = parseLocalDate(selectedRound.value.startDate)
  const end = parseLocalDate(selectedRound.value.endDate)
  return day < start || day > end
}

function onRoundChange() {
  const round = selectedRound.value
  if (round && form.examDate && (form.examDate < round.startDate || form.examDate > round.endDate)) {
    form.examDate = null
    ElMessage.info(`已清除超出“${round.name}”日期范围的考试日期`)
  }
  nextTick(() => formRef.value?.clearValidate('examDate'))
}

function onClassroomChange() {
  const room = selectedClassroom.value
  if (!room) return
  if (dialogMode.value === 'create' || form.needCount === null || form.needCount === undefined) {
    form.needCount = room.needCount
  }
}

function useClassroomDefault() {
  if (selectedClassroom.value) {
    form.needCount = selectedClassroom.value.needCount
    nextTick(() => formRef.value?.clearValidate('needCount'))
  }
}

async function submitForm() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  if (form.startTime && form.endTime && form.endTime <= form.startTime) {
    ElMessage.warning('考试结束时间必须晚于开始时间')
    return
  }
  saving.value = true
  const isEdit = dialogMode.value === 'edit'
  try {
    const payload = {
      subject: form.subject.trim(),
      examDate: form.examDate,
      startTime: form.startTime,
      endTime: form.endTime,
      classroomId: form.classroomId,
      className: form.className.trim() || null,
      needCount: form.needCount,
      roundId: form.roundId || null
    }
    if (isEdit) {
      await examApi.update(editingId.value, payload, { skipErrorToast: true })
      ElMessage.success('考试信息已保存')
    } else {
      await examApi.create(payload)
      ElMessage.success('考试场次已新增')
    }
    dialogVisible.value = false
    const returnTo = route.query.returnTo
    if (returnTo) {
      router.push(String(returnTo))
    } else {
      if (route.query.edit) {
        await router.replace({
          path: '/exams',
          query: filters.roundId ? { roundId: String(filters.roundId) } : {}
        })
      }
      await load()
    }
  } catch (error) {
    const data = error?.response?.data
    if (data?.code === 'EXAM_UPDATE_CONFLICT' && Array.isArray(data.details)) {
      conflictDialog.violations = data.details
      conflictDialog.visible = true
    } else if (isEdit) {
      ElMessage.error(errorMessage(error, '保存失败'))
    }
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  const subject = row.subject || '待编辑场次'
  const cascadeTip = row.assignedCount > 0
    ? `\n该场次已有 ${row.assignedCount} 条监考安排，删除后将级联删除这些监考记录。`
    : ''
  try {
    await ElMessageBox.confirm(
      `确定删除考试场次《${subject}》吗？${cascadeTip}\n删除后不可恢复。`,
      '删除考试场次',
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
  try {
    const result = await examApi.remove(row.id)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await load()
  } catch {
    // 全局拦截器已提示
  }
}

function goDetail(row) {
  router.push(`/arrangements/${row.id}`)
}

onMounted(async () => {
  const queryRound = Number(route.query.roundId)
  if (Number.isFinite(queryRound) && queryRound > 0) {
    filters.roundId = queryRound
  }
  await loadOptions()
  await load()
  if (route.query.edit) {
    await openEditById(route.query.edit)
  }
})
</script>

<template>
  <div class="exams-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">考试管理</h2>
        <p class="page-description">维护考试场次信息；修改考试时间或教室时会重新校验全部已安排监考教师</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon><span>新增考试</span>
        </el-button>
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
            style="width: 180px"
            @keyup.enter="handleSearch"
          />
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
        <h3 class="panel-title">考试场次列表 <span class="count">共 {{ total }} 场</span></h3>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无考试场次，请新增或通过批次生成" style="width: 100%">
        <el-table-column label="考试科目" min-width="185">
          <template #default="{ row }">
            <div class="cell-main">{{ row.subject || '待编辑场次' }}</div>
            <div class="cell-sub">{{ row.roundName ? `所属批次：${row.roundName}` : (row.complete ? '未关联批次' : '仅关联批次，待完善考试信息') }}</div>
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
        <el-table-column label="考试教室" width="98">
          <template #default="{ row }">
            <template v-if="row.classroomName">
              <div>{{ row.classroomName }}</div>
              <div v-if="row.classroomCode" class="cell-sub">编号 {{ row.classroomCode }}</div>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="参考班级" min-width="145" show-overflow-tooltip>
          <template #default="{ row }">{{ row.className || '—' }}</template>
        </el-table-column>
        <el-table-column label="监考人数" width="85" align="center">
          <template #default="{ row }">{{ row.needCount ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="安排情况" width="140">
          <template #default="{ row }">
            <template v-if="row.complete">
              <div class="exam-progress-line">
                <span class="small-text">{{ row.assignedCount }} / {{ row.needCount }}</span>
                <StatusTag :status="row.status" :label="row.statusLabel" />
              </div>
              <el-progress
                :percentage="progressPercent(row.assignedCount, row.needCount)"
                :show-text="false"
                :stroke-width="4"
                :color="row.hasConflict ? '#c64242' : (row.status === 'FULL' ? '#3d8a5b' : '#255f9f')"
              />
            </template>
            <StatusTag v-else :status="row.status" :label="row.statusLabel" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="182" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
              <el-button link type="primary" @click="goDetail(row)">{{ row.complete ? '查看安排' : '查看/完善' }}</el-button>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog
      v-model="dialogVisible"
      :title="dialogTitle"
      width="680px"
      :close-on-click-modal="false"
      @closed="formRef?.clearValidate()"
    >
      <div class="dialog-tip">
        所属批次可以不选。若选择了批次，考试日期必须在该批次的起止日期范围内；选择教室时默认带出其监考人数，可按本场实际修改。
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px" class="exam-form">
        <div class="form-grid">
          <el-form-item label="考试科目" prop="subject" class="span-2">
            <el-input v-model="form.subject" maxlength="100" placeholder="例如：大学英语四级" />
          </el-form-item>
          <el-form-item label="所属批次">
            <el-select v-model="form.roundId" clearable placeholder="不关联批次" style="width: 100%" @change="onRoundChange">
              <el-option v-for="item in rounds" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="考试日期" prop="examDate">
            <el-date-picker
              v-model="form.examDate"
              type="date"
              value-format="YYYY-MM-DD"
              placeholder="选择考试日期"
              :disabled-date="disabledExamDate"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="开始时间" prop="startTime">
            <el-time-picker
              v-model="form.startTime"
              value-format="HH:mm:ss"
              format="HH:mm"
              placeholder="开始时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="结束时间" prop="endTime">
            <el-time-picker
              v-model="form.endTime"
              value-format="HH:mm:ss"
              format="HH:mm"
              placeholder="结束时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="考试教室" prop="classroomId">
            <el-select v-model="form.classroomId" filterable placeholder="请选择教室" style="width: 100%" @change="onClassroomChange">
              <el-option
                v-for="item in classrooms"
                :key="item.id"
                :label="classroomOptionLabel(item)"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="需监考人数" prop="needCount">
            <div class="need-count-row">
              <el-input-number v-model="form.needCount" :min="1" :max="99" controls-position="right" style="width: 125px" />
              <span class="form-unit">人</span>
              <el-button
                v-if="selectedClassroom && form.needCount !== selectedClassroom.needCount"
                link
                type="primary"
                @click="useClassroomDefault"
              >
                使用默认 {{ selectedClassroom.needCount }} 人
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="参考班级" class="span-2">
            <el-input v-model="form.className" maxlength="255" placeholder="例如：2024级大学英语四级（校本部）" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="conflictDialog.visible" title="无法保存考试信息" width="620px">
      <el-alert
        type="error"
        :closable="false"
        show-icon
        title="修改后的考试时间或教室使以下已安排教师不再符合条件"
        description="请先调整本场考试的监考人员，或恢复原来的考试信息后再保存。"
        class="soft-alert"
      />
      <div class="violation-list">
        <div v-for="violation in conflictDialog.violations" :key="violation.teacherId" class="violation-item">
          <div class="violation-name">{{ violation.teacherName }}</div>
          <div v-for="(reason, index) in violation.reasons" :key="index" class="violation-reason">
            <el-tag type="danger" effect="light" size="small">{{ reason.label }}</el-tag>
            <span>{{ reason.detail }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button type="primary" @click="conflictDialog.visible = false">知道了</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.date-text {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  column-gap: 20px;
}

.form-grid .span-2 {
  grid-column: 1 / -1;
}

.exam-form :deep(.el-form-item) {
  margin-bottom: 17px;
}

.need-count-row {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.form-unit {
  margin-right: 6px;
  color: var(--ink-3);
  font-size: 13px;
}

.exam-progress-line {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 2px;
  white-space: nowrap;
}

.exam-progress-line .el-tag {
  height: 20px;
  padding: 0 6px;
  font-size: 11px;
}

.violation-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.violation-item {
  padding: 11px 13px;
  border: 1px solid #f0d5d5;
  border-radius: 4px;
  background: #fffafa;
}

.violation-name {
  margin-bottom: 5px;
  color: #8e3232;
  font-size: 14px;
  font-weight: 700;
}

.violation-reason {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 5px;
  color: #6b4a4a;
  font-size: 13px;
  line-height: 1.65;
}

.violation-reason .el-tag {
  flex-shrink: 0;
  margin-top: 1px;
}
</style>

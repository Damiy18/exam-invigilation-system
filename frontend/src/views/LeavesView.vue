<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { leaveApi, teacherApi } from '../api'
import { errorMessage } from '../api/http'
import { formatDateTime, formatTimeRange } from '../utils/format'

const router = useRouter()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const teachers = ref([])
const filters = reactive({ teacherId: null })
const pagination = reactive({ page: 1, size: 10 })

const dialogVisible = ref(false)
const dialogMode = ref('create')
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = reactive({ teacherId: null, startTime: '', endTime: '', reason: '' })

function validateEndTime(rule, value, callback) {
  if (!value) {
    callback(new Error('请选择请假结束时间'))
  } else if (form.startTime && value <= form.startTime) {
    callback(new Error('请假结束时间必须晚于开始时间'))
  } else {
    callback()
  }
}

const rules = {
  teacherId: [{ required: true, message: '请选择教师', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择请假开始时间', trigger: 'change' }],
  endTime: [{ required: true, validator: validateEndTime, trigger: 'change' }]
}

const preview = reactive({ loading: false, data: null, error: '' })
let previewTimer = null
let previewSeq = 0

const impactDrawer = reactive({ visible: false, loading: false, leave: null, impact: null })
const resultDialog = reactive({ visible: false, result: null })
const resultConflicts = computed(() =>
  (resultDialog.result?.impact?.affectedExams || []).filter((item) => item.teacherAssigned)
)

async function loadTeachers() {
  try {
    teachers.value = await teacherApi.options()
  } catch {
    teachers.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const data = await leaveApi.page({
      page: pagination.page,
      size: pagination.size,
      teacherId: filters.teacherId || undefined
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
  filters.teacherId = null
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

function clearPreviewTimer() {
  if (previewTimer) {
    clearTimeout(previewTimer)
    previewTimer = null
  }
}

function resetPreview() {
  clearPreviewTimer()
  previewSeq += 1
  preview.loading = false
  preview.data = null
  preview.error = ''
}

function openCreate() {
  dialogMode.value = 'create'
  editingId.value = null
  Object.assign(form, { teacherId: filters.teacherId || null, startTime: '', endTime: '', reason: '' })
  resetPreview()
  dialogVisible.value = true
  nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  Object.assign(form, {
    teacherId: row.teacherId,
    startTime: row.startTime || '',
    endTime: row.endTime || '',
    reason: row.reason || ''
  })
  resetPreview()
  dialogVisible.value = true
  nextTick(() => formRef.value?.clearValidate())
}

function schedulePreview() {
  clearPreviewTimer()
  if (!dialogVisible.value) return
  if (!form.teacherId || !form.startTime || !form.endTime) {
    preview.loading = false
    preview.data = null
    preview.error = ''
    return
  }
  if (form.endTime <= form.startTime) {
    preview.loading = false
    preview.data = null
    preview.error = '请假结束时间必须晚于开始时间'
    return
  }
  previewTimer = setTimeout(runPreview, 320)
}

async function runPreview() {
  const seq = ++previewSeq
  preview.loading = true
  preview.error = ''
  try {
    const data = await leaveApi.preview(
      { teacherId: form.teacherId, startTime: form.startTime, endTime: form.endTime },
      { skipErrorToast: true }
    )
    if (seq !== previewSeq) return
    preview.data = data
  } catch (error) {
    if (seq !== previewSeq) return
    preview.data = null
    preview.error = errorMessage(error, '无法查询请假影响')
  } finally {
    if (seq === previewSeq) preview.loading = false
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
    ElMessage.warning('请假结束时间必须晚于开始时间')
    return
  }
  saving.value = true
  try {
    const payload = {
      teacherId: form.teacherId,
      startTime: form.startTime,
      endTime: form.endTime,
      reason: form.reason.trim() || null
    }
    const result = dialogMode.value === 'create'
      ? await leaveApi.create(payload)
      : await leaveApi.update(editingId.value, payload)
    dialogVisible.value = false
    resetPreview()
    await load()
    if (result.impact?.conflictExamCount > 0) {
      resultDialog.result = result
      resultDialog.visible = true
    } else {
      ElMessage.success(result.message)
    }
  } catch {
    // 全局拦截器已提示
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除“${row.teacherName || '该教师'}”的这条请假记录吗？\n删除后原监考安排仍会保留，相关考试异常状态将重新计算。\n是否继续？`,
      '删除请假记录',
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
    const result = await leaveApi.remove(row.id)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await load()
  } catch {
    // 全局拦截器已提示
  }
}

async function openImpact(row) {
  impactDrawer.visible = true
  impactDrawer.loading = true
  impactDrawer.leave = row
  impactDrawer.impact = null
  try {
    impactDrawer.impact = await leaveApi.impact(row.id)
  } catch {
    impactDrawer.impact = null
  } finally {
    impactDrawer.loading = false
  }
}

function goAdjust(examId) {
  impactDrawer.visible = false
  resultDialog.visible = false
  router.push(`/arrangements/${examId}`)
}

watch(
  [() => form.teacherId, () => form.startTime, () => form.endTime],
  () => {
    if (dialogVisible.value) schedulePreview()
  }
)

onMounted(async () => {
  await loadTeachers()
  await load()
})

onBeforeUnmount(clearPreviewTimer)
</script>

<template>
  <div class="leaves-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">请假管理</h2>
        <p class="page-description">请假与考试时间重叠时，已有监考记录会保留并实时标记为异常，不自动删除或改派</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon><span>新增请假</span>
        </el-button>
      </div>
    </div>

    <div class="filter-panel">
      <el-form :model="filters" inline>
        <el-form-item label="教师">
          <el-select v-model="filters.teacherId" clearable filterable placeholder="全部教师" style="width: 200px">
            <el-option
              v-for="item in teachers"
              :key="item.id"
              :label="`${item.name}（${item.dept || '未填院系'}）`"
              :value="item.id"
            />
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
          <h3 class="panel-title">请假记录 <span class="count">共 {{ total }} 条</span></h3>
          <div class="panel-subtitle">影响考试数量与已有监考冲突均由当前考试时间和监考安排实时计算</div>
        </div>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无请假记录" style="width: 100%">
        <el-table-column label="教师" width="100">
          <template #default="{ row }"><span class="cell-main">{{ row.teacherName }}</span></template>
        </el-table-column>
        <el-table-column label="请假开始时间" width="138">
          <template #default="{ row }"><span class="date-time-text">{{ formatDateTime(row.startTime) }}</span></template>
        </el-table-column>
        <el-table-column label="请假结束时间" width="138">
          <template #default="{ row }"><span class="date-time-text">{{ formatDateTime(row.endTime) }}</span></template>
        </el-table-column>
        <el-table-column label="请假事由" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.reason || '—' }}</template>
        </el-table-column>
        <el-table-column label="影响考试" width="94" align="center">
          <template #default="{ row }">{{ row.affectedExamCount }} 场</template>
        </el-table-column>
        <el-table-column label="已有监考冲突" width="132" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.hasAssignedConflict" type="danger" effect="light" size="small">
              有冲突 · {{ row.conflictExamCount }} 场
            </el-tag>
            <el-tag v-else type="info" effect="plain" size="small">无</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="188" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
              <el-button link type="primary" @click="openImpact(row)">查看影响</el-button>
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
      :title="dialogMode === 'create' ? '新增请假' : '编辑请假'"
      width="560px"
      :close-on-click-modal="false"
      @closed="clearPreviewTimer"
    >
      <div class="dialog-tip">
        严格重叠判断：请假开始 &lt; 考试结束，且请假结束 &gt; 考试开始。保存后原监考安排仍会保留，系统会提示受影响的考试。
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="教师" prop="teacherId">
          <el-select v-model="form.teacherId" filterable placeholder="请选择教师" style="width: 100%">
            <el-option
              v-for="item in teachers"
              :key="item.id"
              :label="`${item.name}（${item.dept || '未填院系'}）`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="开始时间" prop="startTime">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选择请假开始时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" prop="endTime">
          <el-date-picker
            v-model="form.endTime"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选择请假结束时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="请假事由">
          <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="选填" />
        </el-form-item>
        <el-form-item label="影响预览">
          <div class="preview-box">
            <div v-if="preview.loading" class="preview-loading">
              <el-icon class="is-loading"><Loading /></el-icon><span>正在查询受影响的考试场次…</span>
            </div>
            <el-alert
              v-else-if="preview.error"
              type="warning"
              :closable="false"
              :title="preview.error"
            />
            <el-alert
              v-else-if="preview.data"
              :type="preview.data.conflictExamCount > 0 ? 'warning' : 'info'"
              :closable="false"
              show-icon
              :title="`将影响 ${preview.data.affectedExamCount} 场考试，其中 ${preview.data.conflictExamCount} 场已安排该教师`"
              :description="preview.data.affectedExamCount === 0
                ? '当前请假时间内没有考试场次。'
                : preview.data.conflictExamCount > 0
                  ? '保存后将保留原监考安排并标记为异常，请前往监考安排手动调整。'
                  : '这些考试目前均未安排该教师。'"
            />
            <div v-else class="preview-placeholder">选择教师并填写完整的请假时间后，这里会显示受影响的考试数量。</div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="impactDrawer.visible" title="请假影响场次" size="680px">
      <div v-loading="impactDrawer.loading" class="drawer-content">
        <template v-if="impactDrawer.leave">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="教师">{{ impactDrawer.leave.teacherName }}</el-descriptions-item>
            <el-descriptions-item label="已有监考冲突">
              {{ impactDrawer.impact?.conflictExamCount ?? impactDrawer.leave.conflictExamCount }} 场
            </el-descriptions-item>
            <el-descriptions-item label="请假开始">{{ formatDateTime(impactDrawer.leave.startTime) }}</el-descriptions-item>
            <el-descriptions-item label="请假结束">{{ formatDateTime(impactDrawer.leave.endTime) }}</el-descriptions-item>
            <el-descriptions-item label="请假事由" :span="2">{{ impactDrawer.leave.reason || '—' }}</el-descriptions-item>
          </el-descriptions>
          <div class="drawer-summary">
            共影响 <strong>{{ impactDrawer.impact?.affectedExamCount ?? 0 }}</strong> 场考试，
            其中 <strong class="text-danger">{{ impactDrawer.impact?.conflictExamCount ?? 0 }}</strong> 场已安排该教师。
          </div>
          <el-table
            v-if="impactDrawer.impact"
            :data="impactDrawer.impact.affectedExams"
            row-key="examId"
            empty-text="请假时间内没有考试场次"
            style="width: 100%"
          >
            <el-table-column label="考试科目" min-width="150">
              <template #default="{ row }">
                <div class="cell-main">{{ row.subject || '待编辑场次' }}</div>
                <div class="cell-sub">{{ row.roundName || '未关联批次' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="考试时间" width="146">
              <template #default="{ row }">
                <div class="date-time-text">{{ row.examDate }}</div>
                <div class="cell-sub">{{ formatTimeRange(row.startTime, row.endTime) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="教室" width="70">
              <template #default="{ row }">{{ row.classroomName || '—' }}</template>
            </el-table-column>
            <el-table-column label="监考进度" width="80" align="center">
              <template #default="{ row }">{{ row.assignedCount }} / {{ row.needCount }}</template>
            </el-table-column>
            <el-table-column label="处理" width="108">
              <template #default="{ row }">
                <el-tag v-if="row.teacherAssigned" type="danger" effect="light" size="small">待调整</el-tag>
                <span v-else class="muted small-text">未安排该教师</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="70" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.teacherAssigned" link type="primary" @click="goAdjust(row.examId)">去调整</el-button>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="resultDialog.visible" title="请假已保存，存在待调整的监考安排" width="620px">
      <el-alert
        v-if="resultDialog.result"
        type="warning"
        :closable="false"
        show-icon
        :title="resultDialog.result.message"
        description="原监考记录已保留并实时标记为异常，请逐场手动调整监考人员。"
        class="soft-alert"
      />
      <el-table :data="resultConflicts" row-key="examId" style="width: 100%">
        <el-table-column label="考试科目" min-width="155">
          <template #default="{ row }"><span class="cell-main">{{ row.subject || '待编辑场次' }}</span></template>
        </el-table-column>
        <el-table-column label="考试时间" width="148">
          <template #default="{ row }">
            {{ row.examDate }}<br><span class="muted">{{ formatTimeRange(row.startTime, row.endTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="教室" width="70">
          <template #default="{ row }">{{ row.classroomName || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" @click="goAdjust(row.examId)">去调整</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button type="primary" @click="resultDialog.visible = false">稍后处理</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.date-time-text {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.preview-box {
  width: 100%;
  min-height: 42px;
}

.preview-placeholder {
  padding: 9px 11px;
  color: var(--ink-3);
  background: #f7f9fb;
  border: 1px dashed #dce4ee;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.55;
}

.preview-loading {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 11px;
  color: var(--ink-2);
  background: #f7f9fb;
  border: 1px solid #e4eaf2;
  border-radius: 4px;
  font-size: 12px;
}

.drawer-content {
  min-height: 200px;
}

.drawer-summary {
  margin: 15px 0 12px;
  color: var(--ink-2);
  font-size: 13px;
}
</style>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { roundApi } from '../api'
import StatusTag from '../components/StatusTag.vue'
import { formatDate, formatDateRange, formatTimeRange } from '../utils/format'

const router = useRouter()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const pagination = reactive({ page: 1, size: 10 })
const filters = reactive({ name: '' })

const dialogVisible = ref(false)
const dialogMode = ref('create')
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = reactive({ name: '', dateRange: [], examCount: 2, remark: '' })
const rules = {
  name: [{ required: true, message: '请输入批次名称', trigger: 'blur' }],
  dateRange: [{ type: 'array', required: true, message: '请选择开始日期和结束日期', trigger: 'change' }],
  examCount: [{ required: true, message: '请输入考试次数', trigger: 'change' }]
}

const generatingId = ref(null)
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function load() {
  loading.value = true
  try {
    const data = await roundApi.page({
      page: pagination.page,
      size: pagination.size,
      name: filters.name.trim() || undefined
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
  filters.name = ''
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

function openCreate() {
  dialogMode.value = 'create'
  editingId.value = null
  Object.assign(form, { name: '', dateRange: [], examCount: 2, remark: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  Object.assign(form, {
    name: row.name,
    dateRange: [row.startDate, row.endDate],
    examCount: row.examCount,
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

async function submitForm() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      startDate: form.dateRange?.[0] || null,
      endDate: form.dateRange?.[1] || null,
      examCount: form.examCount,
      remark: form.remark.trim() || null
    }
    if (dialogMode.value === 'create') {
      await roundApi.create(payload)
      ElMessage.success('考试批次已新增')
    } else {
      await roundApi.update(editingId.value, payload)
      ElMessage.success('考试批次已更新')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 全局拦截器已提示
  } finally {
    saving.value = false
  }
}

async function handleGenerate(row) {
  if (generatingId.value !== null) return
  try {
    await ElMessageBox.confirm(
      `将按照考试次数生成 ${row.examCount} 条待编辑的考试场次。\n生成的场次仅关联当前批次，科目、时间、教室和班级需后续逐条填写。\n是否继续生成？`,
      '一键生成考试场次',
      {
        type: 'info',
        confirmButtonText: '确认生成',
        cancelButtonText: '取消',
        customClass: 'multiline-confirm'
      }
    )
  } catch {
    return
  }
  generatingId.value = row.id
  try {
    const result = await roundApi.generate(row.id)
    ElMessage.success(result.message)
    await load()
    if (drawerVisible.value && detail.value?.round?.id === row.id) {
      await loadDetail(row.id)
    }
  } catch {
    // 全局拦截器已提示
  } finally {
    generatingId.value = null
  }
}

async function handleDelete(row) {
  const linkedTip = row.generatedCount > 0
    ? `\n删除后，该批次下的 ${row.generatedCount} 场考试将保留并解除批次关联，已有监考安排不会被删除。`
    : ''
  try {
    await ElMessageBox.confirm(
      `确定删除考试批次“${row.name}”吗？${linkedTip}\n是否继续？`,
      '删除考试批次',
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
    const result = await roundApi.remove(row.id)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await load()
  } catch {
    // 全局拦截器已提示
  }
}

async function loadDetail(id) {
  detailLoading.value = true
  try {
    detail.value = await roundApi.detail(id)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

async function openDetail(row) {
  drawerVisible.value = true
  detail.value = null
  await loadDetail(row.id)
}

function goExams(roundId) {
  drawerVisible.value = false
  router.push({ path: '/exams', query: { roundId } })
}

onMounted(load)
</script>

<template>
  <div class="rounds-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">考试批次</h2>
        <p class="page-description">维护考试批次，一键生成指定数量的待编辑场次；删除批次后考试场次保留并解除关联</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon><span>新建批次</span>
        </el-button>
      </div>
    </div>

    <div class="filter-panel">
      <el-form :model="filters" inline>
        <el-form-item label="批次名称">
          <el-input
            v-model="filters.name"
            clearable
            placeholder="输入批次名称"
            style="width: 230px"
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
        <h3 class="panel-title">批次列表 <span class="count">共 {{ total }} 个</span></h3>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无考试批次" style="width: 100%">
        <el-table-column label="批次名称" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div v-if="row.remark" class="cell-sub cell-ellipsis" :title="row.remark">{{ row.remark }}</div>
          </template>
        </el-table-column>
        <el-table-column label="起止日期" width="225">
          <template #default="{ row }">
            <span class="date-text">{{ formatDateRange(row.startDate, row.endDate) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="考试次数" width="95" align="center">
          <template #default="{ row }">{{ row.examCount }} 场</template>
        </el-table-column>
        <el-table-column label="已生成场次" width="115" align="center">
          <template #default="{ row }">
            <span :class="{ 'text-success': row.generatedCount >= row.examCount, 'text-warning': row.generatedCount === 0 }">
              {{ row.generatedCount }} / {{ row.examCount }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="266" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
              <el-button link type="primary" @click="openDetail(row)">查看</el-button>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button
                link
                type="primary"
                :loading="generatingId === row.id"
                :disabled="row.generatedCount > 0 || generatingId !== null"
                @click="handleGenerate(row)"
              >
                生成场次
              </el-button>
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
      :title="dialogMode === 'create' ? '新建考试批次' : '编辑考试批次'"
      width="540px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="批次名称" prop="name">
          <el-input v-model="form.name" maxlength="100" placeholder="例如：12月英语四六级考试" />
        </el-form-item>
        <el-form-item label="起止日期" prop="dateRange">
          <el-date-picker
            v-model="form.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="考试次数" prop="examCount">
          <el-input-number v-model="form.examCount" :min="1" :max="999" controls-position="right" style="width: 180px" />
          <span class="form-unit">场</span>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="选填" />
        </el-form-item>
      </el-form>
      <div class="dialog-tip">
        开始日期不能晚于结束日期。批次日期范围会约束其下考试场次的考试日期，超出范围时无法保存。
      </div>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawerVisible" title="考试批次详情" size="740px">
      <div v-loading="detailLoading" class="drawer-content">
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="批次名称" :span="2">{{ detail.round.name }}</el-descriptions-item>
            <el-descriptions-item label="开始日期">{{ formatDate(detail.round.startDate) }}</el-descriptions-item>
            <el-descriptions-item label="结束日期">{{ formatDate(detail.round.endDate) }}</el-descriptions-item>
            <el-descriptions-item label="计划考试次数">{{ detail.round.examCount }} 场</el-descriptions-item>
            <el-descriptions-item label="已生成场次">{{ detail.round.generatedCount }} 场</el-descriptions-item>
            <el-descriptions-item label="备注" :span="2">{{ detail.round.remark || '—' }}</el-descriptions-item>
          </el-descriptions>

          <div class="drawer-section-head">
            <div>
              <h3 class="panel-title">已关联考试场次 <span class="count">{{ detail.exams.length }} 场</span></h3>
              <div class="panel-subtitle">仅关联批次的空白场次需要逐条完善考试信息</div>
            </div>
            <el-button type="primary" plain @click="goExams(detail.round.id)">前往考试管理</el-button>
          </div>

          <el-table :data="detail.exams" row-key="id" empty-text="该批次尚未生成考试场次" style="width: 100%">
            <el-table-column label="考试科目" min-width="150">
              <template #default="{ row }">
                <div class="cell-main">{{ row.subject || '待编辑场次' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="考试时间" width="155">
              <template #default="{ row }">
                <template v-if="row.complete">{{ formatDate(row.examDate) }}<br><span class="muted">{{ formatTimeRange(row.startTime, row.endTime) }}</span></template>
                <span v-else class="muted">待完善</span>
              </template>
            </el-table-column>
            <el-table-column label="教室 / 进度" width="105">
              <template #default="{ row }">
                <template v-if="row.complete">{{ row.classroomName }}<br><span class="muted">{{ row.assignedCount }}/{{ row.needCount }}<template v-if="row.classroomCode"> · {{ row.classroomCode }}</template></span></template>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="88">
              <template #default="{ row }"><StatusTag :status="row.status" :label="row.statusLabel" /></template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.date-text {
  font-variant-numeric: tabular-nums;
}

.form-unit {
  margin-left: 8px;
  color: var(--ink-3);
  font-size: 13px;
}

.drawer-content {
  min-height: 200px;
}

.drawer-section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin: 22px 0 12px;
}

.drawer-section-head .el-button {
  flex-shrink: 0;
}
</style>

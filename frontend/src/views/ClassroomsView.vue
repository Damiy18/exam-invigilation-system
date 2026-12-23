<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { classroomApi } from '../api'
import { booleanText } from '../utils/format'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const allOptions = ref([])
const pagination = reactive({ page: 1, size: 10 })
const filters = reactive({
  keyword: '',
  roomType: '',
  building: '',
  borrowable: '',
  schedulable: ''
})

const roomTypeOptions = computed(() => {
  const values = new Set(allOptions.value.map((item) => item.roomType).filter(Boolean))
  return [...values].sort((a, b) => a.localeCompare(b, 'zh-CN'))
})

const buildingOptions = computed(() => {
  const values = new Set(allOptions.value.map((item) => item.building).filter(Boolean))
  return [...values].sort((a, b) => a.localeCompare(b, 'zh-CN'))
})

const pendingCapacityCount = computed(() =>
  allOptions.value.filter((item) => item.capacity == null).length
)

const detailVisible = ref(false)
const detail = ref(null)

const dialogVisible = ref(false)
const dialogMode = ref('create')
const editingId = ref(null)
const editingCode = ref('')
const saving = ref(false)
const formRef = ref(null)
const form = reactive({ name: '', capacity: 60, needCount: 2 })
const rules = {
  name: [{ required: true, message: '请输入教室名称', trigger: 'blur' }],
  capacity: [{ required: true, message: '请输入教室容量', trigger: 'change' }],
  needCount: [{ required: true, message: '请输入默认监考人数', trigger: 'change' }]
}

function buildingText(row) {
  if (!row?.building) return ''
  return row.floorNo ? `${row.building}楼${row.floorNo}层` : `${row.building}楼`
}

function secondaryLine(row) {
  const pieces = [
    row.code ? `编号 ${row.code}` : null,
    row.campus,
    buildingText(row)
  ].filter(Boolean)
  return pieces.length ? pieces.join(' · ') : '未填写场地来源信息'
}

async function loadFilterOptions() {
  try {
    allOptions.value = await classroomApi.options()
  } catch {
    allOptions.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const data = await classroomApi.page({
      page: pagination.page,
      size: pagination.size,
      keyword: filters.keyword.trim() || undefined,
      roomType: filters.roomType || undefined,
      building: filters.building || undefined,
      borrowable: filters.borrowable === '' ? undefined : filters.borrowable,
      schedulable: filters.schedulable === '' ? undefined : filters.schedulable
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
  filters.keyword = ''
  filters.roomType = ''
  filters.building = ''
  filters.borrowable = ''
  filters.schedulable = ''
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
  editingCode.value = ''
  Object.assign(form, { name: '', capacity: 60, needCount: 2 })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  editingCode.value = row.code || ''
  Object.assign(form, {
    name: row.name,
    capacity: row.capacity ?? null,
    needCount: row.needCount
  })
  dialogVisible.value = true
}

function openDetail(row) {
  detail.value = row
  detailVisible.value = true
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
      capacity: form.capacity,
      needCount: form.needCount
    }
    if (dialogMode.value === 'create') {
      await classroomApi.create(payload)
      ElMessage.success('教室信息已新增')
    } else {
      await classroomApi.update(editingId.value, payload)
      ElMessage.success('教室信息已更新')
    }
    dialogVisible.value = false
    await load()
  } catch {
    // 全局拦截器已提示
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除教室“${row.name}”吗？\n如果该教室已被考试场次引用，系统将禁止删除。`,
      '删除教室',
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
    const result = await classroomApi.remove(row.id)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await load()
  } catch {
    // 全局拦截器已提示
  }
}

onMounted(async () => {
  await Promise.all([loadFilterOptions(), load()])
})
</script>

<template>
  <div class="classrooms-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">教室管理</h2>
        <p class="page-description">维护教室容量与默认监考人数；已导入学校场地表的校区、类别、座位、借用与排课属性</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon><span>新增教室</span>
        </el-button>
      </div>
    </div>

    <div class="filter-panel">
      <el-form :model="filters" inline>
        <el-form-item label="关键字">
          <el-input
            v-model="filters.keyword"
            clearable
            placeholder="名称 / 编号 / 楼号 / 使用部门"
            style="width: 240px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="场地类别">
          <el-select v-model="filters.roomType" clearable filterable placeholder="全部类别" style="width: 135px">
            <el-option v-for="item in roomTypeOptions" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="楼号">
          <el-select v-model="filters.building" clearable filterable placeholder="全部楼号" style="width: 115px">
            <el-option v-for="item in buildingOptions" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="可借用">
          <el-select v-model="filters.borrowable" clearable placeholder="全部" style="width: 100px">
            <el-option label="是" value="true" />
            <el-option label="否" value="false" />
          </el-select>
        </el-form-item>
        <el-form-item label="可排课">
          <el-select v-model="filters.schedulable" clearable placeholder="全部" style="width: 100px">
            <el-option label="是" value="true" />
            <el-option label="否" value="false" />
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
          <h3 class="panel-title">教室列表 <span class="count">共 {{ total }} 间</span></h3>
          <div v-if="allOptions.length" class="import-hint">
            学校场地表已导入 {{ allOptions.length }} 间教室，原表未提供默认监考人数，已统一设为 2 人，可按学校要求逐间调整<template v-if="pendingCapacityCount > 0">；其中 <strong class="text-warning">{{ pendingCapacityCount }} 间容量待补充</strong></template>。
          </div>
        </div>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无符合条件的教室" style="width: 100%">
        <el-table-column label="教室 / 场地" min-width="200">
          <template #default="{ row }">
            <div class="cell-main room-name" :title="row.name">{{ row.name }}</div>
            <div class="cell-sub">{{ secondaryLine(row) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="场地类别" width="96">
          <template #default="{ row }">
            <span v-if="row.roomType">{{ row.roomType }}</span>
            <span v-else class="muted">未分类</span>
          </template>
        </el-table-column>
        <el-table-column label="座位情况" width="108">
          <template #default="{ row }">
            <div class="seat-main">{{ row.seatCount ?? '—' }}<span class="seat-unit"> 座</span></div>
            <div class="cell-sub">考试座位 {{ row.examSeatCount ?? '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="容量 / 监考" width="112">
          <template #default="{ row }">
            <div class="cell-main" :class="{ 'text-warning': row.capacity == null }">
              {{ row.capacity != null ? `${row.capacity} 人` : '待补充' }}
            </div>
            <div class="cell-sub">默认监考 {{ row.needCount }} 人</div>
          </template>
        </el-table-column>
        <el-table-column label="借用 / 排课" width="86" align="center">
          <template #default="{ row }">
            <div class="flag-line">
              <span class="flag-label">借用</span>
              <el-tag :type="row.borrowable === true ? 'success' : 'info'" effect="light" size="small">
                {{ booleanText(row.borrowable) }}
              </el-tag>
            </div>
            <div class="flag-line">
              <span class="flag-label">排课</span>
              <el-tag :type="row.schedulable === true ? 'success' : 'info'" effect="light" size="small">
                {{ booleanText(row.schedulable) }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="已引用" width="70" align="center">
          <template #default="{ row }">{{ row.examCount }} 场</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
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
          :page-sizes="[10, 20, 50, 100]"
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
      :title="dialogMode === 'create' ? '新增教室' : '编辑教室'"
      width="500px"
      :close-on-click-modal="false"
    >
      <div v-if="dialogMode === 'edit' && editingCode" class="dialog-tip">
        场地编号 {{ editingCode }} 来自学校场地表。此处只修改名称、容量与默认监考人数，学校场地的其他来源属性不会被覆盖。
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="教室名称" prop="name">
          <el-input v-model="form.name" maxlength="100" placeholder="例如：1206" />
        </el-form-item>
        <el-form-item label="教室容量" prop="capacity">
          <el-input-number v-model="form.capacity" :min="1" :max="9999" controls-position="right" style="width: 180px" />
          <span class="form-unit">人</span>
        </el-form-item>
        <el-form-item label="默认监考人数" prop="needCount">
          <el-input-number v-model="form.needCount" :min="1" :max="99" controls-position="right" style="width: 180px" />
          <span class="form-unit">人</span>
        </el-form-item>
      </el-form>
      <div v-if="dialogMode === 'edit' && !form.capacity" class="dialog-warning">
        这间教室在源表中没有可用的座位数，保存前请先补充教室容量。
      </div>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="教室详情" size="620px">
      <template v-if="detail">
        <div class="detail-top">
          <div>
            <h3 class="detail-name">{{ detail.name }}</h3>
            <div class="cell-sub">{{ secondaryLine(detail) }}</div>
          </div>
          <el-tag v-if="detail.capacity == null" type="warning" effect="light">容量待补充</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="场地编号">{{ detail.code || '—' }}</el-descriptions-item>
          <el-descriptions-item label="校区">{{ detail.campus || '—' }}</el-descriptions-item>
          <el-descriptions-item label="场地类别">{{ detail.roomType || '未分类' }}</el-descriptions-item>
          <el-descriptions-item label="场地二级类别">{{ detail.secondaryType || '—' }}</el-descriptions-item>
          <el-descriptions-item label="楼号">{{ detail.building || '—' }}</el-descriptions-item>
          <el-descriptions-item label="楼层号">{{ detail.floorNo || '—' }}</el-descriptions-item>
          <el-descriptions-item label="原始座位数">{{ detail.seatCount ?? '—' }} 人</el-descriptions-item>
          <el-descriptions-item label="原始考试座位数">{{ detail.examSeatCount ?? '—' }} 人</el-descriptions-item>
          <el-descriptions-item label="教室容量">{{ detail.capacity != null ? detail.capacity + ' 人' : '待补充' }}</el-descriptions-item>
          <el-descriptions-item label="默认监考人数">{{ detail.needCount }} 人</el-descriptions-item>
          <el-descriptions-item label="是否可借用">{{ booleanText(detail.borrowable) }}</el-descriptions-item>
          <el-descriptions-item label="是否可排课">{{ booleanText(detail.schedulable) }}</el-descriptions-item>
          <el-descriptions-item label="使用部门" :span="2">{{ detail.usingDepartment || '—' }}</el-descriptions-item>
          <el-descriptions-item label="托管部门" :span="2">{{ detail.ownerDepartment || '—' }}</el-descriptions-item>
          <el-descriptions-item label="场地备注信息" :span="2">{{ detail.remark || '—' }}</el-descriptions-item>
          <el-descriptions-item label="已引用考试场次" :span="2">{{ detail.examCount }} 场</el-descriptions-item>
        </el-descriptions>
        <div class="drawer-note">
          以上场地来源信息由学校场地表初始化导入；“教室容量”优先取原始座位数，缺失或为 0 时使用考试座位数补齐。
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.import-hint {
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 12px;
  line-height: 1.55;
}

.room-name {
  word-break: break-all;
}

.seat-main {
  color: #24364c;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.seat-unit {
  color: var(--ink-3);
  font-size: 11px;
}

.flag-line {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  line-height: 21px;
}

.flag-line .el-tag {
  min-width: 24px;
  height: 19px;
  padding: 0 5px;
  font-size: 11px;
}

.flag-label {
  color: var(--ink-3);
  font-size: 11px;
}

.form-unit {
  margin-left: 8px;
  color: var(--ink-3);
  font-size: 13px;
}

.dialog-warning {
  margin: -2px 0 12px 110px;
  color: var(--warning);
  font-size: 12px;
}

.detail-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 15px;
}

.detail-name {
  margin: 0 0 2px;
  color: #20324a;
  font-size: 18px;
  line-height: 1.4;
}

.drawer-note {
  margin-top: 14px;
  padding: 9px 11px;
  color: var(--ink-3);
  background: #f6f8fb;
  border: 1px solid #e6edf5;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.65;
}
</style>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { teacherApi } from '../api'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const pagination = reactive({ page: 1, size: 10 })
const filters = reactive({ name: '', dept: '' })

const dialogVisible = ref(false)
const dialogMode = ref('create')
const editingId = ref(null)
const saving = ref(false)
const formRef = ref(null)
const form = reactive({ name: '', dept: '', phone: '', title: '' })
const rules = {
  name: [{ required: true, message: '请输入教师姓名', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const data = await teacherApi.page({
      page: pagination.page,
      size: pagination.size,
      name: filters.name.trim() || undefined,
      dept: filters.dept.trim() || undefined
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
  filters.dept = ''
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
  Object.assign(form, { name: '', dept: '', phone: '', title: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  Object.assign(form, {
    name: row.name || '',
    dept: row.dept || '',
    phone: row.phone || '',
    title: row.title || ''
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
      dept: form.dept.trim() || null,
      phone: form.phone.trim() || null,
      title: form.title.trim() || null
    }
    if (dialogMode.value === 'create') {
      await teacherApi.create(payload)
      ElMessage.success('教师信息已新增')
    } else {
      await teacherApi.update(editingId.value, payload)
      ElMessage.success('教师信息已更新')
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
  let impact
  try {
    impact = await teacherApi.deleteImpact(row.id)
  } catch {
    return
  }
  const examNames = impact.affectedExams
    .slice(0, 3)
    .map((exam) => `《${exam.subject || '待编辑场次'}》`)
    .join('、')
  let message
  if (impact.assignmentCount > 0) {
    message = `教师“${row.name}”存在 ${impact.assignmentCount} 条监考安排，涉及 ${impact.affectedExamCount} 场考试`
      + (examNames ? `（${examNames}${impact.affectedExamCount > 3 ? ' 等' : ''}）` : '')
      + `。\n删除后将连带清理全部监考安排和 ${impact.leaveCount} 条请假记录`
      + (impact.chiefReplacementCount > 0 ? '，并自动递补主考' : '')
      + '。\n是否确认删除？'
  } else {
    message = `教师“${row.name}”暂无监考安排，删除后将同时清理 ${impact.leaveCount} 条请假记录。\n是否确认删除？`
  }
  try {
    await ElMessageBox.confirm(message, '删除教师', {
      type: 'warning',
      confirmButtonText: impact.assignmentCount > 0 ? '确认删除并清理' : '确认删除',
      cancelButtonText: '取消',
      customClass: 'multiline-confirm'
    })
  } catch {
    return
  }
  try {
    const result = await teacherApi.remove(row.id, true)
    ElMessage.success(result.message)
    if (rows.value.length === 1 && pagination.page > 1) pagination.page -= 1
    await load()
  } catch {
    // 全局拦截器已提示
  }
}

onMounted(load)
</script>

<template>
  <div class="teachers-page">
    <div class="page-heading">
      <div class="page-heading-main">
        <h2 class="page-title">教师管理</h2>
        <p class="page-description">维护教师基本信息；删除前会提示监考安排及请假记录的连带影响</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon><span>新增教师</span>
        </el-button>
      </div>
    </div>

    <div class="filter-panel">
      <el-form :model="filters" inline>
        <el-form-item label="教师姓名">
          <el-input
            v-model="filters.name"
            clearable
            placeholder="输入姓名"
            style="width: 180px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="所属院系">
          <el-input
            v-model="filters.dept"
            clearable
            placeholder="输入院系"
            style="width: 200px"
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
        <h3 class="panel-title">教师列表 <span class="count">共 {{ total }} 名</span></h3>
      </div>
      <el-table v-loading="loading" :data="rows" row-key="id" empty-text="暂无教师数据" style="width: 100%">
        <el-table-column label="教师姓名" width="120">
          <template #default="{ row }"><span class="cell-main">{{ row.name }}</span></template>
        </el-table-column>
        <el-table-column label="所属院系" min-width="160">
          <template #default="{ row }">{{ row.dept || '—' }}</template>
        </el-table-column>
        <el-table-column label="职称" width="100">
          <template #default="{ row }">{{ row.title || '—' }}</template>
        </el-table-column>
        <el-table-column label="联系电话" width="150">
          <template #default="{ row }">{{ row.phone || '—' }}</template>
        </el-table-column>
        <el-table-column label="监考安排" width="105" align="center">
          <template #default="{ row }">{{ row.assignmentCount }} 场</template>
        </el-table-column>
        <el-table-column label="请假记录" width="105" align="center">
          <template #default="{ row }">{{ row.leaveCount }} 条</template>
        </el-table-column>
        <el-table-column label="操作" width="135" fixed="right">
          <template #default="{ row }">
            <div class="inline-actions">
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
      :title="dialogMode === 'create' ? '新增教师' : '编辑教师'"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="教师姓名" prop="name">
          <el-input v-model="form.name" maxlength="50" placeholder="请输入教师姓名" />
        </el-form-item>
        <el-form-item label="所属院系">
          <el-input v-model="form.dept" maxlength="100" placeholder="例如：计算机学院" />
        </el-form-item>
        <el-form-item label="职称">
          <el-input v-model="form.title" maxlength="50" placeholder="例如：讲师、副教授" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="form.phone" maxlength="30" placeholder="请输入联系电话" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

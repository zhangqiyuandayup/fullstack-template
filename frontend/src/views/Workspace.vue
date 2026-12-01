<template>
  <div class="page">
    <!-- ===== 顶栏 ===== -->
    <header class="topbar">
      <div class="brand">
        <span class="logo">💰</span>
        <span class="title">校园经费管理系统</span>
      </div>
      <div class="user-area">
        <!-- 项目切换：一个成员可能属于多个项目，数据按项目隔离 -->
        <el-select
          v-if="!isAdmin"
          v-model="currentProjectId"
          size="small"
          style="width: 180px"
          @change="onProjectChange"
        >
          <el-option v-for="p in projects" :key="p.id" :label="p.name" :value="p.id" />
        </el-select>

        <el-tag :type="roleTagType" effect="dark" size="small">{{ roleText }}</el-tag>
        <span class="username">{{ user?.displayName }}</span>
        <el-button link type="primary" @click="handleLogout">登出</el-button>
      </div>
    </header>

    <main class="content">
      <!-- ===== 管理员视图：只有基础配置，没有业务数据 ===== -->
      <el-card v-if="isAdmin" class="admin-card">
        <h3 class="admin-title">基础配置</h3>
        <p class="admin-tip">
          按需求第 47 行，管理员<strong>不自动拥有业务查看、审批或结算权限</strong>，
          因此这里看不到经费与申请数据。管理员只负责准备账号。
        </p>
        <el-button type="primary" @click="openCreateMember">新建账号</el-button>
      </el-card>

      <!-- ===== 业务视图 ===== -->
      <template v-else>
        <FundCards :project="project" :sum-of-three="sumOfThree" :balanced="balanced" />

        <ApplicationTable
          :applications="applications"
          :loading="loading"
          :current-user="user"
          @create="openCreate"
          @refresh="loadAll"
          @edit="openEdit"
          @submit="doSubmit"
          @approve="doApprove"
          @reject="doReject"
          @settle="doSettle"
          @cancel="doCancel"
        />

        <p class="footnote">
          * 页面上的按钮是否显示，只影响操作体验；真正的权限校验在后端 Service 中。
          即使手动调用接口，越权操作也会被拒绝并返回 403。
        </p>
      </template>

      <!-- ===== 新建 / 编辑草稿 ===== -->
      <ApplicationFormDialog
        v-model="createVisible"
        :editing-id="editingId"
        :initial-purpose="createForm.purpose"
        :initial-amount="createForm.requestedAmount"
        :submitting="creating"
        @submit="handleCreate"
      />

      <!-- ===== 管理员：新建账号 ===== -->
      <CreateMemberDialog
        v-model="memberVisible"
        :projects="projects"
        :default-project-id="currentProjectId"
        :submitting="memberCreating"
        @submit="handleCreateMember"
      />
    </main>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { logout } from '../api/auth'
import { getProject, listProjects } from '../api/project'
import { createMember } from '../api/admin'
import {
  listApplications,
  createApplication,
  updateApplication,
  submitApplication,
  approveApplication,
  rejectApplication,
  cancelApplication,
  settleApplication
} from '../api/application'

import FundCards from '../components/FundCards.vue'
import ApplicationTable from '../components/ApplicationTable.vue'
import ApplicationFormDialog from '../components/ApplicationFormDialog.vue'
import CreateMemberDialog from '../components/CreateMemberDialog.vue'

const router = useRouter()

// ===== 基本状态 =====
const user = ref(JSON.parse(localStorage.getItem('loginUser') || 'null'))
const project = ref({})
const applications = ref([])
const loading = ref(false)

/** 项目列表与当前项目 */
const projects = ref([])
const currentProjectId = ref(null)

// ===== 弹窗状态 =====
const createVisible = ref(false)
const creating = ref(false)
const editingId = ref(null)
const createForm = ref({ purpose: '', requestedAmount: '' })

const memberVisible = ref(false)
const memberCreating = ref(false)

// ===== 角色显示 =====
const ROLE_TEXT = {
  MEMBER: '成员',
  TEACHER: '老师',
  FINANCE: '财务',
  ADMIN: '管理员'
}
const role = computed(() => user.value?.role)
const isAdmin = computed(() => role.value === 'ADMIN')
const roleText = computed(() => ROLE_TEXT[role.value] || role.value)
const roleTagType = computed(() => {
  const map = { MEMBER: 'primary', TEACHER: 'success', FINANCE: 'warning', ADMIN: 'danger' }
  return map[role.value] || 'info'
})

// ===== 守恒校验 =====
const sumOfThree = computed(
  () =>
    Number(project.value.available || 0) +
    Number(project.value.frozen || 0) +
    Number(project.value.used || 0)
)
const balanced = computed(
  () =>
    project.value.totalBudget != null &&
    Math.abs(sumOfThree.value - Number(project.value.totalBudget)) < 0.005
)

// ===== 数据加载 =====

async function loadProjects() {
  projects.value = (await listProjects()) || []
  if (currentProjectId.value == null && projects.value.length > 0) {
    currentProjectId.value = projects.value[0].id
  }
}

async function loadProject() {
  if (currentProjectId.value == null) return
  project.value = (await getProject(currentProjectId.value)) || {}
}

async function loadApplications() {
  if (currentProjectId.value == null) return
  applications.value = (await listApplications(currentProjectId.value)) || []
}

/**
 * 管理员不请求业务数据（他不在项目里，请求会 403），只加载项目列表。
 */
async function loadAll() {
  loading.value = true
  try {
    await loadProjects()
    if (isAdmin.value) return
    await Promise.all([loadProject(), loadApplications()])
  } finally {
    loading.value = false
  }
}

async function onProjectChange() {
  applications.value = []
  await loadAll()
}

// ===== 新建 / 编辑草稿 =====

function openCreate() {
  editingId.value = null
  createForm.value = { purpose: '', requestedAmount: '' }
  createVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  createForm.value = {
    purpose: row.purpose,
    requestedAmount: String(row.requestedAmount)
  }
  createVisible.value = true
}

async function handleCreate({ purpose, requestedAmount }) {
  creating.value = true
  try {
    if (editingId.value) {
      await updateApplication(editingId.value, { purpose, requestedAmount })
      ElMessage.success(`申请单 #${editingId.value} 已保存`)
    } else {
      const newId = await createApplication({
        projectId: currentProjectId.value,
        purpose,
        requestedAmount
      })
      ElMessage.success(`已创建申请单 #${newId}（草稿）`)
    }
    createVisible.value = false
    await loadAll()
  } catch (e) {
    // 错误提示由 request.js 的拦截器统一处理
  } finally {
    creating.value = false
  }
}

// ===== 管理员建账号 =====

function openCreateMember() {
  memberVisible.value = true
}

async function handleCreateMember(payload) {
  memberCreating.value = true
  try {
    const newId = await createMember(payload)
    ElMessage.success(`已创建账号 #${newId}，可以用 ${payload.username} 登录了`)
    memberVisible.value = false
  } catch (e) {
    // 错误提示由拦截器统一处理
  } finally {
    memberCreating.value = false
  }
}

// ===== 五个业务操作 =====

function money(v) {
  return v == null ? '—' : Number(v).toFixed(2)
}

async function doSubmit(row) {
  try {
    await ElMessageBox.confirm(
      `确认提交申请单 #${row.id}（${row.purpose}，${money(row.requestedAmount)} 元）？\n` +
        `提交后 ${money(row.requestedAmount)} 元将从"可用"转入"冻结"。`,
      '提交申请',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await submitApplication(row.id)
  ElMessage.success('提交成功')
  await loadAll()
}

async function doApprove(row) {
  let input
  try {
    input = await ElMessageBox.prompt(
      `申请金额 ${money(row.requestedAmount)} 元。请输入批准金额（可减额，但不能超过申请额）：`,
      '批准申请',
      {
        inputValue: String(row.requestedAmount),
        inputPattern: /^\d+(\.\d{1,2})?$/,
        inputErrorMessage: '请输入数字，最多两位小数'
      }
    )
  } catch {
    return
  }
  await approveApplication(row.id, input.value)
  ElMessage.success('批准成功')
  await loadAll()
}

async function doReject(row) {
  let input
  try {
    input = await ElMessageBox.prompt('请填写拒绝原因（必填）：', '拒绝申请', {
      inputValidator: (v) => (v && v.trim() ? true : '原因不能为空')
    })
  } catch {
    return
  }
  await rejectApplication(row.id, input.value)
  ElMessage.success('已拒绝')
  await loadAll()
}

async function doCancel(row) {
  let input
  try {
    input = await ElMessageBox.prompt('请填写取消原因（必填）：', '取消申请', {
      inputValidator: (v) => (v && v.trim() ? true : '原因不能为空')
    })
  } catch {
    return
  }
  await cancelApplication(row.id, input.value)
  ElMessage.success('已取消')
  await loadAll()
}

async function doSettle(row) {
  let input
  try {
    input = await ElMessageBox.prompt(
      `批准金额 ${money(row.approvedAmount)} 元。请输入实际花费（可以是 0）：`,
      '登记结算',
      {
        inputValue: String(row.approvedAmount),
        inputPattern: /^\d+(\.\d{1,2})?$/,
        inputErrorMessage: '请输入数字，最多两位小数'
      }
    )
  } catch {
    return
  }
  await settleApplication(row.id, input.value)
  ElMessage.success('结算成功')
  await loadAll()
}

// ===== 登出 =====

async function handleLogout() {
  try {
    await logout()
  } catch {
    // 后端失败也要清本地
  }
  localStorage.removeItem('loginUser')
  ElMessage.success('已登出')
  router.push('/login')
}

onMounted(loadAll)
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: #f5f7fa;
}

.topbar {
  height: 56px;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.brand {
  display: flex;
  align-items: center;
  gap: 8px;
}
.logo {
  font-size: 20px;
}
.title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
}
.username {
  font-size: 14px;
  color: #606266;
}

.content {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px 24px 40px;
}

.admin-card {
  margin-top: 8px;
}
.admin-title {
  margin: 0 0 8px;
  font-size: 16px;
  color: #303133;
}
.admin-tip {
  margin: 0 0 16px;
  font-size: 13px;
  line-height: 1.8;
  color: #606266;
}

.footnote {
  margin-top: 16px;
  font-size: 12px;
  color: #909399;
  line-height: 1.7;
}
</style>

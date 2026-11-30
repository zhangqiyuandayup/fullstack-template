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
          <el-option
            v-for="p in projects"
            :key="p.id"
            :label="p.name"
            :value="p.id"
          />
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
      <template v-if="!isAdmin">
      <!-- ===== 经费看板 ===== -->
      <section class="cards">
        <el-card shadow="hover" class="card">
          <div class="card-label">总预算</div>
          <div class="card-value primary">{{ money(project.totalBudget) }}</div>
          <div class="card-unit">元</div>
        </el-card>
        <el-card shadow="hover" class="card">
          <div class="card-label">可用</div>
          <div class="card-value success">{{ money(project.available) }}</div>
          <div class="card-unit">元</div>
        </el-card>
        <el-card shadow="hover" class="card">
          <div class="card-label">冻结</div>
          <div class="card-value warning">{{ money(project.frozen) }}</div>
          <div class="card-unit">元</div>
        </el-card>
        <el-card shadow="hover" class="card">
          <div class="card-label">已使用</div>
          <div class="card-value info">{{ money(project.used) }}</div>
          <div class="card-unit">元</div>
        </el-card>
      </section>

      <!-- 守恒校验：答辩时可直接指这一行 -->
      <el-alert
        v-if="project.id"
        :type="balanced ? 'success' : 'error'"
        :closable="false"
        show-icon
        class="balance-tip"
      >
        可用 {{ money(project.available) }} + 冻结 {{ money(project.frozen) }} + 已用
        {{ money(project.used) }} =
        <b>{{ money(sumOfThree) }}</b>
        ，总预算 {{ money(project.totalBudget) }}
        <b>{{ balanced ? '✔ 守恒成立' : '✘ 金额异常' }}</b>
      </el-alert>

      <!-- ===== 申请列表 ===== -->
      <el-card class="table-card">
        <template #header>
          <div class="table-header">
            <span>申请列表</span>
            <div>
              <el-button type="primary" size="small" @click="openCreate">新建申请</el-button>
              <el-button size="small" @click="loadAll">刷新</el-button>
            </div>
          </div>
        </template>

        <el-table :data="applications" v-loading="loading" stripe style="width: 100%">
          <el-table-column prop="id" label="单号" width="70" />
          <el-table-column prop="purpose" label="用途" min-width="140" show-overflow-tooltip />
          <el-table-column label="申请额" width="110" align="right">
            <template #default="{ row }">{{ money(row.requestedAmount) }}</template>
          </el-table-column>
          <el-table-column label="批准额" width="110" align="right">
            <template #default="{ row }">{{ moneyOrDash(row.approvedAmount) }}</template>
          </el-table-column>
          <el-table-column label="结算额" width="110" align="right">
            <template #default="{ row }">{{ moneyOrDash(row.settledAmount) }}</template>
          </el-table-column>

          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">
                {{ statusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="操作" min-width="280">
            <template #default="{ row }">
              <el-button
                v-if="canSubmit(row)"
                size="small"
                @click="openEdit(row)"
              >编辑</el-button>

              <el-button
                v-if="canSubmit(row)"
                size="small"
                type="primary"
                @click="doSubmit(row)"
              >提交</el-button>

              <el-button
                v-if="canApprove(row)"
                size="small"
                type="success"
                @click="doApprove(row)"
              >批准</el-button>

              <el-button
                v-if="canApprove(row)"
                size="small"
                type="danger"
                plain
                @click="doReject(row)"
              >拒绝</el-button>

              <el-button
                v-if="canSettle(row)"
                size="small"
                type="warning"
                @click="doSettle(row)"
              >结算</el-button>

              <el-button
                v-if="canCancel(row)"
                size="small"
                @click="doCancel(row)"
              >取消</el-button>

              <span v-if="!hasAnyAction(row)" class="no-action">—</span>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="!loading && applications.length === 0" class="empty">
          暂无申请单
        </div>
      </el-card>

      <!-- ===== 新建 / 编辑草稿对话框 ===== -->
      <el-dialog v-model="createVisible" :title="editingId ? '编辑草稿' : '新建申请'" width="460px">
        <el-form :model="createForm" label-width="80px">
          <el-form-item label="用途">
            <el-input
              v-model="createForm.purpose"
              placeholder="例如：采购传感器"
              maxlength="200"
              show-word-limit
            />
          </el-form-item>
          <el-form-item label="申请金额">
            <el-input v-model="createForm.requestedAmount" placeholder="例如：120.00">
              <template #append>元</template>
            </el-input>
          </el-form-item>
        </el-form>
        <p class="dialog-tip">
          草稿<strong>不占用经费</strong>；点"提交"后才从可用转入冻结。
          <span v-if="editingId">提交后就不能再改用途和金额了。</span>
        </p>
        <template #footer>
          <el-button @click="createVisible = false">取消</el-button>
          <el-button type="primary" :loading="creating" @click="handleCreate">
            {{ editingId ? '保存' : '创建' }}
          </el-button>
        </template>
      </el-dialog>

      <!-- 提示：前端按钮只是"显示与否"，真正的权限在后端 -->
      <p class="footnote">
        * 页面上的按钮是否显示，只影响操作体验；真正的权限校验在后端 Service 中。
        即使手动调用接口，越权操作也会被拒绝并返回 403。
      </p>
      </template>

      <!-- ===== 管理员：新建账号对话框 ===== -->
      <el-dialog v-model="memberVisible" title="新建账号" width="480px">
        <el-form :model="memberForm" label-width="90px">
          <el-form-item label="用户名">
            <el-input v-model="memberForm.username" placeholder="字母开头，3~20 位" />
          </el-form-item>
          <el-form-item label="姓名">
            <el-input v-model="memberForm.displayName" placeholder="例如：张三" />
          </el-form-item>
          <el-form-item label="初始密码">
            <el-input v-model="memberForm.password" placeholder="至少 6 位" show-password />
          </el-form-item>
          <el-form-item label="角色">
            <el-select v-model="memberForm.role" style="width: 100%">
              <el-option label="成员（MEMBER）" value="MEMBER" />
              <el-option label="老师（TEACHER）" value="TEACHER" />
              <el-option label="财务（FINANCE）" value="FINANCE" />
              <el-option label="管理员（ADMIN）" value="ADMIN" />
            </el-select>
          </el-form-item>
          <el-form-item label="加入项目">
            <el-select v-model="memberForm.projectId" style="width: 100%">
              <el-option
                v-for="p in projects"
                :key="p.id"
                :label="p.name"
                :value="p.id"
              />
            </el-select>
          </el-form-item>
        </el-form>
        <p class="dialog-tip">
          新账号会同时加入所选项目，否则登录后看不到任何数据。
          密码以 BCrypt 哈希存入数据库，不会保存明文。
        </p>
        <template #footer>
          <el-button @click="memberVisible = false">取消</el-button>
          <el-button type="primary" :loading="memberCreating" @click="handleCreateMember">
            创建
          </el-button>
        </template>
      </el-dialog>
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

const router = useRouter()

const user = ref(JSON.parse(localStorage.getItem('loginUser') || 'null'))
const project = ref({})
const applications = ref([])
const loading = ref(false)

/** 项目列表与当前项目 */
const projects = ref([])
const currentProjectId = ref(null)

/** 管理员建账号 */
const memberVisible = ref(false)
const memberCreating = ref(false)
const memberForm = ref({
  username: '',
  displayName: '',
  password: '',
  role: 'MEMBER',
  projectId: null
})

/** 新建 / 编辑草稿对话框；editingId 为 null 表示新建 */
const createVisible = ref(false)
const creating = ref(false)
const editingId = ref(null)
const createForm = ref({ purpose: '', requestedAmount: '' })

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

async function handleCreate() {
  const purpose = createForm.value.purpose?.trim()
  const amount = createForm.value.requestedAmount

  if (!purpose) {
    ElMessage.warning('请填写用途')
    return
  }
  if (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0) {
    ElMessage.warning('请填写大于 0 的金额，最多两位小数')
    return
  }

  creating.value = true
  try {
    if (editingId.value) {
      // 编辑草稿：只能改用途与金额
      await updateApplication(editingId.value, {
        purpose,
        requestedAmount: Number(amount)
      })
      ElMessage.success(`申请单 #${editingId.value} 已保存`)
    } else {
      const newId = await createApplication({
        projectId: currentProjectId.value,
        purpose,
        requestedAmount: Number(amount)
      })
      ElMessage.success(`已创建申请单 #${newId}（草稿）`)
    }
    createVisible.value = false
    await loadAll()
  } catch (e) {
    // 错误提示由拦截器统一处理
  } finally {
    creating.value = false
  }
}

// ===== 金额与状态显示 =====

/** 金额格式化：null 显示破折号，0 显示 0.00 —— 两者业务含义不同 */
const money = (v) => (v == null ? '—' : Number(v).toFixed(2))
const moneyOrDash = (v) => (v == null ? '—' : Number(v).toFixed(2))

const STATUS_TEXT = {
  DRAFT: '草稿',
  PENDING_L1: '待审批',
  APPROVED: '已批准',
  REJECTED: '已拒绝',
  CANCELED: '已取消',
  SETTLED: '已结算'
}
const STATUS_TYPE = {
  DRAFT: 'info',
  PENDING_L1: 'warning',
  APPROVED: 'primary',
  REJECTED: 'danger',
  CANCELED: 'info',
  SETTLED: 'success'
}
const statusText = (s) => STATUS_TEXT[s] || s
const statusType = (s) => STATUS_TYPE[s] || 'info'

const ROLE_TEXT = {
  MEMBER: '成员',
  TEACHER: '老师',
  FINANCE: '财务',
  ADMIN: '管理员'
}
const roleText = computed(() => ROLE_TEXT[user.value?.role] || user.value?.role)
const roleTagType = computed(() => {
  const map = { MEMBER: 'primary', TEACHER: 'success', FINANCE: 'warning', ADMIN: 'danger' }
  return map[user.value?.role] || 'info'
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

// ===== 按钮可见性（前端体验层，后端才是真权限）=====

const isSelf = (row) => row.applicantId === user.value?.id
const role = computed(() => user.value?.role)
const isAdmin = computed(() => role.value === 'ADMIN')

// ===== 管理员：建账号 =====

function openCreateMember() {
  memberForm.value = {
    username: '',
    displayName: '',
    password: '',
    role: 'MEMBER',
    projectId: currentProjectId.value ?? projects.value[0]?.id ?? null
  }
  memberVisible.value = true
}

async function handleCreateMember() {
  const f = memberForm.value
  if (!f.username?.trim()) {
    ElMessage.warning('请填写用户名')
    return
  }
  if (!f.displayName?.trim()) {
    ElMessage.warning('请填写姓名')
    return
  }
  if (!f.password || f.password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  if (!f.projectId) {
    ElMessage.warning('请选择要加入的项目')
    return
  }

  memberCreating.value = true
  try {
    const newId = await createMember({
      username: f.username.trim(),
      displayName: f.displayName.trim(),
      password: f.password,
      role: f.role,
      projectId: f.projectId
    })
    ElMessage.success(`已创建账号 #${newId}，可以用 ${f.username} 登录了`)
    memberVisible.value = false
  } catch (e) {
    // 错误提示由拦截器统一处理
  } finally {
    memberCreating.value = false
  }
}

const canSubmit = (row) => row.status === 'DRAFT' && isSelf(row)
const canCancel = (row) =>
  isSelf(row) && (row.status === 'PENDING_L1' || row.status === 'APPROVED')
const canApprove = (row) =>
  role.value === 'TEACHER' && row.status === 'PENDING_L1' && !isSelf(row)
const canSettle = (row) => role.value === 'FINANCE' && row.status === 'APPROVED'

const hasAnyAction = (row) =>
  canSubmit(row) || canApprove(row) || canSettle(row) || canCancel(row)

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
 * 管理员不请求业务数据（他不在项目里，请求会被 403），
 * 只加载项目列表，供建账号时选择项目。
 */
async function loadAll() {
  loading.value = true
  try {
    if (isAdmin.value) {
      await loadProjects()
      return
    }
    await loadProjects()
    await Promise.all([loadProject(), loadApplications()])
  } finally {
    loading.value = false
  }
}

/** 切换项目后重新加载该项目的经费与申请 */
async function onProjectChange() {
  applications.value = []
  await loadAll()
}

// ===== 五个操作 =====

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

/* 顶栏 */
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

/* 经费卡片 */
.cards {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
@media (max-width: 900px) {
  .cards {
    grid-template-columns: repeat(2, 1fr);
  }
}
.card {
  text-align: center;
}
.card-label {
  font-size: 13px;
  color: #909399;
  margin-bottom: 8px;
}
.card-value {
  font-size: 26px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
.card-value.primary {
  color: #409eff;
}
.card-value.success {
  color: #67c23a;
}
.card-value.warning {
  color: #e6a23c;
}
.card-value.info {
  color: #909399;
}
.card-unit {
  font-size: 12px;
  color: #c0c4cc;
  margin-top: 4px;
}

.balance-tip {
  margin-top: 16px;
}

.table-card {
  margin-top: 16px;
}
.table-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.no-action {
  color: #c0c4cc;
}
.empty {
  padding: 24px;
  text-align: center;
  color: #909399;
  font-size: 13px;
}
.dialog-tip {
  margin: 0;
  padding: 8px 12px;
  background: #f4f4f5;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.7;
  color: #606266;
}
.footnote {
  margin-top: 16px;
  font-size: 12px;
  color: #909399;
  line-height: 1.7;
}
</style>

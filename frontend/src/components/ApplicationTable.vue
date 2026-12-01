<template>
  <el-card class="table-card">
    <template #header>
      <div class="table-header">
        <span>申请列表</span>
        <div>
          <el-button type="primary" size="small" @click="emit('create')">新建申请</el-button>
          <el-button size="small" @click="emit('refresh')">刷新</el-button>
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
        <template #default="{ row }">{{ money(row.approvedAmount) }}</template>
      </el-table-column>
      <el-table-column label="结算额" width="110" align="right">
        <template #default="{ row }">{{ money(row.settledAmount) }}</template>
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
          <el-button v-if="canEdit(row)" size="small" @click="emit('edit', row)">编辑</el-button>
          <el-button v-if="canEdit(row)" size="small" type="primary" @click="emit('submit', row)">提交</el-button>
          <el-button v-if="canApprove(row)" size="small" type="success" @click="emit('approve', row)">批准</el-button>
          <el-button v-if="canApprove(row)" size="small" type="danger" plain @click="emit('reject', row)">拒绝</el-button>
          <el-button v-if="canSettle(row)" size="small" type="warning" @click="emit('settle', row)">结算</el-button>
          <el-button v-if="canCancel(row)" size="small" @click="emit('cancel', row)">取消</el-button>

          <span v-if="!hasAnyAction(row)" class="no-action">—</span>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && applications.length === 0" class="empty">
      暂无申请单
    </div>
  </el-card>
</template>

<script setup>
import { computed } from 'vue'

/**
 * 申请列表组件。
 *
 * 负责两件事：把申请单渲染成表格；按"角色 + 状态 + 是否本人"决定显示哪些按钮。
 *
 * 注意：按钮只是**显示层**。即使把按钮藏掉，直接调接口仍会被后端拦下，
 * 真正的权限校验在 ApplicationService 里。
 */
const props = defineProps({
  applications: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  currentUser: { type: Object, default: () => ({}) }
})

const emit = defineEmits([
  'create', 'refresh', 'edit', 'submit',
  'approve', 'reject', 'settle', 'cancel'
])

/** 金额格式化：null 显示破折号，0 显示 0.00 —— 两者业务含义不同 */
const money = (v) => (v == null ? '—' : Number(v).toFixed(2))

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

const role = computed(() => props.currentUser?.role)
const isSelf = (row) => row.applicantId === props.currentUser?.id

const canEdit = (row) => row.status === 'DRAFT' && isSelf(row)
const canCancel = (row) =>
  isSelf(row) && (row.status === 'PENDING_L1' || row.status === 'APPROVED')
const canApprove = (row) =>
  role.value === 'TEACHER' && row.status === 'PENDING_L1' && !isSelf(row)
const canSettle = (row) => role.value === 'FINANCE' && row.status === 'APPROVED'

const hasAnyAction = (row) =>
  canEdit(row) || canApprove(row) || canSettle(row) || canCancel(row)
</script>

<style scoped>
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
</style>

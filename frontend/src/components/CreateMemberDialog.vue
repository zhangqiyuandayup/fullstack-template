<template>
  <el-dialog
    :model-value="modelValue"
    title="新建账号"
    width="480px"
    @update:model-value="(v) => emit('update:modelValue', v)"
  >
    <el-form :model="form" label-width="90px">
      <el-form-item label="用户名">
        <el-input v-model="form.username" placeholder="字母开头，3~20 位" />
      </el-form-item>
      <el-form-item label="姓名">
        <el-input v-model="form.displayName" placeholder="例如：张三" />
      </el-form-item>
      <el-form-item label="初始密码">
        <el-input v-model="form.password" placeholder="至少 6 位" show-password />
      </el-form-item>
      <el-form-item label="角色">
        <el-select v-model="form.role" style="width: 100%">
          <el-option label="成员（MEMBER）" value="MEMBER" />
          <el-option label="老师（TEACHER）" value="TEACHER" />
          <el-option label="财务（FINANCE）" value="FINANCE" />
          <el-option label="管理员（ADMIN）" value="ADMIN" />
        </el-select>
      </el-form-item>
      <el-form-item label="加入项目">
        <el-select v-model="form.projectId" style="width: 100%">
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
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">创建</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

/**
 * 管理员建账号的对话框。
 *
 * 只有管理员能看到入口；提交后由父组件调用 POST /api/admin/members。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  projects: { type: Array, default: () => [] },
  defaultProjectId: { type: Number, default: null },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'submit'])

const form = ref({
  username: '',
  displayName: '',
  password: '',
  role: 'MEMBER',
  projectId: null
})

// 每次打开时重置，并默认选中当前项目
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.value = {
        username: '',
        displayName: '',
        password: '',
        role: 'MEMBER',
        projectId: props.defaultProjectId ?? props.projects[0]?.id ?? null
      }
    }
  }
)

function handleSubmit() {
  const f = form.value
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

  emit('submit', {
    username: f.username.trim(),
    displayName: f.displayName.trim(),
    password: f.password,
    role: f.role,
    projectId: f.projectId
  })
}
</script>

<style scoped>
.dialog-tip {
  margin: 0;
  padding: 8px 12px;
  background: #f4f4f5;
  border-radius: 4px;
  font-size: 12px;
  line-height: 1.7;
  color: #606266;
}
</style>

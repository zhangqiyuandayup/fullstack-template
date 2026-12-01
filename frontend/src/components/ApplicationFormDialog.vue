<template>
  <el-dialog
    :model-value="modelValue"
    :title="editingId ? '编辑草稿' : '新建申请'"
    width="460px"
    @update:model-value="(v) => emit('update:modelValue', v)"
  >
    <el-form :model="form" label-width="80px">
      <el-form-item label="用途">
        <el-input
          v-model="form.purpose"
          placeholder="例如：采购传感器"
          maxlength="200"
          show-word-limit
        />
      </el-form-item>
      <el-form-item label="申请金额">
        <el-input v-model="form.requestedAmount" placeholder="例如：120.00">
          <template #append>元</template>
        </el-input>
      </el-form-item>
    </el-form>

    <p class="dialog-tip">
      草稿<strong>不占用经费</strong>；点"提交"后才从可用转入冻结。
      <span v-if="editingId">提交后就不能再改用途和金额了。</span>
    </p>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">
        {{ editingId ? '保存' : '创建' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

/**
 * 新建 / 编辑草稿的对话框。
 *
 * 自己不调接口：校验通过后把数据 emit 出去，由父组件决定调创建还是修改接口。
 * 这样同一个对话框能服务两种场景，不用写两遍。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  editingId: { type: Number, default: null },
  initialPurpose: { type: String, default: '' },
  initialAmount: { type: [String, Number], default: '' },
  submitting: { type: Boolean, default: false }
})

const emit = defineEmits(['update:modelValue', 'submit'])

const form = ref({ purpose: '', requestedAmount: '' })

// 每次打开时用传入的初始值填充（编辑时预填，新建时清空）
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.value = {
        purpose: props.initialPurpose ?? '',
        requestedAmount:
          props.initialAmount == null || props.initialAmount === ''
            ? ''
            : String(props.initialAmount)
      }
    }
  }
)

function handleSubmit() {
  const purpose = form.value.purpose?.trim()
  const amount = form.value.requestedAmount

  if (!purpose) {
    ElMessage.warning('请填写用途')
    return
  }
  if (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0) {
    ElMessage.warning('请填写大于 0 的金额，最多两位小数')
    return
  }

  emit('submit', { purpose, requestedAmount: Number(amount) })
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

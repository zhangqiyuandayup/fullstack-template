<template>
  <div>
    <!-- 四张经费卡片 -->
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

    <!-- 守恒校验：演示时可直接指这一行 -->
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
  </div>
</template>

<script setup>
/**
 * 经费看板：四个金额卡片 + 守恒提示条。
 *
 * 只负责显示，不负责取数——数据由父组件加载后通过 props 传入。
 * 这样"显示"和"取数"分开，改动互不影响。
 */
defineProps({
  project: { type: Object, default: () => ({}) },
  sumOfThree: { type: Number, default: 0 },
  balanced: { type: Boolean, default: false }
})

/** 金额格式化：null 显示破折号，0 显示 0.00 —— 两者业务含义不同 */
const money = (v) => (v == null ? '—' : Number(v).toFixed(2))
</script>

<style scoped>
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
</style>

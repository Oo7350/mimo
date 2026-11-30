<template>
  <div class="page-header">
    <div class="page-header__main">
      <h1 class="page-header__title">
        <slot name="title">{{ title }}</slot>
      </h1>
      <p v-if="$slots.subtitle || subtitle" class="page-header__subtitle">
        <slot name="subtitle">{{ subtitle }}</slot>
      </p>
    </div>
    <div v-if="$slots.action" class="page-header__action">
      <slot name="action" />
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  title?: string
  subtitle?: string
}>()
</script>

<style scoped lang="scss">
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
  gap: 20px;

  &__main { flex: 1; }

  &__title {
    font-size: 24px;
    font-weight: 750;
    color: var(--text-primary);
    letter-spacing: -0.5px;
    line-height: 1.2;
  }

  &__subtitle {
    margin-top: 6px;
    font-size: 13.5px;
    color: var(--text-secondary);
    line-height: 1.5;
  }

  &__action {
    /* v2.22.5：这里原来是 `display: block`，两个按钮之间没有任何间距——
       项目列表页「生成示例数据」和「创建项目」直接贴在一起（探针量到 0px）。
       改成 flex + 8px 栅格，顺便让放两个以上按钮时也能自动折行。 */
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: flex-end;
    gap: var(--space-2);
    flex-shrink: 0;

    /* 相邻 el-button 的 12px 默认外边距在这里会和 gap 叠加，抵掉 */
    :deep(.el-button + .el-button) { margin-left: 0; }

    .el-button--primary {
      border-radius: var(--radius-sm);
      font-weight: 600;
    }
  }
}
</style>

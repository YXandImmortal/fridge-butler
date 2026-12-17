<template>
  <button
      type="button"
      class="custom-trigger"
      :aria-label="ariaLabel"
      :aria-expanded="ariaExpanded"
      :aria-haspopup="ariaHaspopup"
      :title="title"
      :disabled="disabled"
      @click="emit('click', $event)"
  >
    <slot/>
  </button>
</template>

<script setup lang="ts">
withDefaults(defineProps<{
  /** 无障碍名称 */
  ariaLabel?: string
  /** 展开态，配合弹层使用 */
  ariaExpanded?: boolean
  /** 弹层类型，如 menu / dialog */
  ariaHaspopup?: 'menu' | 'dialog' | 'listbox' | 'tree' | 'grid' | 'true' | 'false'
  /** 悬停提示 */
  title?: string
  disabled?: boolean
}>(), {
  // 不传时保持 undefined，避免布尔 prop 被强制成 false 而渲染出 aria-expanded="false"
  ariaExpanded: undefined
})

const emit = defineEmits<{
  (e: 'click', event: MouseEvent): void
}>()
</script>

<style scoped lang="scss">
/* 裸触发按钮：用于弹层引用等场景，外观由调用方覆盖 */
.custom-trigger {
  display: inline-flex;
  align-items: center;
  padding: 0;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font: inherit;
  color: inherit;
  cursor: pointer;
}

.custom-trigger:disabled {
  cursor: not-allowed;
}

.custom-trigger:focus-visible {
  outline: 2px solid var(--primary-color);
  outline-offset: 2px;
}
</style>

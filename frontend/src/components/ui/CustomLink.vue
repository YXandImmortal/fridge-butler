<template>
  <a
      class="custom-link"
      :href="href"
      :target="target"
      :rel="rel"
  >
    <slot/>
  </a>
</template>

<script setup lang="ts">
withDefaults(defineProps<{
  /** 跳转地址 */
  href: string
  /** 打开方式，默认新窗口 */
  target?: string
  /** 关联关系，默认外链安全写法 */
  rel?: string
}>(), {
  target: '_blank',
  rel: 'noopener noreferrer'
})
</script>

<style scoped lang="scss">
/* 样式沿用重构前页脚的 a 标签（.font-link） */
.custom-link {
  color: var(--primary-color);
  text-decoration: none;
  font-weight: 500;
  transition: all 0.3s ease;
  position: relative;
  padding-bottom: 2px;
}

.custom-link::after {
  content: '';
  position: absolute;
  bottom: 0;
  left: 0;
  width: 0;
  height: 2px;
  background: linear-gradient(90deg, var(--primary-color), var(--success-color));
  transition: width 0.3s ease;
  border-radius: 1px;
}

.custom-link:hover {
  color: var(--primary-dark);
}

.custom-link:hover::after {
  width: 100%;
}
</style>

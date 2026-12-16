<template>
  <div class="search-bar-wrapper">
    <div class="search-input-group">
      <CustomInput
          :model-value="modelValue"
          @update:model-value="$emit('update:modelValue', $event)"
          :placeholder="placeholder"
          variant="search"
          clearable
          size="large"
          @keyup.enter="handleSearch"
          @clear="handleClear"
          class="search-input"
      />
      <CustomButton type="primary" @click="handleSearch" size="large" class="search-btn">
        <i class="iconfont icon-search"/>
      </CustomButton>
    </div>
    <slot/>
  </div>
</template>

<script setup lang="ts">
import CustomButton from '../ui/CustomButton.vue'
import CustomInput from '../ui/CustomInput.vue'

defineProps({
  modelValue: {
    type: String,
    default: ''
  },
  placeholder: {
    type: String,
    default: '搜索'
  }
})

const emit = defineEmits(['update:modelValue', 'search', 'clear'])

const handleSearch = () => {
  emit('search')
}

const handleClear = () => {
  emit('clear')
}
</script>

<style scoped lang="scss">
.search-bar-wrapper {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.search-input-group {
  display: flex;
  flex: 1;
  min-width: 180px;
  align-items: center;
}

/* 按钮：只保留右侧圆角，左侧贴合输入框 */
.search-input-group .search-btn {
  border-radius: 0 var(--radius-md) var(--radius-md) 0;
}

/* 按钮悬浮时取消上浮效果，保持与输入框贴合 */
.search-input-group .search-btn:hover:not(:disabled) {
  transform: none;
  box-shadow: none;
}

.iconfont.icon-search {
  font-size: 24px;
}

@media (max-width: 480px) {
  .search-bar-wrapper {
    align-items: stretch;
    gap: var(--space-3);
  }

  .search-input-group {
    flex: 1 0 100%;
    width: 100%;
    min-width: 0;
  }

  .search-input {
    flex: 1;
    min-width: 0;
  }

  .search-btn {
    flex-shrink: 0;
    width: 48px;
  }

  .search-bar-wrapper > :deep(.custom-select),
  .search-bar-wrapper > :deep(.custom-date-picker),
  .search-bar-wrapper > :deep(.sort-control-wrapper) {
    width: 100%;
    min-width: 0;
    max-width: 100%;
  }

  .search-bar-wrapper > :deep(.custom-date-picker) {
    width: 100% !important;
  }
}
</style>

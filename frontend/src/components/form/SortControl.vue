<template>
  <div class="sort-control-wrapper">
    <div class="sort-control-group">
      <CustomSelect
          :model-value="field"
          @update:model-value="handleFieldChange"
          :options="fieldOptions"
          placeholder="排序条件"
          size="large"
          variant="search"
          class="sort-select"
      />
      <CustomButton type="primary" @click="handleToggleOrder" size="large" class="sort-btn">
        {{ orderLabel }}
      </CustomButton>
    </div>
  </div>
</template>

<script setup lang="ts">
import type {PropType} from 'vue'
import {computed} from 'vue'
import CustomSelect from '../ui/CustomSelect.vue'
import CustomButton from '../ui/CustomButton.vue'

const props = defineProps({
  field: {
    type: String,
    default: ''
  },
  order: {
    type: String,
    default: 'asc'
  },
  fieldOptions: {
    type: Array as PropType<any[]>,
    default: () => []
  }
})

const emit = defineEmits(['update:field', 'update:order', 'change'])

const orderLabel = computed(() => {
  return props.order === 'asc' ? '升序' : '降序'
})

const handleToggleOrder = () => {
  const newOrder = props.order === 'asc' ? 'desc' : 'asc'
  emit('update:order', newOrder)
  emit('change')
}

const handleFieldChange = (val: any) => {
  emit('update:field', val)
  emit('change')
}
</script>

<style scoped lang="scss">
.sort-control-wrapper {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.sort-control-group {
  display: flex;
  flex: 1;
  min-width: 180px;
  align-items: center;
}

/* 下拉列表：只保留左侧圆角，右侧贴合 */
.sort-control-group :deep(.sort-select .select-trigger) {
  border-right: none;
  border-radius: var(--radius-md) 0 0 var(--radius-md);
  font-size: 16px;
}

/* 按钮：只保留右侧圆角，左侧贴合 */
.sort-control-group .sort-btn {
  border-radius: 0 var(--radius-md) var(--radius-md) 0;
  font-size: 16px;
  border-left: none;
  width: 64px;
}

/* 按钮悬浮时取消上浮效果，保持与下拉列表贴合 */
.sort-control-group .sort-btn:hover:not(:disabled) {
  transform: none;
  box-shadow: none;
}

@media (max-width: 480px) {
  .sort-control-wrapper,
  .sort-control-group {
    width: 100%;
    min-width: 0;
  }

  .sort-select {
    flex: 1;
    min-width: 0;
  }

  .sort-btn {
    flex-shrink: 0;
    min-height: 44px;
  }
}
</style>

<script setup lang="ts">
/**
 * Markdown 编辑器统一封装（md-editor-v3）。
 *
 * 样式不在组件内写：主题变量与输入区适配集中在 src/styles/markdown.scss，
 * 采用「令牌单层」方案——不传 theme，深浅色完全由项目令牌决定。
 */
import { MdEditor } from 'md-editor-v3'
import 'md-editor-v3/lib/style.css'

withDefaults(defineProps<{
  modelValue: string
  placeholder?: string
  preview?: boolean
  disabled?: boolean
}>(), {
  placeholder: '',
  preview: true,
  disabled: false
})

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

/**
 * 工具栏：只保留通知正文需要的项。
 * sub / sup 插入的是原始 HTML（未开启 html 时预览里会显示成文本），因此去掉；
 * image 保留，配合 no-upload-img 只允许贴链接，不触发上传。
 */
const toolbars = [
  'bold',
  'italic',
  'strikeThrough',
  'title',
  'quote',
  'unorderedList',
  'orderedList',
  'codeRow',
  'code',
  'link',
  'image',
  'table',
  'preview',
  'fullscreen'
] as const
</script>

<template>
  <MdEditor
    class="markdown-editor"
    :model-value="modelValue"
    language="zh-CN"
    :toolbars="[...toolbars]"
    :preview="preview"
    :footers="[]"
    :placeholder="placeholder"
    :disabled="disabled"
    no-mermaid
    no-katex
    no-echarts
    no-prettier
    no-upload-img
    @update:model-value="emit('update:modelValue', $event)"
  />
</template>

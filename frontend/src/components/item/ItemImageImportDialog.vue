<template>
  <transition name="dialog-fade">
    <div v-if="visible" class="image-import-overlay" @click.self="handleClose">
      <div
          class="image-import-dialog"
          role="dialog"
          aria-modal="true"
          aria-labelledby="image-import-title"
      >
        <div class="dialog-header">
          <div class="dialog-title-container">
            <i class="iconfont icon-image-flash dialog-icon"/>
            <h3 id="image-import-title" class="dialog-title">图片入库</h3>
          </div>
          <i
              class="iconfont icon-close dialog-close"
              role="button"
              tabindex="0"
              aria-label="关闭"
              @click="handleClose"
              @keydown.enter.prevent="handleClose"
              @keydown.space.prevent="handleClose"
          />
        </div>

        <div class="dialog-content">
          <!-- 左：图片 -->
          <div class="image-pane">
            <input
                ref="fileInputRef"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                class="hidden-file-input"
                @change="handleFileChange"
            />

            <div
                v-if="!previewUrl"
                class="dropzone"
                :class="{ 'is-dragging': isDragging }"
                role="button"
                tabindex="0"
                aria-label="选择或拖入一张图片"
                @click="triggerFileSelect"
                @keydown.enter.prevent="triggerFileSelect"
                @keydown.space.prevent="triggerFileSelect"
                @dragover.prevent="handleDragOver"
                @dragleave.prevent="handleDragLeave"
                @drop.prevent="handleDrop"
            >
              <i class="iconfont icon-image-plus dropzone-icon" aria-hidden="true"/>
              <p class="dropzone-title">选择或拖入一张图片</p>
              <p class="dropzone-hint">支持 JPG、PNG、WebP。图片只在浏览器内压缩后提交，识别完即丢弃。</p>
            </div>

            <div v-else class="preview">
              <div class="preview-frame">
                <img :src="previewUrl" alt="待识别的图片" class="preview-image"/>
                <span v-if="stage === 'recognizing'" class="scan-line" aria-hidden="true"/>
              </div>
              <div class="preview-meta">
                <span class="preview-info">{{ preparedInfo }}</span>
                <CustomButton type="link" size="small" :disabled="busy" @click="triggerFileSelect">换一张</CustomButton>
              </div>
            </div>

            <p v-if="recognizeError" class="pane-message is-error">{{ recognizeError }}</p>
          </div>

          <!-- 右：核对清单 -->
          <div class="review-pane">
            <div v-if="stage === 'pick' || stage === 'ready'" class="review-placeholder" role="status">
              <p class="placeholder-title">识别结果会出现在这里</p>
              <p class="placeholder-hint">选好图片后点"开始识别"。识别结果需要你逐条核对，确认后才会入库。</p>
            </div>

            <div v-else-if="stage === 'recognizing'" class="review-placeholder" role="status">
              <p class="placeholder-title">正在识别…</p>
              <p class="placeholder-hint">通常需要几秒，请稍等。</p>
            </div>

            <template v-else>
              <div class="review-toolbar">
                <span class="review-count">识别到 {{ items.length }} 件，已选 {{ selectedCount }} 件</span>
                <CustomButton type="link" size="small" :disabled="busy" @click="handleAddManual">
                  <i class="iconfont icon-add-box"/>手动补一条
                </CustomButton>
              </div>

              <div v-if="items.length === 0" class="review-placeholder" role="status">
                <p class="placeholder-title">清单空了</p>
                <p class="placeholder-hint">可以手动补一条，或者换一张图片重新识别。</p>
              </div>

              <div v-else class="review-list">
                <div
                    v-for="(item, index) in items"
                    :key="item.key"
                    class="review-card"
                    :class="{ 'is-unselected': !item.selected, 'is-failed': item.status === 'failed' }"
                >
                  <div class="card-head">
                    <CustomCheckbox v-model="item.selected" :disabled="busy"/>
                    <span class="card-index">{{ index + 1 }}</span>
                    <CustomInput
                        v-model="item.itemName"
                        class="card-name"
                        placeholder="物品名称"
                        :maxlength="50"
                        :disabled="busy"
                    />
                    <CustomButton
                        type="link"
                        color="danger"
                        size="small"
                        :disabled="busy"
                        @click="handleRemoveItem(index)"
                    >
                      删除
                    </CustomButton>
                  </div>

                  <div class="card-fields">
                    <div class="field">
                      <span class="field-label">
                        分类<em v-if="!item.categoryId">待补全</em>
                      </span>
                      <CustomSelect
                          v-model="item.categoryId"
                          :options="categoryOptions"
                          placeholder="选择分类"
                          clearable
                          full-width
                          :disabled="busy"
                      />
                    </div>

                    <div class="field">
                      <span class="field-label">数量</span>
                      <CustomInputNumber
                          v-model="item.itemNum"
                          :min="0.01"
                          :precision="2"
                          :step="1"
                          :controls="false"
                          placeholder="数量"
                          width="100%"
                          :disabled="busy"
                      />
                    </div>

                    <div class="field">
                      <span class="field-label">
                        单位<em v-if="!item.itemUnitId">待补全</em>
                      </span>
                      <CustomSelect
                          v-model="item.itemUnitId"
                          :options="unitOptions"
                          placeholder="选择单位"
                          clearable
                          full-width
                          :disabled="busy"
                      />
                    </div>

                    <div class="field">
                      <span class="field-label">生产日期</span>
                      <CustomDatePicker
                          v-model="item.productionDate"
                          type="date"
                          placeholder="未识别"
                          value-format="YYYY-MM-DD"
                          clearable
                          :disabled="busy"
                          style="width: 100%"
                      />
                    </div>

                    <div class="field">
                      <span class="field-label">保质期（天）</span>
                      <CustomInputNumber
                          v-model="item.shelfLifeDays"
                          :min="1"
                          :max="3650"
                          :step="1"
                          :controls="false"
                          placeholder="未识别"
                          width="100%"
                          :disabled="busy"
                      />
                    </div>

                    <div class="field">
                      <span class="field-label">存放位置</span>
                      <CustomInput
                          v-model="item.storageLocation"
                          placeholder="例如：冷藏室"
                          :maxlength="50"
                          :disabled="busy"
                      />
                    </div>

                    <div class="field field-wide">
                      <span class="field-label">备注</span>
                      <CustomInput
                          v-model="item.remark"
                          placeholder="选填"
                          :maxlength="200"
                          :disabled="busy"
                      />
                    </div>
                  </div>

                  <p v-if="!item.productionDate && !item.shelfLifeDays" class="card-note">
                    没读到生产日期和保质期，可以留空，也可以手动补上。
                  </p>
                  <p v-if="item.error" class="card-error">{{ item.error }}</p>
                </div>
              </div>
            </template>
          </div>
        </div>

        <div class="dialog-footer">
          <CustomButton :disabled="busy" @click="handleClose">取消</CustomButton>
          <CustomButton v-if="stage === 'pick'" type="primary" @click="triggerFileSelect">选择图片</CustomButton>
          <CustomButton v-else-if="stage === 'ready'" type="primary" @click="handleRecognize">开始识别</CustomButton>
          <CustomButton v-else-if="stage === 'recognizing'" type="primary" loading loading-text="识别中">
            开始识别
          </CustomButton>
          <CustomButton
              v-else
              type="primary"
              :loading="stage === 'submitting'"
              :disabled="selectedCount === 0"
              @click="handleSubmit"
          >
            确认入库（{{ selectedCount }}）
          </CustomButton>
        </div>
      </div>
    </div>
  </transition>
</template>

<script setup lang="ts">
import type {PropType} from 'vue'
import {computed, ref, watch} from 'vue'
import CustomButton from '@/components/ui/CustomButton.vue'
import CustomCheckbox from '@/components/ui/CustomCheckbox.vue'
import CustomDatePicker from '@/components/ui/CustomDatePicker.vue'
import CustomInput from '@/components/ui/CustomInput.vue'
import CustomInputNumber from '@/components/ui/CustomInputNumber.vue'
import CustomSelect from '@/components/ui/CustomSelect.vue'
import {createItem, recognizeItemImage} from '@/api/item'
import showMessage from '@/utils/message'
import {notifyGamificationReward} from '@/utils/gamificationNotify'
import {ImagePrepareError, formatImageSize, prepareImage, type PreparedImage} from '@/utils/imageCompress'

type Stage = 'pick' | 'ready' | 'recognizing' | 'review' | 'submitting'
type ItemStatus = 'idle' | 'pending' | 'success' | 'failed'

interface ReviewItem {
  key: number
  selected: boolean
  itemName: string
  categoryId: number | null
  itemUnitId: number | null
  itemNum: number
  productionDate: string
  shelfLifeDays: number | undefined
  storageLocation: string
  remark: string
  status: ItemStatus
  error: string
}

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  categoryList: {
    type: Array as PropType<any[]>,
    default: () => []
  },
  unitList: {
    type: Array as PropType<any[]>,
    default: () => []
  },
  fridgeId: {
    type: Number as PropType<number | null>,
    default: null
  }
})

const emit = defineEmits(['update:visible', 'success'])

const stage = ref<Stage>('pick')
const prepared = ref<PreparedImage | null>(null)
const previewUrl = ref('')
const preparedInfo = ref('')
const recognizeError = ref('')
const items = ref<ReviewItem[]>([])
const isDragging = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)

let keySeed = 0

const busy = computed(() => stage.value === 'recognizing' || stage.value === 'submitting')
const selectedCount = computed(() => items.value.filter((item) => item.selected).length)

const categoryOptions = computed(() =>
    props.categoryList.map((category: any) => ({label: category.categoryName, value: category.id}))
)

const unitOptions = computed(() =>
    props.unitList.map((unit: any) => ({
      label: unit.unitTypeName ? `${unit.unitName}（${unit.unitTypeName}）` : unit.unitName,
      value: unit.id
    }))
)

watch(
    () => props.visible,
    (visible: boolean) => {
      if (visible) {
        reset()
      }
    }
)

const reset = () => {
  stage.value = 'pick'
  prepared.value = null
  previewUrl.value = ''
  preparedInfo.value = ''
  recognizeError.value = ''
  items.value = []
  isDragging.value = false
}

const triggerFileSelect = () => {
  if (busy.value) return
  fileInputRef.value?.click()
}

const handleFileChange = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) {
    await applyFile(file)
  }
}

const handleDragOver = () => {
  if (!busy.value) {
    isDragging.value = true
  }
}

const handleDragLeave = () => {
  isDragging.value = false
}

const handleDrop = async (event: DragEvent) => {
  isDragging.value = false
  if (busy.value) return
  const file = event.dataTransfer?.files?.[0]
  if (file) {
    await applyFile(file)
  }
}

const applyFile = async (file: File) => {
  recognizeError.value = ''
  try {
    const result = await prepareImage(file)
    prepared.value = result
    previewUrl.value = result.dataUrl
    preparedInfo.value = `${file.name} · ${formatImageSize(result.bytes)}`
    items.value = []
    stage.value = 'ready'
  } catch (error: any) {
    showMessage.error(error instanceof ImagePrepareError ? error.message : '图片处理失败，请换一张图片')
  }
}

const handleRecognize = async () => {
  if (!prepared.value) return
  recognizeError.value = ''
  stage.value = 'recognizing'
  try {
    const res: any = await recognizeItemImage({
      imageBase64: prepared.value.base64,
      imageMimeType: prepared.value.mimeType,
      fridgeId: props.fridgeId ?? undefined
    })
    const data = res?.data
    const recognized = Array.isArray(data?.items) ? data.items : []
    if (res?.code === 200 && data?.valid && recognized.length > 0) {
      items.value = recognized.map((item: any) => toReviewItem(item))
      stage.value = 'review'
      return
    }
    recognizeError.value = data?.message || '没有识别到可入库的物品，换一张更清晰的图片试试'
    stage.value = 'ready'
  } catch (error: any) {
    recognizeError.value = error?.response?.data?.message || '识别失败，请稍后重试'
    stage.value = 'ready'
  }
}

const toReviewItem = (item: any): ReviewItem => {
  const itemNum = Number(item?.itemNum)
  return {
    key: ++keySeed,
    selected: true,
    itemName: item?.itemName ?? '',
    categoryId: item?.categoryId ?? null,
    itemUnitId: item?.unitId ?? null,
    itemNum: Number.isFinite(itemNum) && itemNum > 0 ? itemNum : 1,
    productionDate: item?.productionDate ?? '',
    shelfLifeDays: item?.shelfLifeDays ?? undefined,
    storageLocation: item?.storageLocation ?? '',
    remark: item?.remark ?? '',
    status: 'idle',
    error: ''
  }
}

const handleAddManual = () => {
  items.value.push({
    key: ++keySeed,
    selected: true,
    itemName: '',
    categoryId: null,
    itemUnitId: null,
    itemNum: 1,
    productionDate: '',
    shelfLifeDays: undefined,
    storageLocation: '',
    remark: '',
    status: 'idle',
    error: ''
  })
}

const handleRemoveItem = (index: number) => {
  items.value.splice(index, 1)
}

const handleSubmit = async () => {
  if (!props.fridgeId) {
    showMessage.warning('请先选择冰箱后再入库')
    return
  }

  const targets = items.value.filter((item) => item.selected)
  if (targets.length === 0) {
    showMessage.warning('请至少勾选一件物品')
    return
  }

  let hasInvalid = false
  targets.forEach((item) => {
    item.error = ''
    if (!item.itemName.trim()) {
      item.error = '请填写物品名称'
      hasInvalid = true
    } else if (!(Number(item.itemNum) > 0)) {
      item.error = '数量需要大于 0'
      hasInvalid = true
    }
  })
  if (hasInvalid) {
    showMessage.warning('有物品还没填完，请检查标红的条目')
    return
  }

  stage.value = 'submitting'
  const today = new Date().toISOString().split('T')[0]
  const rewards: any[] = []
  let successCount = 0

  for (const item of targets) {
    item.status = 'pending'
    try {
      const res: any = await createItem({
        fridgeId: props.fridgeId,
        itemName: item.itemName.trim(),
        itemNum: Number(item.itemNum),
        categoryId: item.categoryId ?? undefined,
        itemUnitId: item.itemUnitId ?? undefined,
        storedDate: today,
        productionDate: item.productionDate || undefined,
        shelfLifeDays: item.shelfLifeDays ?? undefined,
        storageLocation: item.storageLocation.trim() || undefined,
        remark: item.remark.trim() || undefined
      })
      if (res?.code === 200) {
        item.status = 'success'
        successCount++
        rewards.push(res)
      } else {
        item.status = 'failed'
        item.error = res?.message || '入库失败'
      }
    } catch (error: any) {
      item.status = 'failed'
      item.error = error?.response?.data?.message || '入库失败，请重试'
    }
  }

  // 逐件入库会产生多次奖励，这里汇总后统一提示一次
  if (rewards.length > 0) {
    notifyGamificationReward(aggregateRewards(rewards), '添加食材')
  }

  const remaining = items.value.filter((item) => item.status !== 'success')
  items.value = remaining
  if (successCount > 0) {
    emit('success')
  }

  if (remaining.length === 0) {
    showMessage.success(`已入库 ${successCount} 件物品`)
    // 先退出提交态，否则关闭会被忙碌态拦截
    stage.value = 'review'
    handleClose()
    return
  }

  stage.value = 'review'
  const failedCount = remaining.filter((item) => item.status === 'failed').length
  if (successCount === 0) {
    showMessage.error('入库失败，请检查后重试')
  } else if (failedCount > 0) {
    showMessage.warning(`已入库 ${successCount} 件，${failedCount} 件失败，修正后可重新入库`)
  } else {
    showMessage.success(`已入库 ${successCount} 件，还有 ${remaining.length} 件未勾选`)
  }
}

const aggregateRewards = (responses: any[]) => {
  const last = responses[responses.length - 1]?.data || {}
  const badges: any[] = []
  const seen = new Set<string>()
  let expGained = 0
  let leveledUp = false

  responses.forEach((res: any) => {
    const data = res?.data || {}
    expGained += Number(data.expGained || 0)
    if (data.leveledUp) {
      leveledUp = true
    }
    ;(data.badgesUnlocked || []).forEach((badge: any) => {
      const key = badge?.code || badge?.name
      if (key && !seen.has(key)) {
        seen.add(key)
        badges.push(badge)
      }
    })
  })

  return {
    expGained,
    dailyExpToday: last.dailyExpToday ?? 0,
    dailyExpLimit: last.dailyExpLimit ?? 0,
    leveledUp,
    currentLevel: last.currentLevel ?? null,
    level: last.level ?? null,
    badgesUnlocked: badges
  }
}

const handleClose = () => {
  if (busy.value) return
  reset()
  emit('update:visible', false)
}
</script>

<style scoped lang="scss">
.image-import-overlay {
  position: fixed;
  inset: 0;
  background: var(--overlay-bg);
  backdrop-filter: blur(2px);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2000;
}

.image-import-dialog {
  background: var(--card-bg);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-md);
  width: min(1040px, 94vw);
  max-height: 88vh;
  display: flex;
  flex-direction: column;
  animation: dialog-slide-in 0.3s ease-out;
}

.dialog-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: var(--space-5) var(--space-6) 0;
}

.dialog-title-container {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.dialog-icon {
  font-size: 24px;
  color: var(--primary-color);
}

.dialog-title {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.dialog-close {
  font-size: var(--space-5);
  color: var(--text-tertiary);
  cursor: pointer;
  transition: color 0.3s ease;

  &:hover {
    color: var(--primary-color);
  }
}

.dialog-content {
  display: grid;
  grid-template-columns: minmax(240px, 320px) minmax(0, 1fr);
  gap: var(--space-5);
  padding: var(--space-5) var(--space-6);
  flex: 1;
  min-height: 380px;
  overflow: hidden;
}

.image-pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-height: 0;
}

.hidden-file-input {
  display: none;
}

.dropzone {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  padding: var(--space-6);
  border: 1.5px dashed var(--primary-30);
  border-radius: var(--radius-md);
  background: var(--primary-10);
  text-align: center;
  cursor: pointer;
  transition: border-color 0.2s ease, background-color 0.2s ease;

  &:hover,
  &:focus-visible,
  &.is-dragging {
    border-color: var(--primary-color);
    background: var(--primary-20);
  }
}

.dropzone-icon {
  font-size: 40px;
  line-height: 1;
  color: var(--primary-color);
}

.dropzone-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.dropzone-hint {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-tertiary);
}

.preview {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  min-height: 0;
}

.preview-frame {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  background: var(--input-bg);
  overflow: hidden;
  max-height: 360px;
}

.preview-image {
  display: block;
  width: 100%;
  max-height: 360px;
  object-fit: contain;
}

/* 识别中：一条冷光自上而下扫过图片 */
.scan-line {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  height: 2px;
  background: linear-gradient(90deg, transparent, var(--primary-color), transparent);
  animation: scan-move 1.6s ease-in-out infinite;
}

@keyframes scan-move {
  0% {
    transform: translateY(0);
    opacity: 0.2;
  }

  50% {
    opacity: 1;
  }

  100% {
    transform: translateY(340px);
    opacity: 0.2;
  }
}

@media (prefers-reduced-motion: reduce) {
  .scan-line {
    animation: none;
    top: 50%;
  }
}

.preview-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  font-size: 12px;
  color: var(--text-tertiary);
}

.preview-info {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pane-message {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-secondary);

  &.is-error {
    color: var(--danger-color);
  }
}

.review-pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-height: 0;
}

.review-placeholder {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  padding: var(--space-6);
  border: 1px dashed var(--border-color);
  border-radius: var(--radius-md);
  text-align: center;
}

.placeholder-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.placeholder-hint {
  margin: 0;
  max-width: 360px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-tertiary);
}

.review-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.review-count {
  font-size: 13px;
  color: var(--text-secondary);
}

.review-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding-right: 4px;
}

.review-card {
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  padding: var(--space-4);
  transition: border-color 0.2s ease, opacity 0.2s ease;

  &.is-unselected {
    opacity: 0.6;
  }

  &.is-failed {
    border-color: var(--danger-40);
  }
}

.card-head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: var(--space-3);
}

.card-index {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: var(--radius-full);
  background: var(--primary-10);
  color: var(--primary-dark);
  font-size: 12px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.card-name {
  flex: 1;
  min-width: 0;
}

.card-fields {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.field-wide {
  grid-column: 1 / -1;
}

.field-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);

  em {
    font-style: normal;
    font-size: 11px;
    padding: 1px 6px;
    border-radius: var(--radius-full);
    color: var(--warning-color);
    background: var(--warning-light);
  }
}

.card-note {
  margin: var(--space-3) 0 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.card-error {
  margin: var(--space-2) 0 0;
  font-size: 12px;
  color: var(--danger-color);
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-3);
  padding: 0 var(--space-6) var(--space-6);
}

@keyframes dialog-slide-in {
  from {
    opacity: 0;
    transform: translateY(-20px) scale(0.95);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

.dialog-fade-enter-active,
.dialog-fade-leave-active {
  transition: all 0.3s ease;
}

.dialog-fade-enter-from,
.dialog-fade-leave-to {
  opacity: 0;
}

@media (max-width: 900px) {
  .dialog-content {
    grid-template-columns: 1fr;
    min-height: 0;
    overflow-y: auto;
  }

  .review-list {
    overflow: visible;
  }

  .card-fields {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .preview-frame,
  .preview-image {
    max-height: 220px;
  }
}

@media (max-width: 560px) {
  .image-import-dialog {
    width: 96vw;
    max-height: 92vh;
  }

  .dialog-header {
    padding: var(--space-4) var(--space-5) 0;
  }

  .dialog-content {
    padding: var(--space-4) var(--space-5);
  }

  .card-fields {
    grid-template-columns: 1fr;
  }

  .dialog-footer {
    flex-wrap: wrap;
    padding: 0 var(--space-5) var(--space-5);
  }

  .dialog-footer :deep(.custom-button) {
    min-height: 44px;
  }
}
</style>

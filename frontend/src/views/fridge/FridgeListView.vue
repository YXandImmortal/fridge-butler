<template>
  <div class="fridge-list-container">
    <!-- 页面标题栏 -->
    <div class="page-header">
      <h2 class="page-title">冰箱一览</h2>
      <div class="create-btn-container">
        <LogoButton type="primary" @click="handleAiCreate">AI帮我创建</LogoButton>
        <CustomButton type="primary" @click="handleCreate">
          <i class="iconfont icon-add-box"/>
          新建冰箱
        </CustomButton>
      </div>
    </div>

    <!-- 搜索栏 -->
    <SearchBar
        v-model="searchForm.keyword"
        placeholder="请输入搜索内容"
        @search="handleSearch"
        @clear="handleSearch"
        class="search-bar"
    >
      <SortControl
          v-model:field="searchForm.sortField"
          v-model:order="searchForm.sortOrder"
          :field-options="sortFieldOptions"
          @change="handleSearch"
      />
      <CustomSelect
          v-model="searchForm.fridgeTypeId"
          placeholder="冰箱类型"
          clearable
          :options="fridgeTypeOptions"
          @change="handleSearch"
          size="large"
          variant="search"
      >
        <template #prefix="{ selected }">
          <img v-if="selected?.icon" :src="selected.icon" class="fridge-type-icon-trigger" alt=""/>
        </template>
        <template #option="{ option, selected }">
          <div class="fridge-type-option-content">
            <img :src="option.icon" class="fridge-type-icon-trigger" alt=""/>
            <span class="option-label">{{ option.label }}</span>
          </div>
          <i v-if="selected" class="iconfont icon-check"/>
        </template>
      </CustomSelect>
      <CustomButton @click="handleReset" type="search-reset">
        重置
      </CustomButton>
    </SearchBar>

    <!-- 冰箱列表 -->
    <div v-loading="loading" class="fridge-list-wrapper">
      <!-- 空状态 -->
      <el-empty
          v-if="!loading && fridgeList.length === 0"
          description="暂无冰箱，快去创建一个吧"
      >
        <CustomButton type="primary" @click="handleCreate">立即创建</CustomButton>
      </el-empty>

      <!-- 卡片列表 -->
      <div v-else class="fridge-grid">
        <div
            v-for="fridge in fridgeList"
            :key="fridge.id"
            class="fridge-card"
            :class="{ 'fridge-card--default': fridge.isDefault, 'fridge-card--disabled': fridge.status === false }"
            @click="handleViewDetail(fridge.id)"
        >
          <div v-if="fridge.status === false" class="disabled-badge">
            <i class="iconfont icon-forbid-fill"/>
            已停用
          </div>
          <div v-if="fridge.isDefault" class="default-badge">
            <i class="iconfont icon-star-fill"/>
            默认冰箱
          </div>
          <div class="card-header">
            <div class="fridge-icon">
              <i class="iconfont icon-fridge-line"/>
            </div>
            <div class="fridge-basic-info">
              <h3 class="fridge-name">{{ fridge.fridgeName }}</h3>
              <p class="fridge-desc">{{ fridge.remark || '暂无描述' }}</p>
            </div>
          </div>

          <div class="fridge-meta">
            <span v-if="fridge.itemCount !== undefined" class="meta-item">
              <i class="iconfont icon-item"/>
              {{ fridge.itemCount }} 件物品
            </span>
          </div>
          <div class="fridge-meta">
            <span class="meta-item">
              <i class="iconfont icon-calendar"/>
              {{ formatDate(fridge.createTime) }}
            </span>
            <span v-if="fridge.totalCapacity === null" class="meta-item">
              未设置容量
            </span>
            <span v-else class="meta-item">
              <i class="iconfont icon-speed-slow"/>
              容量 {{ fridge.totalCapacity }} L
            </span>
          </div>
        </div>
      </div>
    </div>

    <!-- 创建冰箱对话框 -->
    <FridgeCreateDialog
        v-model:visible="showCreateDialog"
        :loading="createLoading"
        @submit="handleCreateSubmit"
    />

    <!-- 删除确认对话框 -->
    <ConfirmDialog
        v-model:visible="showDeleteDialog"
        title="删除冰箱"
        :message="`确定要删除冰箱「${selectedFridge?.fridgeName || ''}」吗？删除后可在后台恢复。`"
        confirm-text="确定删除"
        cancel-text="取消"
        @confirm="confirmDelete"
    />
    <FridgeListTour ref="tourRef"/>
  </div>
</template>

<script setup lang="ts">
import FridgeListTour from '@/components/tour/FridgeListTour.vue'
import {useTourStore, TOUR_SCENES} from '@/stores/tour'
import {onMounted, reactive, ref, watch} from 'vue'
import {useRouter} from 'vue-router'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import FridgeCreateDialog from '@/components/fridge/FridgeCreateDialog.vue'
import showMessage from '@/utils/message'
import notifyGamificationResult from '@/utils/gamificationNotify'
import {listMyFridges, deleteFridge, searchFridges, createFridge} from '@/api/fridge'
import CustomButton from "@/components/ui/CustomButton.vue";
import SearchBar from "@/components/form/SearchBar.vue";
import SortControl from "@/components/form/SortControl.vue";
import CustomSelect from '@/components/ui/CustomSelect.vue'
import {FRIDGE_TYPE_LIST} from '@/utils/fridgeTypeMap'

const router = useRouter()

// 加载状态
const loading = ref(false)

// 冰箱列表
const fridgeList = ref<any[]>([])

// 搜索表单
const searchForm = reactive({
  keyword: '',
  sortField: 'createTime',
  sortOrder: 'asc',
  fridgeTypeId: null
})

const fridgeTypeOptions = FRIDGE_TYPE_LIST.map((item: any) => ({
  label: item.name,
  value: item.id,
  icon: item.icon
}))

// 排序选项
const sortFieldOptions = [
  {label: '创建日期', value: 'createTime'},
  {label: '冰箱名称', value: 'name'},
  {label: '容量大小', value: 'totalCapacity'}
]

const sortOrderOptions = [
  {label: '升序', value: 'asc'},
  {label: '降序', value: 'desc'}
]

// 对话框控制
const showCreateDialog = ref(false)
const showDeleteDialog = ref(false)
const selectedFridge = ref<any>(null)
const createLoading = ref(false)

// 获取冰箱列表
const fetchFridgeList = async () => {
  loading.value = true
  try {
    const res = await listMyFridges()
    if (res.code === 200 && Array.isArray(res.data)) {
      fridgeList.value = res.data
    } else {
      fridgeList.value = []
    }
  } catch (error: any) {
    console.error('获取冰箱列表失败:', error)
    showMessage.error('获取冰箱列表失败')
  } finally {
    loading.value = false
  }
}

// 重置
const handleReset = () => {
  searchForm.keyword = ''
  searchForm.sortField = 'createTime'
  searchForm.sortOrder = 'asc'
  searchForm.fridgeTypeId = null
  handleSearch()
}

// 搜索
const handleSearch = async () => {
  try {
    const params = {
      keyword: searchForm.keyword,
      sortField: searchForm.sortField,
      sortOrder: searchForm.sortOrder,
      fridgeTypeId: searchForm.fridgeTypeId || undefined
    }
    const res = await searchFridges(params)
    if (res.code === 200 && Array.isArray(res.data)) {
      fridgeList.value = res.data
    } else {
      fridgeList.value = []
    }
  } catch (error: any) {
    console.error('查询冰箱列表失败:', error)
    showMessage.error('查询冰箱列表失败')
  }
}

// 查看详情
const handleViewDetail = (id: any) => {
  router.push({
    name: 'fridge-detail',
    params: {
      id: id
    }
  })
}

// 创建冰箱
const handleCreate = () => {
  showCreateDialog.value = true
}

// AI 帮我创建
const handleAiCreate = () => {
  router.push({
    path: '/user/index',
    query: {aiMessage: '帮我创建一个冰箱'}
  })
}

// 创建提交
const handleCreateSubmit = async ({fridgeName, remark, fridgeAddress, fridgeTypeId}: any) => {
  createLoading.value = true
  try {
    const res = await createFridge({
      fridgeName,
      remark,
      fridgeAddress,
      fridgeTypeId
    })

    if (res.code === 200) {
      showMessage.success('冰箱创建成功')
      showCreateDialog.value = false
      // 展示创建冰箱触发的徽章/EXP奖励弹窗
      notifyGamificationResult(res, '创建冰箱')
      await router.push({
        name: 'fridge-detail',
        params: {id: res.data?.fridgeId ? String(res.data.fridgeId) : ''}
      })
    } else {
      showMessage.error(res.message || '创建失败')
    }
  } catch (error: any) {
    console.error('创建冰箱失败:', error)
    showMessage.error('创建失败')
  } finally {
    createLoading.value = false
  }
}

// 删除确认
const handleDelete = (fridge: any) => {
  selectedFridge.value = fridge
  showDeleteDialog.value = true
}

// 确认删除
const confirmDelete = async () => {
  if (!selectedFridge.value) return
  try {
    const res = await deleteFridge(selectedFridge.value.id)
    if (res.code === 200) {
      showMessage.success('删除成功')
      await fetchFridgeList()
    } else {
      showMessage.error(res.message || '删除失败')
    }
  } catch (error: any) {
    console.error('删除冰箱失败:', error)
    showMessage.error('删除失败')
  } finally {
    showDeleteDialog.value = false
    selectedFridge.value = null
  }
}

// 格式化日期
const formatDate = (dateStr: any) => {
  if (!dateStr) return '-'
  const date = new Date(dateStr)
  if (isNaN(date.getTime())) return dateStr
  return date.toLocaleDateString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  })
}

onMounted(() => {
  fetchFridgeList()
})
// 页面引导
const tourRef = ref<any>(null)
const tourStore = useTourStore()

watch(() => tourStore.pendingStartScene, (scene: any) => {
  if (scene === TOUR_SCENES.FRIDGE_LIST) {
    tourRef.value?.start()
  }
})
</script>

<style scoped lang="scss">
.fridge-list-container {
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  animation: fade-in-up 0.6s ease-out;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: var(--space-6);

  .create-btn-container {
    display: flex;
    gap: 24px;
  }
}

.page-title {
  font-size: 28px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.search-bar {
  margin-bottom: var(--space-6);
  max-width: 700px;
}

.fridge-list-wrapper {
  min-height: 400px;
  padding-bottom: var(--space-6);
}

.fridge-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
  gap: var(--space-5);
}

.fridge-card {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
  box-shadow: var(--shadow-sm);
  border: 1px solid var(--gray-40);
  cursor: pointer;
  transition: all 0.3s ease;
  position: relative;
  overflow: hidden;
}

.fridge-card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-card-hover);
}

.fridge-card--default {
  border: 2px solid var(--badge-gold);
  background: linear-gradient(135deg, var(--badge-gold-bg) 0%, var(--glass-bg) 60%);
  box-shadow: 0 4px 20px var(--badge-gold-shadow);
  position: relative;
  overflow: hidden;
}

.fridge-card--default:hover {
  box-shadow: 0 8px 28px var(--badge-gold-shadow-hover);
  border-color: var(--badge-gold-hover);
}

.fridge-card--default .fridge-icon {
  background: linear-gradient(135deg, var(--badge-gold-light) 0%, var(--badge-gold-accent) 100%);
}

.fridge-card--default .fridge-icon .iconfont {
  color: var(--badge-gold-icon);
}

.fridge-card--default .fridge-name {
  color: var(--badge-gold-text);
}

/* 已停用冰箱样式 */
.fridge-card--disabled {
  border: 1px dashed var(--badge-silver);
  background: linear-gradient(135deg, var(--badge-silver-bg) 0%, var(--glass-bg) 60%);
  box-shadow: none;
  cursor: pointer;
}

.fridge-card--disabled:hover {
  transform: none;
  box-shadow: none;
}

.fridge-card--disabled .fridge-icon {
  background: linear-gradient(135deg, var(--badge-silver-light) 0%, var(--badge-silver-accent) 100%);
}

.fridge-card--disabled .fridge-icon .iconfont {
  color: var(--badge-silver-text);
}

.fridge-card--disabled .fridge-name {
  color: var(--text-secondary);
}

.fridge-card--disabled .fridge-desc {
  color: var(--text-tertiary);
}

.fridge-card--disabled .meta-item {
  color: var(--text-tertiary);
}

.disabled-badge {
  position: absolute;
  top: 0;
  left: 0;
  background: linear-gradient(135deg, var(--badge-silver) 0%, var(--badge-silver-hover) 100%);
  color: var(--badge-silver-text);
  font-size: 11px;
  font-weight: 600;
  padding: 4px 10px;
  border-bottom-right-radius: 10px;
  display: flex;
  align-items: center;
  gap: 4px;
  box-shadow: 0 2px 8px var(--badge-silver-shadow);
  z-index: 1;
}

.disabled-badge .iconfont {
  font-size: 12px;
}

.default-badge {
  position: absolute;
  top: 0;
  right: 0;
  background: linear-gradient(135deg, var(--badge-gold) 0%, var(--badge-gold-hover) 100%);
  color: var(--badge-gold-text-dark);
  font-size: 11px;
  font-weight: 600;
  padding: 4px 10px;
  border-bottom-left-radius: 10px;
  display: flex;
  align-items: center;
  gap: 4px;
  box-shadow: 0 2px 8px var(--badge-gold-shadow);
  z-index: 1;
}

.default-badge .iconfont {
  font-size: 12px;
}

.card-header {
  display: flex;
  align-items: center;
  margin-bottom: var(--space-4);
  gap: var(--space-4);
}

.fridge-icon {
  min-width: 53px;
  min-height: 53px;
  background: var(--primary-light);
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
}

.fridge-icon .iconfont {
  font-size: 24px;
  color: var(--primary-color);
}

.fridge-actions {
  display: flex;
  gap: 8px;
}

.fridge-basic-info {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.fridge-name {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fridge-desc {
  font-size: 14px;
  color: var(--text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  min-height: 1.5em;
}

.fridge-meta {
  display: flex;
  gap: var(--space-4);
  flex-wrap: wrap;
  justify-content: space-between;
}

.meta-item {
  font-size: 13px;
  color: var(--text-tertiary);
  display: flex;
  align-items: center;
  gap: 4px;
}

.meta-item .iconfont {
  font-size: 14px;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .page-title {
    font-size: 22px;
  }

  .fridge-grid {
    grid-template-columns: 1fr;
  }
}

/* 小屏幕适配 */
@media (max-width: 480px) {
  .page-header {
    flex-direction: column;
    gap: 12px;
    align-items: flex-start;
  }

  .search-bar {
    max-width: 100%;
  }

  .search-bar :deep(.search-bar-wrapper) {
    flex-direction: column;
    align-items: stretch;
  }

  .search-bar :deep(.search-input-group) {
    width: 100%;
  }
}

.fridge-type-icon-trigger {
  width: 20px;
  height: 20px;
  margin-right: 8px;
  flex-shrink: 0;
}

.fridge-type-option-content {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  gap: 8px;
}

@media (max-width: 480px) {
  .page-header {
    width: 100%;
  }

  .create-btn-container {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
    width: 100%;

    > * {
      min-width: 0;
      width: 100%;
    }

    :deep(button) {
      min-height: 44px;
      padding-right: var(--space-3);
      padding-left: var(--space-3);
    }

    :deep(.logo-button) {
      justify-content: center;
      padding-left: 44px;
    }

    :deep(.logo-button__logo-wrap) {
      left: 4px;
      width: 36px;
      height: 36px;
    }
  }

  .fridge-grid,
  .fridge-card,
  .card-header {
    min-width: 0;
  }

  .fridge-card {
    padding: var(--space-5);
  }

  .fridge-basic-info {
    flex: 1;
    min-width: 0;
  }

  .fridge-name,
  .fridge-desc {
    max-width: 100%;
    margin: 0;
  }
}
</style>

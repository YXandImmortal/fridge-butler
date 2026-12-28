<template>
  <div class="item-manage-container">
    <!-- 返回栏 -->
    <div class="back-bar">
      <CustomButton type="link" @click="handleBack">
        <i class="iconfont icon-arrow-left"/>
        返回冰箱详情
      </CustomButton>
      <CustomButton type="link" @click="openSelectFridgeDialog">
        <i class="iconfont icon-switch"/>
        切换冰箱
      </CustomButton>
    </div>

    <!-- 单卡片布局 -->
    <div class="cards-wrapper">
      <!-- 容量卡片 -->
      <div v-if="capacityData && capacityData.totalCapacity != null" class="card capacity-card">
        <div class="card-header">
          <div class="card-title-wrapper">
            <i class="iconfont icon-speed-slow card-title-icon"/>
            <h3 class="card-title">冰箱已用容量</h3>
            <el-tooltip content="该数据每小时刷新" placement="right" :offset="6">
              <i class="iconfont icon-info-box info-icon" style="margin-left: -6px"/>
            </el-tooltip>
          </div>
          <span class="capacity-text">{{
              (capacityRate * capacityData.totalCapacity / 100).toFixed(1)
            }} / {{ capacityData.totalCapacity }} L</span>
        </div>
        <div v-loading="capacityLoading" class="capacity-body">
          <el-progress
              :percentage="capacityRate"
              :color="[
              { color: '#67C23A', percentage: 50 },
              { color: '#E6A23C', percentage: 80 },
              { color: '#F56C6C', percentage: 100 }
            ]"
              :stroke-width="16"
              :duration="capacityRate >= 80 ? 2.2 : 3.6"
              :class="['capacity-progress', {'is-empty': capacityRate < 0.5}]"
          />
          <div class="capacity-rate">{{ Math.round(capacityRate) }}%</div>
        </div>
      </div>

      <!-- 左侧卡片：物品搜索与展示 -->
      <div class="card search-card">
        <div class="card-header">
          <div class="card-title-wrapper">
            <i class="iconfont icon-search-list card-title-icon"/>
            <h3 class="card-title">物品列表</h3>
          </div>
          <span v-if="!itemLoading" class="card-subtitle">
            共 {{ itemList.length }} 件物品
          </span>
          <div class="header-actions">
            <LogoButton
                type="primary"
                :disabled="!hasFridgeId"
                @click="handleAiCreate"
            >
              AI帮我添加
            </LogoButton>
            <el-tooltip :disabled="hasFridgeId" content="请选择冰箱" placement="top">
              <CustomButton type="primary" :disabled="!hasFridgeId" @click="openImageImportDialog">
                <i class="iconfont icon-image-plus"/>
                图片入库
              </CustomButton>
            </el-tooltip>
            <el-tooltip :disabled="hasFridgeId" content="请选择冰箱" placement="top">
              <CustomButton type="primary" :disabled="!hasFridgeId" @click="openItemNameDialog">
                <i class="iconfont icon-item"/>
                添加物品
              </CustomButton>
            </el-tooltip>
            <el-tooltip :disabled="hasFridgeId && itemList.length > 0" :content="!hasFridgeId ? '请选择冰箱' : '暂无可取出物品'" placement="top">
              <CustomButton
                  type="primary"
                  :disabled="!hasFridgeId || itemList.length === 0"
                  @click="openBatchTakeOutDialog"
              >
                <i class="iconfont icon-forwardburger"/>
                批量取出
              </CustomButton>
            </el-tooltip>
          </div>
        </div>

        <!-- 搜索区域 -->
        <div class="search-section">
          <SearchBar
              v-model="searchForm.keyword"
              placeholder="搜索物品名称"
              @search="handleSearch"
              @clear="handleReset"
          >
            <SortControl
                v-model:field="sortField"
                v-model:order="sortOrder"
                :field-options="sortFieldOptions"
                @change="handleSortChange"
            />
            <CustomSelect
                v-model="searchForm.categoryId"
                placeholder="全部分类"
                clearable
                grid
                class="filter-select"
                :options="categoryOptions"
                @change="handleSortChange"
                size="large"
                variant="search"
            />
            <CustomSelect
                v-model="searchForm.unitTypeId"
                placeholder="全部单位类型"
                clearable
                grid
                class="filter-select"
                :options="unitTypeOptions"
                @change="handleSortChange"
                size="large"
                variant="search"
            />
            <CustomSelect
                v-model="searchForm.unitId"
                placeholder="全部单位"
                clearable
                grid
                dropdown-align="right"
                class="filter-select"
                :disabled="!searchForm.unitTypeId"
                :options="unitOptions"
                @change="handleSortChange"
                size="large"
                variant="search"
            />
            <CustomButton @click="handleReset" type="search-reset">
              重置
            </CustomButton>
          </SearchBar>
        </div>

        <!-- 列表区域 -->
        <div v-loading="itemLoading" class="list-section">
          <!-- 空状态 -->
          <el-empty
              v-if="!itemLoading && itemList.length === 0"
              description="暂无物品"
              class="item-empty"
          />

          <!-- 物品表格列表 -->
          <div v-else class="item-table-wrapper">
            <el-table
                max-height="62vh"
                :data="itemList"
                class="item-table"
                :header-cell-style="{ color: 'var(--text-primary)', fontWeight: 600 }"
                width="100%"
            >
              <el-table-column label="物品名称" min-width="140">
                <template #default="{ row }">
                  <div class="item-name-cell">
                    <div class="item-icon-sm">
                      <i class="iconfont icon-item"/>
                    </div>
                    <div class="item-name-info">
                      <span class="item-name-text">{{ row.itemName }}</span>
                      <div class="item-tags-row">
                        <el-tag
                            v-if="row.categoryName"
                            size="small"
                            :effect="themeStore.isDark ? 'dark' : 'light'"
                            type="info"
                            class="item-category-tag">
                          {{ row.categoryName }}
                        </el-tag>
                        <el-tag
                            v-if="row.storageLocation"
                            size="small"
                            :effect="themeStore.isDark ? 'dark' : 'light'"
                            type="success"
                            class="item-storage-tag">
                          {{ row.storageLocation }}
                        </el-tag>
                        <span v-if="!row.categoryName && !row.storageLocation" class="item-category-none">未分类</span>
                      </div>
                    </div>
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="数量" width="120" align="center">
                <template #default="{ row }">
                  <span class="quantity-value-table">{{ row.itemNum }}</span>
                  <span class="quantity-unit-table">{{ row.unitName }}</span>
                </template>
              </el-table-column>

              <el-table-column label="生产日期" width="120" align="center">
                <template #default="{ row }">
                  <span class="date-text">{{ row.productionDate || '-' }}</span>
                </template>
              </el-table-column>

              <el-table-column label="保质期" width="100" align="center">
                <template #default="{ row }">
                  <span v-if="row.shelfLifeDays" class="shelf-life-tag">
                    {{ row.shelfLifeDays }} 天
                  </span>
                  <span v-else class="date-text">-</span>
                </template>
              </el-table-column>

              <el-table-column label="新鲜度" width="100" align="center">
                <template #default="{ row }">
                  <el-tag
                      v-if="getFreshnessStatus(row).label !== '-'"
                      size="small"
                      :type="getFreshnessStatus(row).type"
                      :effect="themeStore.isDark ? 'dark' : 'light'"
                  >
                    {{ getFreshnessStatus(row).label }}
                  </el-tag>
                  <span v-else class="date-text">-</span>
                </template>
              </el-table-column>

              <el-table-column label="入库时间" width="120" align="center">
                <template #default="{ row }">
                  <span class="date-text">{{ row.storedDate || '-' }}</span>
                </template>
              </el-table-column>

              <el-table-column label="备注" min-width="140">
                <template #default="{ row }">
                  <span class="remark-text">{{ row.remark || '-' }}</span>
                </template>
              </el-table-column>

              <el-table-column label="操作" width="160" align="center" fixed="right">
                <template #default="{ row }">
                  <div class="action-btns">
                    <el-popover
                        :ref="(el) => setPopoverRef(el, row.id)"
                        trigger="click"
                        :show-arrow="false"
                        popper-style="border-radius: var(--radius-md); padding: var(--space-2);"
                    >
                      <template #reference>
                        <CustomButton type="primary" size="small">
                          取出<i class="iconfont icon-arrow-right-box"/>
                        </CustomButton>
                      </template>
                      <div>
                        <div class="take-out-menu-item" @click="handleTakeOutClick('all', row)">取出全部</div>
                        <div class="take-out-menu-item" @click="handleTakeOutClick('half', row)">取出一半</div>
                        <div class="take-out-menu-item" @click="handleTakeOutClick('custom', row)">自定义数量...</div>
                      </div>
                    </el-popover>
                    <el-tooltip content="编辑" placement="top">
                      <CustomButton type="link" size="small" @click="handleEditItem(row)">
                        <i class="iconfont icon-edit-box"/>
                      </CustomButton>
                    </el-tooltip>
                    <el-tooltip content="删除" placement="top">
                      <CustomButton type="link" size="small" class="danger-link" @click="handleDeleteItem(row)">
                        <i class="iconfont icon-delete"/>
                      </CustomButton>
                    </el-tooltip>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </div>


    </div>

    <!-- 选择冰箱对话框 -->
    <ConfirmDialog
        v-model:visible="showSelectFridgeDialog"
        v-model:select-value="selectedFridgeId"
        title="选择冰箱"
        message="请选择一个冰箱："
        confirm-text="确定"
        cancel-text="取消"
        type="select"
        :persistent="true"
        :show-close="false"
        width="420px"
        :options="fridgeList"
        option-label="fridgeName"
        option-value="id"
        select-placeholder="请选择冰箱"
        :select-loading="fridgeListLoading"
        @confirm="handleSelectFridgeConfirm"
        @cancel="handleSelectFridgeCancel"
    />

    <!-- 输入物品名称弹窗 -->
    <InputDialog
        v-model:visible="showItemNameDialog"
        title="添加物品"
        label="物品名称"
        placeholder="请输入你想要添加的物品"
        icon="icon-item"
        confirm-text="下一步"
        :maxlength="50"
        :loading="itemNameDialogLoading"
        @submit="handleItemNameSubmit"
    />

    <!-- 图片入库弹窗 -->
    <ItemImageImportDialog
        v-model:visible="showImageImportDialog"
        :category-list="categoryList"
        :unit-list="unitList"
        :fridge-id="currentFridgeId"
        @success="handleImageImportSuccess"
    />

    <!-- 添加物品弹窗 -->
    <ItemDetailDialog
        v-model:visible="showCreateDialog"
        :category-list="categoryList"
        :unit-list="unitList"
        :unit-type-list="unitTypeList"
        :fridge-id="currentFridgeId"
        :recommend-data="pendingRecommend"
        @success="fetchItems"
    />

    <!-- 编辑物品弹窗 -->
    <ItemDetailDialog
        v-model:visible="showEditDialog"
        mode="edit"
        :item-data="currentEditItem"
        :category-list="categoryList"
        :unit-list="unitList"
        :unit-type-list="unitTypeList"
        @success="fetchItems"
    />

    <!-- 取出物品弹窗 -->
    <ItemTakeOutDialog
        v-model:visible="showTakeOutDialog"
        :item="currentTakeOutItem"
        @success="fetchItems"
    />

    <!-- 批量取出弹窗 -->
    <BatchItemTakeOutDialog
        v-model:visible="showBatchTakeOutDialog"
        :item-list="itemList"
        @success="fetchItems"
    />

    <!-- 删除确认对话框 -->
    <ConfirmDialog
        v-model:visible="showDeleteDialog"
        title="删除物品"
        :message="`确定要删除 ${currentDeleteItem?.itemName || ''} 吗？`"
        confirm-text="确定"
        cancel-text="取消"
        @confirm="handleDeleteConfirm"
    />
    <ItemManageTour ref="tourRef"/>
  </div>
</template>


<script setup lang="ts">
import ItemManageTour from '@/components/tour/ItemManageTour.vue'
import {useTourStore, TOUR_SCENES} from '@/stores/tour'
import {computed, onMounted, onUnmounted, reactive, ref, watch} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import showMessage from '@/utils/message'
import {useThemeStore} from '@/stores/theme'
import {
  listItemCategories,
  listItemUnits,
  listUnitTypes,
  searchItems,
  deleteItem,
  takeOutItem,
  recommendItem
} from '@/api/item'
import {listMyFridges, getDefaultFridge, getCapacityStats} from '@/api/fridge'
import notifyGamificationResult from '@/utils/gamificationNotify'
import CustomButton from '@/components/ui/CustomButton.vue'
import CustomSelect from '@/components/ui/CustomSelect.vue'
import SortControl from '@/components/form/SortControl.vue'
import SearchBar from '@/components/form/SearchBar.vue'
import ItemDetailDialog from '@/components/item/ItemDetailDialog.vue'
import ItemImageImportDialog from '@/components/item/ItemImageImportDialog.vue'
import ItemTakeOutDialog from '@/components/item/ItemTakeOutDialog.vue'
import BatchItemTakeOutDialog from '@/components/item/BatchItemTakeOutDialog.vue'
import InputDialog from '@/components/ui/InputDialog.vue'

const route = useRoute()
const router = useRouter()
const themeStore = useThemeStore()

// ==================== 数据加载状态 ====================
const categoryLoading = ref(false)
const unitLoading = ref(false)
const unitTypeLoading = ref(false)
const itemLoading = ref(false)
const capacityLoading = ref(false)

// ==================== 基础数据列表 ====================
const categoryList = ref<any[]>([])
const unitList = ref<any[]>([])
const unitTypeList = ref<any[]>([])
const itemList = ref<any[]>([])
const capacityData = ref<any>(null)

// ==================== 搜索表单 ====================
const searchForm = reactive({
  keyword: '',
  categoryId: '',
  unitTypeId: '',
  unitId: ''
})

const categoryOptions = computed(() => {
  return categoryList.value.map((cat: any) => ({label: cat.categoryName, value: cat.id}))
})

const unitTypeOptions = computed(() => {
  return unitTypeList.value.map((t: any) => ({label: t.unitTypeName, value: t.id}))
})

const unitOptions = computed(() => {
  if (!searchForm.unitTypeId) return []
  return unitList.value
      .filter((u: any) => u.unitTypeId === searchForm.unitTypeId)
      .map((u: any) => ({label: u.unitName, value: u.id}))
})

const sortFieldOptions = [
  {label: '入库时间', value: 'storedDate'},
  {label: '数量', value: 'itemNum'},
  {label: '新鲜度', value: 'freshness'}
]

const sortField = ref('storedDate')
const sortOrder = ref('desc')

// ==================== 冰箱ID检查 ====================
const hasFridgeId = computed(() => {
  return !!(route.params.id || route.query.fridgeId)
})

const currentFridgeId = computed(() => {
  const rawId = route.params.id || route.query.fridgeId
  if (!rawId) return null
  const id = Number(Array.isArray(rawId) ? rawId[0] : rawId)
  return Number.isFinite(id) ? id : null
})

// ==================== 对话框控制 ====================
const showCreateDialog = ref(false)
const showEditDialog = ref(false)
const currentEditItem = ref<any>(null)
const showSelectFridgeDialog = ref(false)
const showTakeOutDialog = ref(false)
const currentTakeOutItem = ref<any>(null)
const showDeleteDialog = ref(false)
const currentDeleteItem = ref<any>(null)
const showItemNameDialog = ref(false)
const itemNameDialogLoading = ref(false)
const pendingRecommend = ref<any>(null)
const showBatchTakeOutDialog = ref(false)
const showImageImportDialog = ref(false)

// 存储每行的 popover 实例
const popoverRefs = ref<any>({})

const setPopoverRef = (el: any, id: any) => {
  if (el) {
    popoverRefs.value[id] = el
  }
}

// 点击菜单项：先关闭 popover，再执行原逻辑
const handleTakeOutClick = (cmd: any, row: any) => {
  popoverRefs.value[row.id]?.hide?.()
  handleTakeOutCommand(cmd, row)
}

// 冰箱选择列表
const fridgeList = ref<any[]>([])
const selectedFridgeId = ref<any>(null)
const fridgeListLoading = ref(false)

// 打开选择冰箱对话框
const openSelectFridgeDialog = async () => {
  fridgeListLoading.value = true
  try {
    const res = await listMyFridges()
    if (res.code === 200 && res.data) {
      fridgeList.value = res.data || []
    } else {
      fridgeList.value = []
    }
  } catch (error: any) {
    console.error('获取冰箱列表失败:', error)
    fridgeList.value = []
  } finally {
    fridgeListLoading.value = false
  }
  selectedFridgeId.value = null
  showSelectFridgeDialog.value = true
}

// 确认选择冰箱
const handleSelectFridgeConfirm = () => {
  if (selectedFridgeId.value) {
    showSelectFridgeDialog.value = false
    router.push({
      name: 'fridge-items',
      params: {id: selectedFridgeId.value}
    })
  } else {
    showMessage.warning('请选择一个冰箱')
  }
}

// 取消选择冰箱
const handleSelectFridgeCancel = () => {
  showSelectFridgeDialog.value = false
  showMessage.error('冰箱ID不能为空')
}

// ==================== 数据获取 ====================

// 获取分类列表
const fetchCategories = async () => {
  categoryLoading.value = true
  try {
    const res = await listItemCategories()
    if (res.code === 200 && Array.isArray(res.data)) {
      categoryList.value = res.data
    } else {
      categoryList.value = []
    }
  } catch (error: any) {
    console.error('获取分类列表失败:', error)
    showMessage.error('获取分类列表失败')
    categoryList.value = []
  } finally {
    categoryLoading.value = false
  }
}

// 获取单位列表
const fetchUnits = async () => {
  unitLoading.value = true
  try {
    const res = await listItemUnits()
    if (res.code === 200 && Array.isArray(res.data)) {
      unitList.value = res.data
    } else {
      unitList.value = []
    }
  } catch (error: any) {
    console.error('获取单位列表失败:', error)
    showMessage.error('获取单位列表失败')
    unitList.value = []
  } finally {
    unitLoading.value = false
  }
}

// 获取单位类型列表
const fetchUnitTypes = async () => {
  unitTypeLoading.value = true
  try {
    const res = await listUnitTypes()
    if (res.code === 200 && Array.isArray(res.data)) {
      unitTypeList.value = res.data
    } else {
      unitTypeList.value = []
    }
  } catch (error: any) {
    console.error('获取单位类型列表失败:', error)
    showMessage.error('获取单位类型列表失败')
    unitTypeList.value = []
  } finally {
    unitTypeLoading.value = false
  }
}

// 搜索物品
const fetchItems = async () => {
  itemLoading.value = true
  try {
    const params: Record<string, any> = {}
    if (searchForm.keyword) params.keyword = searchForm.keyword
    if (searchForm.categoryId) params.categoryId = searchForm.categoryId
    if (searchForm.unitTypeId) params.unitTypeId = searchForm.unitTypeId
    if (searchForm.unitId) params.unitId = searchForm.unitId
    // 从路由参数获取冰箱ID
    const fridgeId = route.params.id || route.query.fridgeId
    if (fridgeId) params.fridgeId = Number(fridgeId)
    if (sortField.value) {
      params.sortField = sortField.value
      params.sortOrder = sortOrder.value
    }

    const res = await searchItems(params)
    if (res.code === 200 && Array.isArray(res.data)) {
      itemList.value = res.data
    } else {
      itemList.value = []
    }
  } catch (error: any) {
    console.error('搜索物品失败:', error)
    showMessage.error('搜索物品失败')
    itemList.value = []
  } finally {
    itemLoading.value = false
  }
}

// ==================== 事件处理 ====================

// 搜索
const handleSearch = () => {
  fetchItems()
}

// 重置搜索
const handleReset = () => {
  searchForm.keyword = ''
  searchForm.categoryId = ''
  searchForm.unitTypeId = ''
  searchForm.unitId = ''
  sortField.value = ''
  sortOrder.value = 'desc'
  fetchItems()
}

// 排序变化
const handleSortChange = () => {
  fetchItems()
}

// 取出命令处理
const handleTakeOutCommand = (command: any, row: any) => {
  if (command === 'all') {
    handleTakeOutAll(row)
  } else if (command === 'half') {
    handleTakeOutHalf(row)
  } else if (command === 'custom') {
    handleTakeOutCustom(row)
  }
}

// 取出全部
const handleTakeOutAll = async (row: any) => {
  try {
    const res = await takeOutItem({
      id: row.id,
      takeOutNum: row.itemNum
    })
    if (res.code === 200) {
      showMessage.success(`已将 ${row.itemName} 全部取出`)
      const status = getFreshnessStatus(row)
      notifyGamificationResult(res, status.label === '临期' ? '消耗临期食材' : '整理冰箱')
      fetchItems()
    } else {
      showMessage.error(res.message || '取出失败')
    }
  } catch (error: any) {
    console.error('取出全部失败:', error)
    showMessage.error('取出失败')
  }
}

// 取出一半
const handleTakeOutHalf = async (row: any) => {
  const halfNum = Math.max(0.01, +(row.itemNum / 2).toFixed(2))
  try {
    const res = await takeOutItem({
      id: row.id,
      takeOutNum: halfNum
    })
    if (res.code === 200) {
      showMessage.success(`已取出一半 ${row.itemName}（${halfNum} ${row.unitName}）`)
      const status = getFreshnessStatus(row)
      notifyGamificationResult(res, status.label === '临期' ? '消耗临期食材' : '整理冰箱')
      fetchItems()
    } else {
      showMessage.error(res.message || '取出失败')
    }
  } catch (error: any) {
    console.error('取出一半失败:', error)
    showMessage.error('取出失败')
  }
}

// 自定义取出（打开对话框）
const handleTakeOutCustom = (row: any) => {
  currentTakeOutItem.value = row
  showTakeOutDialog.value = true
}

// 打开批量取出对话框
const openBatchTakeOutDialog = () => {
  showBatchTakeOutDialog.value = true
}

// 编辑物品
const handleEditItem = (row: any) => {
  currentEditItem.value = row
  showEditDialog.value = true
}

// 删除物品
const handleDeleteItem = (row: any) => {
  currentDeleteItem.value = row
  showDeleteDialog.value = true
}

// 确认删除物品
const handleDeleteConfirm = async () => {
  if (!currentDeleteItem.value) return
  try {
    const res = await deleteItem(currentDeleteItem.value.id)
    if (res.code === 200) {
      showMessage.success('删除成功')
      fetchItems()
    } else {
      showMessage.error(res.message || '删除失败')
    }
  } catch (error: any) {
    console.error('删除物品失败:', error)
    showMessage.error('删除失败')
  } finally {
    showDeleteDialog.value = false
    currentDeleteItem.value = null
  }
}

// 打开输入物品名称弹窗
const openItemNameDialog = () => {
  pendingRecommend.value = null
  showItemNameDialog.value = true
}

// 输入物品名称后请求推荐并打开创建弹窗
const handleItemNameSubmit = async ({value}: any) => {
  itemNameDialogLoading.value = true
  try {
    const res = await recommendItem(value.trim(), currentFridgeId.value ?? undefined)
    if (res.code === 200 && res.data) {
      pendingRecommend.value = res.data
      if (!res.data.valid && res.data.message) {
        showMessage.warning(res.data.message)
      }
    }
  } catch (error: any) {
    console.error('智能推荐失败:', error)
    pendingRecommend.value = null
  } finally {
    itemNameDialogLoading.value = false
  }
  showItemNameDialog.value = false
  showCreateDialog.value = true
}

// 打开图片入库弹窗
const openImageImportDialog = () => {
  showImageImportDialog.value = true
}

// 图片入库成功后刷新物品列表与容量
const handleImageImportSuccess = () => {
  fetchItems()
  fetchCapacityStats()
}

// AI 帮我添加
const handleAiCreate = () => {
  router.push({
    path: '/user/index',
    query: {
      aiMessage: '帮我添加一个物品',
      fridgeId: currentFridgeId.value != null ? String(currentFridgeId.value) : undefined
    }
  })
}

// 返回冰箱详情
const handleBack = () => {
  const fridgeId = route.query.fridgeId
  if (fridgeId) {
    router.push({
      name: 'fridge-detail',
      params: {id: fridgeId as any}
    })
  } else {
    router.push({name: 'fridge-list'})
  }
}

// 计算物品新鲜度
const getFreshnessStatus = (row: any): { label: string; type: 'info' | 'success' | 'warning' | 'primary' | 'danger' } => {
  if (row.shelfLifeDays > 30) {
    return {label: '长保质期', type: 'info'}
  }

  if (!row.productionDate || !row.shelfLifeDays) {
    return {label: '-', type: 'info'}
  }

  const productionDate = new Date(row.productionDate)
  const now = new Date()
  const diffTime = now.getTime() - productionDate.getTime()
  const diffDays = Math.floor(diffTime / (1000 * 60 * 60 * 24))

  const remainingDays = row.shelfLifeDays - diffDays
  const R = (remainingDays / row.shelfLifeDays) * 100

  if (R <= 0) {
    return {label: '已过期', type: 'danger'}
  } else if (R < 20) {
    return {label: '临期', type: 'warning'}
  } else if (R < 50) {
    return {label: '一般', type: 'primary'}
  } else {
    return {label: '新鲜', type: 'success'}
  }
}

// 解析当前冰箱ID，如果没有则尝试获取默认冰箱
const resolveFridgeId = async (): Promise<number | null> => {
  const rawId = route.params.id || route.query.fridgeId
  let fridgeId: number | undefined
  if (rawId) {
    const parsedId = Number(Array.isArray(rawId) ? rawId[0] : rawId)
    if (Number.isFinite(parsedId)) {
      fridgeId = parsedId
    }
  }
  if (!fridgeId) {
    try {
      const res = await getDefaultFridge()
      if (res.code === 200 && res.data?.id != null) {
        fridgeId = res.data.id
        await router.replace({
          name: 'fridge-items',
          params: {id: String(fridgeId)}
        })
      }
    } catch (error: any) {
      console.error('获取默认冰箱失败:', error)
    }
  }
  return fridgeId ?? null
}

// 获取容量统计
const fetchCapacityStats = async () => {
  const fridgeId = currentFridgeId.value
  if (!fridgeId) {
    capacityData.value = null
    return
  }
  capacityLoading.value = true
  try {
    const res = await getCapacityStats(fridgeId)
    if (res.code === 200 && res.data) {
      const rates = res.data.fridgeRates
      if (Array.isArray(rates) && rates.length > 0) {
        const item = rates[0]
        if (item.totalCapacity != null) {
          capacityData.value = {
            rate: item.rate,
            itemCount: item.itemCount,
            totalCapacity: item.totalCapacity
          }
        } else {
          capacityData.value = null
        }
      } else {
        capacityData.value = null
      }
    } else {
      capacityData.value = null
    }
  } catch (error: any) {
    console.error('获取容量统计失败:', error)
    capacityData.value = null
  } finally {
    capacityLoading.value = false
  }
}

// ==================== 容量条动画 ====================
// 进度条显示值：首次出现时从 0 涨到实际占用率，切换冰箱时从旧值平滑过渡到新值
const capacityRate = ref(0)
let capacityRateRaf = 0

const prefersReducedMotion = () =>
    typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches

const animateCapacityRate = (target: number) => {
  const from = capacityRate.value
  cancelAnimationFrame(capacityRateRaf)
  if (prefersReducedMotion() || Math.abs(target - from) < 0.01) {
    capacityRate.value = target
    return
  }
  const duration = 1100
  const start = performance.now()
  const step = (now: number) => {
    const progress = Math.min((now - start) / duration, 1)
    // easeOutQuart：先快后慢，液位到位后稳稳停住
    const eased = 1 - Math.pow(1 - progress, 4)
    capacityRate.value = progress < 1 ? from + (target - from) * eased : target
    if (progress < 1) {
      capacityRateRaf = requestAnimationFrame(step)
    }
  }
  capacityRateRaf = requestAnimationFrame(step)
}

watch(
    () => capacityData.value?.rate,
    (rate: number | undefined) => {
      if (rate == null) {
        cancelAnimationFrame(capacityRateRaf)
        capacityRate.value = 0
        return
      }
      animateCapacityRate(rate)
    },
    {immediate: true}
)

// ==================== 生命周期 ====================
onMounted(async () => {
  // 基础数据是用户级别的，不依赖冰箱ID，无条件加载
  fetchCategories()
  fetchUnits()
  fetchUnitTypes()

  const fridgeId = await resolveFridgeId()
  if (!fridgeId) {
    openSelectFridgeDialog()
    return
  }
  fetchItems()
  fetchCapacityStats()
})

onUnmounted(() => {
  cancelAnimationFrame(capacityRateRaf)
})

// 监听单位类别变化，清空单位选择
watch(
    () => searchForm.unitTypeId,
    () => {
      searchForm.unitId = ''
    }
)

// 监听路由参数变化，切换冰箱时重新获取物品
watch(
    () => route.params.id,
    (newId: any, oldId: any) => {
      if (newId && newId !== oldId) {
        fetchItems()
        fetchCapacityStats()
      }
    }
)
// 页面引导
const tourRef = ref<any>(null)
const tourStore = useTourStore()

watch(() => tourStore.pendingStartScene, (scene: any) => {
  if (scene === TOUR_SCENES.ITEM_MANAGE) {
    tourRef.value?.start()
  }
})
</script>


<style scoped lang="scss">
.item-manage-container {
  max-width: 1400px;
  margin: 0 auto;
  width: 100%;
  animation: fade-in-up 0.6s ease-out;
}

/* 返回栏 */
.back-bar {
  display: flex;
  margin-bottom: var(--space-5);
}

.back-bar .custom-button {
  font-size: 14px;
  color: var(--text-secondary);
}

.back-bar :deep(.iconfont) {
  margin-right: 4px;
  font-size: 12px;
}

/* 单卡片布局 */
.cards-wrapper {
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--space-6);
  align-items: start;
}

/* 通用卡片样式 */
.card {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
  box-shadow: var(--shadow-sm);
  border: 1px solid var(--border-color);
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-5);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--gray-40);
}

.card-title-wrapper {
  display: flex;
  align-items: center;
  gap: 10px;
}

.card-title-icon {
  font-size: 22px;
  color: var(--primary-color);
}

.card-title {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.card-subtitle {
  font-size: 13px;
  color: var(--text-tertiary);
}

.header-actions {
  display: flex;
  gap: var(--space-6);
}

/* 容量卡片 */
.capacity-card {
  animation: fade-in-up 0.5s ease-out;
}

.capacity-text {
  font-size: 13px;
  color: var(--text-secondary);
  font-weight: 500;
}

.capacity-body {
  display: flex;
  align-items: center;
  gap: var(--space-4);
}

.capacity-progress {
  flex: 1;
}

.capacity-progress :deep(.el-progress__text) {
  display: none;
}

/* 容量条动画：进入时液位从 0 涨到实际占用率，随后冷光沿已用部分持续流动 */
.capacity-progress :deep(.el-progress-bar__inner) {
  /* 宽度由脚本逐帧驱动，关闭组件自带的 width 过渡，液位与数字保持同步 */
  transition: background-color 0.4s ease;
  background-image: linear-gradient(
      100deg,
      rgba(255, 255, 255, 0) 0%,
      rgba(255, 255, 255, 0) 35%,
      rgba(255, 255, 255, 0.42) 50%,
      rgba(255, 255, 255, 0) 65%,
      rgba(255, 255, 255, 0) 100%
  );
  background-size: 150% 100%;
  background-repeat: no-repeat;
  background-position: 200% 0;
  /* 时长由 el-progress 的 duration 属性写成内联样式，样式表里的时长仅作兜底 */
  animation: capacity-flow 3.6s cubic-bezier(0.45, 0.05, 0.55, 0.95) infinite;
}

/* 空冰箱：不显示流动冷光 */
.capacity-progress.is-empty :deep(.el-progress-bar__inner) {
  animation: none;
}

@keyframes capacity-flow {
  0% {
    background-position: 200% 0;
  }

  70%,
  100% {
    background-position: -100% 0;
  }
}


.capacity-rate {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
  min-width: 50px;
  text-align: right;
}

/* 搜索区域 */
.search-section {
  margin-bottom: var(--space-5);
}

/* 列表区域 */
.list-section {
  min-height: 300px;
}

.item-empty {
  padding: var(--space-10) 0;
}

/* 物品表格 */
.item-table-wrapper :deep(.el-table__cell .cell) {
  overflow: visible;

}

.item-table {
  --el-table-border-color: var(--gray-40);
  --el-table-row-hover-bg-color: var(--primary-10);
  width: 100%;
  border-radius: var(--radius-md);
}

.item-table :deep(.el-table__cell) {
  padding: 12px 0;
}

/* 物品名称单元格 */
.item-name-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.item-icon-sm {
  width: 32px;
  height: 32px;
  background: var(--primary-light);
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.item-icon-sm .iconfont {
  font-size: 16px;
  color: var(--primary-color);
}

.item-name-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.item-name-text {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-tags-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.item-category-tag,
.item-storage-tag {
  width: fit-content;
}

.item-category-none {
  font-size: 12px;
  color: var(--text-tertiary);
}

/* 数量 */
.quantity-value-table {
  font-size: 15px;
  font-weight: 700;
  color: var(--primary-color);
}

.quantity-unit-table {
  font-size: 12px;
  color: var(--text-secondary);
  margin-left: 2px;
}

/* 日期文本 */
.date-text {
  font-size: 13px;
  color: var(--text-secondary);
}

/* 保质期标签 */
.shelf-life-tag {
  font-size: 13px;
  color: var(--success-color);
  font-weight: 600;
  background: var(--success-light);
  padding: 2px var(--space-2);
  border-radius: 4px;
}

/* 备注 */
.remark-text {
  font-size: 13px;
  color: var(--text-secondary);
}

/* 操作按钮 */
.action-btns {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.action-btns .custom-button {
  padding: 4px var(--space-2);
  font-size: 14px;
}

.action-btns .custom-button:first-child {
  margin-right: var(--space-2);
}

.action-btns .danger-link {
  color: var(--danger-color);
}

.action-btns .danger-link:hover {
  color: var(--danger-dark);
}

/* 取出菜单 */
.take-out-menu-item {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: var(--space-2) var(--space-4);
  cursor: pointer;
  transition: all 0.3s ease;
  font-size: 14px;
  color: var(--text-primary);
  border-radius: var(--radius-md);

  &:hover {
    background: var(--primary-10);
    color: var(--primary-color);
  }

}

/* 响应式设计 */
@media (max-width: 1100px) {
  .cards-wrapper {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 768px) {
  .back-bar {
    justify-content: space-between;
    gap: var(--space-2);
  }

  .back-bar .custom-button {
    min-height: 44px;
  }

  .cards-wrapper,
  .card,
  .search-card,
  .list-section {
    min-width: 0;
  }

  .search-card > .card-header {
    flex-wrap: wrap;
    align-items: flex-start;
    gap: var(--space-3);
  }

  .card-title-wrapper {
    min-width: 0;
  }

  .header-actions {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
    width: 100%;

    > * {
      min-width: 0;
    }

    > :last-child {
      grid-column: 1 / -1;
    }

    :deep(.custom-button),
    :deep(.logo-button) {
      width: 100%;
      min-height: 44px;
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

  .search-section :deep(.search-bar-wrapper) {
    flex-direction: column;
    align-items: stretch;
  }

  .search-section :deep(.search-input-group),
  .search-section :deep(.sort-control-wrapper) {
    width: 100%;
  }

  .search-section .filter-select {
    width: 100%;
    min-width: 0;
  }

  .search-section :deep(.select-dropdown.is-grid) {
    min-width: 100%;
    max-width: 100%;
  }

  .item-table-wrapper {
    min-width: 0;
    overflow-x: auto;
    overscroll-behavior-x: contain;
  }

  .item-table {
    min-width: 1000px;
  }

  .action-btns .custom-button {
    min-height: 36px;
  }

  .action-btns .custom-button--link {
    min-width: 36px;
    padding: 4px;
  }

  .take-out-menu-item {
    min-height: 44px;
  }
}

@media (max-width: 480px) {
  .card {
    padding: 16px;
  }

  .capacity-card .card-header {
    flex-wrap: wrap;
    gap: var(--space-2);
  }

  .item-table-wrapper {
    border-radius: 8px;
  }
}
</style>

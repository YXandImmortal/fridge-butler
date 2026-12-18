<template>
  <div class="notification-page">
    <!-- 页面标题栏 -->
    <div class="page-header animate-in">
      <div class="page-header-left">
        <i class="iconfont icon-notification page-header-icon"/>
        <h2 class="page-title">消息中心</h2>
        <el-tag v-if="unreadCount > 0" type="danger" size="small" class="unread-tag">
          {{ unreadCount }} 条未读
        </el-tag>
      </div>
      <div class="page-header-actions">
        <CustomButton
            class="refresh-btn"
            @click="handleRefresh"
        >
          <i class="iconfont icon-reload"/>刷新
        </CustomButton>
        <CustomButton
            v-if="unreadCount > 0"
            type="primary"
            @click="handleReadAll"
        >
          <i class="iconfont icon-mail-check"/>全部已读
        </CustomButton>
      </div>
    </div>

    <!-- 主体区域：左侧筛选 + 右侧列表 -->
    <div class="notification-main">
      <!-- 左侧分类筛选面板 -->
      <aside class="category-panel animate-in" style="animation-delay: 0.08s">
        <div class="category-list">
          <div
              v-for="item in summaryItems"
              :key="item.key"
              :class="['category-card', { active: currentType === item.key }]"
              @click="handleTypeChange(item.key)"
          >
            <div class="category-icon-wrapper" :style="{ background: `${item.color}15` }">
              <i :class="['iconfont', item.icon]" :style="{ color: item.color }"/>
            </div>
            <div class="category-info">
              <div class="category-label">{{ item.label }}</div>
              <div class="category-count" :style="{ color: item.count > 0 ? item.color : 'var(--text-tertiary)' }">
                <span style="margin-right: 8px; font-weight: 200;">未读消息</span>{{ item.count }}
              </div>
            </div>
            <div v-if="currentType === item.key" class="active-indicator"/>
          </div>
        </div>
      </aside>

      <!-- 右侧消息列表 -->
      <main class="notification-list-panel animate-in" style="animation-delay: 0.16s">
        <!-- 加载中 -->
        <div v-if="loading && notificationList.length === 0" v-loading="true" class="loading-wrapper"/>

        <!-- 空状态 -->
        <el-empty
            v-else-if="notificationList.length === 0"
            description="暂无消息"
            class="notification-empty"
        >
          <template #image>
            <i class="iconfont icon-notification empty-icon"/>
          </template>
        </el-empty>

        <!-- 消息列表 -->
        <template v-else>
          <el-scrollbar height="700px" view-style="
          display: flex;
          flex-direction: column;
          gap: var(--space-3);
          padding-right: var(--space-4);
          padding-left: var(--space-1);"
          >
            <div
                v-for="(notification, index) in notificationList"
                :key="notification.id"
                :class="[
                'notification-card',
                { unread: notification.status === 'UNREAD' },
                { clickable: getActionRoute(notification) }
              ]"
                :style="{ animationDelay: `${0.2 + index * 0.05}s` }"
                @click="handleCardClick(notification)"
            >
              <!-- 左侧优先级色条 -->
              <div
                  class="priority-bar"
                  :style="{ backgroundColor: getPriorityColor(notification.priority) }"
              />

              <!-- 未读指示点 -->
              <div v-if="notification.status === 'UNREAD'" class="unread-dot"/>

              <!-- 消息内容区 -->
              <div class="notification-content">
                <div class="notification-header">
                  <el-tag
                      :type="getTagType(notification.type)"
                      size="small"
                      class="type-tag"
                      effect="light"
                  >
                    {{ notification.typeLabel }}
                  </el-tag>
                </div>

                <h4 class="notification-title">{{ notification.title }}</h4>
                <p class="notification-body">{{ notification.content }}</p>
              </div>

              <!-- 操作按钮区 + 时间 -->
              <div class="notification-right">
                <div class="notification-actions">
                  <CustomButton
                      v-if="notification.status === 'UNREAD' && notification.actionType !== 'BIND_EMAIL'"
                      type="link"
                      size="small"
                      class="action-btn"
                      @click.stop="handleMarkRead(notification.id)"
                  >
                    标为已读
                  </CustomButton>
                  <CustomButton
                      v-if="notification.actionType === 'BIND_EMAIL'"
                      type="primary"
                      size="small"
                      class="action-btn"
                      @click.stop="handleBindEmail(notification)"
                  >
                    去绑定
                  </CustomButton>
                  <CustomButton
                      v-if="notification.actionType === 'VIEW_GUIDE'"
                      type="primary"
                      size="small"
                      class="action-btn"
                      @click.stop="handleViewGuide(notification)"
                  >
                    去完成指引
                  </CustomButton>
                  <CustomButton
                      type="link"
                      size="small"
                      class="action-btn danger-link"
                      @click.stop="handleDelete(notification.id)"
                  >
                    <i class="iconfont icon-trash"/>
                  </CustomButton>
                </div>
                <span class="notification-time">{{ formatTime(notification.createTime) }}</span>
              </div>
            </div>
          </el-scrollbar>

          <div v-if="listHasMore" class="load-more-wrapper">
            <CustomButton plain size="small" :loading="listLoadingMore" @click="loadMore">
              加载更多
            </CustomButton>
          </div>
        </template>
      </main>
    </div>
    <NotificationTour ref="tourRef"/>

    <!-- 重要通知详情弹窗 -->
    <ImportantNoticeDialog
        v-model="showImportantNoticeDialog"
        :notice="selectedImportantNotice"
        @close="handleNoticeClose"
        @confirm="handleNoticeConfirm"
    />
  </div>
</template>

<script setup lang="ts">
import ImportantNoticeDialog from '@/components/notification/ImportantNoticeDialog.vue'
import NotificationTour from '@/components/tour/NotificationTour.vue'
import {useTourStore, TOUR_SCENES} from '@/stores/tour'
import {computed, onMounted, ref, watch} from 'vue'
import {useRouter} from 'vue-router'
import {storeToRefs} from 'pinia'
import CustomButton from '@/components/ui/CustomButton.vue'
import {useNotificationStore} from '@/stores/notification'
import showMessage from '@/utils/message'

const router = useRouter()
const notificationStore = useNotificationStore()
const tourStore = useTourStore()

const {
  unreadCount,
  summaryItems,
  notificationList,
  currentType,
  loading,
  listHasMore,
  listLoadingMore
} = storeToRefs(notificationStore)

const {
  fetchList,
  loadMore,
  readOne,
  readAll,
  removeOne,
  getActionRoute
} = notificationStore

// ========== 重要通知弹窗 ==========
const selectedImportantNotice = ref<any>(null)
const showImportantNoticeDialog = computed({
  get: () => !!selectedImportantNotice.value,
  set: (val: any) => {
    if (!val) selectedImportantNotice.value = null
  }
})

const handleNoticeClose = async (id: any) => {
  if (id) await readOne(id)
  selectedImportantNotice.value = null
}

const handleNoticeConfirm = async (id: any) => {
  if (id) await readOne(id)
  selectedImportantNotice.value = null
}

// ========== 优先级颜色 ==========
const getPriorityColor = (priority: any) => {
  switch (priority) {
    case 2:
      return 'var(--danger-color)'
    case 1:
      return 'var(--warn-color)'
    default:
      return 'var(--text-tertiary)'
  }
}

// ========== Element Plus Tag 类型映射 ==========
const getTagType = (type: any) => {
  switch (type) {
    case 'EXPIRED':
    case 'EXPIRING_CRITICAL':
    case 'IMPORTANT_NOTICE':
      return 'danger'
    case 'EXPIRING_WARNING':
    case 'CAPACITY_WARNING':
      return 'warning'
    case 'EXPIRING_NOTICE':
      return 'info'
    case 'SYSTEM':
      return undefined
    case 'BIND_EMAIL_REMINDER':
      return 'primary'
    default:
      return 'info'
  }
}

// ========== 时间格式化 ==========
const formatTime = (timeStr: any) => {
  if (!timeStr) return ''
  const date = new Date(timeStr.replace(' ', 'T'))
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  const oneMinute = 60 * 1000
  const oneHour = 60 * oneMinute
  const oneDay = 24 * oneHour

  if (diff < oneMinute) return '刚刚'
  if (diff < oneHour) return `${Math.floor(diff / oneMinute)} 分钟前`
  if (diff < oneDay && date.getDate() === now.getDate()) {
    return `今天 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }
  if (diff < 2 * oneDay && date.getDate() === now.getDate() - 1) {
    return `昨天 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }
  return `${date.getMonth() + 1}/${date.getDate()} ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

// ========== 事件处理 ==========
const handleTypeChange = (type: any) => {
  fetchList(type)
}


const handleRefresh = () => {
  fetchList(currentType.value)
  notificationStore.fetchSummary()
  notificationStore.fetchUnreadCount()
  showMessage.success('刷新成功')
}

const handleMarkRead = async (id: any) => {
  const success = await readOne(id)
  if (success) {
    showMessage.success('已标记为已读')
  }
}

const handleReadAll = async () => {
  const success = await readAll()
  if (success) {
    showMessage.success('已全部标记为已读')
  }
}

const handleDelete = async (id: any) => {
  const success = await removeOne(id)
  if (success) {
    showMessage.success('已删除')
  }
}

const handleBindEmail = async (notification: any) => {
  if (notification.status === 'UNREAD') {
    await readOne(notification.id)
  }
  router.push('/user/center?edit=email')
}

const handleViewGuide = async (notification: any) => {
  if (notification.status === 'UNREAD') {
    await readOne(notification.id)
  }
  tourStore.requestQuickGuide()
}

const handleCardClick = async (notification: any) => {
  // 如果是未读，先标记已读
  if (notification.status === 'UNREAD') {
    await readOne(notification.id)
  }

  // 重要通知类型：使用弹窗展示详情
  if (notification.type === 'IMPORTANT_NOTICE') {
    selectedImportantNotice.value = notification
    return
  }

  // 有跳转则跳转
  const route = getActionRoute(notification)
  if (route) {
    if (notification.actionType === 'VIEW_GUIDE') {
      tourStore.requestQuickGuide()
    }
    router.push(route)
  }
}

// ========== 生命周期 ==========
onMounted(() => {
  notificationStore.fetchSummary()
  fetchList()
})
// 页面引导
const tourRef = ref<any>(null)

watch(() => tourStore.pendingStartScene, (scene: any) => {
  if (scene === TOUR_SCENES.NOTIFICATION) {
    tourRef.value?.start()
  }
})
</script>

<style scoped lang="scss">
.notification-page {
  padding: var(--space-5);
  min-height: 100%;
}

/* ========== 页面标题栏 ========== */
.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-6);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--border-color);
}

.page-header-left {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.page-header-icon {
  font-size: 28px;
  color: var(--primary-color);
}

.page-title {
  font-size: 22px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}

.unread-tag {
  font-weight: 500;
}

.page-header-actions {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.refresh-btn {
  color: var(--text-secondary);
}

/* ========== 主体区域 ========== */
.notification-main {
  display: flex;
  gap: var(--space-5);
}

/* ========== 左侧分类面板 ========== */
.category-panel {
  width: 220px;
  flex-shrink: 0;
}

.category-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.category-card {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  background: var(--card-bg);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  cursor: pointer;
  transition: all 0.3s ease;
  position: relative;
  overflow: hidden;

  &:hover {
    transform: translateX(4px);
    box-shadow: var(--shadow-sm);
  }

  &.active {
    border-color: var(--primary-color);
    background: var(--primary-light);
  }
}

.active-indicator {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: var(--primary-color);
  border-radius: 0 4px 4px 0;
}

.category-icon-wrapper {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;

  .iconfont {
    font-size: 20px;
  }
}

.category-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.category-label {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
}

.category-count {
  font-size: 13px;
  font-weight: 600;
  transition: color 0.3s ease;
}

/* ========== 右侧列表面板 ========== */
.notification-list-panel {
  flex: 1;
  min-width: 0;
}

.loading-wrapper {
  min-height: 300px;
}

.notification-empty {
  padding: var(--space-10) 0;

  .empty-icon {
    font-size: 64px;
    color: var(--text-tertiary);
    opacity: 0.4;
  }
}

/* ========== 消息卡片 ========== */

.notification-card {
  display: flex;
  align-items: flex-start;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  background: var(--card-bg);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  position: relative;
  transition: all 0.3s ease;
  overflow: hidden;

  &.unread {
    background: var(--primary-light);
    border-color: var(--border-light);
  }

  &.clickable {
    cursor: pointer;
  }

  &:hover {
    box-shadow: var(--shadow-md);
    transform: translateX(-2px);

    .notification-actions {
      opacity: 1;
    }
  }
}

.priority-bar {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  border-radius: var(--radius-md) 0 0 var(--radius-md);
}

.unread-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--primary-color);
  flex-shrink: 0;
  margin-top: 6px;
  animation: pulse-dot 2s ease-in-out infinite;
}

@keyframes pulse-dot {
  0%, 100% {
    opacity: 1;
    transform: scale(1);
  }
  50% {
    opacity: 0.6;
    transform: scale(0.85);
  }
}

.notification-content {
  flex: 1;
  min-width: 0;
  padding-left: 4px;
}

.notification-header {
  display: flex;
  align-items: center;
  margin-bottom: var(--space-2);
}

.type-tag {
  font-weight: 500;
}

.notification-right {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  flex-shrink: 0;
}

.notification-time {
  font-size: 12px;
  color: var(--text-tertiary);
  flex-shrink: 0;
}

.notification-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 var(--space-2) 0;
  line-height: 1.4;
}

.notification-body {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.6;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ========== 操作按钮 ========== */
.notification-actions {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  opacity: 0;
  transition: opacity 0.3s ease;
  flex-shrink: 0;
}

.action-btn {
  padding: 4px 8px;

  .iconfont {
    font-size: 14px;
  }
}

.notification-actions .danger-link {
  color: var(--danger-color);
}

.notification-actions .danger-link:hover {
  color: var(--danger-dark);
}

/* ========== 分页 ========== */
.pagination-wrapper {
  margin-top: var(--space-6);
  display: flex;
  justify-content: flex-end;
}

.load-more-wrapper {
  display: flex;
  justify-content: center;
  padding-top: var(--space-4);
}

/* ========== 动画 ========== */
.animate-in {
  animation: fade-in-up 0.5s ease-out both;
}

@keyframes fade-in-up {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* ========== 响应式 ========== */
@media (max-width: 768px) {
  .notification-page {
    box-sizing: border-box;
    min-width: 0;
    padding: var(--space-4) var(--space-3);
  }

  .notification-main {
    flex-direction: column;
    min-width: 0;
  }

  .category-panel {
    width: 100%;
  }

  .category-list {
    flex-direction: row;
    flex-wrap: wrap;
  }

  .category-card {
    flex: 1;
    min-width: 140px;
  }

  .notification-list-panel :deep(.el-scrollbar),
  .notification-list-panel :deep(.el-scrollbar__wrap) {
    height: auto !important;
  }

  .notification-actions {
    opacity: 1;
  }

  .page-header {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--space-3);
  }

  .page-header-actions .custom-button {
    min-height: 44px;
  }
}

@media (max-width: 480px) {
  .category-card {
    gap: var(--space-2);
    padding: var(--space-3);
  }

  .category-icon-wrapper {
    width: 32px;
    height: 32px;
  }

  .category-label {
    font-size: 13px;
  }

  .category-count {
    font-size: 12px;
  }

  .category-count span {
    margin-right: 4px !important;
  }

  .notification-card {
    flex-wrap: wrap;
    gap: var(--space-2);
    padding: var(--space-4);
  }

  .notification-content {
    flex: 1 1 100%;
  }

  .notification-title,
  .notification-body {
    overflow-wrap: anywhere;
  }

  .notification-right {
    box-sizing: border-box;
    width: 100%;
    justify-content: space-between;
    gap: var(--space-2);
    margin-top: var(--space-2);
    padding-left: var(--space-4);
  }

  .notification-actions {
    flex-wrap: wrap;
    gap: var(--space-1);
  }

  .action-btn {
    min-height: 36px;
  }

  .notification-time {
    margin-left: auto;
  }
}
</style>

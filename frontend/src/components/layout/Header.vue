<template>
  <header class="app-header">
    <!-- 左侧 Logo 和标题 -->
    <div class="header-left">
      <button
          class="mobile-menu-button"
          :aria-label="mobileOpen ? '关闭导航菜单' : '打开导航菜单'"
          :aria-expanded="mobileOpen"
          @click="emit('toggle-mobile-menu')"
      >
        <i class="iconfont icon-list"/>
      </button>
      <div class="logo-container">
        <div class="logo-icon" @click="goToUserIndex">
          <Logo/>
        </div>
        <h1 class="app-title">{{ systemName || '冰箱管理系统' }}</h1>
        <div v-if="!isSuperAdmin" class="quick-guide-btn" @click="handleQuickGuideClick" title="快速上手指南">
          <i class="iconfont icon-book-open"/>
        </div>
      </div>
    </div>

    <!-- 中间文本 -->
    <div class="header-center">
      <span class="header-center-text">引擎启动 · 新鲜常驻</span>
    </div>

    <!-- 右侧用户信息和操作 -->
    <div class="header-right">
      <!-- 主题切换 -->
      <ThemeToggle/>

      <!-- 通知图标 -->
      <el-popover
          v-if="!isSuperAdmin"
          trigger="click"
          :width="420"
          popper-class="notification-popover"
          :teleported="true"
          @show="handlePopoverShow"
          transition="el-zoom-in-top"
          popper-style="border-radius: var(--radius-md);"
          :show-arrow="false"
          :offset="10"
      >
        <template #reference>
          <div class="notification-icon">
            <el-badge :value="notificationStore.unreadCount" :hidden="!notificationStore.hasUnread" :max="99">
              <i class="iconfont icon-notification"/>
            </el-badge>
          </div>
        </template>

        <!-- 下拉面板内容 -->
        <div class="notification-dropdown">
          <div class="dropdown-header">
            <span class="dropdown-title">消息通知</span>
            <div class="dropdown-actions">
              <CustomButton
                  v-if="notificationStore.unreadCount > 0"
                  type="link"
                  size="small"
                  @click="handleReadAll"
              >
                全部已读
              </CustomButton>
              <CustomButton
                  type="link"
                  size="small"
                  @click="goToNotificationCenter"
              >
                查看全部
              </CustomButton>
            </div>
          </div>

          <!-- 最近未读消息列表 -->
          <div v-loading="dropdownLoading" class="dropdown-list">
            <template v-if="recentNotifications.length > 0">
              <div
                  v-for="n in recentNotifications"
                  :key="n.id"
                  :class="['dropdown-item', { unread: n.status === 'UNREAD' }]"
                  @click="handleNotificationClick(n)"
              >
                <div v-if="n.status === 'UNREAD'" class="dropdown-item-unread-bar"/>
                <div class="dropdown-item-dot" :style="{ backgroundColor: getPriorityColor(n.priority) }"/>
                <div class="dropdown-item-content">
                  <div class="dropdown-item-title">{{ n.title }}</div>
                  <div class="dropdown-item-time">{{ formatTime(n.createTime) }}</div>
                </div>
                <CustomButton
                    v-if="n.actionType === 'BIND_EMAIL'"
                    type="primary"
                    size="small"
                    @click.stop="handleNotificationClick(n)"
                >
                  去绑定
                </CustomButton>
                <CustomButton
                    v-if="n.actionType === 'VIEW_GUIDE'"
                    type="primary"
                    size="small"
                    @click.stop="handleNotificationClick(n)"
                >
                  去完成指引
                </CustomButton>
              </div>
            </template>
            <el-empty v-else description="暂无新消息" :image-size="60" class="dropdown-empty"/>
          </div>
        </div>
      </el-popover>

      <!-- 用户信息 -->
      <el-popover
          v-model:visible="showUserMenu"
          :trigger="isMobile ? 'click' : 'hover'"
          popper-style="min-width: 140px; max-width: 140px; border-radius: var(--radius-md); padding: var(--space-2);"
          :teleported="true"
          transition="el-zoom-in-top"
          :show-arrow="false"
          :offset="0"
      >
        <template #reference>
          <div class="user-info" :title="userGamificationTooltip">
            <div class="user-avatar">
              <Avatar :avatar-id="currentAvatar" size="small"/>
            </div>
            <div class="user-meta">
              <div class="user-meta-top">
                <span class="user-name">{{ username }}</span>
                <span v-if="showGamificationInfo" class="user-level-badge">
                  <SvgIcon
                      v-for="icon in headerLevelIcons"
                      :key="icon.key"
                      :name="icon.name"
                      :size="12"
                      class="user-level-icon"
                  />
                  <span>Lv.{{ headerLevel }}</span>
                </span>
              </div>
              <div v-if="showGamificationInfo" class="user-exp-bar">
                <div class="user-exp-fill" :style="{ width: `${headerExpProgress}%` }"/>
              </div>
              <div v-if="showGamificationInfo" class="user-exp-line">
                <span class="user-exp-text">{{ headerCurrentExp }} / {{ headerRequiredExp }} EXP</span>
                <span class="user-exp-today">今日 +{{ headerTodayExp }}/{{ headerTodayExpLimit }}</span>
              </div>
            </div>
            <i class="iconfont icon-chevron-down user-arrow" :class="{ 'rotate-180': showUserMenu }"/>
          </div>
        </template>

        <div>
          <div v-if="!isSuperAdmin" class="user-menu-item" @click="goToUserCenter">
            <i class="iconfont icon-user"/>
            <span>个人中心</span>
          </div>
          <div v-if="isSuperAdmin" class="user-menu-item is-warn" @click="handleChangePasswordClick">
            <i class="iconfont icon-lock"/>
            <span>修改密码</span>
          </div>
          <div class="user-menu-item is-danger" @click="handleLogoutClick">
            <i class="iconfont icon-logout"/>
            <span>退出登录</span>
          </div>
        </div>
      </el-popover>
    </div>
    <!-- 修改密码对话框 -->
    <ChangePasswordDialog
        v-model:visible="showChangePasswordDialog"
    />
  </header>
</template>

<script setup lang="ts">
import {onMounted, onUnmounted, ref, computed} from 'vue'
import {useUserStore} from "@/stores/user"
import {useSystemStore} from "@/stores/system"
import {useNotificationStore} from "@/stores/notification"
import {useTourStore, TOUR_SCENES} from "@/stores/tour"
import {useGamificationStore} from "@/stores/gamification"
import {consumePendingRewards} from "@/utils/gamificationNotify"
import {getNotificationList, markAllAsRead, markAsRead} from "@/api/notification"
import type {LevelIconsVO} from '@/api/generated/models'
import Logo from '../brand/Logo.vue'
import Avatar from '../ui/Avatar.vue'
import ThemeToggle from '../ui/ThemeToggle.vue'
import CustomButton from '@/components/ui/CustomButton.vue'
import ChangePasswordDialog from '@/components/ui/ChangePasswordDialog.vue'
import SvgIcon from '@/components/ui/SvgIcon.vue'
import router from "@/router/index";

const userStore = useUserStore()
const systemStore = useSystemStore()
const notificationStore = useNotificationStore()
const gamificationStore = useGamificationStore()
const {username, initUser} = userStore;
const {systemName, getSystemInfo} = systemStore;

// 使用computed确保头像响应式更新，直接从userStore访问avatar状态
const currentAvatar = computed(() => userStore.avatar);

// 判断是否为超级管理员（roleId === 1）
const isSuperAdmin = computed(() => userStore.roleId === 1);

// ==================== 成就信息展示 ====================
const showGamificationInfo = computed(() => {
  return !isSuperAdmin.value && gamificationStore.overview && userStore.isLoggedIn
})

const headerLevel = computed(() => gamificationStore.overview?.level?.currentLevel ?? 1)
const headerLevelTitle = computed(() => gamificationStore.overview?.level?.title ?? '')
const headerTotalExp = computed(() => gamificationStore.overview?.level?.totalExp ?? 0)
const headerCurrentExp = computed(() => gamificationStore.overview?.level?.currentExp ?? 0)
const headerRequiredExp = computed(() => gamificationStore.overview?.level?.requiredExp ?? 100)
const headerTodayExp = computed(() => gamificationStore.overview?.todayExp ?? 0)
const headerTodayExpLimit = computed(() => gamificationStore.overview?.todayExpLimit ?? 150)

const headerExpProgress = computed(() => {
  if (!headerRequiredExp.value || headerRequiredExp.value <= 0) return 0
  return Math.min(100, Math.max(0, (headerCurrentExp.value / headerRequiredExp.value) * 100))
})

const levelIconConfig: Array<{key: keyof LevelIconsVO; name: string}> = [
  {key: 'snowman', name: 'level-snowman'},
  {key: 'iceCream', name: 'level-ice-cream'},
  {key: 'ice', name: 'level-ice'},
  {key: 'snowflake', name: 'level-snowflakes'}
]

const headerLevelIcons = computed(() => {
  const icons = gamificationStore.overview?.level?.icons
  const result: Array<{key: string; name: string}> = []
  levelIconConfig.forEach((item) => {
    const count = Math.max(0, Math.trunc(icons?.[item.key] ?? 0))
    for (let i = 0; i < count; i++) {
      result.push({
        ...item,
        key: `${item.key}-${i}`
      })
    }
  })
  return result
})

const userGamificationTooltip = computed(() => {
  if (!showGamificationInfo.value) {
    return '点击打开用户菜单'
  }
  return `${headerLevelTitle.value} Lv.${headerLevel.value} | 累计 EXP ${headerTotalExp.value} | 今日 +${headerTodayExp.value}/${headerTodayExpLimit.value} EXP`
})

// 控制下拉箭头旋转
const showUserMenu = ref(false);
const isMobile = ref(window.innerWidth <= 768)
const handleResize = () => {
  isMobile.value = window.innerWidth <= 768
}
window.addEventListener('resize', handleResize)
onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
})

// 控制修改密码对话框显示
const showChangePasswordDialog = ref(false);

const props = defineProps({
  mobileOpen: {
    type: Boolean,
    default: false
  }
})

// 定义事件
const emit = defineEmits(['show-logout-dialog', 'start-quick-tour', 'show-guide-dialog', 'toggle-mobile-menu']);

// 下拉面板相关
const dropdownLoading = ref(false)
const recentNotifications = ref<any[]>([])

// 初始化用户信息和系统信息
onMounted(async () => {
  initUser()
  await getSystemInfo()
  if (!isSuperAdmin.value) {
    notificationStore.init()
    // 加载成就总览，并消费可能触发的评分突破等奖励
    await gamificationStore.fetchOverview()
    await consumePendingRewards()
  }
})

onUnmounted(() => {
  if (!isSuperAdmin.value) {
    notificationStore.stopPolling()
  }
})

// ========== 通知下拉面板 ==========
const handlePopoverShow = async () => {
  dropdownLoading.value = true
  try {
    const res = await getNotificationList({status: 0, page: 1, size: 5})
    if (res.code === 200) {
      recentNotifications.value = Array.isArray(res.data) ? res.data : []
    }
    await notificationStore.fetchSummary()
  } catch (error: any) {
    console.error('加载最近消息失败:', error)
  } finally {
    dropdownLoading.value = false
  }
}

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
    return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }
  if (diff < 2 * oneDay && date.getDate() === now.getDate() - 1) {
    return `昨天`
  }
  return `${date.getMonth() + 1}/${date.getDate()}`
}

const handleNotificationClick = async (notification: any) => {
  // 标记已读
  if (notification.status === 'UNREAD') {
    await markAsRead(notification.id)
    notification.status = 'READ'
    notificationStore.fetchUnreadCount()
    notificationStore.fetchSummary()
  }
  // 跳转
  const route = notificationStore.getActionRoute(notification)
  if (route) {
    if (notification.actionType === 'VIEW_GUIDE') {
      tourStore.requestQuickGuide()
    }
    router.push(route)
  } else {
    goToNotificationCenter()
  }
}

const handleReadAll = async () => {
  await markAllAsRead()
  notificationStore.fetchUnreadCount()
  notificationStore.fetchSummary()
  recentNotifications.value.forEach((n: any) => n.status = 'READ')
}

const goToNotificationCenter = () => {
  router.push('/notification/list')
}

// 用户菜单跳转
const goToUserIndex = () => {
  router.push('/user/index')
}

const goToUserCenter = () => {
  showUserMenu.value = false
  router.push('/user/center')
}

// 退出登录
const handleLogoutClick = () => {
  showUserMenu.value = false
  emit('show-logout-dialog')
}

// 修改密码
const handleChangePasswordClick = () => {
  showUserMenu.value = false
  showChangePasswordDialog.value = true
}

const tourStore = useTourStore()

// 快速上手指南
const handleQuickGuideClick = () => {
  if (!tourStore.isSceneCompleted(TOUR_SCENES.GLOBAL_LAYOUT)) {
    // 未完成：直接启动快速指引，不弹窗
    emit('start-quick-tour')
  } else {
    // 已完成：弹出选择对话框
    emit('show-guide-dialog')
  }
}

</script>

<style scoped lang="scss">
.app-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  height: var(--header-height);
  padding: 0 24px;
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  box-shadow: var(--shadow-header);
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 1000;
  transition: all 0.3s ease;
}

.header-left {
  display: flex;
  align-items: center;
}

.logo-container {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo-icon {
  width: 50px;
  height: 50px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.3s ease;
  cursor: pointer;
}

.logo-icon:hover {
  transform: scale(1.05);
}

.logo-icon svg {
  width: 20px;
  height: 20px;
}

.quick-guide-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-left: 12px;
  cursor: pointer;
  color: var(--text-secondary);
  transition: all 0.3s ease;
}

.quick-guide-btn:hover {
  color: var(--primary-color);
  transform: scale(1.1);
}

.quick-guide-btn .iconfont {
  width: 30px;
  height: 30px;
  font-size: 30px;
  display: inline-block;
}

.app-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0;
}

.header-center {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 1;
}

.header-center-text {
  letter-spacing: 15px;
  font-size: 26px;
  font-weight: 500;
  color: var(--text-secondary);
  opacity: 0.6;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 24px;
}

.notification-icon {
  position: relative;
  cursor: pointer;
  color: var(--text-secondary);
  transition: all 0.3s ease;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.notification-icon:hover {
  color: var(--primary-color);
}

.notification-icon:hover :deep(.el-badge) {
  transform: scale(1.1);
  transition: transform 0.3s ease;
}

.notification-icon .iconfont {
  width: 30px;
  height: 30px;
  font-size: 30px;
  display: inline-block;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  outline: none;
  padding: var(--space-1) var(--space-3) var(--space-1) 0;
  transition: all 0.3s ease;
  color: var(--text-secondary);
  background: transparent;
  max-width: 420px;
}

.user-info:hover {
  color: var(--primary-color);
  background: var(--primary-10);
  transform: translateY(-1px);
  box-shadow: var(--shadow-sm);
}

.user-info:hover .user-avatar {
  transform: none;
  box-shadow: 0 0 0 2px var(--primary-color);
}

.user-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.3s ease;
  flex-shrink: 0;
}

.user-meta {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 3px;
  width: auto;
}

.user-meta-top {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  justify-content: space-between;
}

.user-name {
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 120px;
  flex-shrink: 1;
  min-width: 0;
}

.user-level-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 700;
  color: var(--gamification-gold);
  background: rgba(245, 158, 11, 0.12);
  padding: 2px 8px;
  border-radius: 9999px;
  flex-shrink: 0;
}

.user-level-icon {
  flex-shrink: 0;
}

.user-exp-bar {
  width: 100%;
  height: 5px;
  background: var(--input-bg);
  border-radius: 9999px;
  overflow: hidden;
  box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.06);
}

.user-exp-fill {
  height: 100%;
  background: var(--gradient-btn);
  border-radius: 9999px;
  transition: width 0.6s ease;
}

.user-exp-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  width: 100%;
  line-height: 1;
}

.user-exp-text {
  font-size: 11px;
  color: var(--text-secondary);
}

.user-exp-today {
  font-size: 11px;
  color: var(--text-tertiary);
}

.user-arrow {
  font-size: var(--space-5);
  transition: transform 0.3s ease;
  flex-shrink: 0;
}

.user-arrow.rotate-180 {
  transform: rotate(180deg);
}

/* ========== 通知下拉面板样式 ========== */
.notification-dropdown {
  padding: 0;
}

.dropdown-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid var(--border-color);
}

.dropdown-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.dropdown-actions {
  display: flex;
  align-items: center;
  gap: var(--space-1);
}

.dropdown-list {
  max-height: 200px;
  overflow-y: auto;
  overflow-x: hidden;
  padding: var(--space-2) 0;
}

.dropdown-item {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  cursor: pointer;
  transition: all 0.2s ease;
  border-bottom: 1px solid var(--border-color);
  position: relative;
  overflow: hidden;

  &:last-child {
    border-bottom: none;
  }

  &:hover {
    background: var(--gray-30);
    transform: translateX(2px);
  }

  &.unread {
    background: transparent;

    .dropdown-item-title {
      font-weight: 600;
      color: var(--text-primary);
    }
  }
}

.dropdown-item-unread-bar {
  position: absolute;
  left: 0;
  top: 8px;
  bottom: 8px;
  width: 3px;
  background: var(--primary-color);
  border-radius: 0 2px 2px 0;
}

.dropdown-item-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.dropdown-item-content {
  flex: 1;
  min-width: 0;
}

.dropdown-item-title {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  line-height: 1.4;
}

.dropdown-item-time {
  font-size: 11px;
  color: var(--text-tertiary);
  margin-top: 2px;
}

.dropdown-empty {
  padding: var(--space-6) 0;
}

.user-menu-item {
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

  .iconfont {
    font-size: 14px;
  }

  &.is-danger {
    color: var(--danger-color);
  }

  &.is-warn {
    color: var(--warn-color);
  }

  &:hover {
    background: var(--primary-10);
  }
}

.mobile-menu-button {
  display: none;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .app-header {
    padding: 0 12px;
  }

  .mobile-menu-button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 44px;
    height: 44px;
    flex-shrink: 0;
    padding: 0;
    border: 0;
    border-radius: var(--radius-md);
    background: transparent;
    color: var(--text-secondary);
    cursor: pointer;
  }

  .mobile-menu-button:hover {
    color: var(--primary-color);
    background: var(--primary-10);
  }

  .mobile-menu-button .iconfont {
    font-size: 22px;
  }

  .header-left,
  .logo-container {
    min-width: 0;
  }

  .app-title {
    max-width: 160px;
    overflow: hidden;
    font-size: 18px;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  .header-center {
    display: none;
  }

  .header-right {
    gap: 12px;
    flex-shrink: 0;
  }

  .user-name {
    max-width: 80px;
  }

  .user-exp-bar,
  .user-exp-line {
    display: none;
  }
}

@media (max-width: 480px) {
  .app-title {
    max-width: 120px;
    font-size: 16px;
  }

  .logo-icon {
    width: 36px;
    height: 44px;
  }

  .quick-guide-btn {
    display: none;
  }

  .header-right {
    gap: 8px;
  }

  .user-meta {
    display: none;
  }

  .user-info {
    gap: 0;
    padding: 0;
  }

  .user-arrow {
    display: none;
  }
}
</style>

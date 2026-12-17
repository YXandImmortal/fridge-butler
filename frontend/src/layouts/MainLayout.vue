<template>
  <div class="main-layout">
    <!-- 头部组件 -->
    <Header
        :mobile-open="mobileSidebarOpen"
        @toggle-mobile-menu="mobileSidebarOpen = !mobileSidebarOpen"
        @show-logout-dialog="showLogoutDialog = true"
        @start-quick-tour="handleStartQuickTour"
        @show-guide-dialog="showGuideTypeDialog = true"
    />

    <!-- 左侧导航栏 -->
    <Sidebar
        :mobile-open="mobileSidebarOpen"
        @close="mobileSidebarOpen = false"
    />

    <!-- 主内容区域（唯一滚动容器） -->
    <main ref="contentRef" class="main-layout__content">
      <router-view/>
    </main>

    <button
        v-if="mobileSidebarOpen"
        class="mobile-sidebar-overlay"
        aria-label="关闭导航菜单"
        @click="mobileSidebarOpen = false"
    />

    <!-- 底部版权信息 -->
    <CopyrightFooter/>

    <!-- 登出确认对话框 -->
    <ConfirmDialog
        v-model:visible="showLogoutDialog"
        title="退出登录"
        message="您确定要退出登录吗？"
        confirm-text="确定"
        cancel-text="取消"
        @confirm="handleLogout"
    />

    <!-- 全局布局引导 -->
    <QuickGuideTour ref="tourRef" @finish="handleTourFinish" @close="handleTourFinish"/>

    <!-- 指引类型选择对话框 -->
    <GuideTypeDialog
        v-model:visible="showGuideTypeDialog"
        v-model="guideType"
        @confirm="handleGuideTypeConfirm"
    />

    <!-- 重要通知全局弹窗 -->
    <ImportantNoticeDialog
        v-model="showImportantNotice"
        :notice="notificationStore.latestImportantNotice"
        @close="handleNoticeClose"
        @confirm="handleNoticeConfirm"
    />

    <!-- 强制修改密码弹窗（超级管理员首次登录） -->
    <ForceChangePasswordDialog
        v-model:visible="showForceChangePassword"
        @success="handleForceChangePasswordSuccess"
    />
  </div>
</template>

<script setup lang="ts">
import {onMounted, onUnmounted, ref, nextTick, computed, watch} from 'vue'
import {useRouter} from 'vue-router'
import Header from '@/components/layout/Header.vue'
import Sidebar from '@/components/layout/Sidebar.vue'
import CopyrightFooter from '@/components/layout/CopyrightFooter.vue'
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue'
import QuickGuideTour from '@/components/tour/QuickGuideTour.vue'
import GuideTypeDialog from '@/components/tour/GuideTypeDialog.vue'
import showMessage from '@/utils/message'
import {useSystemStore} from '@/stores/system'
import {useUserStore} from '@/stores/user'
import {useTourStore, TOUR_SCENES} from '@/stores/tour'
import {useNotificationStore} from '@/stores/notification'
import {useGamificationStore} from '@/stores/gamification'
import ImportantNoticeDialog from '@/components/notification/ImportantNoticeDialog.vue'
import ForceChangePasswordDialog from '@/components/ui/ForceChangePasswordDialog.vue'

const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()
const tourStore = useTourStore()
const notificationStore = useNotificationStore()
const gamificationStore = useGamificationStore()
const {getSystemInfo} = systemStore
const {logout} = userStore

// 控制登出确认对话框显示/隐藏
const showLogoutDialog = ref(false)

// 控制指引类型选择对话框显示/隐藏
const showGuideTypeDialog = ref(false)

// 控制强制修改密码对话框显示
const showForceChangePassword = ref(false)

const mobileSidebarOpen = ref(false)

// 主内容区引用：桌面端它是唯一滚动容器
const contentRef = ref<HTMLElement | null>(null)

// 路由切换后回到顶部：桌面端重置内容区滚动位置，移动端重置页面滚动位置
watch(() => router.currentRoute.value.fullPath, async () => {
  await nextTick()
  if (window.innerWidth <= 768) {
    window.scrollTo({top: 0, left: 0, behavior: 'auto'})
  } else {
    contentRef.value?.scrollTo({top: 0, left: 0, behavior: 'auto'})
  }
})

watch(mobileSidebarOpen, (open: any) => {
  document.documentElement.style.overflow = open ? 'hidden' : ''
})

onUnmounted(() => {
  document.documentElement.style.overflow = ''
})

// 监听强制修改密码状态，状态变为 true 时立即弹出弹窗
// 不受子组件挂载顺序影响
watch(() => userStore.requirePasswordChange, (val: any) => {
  if (val && userStore.roleId === 1) {
    showForceChangePassword.value = true
  }
}, { immediate: true })

// Tour 是否正在进行中
const tourActive = ref(false)

// 重要通知弹窗显示控制（Tour 进行期间不弹出）
const showImportantNotice = computed({
    get: () => !tourActive.value && !!notificationStore.latestImportantNotice,
    set: (val: any) => {
        if (!val && notificationStore.latestImportantNotice) {
            notificationStore.dismissImportantNotice(notificationStore.latestImportantNotice.id)
        }
    }
})

// 当前选择的指引类型
const guideType = ref('page')

// 全局布局引导组件引用
const tourRef = ref<any>(null)

// 初始化系统信息
onMounted(async () => {
  await getSystemInfo()

  // 首次登录自动播放全局布局引导（仅普通用户可见）
  nextTick(() => {
    setTimeout(() => {
      if (userStore.roleId === 2 && !tourStore.isSceneCompleted(TOUR_SCENES.GLOBAL_LAYOUT)) {
        tourActive.value = true
        tourRef.value?.start()
      }
    }, 800)
  })
})

// 强制修改密码成功回调
const handleForceChangePasswordSuccess = () => {
    userStore.clearRequirePasswordChange()
}

// 封装：确保在首页后启动 Tour（AI 聊天区元素仅在首页存在）
const startTourWithRouteCheck = () => {
  const currentPath = router.currentRoute.value.path
  if (currentPath !== '/user/index') {
    showMessage.info('正在跳转至首页开始引导...')
    router.push('/user/index').then(() => {
      nextTick(() => {
        setTimeout(() => {
          tourActive.value = true
          tourRef.value?.start()
        }, 300)
      })
    })
  } else {
    nextTick(() => {
      tourActive.value = true
      tourRef.value?.start()
    })
  }
}

// 处理直接启动快速指引（未完成时）
const handleStartQuickTour = () => {
  startTourWithRouteCheck()
}

// 路由名称到 Tour 场景的映射
const routeSceneMap: Record<string, any> = {
  'user-index': TOUR_SCENES.USER_INDEX,
  'user-center': TOUR_SCENES.USER_CENTER,
  'user-about': TOUR_SCENES.ABOUT,
  'fridge-list': TOUR_SCENES.FRIDGE_LIST,
  'fridge-detail': TOUR_SCENES.FRIDGE_DETAIL,
  'fridge-items': TOUR_SCENES.ITEM_MANAGE,
  'data-center': TOUR_SCENES.DATA_CENTER,
  'item-category-list': TOUR_SCENES.ITEM_CATEGORY,
  'item-unit-type-list': TOUR_SCENES.ITEM_UNIT_TYPE,
  'notification-list': TOUR_SCENES.NOTIFICATION,
  'purchase-plan': TOUR_SCENES.PURCHASE_PLAN,
  'purchase-tasks': TOUR_SCENES.PURCHASE_TASK,
  'purchase-check-in': TOUR_SCENES.PURCHASE_CHECK_IN,
}

// 监听消息中心/Header 发来的快速指引请求
watch(() => tourStore.pendingQuickGuide, (val: any) => {
  if (val) {
    startTourWithRouteCheck()
  }
})

// 处理指引类型选择确认
const handleGuideTypeConfirm = (mode: any) => {
  if (mode === 'quick') {
    // 快速指引：重置场景，确保在首页后启动 Tour
    tourStore.resetScene(TOUR_SCENES.GLOBAL_LAYOUT)
    startTourWithRouteCheck()
  } else if (mode === 'page') {
    // 页面指引：直接触发当前页面对应的 Tour
    const currentRouteName = router.currentRoute.value.name
    const scene = routeSceneMap[currentRouteName as string]
    if (scene) {
      tourStore.startScene(scene)
    } else {
      showMessage.info('当前页面暂无页面指引')
    }
  }
}

// 处理退出登录
const handleLogout = () => {
  logout()
  gamificationStore.reset()
  showLogoutDialog.value = false
  router.push('/login')
  showMessage.info('已退出登录')
}

// 处理重要通知关闭（点击X、遮罩、ESC）
const handleNoticeClose = (id: any) => {
    notificationStore.readImportantNotice(id)
}

// 处理重要通知确认（点击"我知道了"）
const handleNoticeConfirm = (id: any) => {
    notificationStore.readImportantNotice(id)
}

// Tour 结束（完成或中途关闭）
const handleTourFinish = () => {
    tourActive.value = false
}
</script>

<style scoped lang="scss">
.main-layout {
  display: grid;
  grid-template-rows: auto minmax(0, 1fr) auto;
  grid-template-columns: var(--sidebar-width) minmax(0, 1fr);
  grid-template-areas:
    'header header'
    'sidebar content'
    'footer footer';
  height: 100vh;
  height: 100dvh;
}

.main-layout__content {
  grid-area: content;
  min-height: 0;
  overflow-y: auto;
  background: var(--main-content-bg);
  padding: var(--space-5);
}

.mobile-sidebar-overlay {
  display: none;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .main-layout {
    grid-template-columns: minmax(0, 1fr);
    grid-template-areas:
      'header'
      'content'
      'footer';
    height: auto;
    min-height: 100dvh;
  }

  .main-layout__content {
    width: 100%;
    min-width: 0;
    max-width: 100%;
    overflow-y: visible;
    padding: var(--space-4);
  }

  .mobile-sidebar-overlay {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 1100;
    padding: 0;
    border: 0;
    background: var(--overlay-bg);
    cursor: pointer;
  }
}

/* 小屏幕适配 */
@media (max-width: 480px) {
  .main-layout__content {
    padding: var(--space-3);
  }
}
</style>

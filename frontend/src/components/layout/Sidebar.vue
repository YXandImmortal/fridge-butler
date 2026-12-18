<template>
  <aside
      class="app-sidebar"
      :class="{ 'mobile-open': mobileOpen }"
      :inert="isMobile && !mobileOpen"
  >
    <button class="sidebar-close" aria-label="关闭导航菜单" @click="emit('close')">
      <i class="iconfont icon-close"/>
    </button>

    <!-- 导航菜单 -->
    <nav class="sidebar-nav">
      <ul class="nav-menu">
        <!-- 动态菜单 -->
        <li
            v-for="feature in menuFeatures"
            :key="feature.id"
            :class="[
            'nav-item',
            {
              active: isMenuActive(feature),
              expanded: isExpanded(feature.id)
            }
          ]"
        >
          <!-- 有子菜单的情况：点击展开/收起 -->
          <button
              v-if="hasChildren(feature)"
              type="button"
              class="nav-link nav-link--parent"
              :aria-expanded="isExpanded(feature.id)"
              @click="toggleExpand(feature.id)"
          >
            <span class="nav-icon">
              <i v-if="feature.icon" class="iconfont" :class="feature.icon"/>
              <svg v-else xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor">
                <path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>
              </svg>
            </span>
            <span class="nav-text">{{ feature.name }}</span>
            <!-- 展开箭头 -->
            <i class="iconfont icon-chevron-down arrow-icon" :class="{ expanded: isExpanded(feature.id) }"/>
          </button>

          <!-- 无子菜单的情况：router-link 跳转 -->
          <router-link
              v-else
              :to="feature.path || '/'"
              class="nav-link"
          >
            <div class="nav-icon">
              <i v-if="feature.icon" class="iconfont" :class="feature.icon"/>
              <svg v-else xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor">
                <path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/>
              </svg>
            </div>
            <span class="nav-text">{{ feature.name }}</span>
          </router-link>

          <!-- 子菜单 -->
          <transition name="submenu">
            <ul v-if="hasChildren(feature) && isExpanded(feature.id)" class="sub-menu">
              <li
                  v-for="child in feature.children"
                  :key="child.id"
                  :class="['sub-nav-item', { active: isActive(child.path) }]"
              >
                <router-link :to="child.path || '/'" class="sub-nav-link">
                  <span class="sub-nav-dot"></span>
                  <span class="sub-nav-text">{{ child.name }}</span>
                </router-link>
              </li>
            </ul>
          </transition>
        </li>
      </ul>
    </nav>

    <!-- 每日小贴士（默认折叠为一行入口，点击展开） -->
    <div v-if="userStore.roleId !== 1" class="daily-tip-section">
      <button
          type="button"
          class="tip-toggle"
          :aria-expanded="tipExpanded"
          aria-label="展开或收起今日小贴士"
          @click="toggleTip"
      >
        <span class="tip-emoji">{{ tip ? tip.emoji : '💡' }}</span>
        <span class="tip-toggle-title">{{ tip ? tip.title : '今日小贴士' }}</span>
        <i class="iconfont icon-chevron-down tip-toggle-arrow" :class="{ expanded: tipExpanded }"/>
      </button>

      <div class="tip-collapse" :class="{ 'is-open': tipExpanded }" :inert="!tipExpanded">
        <div class="tip-collapse-inner">
          <div class="daily-tip-card">
            <!-- 加载中 -->
            <div v-if="tipLoading" class="tip-loading">
              <div class="tip-loading-spinner"></div>
              <span class="tip-loading-text">正在加载今日小贴士...</span>
            </div>

            <!-- 内容区 -->
            <template v-else-if="tip">
              <!-- 类型标签 -->
              <div class="tip-header">
                <span
                    class="tip-type-badge"
                    :style="typeBadgeStyle"
                >
                  {{ tip.typeLabel }}
                </span>
              </div>

              <!-- 正文 -->
              <p class="tip-content">{{ tip.content }}</p>

              <!-- 谜语答案（交互式） -->
              <div v-if="tip.type === 'RIDDLE' && tip.answer" class="tip-riddle-answer">
                <button
                    v-if="!showAnswer"
                    class="tip-answer-btn"
                    @click="showAnswer = true"
                >
                  看答案 👀
                </button>
                <transition name="fade">
                  <p v-if="showAnswer" class="tip-answer-text">
                    答案：{{ tip.answer }}
                  </p>
                </transition>
              </div>

              <!-- 日期 -->
              <div class="tip-footer">
                <span class="tip-date">{{ tip.date }}</span>
              </div>
            </template>

            <!-- 空状态 -->
            <div v-else class="tip-empty">
              <span class="tip-empty-icon">📝</span>
              <span class="tip-empty-text">今日暂无小贴士</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import {onMounted, onUnmounted, ref, computed, watch} from 'vue'
import {storeToRefs} from 'pinia'
import {useSystemStore} from "@/stores/system"
import {useUserStore} from '@/stores/user'
import {useRoute} from 'vue-router'
import {getTodayTip} from '@/api/dailyTip'

const systemStore = useSystemStore()
const userStore = useUserStore()
// 状态用 storeToRefs 保持响应式：后端菜单更新后无需整页刷新即可生效
const {userIndexFeatures} = storeToRefs(systemStore)
const {getSystemInfo} = systemStore
const route = useRoute()
const props = defineProps({
  mobileOpen: {
    type: Boolean,
    default: false
  }
})
const emit = defineEmits(['close'])
const isMobile = ref(window.innerWidth <= 768)

const handleResize = () => {
  isMobile.value = window.innerWidth <= 768
  if (!isMobile.value) emit('close')
}

interface SidebarMenuItem {
  id?: string | number
  name?: string
  icon?: string
  path?: string
  children?: SidebarMenuItem[]
}

// 管理员侧边栏菜单
const adminFeatures: SidebarMenuItem[] = [
  {id: 'admin-dashboard', name: '数据看板', icon: 'icon-chart', path: '/super-admin/dashboard'},
  {id: 'admin-health', name: '系统健康', icon: 'icon-heart', path: '/super-admin/health'},
  {id: 'admin-users', name: '用户管理', icon: 'icon-users', path: '/super-admin/users'},
  {id: 'admin-activation-keys', name: '密钥管理', icon: 'icon-key', path: '/super-admin/activation-keys'},
  {id: 'admin-logs', name: '操作日志', icon: 'icon-script-text', path: '/super-admin/logs'},
  {id: 'admin-notification', name: '通知发布', icon: 'icon-megaphone', path: '/super-admin/notification'},
  {id: 'admin-system', name: '系统配置', icon: 'icon-sliders', path: '/super-admin/system'},
  {id: 'admin-ai', name: 'AI 配置', icon: 'icon-deepseek', path: '/super-admin/ai'},
]

// 根据角色切换菜单
const menuFeatures = computed<SidebarMenuItem[]>(() => {
  if (userStore.roleId === 1) {
    return adminFeatures
  }
  return userIndexFeatures.value
})

// 记录展开的菜单 ID
const expandedMenus = ref(new Set<string | number>())

const hasChildren = (feature: SidebarMenuItem) => {
  return !!feature.children?.length
}

const isExpanded = (id?: string | number) => {
  return id != null && expandedMenus.value.has(id)
}

const toggleExpand = (id?: string | number) => {
  if (id == null) return
  if (expandedMenus.value.has(id)) {
    expandedMenus.value.delete(id)
  } else {
    expandedMenus.value.add(id)
  }
}

// 检查当前路径是否与菜单项路径匹配
// 支持子路由高亮：当前路径以菜单路径开头，且菜单路径不是根路径
const isActive = (path?: string) => {
  if (!path) return false
  if (route.path === path) return true
  return path !== '/' && route.path.startsWith(path + '/')
}

// 判断父菜单是否处于激活状态（自身路径匹配 或 任一子菜单匹配）
const isMenuActive = (feature: SidebarMenuItem) => {
  if (isActive(feature.path)) return true
  return feature.children?.some((child) => isActive(child.path)) ?? false
}

// 自动展开包含当前激活子路由的父菜单
const autoExpandActiveParent = () => {
  menuFeatures.value.forEach((feature) => {
    if (hasChildren(feature)) {
      const hasActiveChild = feature.children?.some((child) => isActive(child.path)) ?? false
      if (hasActiveChild && feature.id != null) {
        expandedMenus.value.add(feature.id)
      }
    }
  })
}

// 路由变化时自动展开对应的父菜单，并在移动端关闭抽屉
watch(() => route.path, () => {
  autoExpandActiveParent()
  if (isMobile.value) emit('close')
}, {immediate: true})

onMounted(async () => {
  window.addEventListener('resize', handleResize)
  await getSystemInfo()
  await loadTodayTip()
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
})

// ==================== 每日小贴士 ====================
const tip = ref<any>(null)
const tipLoading = ref(false)
const showAnswer = ref(false)

const TIP_CACHE_KEY = 'fridge_daily_tip_cache'

// 展开态：默认折叠为一行入口，记住用户的选择
const TIP_EXPANDED_KEY = 'fridge_sidebar_tip_expanded'
const tipExpanded = ref(false)
try {
  tipExpanded.value = localStorage.getItem(TIP_EXPANDED_KEY) === 'true'
} catch {
  // 存储不可用时保持默认折叠
}

const toggleTip = () => {
  tipExpanded.value = !tipExpanded.value
  try {
    localStorage.setItem(TIP_EXPANDED_KEY, String(tipExpanded.value))
  } catch {
    // 忽略存储失败
  }
}

// 类型对应的颜色配置
const typeColorMap: Record<string, { color: string; bg: string }> = {
  FACT: {
    color: 'var(--color-primary-400)',
    bg: 'var(--primary-10)'
  },
  TIP: {
    color: 'var(--color-emerald)',
    bg: 'rgba(129, 199, 132, 0.15)'
  },
  JOKE: {
    color: 'var(--color-pink-500)',
    bg: 'rgba(244, 143, 177, 0.15)'
  },
  RIDDLE: {
    color: 'var(--color-purple-500)',
    bg: 'rgba(179, 157, 219, 0.15)'
  }
}

const typeBadgeStyle = computed(() => {
  const config = typeColorMap[tip.value?.type] || typeColorMap.FACT
  return {
    color: config.color,
    backgroundColor: config.bg
  }
})

// 加载今日小贴士（带本地缓存）
const loadTodayTip = async () => {
  tipLoading.value = true
  try {
    // 1. 先尝试读取本地缓存
    const cached = localStorage.getItem(TIP_CACHE_KEY)
    if (cached) {
      try {
        const {date, data} = JSON.parse(cached)
        const today = new Date().toISOString().split('T')[0]
        if (date === today && data) {
          tip.value = data
          tipLoading.value = false
          return
        }
      } catch {
        // 缓存解析失败，继续请求
      }
    }

    // 2. 缓存无效，请求接口
    const res = await getTodayTip()
    if (res.code === 200 && res.data) {
      tip.value = res.data
      // 写入缓存
      const today = new Date().toISOString().split('T')[0]
      localStorage.setItem(TIP_CACHE_KEY, JSON.stringify({
        date: today,
        data: res.data
      }))
    }
  } catch (error: any) {
    // 静默请求失败：保持空态，不打断导航
    console.error('获取今日小贴士失败:', error)
    tip.value = null
  } finally {
    tipLoading.value = false
  }
}
</script>

<style scoped lang="scss">
.app-sidebar {
  grid-area: sidebar;
  width: var(--sidebar-width);
  height: 100%;
  min-height: 0;
  background: var(--card-bg);
  border-right: 1px solid var(--border-color);
  display: flex;
  flex-direction: column;
}

.nav-icon .iconfont {
  font-size: var(--font-size-lg);
}

.sidebar-nav {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  min-height: 0;
  padding: 24px 0;
}

.nav-menu {
  list-style: none;
  padding: 0;
  margin: 0;
}

.nav-item {
  margin-bottom: 4px;
}

.nav-link {
  display: flex;
  align-items: center;
  gap: 16px;
  width: 100%;
  padding: 12px 24px;
  border: 0;
  background: transparent;
  font: inherit;
  text-align: left;
  color: var(--text-secondary);
  text-decoration: none;
  border-radius: 0 12px 12px 0;
  transition: background-color 0.3s ease, color 0.3s ease;
  position: relative;
  cursor: pointer;
  user-select: none;
}

.nav-link:hover {
  background: var(--primary-10);
  color: var(--primary-color);
}

.nav-link:focus-visible {
  outline: 2px solid var(--primary-color);
  outline-offset: -2px;
}

.nav-item.active > .nav-link,
.nav-item.active > .nav-link--parent {
  background: var(--primary-light);
  color: var(--primary-color);
  font-weight: 600;
}

.nav-item.active > .nav-link::before,
.nav-item.active > .nav-link--parent::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: var(--primary-color);
  border-radius: 0 4px 4px 0;
}

.nav-icon {
  margin-left: 12px;
  width: 20px;
  height: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: color 0.3s ease;
  flex-shrink: 0;
}

.nav-icon svg {
  width: 20px;
  height: 20px;
}

.nav-text {
  font-size: var(--font-size-base);
  font-weight: 500;
  transition: color 0.3s ease;
  flex: 1;
}

/* 展开箭头 */
.arrow-icon {
  width: 18px;
  height: 18px;
  transition: transform 0.3s ease;
  flex-shrink: 0;
  opacity: 0.6;
}

.arrow-icon.expanded {
  transform: rotate(180deg);
}

/* 子菜单 */
.sub-menu {
  list-style: none;
  padding: 4px 0 4px 0;
  margin: 0;
  overflow: hidden;
}

.sub-nav-item {
  margin-bottom: 2px;
}

.sub-nav-link {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 24px 10px 52px;
  color: var(--text-secondary);
  text-decoration: none;
  border-radius: 0 12px 12px 0;
  transition: background-color 0.3s ease, color 0.3s ease;
  position: relative;
}

.sub-nav-link:hover {
  background: var(--primary-10);
  color: var(--primary-color);
}

.sub-nav-link:focus-visible {
  outline: 2px solid var(--primary-color);
  outline-offset: -2px;
}

.sub-nav-item.active .sub-nav-link {
  background: var(--primary-light);
  color: var(--primary-color);
  font-weight: 600;
}

.sub-nav-item.active .sub-nav-link::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: var(--primary-color);
  border-radius: 0 4px 4px 0;
}

.sub-nav-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.4;
  flex-shrink: 0;
}

.sub-nav-item.active .sub-nav-dot {
  opacity: 1;
}

.sub-nav-text {
  font-size: var(--font-size-sm);
  font-weight: 500;
}

/* 子菜单展开/收起动画 */
.submenu-enter-active,
.submenu-leave-active {
  transition: opacity 0.3s ease, max-height 0.3s ease;
}

.submenu-enter-from,
.submenu-leave-to {
  opacity: 0;
  max-height: 0;
}

.submenu-enter-to,
.submenu-leave-from {
  opacity: 1;
  max-height: 300px;
}

/* =========================================================
 * 每日小贴士区域
 * ========================================================= */
.daily-tip-section {
  flex-shrink: 0;
  padding: 0 16px 16px;
  margin-top: var(--space-3);
}

/* 折叠态的一行入口 */
.tip-toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  background: var(--card-bg);
  color: var(--text-primary);
  font-family: inherit;
  font-size: var(--font-size-base);
  text-align: left;
  cursor: pointer;
  transition: background-color 0.3s ease, border-color 0.3s ease;
}

.tip-toggle:hover {
  background: var(--primary-10);
  border-color: var(--primary-color);
}

.tip-toggle-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 500;
}

.tip-toggle-arrow {
  flex-shrink: 0;
  font-size: var(--font-size-base);
  opacity: 0.6;
  transition: transform 0.3s cubic-bezier(0.22, 1, 0.36, 1);
}

.tip-toggle-arrow.expanded {
  transform: rotate(180deg);
}

/* 折叠/展开过渡：便签从入口行向下展开，收起更快 */
.tip-collapse {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition:
    grid-template-rows 0.24s cubic-bezier(0.4, 0, 1, 1),
    opacity 0.18s ease;
}

.tip-collapse.is-open {
  grid-template-rows: 1fr;
  opacity: 1;
  transition:
    grid-template-rows 0.34s cubic-bezier(0.22, 1, 0.36, 1),
    opacity 0.28s ease 0.05s;
}

.tip-collapse-inner {
  min-height: 0;
  overflow: hidden;
}

.daily-tip-card {
  margin-top: 8px;
  max-height: min(340px, 40vh);
  overflow: hidden;
  background: var(--card-bg);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  padding: 16px 20px 20px;
  display: flex;
  flex-direction: column;
}

/* 加载状态 */
.tip-loading {
  flex: 1;
  min-height: 120px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--text-tertiary);
}

.tip-loading-spinner {
  width: 28px;
  height: 28px;
  border: 2px solid var(--primary-10);
  border-top-color: var(--primary-color);
  border-radius: 50%;
  animation: tip-spin 0.8s linear infinite;
}

@keyframes tip-spin {
  to {
    transform: rotate(360deg);
  }
}

.tip-loading-text {
  font-size: var(--font-size-sm);
}

/* 头部 */
.tip-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.tip-emoji {
  font-size: var(--font-size-xl);
  line-height: 1;
}

.tip-type-badge {
  font-size: var(--font-size-xs);
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 20px;
  letter-spacing: 0.5px;
}

/* 正文 */
.tip-content {
  font-size: var(--font-size-md);
  line-height: 1.7;
  color: var(--text-secondary);
  margin: 0;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

/* 谜语答案 */
.tip-riddle-answer {
  margin-top: 12px;
}

.tip-answer-btn {
  width: 100%;
  padding: 8px 0;
  font-size: var(--font-size-sm);
  font-weight: 500;
  color: var(--primary-color);
  background: var(--primary-10);
  border: 1px dashed var(--primary-30);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition: background-color 0.25s ease;

  &:hover {
    background: var(--primary-light);
  }
}

.tip-answer-text {
  font-size: var(--font-size-sm);
  font-weight: 600;
  color: var(--color-purple-500);
  background: rgba(179, 157, 219, 0.12);
  padding: 10px 14px;
  border-radius: var(--radius-sm);
  margin: 0;
  text-align: center;
}

/* 底部日期 */
.tip-footer {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--border-color);
  text-align: right;
}

.tip-date {
  font-size: var(--font-size-xs);
  color: var(--text-tertiary);
}

/* 空状态 */
.tip-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-tertiary);
}

.tip-empty-icon {
  font-size: var(--font-size-xl);
  opacity: 0.6;
}

.tip-empty-text {
  font-size: var(--font-size-sm);
}

/* 淡入淡出动画 */
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.3s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}

.sidebar-close {
  display: none;
}

/* 响应式设计 */
@media (max-width: 768px) {
  .app-sidebar {
    position: fixed;
    width: min(82vw, 280px);
    max-width: calc(100vw - 48px);
    height: 100dvh;
    top: 0;
    left: 0;
    z-index: 1200;
    transform: translateX(-105%);
    visibility: hidden;
    transition: transform 0.3s ease, visibility 0.3s ease;
  }

  .app-sidebar.mobile-open {
    transform: translateX(0);
    visibility: visible;
  }

  .sidebar-close {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    position: absolute;
    top: 12px;
    right: 12px;
    z-index: 1;
    width: 40px;
    height: 40px;
    padding: 0;
    border: 1px solid var(--border-color);
    border-radius: 50%;
    background: var(--input-bg);
    color: var(--text-secondary);
    cursor: pointer;
  }

  .sidebar-close:hover {
    color: var(--primary-color);
    border-color: var(--primary-color);
  }

  .sidebar-nav {
    padding: 64px 0 16px;
  }

  .nav-link {
    min-height: 44px;
    padding: 12px 16px;
    gap: 12px;
  }

  .nav-text {
    font-size: var(--font-size-sm);
  }

  .sub-nav-link {
    min-height: 44px;
    padding: 8px 16px 8px 44px;
  }

  .daily-tip-section {
    padding: 0 12px 12px;
  }

  .daily-tip-card {
    padding: 16px;
  }

  .tip-emoji {
    font-size: var(--font-size-lg);
  }
}

/* 小屏幕适配 */
@media (max-width: 480px) {
  .app-sidebar {
    width: min(88vw, 300px);
  }

}

/* 滚动条样式 */
.app-sidebar::-webkit-scrollbar {
  width: 6px;
}

.app-sidebar::-webkit-scrollbar-track {
  background: var(--primary-10);
}

.app-sidebar::-webkit-scrollbar-thumb {
  background: var(--primary-30);
  border-radius: 3px;
}

.app-sidebar::-webkit-scrollbar-thumb:hover {
  background: var(--primary-40);
}

/* 小贴士内部滚动条 */
.tip-content::-webkit-scrollbar {
  width: 4px;
}

.tip-content::-webkit-scrollbar-track {
  background: transparent;
}

.tip-content::-webkit-scrollbar-thumb {
  background: var(--primary-20);
  border-radius: 2px;
}

.sidebar-nav::-webkit-scrollbar {
  width: 4px;
}

.sidebar-nav::-webkit-scrollbar-track {
  background: transparent;
}

.sidebar-nav::-webkit-scrollbar-thumb {
  background: var(--primary-20);
  border-radius: 2px;
}
</style>

<template>
  <div class="landing-page">
    <!-- 导航栏 -->
    <nav class="landing-navbar" :class="{ 'is-scrolled': isScrolled }">
      <div class="navbar-container">
        <div class="navbar-brand" @click="scrollToTop">
          <div class="brand-logo">
            <Logo/>
          </div>
          <span class="brand-name text-gradient-primary">{{ systemName || '冰箱管家' }}</span>
        </div>
        <div class="navbar-actions">
          <ThemeToggle/>
          <CustomButton
              class="login-btn"
              type="primary"
              @click="goToLogin"
          >
            <i class="iconfont icon-login"/> 登录
          </CustomButton>
          <CustomButton
              class="register-btn"
              @click="goToRegister"
          >
            <i class="iconfont icon-user-plus"/> 注册
          </CustomButton>
        </div>
      </div>
    </nav>

    <!-- Hero 区域 -->
    <section
        ref="heroRef"
        class="hero-section"
        :class="{ 'has-pointer': hasPointer }"
        @pointermove="handlePointerMove"
        @pointerleave="handlePointerLeave"
    >
      <div ref="spotlightRef" class="hero-spotlight" aria-hidden="true"></div>
      <div class="hero-container">
        <div class="hero-content">
          <div class="hero-badge">
            <span class="badge-dot"></span>
            <span>Release 版本正式发布</span>
          </div>
          <h1 class="hero-title">
            智能冰箱管理<br/>
            <span class="text-gradient-primary">从这里开始</span>
          </h1>
          <p class="hero-subtitle">
            一站式智能冰箱食材管理平台，支持多冰箱管理、食材追踪、过期预警、
            数据可视化分析，让您的厨房生活更加高效便捷。
          </p>
          <div class="hero-actions">
            <CustomButton
                class="hero-btn-primary"
                type="primary"
                size="large"
                round
                @click="goToRegister"
            >
              免费开始使用
              <i class="iconfont icon-forwardburger" style="margin-left: 4px;"/>
            </CustomButton>
            <CustomButton
                type="link"
                @click="scrollToFeatures"
            >
              了解更多
            </CustomButton>
          </div>
        </div>
        <div class="hero-visual">
          <div class="label-card">
            <div class="label-head">
              <span class="label-hole"></span>
              <span class="label-title">保鲜标签</span>
              <span class="label-meta">冷藏室</span>
            </div>
            <div class="label-tear"></div>
            <ul class="label-list">
              <li v-for="item in shelfItems" :key="item.name" class="label-item">
                <div class="label-row">
                  <span class="label-name">{{ item.name }}</span>
                  <span class="label-days" :class="item.state">{{ item.daysText }}</span>
                </div>
                <span class="label-bar">
                  <span class="label-bar-fill" :class="item.state" :style="{ width: item.left + '%' }"></span>
                </span>
                <span class="label-place">{{ item.place }}</span>
              </li>
            </ul>
            <div class="label-foot">
              <span>3 台冰箱</span>
              <span>128 件食材</span>
              <span>5 件待处理</span>
            </div>
          </div>
          <div class="demo-control">
            <span class="demo-label">把时间往后拨 {{ demoDays }} 天</span>
            <el-slider
                v-model="demoDays"
                :min="0"
                :max="15"
                :step="1"
                :show-tooltip="false"
                aria-label="把时间往后拨的天数"
            />
          </div>
        </div>
      </div>
      <div class="hero-scroll-hint" @click="scrollToFeatures">
        <div class="scroll-mouse">
          <div class="scroll-wheel"></div>
        </div>
        <span>向下滚动</span>
      </div>
    </section>

    <!-- 功能特色区 -->
    <section id="features" class="features-section" ref="featuresSection">
      <div class="section-container">
        <div class="section-header">
          <span class="section-tag">核心功能</span>
          <h2 class="section-title">全方位食材管理方案</h2>
          <p class="section-desc">
            从食材入库到过期提醒，从单台冰箱到多设备管理，覆盖您厨房管理的每一个场景
          </p>
        </div>
        <div class="features-grid">
          <div
              v-for="(feature, index) in features"
              :key="feature.title"
              class="feature-card"
              :class="{ 'is-visible': visibleSections.features }"
              :style="{ '--delay': (index * 0.1) + 's', '--accent': feature.accent }"
          >
            <div class="feature-icon-wrapper">
              <i :class="['iconfont', feature.icon]"/>
            </div>
            <h3 class="feature-title">{{ feature.title }}</h3>
            <p class="feature-desc">{{ feature.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 核心优势区 -->
    <section class="advantages-section" ref="advantagesSection">
      <div class="section-container">
        <div class="section-header">
          <span class="section-tag">技术优势</span>
          <h2 class="section-title">为什么选择我们</h2>
          <p class="section-desc">
            采用现代化技术架构，为用户提供流畅、安全、智能的使用体验
          </p>
        </div>
        <div class="advantages-list">
          <div
              v-for="(adv, index) in advantages"
              :key="adv.title"
              class="advantage-item"
              :class="{ 'is-visible': visibleSections.advantages }"
              :style="{ '--delay': `${index * 0.15}s` }"
          >
            <div class="advantage-num">0{{ index + 1 }}</div>
            <div class="advantage-content">
              <h3 class="advantage-title">{{ adv.title }}</h3>
              <p class="advantage-desc">{{ adv.desc }}</p>
            </div>
            <div class="advantage-icon">
              <i :class="['iconfont', adv.icon]"/>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 数据与行动 -->
    <section ref="closingSection" class="closing-section">
      <div class="section-container">
        <div class="stats-grid">
          <div
              v-for="(stat, index) in stats"
              :key="stat.label"
              class="stat-item"
              :class="{ 'is-visible': visibleSections.stats }"
              :style="{ '--delay': `${index * 0.1}s` }"
          >
            <div class="stat-value">
              <span class="stat-number">{{ stat.displayValue }}</span>
              <span class="stat-suffix">{{ stat.suffix }}</span>
            </div>
            <div class="stat-label">{{ stat.label }}</div>
          </div>
        </div>
        <div class="cta-card">
          <div class="cta-content">
            <h2 class="cta-title">准备好管理您的冰箱了吗？</h2>
            <p class="cta-desc">
              立即注册，开启智能食材管理之旅。完全免费，无需信用卡。
            </p>
            <div class="cta-actions">
              <CustomButton
                  type="primary"
                  size="large"
                  round
                  @click="goToRegister"
              >
                立即注册
              </CustomButton>
              <CustomButton
                  size="large"
                  round
                  plain
                  @click="goToLogin"
              >
                已有账号？登录
              </CustomButton>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 页脚 -->
    <footer class="landing-footer">
      <div class="footer-content">
        <div class="footer-brand">
          <div class="footer-logo">
            <Logo/>
          </div>
          <span class="footer-name">{{ systemName || '冰箱管家' }}</span>
          <p class="footer-slogan">智能食材管理，让生活更简单</p>
        </div>
        <nav class="footer-links" aria-label="页脚导航">
          <div class="footer-col">
            <h4>产品</h4>
            <CustomButton class="footer-link" type="link" @click="scrollToFeatures">功能特色</CustomButton>
            <CustomButton class="footer-link" type="link" @click="goToLogin">登录系统</CustomButton>
            <CustomButton class="footer-link" type="link" @click="goToRegister">注册账号</CustomButton>
          </div>
          <div class="footer-col">
            <h4>关于</h4>
            <CustomLink class="footer-link" href="https://github.com/YXandImmortal">开发者主页</CustomLink>
            <CustomLink class="footer-link" href="https://hyperos.mi.com/font">MiSans 字体</CustomLink>
          </div>
        </nav>
      </div>
      <div class="footer-bottom">
        <span>© 2026 {{ systemName || '冰箱管理系统' }} by YXandImmortal</span>
        <span class="footer-version">版本 {{ systemVersion || 'release 1.0.0' }}</span>
      </div>
    </footer>
  </div>
</template>

<script setup lang="ts">
import {ref, computed, onMounted, onUnmounted, reactive} from 'vue'
import {storeToRefs} from 'pinia'
import {useRouter} from 'vue-router'
import {useSystemStore} from '@/stores/system'
import ThemeToggle from '@/components/ui/ThemeToggle.vue'
import Logo from '@/components/brand/Logo.vue'
import CustomLink from '@/components/ui/CustomLink.vue'

const router = useRouter()
const systemStore = useSystemStore()
// 状态用 storeToRefs 保持响应式：后端信息到达后名称与版本立即更新
const {systemName, systemVersion} = storeToRefs(systemStore)
const {getSystemInfo} = systemStore

// 滚动状态
const isScrolled = ref(false)
const handleScroll = () => {
  isScrolled.value = window.scrollY > 20
}

// 首屏光源：跟随指针移动的冷光斑（触屏与减少动态效果时不启用）
const heroRef = ref<HTMLElement | null>(null)
const spotlightRef = ref<HTMLElement | null>(null)
const hasPointer = ref(false)
let spotlightRaf = 0
let pointerX = 0
let pointerY = 0

const applySpotlight = () => {
  spotlightRaf = 0
  const el = spotlightRef.value
  const hero = heroRef.value
  if (!el || !hero) return
  const rect = hero.getBoundingClientRect()
  el.style.transform = 'translate3d(' + (pointerX - rect.left) + 'px,' + (pointerY - rect.top) + 'px,0)'
}

const handlePointerMove = (event: PointerEvent) => {
  if (event.pointerType === 'touch' || prefersReducedMotion()) return
  pointerX = event.clientX
  pointerY = event.clientY
  hasPointer.value = true
  if (!spotlightRaf) spotlightRaf = requestAnimationFrame(applySpotlight)
}

const handlePointerLeave = () => {
  hasPointer.value = false
}

// 可见性状态（用于滚动动画）
const visibleSections = reactive({
  features: false,
  advantages: false,
  stats: false
})

const featuresSection = ref<any>(null)
const advantagesSection = ref<any>(null)
const closingSection = ref<any>(null)

let observer: any = null

onMounted(async () => {
  await getSystemInfo()
  window.addEventListener('scroll', handleScroll, {passive: true})
  handleScroll()

  // 浏览器不支持观察器时直接显示全部内容
  if (!('IntersectionObserver' in window)) {
    visibleSections.features = true
    visibleSections.advantages = true
    visibleSections.stats = true
    startCountUp()
    return
  }

  // 初始化 Intersection Observer
  observer = new IntersectionObserver((entries: any) => {
    entries.forEach((entry: any) => {
      if (entry.isIntersecting) {
        if (entry.target === featuresSection.value) visibleSections.features = true
        if (entry.target === advantagesSection.value) visibleSections.advantages = true
        if (entry.target === closingSection.value) {
          visibleSections.stats = true
          startCountUp()
        }
      }
    })
  }, {threshold: 0.15})

  if (featuresSection.value) observer.observe(featuresSection.value)
  if (advantagesSection.value) observer.observe(advantagesSection.value)
  if (closingSection.value) observer.observe(closingSection.value)
})

onUnmounted(() => {
  window.removeEventListener('scroll', handleScroll)
  if (observer) observer.disconnect()
  if (spotlightRaf) cancelAnimationFrame(spotlightRaf)
})

// 数字滚动动画
const stats = reactive([
  {value: 99.9, suffix: '%', label: '系统稳定性', displayValue: '0'},
  {value: 3, suffix: '秒', label: '平均响应时间', displayValue: '0'},
  {value: 24, suffix: '/7', label: '全天候服务', displayValue: '0'},
  {value: 100, suffix: '+', label: '支持食材种类', displayValue: '0'}
])

const formatStat = (value: number) => (value % 1 !== 0 ? value.toFixed(1) : value.toString())

const prefersReducedMotion = () =>
  typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches

let countUpStarted = false
const startCountUp = () => {
  if (countUpStarted) return
  countUpStarted = true

  // 减少动态效果时直接给出最终值
  if (prefersReducedMotion()) {
    stats.forEach((stat: any) => {
      stat.displayValue = formatStat(stat.value)
    })
    return
  }

  stats.forEach((stat: any) => {
    const duration = 1500
    const steps = 60
    const increment = stat.value / steps
    let step = 0
    const timer = setInterval(() => {
      step++
      const current = Math.min(increment * step, stat.value)
      stat.displayValue = stat.value % 1 !== 0 ? current.toFixed(1) : Math.floor(current).toString()
      if (step >= steps) {
        stat.displayValue = formatStat(stat.value)
        clearInterval(timer)
      }
    }, duration / steps)
  })
}

// 首屏保鲜期演示：拖动滑杆，三件食材的剩余天数与保鲜条实时变化
const demoDays = ref(0)

const shelfBase = [
  {name: '牛奶', days: 3, place: '冷藏室 · 上层'},
  {name: '鸡蛋', days: 12, place: '冷藏室 · 中层'},
  {name: '西兰花', days: 6, place: '保鲜抽屉'}
]

const shelfItems = computed(() => shelfBase.map((item) => {
  const left = item.days - demoDays.value
  const state = left <= 0 ? 'is-expired' : left <= 2 ? 'is-soon' : 'is-fresh'
  return {
    ...item,
    state,
    left: Math.max(0, Math.min(100, Math.round((left / item.days) * 100))),
    daysText: left > 0 ? `剩 ${left} 天` : left === 0 ? '今天到期' : `已过期 ${Math.abs(left)} 天`
  }
}))

// 功能数据
const features = [
  {
    icon: 'icon-fridge-line',
    title: '多冰箱管理',
    desc: '支持同时管理多台冰箱设备，独立追踪每台冰箱的存储状况，满足家庭与办公多场景需求。',
    accent: 'var(--primary-color)'
  },
  {
    icon: 'icon-item',
    title: '食材追踪',
    desc: '精确记录每件食材的入库时间、保质期与存储位置，智能计算剩余有效期，让管理井井有条。',
    accent: 'var(--color-emerald)'
  },
  {
    icon: 'icon-charts-pie',
    title: '数据中心',
    desc: '可视化图表展示食材消耗趋势、分类占比与过期分析，帮助您科学规划采购与饮食。',
    accent: 'var(--color-purple-500)'
  },
  {
    icon: 'icon-label-alt-multiple',
    title: '智能分类',
    desc: '灵活的分类与单位管理体系，支持自定义食材类别、计量单位，适配各类食材特性。',
    accent: 'var(--color-orange-500)'
  },
  {
    icon: 'icon-notification',
    title: '消息通知',
    desc: '食材临期自动预警，重要变动实时推送，确保您不会错过任何需要关注的食材状态。',
    accent: 'var(--danger-color)'
  },
  {
    icon: 'icon-layout',
    title: '响应式设计',
    desc: '完美适配桌面、平板与手机等多种设备，无论身在何处，都能随时掌握冰箱动态。',
    accent: 'var(--color-cyan-500)'
  }
]

// 优势数据
const advantages = [
  {
    icon: 'icon-chart',
    title: '现代化技术架构',
    desc: '基于 Vue 3 + Element Plus 构建，配合 Pinia 状态管理，提供流畅的交互体验与稳定的性能表现。'
  },
  {
    icon: 'icon-lock',
    title: '安全的数据保护',
    desc: '采用行业标准的身份认证与权限控制机制，区分普通用户与超级管理员，保障数据安全。'
  },
  {
    icon: 'icon-reload',
    title: '持续迭代更新',
    desc: 'Release 版本标志着系统进入稳定阶段，我们将持续听取用户反馈，不断优化功能与体验。'
  },
  {
    icon: 'icon-device-phone',
    title: '跨平台兼容',
    desc: '基于现代浏览器技术，无需安装客户端，打开网页即可使用，支持各类主流浏览器。'
  }
]

// 导航方法
const goToLogin = () => router.push('/login')
const goToRegister = () => router.push('/register')
const scrollToTop = () => window.scrollTo({top: 0, behavior: 'smooth'})
const scrollToFeatures = () => {
  document.getElementById('features')?.scrollIntoView({behavior: 'smooth'})
}
</script>

<style scoped lang="scss">
/* =========================================================
 * 系统介绍页面样式
 * ========================================================= */

.landing-page {
  min-height: 100vh;
  background: var(--page-bg);
  color: var(--text-primary);
  font-family: 'MiSans', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
  transition: background-color 0.3s ease, color 0.3s ease;
  overflow-x: hidden;
}

/* ---------------------------------------------------------
 * 导航栏
 * --------------------------------------------------------- */
.landing-navbar {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 1000;
  height: var(--header-height);
  background: transparent;
  border-bottom: 1px solid transparent;
  transition: background-color 0.3s ease, border-color 0.3s ease;

  &.is-scrolled {
    background: var(--card-bg);
    border-bottom-color: var(--border-color);
  }
}

.navbar-container {
  max-width: 1200px;
  margin: 0 auto;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 var(--space-6);
}

.landing-navbar .navbar-brand {
  display: inline-flex;
  align-items: center;
  gap: var(--space-3);
  padding: 0;
  color: var(--text-primary);
  user-select: none;
}

.brand-logo {
  width: 36px;
  height: 36px;
}

.brand-name {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 0.5px;
}

.navbar-actions {
  display: flex;
  align-items: center;
  gap: var(--space-6);
}

.login-btn,
.register-btn {
  font-weight: 500;
}

/* ---------------------------------------------------------
 * Hero 区域
 * --------------------------------------------------------- */
.hero-section {
  position: relative;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: calc(var(--header-height) + var(--space-10)) var(--space-6) var(--space-10);
  overflow: hidden;
  background-color: var(--page-bg);
  background-image: var(--gradient-page);
}

/* 细点纹理：与认证页同一套墨色，极缓慢漂移；减少动态效果时静止 */
.hero-section::before {
  content: '';
  position: absolute;
  inset: -22px;
  z-index: 0;
  pointer-events: none;
  background-image: radial-gradient(circle at 1px 1px, var(--auth-dot-color) 1px, transparent 0);
  background-size: 22px 22px;
  animation: landing-dot-drift 60s linear infinite;
}

@keyframes landing-dot-drift {
  from {
    transform: translate3d(0, 0, 0);
  }

  to {
    transform: translate3d(22px, 22px, 0);
  }
}

/* 跟随指针的冷光斑：照亮细点纹理，位于内容之下 */
.hero-spotlight {
  position: absolute;
  top: 0;
  left: 0;
  width: 420px;
  height: 420px;
  margin: -210px 0 0 -210px;
  border-radius: 50%;
  background: radial-gradient(
    circle,
    var(--primary-30) 0%,
    var(--primary-20) 22%,
    var(--primary-10) 45%,
    transparent 70%
  );
  pointer-events: none;
  opacity: 0;
  transition: opacity 0.4s ease;
  will-change: transform;
  z-index: 0;
}

.hero-section.has-pointer .hero-spotlight {
  opacity: 1;
}

.hero-container {
  position: relative;
  z-index: 1;
  max-width: 1200px;
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-10);
  align-items: center;
}

.hero-content {
  animation: fade-in-up 0.8s ease-out;
}

.hero-badge {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  padding: 6px 14px;
  background: var(--primary-10);
  border: 1px solid var(--border-light);
  border-radius: 20px;
  font-size: 13px;
  color: var(--primary-color);
  font-weight: 500;
  margin-bottom: var(--space-5);
}

.badge-dot {
  width: 8px;
  height: 8px;
  background: var(--color-emerald);
  border-radius: 50%;
  animation: pulse 2s ease-in-out infinite;
}

.hero-title {
  font-size: 52px;
  font-weight: 800;
  line-height: 1.15;
  letter-spacing: -0.5px;
  margin-bottom: var(--space-5);
  color: var(--text-primary);
}

.hero-subtitle {
  font-size: 17px;
  line-height: 1.7;
  color: var(--text-secondary);
  margin-bottom: var(--space-8);
  max-width: 480px;
}

.hero-actions {
  display: flex;
  gap: var(--space-4);
}

/* Hero 视觉：保鲜标签卡 + 时间滑杆 */
.hero-visual {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-5);
  animation: fade-in-up 0.8s ease-out 0.2s both;
}

.label-card {
  width: 100%;
  max-width: 360px;
  padding: 20px 22px 18px;
  background: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
}

.label-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.label-hole {
  width: 12px;
  height: 12px;
  border: 1px solid var(--border-color);
  border-radius: 50%;
}

.label-title {
  font-size: var(--font-size-sm);
  font-weight: 600;
  letter-spacing: 1px;
  color: var(--text-primary);
}

.label-meta {
  margin-left: auto;
  font-size: var(--font-size-xs);
  color: var(--text-tertiary);
}

.label-tear {
  margin: 16px -22px 14px;
  border-top: 1px dashed var(--border-color);
}

.label-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.label-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.label-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.label-name {
  font-size: var(--font-size-base);
  font-weight: 600;
  color: var(--text-primary);
}

.label-days {
  font-size: var(--font-size-xs);
  color: var(--text-secondary);
}

.label-days.is-soon {
  color: var(--warn-dark);
}

.label-days.is-expired {
  color: var(--danger-color);
}

.label-bar {
  display: block;
  height: 5px;
  border-radius: 9999px;
  background: var(--input-bg);
  overflow: hidden;
}

.label-bar-fill {
  display: block;
  height: 100%;
  border-radius: 9999px;
  background: var(--color-emerald);
  transition: width 0.3s ease, background-color 0.3s ease;
}

.label-bar-fill.is-soon {
  background: var(--warn-color);
}

.label-bar-fill.is-expired {
  background: var(--danger-color);
}

.label-place {
  font-size: var(--font-size-xs);
  color: var(--text-tertiary);
}

.label-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--border-color);
  font-size: var(--font-size-xs);
  color: var(--text-tertiary);
}

.demo-control {
  width: 100%;
  max-width: 360px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.demo-label {
  font-size: var(--font-size-xs);
  color: var(--text-secondary);
}

/* 滚动提示 */
.hero-section .hero-scroll-hint {
  position: absolute;
  bottom: 32px;
  left: 0;
  right: 0;
  width: max-content;
  margin: 0 auto;
  padding: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  color: var(--text-tertiary);
  font-size: var(--font-size-xs);
  animation: fade-in-up 1s ease-out 1s both;
  z-index: 2;

  &:hover {
    color: var(--primary-color);
  }
}

.scroll-mouse {
  width: 22px;
  height: 34px;
  border: 2px solid currentColor;
  border-radius: 11px;
  display: flex;
  justify-content: center;
  padding-top: 6px;
}

.scroll-wheel {
  width: 4px;
  height: 6px;
  background: currentColor;
  border-radius: 2px;
  animation: scroll-wheel 1.5s ease-in-out infinite;
}

@keyframes scroll-wheel {
  0%, 100% {
    transform: translateY(0);
    opacity: 1;
  }
  50% {
    transform: translateY(6px);
    opacity: 0.3;
  }
}

/* ---------------------------------------------------------
 * 通用区块样式
 * --------------------------------------------------------- */
.section-container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 var(--space-6);
}

.section-header {
  text-align: center;
  margin-bottom: var(--space-10);
}

.section-tag {
  display: inline-block;
  padding: 4px 14px;
  background: var(--primary-10);
  border: 1px solid var(--border-light);
  border-radius: 16px;
  font-size: 13px;
  color: var(--primary-color);
  font-weight: 500;
  margin-bottom: var(--space-4);
}

.section-title {
  font-size: 36px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: var(--space-4);
  letter-spacing: -0.3px;
}

.section-desc {
  font-size: 16px;
  color: var(--text-secondary);
  line-height: 1.6;
  max-width: 560px;
  margin: 0 auto;
}

/* ---------------------------------------------------------
 * 功能特色区
 * --------------------------------------------------------- */
.features-section {
  padding: 100px 0;
  position: relative;
  background-color: var(--page-bg);
  background-image: linear-gradient(180deg, var(--primary-10) 0%, transparent 55%);
}

.features-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--space-6);
}

.feature-card {
  background: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  padding: var(--space-8);
  opacity: 0;
  transform: translateY(24px);
  transition: border-color 0.25s ease;

  &.is-visible {
    animation: fade-in-up 0.6s ease-out var(--delay) both;
  }

  &:hover {
    border-color: var(--accent, var(--primary-color));
  }
}

.feature-icon-wrapper {
  width: 56px;
  height: 56px;
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: var(--space-5);
  background: color-mix(in srgb, var(--accent, var(--primary-color)) 14%, transparent);

  i {
    font-size: 26px;
    color: var(--accent, var(--primary-color));
  }
}

.feature-title {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: var(--space-3);
}

.feature-desc {
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-secondary);
}

/* ---------------------------------------------------------
 * 优势区
 * --------------------------------------------------------- */
.advantages-section {
  padding: 100px 0;
  background-color: var(--main-content-bg);
  background-image:
    radial-gradient(circle at 1px 1px, var(--auth-dot-color) 1px, transparent 0),
    linear-gradient(135deg, var(--primary-10) 0%, transparent 60%);
  background-size: 22px 22px, 100% 100%;
  background-repeat: repeat, no-repeat;
  transition: background-color 0.3s ease;
}

.advantages-list {
  display: flex;
  flex-direction: column;
  max-width: 800px;
  margin: 0 auto;
  border-top: 1px solid var(--border-color);
}

.advantage-item {
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: var(--space-6);
  padding: var(--space-6) var(--space-4);
  border-bottom: 1px solid var(--border-color);
  opacity: 0;
  transform: translateX(-20px);
  transition: background-color 0.25s ease;

  &.is-visible {
    animation: slide-in-right 0.6s ease-out var(--delay) both;
  }

  &:hover {
    background: var(--primary-10);
  }
}

.advantage-num {
  font-size: 28px;
  font-weight: 800;
  color: var(--primary-20);
  line-height: 1;
  min-width: 40px;
  text-align: center;
}

.advantage-title {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}

.advantage-desc {
  font-size: 14px;
  color: var(--text-secondary);
  line-height: 1.6;
}

.advantage-icon {
  width: 48px;
  height: 48px;
  border-radius: var(--radius-md);
  background: var(--primary-10);
  display: flex;
  align-items: center;
  justify-content: center;

  i {
    font-size: 22px;
    color: var(--primary-color);
  }
}

/* ---------------------------------------------------------
 * 数据与行动
 * --------------------------------------------------------- */
.closing-section {
  padding: 80px 0;
  position: relative;
  overflow: hidden;
  background-color: var(--page-bg);
  background-image:
      radial-gradient(circle at 1px 1px, var(--auth-dot-color) 1px, transparent 0),
      radial-gradient(80% 100% at 50% 50%, var(--primary-20) 0%, transparent 70%);
  background-size: 22px 22px, 100% 100%;
  background-repeat: repeat, no-repeat;
}

.closing-section .cta-card {
  margin-top: var(--space-10);
}

.stats-grid {
  position: relative;
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--space-6);
}

.stat-item {
  text-align: center;
  padding: var(--space-8);
  background: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  opacity: 0;
  transform: scale(0.9);
  transition: border-color 0.25s ease;

  &.is-visible {
    animation: fade-in-up 0.5s ease-out var(--delay) both;
  }

  &:hover {
    border-color: var(--primary-color);
  }
}

.stat-value {
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 2px;
  margin-bottom: var(--space-3);
}

.stat-number {
  font-size: 40px;
  font-weight: 800;
  background: var(--gradient-text);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
  line-height: 1.2;
}

.stat-suffix {
  font-size: 20px;
  font-weight: 600;
  color: var(--primary-color);
}

.stat-label {
  font-size: 14px;
  color: var(--text-secondary);
}

.cta-card {
  position: relative;
  max-width: 1000px;
  margin: 0 auto;
  padding: 60px var(--space-8);
  background-color: var(--card-bg);
  background-image: radial-gradient(circle at 1px 1px, var(--auth-dot-color) 1px, transparent 0);
  background-size: 22px 22px;
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  overflow: hidden;
  text-align: center;
}

.cta-content {
  position: relative;
  z-index: 1;
}

.cta-title {
  font-size: 32px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: var(--space-4);
}

.cta-desc {
  font-size: 16px;
  color: var(--text-secondary);
  margin-bottom: var(--space-8);
  max-width: 480px;
  margin-left: auto;
  margin-right: auto;
}

.cta-actions {
  display: flex;
  gap: var(--space-4);
  justify-content: center;
}

/* ---------------------------------------------------------
 * 页脚
 * --------------------------------------------------------- */
.landing-footer {
  background: var(--main-content-bg);
  border-top: 1px solid var(--border-color);
  padding: var(--space-10) var(--space-6) var(--space-6);
  transition: background-color 0.3s ease;
}

.footer-content {
  max-width: 1200px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-10);
  margin-bottom: var(--space-10);
}

.footer-brand {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.footer-logo {
  width: 40px;
  height: 40px;
}

.footer-name {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-primary);
}

.footer-slogan {
  font-size: 14px;
  color: var(--text-secondary);
}

.footer-links {
  display: flex;
  gap: var(--space-10);
  justify-content: flex-end;
}

.footer-col {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);

  h4 {
    font-size: 14px;
    font-weight: 600;
    color: var(--text-primary);
    margin-bottom: var(--space-2);
  }

  .footer-link {
    font-size: 14px;
    color: var(--text-secondary);
    cursor: pointer;
    text-decoration: none;
    transition: color 0.2s ease;
    padding-left: 0;

    &:hover {
      color: var(--primary-color);
    }
  }

  /* 外链按文字宽度收缩，避免悬停下划线被拉伸到整列宽度 */
  .custom-link {
    align-self: flex-start;
  }
}

.footer-bottom {
  max-width: 1200px;
  margin: 0 auto;
  padding-top: var(--space-6);
  border-top: 1px solid var(--border-color);
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: var(--text-tertiary);
}

/* ---------------------------------------------------------
 * 响应式设计
 * --------------------------------------------------------- */
@media (max-width: 992px) {
  .hero-container {
    grid-template-columns: 1fr;
    text-align: center;
  }

  .hero-subtitle {
    margin-left: auto;
    margin-right: auto;
  }

  .hero-actions {
    justify-content: center;
  }

  .hero-visual {
    width: 100%;
  }

  .hero-title {
    font-size: 40px;
  }

  .features-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .stats-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .advantage-item {
    grid-template-columns: auto 1fr;
  }

  .advantage-icon {
    display: none;
  }
}

@media (max-width: 768px) {
  .hero-title {
    font-size: 32px;
  }

  .section-title {
    font-size: 28px;
  }

  .features-grid {
    grid-template-columns: 1fr;
  }

  .stats-grid {
    grid-template-columns: 1fr 1fr;
  }

  .footer-content {
    grid-template-columns: 1fr;
    gap: var(--space-8);
  }

  .footer-links {
    justify-content: flex-start;
  }

  .footer-bottom {
    flex-direction: column;
    gap: var(--space-2);
    text-align: center;
  }

  .cta-title {
    font-size: 24px;
  }

  .advantage-item {
    padding: var(--space-4) var(--space-5);
  }

  .advantage-num {
    font-size: 22px;
    min-width: 32px;
  }
}

@media (max-width: 480px) {
  .hero-title {
    font-size: 28px;
  }

  .hero-actions {
    flex-direction: column;
    align-items: center;
  }

  .hero-btn-primary {
    width: 100%;
    max-width: 280px;
  }

  .navbar-actions {
    .login-btn {
      display: none;
    }
  }

  .cta-actions {
    flex-direction: column;
    align-items: center;
  }

  .stats-grid {
    grid-template-columns: 1fr;
  }

  .stat-number {
    font-size: 32px;
  }
}
</style>

<template>
  <div class="auth-page">
    <button type="button" class="auth-back-home" @click="goToHome">
      <i class="iconfont icon-home"/>
      <span>返回首页</span>
    </button>
    <div class="auth-theme-toggle">
      <ThemeToggle/>
    </div>
    <div class="auth-wrapper">
      <div class="auth-card">
        <AuthHeader
            :title="title"
            :subtitle="subtitle"
        />
        <slot></slot>
      </div>
    </div>
    <CopyrightFooter inline/>
  </div>
</template>

<script setup lang="ts">
import {defineProps} from 'vue'
import {useRouter} from 'vue-router'
import AuthHeader from '../components/auth/AuthHeader.vue'
import CopyrightFooter from '../components/layout/CopyrightFooter.vue'
import ThemeToggle from '../components/ui/ThemeToggle.vue'

const router = useRouter()
const goToHome = () => router.push('/')

const props = defineProps({
  title: {
    type: String,
    required: true
  },
  subtitle: {
    type: String,
    required: true
  }
})
</script>

<style scoped lang="scss">
/* 返回首页按钮 */
.auth-back-home {
  position: absolute;
  top: 24px;
  left: 24px;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  background: var(--glass-bg);
  backdrop-filter: blur(12px);
  border: 1px solid var(--border-light);
  border-radius: 20px;
  color: var(--text-primary);
  font-family: inherit;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: color 0.3s ease, border-color 0.3s ease;
  user-select: none;
}

.auth-back-home:hover {
  border-color: var(--primary-color);
  color: var(--primary-color);
}

.auth-back-home:focus-visible {
  outline: 2px solid var(--primary-color);
  outline-offset: 2px;
}

.auth-back-home .iconfont {
  font-size: 16px;
}

/* 主题切换按钮定位 */
.auth-theme-toggle {
  position: absolute;
  top: 24px;
  right: 24px;
  z-index: 10;
}

/* 认证页面容器 */
.auth-page {
  min-height: 100vh;
  min-height: 100dvh;
  /* 渐变 + 细点纹理：浅色与深色共用同一套结构，仅墨色与渐变随主题变化 */
  background-color: var(--page-bg);
  background-image:
    radial-gradient(circle at 1px 1px, var(--auth-dot-color) 1px, transparent 0),
    var(--gradient-page);
  background-size: 22px 22px, 100% 100%;
  background-repeat: repeat, no-repeat;
  background-position: 0 0, center;
  display: flex;
  flex-direction: column;
  align-items: center;
  position: relative;
  overflow-x: hidden;
  overflow-y: auto;
}

/* 认证页面包装器 */
.auth-wrapper {
  flex: 1 0 auto;
  width: 100%;
  max-width: 480px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  animation: fade-in-up 0.6s ease-out;
  transform: translateZ(0);
  position: relative;
  z-index: 1;
}

/* 认证卡片 */
.auth-card {
  padding: 20px 40px;
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-md);
  background-color: var(--card-bg);
}

/* 响应式设计 */
@media (max-width: 768px) {
  .auth-page {
    padding: 96px 16px 0;
  }

  .auth-wrapper {
    margin-bottom: var(--space-6);
  }

  .auth-page > .copyright-footer {
    align-self: stretch;
    width: auto;
    margin-inline: calc(-1 * var(--space-4));
  }

  .auth-back-home {
    top: 16px;
    left: 16px;
  }

  .auth-theme-toggle {
    top: 16px;
    right: 16px;
  }

  .auth-card {
    padding: 24px 20px;
  }
}

@media (max-width: 480px) {
  .auth-card {
    padding: 24px 16px;
  }
}
</style>
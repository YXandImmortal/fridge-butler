<template>
  <footer class="copyright-footer" :class="{ 'is-inline': inline }">
    <div class="copyright-content">
      <span class="copyright-text">© 2026 {{ systemName || '冰箱管理系统' }}</span>
      <span class="divider">|</span>
      <span class="copyright-text">
        by
        <CustomLink href="https://github.com/YXandImmortal">YXandImmortal</CustomLink>
      </span>
      <span class="divider">|</span>
      <span class="font-info">版本: {{ systemVersion || 'release 1.0.0' }}</span>
      <span class="divider">|</span>
      <span class="font-info">
        界面字体
        <CustomLink href="https://hyperos.mi.com/font">MiSans</CustomLink>（免费商用）
      </span>
    </div>
  </footer>
</template>

<script setup lang="ts">
import {onMounted} from 'vue'
import {storeToRefs} from 'pinia'
import {useSystemStore} from "@/stores/system"
import CustomLink from '@/components/ui/CustomLink.vue'

const systemStore = useSystemStore()
const {systemName, systemVersion} = storeToRefs(systemStore)
const {getSystemInfo} = systemStore

withDefaults(defineProps<{
  /** 非网格场景（认证页）使用：显式静态定位 */
  inline?: boolean
}>(), {
  inline: false
})

// 初始化系统信息
onMounted(async () => {
  await getSystemInfo()
})
</script>

<style scoped lang="scss">
.copyright-footer {
  grid-area: footer;
  position: relative;
  z-index: 10;
  padding: 12px 24px;
  background: var(--card-bg);
  border-top: 1px solid var(--border-color);
  width: 100%;
  box-sizing: border-box;
  transition: border-color 0.3s ease;
}

.copyright-footer.is-inline {
  position: static;
}

.copyright-content {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  flex-wrap: wrap;
  max-width: 1200px;
  margin: 0 auto;
}

.copyright-text {
  font-size: var(--font-size-base);
  color: var(--text-primary);
  font-weight: 500;
  letter-spacing: 0.3px;
}

.divider {
  color: var(--text-tertiary);
  font-size: var(--font-size-base);
  user-select: none;
}

.font-info {
  font-size: var(--font-size-base);
  color: var(--text-secondary);
}

@media (max-width: 768px) {
  .copyright-footer {
    position: relative;
    padding: 10px 16px;
  }

  .copyright-content {
    gap: 8px;
  }

  .copyright-text,
  .divider,
  .font-info {
    font-size: var(--font-size-sm);
  }
}

@media (max-width: 480px) {
  .copyright-content {
    flex-direction: column;
    gap: 6px;
  }

  .divider {
    display: none;
  }
}
</style>

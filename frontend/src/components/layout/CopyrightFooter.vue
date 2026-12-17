<template>
  <footer class="copyright-footer" :class="{ 'is-inline': inline }">
    <div class="copyright-content">
      <span class="version-info">版本 {{ systemVersion || '1.0.0' }}</span>
    </div>
  </footer>
</template>

<script setup lang="ts">
import {onMounted} from 'vue'
import {storeToRefs} from 'pinia'
import {useSystemStore} from "@/stores/system"

const systemStore = useSystemStore()
const {systemVersion} = storeToRefs(systemStore)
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
  max-width: 1200px;
  margin: 0 auto;
}

.version-info {
  font-size: var(--font-size-sm);
  color: var(--text-tertiary);
  letter-spacing: 0.3px;
}

@media (max-width: 768px) {
  .copyright-footer {
    position: relative;
    padding: 10px 16px;
  }
}
</style>

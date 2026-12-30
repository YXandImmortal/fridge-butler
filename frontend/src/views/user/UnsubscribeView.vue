<template>
  <div class="unsubscribe-page">
    <div class="unsubscribe-card">
      <h1 class="unsubscribe-title">关闭每日冰箱报告</h1>

      <p v-if="state === 'idle'" class="unsubscribe-desc">
        确认后将不再收到每日冰箱情况邮件，随时可以在个人中心重新开启。
      </p>
      <p v-else-if="state === 'success'" class="unsubscribe-desc is-success">
        已关闭每日冰箱报告。
      </p>
      <p v-else class="unsubscribe-desc is-error">{{ errorMessage }}</p>

      <div class="unsubscribe-actions">
        <CustomButton
            v-if="state === 'idle'"
            type="primary"
            :loading="submitting"
            loading-text="处理中..."
            @click="handleConfirm"
        >
          确认关闭
        </CustomButton>
        <CustomButton v-else @click="goHome">返回首页</CustomButton>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import {computed, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import CustomButton from '@/components/ui/CustomButton.vue'
import {unsubscribeDailyReport} from '@/api/report'

type UnsubscribeState = 'idle' | 'success' | 'error'

const route = useRoute()
const router = useRouter()

const token = computed(() => (typeof route.query.token === 'string' ? route.query.token : ''))
const submitting = ref(false)
const state = ref<UnsubscribeState>(token.value ? 'idle' : 'error')
const errorMessage = ref(token.value ? '' : '链接无效或已过期')

const handleConfirm = async () => {
  if (!token.value || submitting.value) return
  submitting.value = true
  try {
    const res = await unsubscribeDailyReport({token: token.value})
    if (res?.code === 200) {
      state.value = 'success'
    } else {
      state.value = 'error'
      errorMessage.value = res?.message || '链接无效或已过期'
    }
  } catch (error: any) {
    state.value = 'error'
    errorMessage.value = error?.message || '操作失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

const goHome = () => {
  router.push('/')
}
</script>

<style scoped lang="scss">
.unsubscribe-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-6);
  background: var(--main-content-bg);
}

.unsubscribe-card {
  width: 100%;
  max-width: 420px;
  padding: var(--space-8);
  background: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  text-align: center;
}

.unsubscribe-title {
  margin: 0 0 var(--space-4);
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}

.unsubscribe-desc {
  margin: 0 0 var(--space-6);
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-secondary);

  &.is-success {
    color: var(--success-color, #4a7c59);
  }

  &.is-error {
    color: var(--danger-color, #b03a2e);
  }
}

.unsubscribe-actions {
  display: flex;
  justify-content: center;
}
</style>

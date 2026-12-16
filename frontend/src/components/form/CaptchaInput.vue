<template>
  <div class="captcha-input-wrapper">
    <CustomInput
        :model-value="modelValue"
        @update:model-value="$emit('update:modelValue', $event)"
        :placeholder="placeholder"
        icon="icon-captcha"
        :width="inputWidth"
        size="large"
    />
    <div class="captcha-image-box">
      <img
          :src="captchaUrl"
          alt="验证码"
          class="captcha-image"
          :style="{ height: `${height}px` }"
          @click="refreshCaptcha"
          title="点击刷新验证码"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import {ref, onMounted, onUnmounted, watch} from 'vue'
import axios from 'axios'
import CustomInput from '../ui/CustomInput.vue'
import {useThemeStore} from '@/stores/theme'

const props = defineProps({
  modelValue: {
    type: String,
    default: ''
  },
  height: {
    type: Number,
    default: 42
  },
  inputWidth: {
    type: String,
    default: '100%'
  },
  placeholder: {
    type: String,
    default: '请输入验证码'
  }
})

const emit = defineEmits(['update:modelValue'])

const themeStore = useThemeStore()

// 验证码图片URL
const captchaUrl = ref('/captcha/generate')
// 验证码ID
const captchaId = ref('')
// 当前验证码请求控制器，用于取消过期请求
let activeController: AbortController | null = null

// 刷新验证码
const refreshCaptcha = async () => {
  activeController?.abort()
  const controller = new AbortController()
  activeController = controller
  try {
    const theme = themeStore.theme
    const response = await axios({
      url: `/captcha/generate?timestamp=${Date.now()}&theme=${theme}`,
      method: 'get',
      responseType: 'blob',
      baseURL: import.meta.env.VITE_API_BASE_URL,
      signal: controller.signal
    })
    if (controller !== activeController) return
    captchaId.value = response.headers['x-captcha-id'] || ''
    if (captchaUrl.value.startsWith('blob:')) {
      URL.revokeObjectURL(captchaUrl.value)
    }
    captchaUrl.value = URL.createObjectURL(response.data)
  } catch (error: any) {
    if (axios.isCancel(error) || error?.code === 'ERR_CANCELED') return
    console.error('刷新验证码失败:', error)
  } finally {
    if (activeController === controller) {
      activeController = null
    }
  }
}

// 监听主题变化，自动刷新验证码
watch(() => themeStore.theme, () => {
  refreshCaptcha()
})

onMounted(() => {
  refreshCaptcha()
})

onUnmounted(() => {
  activeController?.abort()
  activeController = null
  if (captchaUrl.value.startsWith('blob:')) {
    URL.revokeObjectURL(captchaUrl.value)
  }
})

// 暴露 captchaId 和 refreshCaptcha 供父组件使用
defineExpose({
  captchaId,
  refreshCaptcha
})
</script>

<style scoped lang="scss">
.captcha-input-wrapper {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  width: 100%;
}

.captcha-image-box {
  flex: 1;
  display: flex;
  justify-content: flex-end;
}

.captcha-image {
  cursor: pointer;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-color);
  transition: all 0.3s ease;
  box-shadow: var(--shadow-input);
}

.captcha-image:hover {
  opacity: 0.9;
  transform: scale(1.02);
  box-shadow: var(--shadow-input-hover);
}
</style>

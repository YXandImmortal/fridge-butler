<template>
  <AuthLayout
      title="用户注册"
      :subtitle="`创建您的账户，开启${systemName || '冰箱管理系统'}之旅`"
  >
    <el-form
        ref="registerFormRef"
        :model="registerForm"
        :rules="registerRules"
        class="auth-form"
        @keyup.enter="handleRegister"
    >
      <el-form-item prop="username">
        <CustomInput
            v-model="registerForm.username"
            placeholder="请输入用户名（最多50个字符）"
            icon="icon-contact"
            size="large"
        />
      </el-form-item>

      <el-form-item prop="password">
        <CustomInput
            v-model="registerForm.password"
            placeholder="请输入密码"
            icon="icon-lock"
            type="password"
            :showPassword="true"
            size="large"
        />
      </el-form-item>

      <el-form-item prop="confirmPassword">
        <CustomInput
            v-model="registerForm.confirmPassword"
            placeholder="请再次输入密码"
            icon="icon-lock"
            type="password"
            :showPassword="true"
            size="large"
        />
      </el-form-item>

      <el-form-item prop="mobile">
        <CustomInput
            v-model="registerForm.mobile"
            placeholder="请输入手机号码（选填,可用于登录）"
            icon="icon-device-phone"
            size="large"
        />
      </el-form-item>

      <el-form-item prop="email">
        <EmailVerifyInput
            v-model="registerForm.email"
            :send-captcha="sendRegisterEmailCaptcha"
            @send="emailCaptchaVisible = true"
        />
      </el-form-item>

      <transition name="el-zoom-in-top">
        <el-form-item v-show="emailCaptchaVisible" prop="emailCaptcha">
          <CustomInput
              v-model="registerForm.emailCaptcha"
              placeholder="请输入邮箱验证码"
              icon="icon-captcha"
              :maxlength="6"
              size="large"
          />
        </el-form-item>
      </transition>

      <el-form-item prop="captcha">
        <CaptchaInput
            v-model="registerForm.captcha"
            ref="captchaInputRef"
        />
      </el-form-item>

      <AuthButtonGroup
          primary-text="点击注册"
          secondary-text="已有账号？登录"
          :loading="loading"
          loading-text="注册中..."
          @primary-action="handleRegister"
          @secondary-action="handleBackToLogin"
      />
    </el-form>
  </AuthLayout>
</template>

<script setup lang="ts">
import {ref, reactive, onMounted, watch} from 'vue'
import {useRouter} from 'vue-router'
import {registerUser, sendEmailCaptcha} from '@/api/auth'
import showMessage from '@/utils/message'
import {useSystemStore} from '@/stores/system'
import {useUserStore} from '@/stores/user'
import AuthLayout from "@/layouts/AuthLayout.vue"
import AuthButtonGroup from "@/components/auth/AuthButtonGroup.vue"
import CustomInput from "@/components/ui/CustomInput.vue"
import CaptchaInput from "@/components/form/CaptchaInput.vue"
import EmailVerifyInput from "@/components/form/EmailVerifyInput.vue"

const router = useRouter()
const systemStore = useSystemStore()
const userStore = useUserStore()
const {systemName, getSystemInfo} = systemStore;
const registerFormRef = ref()
const captchaInputRef = ref()
const loading = ref(false)
const emailCaptchaVisible = ref(false)

/** 发送注册场景邮箱验证码 */
const sendRegisterEmailCaptcha = (email: string) => sendEmailCaptcha({email, type: 'REGISTER'})

// 初始化系统信息
onMounted(async () => {
  await getSystemInfo()
})

// 注册表单数据
const registerForm = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  mobile: '',
  email: '',
  emailCaptcha: '',
  captcha: ''
})

// 监听邮箱变化：修改或清空时隐藏验证码输入框并清空已输入的验证码
watch(() => registerForm.email, () => {
  emailCaptchaVisible.value = false
  registerForm.emailCaptcha = ''
})

// 自定义验证规则：密码
const validatePassword = (rule: any, value: any, callback: any) => {
  if (value === '') {
    callback(new Error('请输入密码'))
  } else if (value.length < 8 || value.length > 20) {
    callback(new Error('密码长度应为8-20位'))
  } else {
    let typeCount = 0
    if (/[A-Z]/.test(value)) typeCount++
    if (/[a-z]/.test(value)) typeCount++
    if (/[0-9]/.test(value)) typeCount++
    if (/[!@#$%^&*()_+\-=[\]{};':"\\|,.<>/?]/.test(value)) typeCount++

    if (typeCount < 2) {
      callback(new Error('密码需包含大写字母、小写字母、数字、特殊符号中的至少两种'))
    } else if (registerForm.username && value.includes(registerForm.username)) {
      callback(new Error('密码不能包含用户名'))
    } else if (registerForm.mobile && value.includes(registerForm.mobile)) {
      callback(new Error('密码不能包含手机号'))
    } else {
      callback()
    }
  }
}

// 自定义验证规则：手机号（选填，填写时校验格式）
const validateMobile = (rule: any, value: any, callback: any) => {
  if (value === '' || value == null) {
    callback()
  } else if (!/^1[3-9]\d{9}$/.test(value)) {
    callback(new Error('手机号格式不正确'))
  } else {
    callback()
  }
}

// 自定义验证规则：邮箱（选填，填写时校验格式）
const validateEmail = (rule: any, value: any, callback: any) => {
  if (value === '' || value == null) {
    callback()
  } else if (!/^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/.test(value)) {
    callback(new Error('邮箱格式不正确'))
  } else {
    callback()
  }
}

// 自定义验证规则：邮箱验证码（填写了邮箱则必填）
const validateEmailCaptcha = (rule: any, value: any, callback: any) => {
  if (registerForm.email && (value === '' || value == null)) {
    callback(new Error('请输入邮箱验证码'))
  } else if (value && !/^\d{6}$/.test(value)) {
    callback(new Error('邮箱验证码为6位数字'))
  } else {
    callback()
  }
}

// 自定义验证规则：确认密码
const validateConfirmPassword = (rule: any, value: any, callback: any) => {
  if (value === '') {
    callback(new Error('请再次输入密码'))
  } else if (value !== registerForm.password) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

// 表单验证规则
const registerRules = {
  username: [
    {required: true, message: '用户名不能为空', trigger: 'blur'},
    {max: 50, message: '用户名长度不能超过50', trigger: 'blur'}
  ],
  password: [
    {required: true, validator: validatePassword, trigger: 'blur'}
  ],
  confirmPassword: [
    {required: true, validator: validateConfirmPassword, trigger: 'blur'}
  ],
  mobile: [
    {validator: validateMobile, trigger: 'blur'}
  ],
  email: [
    {validator: validateEmail, trigger: 'blur'}
  ],
  emailCaptcha: [
    {validator: validateEmailCaptcha, trigger: 'blur'}
  ],
  captcha: [
    {required: true, message: '验证码不能为空', trigger: 'blur'},
    {min: 4, max: 4, message: '验证码长度为4位', trigger: 'blur'}
  ]
}

// 注册方法
const handleRegister = async () => {
  if (loading.value) return

  // 前置检查：已输入邮箱但未点击验证获取验证码
  if (registerForm.email && !emailCaptchaVisible.value) {
    showMessage.warning('您已输入邮箱，请先点击"验证"获取验证码')
    return
  }

  // 先验证表单
  try {
    await registerFormRef.value.validate()
  } catch {
    return // 表单验证失败，直接返回
  }

  // 执行注册请求
  try {
    loading.value = true

    // 传递captchaId到注册请求
    const registerData = {
      ...registerForm,
      captchaId: captchaInputRef.value?.captchaId || ''
    }

    const res = await registerUser(registerData)

    if (res.code === 200) {
      showMessage.success(res.message || '注册成功！')

      // 自动登录：后端已返回和登录相同的响应数据
      if (res.data) {
        userStore.saveLoginData(res.data)

        // 记录注册/登录后的 EXP、徽章、等级信息，首页挂载后展示
        const loginExp = res.data?.expGained ?? 0
        const loginBadges = res.data?.badgesUnlocked || []
        if (loginExp > 0 || loginBadges.length > 0) {
          sessionStorage.setItem('pending_login_exp', JSON.stringify({
            exp: loginExp,
            description: '每日登录',
            badges: loginBadges
          }))
        }

        const loginLevel = res.data?.level
        if (loginLevel) {
          sessionStorage.setItem('pending_login_level', JSON.stringify({
            leveledUp: res.data?.leveledUp === true,
            level: loginLevel
          }))
        }
      }

      setTimeout(() => {
        // 根据角色跳转到对应首页（与登录页逻辑保持一致）
        if (userStore.roleId === 1) {
          router.push({name: 'super-admin-dashboard'})
        } else {
          router.push({name: 'user-index'})
        }
      }, 1500)
    } else {
      showMessage.error(res.message || '注册失败')
      // 注册失败时刷新验证码
      await captchaInputRef.value?.refreshCaptcha()
    }
  } catch (error: any) {
    // 网络错误、请求超时、拦截器reject等异常情况
    console.error('注册失败:', error)
    // 异常时刷新验证码
    await captchaInputRef.value?.refreshCaptcha()
  } finally {
    loading.value = false
  }
}

// 返回登录页面
const handleBackToLogin = () => {
  router.push('/login')
}
</script>

<style scoped lang="scss">
/* 验证错误时的样式 */
.el-form-item.is-error :deep(.custom-input) {
  border-color: var(--el-color-danger);
}

.el-form-item.is-error :deep(.custom-input.is-focused) {
  box-shadow: 0 4px 16px rgba(245, 108, 108, 0.3), 0 0 0 3px rgba(245, 108, 108, 0.15);
}
</style>
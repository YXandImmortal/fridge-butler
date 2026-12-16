<template>
  <FridgeDoorError
      code="500"
      status="故障"
      tone="danger"
      indicator="blink"
      title="冰箱出了故障"
      description="服务器处理这个请求时出错。请稍后重试；如果反复出现，请把错误码 500 告诉技术支持。"
  >
    <template #actions>
      <CustomButton type="primary" size="large" @click="reload">
        <i class="iconfont icon-reload"/>
        刷新页面
      </CustomButton>
      <CustomButton size="large" @click="goHome">
        <i class="iconfont icon-home"/>
        回到首页
      </CustomButton>
    </template>
  </FridgeDoorError>
</template>

<script setup lang="ts">
import {useRouter} from 'vue-router'
import {useUserStore} from '@/stores/user'
import FridgeDoorError from '@/components/error/FridgeDoorError.vue'
import CustomButton from '@/components/ui/CustomButton.vue'

const router = useRouter()
const userStore = useUserStore()

const goHome = () => {
  if (!userStore.isLoggedIn) {
    router.push({name: 'landing'})
  } else if (userStore.roleId === 1) {
    router.push({name: 'super-admin-dashboard'})
  } else {
    router.push({name: 'user-index'})
  }
}

const goBack = () => {
  router.back()
}

const reload = () => {
  window.location.reload()
}
</script>


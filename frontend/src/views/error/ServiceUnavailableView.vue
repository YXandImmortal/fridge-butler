<template>
  <FridgeDoorError
      code="503"
      status="除霜"
      tone="service"
      indicator="progress"
      title="冰箱正在除霜"
      description="服务暂时不可用，我们正在恢复，通常几分钟内完成。"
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


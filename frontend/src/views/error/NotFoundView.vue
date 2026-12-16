<template>
  <FridgeDoorError
      code="404"
      status="空"
      tone="info"
      title="这个隔层是空的"
      description="你要找的页面不在这里。链接可能已经过期，或者地址输错了。"
  >
    <template #actions>
      <CustomButton type="primary" size="large" @click="goHome">
        <i class="iconfont icon-home"/>
        回到首页
      </CustomButton>
      <CustomButton size="large" @click="goBack">
        <i class="iconfont icon-arrow-left"/>
        返回上一页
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
</script>


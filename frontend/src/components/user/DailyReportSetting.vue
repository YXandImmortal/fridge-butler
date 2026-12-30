<template>
  <div class="daily-report-setting">
    <div class="setting-info">
      <div class="setting-title">
        <i class="iconfont icon-mail"/>
        每日冰箱报告
      </div>
      <div class="setting-desc">
        每天上午 10 点把保鲜评分、临期食材与今日小贴士发送到你的绑定邮箱
      </div>
    </div>
    <CustomSwitch
        :model-value="enabled"
        :active-value="true"
        :inactive-value="false"
        :loading="loading || updating"
        inline-prompt
        active-text="开"
        inactive-text="关"
        @change="(val) => handleToggle(val)"
    />
  </div>
</template>

<script setup lang="ts">
import {onMounted, ref} from 'vue'
import CustomSwitch from '@/components/ui/CustomSwitch.vue'
import {getDailyReportSetting, updateDailyReportSetting} from '@/api/report'
import showMessage from '@/utils/message'

const enabled = ref(true)
const loading = ref(false)
const updating = ref(false)

onMounted(async () => {
  loading.value = true
  try {
    const res = await getDailyReportSetting()
    enabled.value = res?.data?.enabled !== false
  } catch (error) {
    console.error('加载每日冰箱报告设置失败:', error)
  } finally {
    loading.value = false
  }
})

const handleToggle = async (val: boolean) => {
  if (updating.value) return
  const previous = enabled.value
  enabled.value = val
  updating.value = true
  try {
    const res = await updateDailyReportSetting({enabled: val})
    if (res?.code === 200) {
      showMessage.success(val ? '已开启每日冰箱报告' : '已关闭每日冰箱报告')
    } else {
      enabled.value = previous
      showMessage.error(res?.message || '设置保存失败')
    }
  } catch (error) {
    enabled.value = previous
    showMessage.error('设置保存失败')
    console.error('更新每日冰箱报告设置失败:', error)
  } finally {
    updating.value = false
  }
}
</script>

<style scoped lang="scss">
.daily-report-setting {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  margin-bottom: var(--space-6);
  padding: var(--space-5);
  background: var(--card-bg);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
}

.setting-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.setting-title {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);

  .iconfont {
    font-size: 18px;
    color: var(--primary-color);
  }
}

.setting-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.5;
}

@media (max-width: 768px) {
  .daily-report-setting {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>

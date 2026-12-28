<template>
  <div class="admin-ai-container">
    <div class="page-header">
      <div class="page-header-left">
        <i class="iconfont icon-deepseek page-header-icon"/>
        <h1 class="page-title">AI 配置</h1>
      </div>
      <p class="page-subtitle">分别管理对话与视觉识别的模型、API 密钥，并查看调用用量</p>
    </div>

    <div class="scene-stack">
      <AiSceneConfigCard
          scene="chat"
          title="对话模型配置"
          subtitle="保存后应用于聊天、物品推荐、采购助手、容量估算和定时任务等文本 AI 功能"
          icon="icon-chat"
          :providers="providers"
          :config="chatConfig"
          :loading="configLoading"
          :saving="savingScene === 'chat'"
          @save="(payload) => handleSaveScene('chat', payload)"
      />

      <AiSceneConfigCard
          scene="vision"
          title="视觉识别模型配置"
          subtitle="用于图片入库等需要图片输入的能力，未配置时默认使用通义千问 qwen3.8-flash"
          icon="icon-checklist"
          :providers="providers"
          :config="visionConfig"
          :loading="configLoading"
          :saving="savingScene === 'vision'"
          @save="(payload) => handleSaveScene('vision', payload)"
      />
    </div>

    <div class="usage-section">
      <div class="usage-header">
        <div class="card-title-wrapper">
          <i class="iconfont icon-chart card-title-icon"/>
          <div>
            <h3 class="card-title">AI 请求用量</h3>
            <p class="card-subtitle">按实际发往模型服务的请求统计，包含失败与重试</p>
          </div>
        </div>
        <CustomSegmented
            v-model="usageDays"
            :options="usageDayOptions"
            size="small"
            @change="fetchUsage"
        />
      </div>

      <div class="stats-row">
        <StatCard :value="usage.requestTotal" label="累计请求" icon-class="icon-deepseek" suffix=" 次"/>
        <StatCard :value="usage.requestToday" label="今日请求" icon-class="icon-chart" type="success" suffix=" 次"/>
        <StatCard :value="usage.successTotal" label="累计成功" icon-class="icon-check" type="success" suffix=" 次"/>
        <StatCard :value="usage.failureTotal" label="累计失败" icon-class="icon-close" type="danger" suffix=" 次"/>
      </div>

      <div class="chart-card" v-loading="usageLoading">
        <div class="chart-header">
          <h3 class="chart-title">近 {{ usageDays }} 天请求趋势</h3>
          <CustomButton plain size="small" :loading="usageLoading" @click="fetchUsage">
            刷新
          </CustomButton>
        </div>
        <v-chart
            v-if="usage.trend.length > 0"
            class="chart-body"
            :option="trendChartOption"
            autoresize
        />
        <el-empty v-else-if="!usageLoading" description="暂无请求统计数据" class="chart-empty"/>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import {computed, onMounted, ref} from 'vue'
import {use} from 'echarts/core'
import {CanvasRenderer} from 'echarts/renderers'
import {LineChart} from 'echarts/charts'
import {GridComponent, LegendComponent, TooltipComponent} from 'echarts/components'
import {LegacyGridContainLabel} from 'echarts/features'
import VChart from 'vue-echarts'
import CustomButton from '@/components/ui/CustomButton.vue'
import CustomSegmented from '@/components/ui/CustomSegmented.vue'
import StatCard from '@/components/data-center/StatCard.vue'
import AiSceneConfigCard from '@/components/super-admin/AiSceneConfigCard.vue'
import {getAiConfig, getAiProviders, getAiUsage, updateAiChatConfig, updateAiVisionConfig} from '@/api/admin'
import type {AiConfigUpdateRequest, AiConfigVO, AiUsageStatsVO} from '@/api/generated/models'
import {getChartThemeColors} from '@/utils/data-analysis'
import {useThemeStore} from '@/stores/theme'
import showMessage from '@/utils/message'

use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, LegendComponent, LegacyGridContainLabel])

const themeStore = useThemeStore()
const configLoading = ref(false)
const usageLoading = ref(false)
const savingScene = ref<'chat' | 'vision' | ''>('')
const providers = ref<any[]>([])
const chatConfig = ref<AiConfigVO | null>(null)
const visionConfig = ref<AiConfigVO | null>(null)
const usageDays = ref(7)
const usage = ref<Required<AiUsageStatsVO>>({requestTotal: 0, requestToday: 0, successTotal: 0, failureTotal: 0, trend: []})

const usageDayOptions = [
  {label: '近 7 天', value: 7},
  {label: '近 30 天', value: 30}
]

const trendChartOption = computed(() => {
  const colors = getChartThemeColors(themeStore.isDark)
  const dates = usage.value.trend.map((item: any) => item.date)
  const seriesConfig = [
    {name: '总请求', field: 'totalCount', color: '#64B5F6'},
    {name: '成功', field: 'successCount', color: '#81C784'},
    {name: '失败', field: 'failureCount', color: '#E57373'}
  ]
  return {
    color: seriesConfig.map((item: any) => item.color),
    tooltip: {
      trigger: 'axis',
      backgroundColor: colors.tooltipBg,
      borderColor: colors.tooltipBorder,
      textStyle: {color: colors.textColor}
    },
    legend: {
      data: seriesConfig.map((item: any) => item.name),
      top: '2%',
      textStyle: {color: colors.subTextColor, fontSize: 12}
    },
    grid: {left: '3%', right: '4%', bottom: '3%', top: '18%', containLabel: true},
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: dates,
      axisLine: {lineStyle: {color: colors.axisLineColor}},
      axisLabel: {
        color: colors.subTextColor,
        fontSize: 11,
        formatter: (value: any) => typeof value === 'string' ? value.slice(5).replace('-', '/') : value
      }
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: {lineStyle: {color: colors.splitLineColor, type: 'dashed'}}
    },
    series: seriesConfig.map((item: any) => ({
      name: item.name,
      type: 'line',
      smooth: true,
      showSymbol: false,
      symbol: 'circle',
      symbolSize: 6,
      lineStyle: {width: 2.5, color: item.color},
      itemStyle: {color: item.color},
      data: usage.value.trend.map((row: any) => row[item.field] ?? 0)
    }))
  }
})

const fetchConfig = async () => {
  configLoading.value = true
  try {
    const [providerRes, configRes] = await Promise.all([getAiProviders(), getAiConfig()])
    if (providerRes.code !== 200 || !Array.isArray(providerRes.data)) {
      throw new Error(providerRes.message || '获取厂商目录失败')
    }
    if (configRes.code !== 200 || !configRes.data) {
      throw new Error(configRes.message || '获取 AI 配置失败')
    }
    providers.value = providerRes.data
    chatConfig.value = configRes.data.chat ?? null
    visionConfig.value = configRes.data.vision ?? null
  } catch (error: any) {
    console.error('获取 AI 配置失败:', error)
    showMessage.error(error.message || '获取 AI 配置失败')
  } finally {
    configLoading.value = false
  }
}

const handleSaveScene = async (scene: 'chat' | 'vision', payload: AiConfigUpdateRequest) => {
  savingScene.value = scene
  try {
    const res = scene === 'chat' ? await updateAiChatConfig(payload) : await updateAiVisionConfig(payload)
    if (res.code !== 200 || !res.data) {
      showMessage.error(res.message || '保存 AI 配置失败')
      return
    }
    if (scene === 'chat') {
      chatConfig.value = res.data
    } else {
      visionConfig.value = res.data
    }
    showMessage.success(scene === 'chat' ? '对话配置已保存并应用' : '视觉识别配置已保存并应用')
  } catch (error: any) {
    console.error('保存 AI 配置失败:', error)
  } finally {
    savingScene.value = ''
  }
}

const fetchUsage = async () => {
  usageLoading.value = true
  try {
    const res = await getAiUsage(usageDays.value)
    if (res.code === 200 && res.data) {
      usage.value = {
        requestTotal: res.data.requestTotal ?? 0,
        requestToday: res.data.requestToday ?? 0,
        successTotal: res.data.successTotal ?? 0,
        failureTotal: res.data.failureTotal ?? 0,
        trend: res.data.trend ?? []
      }
    } else {
      showMessage.error(res.message || '获取 AI 请求用量失败')
    }
  } catch (error: any) {
    console.error('获取 AI 请求用量失败:', error)
  } finally {
    usageLoading.value = false
  }
}

onMounted(() => {
  fetchConfig()
  fetchUsage()
})
</script>

<style scoped lang="scss">
.admin-ai-container {
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  animation: fade-in-up 0.6s ease-out;
}

.page-header {
  margin-bottom: var(--space-6);
}

.page-header-left,
.card-title-wrapper,
.usage-header,
.chart-header {
  display: flex;
  align-items: center;
}

.page-header-left {
  gap: var(--space-3);
  margin-bottom: var(--space-2);
}

.page-header-icon {
  font-size: 28px;
}

.page-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-primary);
}

.page-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
}

.scene-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-6);
}

.chart-card {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
  box-shadow: var(--shadow-sm);
  border: 1px solid var(--border-color);
}

.card-title-wrapper {
  gap: var(--space-3);
  min-width: 0;
}

.card-title-icon {
  font-size: 23px;
  color: var(--primary-color);
  flex-shrink: 0;
}

.card-title,
.chart-title {
  margin: 0 0 var(--space-1);
  color: var(--text-primary);
  font-size: 18px;
  font-weight: 600;
}

.usage-section {
  margin-top: var(--space-6);
}

.usage-header {
  justify-content: space-between;
  gap: var(--space-4);
  margin-bottom: var(--space-5);
}

.stats-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-5);
  margin-bottom: var(--space-5);
}

.chart-card {
  min-height: 340px;
}

.chart-header {
  justify-content: space-between;
  margin-bottom: var(--space-4);
}

.chart-body {
  width: 100%;
  height: 280px;
}

.chart-empty {
  height: 260px;
}

@media (max-width: 1100px) {
  .stats-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .page-title {
    font-size: 22px;
  }

  .chart-card {
    padding: var(--space-4);
  }

  .stats-row {
    gap: var(--space-4);
  }
}

@media (max-width: 480px) {
  .page-title {
    font-size: 20px;
  }

  .stats-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
  }

  .usage-header {
    align-items: flex-start;
    flex-direction: column;
  }
}

@keyframes fade-in-up {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
</style>

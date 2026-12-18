<template>
  <div class="admin-health-container">
    <!-- 页面标题 -->
    <div class="page-header">
      <div class="page-header-left">
        <i class="iconfont icon-heart page-header-icon" />
        <h1 class="page-title">系统健康</h1>
      </div>
      <div class="page-header-bar">
        <p class="page-subtitle">系统运行状态与关键指标总览</p>
        <div class="header-actions">
          <span v-if="overview" class="last-updated">
            <i class="iconfont icon-clock" />
            最近检查 {{ checkedAtText }}
          </span>
          <div class="auto-refresh-control">
            <span>自动刷新（30 秒）</span>
            <CustomSwitch v-model="autoRefresh" size="small" />
          </div>
          <CustomButton plain size="small" :loading="manualRefreshing" @click="fetchHealth(true)">
            <i v-if="!manualRefreshing" class="iconfont icon-reload" />
            刷新
          </CustomButton>
        </div>
      </div>
    </div>

    <!-- 首次加载状态 -->
    <div v-if="initialLoading" class="loading-wrapper">
      <el-skeleton :rows="8" animated />
      <p class="loading-hint">正在检查系统健康状态，请稍候...</p>
    </div>

    <template v-else>
      <el-alert
        v-if="staleError"
        title="健康数据刷新失败，当前展示最近一次检查结果，数据可能已过期"
        type="warning"
        :closable="false"
        show-icon
        class="error-banner"
      />

      <template v-if="overview">
        <!-- 整体健康概览 -->
        <div class="chart-card overview-card">
          <div class="overview-main">
            <div class="overview-info">
              <div class="overview-status-line">
                <span class="overview-caption">整体状态</span>
                <el-tag :type="overallTagType" size="large" effect="light" round>
                  {{ overallMeta.label }}
                </el-tag>
              </div>
              <h2 class="overview-title">{{ overallSummaryText }}</h2>
              <div class="summary-chips">
                <span class="summary-chip summary-chip--up">正常 {{ summary.up ?? 0 }}</span>
                <span class="summary-chip summary-chip--degraded">注意 {{ summary.degraded ?? 0 }}</span>
                <span class="summary-chip summary-chip--down">异常 {{ summary.down ?? 0 }}</span>
                <span class="summary-chip summary-chip--unknown">未知 {{ summary.unknown ?? 0 }}</span>
                <span class="summary-chip summary-chip--disabled">已禁用 {{ summary.disabled ?? 0 }}</span>
              </div>
            </div>
            <div class="overview-score">
              <el-progress
                v-if="hasScore"
                type="dashboard"
                :percentage="scorePercent"
                :status="overallProgressStatus"
                :width="132"
                :stroke-width="10"
              >
                <template #default>
                  <div class="score-value">{{ scoreText }}</div>
                  <div class="score-caption">健康评分</div>
                </template>
              </el-progress>
              <div v-else class="score-fallback">
                <div class="score-value">--</div>
                <div class="score-caption">健康评分</div>
              </div>
            </div>
          </div>

          <div class="overview-system-info">
            <div class="system-info-item">
              <span class="system-info-label">系统名称</span>
              <span class="system-info-value">{{ systemInfo.systemName || '--' }}</span>
            </div>
            <div class="system-info-item">
              <span class="system-info-label">系统版本</span>
              <span class="system-info-value">{{ systemInfo.version || '--' }}</span>
            </div>
            <div class="system-info-item">
              <span class="system-info-label">运行环境</span>
              <span class="system-info-value">{{ systemInfo.profile || '--' }}</span>
            </div>
            <div class="system-info-item">
              <span class="system-info-label">构建时间</span>
              <span class="system-info-value">{{ systemInfo.buildTime || '--' }}</span>
            </div>
            <div class="system-info-item">
              <span class="system-info-label">运行时长</span>
              <span class="system-info-value">{{ uptimeText }}</span>
            </div>
          </div>
        </div>

        <!-- 组件状态 -->
        <div class="section-header">
          <div class="section-title-wrapper">
            <i class="iconfont icon-server section-title-icon" />
            <div>
              <h2 class="section-title">组件状态</h2>
              <p class="section-subtitle">数据库、磁盘、内存、API、AI 与邮件配置的当前检查结果</p>
            </div>
          </div>
        </div>

        <div v-if="componentCards.length === 0" class="chart-card empty-card">
          <el-empty description="暂无组件检查结果" />
        </div>
        <div v-else class="components-grid">
          <div
            v-for="card in componentCards"
            :key="card.key"
            class="chart-card component-card"
            :class="`component-card--${card.status.toLowerCase()}`"
          >
            <div class="component-header">
              <div class="component-heading">
                <span class="component-icon">
                  <i class="iconfont" :class="card.iconClass" />
                </span>
                <div class="component-title-block">
                  <h3 class="component-name">{{ card.name }}</h3>
                  <span class="component-key">{{ card.key }}</span>
                </div>
              </div>
              <el-tag :type="card.tagType" size="small" effect="light" round>
                {{ card.statusLabel }}
              </el-tag>
            </div>

            <p class="component-message">{{ card.message }}</p>

            <div v-if="card.progress" class="component-progress">
              <div class="progress-head">
                <span class="progress-label">{{ card.progress.label }}</span>
                <span class="progress-value">{{ formatPercent(card.progress.percent) }}</span>
              </div>
              <el-progress
                :percentage="card.progress.percent"
                :status="card.progress.status"
                :stroke-width="8"
                :show-text="false"
              />
            </div>

            <div v-if="card.metrics.length > 0" class="component-metrics">
              <div v-for="metric in card.metrics" :key="metric.label" class="metric-item">
                <span class="metric-label">{{ metric.label }}</span>
                <span class="metric-value">{{ metric.value }}</span>
              </div>
            </div>

            <div class="component-footer">
              <i class="iconfont icon-clock" />
              <span>检查时间：{{ card.checkedAt }}</span>
            </div>
          </div>
        </div>
      </template>

      <!-- 无数据或首次加载失败 -->
      <div v-else class="chart-card empty-card">
        <el-empty :description="emptyDescription">
          <CustomButton plain size="small" :loading="manualRefreshing" @click="fetchHealth(true)">
            重新加载
          </CustomButton>
        </el-empty>
      </div>

      <div class="health-note">
        <i class="iconfont icon-info-box" />
        <span>
          数据库、磁盘与 JVM 内存为实时探测；API 请求指标来自应用内存滑动统计（重启后清零）；AI 与邮件仅检查配置和近期记录，不会主动调用外部模型或发送邮件。
        </span>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import CustomButton from '@/components/ui/CustomButton.vue'
import CustomSwitch from '@/components/ui/CustomSwitch.vue'
import { getHealthOverview } from '@/api/admin'
import type {
  SystemHealthComponentVO,
  SystemHealthOverviewVO,
  SystemHealthSummaryVO,
  SystemHealthSystemInfoVO
} from '@/api/generated/models'

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'
type ProgressStatus = '' | 'success' | 'exception' | 'warning'

interface StatusMeta {
  label: string
  tag: TagType
  progressStatus: ProgressStatus
}

interface HealthMetric {
  label: string
  value: string
}

interface HealthProgress {
  label: string
  percent: number
  status: ProgressStatus
}

interface HealthComponentCard {
  key: string
  name: string
  iconClass: string
  status: string
  statusLabel: string
  tagType: TagType
  message: string
  metrics: HealthMetric[]
  progress: HealthProgress | null
  checkedAt: string
}

const AUTO_REFRESH_INTERVAL = 30_000

const UNKNOWN_META: StatusMeta = { label: '未知', tag: 'info', progressStatus: '' }
const STATUS_META: Record<string, StatusMeta> = {
  UP: { label: '正常', tag: 'success', progressStatus: 'success' },
  DEGRADED: { label: '注意', tag: 'warning', progressStatus: 'warning' },
  DOWN: { label: '异常', tag: 'danger', progressStatus: 'exception' },
  UNKNOWN: UNKNOWN_META,
  DISABLED: { label: '已禁用', tag: 'info', progressStatus: '' }
}

const COMPONENT_ICON_MAP: Record<string, string> = {
  database: 'icon-server',
  disk: 'icon-chart',
  memory: 'icon-speed-slow',
  api: 'icon-trending',
  ai: 'icon-deepseek',
  mail: 'icon-mail'
}

const COMPONENT_NAME_MAP: Record<string, string> = {
  database: '数据库',
  disk: '磁盘空间',
  memory: 'JVM 内存',
  api: 'API 请求',
  ai: 'AI 服务',
  mail: '邮件服务'
}

const statusMeta = (status?: string): StatusMeta => STATUS_META[status || 'UNKNOWN'] ?? UNKNOWN_META

const formatPercent = (value: number | null): string => {
  if (value == null || !Number.isFinite(value)) return '--'
  return `${Number(value.toFixed(1))}%`
}

const formatMs = (value: number | null): string => {
  if (value == null || !Number.isFinite(value)) return '--'
  return `${Math.round(value)} ms`
}

const formatNumber = (value: number | null): string => {
  if (value == null || !Number.isFinite(value)) return '--'
  return String(value)
}

const formatMb = (value: number | null): string => {
  if (value == null || !Number.isFinite(value)) return '--'
  return `${Number(value.toFixed(1))} MB`
}

const formatBytes = (value: number | null): string => {
  if (value == null || !Number.isFinite(value) || value < 0) return '--'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let size = value
  let index = 0
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024
    index += 1
  }
  const unit = units[index] ?? 'B'
  return `${index === 0 ? Math.round(size) : size.toFixed(1)} ${unit}`
}

const formatScore = (value: number | null): string => {
  if (value == null || !Number.isFinite(value)) return '--'
  return value.toFixed(1)
}

const formatUptime = (seconds?: number): string => {
  if (seconds == null || !Number.isFinite(seconds) || seconds < 0) return '--'
  const total = Math.floor(seconds)
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const secs = total % 60
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分`
  if (minutes > 0) return `${minutes} 分 ${secs} 秒`
  return `${secs} 秒`
}

// ==================== 数据状态 ====================
const overview = ref<SystemHealthOverviewVO | null>(null)
const isRequesting = ref(false)
const manualRefreshing = ref(false)
const errorMessage = ref('')
const autoRefresh = ref(true)
let refreshTimer: number | null = null

// ==================== 计算属性 ====================
const initialLoading = computed(() => isRequesting.value && !overview.value)
const staleError = computed(() => Boolean(errorMessage.value && overview.value))
const emptyDescription = computed(() => errorMessage.value || '暂未获取到系统健康数据')
const checkedAtText = computed(() => overview.value?.checkedAt || '--')

const overallStatus = computed(() => overview.value?.overallStatus || 'UNKNOWN')
const overallMeta = computed<StatusMeta>(() => statusMeta(overallStatus.value))
const overallTagType = computed<TagType>(() => overallMeta.value.tag)
const overallProgressStatus = computed<ProgressStatus>(() => overallMeta.value.progressStatus)
const summary = computed<SystemHealthSummaryVO>(() => overview.value?.summary ?? {})
const systemInfo = computed<SystemHealthSystemInfoVO>(() => overview.value?.systemInfo ?? {})
const score = computed(() => overview.value?.score ?? null)
const hasScore = computed(() => score.value != null)
const scoreText = computed(() => formatScore(score.value))
const scorePercent = computed(() => {
  const value = score.value
  if (value == null) return 0
  return Math.min(100, Math.max(0, Math.round(value)))
})
const uptimeText = computed(() => formatUptime(systemInfo.value.uptimeSeconds))

const overallSummaryText = computed(() => {
  const data = summary.value
  switch (overallStatus.value) {
    case 'DOWN':
      return `检测到 ${data.down ?? 0} 项组件异常，请尽快排查处理`
    case 'DEGRADED':
      return `检测到 ${data.degraded ?? 0} 项组件需关注`
    case 'UP':
      return '所有已启用组件运行正常'
    default:
      return '暂无足够的有效检查结果'
  }
})

const rawDetails = (component: SystemHealthComponentVO): Record<string, unknown> => component.details ?? {}

const getDetailNumber = (component: SystemHealthComponentVO, detailKey: string): number | null => {
  const value = rawDetails(component)[detailKey]
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

const getDetailBoolean = (component: SystemHealthComponentVO, detailKey: string): boolean | null => {
  const value = rawDetails(component)[detailKey]
  return typeof value === 'boolean' ? value : null
}

const getDetailString = (component: SystemHealthComponentVO, detailKey: string): string | null => {
  const value = rawDetails(component)[detailKey]
  return typeof value === 'string' ? value : null
}

const hasDetail = (component: SystemHealthComponentVO, detailKey: string): boolean =>
  Object.prototype.hasOwnProperty.call(rawDetails(component), detailKey)

const buildMetrics = (key: string, component: SystemHealthComponentVO): HealthMetric[] => {
  const metrics: HealthMetric[] = []

  if (key === 'database') {
    if (component.latencyMs == null && Object.keys(rawDetails(component)).length === 0) {
      return metrics
    }
    const latency = getDetailNumber(component, 'latencyMs') ?? component.latencyMs ?? null
    metrics.push({ label: '连接延迟', value: formatMs(latency) })
    if (hasDetail(component, 'activeConnections')) {
      metrics.push({ label: '活跃连接', value: formatNumber(getDetailNumber(component, 'activeConnections')) })
    }
    if (hasDetail(component, 'idleConnections')) {
      metrics.push({ label: '空闲连接', value: formatNumber(getDetailNumber(component, 'idleConnections')) })
    }
    if (hasDetail(component, 'threadsAwaitingConnection')) {
      metrics.push({
        label: '等待连接',
        value: formatNumber(getDetailNumber(component, 'threadsAwaitingConnection'))
      })
    }
    return metrics
  }

  if (key === 'disk') {
    if (hasDetail(component, 'freeBytes')) {
      metrics.push({ label: '可用空间', value: formatBytes(getDetailNumber(component, 'freeBytes')) })
    }
    if (hasDetail(component, 'totalBytes')) {
      metrics.push({ label: '总空间', value: formatBytes(getDetailNumber(component, 'totalBytes')) })
    }
    return metrics
  }

  if (key === 'memory') {
    if (hasDetail(component, 'heapUsedMb')) {
      metrics.push({ label: '已用堆内存', value: formatMb(getDetailNumber(component, 'heapUsedMb')) })
    }
    if (hasDetail(component, 'heapMaxMb')) {
      metrics.push({ label: '最大堆内存', value: formatMb(getDetailNumber(component, 'heapMaxMb')) })
    }
    if (hasDetail(component, 'threadCount')) {
      metrics.push({ label: '线程数', value: formatNumber(getDetailNumber(component, 'threadCount')) })
    }
    return metrics
  }

  if (key === 'api') {
    if (hasDetail(component, 'requestCount')) {
      metrics.push({ label: '近期请求', value: formatNumber(getDetailNumber(component, 'requestCount')) })
    }
    if (hasDetail(component, 'errorRatePercent')) {
      metrics.push({
        label: '5xx 错误率',
        value: formatPercent(getDetailNumber(component, 'errorRatePercent'))
      })
    }
    if (hasDetail(component, 'averageDurationMs')) {
      metrics.push({
        label: '平均耗时',
        value: formatMs(getDetailNumber(component, 'averageDurationMs'))
      })
    }
    if (hasDetail(component, 'maxDurationMs')) {
      metrics.push({ label: '最大耗时', value: formatMs(getDetailNumber(component, 'maxDurationMs')) })
    }
    return metrics
  }

  if (key === 'ai') {
    const configured = getDetailBoolean(component, 'configured')
    if (configured != null) {
      metrics.push({ label: '配置状态', value: configured ? '已配置' : '未配置' })
    }
    const provider = getDetailString(component, 'provider')
    const model = getDetailString(component, 'model')
    if (provider || model) {
      metrics.push({ label: '厂商 / 模型', value: [provider, model].filter(Boolean).join(' / ') || '--' })
    }
    if (hasDetail(component, 'sampleCount')) {
      metrics.push({ label: '近期样本', value: formatNumber(getDetailNumber(component, 'sampleCount')) })
    }
    if (hasDetail(component, 'successRatePercent')) {
      metrics.push({
        label: '成功率',
        value: formatPercent(getDetailNumber(component, 'successRatePercent'))
      })
    }
    if (hasDetail(component, 'successCount') || hasDetail(component, 'failureCount')) {
      const success = formatNumber(getDetailNumber(component, 'successCount'))
      const failure = formatNumber(getDetailNumber(component, 'failureCount'))
      metrics.push({ label: '成功 / 失败', value: `${success} / ${failure}` })
    }
    if (hasDetail(component, 'windowHours')) {
      metrics.push({
        label: '统计窗口',
        value: `${formatNumber(getDetailNumber(component, 'windowHours'))} 小时`
      })
    }
    return metrics
  }

  if (key === 'mail') {
    const configured = getDetailBoolean(component, 'configured')
    if (configured != null) {
      metrics.push({ label: '配置状态', value: configured ? '已配置' : '未配置' })
    }
    return metrics
  }

  for (const [detailKey, detailValue] of Object.entries(rawDetails(component))) {
    if (typeof detailValue === 'number') {
      metrics.push({ label: detailKey, value: formatNumber(detailValue) })
    } else if (typeof detailValue === 'boolean') {
      metrics.push({ label: detailKey, value: detailValue ? '是' : '否' })
    } else if (typeof detailValue === 'string') {
      metrics.push({ label: detailKey, value: detailValue })
    }
  }
  return metrics
}

const buildProgress = (
  key: string,
  component: SystemHealthComponentVO,
  status: string
): HealthProgress | null => {
  let percent: number | null = null
  let label = ''
  if (key === 'disk') {
    percent = getDetailNumber(component, 'usagePercent')
    label = '磁盘使用率'
  } else if (key === 'memory') {
    percent = getDetailNumber(component, 'usagePercent')
    label = '堆内存使用率'
  }
  if (percent == null) return null
  return {
    label,
    percent: Math.min(100, Math.max(0, percent)),
    status: statusMeta(status).progressStatus
  }
}

const componentCards = computed<HealthComponentCard[]>(() => {
  const list = overview.value?.components ?? []
  return list.map((component, index) => {
    const componentKey = component.key ?? ''
    const status = component.status ?? 'UNKNOWN'
    const meta = statusMeta(status)
    return {
      key: componentKey || `component-${index}`,
      name: component.name || COMPONENT_NAME_MAP[componentKey] || '未知组件',
      iconClass: COMPONENT_ICON_MAP[componentKey] || 'icon-info-box',
      status,
      statusLabel: meta.label,
      tagType: meta.tag,
      message: component.message || (status === 'DISABLED' ? '组件未启用' : '暂无状态说明'),
      metrics: buildMetrics(componentKey, component),
      progress: buildProgress(componentKey, component, status),
      checkedAt: component.checkedAt || '--'
    }
  })
})

// ==================== 数据获取与自动刷新 ====================
const fetchHealth = async (manual = false) => {
  if (isRequesting.value) return
  isRequesting.value = true
  if (manual) manualRefreshing.value = true
  try {
    const res = await getHealthOverview()
    if (res.code === 200 && res.data) {
      overview.value = res.data
      errorMessage.value = ''
    } else {
      errorMessage.value = res.message || '获取系统健康数据失败'
    }
  } catch (error: unknown) {
    console.error('获取系统健康数据失败:', error)
    errorMessage.value = '获取系统健康数据失败，请稍后重试'
  } finally {
    isRequesting.value = false
    if (manual) manualRefreshing.value = false
  }
}

const stopTimer = () => {
  if (refreshTimer !== null) {
    window.clearInterval(refreshTimer)
    refreshTimer = null
  }
}

const startTimer = () => {
  stopTimer()
  if (!autoRefresh.value) return
  refreshTimer = window.setInterval(() => {
    if (document.visibilityState === 'visible') {
      void fetchHealth(false)
    }
  }, AUTO_REFRESH_INTERVAL)
}

watch(autoRefresh, (enabled) => {
  if (enabled) {
    startTimer()
  } else {
    stopTimer()
  }
})

onMounted(() => {
  void fetchHealth(false)
  startTimer()
})

onBeforeUnmount(() => {
  stopTimer()
})
</script>

<style scoped lang="scss">
.admin-health-container {
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  animation: fade-in-up 0.6s ease-out;
}

.page-header {
  margin-bottom: var(--space-6);
}

.page-header-left {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  margin: 0 0 var(--space-2) 0;
}

.page-header-icon {
  font-size: 28px;
}

.page-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--text-primary);
}

.page-header-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  flex-wrap: wrap;
}

.page-subtitle {
  font-size: 14px;
  color: var(--text-secondary);
  margin: 0;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: var(--space-4);
  flex-wrap: wrap;
}

.last-updated {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-tertiary);
  white-space: nowrap;
}

.auto-refresh-control {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
}

.loading-wrapper {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-8);
  box-shadow: var(--shadow-sm);
}

.loading-hint {
  text-align: center;
  color: var(--text-secondary);
  font-size: 13px;
  margin-top: var(--space-4);
}

.error-banner {
  margin-bottom: var(--space-4);
}

.chart-card {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
  box-shadow: var(--shadow-sm);
  border: 1px solid var(--border-color);
}

.overview-card {
  margin-bottom: var(--space-6);
}

.overview-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-6);
}

.overview-info {
  flex: 1;
  min-width: 0;
}

.overview-status-line {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
}

.overview-caption {
  font-size: 13px;
  color: var(--text-secondary);
}

.overview-title {
  margin: 0 0 var(--space-4) 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.4;
}

.summary-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.summary-chip {
  display: inline-flex;
  align-items: center;
  padding: 4px 10px;
  border-radius: 9999px;
  font-size: 12px;
  font-weight: 500;
  background: var(--primary-10);
  color: var(--text-secondary);
}

.summary-chip--up {
  background: var(--success-light);
  color: var(--success-color);
}

.summary-chip--degraded {
  background: rgba(255, 183, 77, 0.15);
  color: var(--warn-color);
}

.summary-chip--down {
  background: var(--danger-light);
  color: var(--danger-color);
}

.summary-chip--unknown {
  background: var(--primary-10);
  color: var(--text-secondary);
}

.summary-chip--disabled {
  background: var(--gray-40);
  color: var(--text-tertiary);
}

.overview-score {
  flex-shrink: 0;
  display: flex;
  justify-content: center;
  min-width: 150px;
}

.score-value {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.2;
}

.score-caption {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 2px;
}

.score-fallback {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 132px;
  height: 132px;
  border-radius: 50%;
  border: 8px solid var(--border-color);
}

.overview-system-info {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: var(--space-4);
  margin-top: var(--space-5);
  padding-top: var(--space-5);
  border-top: 1px solid var(--border-color);
}

.system-info-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.system-info-label {
  font-size: 12px;
  color: var(--text-tertiary);
}

.system-info-value {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
  word-break: break-word;
}

.section-header {
  margin-bottom: var(--space-4);
}

.section-title-wrapper {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.section-title-icon {
  font-size: 22px;
  color: var(--primary-color);
  flex-shrink: 0;
}

.section-title {
  margin: 0 0 var(--space-1);
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
}

.section-subtitle {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
}

.components-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-5);
  margin-bottom: var(--space-6);
}

.component-card {
  position: relative;
  overflow: hidden;
  padding: var(--space-5);
  display: flex;
  flex-direction: column;
  min-width: 0;

  &::before {
    content: '';
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    height: 3px;
    background: var(--success-color);
    opacity: 0.85;
  }
}

.component-card--degraded::before {
  background: var(--warn-color);
}

.component-card--down::before {
  background: var(--danger-color);
}

.component-card--unknown::before,
.component-card--disabled::before {
  background: var(--border-color);
}

.component-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
  margin-bottom: var(--space-3);
}

.component-heading {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.component-icon {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
  background: var(--primary-light);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;

  .iconfont {
    font-size: 20px;
    color: var(--primary-color);
  }
}

.component-card--degraded .component-icon {
  background: rgba(255, 183, 77, 0.15);

  .iconfont {
    color: var(--warn-color);
  }
}

.component-card--down .component-icon {
  background: var(--danger-light);

  .iconfont {
    color: var(--danger-color);
  }
}

.component-title-block {
  min-width: 0;
}

.component-name {
  margin: 0 0 2px;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.component-key {
  font-size: 11px;
  color: var(--text-tertiary);
  letter-spacing: 0.4px;
  text-transform: uppercase;
}

.component-message {
  margin: 0 0 var(--space-4);
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.6;
  min-height: 42px;
}

.component-progress {
  margin-bottom: var(--space-4);
}

.progress-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.progress-value {
  font-weight: 600;
  color: var(--text-primary);
}

.component-metrics {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-2) var(--space-4);
  margin-bottom: var(--space-4);
}

.metric-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.metric-label {
  font-size: 11px;
  color: var(--text-tertiary);
}

.metric-value {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
  word-break: break-word;
}

.component-footer {
  margin-top: auto;
  padding-top: var(--space-3);
  border-top: 1px solid var(--border-color);
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--text-tertiary);

  .iconfont {
    font-size: 12px;
  }
}

.empty-card {
  padding: var(--space-8);
  margin-bottom: var(--space-6);
}

.health-note {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding: var(--space-4);
  border-radius: var(--radius-md);
  background: var(--primary-10);
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.6;

  .iconfont {
    color: var(--primary-color);
    font-size: 14px;
    margin-top: 2px;
    flex-shrink: 0;
  }
}

@media (max-width: 1100px) {
  .components-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview-system-info {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .page-title {
    font-size: 22px;
  }

  .page-header-bar {
    align-items: flex-start;
    flex-direction: column;
  }

  .header-actions {
    gap: var(--space-3);
  }

  .chart-card {
    padding: var(--space-4);
  }

  .overview-main {
    align-items: flex-start;
  }

  .overview-system-info {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
  }
}

@media (max-width: 480px) {
  .page-title {
    font-size: 20px;
  }

  .header-actions {
    width: 100%;
    gap: var(--space-2);
  }

  .overview-main {
    flex-direction: column;
  }

  .overview-score {
    width: 100%;
  }

  .components-grid {
    grid-template-columns: 1fr;
  }

  .overview-system-info {
    grid-template-columns: 1fr;
  }

  .component-metrics {
    grid-template-columns: 1fr;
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

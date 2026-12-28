<template>
  <div class="config-card" v-loading="loading">
    <div class="card-header">
      <div class="card-title-wrapper">
        <i class="iconfont card-title-icon" :class="icon"/>
        <div>
          <h3 class="card-title">{{ title }}</h3>
          <p class="card-subtitle">{{ subtitle }}</p>
        </div>
      </div>
      <span v-if="form.usingDefault" class="default-badge">默认配置</span>
    </div>

    <el-form :model="form" label-position="top" class="config-form" @submit.prevent>
      <div class="form-grid">
        <el-form-item label="模型厂商" required>
          <CustomSelect
              v-model="form.provider"
              :options="providerOptions"
              :full-width="true"
              placeholder="请选择模型厂商"
              @change="handleProviderChange"
          />
        </el-form-item>

        <el-form-item label="模型 ID" required>
          <CustomSelect
              v-model="form.model"
              :options="modelOptions"
              :full-width="true"
              filterable
              allow-create
              filter-placeholder="输入模型 ID 搜索或创建"
              placeholder="选择预设模型或输入模型 ID"
          />
          <p class="field-hint">{{ modelHint }}</p>
        </el-form-item>
      </div>

      <el-form-item label="接口地址">
        <CustomInput :model-value="currentProvider?.baseUrl || ''" disabled icon="icon-deepseek"/>
      </el-form-item>

      <el-form-item label="API 密钥" :required="apiKeyRequired">
        <CustomInput
            v-model="form.apiKey"
            type="password"
            showPassword
            autocomplete="new-password"
            :maxlength="512"
            icon="icon-key"
            :placeholder="apiKeyPlaceholder"
        />
        <div class="key-status">
          <span v-if="providerChanged" class="key-status-warning">切换厂商后必须填写新厂商的 API 密钥</span>
          <span v-else-if="form.hasApiKey" class="key-status-ready">
            当前密钥：{{ form.apiKeyMasked || '已配置' }}，留空表示保持不变
          </span>
          <span v-else class="key-status-warning">尚未配置可用的 API 密钥</span>
        </div>
      </el-form-item>

      <div v-if="capabilityWarning" class="security-note is-warning">
        <i class="iconfont icon-alert"/>
        <span>{{ capabilityWarning }}</span>
      </div>

      <div class="security-note">
        <i class="iconfont icon-alert"/>
        <span>API 密钥使用 AES-GCM 加密存储，接口不会回传完整密钥。{{ keyHint }}</span>
      </div>

      <div class="form-footer">
        <CustomButton type="primary" :loading="saving" @click="handleSave">
          <i class="iconfont icon-save"/>
          保存并应用
        </CustomButton>
      </div>
    </el-form>
  </div>
</template>

<script setup lang="ts">
import type {PropType} from 'vue'
import {computed, reactive, ref, watch} from 'vue'
import CustomButton from '@/components/ui/CustomButton.vue'
import CustomInput from '@/components/ui/CustomInput.vue'
import CustomSelect from '@/components/ui/CustomSelect.vue'
import type {AiConfigUpdateRequest, AiConfigUpdateRequestProvider, AiConfigVO} from '@/api/generated/models'
import showMessage from '@/utils/message'

const props = defineProps({
  scene: {
    type: String as PropType<'chat' | 'vision'>,
    required: true
  },
  title: {
    type: String,
    required: true
  },
  subtitle: {
    type: String,
    default: ''
  },
  icon: {
    type: String,
    default: 'icon-sliders'
  },
  providers: {
    type: Array as PropType<any[]>,
    default: () => []
  },
  config: {
    type: Object as PropType<AiConfigVO | null>,
    default: null
  },
  loading: {
    type: Boolean,
    default: false
  },
  saving: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits<{
  (e: 'save', payload: AiConfigUpdateRequest): void
}>()

const savedProvider = ref<AiConfigUpdateRequestProvider>('DEEPSEEK')

const form = reactive<{
  provider: AiConfigUpdateRequestProvider
  model: string
  apiKey: string
  hasApiKey: boolean
  apiKeyMasked: string
  usingDefault: boolean
}>({
  provider: 'DEEPSEEK',
  model: '',
  apiKey: '',
  hasApiKey: false,
  apiKeyMasked: '',
  usingDefault: false
})

const isVision = computed(() => props.scene === 'vision')

/** 视觉场景只列支持图片输入的厂商；已保存的厂商即使不在列表里也要保留，避免选中值丢失 */
const providerOptions = computed(() => {
  const usable = isVision.value
      ? props.providers.filter((item: any) => item.visionCapable || item.provider === savedProvider.value)
      : props.providers
  return usable.map((item: any) => ({label: item.providerName, value: item.provider}))
})

const currentProvider = computed(() =>
    props.providers.find((item: any) => item.provider === form.provider)
)

const modelOptions = computed(() => {
  const models = [...(currentProvider.value?.models || [])]
  if (form.model && !models.includes(form.model)) {
    models.push(form.model)
  }
  return models.map((model: string) => ({label: model, value: model}))
})

const providerChanged = computed(() => form.provider !== savedProvider.value)
const apiKeyRequired = computed(() => providerChanged.value || !form.hasApiKey)
const apiKeyPlaceholder = computed(() =>
    apiKeyRequired.value ? '请输入 API 密钥' : '留空则保持当前密钥不变'
)

const modelHint = computed(() =>
    isVision.value
        ? '模型需支持图片输入，识别请求会附带图片与结构化输出要求'
        : '自定义模型需支持 Chat Completions、JSON Object 和流式输出'
)

const keyHint = computed(() =>
    isVision.value
        ? '未单独填写密钥时，会复用同厂商的对话密钥；千问还会回退到环境变量 DASHSCOPE_API_KEY。'
        : '更换密钥只需重新填写并保存。'
)

const capabilityWarning = computed(() => {
  if (!isVision.value || !currentProvider.value) {
    return ''
  }
  return currentProvider.value.visionCapable
      ? ''
      : `${currentProvider.value.providerName} 的预设模型通常不支持图片输入，图片识别可能失败`
})

const applyConfig = (data: AiConfigVO | null) => {
  if (!data) {
    return
  }
  if (data.provider) {
    form.provider = data.provider
    savedProvider.value = data.provider
  }
  form.model = data.model || ''
  form.hasApiKey = Boolean(data.hasApiKey)
  form.apiKeyMasked = data.apiKeyMasked || ''
  form.usingDefault = Boolean(data.usingDefault)
  form.apiKey = ''
}

watch(() => props.config, (value) => applyConfig(value), {immediate: true})

const handleProviderChange = () => {
  form.model = currentProvider.value?.models?.[0] || ''
  form.apiKey = ''
}

const handleSave = () => {
  const model = form.model.trim()
  if (!model) {
    showMessage.warning('请选择或输入模型 ID')
    return
  }
  if (apiKeyRequired.value && !form.apiKey.trim()) {
    showMessage.warning(providerChanged.value ? '切换厂商时必须填写新厂商的 API 密钥' : '请输入 API 密钥')
    return
  }

  const payload: AiConfigUpdateRequest = {provider: form.provider, model}
  if (form.apiKey.trim()) {
    payload.apiKey = form.apiKey.trim()
  }
  emit('save', payload)
}
</script>

<style scoped lang="scss">
.config-card {
  background: var(--glass-bg);
  backdrop-filter: blur(10px);
  border-radius: var(--radius-lg);
  padding: var(--space-6);
  box-shadow: var(--shadow-sm);
  border: 1px solid var(--border-color);
}

.card-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-4);
  margin-bottom: var(--space-5);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--border-color);
}

.card-title-wrapper {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.card-title-icon {
  font-size: 23px;
  color: var(--primary-color);
  flex-shrink: 0;
}

.card-title {
  margin: 0 0 var(--space-1);
  color: var(--text-primary);
  font-size: 18px;
  font-weight: 600;
}

.card-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
}

.default-badge {
  flex-shrink: 0;
  padding: 2px var(--space-3);
  border-radius: var(--radius-full);
  background: var(--primary-10);
  color: var(--primary-dark);
  font-size: 12px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-5);
}

.field-hint,
.key-status {
  margin: var(--space-2) 0 0;
  font-size: 12px;
  line-height: 1.6;
}

.field-hint {
  color: var(--text-tertiary);
}

.key-status-ready {
  color: var(--success-color);
}

.key-status-warning {
  color: var(--warn-color);
}

.security-note {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--primary-10);
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.6;

  & + .security-note {
    margin-top: var(--space-3);
  }

  .iconfont {
    color: var(--primary-color);
  }

  &.is-warning {
    background: var(--warning-light);

    .iconfont {
      color: var(--warn-color);
    }
  }
}

.form-footer {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--space-5);
  padding-top: var(--space-5);
  border-top: 1px solid var(--border-color);
}

@media (max-width: 768px) {
  .config-card {
    padding: var(--space-4);
  }

  .form-grid {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .card-header {
    flex-direction: column;
    gap: var(--space-2);
  }
}
</style>

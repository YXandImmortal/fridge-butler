<template>
  <section class="fridge-error" :class="'fridge-error--' + tone">
    <div class="fridge">
      <!-- 上门（冷冻室）：只放状态显示屏 -->
      <div class="fridge__door fridge__door--top">
        <p class="readout">
          <span class="readout__dot" :class="'readout__dot--' + indicator" aria-hidden="true"></span>
          <span class="readout__code">{{ code }}</span>
          <span class="readout__sep" aria-hidden="true">·</span>
          <span class="readout__status">{{ status }}</span>
          <span v-if="indicator === 'progress'" class="readout__bar" aria-hidden="true"></span>
        </p>
        <span class="fridge__handle fridge__handle--short" aria-hidden="true"></span>
      </div>

      <!-- 下门（冷藏室）：磁吸便签 -->
      <div class="fridge__door fridge__door--bottom">
        <div class="note">
          <span class="note__magnet" aria-hidden="true"></span>
          <h1 class="note__title">{{ title }}</h1>
          <p class="note__text">{{ description }}</p>
          <div class="note__actions">
            <slot name="actions"/>
          </div>
        </div>
        <span class="fridge__handle fridge__handle--long" aria-hidden="true"></span>
      </div>
    </div>

    <p class="fridge-error__brand">智鲜·引擎</p>
  </section>
</template>

<script setup lang="ts">
/**
 * 错误页场景：一台双门冰箱 + 门上的磁吸便签。
 * 错误码是上门显示屏的读数，说明与操作写在便签上，磁铁颜色区分状态。
 */
withDefaults(defineProps<{
  /** 错误码，显示在门上的显示屏里 */
  code: string
  /** 显示屏里的状态词，如 空 / 锁 / 故障 / 除霜 */
  status: string
  /** 便签标题 */
  title: string
  /** 便签正文 */
  description: string
  /** 状态色调：info 蓝 / warn 琥珀 / danger 红 / service 紫 */
  tone?: 'info' | 'warn' | 'danger' | 'service'
  /** 指示灯：steady 常亮 / blink 故障闪烁 / progress 除霜进度条 */
  indicator?: 'steady' | 'blink' | 'progress'
}>(), {
  tone: 'info',
  indicator: 'steady'
})
</script>

<style scoped lang="scss">
.fridge-error {
  --door: var(--color-primary-50);
  --door-edge: var(--color-primary-100);
  --door-handle: var(--color-primary-200);
  --note: var(--paper-bg);
  --note-edge: var(--border-color);
  --readout: #1f2937;
  --readout-text: #b3e5fc;
  --accent: var(--color-primary-400);

  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 20px;
  padding: 40px 16px;
  background: var(--gradient-page);
}

.fridge-error--warn {
  --accent: var(--warn-color);
}

.fridge-error--danger {
  --accent: var(--danger-color);
}

.fridge-error--service {
  --accent: var(--color-purple-400);
}

:global(html.dark .fridge-error) {
  --door: #1e3a5f;
  --door-edge: rgba(100, 181, 246, 0.28);
  --door-handle: rgba(144, 202, 249, 0.5);
  --readout: #0b1220;
}

/* ---------- 冰箱 ---------- */
.fridge {
  width: min(480px, 100%);
  display: grid;
  gap: 2px;
  filter: drop-shadow(0 14px 24px var(--primary-20));
  animation: fridge-rise 0.5s ease-out both;
}

.fridge__door {
  position: relative;
  padding: 20px 64px 20px 24px;
  background: var(--door);
  border: 1px solid var(--door-edge);
}

.fridge__door--top {
  border-radius: 26px 26px 6px 6px;
}

.fridge__door--bottom {
  padding: 30px 64px 32px 24px;
  border-radius: 6px 6px 26px 26px;
}

.fridge__handle {
  position: absolute;
  top: 50%;
  right: 22px;
  width: 10px;
  transform: translateY(-50%);
  border-radius: 999px;
  background: var(--door-handle);
}

.fridge__handle--short {
  height: 34px;
}

.fridge__handle--long {
  height: 64px;
}

/* ---------- 门上的显示屏 ---------- */
.readout {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  padding: 9px 16px;
  overflow: hidden;
  border-radius: 12px;
  background: var(--readout);
  color: var(--readout-text);
  font-family: ui-monospace, 'SF Mono', 'Cascadia Mono', Menlo, Consolas, 'Courier New', monospace;
  font-size: 14px;
  letter-spacing: 0.14em;
  animation: readout-on 0.4s ease-out 0.15s both;
}

.readout__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
}

.readout__dot--blink {
  animation: readout-blink 1.2s ease-in-out infinite;
}

.readout__code {
  font-weight: 700;
}

.readout__sep {
  opacity: 0.5;
}

.readout__bar {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 3px;
  background: rgba(179, 229, 252, 0.18);
}

.readout__bar::after {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 40%;
  background: var(--accent);
  animation: readout-progress 2.4s ease-in-out infinite;
}

/* ---------- 磁吸便签 ---------- */
.note {
  position: relative;
  padding: 36px 26px 26px;
  background: var(--note);
  border: 1px solid var(--note-edge);
  border-radius: 14px;
  box-shadow: var(--shadow-md);
  transform: rotate(-1.4deg);
  transform-origin: 50% 0;
  animation: note-stick 0.55s cubic-bezier(0.2, 0.8, 0.2, 1) 0.12s both;
}

.note__magnet {
  position: absolute;
  top: -15px;
  left: 50%;
  width: 30px;
  height: 30px;
  transform: translateX(-50%);
  border-radius: 50%;
  background: var(--accent);
  box-shadow: inset 0 0 0 5px rgba(255, 255, 255, 0.32), 0 3px 8px rgba(45, 55, 72, 0.22);
}

.note__title {
  margin: 0;
  font-size: clamp(24px, 4.4vw, 28px);
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.01em;
  color: var(--text-primary);
}

.note__text {
  margin: 12px 0 0;
  font-size: 15px;
  line-height: 1.75;
  color: var(--text-secondary);
}

.note__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 24px;
}

.fridge-error__brand {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.2em;
  color: var(--text-tertiary);
}

/* ---------- 动效 ---------- */
@keyframes fridge-rise {
  from {
    opacity: 0;
    transform: translateY(14px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@keyframes note-stick {
  from {
    opacity: 0;
    transform: translateY(-10px) rotate(-5deg);
  }

  to {
    opacity: 1;
    transform: translateY(0) rotate(-1.4deg);
  }
}

@keyframes readout-on {
  from {
    opacity: 0;
  }

  to {
    opacity: 1;
  }
}

@keyframes readout-blink {
  0%,
  100% {
    opacity: 1;
  }

  50% {
    opacity: 0.25;
  }
}

@keyframes readout-progress {
  0% {
    transform: translateX(-100%);
  }

  100% {
    transform: translateX(250%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .fridge,
  .note,
  .readout,
  .readout__dot--blink,
  .readout__bar::after {
    animation: none;
  }
}

/* ---------- 窄屏 ---------- */
@include respond-to(sm) {
  .fridge-error {
    padding: 28px 12px;
  }

  .fridge__door {
    padding: 16px 52px 16px 16px;
  }

  .fridge__door--bottom {
    padding: 26px 52px 26px 16px;
  }

  .fridge__handle {
    right: 16px;
  }

  .note {
    padding: 32px 18px 20px;
  }
}
</style>

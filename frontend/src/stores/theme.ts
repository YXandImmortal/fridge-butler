import {computed, readonly, ref, watch} from 'vue'
import {defineStore} from 'pinia'

export type Theme = 'light' | 'dark'

/**
 * 主题存储 key，必须与 index.html 首屏内联脚本中的 key 保持一致
 */
const THEME_STORAGE_KEY = 'app-theme'

const getSystemTheme = (): Theme => {
    try {
        return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
    } catch {
        return 'light'
    }
}

const safeReadStoredTheme = (): Theme | null => {
    try {
        const stored = localStorage.getItem(THEME_STORAGE_KEY)
        return stored === 'light' || stored === 'dark' ? stored : null
    } catch {
        return null
    }
}

const safeWriteStoredTheme = (value: Theme): void => {
    try {
        localStorage.setItem(THEME_STORAGE_KEY, value)
    } catch {
        // 存储不可用时仅保留内存状态
    }
}

export const useThemeStore = defineStore('theme', () => {
    const theme = ref<Theme>('light')
    const isDark = computed(() => theme.value === 'dark')
    const reducedMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    const darkModeQuery = window.matchMedia('(prefers-color-scheme: dark)')

    let activeTransition: ViewTransition | null = null
    let activeAnimation: Animation | null = null

    // 应用主题到 DOM（使用 Element Plus 官方 dark 类方式）
    const applyTheme = (value: Theme = theme.value) => {
        document.documentElement.classList.toggle('dark', value === 'dark')
    }

    const clearTransitionState = () => {
        document.documentElement.classList.remove('theme-switching')
        activeTransition = null
        activeAnimation = null
    }

    const cleanupTransition = (transition: ViewTransition) => {
        if (transition && activeTransition !== transition) return
        clearTransitionState()
    }

    const cancelActiveTransition = () => {
        if (activeTransition) {
            try {
                activeTransition.skipTransition()
            } catch {
                // 已结束或尚未开始的过渡无需处理
            }
        }
        activeAnimation?.cancel()
        clearTransitionState()
    }

    const getTransitionOrigin = (event?: MouseEvent | Event) => {
        const currentTarget = event?.currentTarget
        if (currentTarget instanceof Element) {
            const rect = currentTarget.getBoundingClientRect()
            if (rect.width > 0 || rect.height > 0) {
                return {
                    x: rect.left + rect.width / 2,
                    y: rect.top + rect.height / 2
                }
            }
        }
        return {
            x: window.innerWidth / 2,
            y: window.innerHeight / 2
        }
    }

    // 从 localStorage 或系统偏好加载主题
    const loadTheme = () => {
        const stored = safeReadStoredTheme()
        theme.value = stored ?? getSystemTheme()
        applyTheme(theme.value)
    }

    // 切换主题（带扩散动画）
    const toggleTheme = (event?: MouseEvent | Event) => {
        // 过渡动画进行中忽略重复点击，避免并发 ViewTransition 与状态竞态
        if (activeTransition) return

        const nextTheme: Theme = theme.value === 'dark' ? 'light' : 'dark'

        // 减少动态效果偏好及不支持 View Transitions API 时直接切换
        if (reducedMotionQuery.matches || typeof document.startViewTransition !== 'function') {
            cancelActiveTransition()
            theme.value = nextTheme
            safeWriteStoredTheme(nextTheme)
            return
        }

        cancelActiveTransition()

        const {x, y} = getTransitionOrigin(event)
        const endRadius = Math.hypot(
            Math.max(x, window.innerWidth - x),
            Math.max(y, window.innerHeight - y)
        )

        const html = document.documentElement
        html.classList.add('theme-switching')

        let transition: ViewTransition
        try {
            transition = document.startViewTransition(() => {
                theme.value = nextTheme
                safeWriteStoredTheme(nextTheme)
            })
        } catch {
            theme.value = nextTheme
            safeWriteStoredTheme(nextTheme)
            clearTransitionState()
            return
        }
        activeTransition = transition

        transition.ready.then(() => {
            if (activeTransition !== transition) return
            activeAnimation = html.animate(
                {
                    clipPath: [
                        `circle(0px at ${x}px ${y}px)`,
                        `circle(${endRadius}px at ${x}px ${y}px)`
                    ]
                },
                {
                    duration: 400,
                    easing: 'cubic-bezier(0.4, 0, 0.2, 1)',
                    pseudoElement: '::view-transition-new(root)'
                }
            )
            return activeAnimation.finished
        }).catch(() => {
            // 动画取消或页面隐藏导致的拒绝无需打断主题切换，仍需清理过渡状态
            cleanupTransition(transition)
        })

        transition.finished.then(
            () => cleanupTransition(transition),
            () => cleanupTransition(transition)
        )
    }

    // 设置指定主题
    const setTheme = (newTheme: Theme) => {
        if ((newTheme !== 'light' && newTheme !== 'dark') || newTheme === theme.value) return
        cancelActiveTransition()
        theme.value = newTheme
        safeWriteStoredTheme(newTheme)
    }

    // 监听主题变化同步 DOM 类（持久化仅在显式用户操作中执行）
    watch(theme, (newTheme) => {
        applyTheme(newTheme)
    })

    // 无显式存储偏好时跟随系统主题变化
    const handleSystemThemeChange = (event: MediaQueryListEvent) => {
        if (safeReadStoredTheme() !== null) return
        theme.value = event.matches ? 'dark' : 'light'
    }
    if (typeof darkModeQuery.addEventListener === 'function') {
        darkModeQuery.addEventListener('change', handleSystemThemeChange)
    } else {
        darkModeQuery.addListener(handleSystemThemeChange)
    }

    // 多标签页主题同步
    const handleStorageChange = (event: StorageEvent) => {
        if (event.key !== THEME_STORAGE_KEY) return
        if (event.newValue === 'light' || event.newValue === 'dark') {
            theme.value = event.newValue
        } else {
            theme.value = getSystemTheme()
        }
    }
    window.addEventListener('storage', handleStorageChange)

    // 初始化
    loadTheme()

    return {
        theme: readonly(theme),
        isDark,
        toggleTheme,
        setTheme,
        loadTheme
    }
})

import {defineStore} from 'pinia'
import {computed, ref} from 'vue'
import type {
    BindEmailRequest,
    LoginRequest,
    LoginVO,
    UserChangePasswordRequest,
    UserUpdateRequest
} from '@/api/generated/models'
import notifyGamificationResult from '@/utils/gamificationNotify'
import {destroyGamificationToastContainer} from '@/utils/gamificationToastContainer'
import {resetLevelUpNotify} from '@/utils/levelUpNotify'
import {
    login as loginApi,
    getUserInfo as getUserInfoApi,
    updateUserAvatar as updateUserAvatarApi,
    updateUserInfo as updateUserInfoApi,
    changePassword as changePasswordApi,
    sendBindEmailCaptcha as sendBindEmailCaptchaApi,
    bindEmail as bindEmailApi,
    completeGuide as completeGuideApi
} from '@/api/user'

export const useUserStore = defineStore('user', () => {
    // 状态变量（对应后端LoginResponse的字段）
    const token = ref('')
    const username = ref('')
    const mobile = ref('')
    const createTime = ref('')
    const roleName = ref('')
    const roleId = ref<string | number>('')
    const userId = ref<string | number>('')
    const rememberMe = ref(false)
    const avatar = ref('')
    const email = ref('')
    const expireTime = ref(0)
    const guideCompleted = ref(false)
    const requirePasswordChange = ref(false)
    const isActivated = ref(true)

    // 计算属性：是否已登录
    const isLoggedIn = computed(() => !!token.value)

    // 辅助函数：同步指定字段到本地存储
    const syncFieldToStorage = (field: string, value: unknown) => {
        let storageInfo: Record<string, unknown> | null = null
        let storageType: 'local' | 'session' | null = null

        const localInfo = localStorage.getItem('userInfo')
        if (localInfo) {
            storageInfo = JSON.parse(localInfo)
            storageType = 'local'
        } else {
            const sessionInfo = sessionStorage.getItem('userInfo')
            if (sessionInfo) {
                storageInfo = JSON.parse(sessionInfo)
                storageType = 'session'
            }
        }

        if (storageInfo) {
            storageInfo[field] = value
            if (storageType === 'local') {
                localStorage.setItem('userInfo', JSON.stringify(storageInfo))
            } else if (storageType === 'session') {
                sessionStorage.setItem('userInfo', JSON.stringify(storageInfo))
            }
        }
    }

    // 初始化：从localStorage加载状态（页面刷新后保留登录状态）
    const initUser = () => {
        const userInfo = localStorage.getItem('userInfo')
        const sessionInfo = sessionStorage.getItem('userInfo')

        let info: any = null;
        if (userInfo) {
            info = JSON.parse(userInfo)
        } else if (sessionInfo) {
            info = JSON.parse(sessionInfo)
        }

        if (info) {
            token.value = info.token
            username.value = info.username
            mobile.value = info.mobile
            createTime.value = info.createTime
            roleName.value = info.roleName
            roleId.value = info.roleId
            userId.value = info.userId
            rememberMe.value = info.rememberMe || false
            avatar.value = info.avatar
            email.value = info.email || ''
            expireTime.value = info.expireTime || 0
            guideCompleted.value = info.guideCompleted || false
            requirePasswordChange.value = !!info.requirePasswordChange
            isActivated.value = info.isActivated !== undefined ? !!info.isActivated : true

            // 检查token是否过期
            if (expireTime.value && Date.now() > expireTime.value) {
                // token已过期，清除存储
                logout()
                return false
            }
            return true
        }
        return false
    }

    // 保存登录数据到状态和本地存储（供 login 和 register 复用）
    const saveLoginData = (data: LoginVO) => {
        const {
            token: resToken,
            username: resName,
            mobile: resMobile,
            createTime: resCreateTime,
            roleName: resRole,
            roleId: resRoleId,
            userId: resId,
            rememberMe: resRememberMe,
            avatar: resAvatar,
            expireTime: resExpireTime,
            guideCompleted: resGuideCompleted,
            requirePasswordChange: resRequirePasswordChange,
            needActivation: resNeedActivation,
            isActivated: resIsActivated
        } = data

        // 更新状态
        token.value = resToken ?? ''
        username.value = resName ?? ''
        mobile.value = resMobile ?? ''
        createTime.value = resCreateTime ?? ''
        roleName.value = resRole ?? ''
        roleId.value = Number(resRoleId) || ''
        userId.value = resId ?? ''
        rememberMe.value = resRememberMe ?? false
        avatar.value = resAvatar ?? ''
        expireTime.value = resExpireTime ?? 0
        guideCompleted.value = !!resGuideCompleted
        requirePasswordChange.value = !!resRequirePasswordChange
        // 优先使用 needActivation 判断，兼容 isActivated
        if (resNeedActivation !== undefined) {
            isActivated.value = !resNeedActivation
        } else if (resIsActivated !== undefined) {
            isActivated.value = !!resIsActivated
        } else {
            isActivated.value = true
        }

        // 构建用户信息对象
        const userInfo = {
            token: resToken,
            username: resName,
            mobile: resMobile,
            createTime: resCreateTime,
            roleName: resRole,
            roleId: resRoleId,
            userId: resId,
            rememberMe: resRememberMe || false,
            avatar: resAvatar,
            email: data.email || '',
            expireTime: resExpireTime || 0,
            guideCompleted: !!resGuideCompleted,
            requirePasswordChange: !!resRequirePasswordChange,
            isActivated: isActivated.value
        }

        // 根据rememberMe决定存储方式
        if (resRememberMe) {
            // 勾选了"记住我"，使用localStorage长期存储
            localStorage.setItem('userInfo', JSON.stringify(userInfo))
            // 清除sessionStorage中的旧数据
            sessionStorage.removeItem('userInfo')
        } else {
            // 未勾选"记住我"，使用sessionStorage会话存储
            sessionStorage.setItem('userInfo', JSON.stringify(userInfo))
            // 清除localStorage中的旧数据
            localStorage.removeItem('userInfo')
        }
    }

    // 登录方法：调用后端/auth/login接口
    const login = async (loginForm: LoginRequest) => {
        const res = await loginApi(loginForm)

        // 只有当code为200时才更新用户状态
        if (res.code === 200 && res.data) {
            saveLoginData(res.data)
        }

        return res
    }


    // 退出登录：清空状态和本地存储
    const logout = () => {
        // 清理当前用户的 tour 场景状态（按用户隔离的 key）
        const currentUserId = userId.value
        if (currentUserId) {
            localStorage.removeItem(`tour_scene_completed_${currentUserId}`)
        }
        // 同时清理旧的全局 key（兼容旧数据）
        localStorage.removeItem('tour_scene_completed')

        token.value = ''
        username.value = ''
        mobile.value = ''
        createTime.value = ''
        roleName.value = ''
        roleId.value = ''
        userId.value = ''
        rememberMe.value = false
        avatar.value = ''
        email.value = ''
        expireTime.value = 0
        guideCompleted.value = false
        isActivated.value = true
        localStorage.removeItem('userInfo')
        sessionStorage.removeItem('userInfo')
        localStorage.removeItem('ai_chat_session_id')
        resetLevelUpNotify()
        destroyGamificationToastContainer()
    }

    // 获取用户信息
    const getUserInfo = async () => {
        try {
            // 先从本地存储获取用户信息
            const userInfo = localStorage.getItem('userInfo') || sessionStorage.getItem('userInfo');
            if (userInfo) {
                const parsedInfo = JSON.parse(userInfo);
                // 检查token是否过期
                if (parsedInfo.expireTime && Date.now() > parsedInfo.expireTime) {
                    // token已过期，清除存储并请求后端
                    logout();
                } else {
                    // 同步本地 guideCompleted 到 store
                    guideCompleted.value = parsedInfo.guideCompleted || false
                    // 返回本地存储的用户信息
                    return parsedInfo;
                }
            }

            // 本地存储没有或token过期，请求后端
            const res = await getUserInfoApi();

            if (res.code === 200 && res.data) {
                // 从后端更新 guideCompleted
                if (typeof res.data.guideCompleted !== 'undefined') {
                    guideCompleted.value = !!res.data.guideCompleted
                    syncFieldToStorage('guideCompleted', guideCompleted.value)
                }
                // 同步邮箱到状态
                if (typeof res.data.email !== 'undefined') {
                    email.value = res.data.email || ''
                }
                return res.data;
            }
            return null;
        } catch (error: any) {
            console.error('获取用户信息失败:', error);
            return null;
        }
    }

    // 更新用户头像
    const updateUserAvatar = async (avatarData: string) => {
        try {
            const res = await updateUserAvatarApi(avatarData);

            if (res.code === 200) {
                avatar.value = avatarData;

                // 检查并更新本地存储
                let storageInfo: any = null;
                let storageType: any = null;

                // 先检查localStorage
                const localInfo = localStorage.getItem('userInfo');
                if (localInfo) {
                    storageInfo = JSON.parse(localInfo);
                    storageType = 'local';
                } else {
                    // 再检查sessionStorage
                    const sessionInfo = sessionStorage.getItem('userInfo');
                    if (sessionInfo) {
                        storageInfo = JSON.parse(sessionInfo);
                        storageType = 'session';
                    }
                }

                // 如果存在存储的用户信息，则更新
                if (storageInfo) {
                    storageInfo.avatar = avatarData;

                    if (storageType === 'local') {
                        localStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    } else if (storageType === 'session') {
                        sessionStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    }
                }
            }
            return res;
        } catch (error: any) {
            console.error('更新用户头像失败:', error);
            throw error;
        }
    }

    // 发送绑定邮箱验证码
    const sendBindEmailCaptcha = async (emailAddr: string) => {
        try {
            return await sendBindEmailCaptchaApi(emailAddr);
        } catch (error: any) {
            console.error('发送绑定邮箱验证码失败:', error);
            throw error;
        }
    }

    // 绑定/修改邮箱
    const updateUserEmail = async (data: BindEmailRequest) => {
        try {
            const res = await bindEmailApi(data);
            if (res.code === 200) {
                email.value = data.email;
                // 同步到本地存储
                let storageInfo: any = null;
                let storageType: any = null;
                const localInfo = localStorage.getItem('userInfo');
                if (localInfo) {
                    storageInfo = JSON.parse(localInfo);
                    storageType = 'local';
                } else {
                    const sessionInfo = sessionStorage.getItem('userInfo');
                    if (sessionInfo) {
                        storageInfo = JSON.parse(sessionInfo);
                        storageType = 'session';
                    }
                }
                if (storageInfo) {
                    storageInfo.email = data.email;
                    if (storageType === 'local') {
                        localStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    } else if (storageType === 'session') {
                        sessionStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    }
                }
            }
            return res;
        } catch (error: any) {
            console.error('绑定邮箱失败:', error);
            throw error;
        }
    }

    // 更新用户信息
    const updateUserInfo = async (userInfo: UserUpdateRequest) => {
        try {
            const res = await updateUserInfoApi({
                username: userInfo.username,
                mobile: userInfo.mobile
            });

            // 后端更新成功后，更新本地存储和状态
            if (res.code === 200) {
                // 更新状态变量
                username.value = userInfo.username;
                mobile.value = userInfo.mobile ?? '';

                // 检查并更新本地存储
                let storageInfo: any = null;
                let storageType: any = null;

                // 先检查localStorage
                const localInfo = localStorage.getItem('userInfo');
                if (localInfo) {
                    storageInfo = JSON.parse(localInfo);
                    storageType = 'local';
                } else {
                    // 再检查sessionStorage
                    const sessionInfo = sessionStorage.getItem('userInfo');
                    if (sessionInfo) {
                        storageInfo = JSON.parse(sessionInfo);
                        storageType = 'session';
                    }
                }

                // 如果存在存储的用户信息，则更新
                if (storageInfo) {
                    storageInfo.username = userInfo.username;
                    storageInfo.mobile = userInfo.mobile ?? '';

                    if (storageType === 'local') {
                        localStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    } else if (storageType === 'session') {
                        sessionStorage.setItem('userInfo', JSON.stringify(storageInfo));
                    }
                }
            }

            return res;
        } catch (error: any) {
            console.error('更新用户信息失败:', error);
            throw error;
        }
    }

    // 修改密码
    const changePassword = async (passwordData: UserChangePasswordRequest) => {
        try {
            return await changePasswordApi(passwordData);
        } catch (error: any) {
            console.error('修改密码失败:', error);
            throw error;
        }
    }

    // 清除强制修改密码标记
    const clearRequirePasswordChange = () => {
        requirePasswordChange.value = false
        syncFieldToStorage('requirePasswordChange', false)
    }

    // 激活账号（验证密钥成功后调用）
    // 后端返回的数据格式与登录一致，直接复用 saveLoginData 完整更新所有字段
    const activateAccount = (data: LoginVO) => {
        saveLoginData(data)
    }

    // 设置激活状态（供拦截器调用）
    const setActivationStatus = (activated: boolean) => {
        isActivated.value = activated
        syncFieldToStorage('isActivated', activated)
    }

    // 标记新手指引完成
    const markGuideCompleted = async () => {
        try {
            const wasAlreadyCompleted = guideCompleted.value
            const res = await completeGuideApi()
            if (res.code === 200) {
                guideCompleted.value = true
                syncFieldToStorage('guideCompleted', true)
                // 完成指引 EXP 与徽章解锁提示
                notifyGamificationResult(res, '完成新手指引')
            }
            return res
        } catch (error: any) {
            console.error('标记引导完成失败:', error)
            throw error
        }
    }

    return {
        token,
        username,
        mobile,
        createTime,
        roleName,
        roleId,
        userId,
        rememberMe,
        avatar,
        email,
        expireTime,
        guideCompleted,
        initUser,
        login,
        logout,
        getUserInfo,
        updateUserInfo,
        changePassword,
        updateUserAvatar,
        sendBindEmailCaptcha,
        updateUserEmail,
        isLoggedIn,
        markGuideCompleted,
        saveLoginData,
        requirePasswordChange,
        clearRequirePasswordChange,
        isActivated,
        activateAccount,
        setActivationStatus
    }
})

package com.yx.fridgebutler.exception;

import com.yx.fridgebutler.enums.ResultCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BusinessException 新增采购参数校验工厂测试。
 */
class BusinessExceptionFactoryTest {

    @Test
    void purchaseValidationFactoriesUseExpectedCodesAndMessages() {
        assertException(BusinessException.purchaseRecommendModeUnsupported("weekly"),
                ResultCode.PURCHASE_RECOMMEND_MODE_UNSUPPORTED, "不支持的推荐模式：weekly");
        assertException(BusinessException.purchaseScenePeopleInvalid(),
                ResultCode.PURCHASE_SCENE_PEOPLE_INVALID, "特殊场景模式下 estimatedPeople 必须大于 0");
        assertException(BusinessException.purchaseSceneDescRequired(),
                ResultCode.PURCHASE_SCENE_DESC_REQUIRED, "场景描述不能为空");
        assertException(BusinessException.purchaseSettleActualNumInvalid(),
                ResultCode.PURCHASE_SETTLE_ACTUAL_NUM_INVALID, "非跳过项的实际数量必须大于0");
        assertException(BusinessException.purchaseSettleItemNameRequired(),
                ResultCode.PURCHASE_SETTLE_ITEM_NAME_REQUIRED, "物品名称不能为空");
        assertException(BusinessException.purchaseSettleNewItemCannotSkip(),
                ResultCode.PURCHASE_SETTLE_NEW_ITEM_CANNOT_SKIP, "新增物品不能跳过");
        assertException(BusinessException.purchaseSettleNewItemNameRequired(),
                ResultCode.PURCHASE_SETTLE_NEW_ITEM_NAME_REQUIRED, "新增物品名称不能为空");
        assertException(BusinessException.purchaseSettleNewItemCategoryRequired(),
                ResultCode.PURCHASE_SETTLE_NEW_ITEM_CATEGORY_REQUIRED, "新增物品分类不能为空");
        assertException(BusinessException.purchaseSettleNewItemUnitRequired(),
                ResultCode.PURCHASE_SETTLE_NEW_ITEM_UNIT_REQUIRED, "新增物品单位不能为空");
        assertException(BusinessException.purchaseSettleNewItemActualNumInvalid(),
                ResultCode.PURCHASE_SETTLE_NEW_ITEM_ACTUAL_NUM_INVALID, "新增物品实际数量必须大于0");
    }

    @Test
    void activationKeyDestroyedFactoryUsesDedicatedResultCode() {
        assertException(BusinessException.activationKeyDestroyed(),
                ResultCode.ACTIVATION_KEY_DESTROYED, "激活密钥已销毁");
    }

    @Test
    void wechatAndRegisterClosedFactoriesUseExpectedCodesAndMessages() {
        assertException(BusinessException.wechatDisabled(),
                ResultCode.WECHAT_DISABLED, 503, HttpStatus.SERVICE_UNAVAILABLE, "微信登录未启用");
        assertException(BusinessException.wechatConfigError(),
                ResultCode.WECHAT_CONFIG_ERROR, 503, HttpStatus.SERVICE_UNAVAILABLE, "微信登录配置不完整");
        assertException(BusinessException.wechatLoginFailed(),
                ResultCode.WECHAT_LOGIN_FAILED, 401, HttpStatus.UNAUTHORIZED, "微信登录失败，请重试");
        assertException(BusinessException.wechatBindTicketInvalid(),
                ResultCode.WECHAT_BIND_TICKET_INVALID, 400, HttpStatus.BAD_REQUEST, "绑定票据无效或已过期");
        assertException(BusinessException.wechatPhoneFailed(),
                ResultCode.WECHAT_PHONE_FAILED, 400, HttpStatus.BAD_REQUEST, "微信手机号获取失败，请重试");
        assertException(BusinessException.wechatPhoneUnsupported(),
                ResultCode.WECHAT_PHONE_UNSUPPORTED, 400, HttpStatus.BAD_REQUEST, "暂仅支持中国大陆手机号");
        assertException(BusinessException.wechatPhoneBoundOther(),
                ResultCode.WECHAT_PHONE_BOUND_OTHER, 409, HttpStatus.CONFLICT, "该手机号已绑定其他微信账号");
        assertException(BusinessException.wechatPhoneUnmergeable(),
                ResultCode.WECHAT_PHONE_UNMERGEABLE, 403, HttpStatus.FORBIDDEN, "该手机号对应的账号不支持微信登录");
        assertException(BusinessException.wechatEmailAccountUnavailable(),
                ResultCode.WECHAT_EMAIL_ACCOUNT_UNAVAILABLE, 400, HttpStatus.BAD_REQUEST, "该邮箱未注册或账号不可用");
        assertException(BusinessException.wechatEmailBoundOther(),
                ResultCode.WECHAT_EMAIL_BOUND_OTHER, 409, HttpStatus.CONFLICT, "该邮箱已绑定其他微信账号");
        assertException(BusinessException.wechatEmailUnmergeable(),
                ResultCode.WECHAT_EMAIL_UNMERGEABLE, 403, HttpStatus.FORBIDDEN, "该邮箱对应的账号不支持微信登录");
        assertException(BusinessException.wechatRateLimited(),
                ResultCode.WECHAT_RATE_LIMITED, 429, HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
        assertException(BusinessException.registerClosed(),
                ResultCode.REGISTER_CLOSED, 403, HttpStatus.FORBIDDEN, "注册暂未开放");
    }

    private void assertException(BusinessException exception, ResultCode resultCode, String expectedMessage) {
        assertException(exception, resultCode, 400, HttpStatus.BAD_REQUEST, expectedMessage);
    }

    private void assertException(BusinessException exception, ResultCode resultCode,
                                 int expectedCode, HttpStatus expectedStatus, String expectedMessage) {
        assertThat(exception.getCode()).isEqualTo(resultCode.getCode()).isEqualTo(expectedCode);
        assertThat(exception.getHttpStatus()).isEqualTo(resultCode.getHttpStatus()).isEqualTo(expectedStatus);
        assertThat(exception).hasMessage(expectedMessage);
    }
}

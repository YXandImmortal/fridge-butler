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

    private void assertException(BusinessException exception, ResultCode resultCode, String expectedMessage) {
        assertThat(exception.getCode()).isEqualTo(resultCode.getCode()).isEqualTo(400);
        assertThat(exception.getHttpStatus()).isEqualTo(resultCode.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exception).hasMessage(expectedMessage);
    }
}

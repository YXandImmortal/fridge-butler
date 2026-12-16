package com.yx.fridgebutler.dto.notification;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 消息通知列表查询请求 DTO。
 */
@Data
public class NotificationListQueryRequest {

    /** 消息类型筛选（可选） */
    private String type;

    /** 消息状态筛选（可选），0=未读，1=已读 */
    private Integer status;

    /** 页码，从 1 开始，默认 1 */
    @NotNull(message = "页码不能为空")
    @Min(value = 1, message = "页码不能小于1")
    private Integer page = 1;

    /** 每页条数，默认 20，最大 100 */
    @NotNull(message = "每页数量不能为空")
    @Min(value = 1, message = "每页数量不能小于1")
    @Max(value = 100, message = "每页数量不能超过100")
    private Integer size = 20;
}

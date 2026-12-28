package com.yx.fridgebutler.vo.item;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 物品图片识别响应 VO。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ItemImageRecognitionVO {

    /**
     * 是否识别出可入库的物品。
     */
    private boolean valid;

    /**
     * 给前端的提示信息。
     */
    private String message;

    /**
     * 识别出的物品列表，需要用户核对后再入库。
     */
    private List<ItemImageRecognitionItemVO> items;

}

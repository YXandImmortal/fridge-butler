package com.yx.fridgebutler.service;

import com.yx.fridgebutler.vo.item.ItemImageRecognitionVO;
import com.yx.fridgebutler.vo.item.ItemRecommendationVO;

/**
 * 物品智能推荐服务。
 * <p>基于 AI 能力，根据用户输入的物品名称推荐分类、单位、存储位置、存放日期等字段。</p>
 */
public interface ItemIntelligenceService {

    /**
     * 根据物品名称推荐相关字段。
     *
     * @param itemName 物品名称
     * @param fridgeId 冰箱 ID，可为 null
     * @return 推荐结果
     */
    ItemRecommendationVO recommend(String itemName, Long fridgeId);

    /**
     * 识别图片中的物品。
     * <p>图片由客户端压缩后以 base64 传入，服务端不落盘；识别结果需要用户核对后再入库。</p>
     *
     * @param imageBase64   图片 base64 数据，可带 data URI 前缀
     * @param imageMimeType 图片 MIME 类型，可为 null
     * @param fridgeId      冰箱 ID，可为 null
     * @return 识别结果；识别失败或未识别到物品时 valid 为 false 并携带提示信息
     */
    ItemImageRecognitionVO recognizeImage(String imageBase64, String imageMimeType, Long fridgeId);

}

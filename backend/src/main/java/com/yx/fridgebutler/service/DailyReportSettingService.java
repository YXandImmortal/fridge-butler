package com.yx.fridgebutler.service;

import com.yx.fridgebutler.dto.report.DailyReportSettingUpdateRequest;
import com.yx.fridgebutler.entity.BizDailyReportSetting;
import com.yx.fridgebutler.vo.report.DailyReportSettingVO;

/**
 * 每日冰箱报告设置服务接口。
 * <p>默认开启：没有设置记录时视为开启，避免给存量用户批量补数据。</p>
 */
public interface DailyReportSettingService {

    /**
     * 获取用户设置，不存在时按默认开启创建。
     *
     * @param userId 用户ID
     * @return 设置记录
     */
    BizDailyReportSetting getOrCreateSetting(Long userId);

    /**
     * 判断用户是否开启每日报告推送。
     *
     * @param userId 用户ID
     * @return 开启返回 true，无记录时同样返回 true
     */
    boolean isEnabled(Long userId);

    /**
     * 获取用户设置视图对象。
     *
     * @param userId 用户ID
     * @return 设置视图
     */
    DailyReportSettingVO getSettingVO(Long userId);

    /**
     * 更新用户设置。
     *
     * @param userId  用户ID
     * @param request 设置更新请求
     */
    void updateSetting(Long userId, DailyReportSettingUpdateRequest request);

    /**
     * 关闭用户每日报告推送（退订链接或连续失败自动关闭）。
     *
     * @param userId 用户ID
     */
    void disable(Long userId);
}

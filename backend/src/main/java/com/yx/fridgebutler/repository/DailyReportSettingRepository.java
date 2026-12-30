package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.BizDailyReportSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 每日冰箱报告设置数据访问层。
 */
@Repository
public interface DailyReportSettingRepository extends JpaRepository<BizDailyReportSetting, Long> {

    /**
     * 根据用户ID查询每日报告设置记录。
     *
     * @param userId 用户ID
     * @return 设置记录，不存在时为空
     */
    Optional<BizDailyReportSetting> findByUser_Id(Long userId);
}

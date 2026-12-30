package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.report.DailyReportSettingUpdateRequest;
import com.yx.fridgebutler.entity.BizDailyReportSetting;
import com.yx.fridgebutler.repository.DailyReportSettingRepository;
import com.yx.fridgebutler.service.DailyReportSettingService;
import com.yx.fridgebutler.vo.report.DailyReportSettingVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 每日冰箱报告设置服务实现类。
 */
@Slf4j
@Service
public class DailyReportSettingServiceImpl implements DailyReportSettingService {

    @Autowired
    private DailyReportSettingRepository settingRepository;

    /**
     * {@inheritDoc}
     */
    @Override
    public BizDailyReportSetting getOrCreateSetting(Long userId) {
        return settingRepository.findByUser_Id(userId).orElseGet(() -> {
            BizDailyReportSetting setting = new BizDailyReportSetting();
            setting.setUserId(userId);
            setting.setEnabled((byte) 1);
            setting.setCreateTime(Instant.now());
            setting.setUpdateTime(Instant.now());
            return settingRepository.save(setting);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isEnabled(Long userId) {
        return settingRepository.findByUser_Id(userId)
                .map(setting -> setting.getEnabled() == null || setting.getEnabled() == 1)
                .orElse(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public DailyReportSettingVO getSettingVO(Long userId) {
        BizDailyReportSetting setting = getOrCreateSetting(userId);
        return DailyReportSettingVO.builder()
                .enabled(setting.getEnabled() == null || setting.getEnabled() == 1)
                .build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void updateSetting(Long userId, DailyReportSettingUpdateRequest request) {
        BizDailyReportSetting setting = getOrCreateSetting(userId);
        setting.setEnabled(Boolean.TRUE.equals(request.getEnabled()) ? (byte) 1 : (byte) 0);
        setting.setUpdateTime(Instant.now());
        settingRepository.save(setting);
        log.info("用户{}每日冰箱报告设置更新成功，开启：{}", userId, request.getEnabled());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void disable(Long userId) {
        BizDailyReportSetting setting = getOrCreateSetting(userId);
        if (setting.getEnabled() != null && setting.getEnabled() == 0) {
            return;
        }
        setting.setEnabled((byte) 0);
        setting.setUpdateTime(Instant.now());
        settingRepository.save(setting);
        log.info("用户{}每日冰箱报告已关闭", userId);
    }
}

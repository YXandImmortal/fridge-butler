package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.report.DailyReportSettingUpdateRequest;
import com.yx.fridgebutler.dto.report.DailyReportUnsubscribeRequest;
import com.yx.fridgebutler.security.DailyReportUnsubscribeTokenProvider;
import com.yx.fridgebutler.service.DailyReportSettingService;
import com.yx.fridgebutler.util.UserContextUtil;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.report.DailyReportSettingVO;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * 每日冰箱报告控制器。
 * <p>设置查询与更新需要登录；退订接口凭邮件内的签名 token 匿名访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/report")
public class DailyReportController {

    @Autowired
    private DailyReportSettingService dailyReportSettingService;

    @Autowired
    private DailyReportUnsubscribeTokenProvider tokenProvider;

    /**
     * 查询当前用户的每日冰箱报告设置。
     *
     * @return 设置视图
     */
    @GetMapping("/setting")
    public Result<DailyReportSettingVO> getSetting() {
        Long userId = UserContextUtil.getCurrentUserId();
        DailyReportSettingVO result = dailyReportSettingService.getSettingVO(userId);
        return Result.success(result);
    }

    /**
     * 更新当前用户的每日冰箱报告设置。
     *
     * @param request 设置更新请求
     * @return 操作结果
     */
    @PutMapping("/setting")
    public Result<Void> updateSetting(@Valid @RequestBody DailyReportSettingUpdateRequest request) {
        Long userId = UserContextUtil.getCurrentUserId();
        dailyReportSettingService.updateSetting(userId, request);
        log.info("更新每日冰箱报告设置成功，用户ID：{}，开启：{}", userId, request.getEnabled());
        return Result.success(null);
    }

    /**
     * 通过邮件内的退订链接关闭每日冰箱报告。
     * <p>匿名接口，仅凭签名 token 生效；token 无效或过期时返回统一提示，不泄露用户是否存在。</p>
     *
     * @param request 退订请求
     * @return 操作结果
     */
    @PostMapping("/unsubscribe")
    public Result<Void> unsubscribe(@Valid @RequestBody DailyReportUnsubscribeRequest request) {
        Optional<Long> userId = tokenProvider.parseUserId(request.getToken());
        if (userId.isEmpty()) {
            return Result.error("链接无效或已过期");
        }
        dailyReportSettingService.disable(userId.get());
        log.info("用户通过邮件链接退订每日冰箱报告，用户ID：{}", userId.get());
        return Result.success(null);
    }
}

package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.service.DailyTipService;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.dailytip.DailyTipVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 每日小贴士控制器。
 * <p>提供今日小贴士查询接口，无需登录即可访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/daily-tip")
@Tag(name = "daily-tip", description = "每日小贴士")
public class DailyTipController {

    /** 每日小贴士服务 */
    @Autowired
    private DailyTipService dailyTipService;

    /**
     * 获取今日小贴士。
     * <p>如果数据库中不存在，则实时调用 AI 生成并保存。</p>
     *
     * @return 今日小贴士
     */
    @GetMapping("/today")
    public Result<DailyTipVO> getTodayTip() {
        DailyTipVO tip = dailyTipService.getTodayTip();
        log.info("获取今日小贴士成功，type={}，title={}", tip.getType(), tip.getTitle());
        return Result.success(tip);
    }

}

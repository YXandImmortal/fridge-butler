package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.util.CaptchaManager;
import com.yx.fridgebutler.util.ThemedSpecCaptcha;
import jakarta.servlet.http.HttpServletResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 验证码控制器
 * <p>
 * 处理验证码图片生成请求，支持无session方式的验证码管理；验证码校验由登录、注册、
 * 修改密码等业务接口内部完成。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/captcha")
@Tag(name = "captcha", description = "图形验证码")
public class CaptchaController {

    /** 验证码管理器 */
    @Autowired
    private CaptchaManager captchaManager;

    /**
     * 生成验证码图片
     * <p>
     * 生成一个4位数字验证码图片，并通过响应头返回验证码ID供后续校验使用。
     * </p>
     *
     * @param response HTTP响应对象，用于输出验证码图片
     * @throws IOException 当输出验证码图片流时发生IO异常
     */
    @Hidden
    @GetMapping("/generate")
    public void generateCaptcha(
            @RequestParam(defaultValue = "light") String theme,
            HttpServletResponse response) throws IOException {
        // 创建数字验证码，4位字符
        ThemedSpecCaptcha captcha = new ThemedSpecCaptcha(130, 42, 4);

        // 根据主题设置背景色
        if ("dark".equals(theme)) {
            captcha.setBackground(ThemedSpecCaptcha.BG_DARK);
        } else {
            captcha.setBackground(ThemedSpecCaptcha.BG_LIGHT);
        }

        // 生成验证码
        String code = captcha.text();

        // 使用无session方式存储验证码
        String captchaId = captchaManager.generateCaptcha(code);

        // 设置响应头
        response.setContentType("image/png");
        response.setHeader("Pragma", "No-cache");
        response.setHeader("Cache-Control", "no-cache");
        response.setDateHeader("Expires", 0);
        // 将captchaId返回给前端（通过响应头）
        response.setHeader("X-Captcha-Id", captchaId);

        // 输出验证码图片
        captcha.out(response.getOutputStream());

        log.info("验证码生成成功，验证码ID：{}，主题：{}", captchaId, theme);
    }
}

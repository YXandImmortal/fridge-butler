package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.dto.user.BindEmailRequest;
import com.yx.fridgebutler.vo.user.BindEmailResultVO;
import com.yx.fridgebutler.vo.user.UserEmailCaptchaResultVO;
import com.yx.fridgebutler.dto.user.UserChangePasswordRequest;
import com.yx.fridgebutler.dto.user.UserEmailCaptchaRequest;
import com.yx.fridgebutler.dto.user.UserInitPasswordRequest;
import com.yx.fridgebutler.dto.user.UserUpdateAvatarRequest;
import com.yx.fridgebutler.dto.user.UserUpdateRequest;
import com.yx.fridgebutler.vo.gamification.ExpActionResultVO;
import com.yx.fridgebutler.vo.user.UserInfoVO;
import com.yx.fridgebutler.service.UserService;
import com.yx.fridgebutler.vo.Result;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 用户控制器
 * <p>
 * 处理用户信息查询、更新、密码修改、头像更新等操作。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/user")
@Tag(name = "user", description = "用户资料与账号设置")
public class UserController {

    /** 用户服务 */
    @Autowired
    private UserService userService;

    /**
     * 获取当前登录用户信息
     *
     * @return 包含用户详细信息的响应结果
     */
    @GetMapping("/info")
    public Result<UserInfoVO> getUserInfo() {
        UserInfoVO result = userService.getUserInfo();
        log.info("查询用户信息成功，用户名：{}", result.getUsername());
        return Result.success(result);
    }

    /**
     * 更新当前登录用户信息
     *
     * @param request 用户信息更新请求参数，包含用户名、手机号等可修改字段
     * @return 更新成功的响应结果
     */
    @PatchMapping("/update-info")
    public Result<Void> updateUser(@Valid @RequestBody UserUpdateRequest request) {
        userService.updateUser(request);
        log.info("更新用户信息成功，用户名：{}", request.getUsername());
        return Result.success(null);
    }

    /**
     * 修改当前登录用户密码
     *
     * @param request 密码修改请求参数，包含原密码和新密码
     * @return 密码修改成功的响应结果
     */
    @PatchMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody UserChangePasswordRequest request) {
        userService.changePassword(request);
        log.info("修改密码成功");
        return Result.success(null);
    }

    /**
     * 更新当前登录用户头像
     *
     * @param request 头像更新请求参数，包含头像图片的URL或标识
     * @return 头像更新成功的响应结果
     */
    @PatchMapping("/update-avatar")
    public Result<Void> updateAvatar(@Valid @RequestBody UserUpdateAvatarRequest request) {
        userService.updateAvatar(request);
        log.info("更新头像成功，头像ID：{}", request.getAvatar());
        return Result.success(null);
    }

    /**
     * 标记当前登录用户的新手指引已完成
     *
     * @return 标记成功的响应结果，包含EXP信息
     */
    @PatchMapping("/guide-complete")
    public Result<ExpActionResultVO> completeGuide() {
        ExpActionResultVO result = userService.completeGuide();
        log.info("新手指引标记完成，EXP：{}", result.getExpGained());
        return Result.success(result);
    }

    /**
     * 首次登录初始化密码（无需原密码和验证码）
     * <p>仅允许 password_updated_at 为 null 的用户调用，用于首次登录或管理员重置密码后的强制改密。</p>
     *
     * @param request 初始化密码请求参数
     * @return 密码设置成功的响应结果
     */
    @PostMapping("/init-password")
    public Result<Void> initPassword(@Valid @RequestBody UserInitPasswordRequest request) {
        userService.initPassword(request);
        log.info("首次登录密码初始化成功");
        return Result.success(null);
    }

    /**
     * 发送绑定/修改邮箱验证码
     * <p>向目标邮箱发送 6 位数字验证码，用于登录后绑定或修改邮箱。</p>
     *
     * @param request 绑定邮箱验证码请求参数，包含目标邮箱
     * @return 发送成功返回提示信息，willMerge 提示绑定时是否合并账号数据
     */
    @PostMapping("/email/captcha")
    public Result<UserEmailCaptchaResultVO> sendBindEmailCaptcha(@Valid @RequestBody UserEmailCaptchaRequest request) {
        log.info("发送绑定邮箱验证码请求，邮箱：{}", request.getEmail());
        UserEmailCaptchaResultVO result = userService.sendBindEmailCaptcha(request);
        return Result.success("验证码已发送，请查收邮件", result);
    }

    /**
     * 绑定或修改当前登录用户邮箱
     * <p>校验验证码及邮箱是否被其他用户占用，验证通过后更新邮箱；
     * 微信账号绑定已属于其他账号的邮箱时，在确认后把当前账号数据合并到该账号。</p>
     *
     * @param request 绑定邮箱请求参数，包含邮箱和验证码
     * @return 绑定成功返回提示信息，包含EXP信息；发生合并时携带目标账号登录信息
     */
    @PostMapping("/email")
    public Result<BindEmailResultVO> bindEmail(@Valid @RequestBody BindEmailRequest request) {
        log.info("绑定邮箱请求，邮箱：{}", request.getEmail());
        BindEmailResultVO result = userService.bindEmail(request);
        log.info("绑定邮箱成功，邮箱：{}，合并账号：{}，EXP：{}",
                request.getEmail(), result.isMerged(), result.getExpGained());
        return Result.success(result.isMerged() ? "账号数据已合并" : "邮箱绑定成功", result);
    }

    /**
     * 检查当前登录用户是否已绑定合法邮箱。
     * <p>用于前端判断是否可以展示“发送到邮箱”等功能入口。</p>
     *
     * @return true 表示已绑定且格式合法，false 表示未绑定或格式不合法
     */
    @GetMapping("/email/bound")
    public Result<Boolean> isEmailBound() {
        boolean bound = userService.hasBoundValidEmail();
        log.info("查询用户邮箱绑定状态，结果：{}", bound);
        return Result.success(bound);
    }
}

package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.entity.SysUserWechat;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.repository.SysUserWechatRepository;
import com.yx.fridgebutler.service.UserAccountProvisioningService;
import com.yx.fridgebutler.service.WechatAccountBindingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * 微信账号绑定与合并服务实现。
 */
@Slf4j
@Service
public class WechatAccountBindingServiceImpl implements WechatAccountBindingService {

    /** 普通用户角色编码 */
    private static final String NORMAL_USER_ROLE_CODE = "USER";

    @Autowired
    private SysUserRepository userRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private SysUserWechatRepository wechatRepository;

    @Autowired
    private UserAccountProvisioningService provisioningService;

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public Optional<BoundAccount> findBoundAccount(String appId, String openid) {
        Optional<SysUserWechat> bindingOpt = wechatRepository.findByAppIdAndOpenid(appId, openid);
        if (bindingOpt.isEmpty()) {
            return Optional.empty();
        }
        SysUserWechat binding = bindingOpt.get();
        SysUser user = loadUser(binding.getUserId());
        validateActiveUser(user);
        SysRole role = loadRole(user);
        ensureNormalRole(role);

        Instant now = Instant.now();
        binding.setLastLoginTime(now);
        binding.setUpdateTime(now);
        wechatRepository.save(binding);
        return Optional.of(new BoundAccount(user, role));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public BoundAccount bindOrCreate(String appId, String openid, String unionid, String mobile) {
        try {
            Optional<SysUserWechat> existingBinding = wechatRepository.findByAppIdAndOpenid(appId, openid);
            if (existingBinding.isPresent()) {
                SysUserWechat binding = existingBinding.get();
                SysUser user = loadUser(binding.getUserId());
                validateActiveUser(user);
                SysRole role = loadRole(user);
                ensureNormalRole(role);
                updateBindingForLogin(binding, unionid);
                return new BoundAccount(user, role);
            }

            Optional<SysUser> existingUserOpt = userRepository.findByMobile(mobile);
            if (existingUserOpt.isPresent()) {
                SysUser user = existingUserOpt.get();
                validateActiveUser(user);
                SysRole role = loadRole(user);
                ensureNormalRole(role);
                if (wechatRepository.existsByAppIdAndUserId(appId, user.getId())) {
                    log.warn("微信手机号绑定失败，该用户在当前小程序下已绑定其他微信账号，用户ID：{}", user.getId());
                    throw BusinessException.wechatPhoneBoundOther();
                }
                SysUserWechat binding = buildBinding(user, appId, openid, unionid);
                wechatRepository.save(binding);
                log.info("微信手机号合并已有账号成功，用户ID：{}，手机号：{}", user.getId(), maskMobile(mobile));
                return new BoundAccount(user, role);
            }

            UserAccountProvisioningService.ProvisionedUser provisioned = provisioningService.createWechatUser(mobile);
            SysUser newUser = provisioned.user();
            if (wechatRepository.existsByAppIdAndUserId(appId, newUser.getId())) {
                log.warn("微信自动注册绑定失败，新用户已存在绑定关系，用户ID：{}", newUser.getId());
                throw BusinessException.wechatPhoneBoundOther();
            }
            SysUserWechat binding = buildBinding(newUser, appId, openid, unionid);
            wechatRepository.save(binding);
            log.info("微信手机号自动注册并绑定成功，用户ID：{}，手机号：{}", newUser.getId(), maskMobile(mobile));
            return new BoundAccount(newUser, provisioned.role());
        } catch (DataIntegrityViolationException e) {
            log.warn("微信账号绑定发生唯一约束冲突，按手机号已绑定其他微信账号处理");
            throw BusinessException.wechatPhoneBoundOther();
        }
    }

    private void updateBindingForLogin(SysUserWechat binding, String unionid) {
        if (unionid != null && !unionid.isBlank()) {
            binding.setUnionid(unionid);
        }
        Instant now = Instant.now();
        binding.setLastLoginTime(now);
        binding.setUpdateTime(now);
        wechatRepository.save(binding);
    }

    private SysUserWechat buildBinding(SysUser user, String appId, String openid, String unionid) {
        Instant now = Instant.now();
        return SysUserWechat.builder()
                .user(user)
                .appId(appId)
                .openid(openid)
                .unionid(unionid == null || unionid.isBlank() ? null : unionid)
                .createTime(now)
                .updateTime(now)
                .lastLoginTime(now)
                .build();
    }

    private SysUser loadUser(Long userId) {
        if (userId == null) {
            log.warn("微信绑定关系缺少用户ID");
            throw BusinessException.userNotFound();
        }
        return userRepository.findById(userId).orElseThrow(() -> {
            log.warn("微信绑定关系对应用户不存在，用户ID：{}", userId);
            return BusinessException.userNotFound();
        });
    }

    private void validateActiveUser(SysUser user) {
        if (Boolean.TRUE.equals(user.getIsDeleted())) {
            log.warn("微信登录失败，账号已被禁用，用户ID：{}", user.getId());
            throw BusinessException.loginForbidden();
        }
    }

    private SysRole loadRole(SysUser user) {
        if (user.getRoleId() == null) {
            log.warn("微信登录失败，用户缺少角色，用户ID：{}", user.getId());
            throw BusinessException.loginRoleNotFound();
        }
        return roleRepository.findById(user.getRoleId()).orElseThrow(() -> {
            log.warn("微信登录失败，角色不存在，用户ID：{}，角色ID：{}", user.getId(), user.getRoleId());
            return BusinessException.loginRoleNotFound();
        });
    }

    private void ensureNormalRole(SysRole role) {
        if (!NORMAL_USER_ROLE_CODE.equals(role.getRoleCode())) {
            log.warn("微信登录失败，仅支持普通用户角色，角色ID：{}", role.getId());
            throw BusinessException.wechatPhoneUnmergeable();
        }
    }

    private static String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 7) {
            return "****";
        }
        return mobile.substring(0, 3) + "****" + mobile.substring(mobile.length() - 4);
    }
}

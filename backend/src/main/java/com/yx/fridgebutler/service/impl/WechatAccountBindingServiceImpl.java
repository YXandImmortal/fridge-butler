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
    public BoundAccount bindByEmail(String appId, String openid, String unionid, String email) {
        try {
            Optional<SysUserWechat> existingBinding = wechatRepository.findByAppIdAndOpenid(appId, openid);
            if (existingBinding.isPresent()) {
                return loadExistingAccount(existingBinding.get(), unionid);
            }

            SysUser user = userRepository.findByEmail(email)
                    .filter(candidate -> !Boolean.TRUE.equals(candidate.getIsDeleted()))
                    .orElseThrow(() -> {
                        log.warn("微信邮箱绑定失败，邮箱未注册或账号不可用，邮箱：{}", maskEmail(email));
                        return BusinessException.wechatEmailAccountUnavailable();
                    });
            SysRole role = loadRole(user);
            ensureNormalRole(role);
            if (wechatRepository.existsByAppIdAndUserId(appId, user.getId())) {
                log.warn("微信邮箱绑定失败，该账号在当前小程序下已绑定其他微信，用户ID：{}", user.getId());
                throw BusinessException.wechatEmailBoundOther();
            }

            SysUserWechat binding = buildBinding(user, appId, openid, unionid);
            wechatRepository.save(binding);
            log.info("微信邮箱绑定已有账号成功，用户ID：{}，邮箱：{}", user.getId(), maskEmail(email));
            return new BoundAccount(user, role);
        } catch (DataIntegrityViolationException e) {
            log.warn("微信邮箱绑定发生唯一约束冲突，按邮箱已绑定其他微信账号处理");
            throw BusinessException.wechatEmailBoundOther();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public BoundAccount registerWithUsername(String appId, String openid, String unionid, String username) {
        try {
            Optional<SysUserWechat> existingBinding = wechatRepository.findByAppIdAndOpenid(appId, openid);
            if (existingBinding.isPresent()) {
                return loadExistingAccount(existingBinding.get(), unionid);
            }

            if (userRepository.existsByUsername(username)) {
                log.warn("微信注册失败，用户名已存在：{}", username);
                throw BusinessException.registerUserExist();
            }

            UserAccountProvisioningService.ProvisionedUser provisioned = provisioningService.createWechatUser(username);
            SysUser newUser = provisioned.user();
            SysUserWechat binding = buildBinding(newUser, appId, openid, unionid);
            wechatRepository.save(binding);
            log.info("微信新账号注册并绑定成功，用户ID：{}，用户名：{}", newUser.getId(), newUser.getUsername());
            return new BoundAccount(newUser, provisioned.role());
        } catch (DataIntegrityViolationException e) {
            log.warn("微信注册发生唯一约束冲突");
            throw BusinessException.registerUserExist();
        }
    }

    private BoundAccount loadExistingAccount(SysUserWechat binding, String unionid) {
        SysUser user = loadUser(binding.getUserId());
        validateActiveUser(user);
        SysRole role = loadRole(user);
        ensureNormalRole(role);
        updateBindingForLogin(binding, unionid);
        return new BoundAccount(user, role);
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
            throw BusinessException.wechatEmailUnmergeable();
        }
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "****";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "****";
        }
        String local = email.substring(0, at);
        String maskedLocal = local.length() <= 2 ? local.charAt(0) + "***" : local.substring(0, 2) + "***";
        return maskedLocal + email.substring(at);
    }
}

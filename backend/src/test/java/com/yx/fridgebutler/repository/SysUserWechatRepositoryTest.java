package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.entity.SysUserWechat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:fridge_butler_wechat_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class SysUserWechatRepositoryTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-18T02:00:00Z");

    @Autowired
    private SysUserWechatRepository wechatRepository;

    @Autowired
    private SysRoleRepository roleRepository;

    @Autowired
    private SysUserRepository userRepository;

    private SysRole role;

    @BeforeEach
    void setUp() {
        role = new SysRole();
        role.setRoleName("普通用户");
        role.setRoleCode("USER");
        role.setIsDeleted(false);
        role = roleRepository.save(role);
    }

    @Test
    void shouldFindBindingByOpenidAndUserIdAndFindUserByMobile() {
        SysUser user = createUser("wechat-user", "13900000001", role);
        user = userRepository.save(user);
        SysUserWechat binding = buildBinding(user, "wx-app", "openid-a", "unionid-a");
        wechatRepository.saveAndFlush(binding);

        Optional<SysUserWechat> byOpenid = wechatRepository.findByAppIdAndOpenid("wx-app", "openid-a");
        assertThat(byOpenid).isPresent();
        assertThat(byOpenid.get().getUserId()).isEqualTo(user.getId());
        assertThat(byOpenid.get().getUnionid()).isEqualTo("unionid-a");
        assertThat(wechatRepository.findByAppIdAndOpenid("other-app", "openid-a")).isEmpty();

        assertThat(wechatRepository.findByAppIdAndUserId("wx-app", user.getId())).isPresent();
        assertThat(wechatRepository.existsByAppIdAndUserId("wx-app", user.getId())).isTrue();
        assertThat(wechatRepository.existsByAppIdAndUserId("wx-app", 999999L)).isFalse();

        assertThat(userRepository.findByMobile("13900000001"))
                .isPresent()
                .get()
                .extracting(SysUser::getUsername)
                .isEqualTo("wechat-user");
        assertThat(userRepository.findByMobile("13900000099")).isEmpty();
    }

    @Test
    void shouldRejectDuplicateAppIdAndOpenid() {
        SysUser first = userRepository.save(createUser("first-user", "13900000002", role));
        SysUser second = userRepository.save(createUser("second-user", "13900000003", role));
        wechatRepository.saveAndFlush(buildBinding(first, "wx-app", "openid-dup", null));

        assertThatThrownBy(() -> wechatRepository.saveAndFlush(buildBinding(second, "wx-app", "openid-dup", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private SysUser createUser(String username, String mobile, SysRole role) {
        SysUser user = SysUser.builder()
                .username(username)
                .password("{noop}test-password")
                .role(role)
                .mobile(mobile)
                .avatar("bot")
                .guideCompleted(false)
                .isActivated(true)
                .isDeleted(false)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
        return user;
    }

    private SysUserWechat buildBinding(SysUser user, String appId, String openid, String unionid) {
        return SysUserWechat.builder()
                .user(user)
                .appId(appId)
                .openid(openid)
                .unionid(unionid)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .lastLoginTime(BASE_TIME)
                .build();
    }
}

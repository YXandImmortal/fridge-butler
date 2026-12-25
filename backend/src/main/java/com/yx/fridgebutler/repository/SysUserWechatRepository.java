package com.yx.fridgebutler.repository;

import com.yx.fridgebutler.entity.SysUserWechat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 用户微信绑定关系数据访问层。
 */
@Repository
public interface SysUserWechatRepository extends JpaRepository<SysUserWechat, Long> {

    /**
     * 根据小程序 AppID 与 openid 查询绑定关系。
     */
    Optional<SysUserWechat> findByAppIdAndOpenid(String appId, String openid);

    /**
     * 根据小程序 AppID 与用户 ID 查询绑定关系。
     */
    @Query("SELECT s FROM SysUserWechat s WHERE s.appId = :appId AND s.user.id = :userId")
    Optional<SysUserWechat> findByAppIdAndUserId(@Param("appId") String appId,
                                                 @Param("userId") Long userId);

    /**
     * 判断指定用户在当前小程序下是否已有绑定关系。
     */
    @Query("""
            SELECT CASE WHEN COUNT(s) > 0 THEN true ELSE false END
            FROM SysUserWechat s
            WHERE s.appId = :appId AND s.user.id = :userId
            """)
    boolean existsByAppIdAndUserId(@Param("appId") String appId,
                                   @Param("userId") Long userId);

    /**
     * 判断指定用户是否存在任意小程序的绑定关系。
     */
    @Query("SELECT CASE WHEN COUNT(s) > 0 THEN true ELSE false END FROM SysUserWechat s WHERE s.user.id = :userId")
    boolean existsByUserId(@Param("userId") Long userId);
}

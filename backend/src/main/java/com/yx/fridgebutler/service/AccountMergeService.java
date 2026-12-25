package com.yx.fridgebutler.service;

import com.yx.fridgebutler.entity.SysUser;

/**
 * 账号数据合并服务。
 * <p>微信账号绑定一个已属于其他账号的邮箱时，把当前账号名下的数据整体迁移到邮箱所属账号。</p>
 */
public interface AccountMergeService {

    /**
     * 把来源账号的数据合并到目标账号。
     * <p>全流程在一个事务内完成：来源账号的冰箱、物品、操作记录、采购方案、通知、经验日志等归属列改为目标账号；
     * 按用户唯一的记录（经验、连续天数、成就设置、行为计数、徽章、每日快照、月度报告）先处理冲突再迁移；
     * 微信绑定关系迁到目标账号，最后把来源账号软删除。</p>
     *
     * @param source 来源账号（当前登录的微信账号）
     * @param target 目标账号（邮箱所属账号）
     */
    void mergeAccounts(SysUser source, SysUser target);
}

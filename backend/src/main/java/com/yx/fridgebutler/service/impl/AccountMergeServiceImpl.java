package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.entity.SysRole;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.SysRoleRepository;
import com.yx.fridgebutler.service.AccountMergeService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 账号数据合并服务实现。
 * <p>按表分三类处理：</p>
 * <ol>
 *   <li>无按用户唯一约束的表，直接把归属列改成目标账号；</li>
 *   <li>按用户唯一的表，先处理冲突行再改归属；</li>
 *   <li>微信绑定关系迁到目标账号，来源账号软删除。</li>
 * </ol>
 * <p>注意：冰箱归属列是 {@code biz_fridge.owner_id}、物品与操作记录是 {@code operator_id}，
 * 并不是 {@code user_id}，只改 {@code user_id} 会漏掉核心业务数据。</p>
 */
@Slf4j
@Service
public class AccountMergeServiceImpl implements AccountMergeService {

    /** 普通用户角色编码，只有普通用户账号允许作为合并目标。 */
    private static final String NORMAL_USER_ROLE_CODE = "USER";

    /** 成就设置表名（每用户一行）。 */
    private static final String TABLE_ACHIEVEMENT_SETTING = "biz_user_achievement_setting";

    /** 每日冰箱报告设置表名（每用户一行）。 */
    private static final String TABLE_DAILY_REPORT_SETTING = "biz_daily_report_setting";

    /** 查询用户累计经验的 SQL。 */
    private static final String SQL_USER_EXP_TOTAL = "select coalesce(total_exp, 0) from biz_user_exp where user_id = ?1";

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private SysRoleRepository roleRepository;

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public void mergeAccounts(SysUser source, SysUser target) {
        if (source == null || target == null || source.getId() == null || target.getId() == null
                || source.getId().equals(target.getId())) {
            throw new IllegalArgumentException("合并的来源账号与目标账号必须不同");
        }
        Long from = source.getId();
        Long to = target.getId();

        validateTarget(target);
        ensureWechatBindingTransferable(from, to);
        resolveDefaultFridge(from, to);

        // 无按用户唯一约束的表：直接改归属
        reassign("biz_fridge", "owner_id", from, to);
        reassign("biz_fridge_item", "operator_id", from, to);
        reassign("biz_item_add_record", "operator_id", from, to);
        reassign("biz_item_change_record", "operator_id", from, to);
        reassign("biz_item_take_out_record", "operator_id", from, to);
        reassign("biz_item_category", "owner_id", from, to);
        reassign("biz_item_unit", "owner_id", from, to);
        reassign("biz_unit_type", "owner_id", from, to);
        reassign("ai_chat_session", "user_id", from, to);
        reassign("biz_purchase_plan", "user_id", from, to);
        reassign("biz_purchase_plan_template", "user_id", from, to);
        reassign("sys_notification", "user_id", from, to);
        reassign("sys_oper_log", "user_id", from, to);
        reassign("biz_user_exp_log", "user_id", from, to);
        reassign("sys_activation_key", "bound_user_id", from, to);

        // 按用户唯一的表：先处理冲突行，再改归属
        mergeUserExp(from, to);
        mergeUserStreak(from, to);
        mergeAchievementSetting(from, to);
        mergeDailyReportSetting(from, to);
        mergeActionCounters(from, to);
        mergeDuplicateKeys("biz_user_badge", "badge_code", from, to);
        mergeDuplicateKeys("biz_daily_freshness_snapshot", "snapshot_date", from, to);
        mergeDuplicateKeys("biz_monthly_report", "`year_month`", from, to);
        mergeDuplicateKeys("sys_daily_report_log", "report_date", from, to);

        // 微信绑定关系迁到目标账号，来源账号软删除
        reassign("sys_user_wechat", "user_id", from, to);
        execute("update sys_user set is_deleted = 1, update_time = current_timestamp where id = ?1", from);

        entityManager.flush();
        entityManager.clear();
        log.info("账号数据合并完成，来源用户ID：{}，目标用户ID：{}", from, to);
    }

    /**
     * 校验目标账号是否可作为合并目标：必须未删除且为普通用户角色。
     */
    private void validateTarget(SysUser target) {
        if (Boolean.TRUE.equals(target.getIsDeleted())) {
            log.warn("账号合并失败，目标账号已被删除，用户ID：{}", target.getId());
            throw BusinessException.wechatEmailAccountUnavailable();
        }
        if (target.getRoleId() == null) {
            log.warn("账号合并失败，目标账号缺少角色，用户ID：{}", target.getId());
            throw BusinessException.wechatEmailUnmergeable();
        }
        SysRole role = roleRepository.findById(target.getRoleId())
                .orElseThrow(BusinessException::roleNotFound);
        if (!NORMAL_USER_ROLE_CODE.equals(role.getRoleCode())) {
            log.warn("账号合并失败，目标账号不是普通用户，用户ID：{}，角色ID：{}", target.getId(), role.getId());
            throw BusinessException.wechatEmailUnmergeable();
        }
    }

    /**
     * 目标账号在同一个小程序下已有绑定时无法再迁入（唯一约束 app_id + user_id）。
     */
    private void ensureWechatBindingTransferable(Long from, Long to) {
        long conflicts = countOf(
                "select count(*) from sys_user_wechat s "
                        + "join sys_user_wechat t on t.app_id = s.app_id and t.user_id = ?1 "
                        + "where s.user_id = ?2",
                to, from);
        if (conflicts > 0) {
            log.warn("账号合并失败，目标账号在同一个小程序下已绑定其他微信，来源用户ID：{}，目标用户ID：{}", from, to);
            throw BusinessException.wechatEmailBoundOther();
        }
    }

    /**
     * 目标账号已有默认冰箱时，取消来源账号的默认标记，避免合并后出现两台默认冰箱。
     */
    private void resolveDefaultFridge(Long from, Long to) {
        long targetDefaults = countOf(
                "select count(*) from biz_fridge "
                        + "where owner_id = ?1 and is_default = 1 and coalesce(is_deleted, 0) = 0",
                to);
        if (targetDefaults > 0) {
            execute("update biz_fridge set is_default = 0 where owner_id = ?1 and is_default = 1", from);
        }
    }

    /**
     * 经验与等级互相耦合，直接相加会让等级与当前经验不一致，因此保留累计经验更多的一侧。
     */
    private void mergeUserExp(Long from, Long to) {
        Long fromTotal = queryUserExpTotal(from);
        if (fromTotal == null) {
            return;
        }
        Long toTotal = queryUserExpTotal(to);
        if (toTotal == null) {
            reassign("biz_user_exp", "user_id", from, to);
            return;
        }
        if (fromTotal > toTotal) {
            execute("delete from biz_user_exp where user_id = ?1", to);
            reassign("biz_user_exp", "user_id", from, to);
        } else {
            execute("delete from biz_user_exp where user_id = ?1", from);
        }
    }

    /**
     * 连续天数取两侧较大值，保留最近一次打卡日期。
     */
    private void mergeUserStreak(Long from, Long to) {
        if (countOf("select count(*) from biz_user_streak where user_id = ?1", from) == 0) {
            return;
        }
        if (countOf("select count(*) from biz_user_streak where user_id = ?1", to) == 0) {
            reassign("biz_user_streak", "user_id", from, to);
            return;
        }
        execute("update biz_user_streak t join biz_user_streak s on s.user_id = ?2 "
                + "set t.current_streak = greatest(coalesce(t.current_streak, 0), coalesce(s.current_streak, 0)), "
                + "t.max_streak = greatest(coalesce(t.max_streak, 0), coalesce(s.max_streak, 0)), "
                + "t.last_check_date = case "
                + "when s.last_check_date is null then t.last_check_date "
                + "when t.last_check_date is null then s.last_check_date "
                + "when s.last_check_date > t.last_check_date then s.last_check_date "
                + "else t.last_check_date end "
                + "where t.user_id = ?1", to, from);
        execute("delete from biz_user_streak where user_id = ?1", from);
    }

    /**
     * 成就设置（每用户一行）：目标账号已有记录时保留目标账号的。
     */
    private void mergeAchievementSetting(Long from, Long to) {
        if (countOf("select count(*) from " + TABLE_ACHIEVEMENT_SETTING + " where user_id = ?1", from) == 0) {
            return;
        }
        if (countOf("select count(*) from " + TABLE_ACHIEVEMENT_SETTING + " where user_id = ?1", to) > 0) {
            execute("delete from " + TABLE_ACHIEVEMENT_SETTING + " where user_id = ?1", from);
        } else {
            reassign(TABLE_ACHIEVEMENT_SETTING, "user_id", from, to);
        }
    }

    /**
     * 每日冰箱报告设置（每用户一行）：目标账号已有记录时保留目标账号的。
     */
    private void mergeDailyReportSetting(Long from, Long to) {
        if (countOf("select count(*) from " + TABLE_DAILY_REPORT_SETTING + " where user_id = ?1", from) == 0) {
            return;
        }
        if (countOf("select count(*) from " + TABLE_DAILY_REPORT_SETTING + " where user_id = ?1", to) > 0) {
            execute("delete from " + TABLE_DAILY_REPORT_SETTING + " where user_id = ?1", from);
        } else {
            reassign(TABLE_DAILY_REPORT_SETTING, "user_id", from, to);
        }
    }

    /**
     * 行为计数：同一计数类型与日期的记录累加到目标账号，其余改归属。
     */
    private void mergeActionCounters(Long from, Long to) {
        if (countOf("select count(*) from biz_user_action_counter where user_id = ?1", from) == 0) {
            return;
        }
        execute("update biz_user_action_counter t join biz_user_action_counter s "
                + "on s.user_id = ?2 and t.user_id = ?1 "
                + "and s.counter_type = t.counter_type and (s.count_date <=> t.count_date) "
                + "set t.count_value = coalesce(t.count_value, 0) + coalesce(s.count_value, 0)", to, from);
        execute("delete s from biz_user_action_counter s join biz_user_action_counter t "
                + "on t.user_id = ?1 and s.user_id = ?2 "
                + "and t.counter_type = s.counter_type and (t.count_date <=> s.count_date)", to, from);
        reassign("biz_user_action_counter", "user_id", from, to);
    }

    /**
     * 目标账号已有同键记录时保留目标账号的，删除来源账号的重复行，其余改归属。
     */
    private void mergeDuplicateKeys(String table, String keyColumn, Long from, Long to) {
        if (countOf("select count(*) from " + table + " where user_id = ?1", from) == 0) {
            return;
        }
        execute("delete s from " + table + " s join " + table + " t "
                + "on t.user_id = ?1 and s.user_id = ?2 and t." + keyColumn + " = s." + keyColumn, to, from);
        reassign(table, "user_id", from, to);
    }

    private void reassign(String table, String column, Long from, Long to) {
        int rows = execute("update " + table + " set " + column + " = ?1 where " + column + " = ?2", to, from);
        if (rows > 0) {
            log.debug("账号合并迁移 {}：{} 行", table, rows);
        }
    }

    private int execute(String sql, Object... params) {
        return createQuery(sql, params).executeUpdate();
    }

    private long countOf(String sql, Object... params) {
        Object value = createQuery(sql, params).getSingleResult();
        return value instanceof Number number ? number.longValue() : 0L;
    }

    /**
     * 查询用户累计经验；无记录时返回 null。
     */
    private Long queryUserExpTotal(Long userId) {
        List<?> rows = createQuery(SQL_USER_EXP_TOTAL, userId).getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        Object value = rows.getFirst();
        return value instanceof Number number ? number.longValue() : null;
    }

    private Query createQuery(String sql, Object... params) {
        Query query = entityManager.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            query.setParameter(i + 1, params[i]);
        }
        return query;
    }
}

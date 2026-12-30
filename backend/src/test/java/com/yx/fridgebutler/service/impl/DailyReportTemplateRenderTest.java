package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.report.DailyReportEmailContext;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 每日冰箱报告邮件模板渲染测试。
 */
class DailyReportTemplateRenderTest {

    @Test
    void shouldRenderLetterWithKeyBlocksAndAbsoluteLinks() {
        String html = render(sampleContext());

        assertThat(html).contains("主人，早。", "已过期　7 件", "建议清掉", "管家 留", "请勿回复");
        assertThat(html).doesNotContain("今日小贴士", "保鲜评分", "快捷入口", "冰箱概况");
        assertThat(html).contains("https://fridge-butler.top/fridge/items",
                "https://fridge-butler.top/purchase/plan",
                "https://fridge-butler.top/data-center/index",
                "https://fridge-butler.top/unsubscribe?token=token-abc");
        assertThat(html).contains("另有 2 件没写上来", "牛奶", "62%");
        assertThat(html).doesNotContain("th:text", "th:if", "th:each", "${");
    }

    @Test
    void shouldEscapeItemNameAndOmitEmptyGroups() {
        DailyReportEmailContext context = sampleContext();
        context.setExpiredItems(List.of(DailyReportEmailContext.ItemRow.builder()
                .itemName("<script>alert(1)</script>")
                .quantityText("1 盒")
                .fridgeName("厨房冰箱")
                .daysText("已过期 1 天")
                .build()));
        context.setExpiredTotal(1);
        context.setExpiredMore(0);
        context.setExpiring1dItems(List.of());
        context.setExpiring1dTotal(0);
        context.setExpiring1dMore(0);
        context.setExpiring3dItems(List.of());
        context.setExpiring3dTotal(0);
        context.setExpiring3dMore(0);

        String html = render(context);

        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("&lt;script&gt;");
        assertThat(html).doesNotContain("今明两天", "两三天内", "今日小贴士", "另有");
    }

    private String render(DailyReportEmailContext report) {
        SpringTemplateEngine engine = new SpringTemplateEngine();
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        engine.setTemplateResolver(resolver);

        Context context = new Context();
        context.setVariable("report", report);
        return engine.process("mail/daily-report", context);
    }

    private DailyReportEmailContext sampleContext() {
        List<DailyReportEmailContext.ItemRow> expiredItems = List.of(
                row("牛奶", "2 盒", "厨房冰箱", "已过期 5 天"),
                row("鸡蛋", "10 个", "厨房冰箱", "已过期 2 天"),
                row("青菜", "1 把", "阳台冰箱", "已过期 1 天"),
                row("豆腐", "2 块", "厨房冰箱", "已过期 4 天"),
                row("酸奶", "3 杯", "阳台冰箱", "已过期 1 天"));
        return DailyReportEmailContext.builder()
                .reportDateText("12月31日")
                .weekdayText("星期四")
                .score(82)
                .scoreDeltaText("较昨日 +3")
                .expiredItems(expiredItems)
                .expiredTotal(7)
                .expiredMore(2)
                .expiring1dItems(List.of())
                .expiring1dTotal(0)
                .expiring1dMore(0)
                .expiring3dItems(List.of())
                .expiring3dTotal(0)
                .expiring3dMore(0)
                .fridgeCount(2)
                .itemCount(36)
                .capacityRateText("62%")
                .expiring7dCount(5)
                .itemManageUrl("https://fridge-butler.top/fridge/items")
                .purchaseUrl("https://fridge-butler.top/purchase/plan")
                .dataCenterUrl("https://fridge-butler.top/data-center/index")
                .settingUrl("https://fridge-butler.top/user/center")
                .unsubscribeUrl("https://fridge-butler.top/unsubscribe?token=token-abc")
                .dataCutoffText("评分与概况数据截至昨日 23:50，临期清单为发信时刻实时计算。")
                .scopeNoteText("临期与过期统计仅覆盖同时填写了生产日期与保质期的物品。")
                .build();
    }

    private DailyReportEmailContext.ItemRow row(String name, String quantity, String fridge, String days) {
        return DailyReportEmailContext.ItemRow.builder()
                .itemName(name)
                .quantityText(quantity)
                .fridgeName(fridge)
                .daysText(days)
                .build();
    }
}

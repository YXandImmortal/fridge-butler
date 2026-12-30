package com.yx.fridgebutler.controller;

import com.yx.fridgebutler.service.AdminSystemService;
import com.yx.fridgebutler.vo.system.AboutItemVO;
import com.yx.fridgebutler.vo.system.FeatureVO;
import com.yx.fridgebutler.vo.system.PublicConfigVO;
import com.yx.fridgebutler.vo.system.SidebarFeatureVO;
import com.yx.fridgebutler.vo.system.SystemInfoVO;
import com.yx.fridgebutler.vo.system.UpdateLogVO;
import com.yx.fridgebutler.vo.Result;
import com.yx.fridgebutler.vo.admin.SystemConfigVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

/**
 * 系统信息控制器
 * <p>
 * 提供系统基本信息、功能特性、更新日志等静态数据。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/system")
@Tag(name = "system", description = "公开系统信息与配置")
public class SystemController {
    /** 系统名称 */
    @Value("${system.name}")
    private String systemName;

    /** 系统版本 */
    @Value("${system.version}")
    private String systemVersion;

    /** 系统标语 */
    @Value("${system.slogan}")
    private String systemSlogan;

    /** 系统构建时间标识 */
    @Value("${system.build-time}")
    private String buildTime;

    /** 管理员系统配置服务 */
    @Autowired
    private AdminSystemService adminSystemService;

    /** 用户首页侧边栏功能菜单 */
    private static final List<SidebarFeatureVO> USER_INDEX_FEATURES = List.of(
            SidebarFeatureVO.builder()
                    .id(1)
                    .name("首页")
                    .path("/user/index")
                    .icon("icon-home")
                    .build(),
            SidebarFeatureVO.builder()
                    .id(2)
                    .name("数据中心")
                    .path("/data-center/index")
                    .icon("icon-chart")
                    .build(),
            SidebarFeatureVO.builder()
                    .id(3)
                    .name("冰箱管理")
                    .path("/fridge")
                    .icon("icon-fridge-line")
                    .children(Arrays.asList(
                            SidebarFeatureVO.builder()
                                    .id(31)
                                    .name("冰箱一览")
                                    .path("/fridge/list")
                                    .build(),
                            SidebarFeatureVO.builder()
                                    .id(32)
                                    .name("详细信息")
                                    .path("/fridge/detail")
                                    .build(),
                            SidebarFeatureVO.builder()
                                    .id(33)
                                    .name("物品管理")
                                    .path("/fridge/items")
                                    .build()
                    ))
                    .build(),
            SidebarFeatureVO.builder()
                    .id(4)
                    .name("采购助手")
                    .path("/purchase")
                    .icon("icon-cart")
                    .children(Arrays.asList(
                            SidebarFeatureVO.builder()
                                    .id(41)
                                    .name("制定计划")
                                    .path("/purchase/plan")
                                    .build(),
                            SidebarFeatureVO.builder()
                                    .id(42)
                                    .name("采购任务")
                                    .path("/purchase/tasks")
                                    .build(),
                            SidebarFeatureVO.builder()
                                    .id(43)
                                    .name("入库核对")
                                    .path("/purchase/check-in")
                                    .build()
                    ))
                    .build(),
            SidebarFeatureVO.builder()
                    .id(9)
                    .name("设置")
                    .icon("icon-sliders")
                    .children(Arrays.asList(
                            SidebarFeatureVO.builder()
                                    .id(91)
                                    .name("物品分类")
                                    .path("/item-category/list")
                                    .build(),
                            SidebarFeatureVO.builder()
                                    .id(92)
                                    .name("物品单位")
                                    .path("/item-unit-type/list")
                                    .build()
                    ))
                    .build(),
            SidebarFeatureVO.builder()
                    .id(7)
                    .name("个人中心")
                    .path("/user/center")
                    .icon("icon-user")
                    .build(),
            SidebarFeatureVO.builder()
                    .id(8)
                    .name("关于系统")
                    .path("/user/about")
                    .icon("icon-info-box")
                    .build()
    );

    /** 系统功能特性列表 */
    private static final List<FeatureVO> SYSTEM_FEATURES = List.of(
            FeatureVO.builder()
                    .title("冰箱管理")
                    .description("轻松管理多台冰箱，实时掌握冰箱状态，让食材存储井然有序")
                    .icon("icon-fridge-line")
                    .build(),
            FeatureVO.builder()
                    .title("物品分类")
                    .description("自定义物品分类体系，支持多级分类，让食材归类更清晰")
                    .icon("icon-label")
                    .build(),
            FeatureVO.builder()
                    .title("过期提醒")
                    .description("智能识别食材保质期，及时提醒即将过期的食材，有效减少浪费")
                    .icon("icon-notification")
                    .build(),
            FeatureVO.builder()
                    .title("数据统计")
                    .description("可视化数据报表，直观了解食材消耗情况，助您科学管理家庭饮食")
                    .icon("icon-chart-bar")
                    .build()
    );

    /** 系统更新日志列表 */
    private static final List<UpdateLogVO> SYSTEM_UPDATES = List.of(
            UpdateLogVO.builder()
                    .version("release 1.0.0")
                    .date("2026-12-18")
                    .summary("正式版本：架构重构完成，新增每日冰箱报告邮件、系统健康度与多项体验升级")
                    .changes(Arrays.asList(
                            "新增每日冰箱报告邮件：每天 10:00 为已绑定邮箱的用户推送一封冰箱门便签，汇报已过期与临期食材、保鲜评分，并附物品管理、采购助手与数据中心入口",
                            "个人中心与小程序新增每日报告开关，邮件内附退订链接，可随时关闭或重新开启",
                            "邮件发送支持失败自动补偿重试，连续多天收件人无效时自动关闭推送，避免持续退信",
                            "系统健康度页面上线：展示整体状态、健康评分与数据库、磁盘、内存、API、AI、邮件等组件状态，并在数据看板提供快捷入口",
                            "项目完成前端 TypeScript 化、SpringDoc + Orval 接口契约化与整体架构重构，运行更稳定、维护更高效",
                            "消息中心轮询优化：聚合轮询请求、页面隐藏自动暂停、失败智能退避，支持消息列表按需加载更多",
                            "管理员数据看板新增最近 15 天日志响应时间趋势，便于了解系统响应性能",
                            "采购助手体验升级：采购模板支持整页编辑与从方案另存为模板，预览返回后自动刷新模板列表",
                            "个人中心新增极简模式：隐藏成就内容仅保留个人信息卡片，并可从卡片内随时恢复显示",
                            "界面与交互优化：品牌 Logo 更新、错误页与维护页焕新、日期选择器面板右对齐、图表显示与主题切换问题修复",
                            "安全与稳定性提升：完善接口参数校验与错误响应，优化验证码与密码找回安全策略、定时任务可靠性与优雅停机",
                            "AI 能力持续优化：提示词模板支持外部目录热覆盖，修复容量估算、删除确认与菜谱推荐新鲜度等问题"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.6.0")
                    .date("2026-11-4")
                    .summary("重要更新：多模型 AI 管理、请求用量统计与主题切换体验全面升级")
                    .changes(Arrays.asList(
                            "超级管理员新增 AI 配置：支持 DeepSeek、通义千问与 OpenAI，可选择预设模型或自定义模型 ID，全局配置保存即生效",
                            "API 密钥采用 AES-GCM 加密存储，后台仅展示脱敏信息，密钥管理更安全",
                            "新增 AI 请求用量统计：累计、今日、成功与失败次数，以及近 7 天 / 30 天调用趋势一目了然",
                            "多模型调用统一适配普通与流式输出，覆盖聊天、智能推荐、容量估算、每日小贴士与月度报告等场景",
                            "明暗主题切换动画优化：支持减少动态效果偏好，键盘操作与连续切换更稳定，首屏主题加载更自然",
                            "Element Plus 组件内置文案全面中文化，日期、分页与弹窗等界面更易读",
                            "新增开发环境验证码开关，便于本地自动化测试，生产环境仍强制校验"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.5.0")
                    .date("2026-6-24")
                    .summary("重要更新：游戏化系统、采购助手与 AI 智能推荐全新上线")
                    .changes(Arrays.asList(
                            "游戏化系统正式上线：等级经验、徽章成就、连续冰鲜、新鲜度评分、月度报告，让冰箱管理更有趣",
                            "采购助手全新上线：支持制定采购方案、管理采购任务、核对入库结算，购物到入库一站式完成",
                            "AI 采购推荐：根据冰箱现状智能推荐日常采购清单，支持 baby-food / bbq / family-gathering / hotpot 等特殊场景",
                            "物品智能推荐：输入物品名称即可 AI 推荐分类、单位、存储位置与存放日期，录入更省心",
                            "物品管理支持批量取出，操作效率大幅提升",
                            "采购方案支持一键发送至绑定邮箱，手机购物更方便",
                            "AI 聊天提示词全面调优，意图识别与回答准确率进一步提升",
                            "新手指引适配新功能入口，初次使用也能快速上手",
                            "多处界面细节与交互体验优化，整体使用更流畅"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.4.1")
                    .date("2026-6-10")
                    .summary("全新自定义组件体系上线，验证码支持主题适配，多处体验优化")
                    .changes(Arrays.asList(
                            "全新自定义表单组件体系：输入框、数字输入、日期选择、开关、复选框全面升级为统一风格组件，视觉更精致，交互更一致",
                            "验证码支持明暗主题自适应：暗色模式下验证码背景自动切换为深色，告别亮白色刺眼问题",
                            "冰箱列表支持展示已停用冰箱：已停用冰箱卡片带有专属样式与角标，状态一目了然",
                            "物品保质期输入由滑块升级为数字输入框：输入更精准，操作更直观",
                            "按钮组件新增圆角与朴素风格：界面风格更多样，视觉层次更丰富",
                            "下拉选择器新增空状态提示：无选项时给出友好提示，避免空白困惑",
                            "登录注册按钮文案优化：表达更清晰，指引更明确",
                            "多处UI细节与样式统一优化，整体视觉体验进一步提升"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.4.0")
                    .date("2026-6-8")
                    .summary("重要更新：邮箱安全体系上线，通知系统全面升级")
                    .changes(Arrays.asList(
                            "邮箱安全体系上线：支持邮箱验证码注册、找回密码与绑定邮箱，账号安全全面升级",
                            "新增密码找回功能：通过邮箱验证码验证身份后可重置密码，忘记密码不再焦虑",
                            "通知系统全面升级：新增绑定邮箱提醒、系统通知、重要通知弹窗，支持快捷操作跳转",
                            "未绑定邮箱用户登录时自动收到安全提醒，点击即可跳转个人中心完成绑定",
                            "消息中心支持重要通知详情弹窗展示，避免遗漏管理员广播的关键信息",
                            "消息卡片支持快捷操作按钮：去绑定邮箱、去完成新手指引，操作一步直达",
                            "通知消息点击支持一键唤起快速上手指引，新用户上手更顺畅",
                            "明暗主题切换新增圆形扩散动画，视觉过渡更流畅自然",
                            "注册流程优化：邮箱验证码校验更精准，空值场景处理更完善",
                            "消息中心界面重构：布局更紧凑，操作按钮与消息卡片分离，交互更清晰",
                            "修复管理员后台看板日志耗时字段名错误导致数值不显示的问题",
                            "修复 AI 每日小贴士偶发空内容导致展示异常的问题"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.3.1")
                    .date("2026-6-5")
                    .summary("体验优化与问题修复：激活码流程、错误提示与头像修复")
                    .changes(Arrays.asList(
                            "激活码验证后自动登录，无需再次输入账号密码",
                            "账号被禁用时新增专属提示页面，体验更友好",
                            "修复头像在某些环境下无法显示的问题",
                            "管理员后台激活码管理支持「发放」状态，密钥流转更清晰",
                            "系统错误提示全面升级，登录失败、无权访问等场景给出明确原因",
                            "后端接口统一 /api 前缀，部署更规范",
                            "多处交互细节与前端样式优化"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("release 0.3.0")
                    .date("2026-6-4")
                    .summary("重大版本升级：超级管理员后台与官网正式上线")
                    .changes(Arrays.asList(
                            "全新超级管理员后台上线，支持仪表盘、用户管理、日志审计、系统配置与通知广播",
                            "新增激活码系统，支持邀请制注册与内测用户管理",
                            "新增官网落地页，项目正式开源并对外开放访问",
                            "系统安全全面升级：首次登录强制修改初始密码、操作日志审计、JWT 安全增强",
                            "系统配置支持热更新，管理员可实时调整公告、注册开关等全局设置",
                            "注册后自动登录，无需二次输入账号密码，体验更流畅",
                            "前端组件架构全面重构，页面加载更快，交互更顺畅"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.2.1")
                    .date("2026-5-27")
                    .summary("全新用户引导系统与头像焕新")
                    .changes(Arrays.asList(
                            "全新用户引导系统上线：首次登录自动播放全局布局引导，各核心页面支持分步教程",
                            "新增快速上手指南入口，随时重温系统引导",
                            "头像系统焕新，新增6款主题头像，界面更生动有趣",
                            "关于页面支持版本摘要展示与链接跳转，信息获取更便捷",
                            "多处UI细节与视觉体验优化，交互更流畅"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.2.0")
                    .date("2026-5-26")
                    .summary("AI 能力大升级：支持热量计算与智能物品创建")
                    .changes(Arrays.asList(
                            "新增 AI 热量计算，询问任意菜品即可获得热量与营养成分分析",
                            "新增 AI 物品创建向导，通过聊天一步步引导添加食材，更省心",
                            "AI 聊天支持引用冰箱或物品，回答更精准贴心",
                            "物品管理页支持「AI 帮我添加」一键触发创建向导",
                            "多处交互细节与视觉体验优化，使用更流畅"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.6")
                    .date("2026-5-24")
                    .summary("AI 冰箱创建向导与提示词热更新")
                    .changes(Arrays.asList(
                            "新增 AI 冰箱创建向导，通过聊天引导完成冰箱创建",
                            "AI 提示词支持热更新，修改后无需重启服务即可生效",
                            "AI 引用冰箱时可感知过期/临期/新鲜等分类统计",
                            "数据展示逻辑优化，信息呈现更准确"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.5")
                    .date("2026-5-23")
                    .summary("全新消息通知系统上线")
                    .changes(Arrays.asList(
                            "新增消息通知系统，自动提醒临期/过期食材与容量预警",
                            "新增消息中心页面，支持按类型筛选、未读统计与一键已读",
                            "Header 通知图标支持下拉面板，快捷查看未读消息",
                            "AI 聊天支持引用附件上下文，回答关联实时数据",
                            "AI 菜谱推荐优先基于指定食材，更贴合用户需求"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.4")
                    .date("2026-5-21")
                    .summary("冰箱类型系统与新鲜度排序")
                    .changes(Arrays.asList(
                            "新增冰箱类型系统，支持单门/双门/三门/对开门等常见类型",
                            "物品管理新增新鲜度排序，直观查看食材新鲜程度",
                            "AI 容量估算关联冰箱类型，空间利用率更准确",
                            "搜索与筛选交互细节优化，操作更便捷"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.3")
                    .date("2026-5-21")
                    .summary("每日小贴士：AI 每日冷知识")
                    .changes(Arrays.asList(
                            "新增每日小贴士，AI 每日自动生成冰箱冷知识与实用技巧",
                            "侧边栏集成小贴士卡片，支持谜语式交互答题",
                            "无数据时实时调用 AI 生成并持久化，首次访问无需等待"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.2")
                    .date("2026-5-20")
                    .summary("AI 聊天流式输出与 Markdown 渲染")
                    .changes(Arrays.asList(
                            "AI 聊天支持 SSE 流式输出，实现打字机效果，响应更实时",
                            "AI 消息支持 Markdown 渲染与代码块语法高亮",
                            "AI 聊天支持随时中断当前对话",
                            "物品管理页容量卡片新增数据刷新频率提示"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.1")
                    .date("2026-5-19")
                    .summary("冰箱容量利用率智能统计")
                    .changes(Arrays.asList(
                            "新增冰箱容量利用率统计，基于 AI 智能估算空间占用",
                            "数据中心新增容量利用率仪表盘，直观展示各冰箱空间占用",
                            "物品管理页新增容量进度条，实时呈现已用容量占比",
                            "新增首次加载友好提示，避免等待时重复刷新"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("beta 0.1.0")
                    .date("2026-5-19")
                    .summary("AI 智能冰箱管家正式上线")
                    .changes(Arrays.asList(
                            "全新上线 AI 智能冰箱管家，支持多厂商大模型",
                            "用户首页全面重构，新增个性化欢迎语与数据统计卡片",
                            "AI 聊天支持会话管理、历史回溯与结构化数据渲染",
                            "新增临期/过期物品统计摘要，实时展示食材保鲜状态",
                            "关于页面更新日志升级为 Timeline 时间轴展示"
                    ))
                    .isMajor(true)
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.9")
                    .date("2026-5-17")
                    .summary("创建交互优化与数据中心增强")
                    .changes(Arrays.asList(
                            "冰箱、分类、单位创建改为弹窗形式，操作更流畅",
                            "数据中心图表展示优化，数据呈现更精准",
                            "扩充系统图标库，界面表现力更丰富"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.8")
                    .date("2026-5-9")
                    .summary("物品分类与单位管理")
                    .changes(Arrays.asList(
                            "完善冰箱物品管理功能，支持全部物品管理操作",
                            "新增物品分类管理，自由创建与组织物品分类",
                            "新增物品单位管理，物品数量一目了然"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.7")
                    .date("2026-4-30")
                    .summary("主题优化与物品管理上线")
                    .changes(Arrays.asList(
                            "全面优化浅色与深色主题，界面视觉更美观",
                            "物品管理功能上线，支持浏览与增加物品"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.6")
                    .date("2026-04-20")
                    .summary("主题切换与关于页面")
                    .changes(Arrays.asList(
                            "新增浅色/深色主题切换功能，随心切换系统外观",
                            "优化冰箱详情页交互体验",
                            "新增关于系统页面，介绍系统信息与功能特性",
                            "修复若干已知问题，提升系统稳定性"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.5")
                    .date("2026-04-15")
                    .summary("冰箱搜索与头像上传")
                    .changes(Arrays.asList(
                            "新增冰箱搜索功能，支持多条件筛选",
                            "支持用户头像上传与修改",
                            "优化系统性能，提升页面加载速度"
                    ))
                    .build(),
            UpdateLogVO.builder()
                    .version("alpha 0.0.4")
                    .date("2026-04-10")
                    .summary("个人中心与密码修改")
                    .changes(Arrays.asList(
                            "新增用户个人中心页面",
                            "支持修改密码功能",
                            "优化登录页面视觉设计"
                    ))
                    .build()
    );

    /** 系统关于页面信息列表 */
    private static final List<AboutItemVO> SYSTEM_ABOUT = List.of(
            AboutItemVO.builder()
                    .label("问题反馈")
                    .value("https://github.com/YXandImmortal/fridge-butler/issues/")
                    .type("url")
                    .icon("icon-debug")
                    .build(),
            AboutItemVO.builder()
                    .label("Github")
                    .value("https://github.com/YXandImmortal/fridge-butler/")
                    .type("url")
                    .icon("icon-github")
                    .build(),
            AboutItemVO.builder()
                    .label("版权所有")
                    .value("© 2026 智鲜引擎团队 版权所有")
                    .type("text")
                    .icon("icon-attachment")
                    .build(),
            AboutItemVO.builder()
                    .label("开源协议")
                    .value("AGPL-3.0")
                    .type("text")
                    .icon("icon-script-text")
                    .build()
    );

    /**
     * 获取系统信息
     * <p>
     * 返回系统的完整信息，包括系统名称、版本、标语、功能特性、侧边栏菜单、更新日志和 关于我们信息。
     * </p>
     *
     * @return 包含系统所有信息的响应结果
     */
    @GetMapping("/info")
    public Result<SystemInfoVO> getSystemInfo() {
        log.debug("获取系统信息");
        return Result.success(SystemInfoVO.builder()
                .systemName(systemName)
                .systemVersion(systemVersion)
                .slogan(systemSlogan)
                .userIndexFeatures(USER_INDEX_FEATURES)
                .features(SYSTEM_FEATURES)
                .updates(SYSTEM_UPDATES)
                .about(SYSTEM_ABOUT)
                .build());
    }

    /**
     * 获取最新构建时间（版本标识）
     * <p>
     * 返回最新的构建时间标识，格式为 {@code yyyyMMdd-NN}（日期+构建次数），
     * 例如 {@code 20260517-01}。前端可通过比对该值判断当前系统是否为最新版本，
     * 若与本地缓存不一致则提示用户刷新页面或重新加载资源。
     * </p>
     *
     * @return 构建时间标识字符串
     */
    @GetMapping("/build-time")
    public Result<String> getBuildTime() {
        log.debug("获取系统构建时间");
        return Result.success(buildTime);
    }

    /**
     * 获取公开系统配置
     * <p>
     * 返回所有用户（含未登录）可访问的动态配置项，包括系统公告和管理员联系邮箱。
     * </p>
     *
     * @return 公开配置信息
     */
    @GetMapping("/public-config")
    public Result<PublicConfigVO> getPublicConfig() {
        log.debug("获取公开系统配置");
        SystemConfigVO config = adminSystemService.getSystemConfig();
        return Result.success(PublicConfigVO.builder()
                .announcement(config.getAnnouncement())
                .adminEmail(config.getAdminEmail())
                .build());
    }
}

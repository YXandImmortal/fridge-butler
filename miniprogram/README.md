# 智鲜·引擎微信小程序

微信小程序本体的初始工程骨架（原生 + TypeScript）。

## 目录结构

```text
miniprogram/
├── project.config.json     # 微信开发者工具项目配置
├── package.json            # 类型依赖与本地检查脚本
├── tsconfig.json           # TypeScript 配置
├── app.ts / app.json / app.wxss
├── sitemap.json
├── config/                 # 环境与接口地址配置
├── mock/                   # 开发环境 Mock 走查数据与请求拦截
├── services/               # 接口请求与会话
│   ├── request.ts          # wx.request 统一封装
│   ├── auth.ts             # 一键登录 / 邮箱绑定 / 新建账号接口
│   ├── activation.ts       # 激活密钥验证接口
│   ├── fridge.ts           # 冰箱接口
│   ├── item.ts             # 临期统计接口
│   ├── purchase.ts         # 采购方案 / AI 推荐 / 场景模板接口
│   ├── notification.ts     # 消息轮询接口
│   ├── user.ts             # 个人资料与邮箱绑定接口
│   ├── auth-guard.ts       # 会话守卫与鉴权错误处理
│   └── session.ts          # 登录会话与用户快照
├── pages/                  # 页面
│   ├── login/              # 登录页（启动页）
│   ├── activation/         # 激活账号页
│   ├── index/              # 首页（Tab）
│   ├── fridge/list         # 冰箱列表（Tab）
│   ├── fridge/form         # 新建 / 编辑冰箱
│   ├── fridge/detail       # 冰箱详情与物品列表
│   ├── item/form           # 新增 / 编辑 / 删除物品
│   ├── item/dict           # 分类与单位管理
│   ├── purchase/tasks      # 采购任务（Tab）
│   ├── purchase/detail     # 采购方案详情
│   ├── purchase/form       # 新建 / 编辑采购方案
│   ├── purchase/checkin    # 采购核对入库
│   ├── notification/list   # 消息中心（Tab）
│   ├── user/center         # 我的 Tab（个人中心）
│   ├── user/email          # 绑定 / 修改账号邮箱
│   ├── user/profile        # 编辑头像与用户名
│   ├── user/achievement    # 成就总览（等级 / 经验 / 冰鲜连续 / 保鲜评分）
│   ├── user/badges         # 徽章墙
│   ├── user/exp-log        # 经验记录
│   └── user/about          # 关于系统（版本 / 功能 / 更新日志）
├── components/             # 公共组件
├── utils/                  # 工具函数
├── assets/                 # 静态资源（tabbar 图标由 iconfont 字形渲染、预设头像 SVG 与 Web 端一致）
├── typings/                # 全局类型声明
└── README.md
```

## 本地打开

使用微信开发者工具导入本目录（`miniprogram/`）。

- `project.config.json` 当前已配置测试 AppID，正式联调/发布前请替换为真实小程序 AppID。
- `project.private.config.json` 用于本地个人配置，已在 `.gitignore` 中忽略。
- 微信小程序 `AppSecret` 只能配置在后端环境变量中，禁止写入小程序代码或配置。

## TypeScript 与请求封装

首次使用先安装类型依赖：

```powershell
cd miniprogram
npm install
npm run type-check
```

- 已在 `project.config.json` 启用 `typescript` 编译插件，入口与页面使用 `.ts`。
- `services/request.ts` 提供 `request`、`http`（get/post/put/patch/del）、`ApiError` 与本地令牌读写方法。
- 请求会自动读取本地 JWT 并添加 `Authorization: Bearer <token>`，默认超时 15 秒，并解析后端统一 `Result<T>` 结构。
- `config/index.ts` 按小程序运行版本选择后端地址：
  - 开发版：`http://localhost:8081/api`
  - 体验版 / 正式版：`https://fridge-butler.top/api`
- 开发版访问本地 HTTP 接口时，需要在微信开发者工具中勾选“不校验合法域名、web-view（业务域名）、TLS 版本以及 HTTPS 证书”；正式发布必须使用已备案并配置到小程序后台的 HTTPS 合法域名。

## Mock 走查模式

仅开发版可用，体验版和正式版不会显示入口也不会启用 Mock 拦截。

- 登录页底部点击“开发调试 · 使用 Mock 数据走查”，会自动写入 Mock 会话并进入首页，无需真实微信登录或后端服务。
- 登录页底部还提供“激活页 · Mock 未激活账号走查”入口：写入未激活 Mock 会话并进入激活页，输入 1~16 位激活密钥即可完成 Mock 激活并进入首页。
- 首页顶部显示 `MOCK` 标识，点击可退出 Mock 模式并返回登录页。
- Mock 模式覆盖登录/退出、一键登录后的邮箱绑定验证码与新建账号接口、我的/个人中心、个人资料（头像与用户名）、账号邮箱绑定/修改、激活页、首页统计、冰箱列表、搜索/筛选、新建/编辑、删除、设为默认、冰箱详情、物品列表/搜索/分类筛选、新增/编辑/删除物品、部分/全部取出、批量取出、物品 AI 推荐、消息中心列表/筛选/分页/已读/删除及消息动作跳转，以及采购方案列表/详情、新建/修改、取消、删除、发送邮箱、AI 推荐与场景模板、核对入库结算、采购模板和成就总览、徽章墙、经验记录、月度报告、成就设置、保鲜评分、保鲜热力图、数据中心、每日小贴士、系统信息与公开配置、分类与单位管理。
- 冰箱与物品数据保存在运行时内存中，重新进入 Mock 模式会重置为初始演示数据（初始 22 件物品分别分布在主冰箱、客厅小冰箱、备用冰柜）。
- Mock 响应与后端 `Result<T>` 结构一致，未覆盖接口会返回明确错误提示，不会转发真实后端。

## 当前状态

- 启动页为 `pages/login/login`，实现一键登录（基于微信 openid）；未绑定账号时支持通过邮箱验证码绑定已有账号，或输入用户名创建新账号。
- 未激活用户登录后进入 `pages/activation/activation`，输入激活密钥完成激活并换取新 Token。
- 已激活用户登录成功后进入首页；首页展示冰箱/物品/临期/未读概览、默认冰箱卡片与重要通知。
- 主框架包含 5 个 Tab（首页、冰箱、采购、消息、我的）；消息 Tab 已支持消息列表、状态/类型筛选、分页加载、标记已读/全部已读、删除、`BIND_EMAIL` 消息跳转账号邮箱及未读角标同步；采购 Tab 已支持采购方案列表（按状态筛选）、方案详情、新建与修改方案（手动清单、AI 日常推荐与特殊场景生成）、取消、删除、发送到邮箱和核对入库结算；采购模板支持列表、新建 / 修改 / 删除、方案详情另存为模板，以及新建方案时套用模板（最多 10 个，名称不可重复）。
- 冰箱模块已支持列表、服务端搜索（优先名称，其次地址与备注）、类型筛选、容量利用率展示、新建/编辑、删除与设为默认；首页冰箱卡片以默认冰箱接口为准排序。
- 冰箱详情页支持物品列表、搜索与分类筛选、新增/编辑/删除物品、部分/全部取出与批量取出（多选后全部取出）；物品表单支持按名称 AI 推荐分类、单位、存放位置与入库日期；Mock 数据会同步更新物品数量与容量利用率。
- 我的 Tab 已支持个人中心（用户信息、邮箱绑定状态）、个人资料（6 个预设头像即时更换；修改用户名后需重新登录）、账号邮箱绑定/修改与退出登录；个人中心顶部展示等级与经验进度，成就总览页展示等级、经验、冰鲜连续、保鲜评分与最近徽章，并提供徽章墙（全部徽章与解锁条件）、经验记录（分页流水）、月度报告（月份切换、评分概览、浪费与环保统计、首次查看发放经验）、成就设置（极简模式、自动保护冰鲜连续天数、保护触发通知）与保鲜评分详情（四维拆解与等级说明）入口；开启极简模式后个人中心隐藏成就相关内容，可在个人信息卡片恢复显示。
- 物品新增 / 取出与采购结算后会提示获得的经验、升级与徽章解锁。
- 我的 Tab 提供分类与单位管理页：自定义物品分类、单位分类与单位的新建 / 修改 / 删除，系统默认项只读。
- 首页展示每日小贴士（按日缓存，谜语类支持查看答案）；我的 Tab 提供关于系统页（系统信息、核心功能、更新日志、公告与联系方式）与数据中心（冰箱与物品概览、近 30 天出入库趋势、分类与新鲜度分布、保质期分布、容量利用率、临期预警）；成就总览页新增保鲜热力图（90 / 180 / 365 天每日评分）。
- 后端接口上下文路径为 `/api`，正式联调需通过已配置的 HTTPS 合法域名访问。

## 样式约定

- 设计令牌集中在 `app.wxss` 的 `page` 选择器下，取值与 Web 端 `frontend/src/styles/css-variables.scss` 保持一致（尺寸按 1px = 2rpx 换算）；页面样式只引用令牌，不写死颜色。
- 内容页背景使用 `--main-content-bg`，卡片使用 `--card-bg` + `--radius-lg` / `--radius-md` + `--shadow-sm`；认证页使用 `--gradient-page` 加细点纹理。
- 触屏规范：可点击控件高度不小于 72rpx（主按钮、输入框、选择器为 88rpx），列表行与卡片通过 `hover-class` 提供按压反馈，底部固定操作栏与弹层需预留 `env(safe-area-inset-bottom)`。
- 微信 `button` 组件自带宽度规则且优先级高于单类选择器：按钮需要撑满时写 `width: 100% !important`，固定宽度写具体数值加 `!important`，按内容收缩写 `width: auto !important`。
- 按钮里只有图标时用 flex 居中（`display: flex` + `align-items: center` + `justify-content: center` + `line-height: 1`），并让 `.iconfont` 继承按钮字号（`font-size: inherit`）；用 `line-height` 做基线居中时，字号不同的图标会整体偏下。图标与文字并排的按钮保持基线对齐，但图标墨迹比汉字矮，中心会偏高约 2rpx，用 `position: relative; top` 按实测微调。
- Tab 图标由 iconfont 字形渲染为 81×81 PNG（`home` / `fridge-line` / `cart` / `notification` / `user`，未选中 `#718096`、选中 `#42A5F5`）；这套图标是 12×12 像素网格风格，重绘时需按整数倍栅格（每格 6px）渲染并关闭抗锯齿，否则边缘发虚。
- 采购模块采用 Web 端 `PurchaseTaskView` 的信笺纸 + 书签 + 便利贴风格：列表页方案卡片为信笺纸便签、状态筛选为书签、操作为便利贴按钮，详情页为完整信笺纸卡片；相关令牌集中在 `app.wxss` 的「便签 / 信笺纸」分组，取值与 Web 端一致。
- 小程序目前只提供浅色主题。

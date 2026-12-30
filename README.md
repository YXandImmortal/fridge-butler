<div align="center">

<img src="frontend/src/assets/Logo.svg" alt="fridge-butler logo" width="120"/>

# 🧊 智鲜·引擎（Fridge Butler）

> **智能管理您的冰箱，让食材更新鲜**

[![Version](https://img.shields.io/badge/version-release%201.0.0-blue)](./CHANGELOG.md)
[![License](https://img.shields.io/badge/license-AGPL--3.0-green)](./LICENSE)
[![Status](https://img.shields.io/badge/status-Released-green)](https://github.com/YXandImmortal/fridge-butler)

🌐 **官方网站**：https://fridge-butler.top

</div>

---

## 🎉 正式发布

> **项目已完成架构重构并发布 1.0.0 正式版本，功能持续迭代中。**
>
> 部分配套文档（如详细使用手册、API 接口文档等）仍在完善中，敬请谅解。文档将在后续版本中逐步补齐。
>
> 如需获取使用权限，请发送邮件至：**yxandimmortal@qq.com**

---

## ✨ 项目简介

**智鲜·引擎（Fridge Butler）** 是一款面向个人与家庭的智能冰箱管理 Web 应用，致力于帮助用户轻松管理冰箱食材、追踪保质期、减少食物浪费。项目支持 **DeepSeek、通义千问与 OpenAI 大模型**，提供自然语言交互、智能推荐与自动化管家服务。

---

## 🚀 核心功能

### 📦 冰箱与物品管理
- 支持管理多台冰箱，覆盖单门、双门、三门、对开门、十字对开门、T 型三门、法式多门、日式多门等 **8 种常见冰箱类型**
- 食材入库、取出、变更全生命周期记录，操作可追溯
- 自定义物品分类与计量单位，灵活适配不同生活习惯

### 🤖 AI 智能管家（多模型可配置）
- **自然语言对话**：基于 SSE 流式输出，实现逐字打字机效果的实时交互体验
- **多会话管理**：支持新建、切换、删除会话，并自动恢复上次会话的历史消息
- **AI 冰箱创建向导**：通过聊天引导，6 步完成冰箱信息录入
- **AI 物品创建向导**：对话式添加食材，7 步收集名称、分类、数量单位、存放位置、日期与备注
- **智能菜谱推荐**：根据冰箱现有食材推荐菜谱，优先使用临期食材
- **热量计算**：基于食材清单自动估算总热量与营养成分
- **容量智能估算**：AI 估算冰箱空间利用率，辅助整理决策
- **物品字段智能推荐**：输入食材名称即可 AI 推荐分类、单位、存储位置与存放日期
- **模型与用量管理**：超级管理员可配置全局厂商、模型和加密密钥，查看请求次数及调用趋势

### 🛒 智能采购助手
- **三种方式制定采购方案**：手动创建、从个人模板快速创建、AI 智能推荐生成
- **个人模板**：采购任务可将方案另存为模板，模板支持整页编辑、复用与删除（最多 10 个）
- **采购任务管理**：以纸张便签形式展示待采购方案，支持修改、取消与完成
- **核对入库结算**：逐项核对计划与实际数量，一键完成采购到入库的闭环
- **场景化 AI 推荐**：支持日常补货与 baby-food / bbq / family-gathering / hotpot 等特殊场景
- **发送至邮箱**：待采购方案可一键发送到绑定邮箱，手机购物对照更方便

### 🎮 游戏化系统
- **等级与经验**：完成冰箱管理、采购、物品录入等行为获取 EXP，提升用户等级
- **徽章成就**：解锁「采购新手」、「派对策划师」、「连续冰鲜」等多样徽章
- **连续冰鲜（Streak）**：每日无过期食材即可累积连续天数，获得额外加成
- **新鲜度评分**：基于冰箱食材状态每日生成新鲜度评分，直观了解管理健康度
- **月度报告**：按月汇总食材消耗、浪费与采购数据，回顾管理成效
- **极简模式**：用户中心可隐藏成就面板与成就详情，只保留个人信息卡片

### 🔔 智能提醒与通知
- **临期/过期预警**：自动计算保质期，分 7 天 / 3 天 / 1 天 / 已过期多级提醒
- **容量预警**：冰箱利用率过高时自动推送通知
- **消息中心**：统一查看、筛选与管理所有系统通知

### 📬 每日冰箱报告邮件
- **每天一封冰箱管家便签**：每天 10:00 为已绑定邮箱的用户推送，以冰箱门便签的形式汇报已过期、今明两天与两三天内到期的食材，并附保鲜评分与物品管理 / 采购助手 / 数据中心入口
- **随时开关**：个人中心与小程序个人中心均可开关；邮件内附退订链接，点击即可关闭
- **可靠投递**：发送失败由补偿任务每 30 分钟重试，每个用户每天最多尝试 3 次；连续 3 天收件人无效时自动关闭开关，避免持续退信

### 📊 数据中心可视化
- 概览指标：冰箱数量、物品总件数、平均容量利用率、临期 / 过期预警
- 各冰箱物品数量对比、物品分类占比、新鲜度分布
- 近 30 天出入库趋势、保质期分布、冰箱容量利用率仪表盘与临期物品清单

### 🛡️ 超级管理员后台
- **仪表盘**：用户与请求概览、最近 15 天日志响应时间趋势（平均 / 最大）
- **系统健康**：整体状态、健康评分与各组件状态，支持 30 秒自动刷新
- **操作日志**：按条件筛选请求记录，查看耗时与详情
- **用户 / 通知 / 激活码 / 系统配置**：配套管理页面

### 🌗 其他亮点
- **每日小贴士**：AI 每日自动生成冰箱冷知识、实用技巧与趣味内容
- **浅色 / 深色主题**：一键切换，全站自适应
- **新手指引（Tour）**：基于 Element Plus Tour 的分步交互式引导，覆盖全部核心页面
- **落地页**：未登录访客看到产品介绍、核心功能与登录 / 注册入口
- **安全与权限**：基于 Spring Security + JWT 的认证授权体系，支持超级管理员后台

---

## 🛠️ 技术栈

| 层级 | 技术 |
|:---:|:---|
| **前端** | Vue 3 · TypeScript · Vite · Element Plus · Pinia · Vue Router · Axios · ECharts · SCSS · Orval |
| **后端** | Spring Boot 4 · Java 25 · Spring Security · Spring Data JPA · JWT · Flyway · SpringDoc |
| **AI** | DeepSeek · 通义千问 · OpenAI 兼容接口 · SSE 流式推送 |
| **数据库** | MySQL 8 |
| **构建工具** | Maven (后端) · npm (前端) |

### AI 管理配置

超级管理员可在后台「AI 配置」页选择全局厂商和模型、填写 API 密钥，并查看累计/今日/成功/失败请求次数及近 7 或 30 天趋势。保存后对新发起的 AI 请求生效。

首次通过页面保存加密密钥前，需要为后端设置 `AI_CONFIG_SECRET` 环境变量，其值必须是 Base64 编码的 32 字节随机密钥：

```bash
# Linux、macOS 或 Git Bash
openssl rand -base64 32
```

```powershell
# PowerShell
$bytes = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes); [Convert]::ToBase64String($bytes)
```

请安全备份该主密钥；更换或丢失后，已保存的密钥密文将无法解密，需要重新填写。尚未在后台保存配置时，系统继续兼容原有 `DEEPSEEK_API_KEY` 和 `deepseek.*` 配置。现有数据库启用本功能前，请执行 `database/migrations/20261027_add_ai_request_log.sql`。

### AI 提示词模板

所有 AI 提示词以 Markdown 模板文件为唯一来源，Java 代码中不再保留硬编码兜底提示词：

- **内置模板**：位于 `backend/src/main/resources/prompts/*.md`，共 14 个（10 个功能模板 + 4 个采购场景模板），文件名（不含扩展名）即模板 key。
- **外部覆盖**：通过环境变量 `AI_PROMPTS_DIR`（配置项 `ai.prompts.external-dir`）指定目录，目录中的同名 `.md` 会覆盖内置模板，未覆盖的 key 继续使用内置版本；外部文件修改后最多 60 秒自动生效，无需重启。
- **内置模板生效时机**：内置模板在应用启动时从 classpath 读取，修改后需要重新构建并重启服务。
- **必需模板自检**：启动时与每次刷新都会检查必需 key（10 个功能模板与全部场景模板），缺失时记录 ERROR 日志（仅在缺失集合变化时记录），应用照常启动；对应 AI 功能在调用时抛出业务异常并走各自的降级逻辑。

### 开发环境验证码开关

图形验证码默认开启。仅在 `dev` 环境进行本地自动化测试时，可在 `backend/.env` 中设置 `CAPTCHA_ENABLED=false` 并重启后端，随后登录和注册可固定填写四位 `TEST`，无需识别验证码图片。非 `dev` 环境即使配置为 `false` 也会强制校验，邮件验证码不受该开关影响。正常开发和生产部署请保持 `CAPTCHA_ENABLED=true`。

### 接口契约与前端 API 客户端（SpringDoc + Orval）

后端通过 SpringDoc 3.3.1 生成 OpenAPI 3 契约，前端通过 Orval 8.53.0 从入库快照离线生成 TypeScript 模型与类型化请求函数，契约快照与生成物均纳入版本控制：

- 契约快照：`frontend/openapi/openapi.json`
- 生成物目录：`frontend/src/api/generated/`（禁止手工修改）
- 运行配置：`frontend/orval.config.ts`；自定义 mutator：`frontend/src/api/orval-mutator.ts`

开发环境（`dev`）启动后端后可访问 `/api/v3/api-docs` 与 `/api/swagger-ui/index.html`；生产环境（`prod`）默认关闭文档端点，且安全配置不对文档路径匿名放行。

接口契约刷新流程：

1. 修改后端 Controller / DTO 后，在 `backend` 目录运行受控导出测试（使用 H2 内联属性，不依赖本地 MySQL、`.env`、邮件或外部 AI；未传 `openapi.export` 时只做断言、不写文件）：

   ```powershell
   .\mvnw.cmd -B -Dtest=OpenApiExportTest "-Dopenapi.export=../frontend/openapi/openapi.json" test
   ```

2. 在 `frontend` 目录重新生成客户端并验证：

   ```powershell
   npm run api:generate
   npm run type-check
   npm run build
   ```

3. 审阅并提交 `frontend/openapi/openapi.json` 与 `frontend/src/api/generated/` 的变更；提交后可运行 `npm run api:check` 检查快照与生成物是否同步。

约定与例外：

- 业务代码通过 `frontend/src/api/*.ts` 门面调用生成函数（门面保留既有导出函数名）；禁止新增绕过 API 层的裸 `request` URL 调用。`orval-mutator` 复用 `utils/request.ts` 的 Axios 实例与拦截器，直接返回后端统一 `Result` 包装对象，不再二次解包。
- `POST /ai/chat/stream`（SSE 流式聊天）与 `GET /captcha/generate`（验证码图片）通过 `@Hidden` 排除出 OpenAPI，前端保持手写实现；通知列表分页加载由业务层按需处理。
- 导出测试仅在传入 `-Dopenapi.export=<路径>` 时写入快照文件，常规 `mvn test` 不会改写契约快照。

---

## 📁 项目结构

```
fridge-butler/
├── backend/                 # Spring Boot 后端服务
│   ├── src/main/java/       # Java 源代码
│   ├── src/main/resources/  # 配置文件、prompts/*.md 提示词模板、db/migration/ Flyway 迁移脚本
│   └── pom.xml              # Maven 依赖管理
├── frontend/                # Vue 3 前端应用
│   ├── openapi/             # 后端导出的 OpenAPI 契约快照
│   ├── orval.config.ts      # Orval 客户端生成配置
│   ├── src/
│   │   ├── api/             # 接口门面（手写）与 generated/ 生成客户端
│   │   ├── components/      # 业务组件
│   │   ├── views/           # 页面视图
│   │   ├── router/          # 路由配置
│   │   ├── stores/          # Pinia 状态管理
│   │   └── styles/          # SCSS 全局样式
│   └── package.json
├── database/                # 数据库脚本
│   ├── fridge-butler-database.sql  # 初始化脚本
│   └── migrations/          # 现有数据库的增量升级脚本
├── docs/                    # 文档与资源
│   ├── screenshots/         # README 界面预览截图
│   ├── brand/               # 品牌 Logo 资源
│   └── database-naming-conventions.md
├── CHANGELOG.md             # 版本变更记录
└── LICENSE                  # AGPL-3.0 许可证
```

---

## 🖥️ 界面预览

| 预览 | 说明 |
|:---:|:---|
| ![用户首页](docs/screenshots/home.png) | **用户首页**：个性化欢迎、数据统计卡片、AI 聊天入口、今日小贴士 |
| ![冰箱列表](docs/screenshots/fridge-list.png) | **冰箱列表**：多冰箱管理、搜索筛选、物品数量与容量概览 |
| ![物品管理](docs/screenshots/item-manage.png) | **物品管理**：食材列表、筛选排序、批量取出、AI 帮我添加 |
| ![采购助手](docs/screenshots/purchase-plan.png) | **采购助手**：制定采购方案、AI 推荐、我的模板 |
| ![采购任务](docs/screenshots/purchase-task.png) | **采购任务**：便签式任务视图、发送至邮箱、另存为模板 |
| ![核对入库](docs/screenshots/purchase-check-in.png) | **核对入库**：逐项核对计划与实际数量并完成入库 |
| ![个人中心](docs/screenshots/gamification.png) | **个人中心 / 游戏化**：成就概览、徽章墙、连续冰鲜、保鲜评分、月度报告 |
| ![数据中心](docs/screenshots/data-center.png) | **数据中心**：多维度可视化图表 |
| ![AI 聊天](docs/screenshots/ai-chat.png) | **AI 聊天**：多会话管理、结构化卡片、快捷指令 |
| ![消息中心](docs/screenshots/notification.png) | **消息中心**：临期/过期/容量预警通知 |
| ![深色模式](docs/screenshots/dark-mode.png) | **深色模式**：全站深色主题适配 |
| ![落地页](docs/screenshots/landing.png) | **落地页**：产品介绍、核心功能与登录 / 注册入口 |

---

## 🚧 开发路线图

- [x] 基础冰箱与物品管理
- [x] AI 智能对话与意图识别
- [x] AI 向导式创建（冰箱 / 物品）
- [x] 消息通知与临期提醒
- [x] 数据中心可视化
- [x] 每日小贴士
- [x] 新手指引系统
- [x] 游戏化系统（等级、徽章、连续打卡、新鲜度评分、月度报告）
- [x] 智能采购助手（方案 / 任务 / 核对入库 / AI 推荐）
- [x] 物品字段 AI 推荐与批量取出
- [x] 多模型 AI 配置与调用用量统计（超级管理员）
- [x] OpenAPI 接口契约与类型化前端客户端（SpringDoc + Orval）
- [x] 落地页与明暗主题切换
- [x] 每日冰箱报告邮件推送与退订开关
- [ ] 📄 详细使用手册（内测期间逐步完善）
- [ ] 📄 API 接口说明文档（内测期间逐步完善，契约见 `frontend/openapi/`）
- [ ] 移动端响应式适配

---

## 🤝 获取使用权限

当前版本为 **正式版本（release 1.0.0）**，采用邀请制 / 激活码机制开放体验。

如果您对项目感兴趣，欢迎通过以下方式申请：

📧 **发送邮件至**：[yxandimmortal@qq.com](mailto:yxandimmortal@qq.com)

请在邮件中简要介绍您的使用场景，我们将在收到邮件后尽快为您开通权限。

---

## 📄 许可证

本项目采用 [GNU Affero General Public License v3.0 (AGPL-3.0)](./LICENSE) 开源许可证。

> 根据 AGPL-3.0 的要求，如果您将本项目的修改版本部署在可供公众访问的服务器上，您需要向该服务器的用户提供您修改后的源代码。

---

## 🙏 致谢

- [DeepSeek](https://deepseek.com/) — 提供 AI 大模型能力支持
- [Element Plus](https://element-plus.org/) — 优秀的 Vue 3 组件库
- [Spring Boot](https://spring.io/projects/spring-boot) — 强大的 Java 后端框架

---

<div align="center">

**Made with ❄️ by [YXandImmortal](https://github.com/YXandImmortal)**

</div>

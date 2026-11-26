# Agent Log（滚动热窗口）

> **维护规则**：本文件只保留近期热记录（控制在 **200 行以内**，历史记录只追加不改写），供新会话快速读取；具体要求见 [`AGENTS.md`](../AGENTS.md) 第 9 节。
> - **同次提交、零补录**：日志随当次改动在同一个 commit 中提交；不再写 `Commit: pending` 或追加手写 SHA 补录（Commit SHA 以 `git log` 为准）。
> - **简短记录**：每个可验证切片记一次改动原因、验证与跳过原因、新增风险；已有专项证据直接链接，可复用教训才提炼入 [`.ai/GOTCHAS.md`](GOTCHAS.md)，不为行数凑内容。
> - **历史冷归档**：Wave 0 ～ Wave 1 收口（2026-07-12 至 2026-10-21，共 3,804 行）已无损封存至 [`.ai/logs/2026-07-to-10-wave1.md`](logs/2026-07-to-10-wave1.md)。

> - 2026-10-21 的早期治理与验证记录原文迁入 [上下文治理冷归档](logs/2026-10-context-governance.md)。

> - 设置精修前的阶段记录原文迁入[阶段冷归档](logs/2026-10-settings-refinement-earlier.md)。

## 2026-10-27 · workspace-context-design（Type B：设计规划与 Skill 试用）

- **改动与大白话**：新增工作空间归属规划及两份独立示意文件，更新文档索引；此前前端难以看出组织归属和公开范围，现在用侧栏、个人资料与统一文案形成可审阅方案，正式接口和业务源码待独立 Type C 接入。
- **Skill 试用**：按用户指定仓库固定版本安装 landing-page-design、design-to-motion 到用户级 skills；采用前者的信息层级与完整状态方法，后者仅安装，详见[规划](../docs/01-规划与调研/工作空间归属与可见范围-设计规划.md)。
- **验证与门禁**：示意稿 JavaScript 语法、HTML ID/标签引用、无网络/存储引用及安装文件检查通过；DocAndScope PASS。未改正式业务代码，未跑 Maven、Python 业务测试或正式前端构建。
- **边界与风险**：浏览器桥不可用且备用通道拒绝 file 协议，未绕过；视觉/点击/窄屏均 SKIPPED，真实业务调用 0；示例不证明隔离效果，活动指针和 OpenSpec 保持。未暂存或提交，建议 `docs(前端): 规划工作空间归属与资料可见范围`。

## 2026-10-27 · workspace-context-visibility（Type C：正式接入）

- **改动与大白话**：新增服务端只读上下文并接入侧栏/资料，统一知识库可见范围；此前看不出组织且刷新丢资料，现在显示真实归属并区分加载/失败/长名，Token 轮换不清草稿，归属变化清会话重登（D1–D4）。
- **验证与门禁**：聚焦接口、完整 Maven/前端回归、含 vue-tsc 正式构建、DocAndScope 与 SensitiveLogs 均通过，结果和合成浏览器 13 项检查见[实施记录](../openspec/changes/workspace-context-visibility/implementation-review.md)。未改 Python 评测，未跑无关业务回归；OpenSpec CLI 不可用。
- **踩坑与风险**：单独注册 Mapper 的 SQL 测试未发现包路径漏出既有扫描范围，首次全仓失败后按原约定移包并完整重跑通过；窗口最小化使截图未取得，真实数据库/后端启动、provider、实体设备与逐像素外观未验，真实业务调用 0。旧热记录以原文块无损归档。
- **状态与提交**：按用户确认登记执行轨迹 USER_ACCEPTED，归档待处理；本 change 为 REVIEW_READY，未暂存、提交、push、部署或接受/归档，建议 `feat(工作空间): 展示账号归属并明确知识库可见范围`。

## 2026-10-27 · settings-modal-design（Type B：设置浮层规划）

- **改动与大白话**：新增两份规划/检查和三组 SVG/PNG，更新 docs 导航；现有设置只有主题与只读资料，现在把五类栏目、默认值、即时保存、存储失败和分步验收写成可审阅方案，尚未实现功能（D1–D5）。
- **Skill 与范围**：采用 better-layout 的分组/回流及 better-accessibility 的原生控件/焦点/减少动效规则；沿用浮层，保留默认同步、引用终态与工作空间上下文。活动任务仍待审，不建立第二活动 change。
- **验证与门禁**：三组静态图格式/尺寸/文字画布范围、实际查看、五组静态对比度、三份 Markdown 的 36 个相对链接与尾空白通过，DocAndScope PASS；结果见[规划检查](../docs/01-规划与调研/设置浮层扩展-规划检查.md)。
- **边界与提交**：初版缺字图标已改为向量并重新查看；静态稿不证明浏览器/IME/读屏/设备验收。仅设计工件，未跑 Maven/Python 业务测试或前端构建，真实业务调用 0；未暂存或提交，建议 `docs(前端): 规划五类设置浮层与本地偏好行为`。

## 2026-10-27 · settings-modal-preferences（Type C：五类设置正式接入）

- **改动与大白话**：接入 16 份前端生产/配置文件和 7 份测试/浏览器脚本；原来只能换主题，现在可以调整阅读、动效、发送键和来源初始展示，浏览器保存失败也能本次使用，重置只恢复自有偏好（D1–D5）。
- **验证与门禁**：最终前端 143/143、含 vue-tsc 正式构建、DocAndScope 与 SensitiveLogs PASS；26 组封闭浏览器、55 张截图及深浅实测对比度通过，六张审阅图/结果/指纹见[实施记录](../openspec/changes/settings-modal-preferences/implementation-review.md)。
- **修正与风险**：修复重复导入/旧 SSR 夹具，校正移动与失败状态的测试定位；新增控件边界 token，不借用浅色占位文字。主包大小警告保留；实体设备/读屏/真实页面缩放与业务未验，200% 文字回流不冒充页面缩放。
- **边界与提交**：5 次合成 ask、真实业务/出站 0，无后端或依赖变更，未跑无关 Maven/Python；按用户新实现请求切换活动项，前项工作空间保留待验收。本项 REVIEW_READY，未暂存、提交或接受/归档，建议 `feat(设置): 扩展五类浮层并接入本地阅读与问答偏好`。

## 2026-10-27 · settings-modal-preferences（Type B：下拉框视觉精修）

- **改动与大白话**：按用户截图反馈调整 4 份设置生产文件并适配 5 份检查脚本；原生菜单此前显示系统蓝条，现在复用既有 ElSelect，五处选择都有圆角、悬停底色、勾号与主题一致的菜单，保留原值/保存行为（D6）。
- **验证与门禁**：前端 143/143、含 vue-tsc 正式构建、34 项菜单专项和原 26 组设置回归通过，DocAndScope PASS；新增 36 张菜单截图，结果、边界与指纹见[精修记录](../openspec/changes/settings-modal-preferences/dropdown-review.md)。
- **修正与风险**：明确菜单挂在 dialog 内、按浮层空间换向限高，验证 Escape/Tab/缩窗/滚动；测试改点真实面板，不强点内部微小输入，区分同名 combobox/listbox。旧日志原文块无损归档；实体触屏/读屏/真实页面缩放仍未验证，既有包体警告保留。
- **边界与提交**：无新依赖/API/后端，真实业务/出站 0，跳过无关 Maven/Python；保留首版证据和所有既有改动，未暂存/提交/接受/归档，建议 `style(设置): 统一下拉菜单主题与选中交互`。

## 2026-10-27 · account-profile-editing（Type C：资料编辑事前提案）

- **改动与大白话**：新增 proposal/design/tasks/spec delta 四份提案并补导航；当前资料只读、旧页面仅演示，现按用户选择把头像、昵称和邮箱设计为有草稿/取消/真实保存的账号能力，登录名与组织保持只读（D1–D5）。
- **契约与范围**：规划自助身份接口、单事务/版本保存、受限图片与认证读取，头像存数据库且不进入认证查询；新接口和迁移尚未实现，现设置活动指针保留待审，未建立第二活动实现。
- **验证与门禁**：源码事实、四份提案结构/字段范围/相对链接及旧场景保留检查，DocAndScope PASS；仅文档，没有运行无关 Maven/Python/前端 build，真实业务/出站/实际数据库写入均为 0。
- **剩余与提交**：具体方案待用户确认，真实 MySQL 迁移/图片方向/设备与保存回读均未验证；邮箱不是已验证恢复凭据，未暂存、提交或接受/归档，建议 `docs(账户): 规划头像昵称邮箱编辑与保存契约`。

## 2026-10-27 · account-profile-editing（Type C：确认后实现）

- **改动与大白话**：用户“确认方案”后推进资料接口、身份上下文及设置浮层三个模块（D1–D5）；原来只能查看资料，现在头像、昵称、邮箱先预览，保存时用版本检查和事务一起写入，断线时保留草稿读回核对。原设置任务保留待验收。
- **验证与门禁**：完整 Maven 133 suites / 703 tests，0 失败、0 错误、22 跳过；最终聚焦 12 通过、1 MySQL 跳过；前端 146/146、含 vue-tsc build、资料浏览器 21 组、原设置 17 组和菜单 34 检查通过；DocAndScope 与 SensitiveLogs PASS（440 Java）。详见[实施记录](../openspec/changes/account-profile-editing/implementation-review.md)。
- **修正与边界**：裸 byte[] 的 MyBatis 返回值会误当集合，已使用 Blob 行对象并验证读回；修复保存/继续编辑后的焦点恢复，验证 JPEG 方向、SSE 持续及迟到头像清理。Docker 不可用，真实 MySQL 迁移与 Blob/事务未验；无实际账号/数据库写入、业务出站或 provider 调用，实体设备/跨浏览器未验。
- **状态与提交**：REVIEW_READY，未接受/归档；未暂存、提交或发布，建议 `feat(账户): 支持头像昵称邮箱编辑与事务保存`。本地证据位于忽略目录 `.tmp/account-profile-editing/`，不以合成刷新冒充真实跨设备持久化。

## 2026-10-28 · account-profile-editing（Type C：冲突草稿续编与收尾复验）

- **改动与大白话**：在既有结果核对区补齐“保留草稿，按最新版本继续编辑”；用户不必丢掉冲突草稿，也不会在核对后被自动重复提交。
- **验证与门禁**：资料浏览器 21 组、含 vue-tsc build、前端完整串行 146/146 通过；确认冲突前只有一次 PUT，用户手动保存后才出现第二次；DocAndScope/SensitiveLogs PASS。证据与一次既有轮询定时测试失败说明见[实施记录](../openspec/changes/account-profile-editing/implementation-review.md)。
- **边界与提交**：并行构建时的固定 100 ms 测试未等到终态，保留失败记录，未改轮询代码或放宽断言；MySQL/真实账号/设备缺口保持原记录。仍为 REVIEW_READY，未暂存、提交或发布。

## 2026-10-28 · account-profile-editing（Type B：头像保存失败与即时生效）

- **改动与大白话**：修复头像 mapper 参数、共享头像与账户浮层；原来生产 MyBatis-Plus 把 byte[] 当对象数组转换，导致整次保存 500，现用值对象绑定 BLOB。200 确认后头像与昵称立即更新，失败保留输入并简短提示重试，移除用户手动“草稿核对”流程（D6）。
- **复现与验证**：先在真实 Tomcat/生产配置/隔离 H2 复现 500，再验证修复；新增 HTTP 3 项通过，全仓 134 suites / 706 tests，0 失败/错误、22 跳过；前端 146/146、23 组 Chrome、含 vue-tsc build、SensitiveLogs/DocAndScope PASS。详见[保存修复记录](../openspec/changes/account-profile-editing/save-fix-review.md)。
- **陷阱与边界**：此前普通 MyBatis 与合成接口绕过生产参数处理器，不能证明真实保存；已补正确测试入口并记入 GOTCHAS。MySQL 容器仍不可用，未重启实际后端或修改实际账号；无业务出站。
- **提交状态**：保留原未提交改动，未暂存、提交或部署；建议 `fix(账户): 修复头像保存异常并让资料保存后立即生效`。

## 2026-10-28 · mcp-access-console（Type C：用户接受衔接与事前规划）

- **改动与大白话**：新增 MCP 四份 OpenSpec 文档与个人资料接受记录，同步旧状态、文档入口和唯一活动指针；原来 MCP 只能翻文档接入，现在先把独立页面、真实配置和分步协议检查写成可审阅方案，业务实现尚未开始（D1–D5）。
- **范围与授权**：按用户原话登记个人资料 USER_ACCEPTED，保留 MySQL/真实账号/设备缺口及待归档状态；新方案待确认，不执行工具或读取真实资源，不改默认关闭、Origin、本机限制、JWT 或 provider 契约。
- **验证与门禁**：8 requirements / 21 scenarios 的结构与场景覆盖、5 份新增 Markdown 的 16 个相对链接检查通过，DocAndScope PASS；活动指针 24 行、热日志 79 行。OpenSpec CLI 未在 PATH 发现，官方 CLI 校验 SKIPPED。纯文档，未跑无关 Maven/Python 业务测试或正式前端 build。
- **风险与提交**：协议检查拟限制为五请求/15 秒，默认 Origin 可能拒绝浏览器，真实链路与外部客户端尚未验证；本轮业务请求/数据库写入/provider/业务出站均为 0。未暂存、提交或发布，建议 `docs(MCP): 规划独立接入页与有界连接检查`。

## 2026-10-28 · mcp-access-console（Type C：接入页与协议检查实现）

- **改动与大白话**：用户确认后完成后端白名单配置接口、共用能力目录、独立接入页与协议适配器（D1–D5）；原来只能翻文档接入，现在可以看真实配置、复制占位模板并主动检查连接，配置开放和当次连接结果分开，失败不自动重试。
- **验证与门禁**：全仓 Maven 136 suites / 712 tests，0 失败/错误、22 跳过；前端 155/155、补强后 MCP 9/9、最终含 vue-tsc build、两主题十二尺寸及十一组浏览器交互通过，SensitiveLogs（448 Java）/DocAndScope PASS。证据与环境见[实施记录](../openspec/changes/mcp-access-console/implementation-review.md)。
- **修正与边界**：修正 ES2020 hasOwn 兼容、路由初稿布局和共享 fixture；真实 Tomcat/SDK/生产访问过滤器验证五步序列，业务依赖零调用。Ego 嵌套滚动/等待和额外截图问题如实记录；原生 200% 缩放、实体设备/读屏/跨浏览器未验。未改默认开关、Origin/local-only、JWT、provider 或依赖。
- **状态与提交**：REVIEW_READY，用户尚未接受；本轮实际服务检查、真实数据库写入/provider/业务出站均为 0，未跑无关 Python 业务测试或完整 C15 conformance，CLI 不可用。保留原文档改动，未暂存/提交/发布，建议 `feat(MCP): 增加接入页面与有界协议检查`。

## 2026-10-28 · mcp-access-console（Type C：客户端选择与专属接入 D6）

- **改动与大白话**：按用户新授权调整 3 份前端生产文件并加入 3 个本地 Logo 与许可；原来进页面先看技术诊断，现在先点接入、选择客户端，再复制专属配置或打开 Cursor 添加确认，原诊断收在高级区域，凭据仍只用本地环境变量。
- **验证与门禁**：前端完整 163/163、聚焦 17/17、最后一次含 vue-tsc 正式构建与 18 组浏览器通过，60 图已审阅代表图；DocAndScope PASS。截图/指纹、测试脚本和未验项见[客户端接入记录](../openspec/changes/mcp-access-console/client-onboarding-review.md)。后端未变，复用首版 Maven/协议证据，不跑无关 Maven/Python。
- **修正与边界**：暗色 Logo 的 scoped :global 初稿误让整页反色，审图后收窄完整选择器，并以 html filter=none/Logo 局部 filter 回归；移动夹具改等挂载而非隐藏侧栏可见。Ego 最小化无法截图后用现有隔离 Chrome；原生缩放/设备/读屏与实际客户端接入未验。
- **状态与提交**：REVIEW_READY，复制/打开只记待客户端验证，Cursor 安装意图在测试中被拦截；实际客户端安装、真实服务/model/provider/数据库写入/业务出站为 0，无新依赖或后端改动。保留先前改动，未暂存/提交/发布，建议 `feat(MCP): 增加客户端选择与专属接入引导`。

## 2026-10-28 · profile-sidebar-polish（Type B：头像读取修复与说明清理）

- **改动与大白话**：修改头像控制器、HTTP 回归及问答输入区三个文件；保存时显示的临时预览掩盖了重新读取返回 500 的缺陷，现让图片端点绕过 JSON 包装，首页不再堆放两行说明。
- **验证与门禁**：加入生产 Advice 后先复现 GET 500，修复后 HTTP 3/3、资料契约 7/7、前端 163/163 与含 vue-tsc build 通过；SensitiveLogs PASS（450 Java），DocAndScope 随当前交互切片统一执行。详见[实施记录](../openspec/changes/profile-sidebar-polish/implementation-review.md)。
- **风险与提交**：仅真实本地 Tomcat/隔离 H2 验证，实际 MySQL/账号/服务重启未验，无模型调用；未暂存或提交。用户随后确认继续交互方案，并明确 MCP 已验收。

## 2026-10-28 · profile-sidebar-polish（Type C：确认后实现 D1–D3）

- **改动与大白话**：两个前端模块改为点击头像圆框更换、角落小入口移除，以及拖动侧栏右边缘调整宽度；保留资料保存/取消，侧栏记住有效宽度并兼容折叠与移动抽屉。用户明确 MCP 已验收，登记接受记录并将活动指针切到当前 change。
- **验证与门禁**：最终前端串行 163/163、真实隔离 Chrome 26 组、含 vue-tsc build 通过；头像 Java HTTP/契约 10/10 通过，SensitiveLogs（450 Java）与 DocAndScope PASS；代表截图已审。证据、初稿测试失败及修正见[实施记录](../openspec/changes/profile-sidebar-polish/implementation-review.md)。
- **风险与提交**：实际后端未重启，实际 MySQL/账号/跨重启、设备/读屏与跨浏览器未验；无模型/provider/实际账号写入。当前 REVIEW_READY 待用户验收，未暂存、提交、push 或部署，建议 `fix(界面): 修复头像读回并精简头像与侧栏交互`。

## 2026-10-28 · document-source-reader（Type C：事前提案）

- **改动与大白话**：新增四份 OpenSpec 提案并补文档导航；当前只能反复展开同一短片段且不能读文件，现按用户选择规划解析正文阅读、精确命中块高亮与旧文档分块降级，尚未实现（D1–D4）。
- **事实与范围**：确认原文件成功后清理、rawContent 未持久化、引用 offset 为 -1、语义块坐标可能偏移，重复记录可能无自有块；引用紧凑布局与真实历史续聊列为后续独立变更，不解禁输入框冒充多轮上下文。
- **验证与门禁**：四文件结构、4 requirements / 13 scenarios、10 个相对链接及尾空白检查通过，DocAndScope PASS；只读复核补齐删除后迟到快照防复活及独立事务约束。OpenSpec CLI 不在 PATH，官方校验跳过。仅提案，未跑无关 Maven/Python 业务测试或前端 build，真实数据库/业务/provider 调用为 0。
- **风险与提交**：具体方案与活动切换待用户确认；profile-sidebar-polish 保持 REVIEW_READY，未自动接受/归档。原版阅读、历史全文补齐和真实环境验收不在已实现事实中；未暂存或提交，建议 `docs(阅读器): 规划文档正文阅读与引用片段定位`。

## 2026-10-28 · document-source-reader（Type C：批准后实现 D1–D4）

- **改动与大白话**：后端阅读/索引存储与前端共用抽屉两个模块共 27 份源码、迁移、测试及预览文件；原来只能展开摘要，现在文件与引用都能读正文并定位真实命中块，新文档保存正文/分页，旧文档明确分块降级，不猜全文位置。
- **验证与门禁**：最终全仓 Maven 137 suites / 724 tests，0 失败/错误、22 跳过；前端串行 170/170、含 vue-tsc 正式 build、SensitiveLogs（461 Java）与 DocAndScope PASS。浏览器两主题/1440px/320px、长文分页、引用、历史、草稿/滚动/焦点与 XSS 通过，证据见[实施记录](../openspec/changes/document-source-reader/implementation-review.md)。
- **修正与风险**：修正真实滚动容器和 inert/关闭焦点顺序，按 JSON 转义计限额，预存正文页避免重复搬运全文；保留旧夹具、H2 审计列和重复文档缺标题的失败及完整重跑记录。MySQL、实际服务重启、原版版式、实体设备/读屏/原生缩放未验；真实 provider/账号/知识库写入为 0，仅 1 次合成 ask。
- **范围与提交**：按用户原话接受头像与侧栏，原证据缺口保留并待归档；本项 REVIEW_READY 待用户验收，Agent 负责同次提交代码及本记录。第二、三项未实施，未 push、部署或自动接受/归档。

## 2026-10-29 · document-source-reader（Type C：验收反馈 D6）

- **改动与大白话**：后端只读目录与前端阅读器共 8 份生产/测试/预览文件；此前不知道读到第几页，引用又会重复显示一次命中块，现在按真实页边界显示当前/总数，引用进入真实所在页并只在正文内高亮一次。
- **验证与门禁**：Java 阅读器聚焦 14/14、前端完整 173/173（阅读器 10/10）、含 vue-tsc 正式 build、SensitiveLogs（461 Java）和 DocAndScope PASS；79 块四页、字节提前分页、稀疏索引、正文页及两主题/窄屏浏览器通过，见[本轮记录](../openspec/changes/document-source-reader/pagination-review.md)。未改变索引/provider，未重复全仓 Maven 或无关 Python 测试；官方 OpenSpec CLI 不可用。
- **边界与风险**：用户确认是更新前上传的旧文档，缺少正文不能无损还原；本轮不补传或重建，真实调用/上传/数据库写入及合成 ask 均为 0。旧分块文档首次打开多做一次有界批次的线性扫描；本轮未做实际服务联调、设备/读屏未验。
- **状态与提交**：本项仍 REVIEW_READY，未把“已试用”登记为接受；沿用用户 commit 授权，同次提交本轮代码与日志，不 push、部署或归档，不接管后续两项。

## 2026-10-29 · document-text-backfill（Type C：下一切片规划）

- **改动与大白话**：新增四份正文补齐提案及上一项接受记录，共调整 12 份规划/治理文档；旧文档缺正文不能靠切块无损拼回，现规划用户主动提供文件、严格核对解析文本指纹后仅补快照和分页（D1–D5），尚未实现。
- **验收与范围**：按用户“上一轮验收已完成”登记阅读器及 D6 已接受待归档，原真实环境缺口保留；唯一活动指针切至本项 PROPOSAL_READY。拟采用现有读写权限、10 MiB 源文件/8 MiB 正文、每进程单解析、明确失败及原子幂等保存，不重建索引或改变历史。
- **验证与门禁**：四文件结构、5 requirements / 13 GIVEN-WHEN-THEN scenarios、活动指针 25 行检查、OpenSpec CLI validate --strict 及 DocAndScope 均 PASS。本轮仅文档，未重复 Maven、前端 build 或浏览器业务测试；真实数据库/上传/provider 调用为 0。
- **风险与提交**：历史指纹缺失或解析器输出变化会拒绝补齐；相同解析文本可来自不同二进制文件，60 秒客户端超时不等于服务器取消。沿用 commit 授权，同次提交规划与本记录；实现待提案确认，正式归档、push 和部署未执行。

## 2026-10-29 · document-text-backfill（Type C：完整文本阅读与缺失正文恢复）

- **改动与大白话**：补充双入口完整文本阅读范围，新增后端补齐接口/事务服务及共用阅读器入口；新文档继续自动保存解析文本，缺失正文时用户提供对应文件，核对原正文指纹后只补全文和分页，原索引与引用继续使用（D0–D5）。
- **验证与门禁**：全仓 Maven 138 suites / 746 tests，0 失败/错误、22 跳过；前端 178/178（阅读器 15/15）、含 vue-tsc build、SensitiveLogs（463 Java）与 DocAndScope PASS。合成文件真实解析/隔离事务和封闭浏览器分开验证，证据与失败修正见[实施记录](../openspec/changes/document-text-backfill/implementation-review.md)。
- **踩坑与边界**：补齐请求禁止认证自动重放，未知结果先 GET；限流按本功能与 tenant/user 单独计数。原型仍受 10 MiB 文件/8 MiB 正文和解析器执行边界限制；真实 MySQL、运行服务、用户文件和设备未验，真实 provider 调用 0。
- **状态与提交**：REVIEW_READY · USER_ACCEPTANCE_PENDING；沿用 commit 授权，同次提交本项文件及记录，未 push、部署或正式归档，活动指针保留本项等待试用。

## 2026-10-29 · document-text-backfill（Type C：D6 Markdown 阅读与引用恢复）

- **改动与大白话**：修改文档处理/快照/阅读器及来源卡片；原先 Markdown 为检索去掉格式，阅读时挤成一片，现在单独保留阅读源码，展示标题、列表、代码与表格，旧文档核验文件后可恢复排版，索引继续沿用（D6）。引用定位失败时重新确认同一文档可读，再从头打开。
- **验证与门禁**：全仓 Maven 140 suites / 755 tests，0 失败/错误、22 跳过；前端 181/181（阅读器 18/18）、vue-tsc 正式 build、SensitiveLogs（465 Java）和 DocAndScope PASS。浏览器实际点击、320 CSS px 表格、格式恢复、源映射高亮与失败修正见[验证记录](../openspec/changes/document-text-backfill/markdown-reading-review.md)。
- **踩坑与风险**：rawContent 不是 Markdown 源码，已记入 GOTCHAS；源码版本与索引指纹分开，读取竞争明确 409，页内锚点不触发主路由。未观察用户那次实际引用请求状态；真实 MySQL/服务重启/用户文件/设备未验，真实 provider 调用 0。
- **状态与提交**：REVIEW_READY · USER_ACCEPTANCE_PENDING；沿用 commit 授权，同次提交本轮实现和记录；未 push、部署或接受/归档。旧文档需提供对应文件恢复格式，当前活动指针继续保留。

## 2026-10-30 · document-text-backfill（Type C：D7 Mermaid 规划）

- **改动与大白话**：补充 OpenSpec 四份文档与活动状态；本地样例确有 Mermaid 流程图，当前阅读器只生成安全代码块，缺少绘图库，不把它误称为上传识别丢失。拟增加本地流程图、源码回退和独立滚动（D7）。
- **验证与门禁**：只读核对 fenced block、renderer 与依赖，查询 Mermaid 官方 Usage/配置/Flowchart 文档；9 requirements / 21 scenarios 结构与 DocAndScope PASS。本轮仅规划，未安装依赖、修改业务源码或重复 Maven/前端构建。
- **边界与风险**：mermaid/dompurify 新依赖和绘图范围待确认，样例尚未由实际引擎解析验证。图形内容不出站、模型/provider 调用 0；D6 仍待整体验收，不修改学习文档，push/部署/归档未执行。
- **提交状态**：沿用 commit 授权，同次提交规划与本记录；当前为 D7_PROPOSAL_READY，确认后再安装和实现，保留原活动指针。

## 2026-11-01 · github-readme（Type B：仓库公开介绍）

- **改动与大白话**：重写根 README 并追加本记录，共 2 份文档；原首页主要罗列早期接口，现在先解释项目用途，再展示混合检索、引用阅读、任务恢复和评测，并补充架构图、本地合成界面截图与启动步骤。
- **事实与边界**：对照当前代码、基础配置、数据集 manifest、门禁 profile 和接受记录，区分已实现、待真实环境验证与仅规划能力；不把检索门禁、合成截图或默认关闭的扩展包装成生产质量。
- **验证与门禁**：README 本地锚点、代码围栏和截图 tracked 路径检查通过，DocAndScope PASS；改为 npm ci，移除过时删锁建议，说明启动脚本占用端口时的实际行为。
- **跳过与风险**：仅文档变更，不重复 Maven/Python/前端业务测试，不启动实际服务或调用 provider；本轮未重做全新环境启动与 GitHub 页面渲染验证，模型可用性取决于实际服务。
- **提交与同步授权**：用户随后明确要求同步 GitHub，并确认连同本地领先的 7 个既有提交一起推送；本次提交包含 README 和本记录，远端 Description 按交付文案更新，不改变阅读器 change 的验收或活动状态。

## 2026-11-01 · github-demo-media（Type B：README 图示与真实演示）

- **改动与大白话**：README 新增视频入口、8 张真实界面截图及两张流程图，并保存虚构资料与[演示说明](../docs/assets/demo-20261101/README.md)；读者可以先看 2 分 50 秒演示，再按图理解索引、阅读和流式终态。
- **真实执行**：用户批准 1 份 ≤8 KiB 虚构文档、最多 3 次问答/8 次 Embedding/3 次生成；实际新建专用知识库、上传 1053 字节文档，完成 1 次同步与 2 次流式问答、引用和文件阅读、轨迹、历史及反馈读回，最后退出登录。模型与出站范围、留存数据见演示说明。
- **验证与门禁**：H.264 成片完整解码 2040 帧/170 秒并按章节审图，8 张截图与本地链接/锚点检查通过，DocAndScope PASS；仅新增展示素材和文档，不重复 Maven/Python/前端构建，没有业务源码或依赖改动。
- **踩坑与风险**：记录了 MCP 接入信息读取失败，客户端安装/握手/工具未验；没有把样例的“未提供价格”当作完整拒答验收。个人历史隐藏或剪去，凭据未导出；数据、未验项和媒体规格集中在演示说明，不改变当前 change 的接受状态。
- **提交状态**：沿用本轮 GitHub 文档同步授权，计划同次提交上述文档、媒体与本记录；不推送未列入本次范围的内容，不部署或触发额外模型调用。

## 2026-11-06 · collaboration-rules（Type B：协作规则合并）

- [AGENTS.md](../AGENTS.md) 原来说明了任务怎么分级。本次补齐开发和学习怎么切换、哪些取舍由用户选择、Type C 怎么审阅短摘要，以及完成后怎么用三行交付。
- Type C 用原有的人话导读呈现三行摘要，按需补充风险和提交信息。授权、真实外调和验证继续按 RAG 的对应规则执行。
- `DocAndScope` 通过，并手动核对了四条规则和差异范围。本次只改治理文档，跳过业务测试。
- 阅读器 D7 正在等实现确认。本轮单独做治理维护，在已有日志之后追加本记录，由用户手动提交。

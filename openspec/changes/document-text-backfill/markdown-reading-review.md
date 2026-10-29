# D6 · Markdown 阅读与引用恢复验证

状态：`REVIEW_READY · USER_ACCEPTANCE_PENDING`。2026-10-29 用户反馈新文档可读但排版混乱，问答引用不能打开，授权优先优化。设计与边界见[设计 D6](design.md#d6-markdown-阅读排版与失效引用恢复)，此前纯文本补齐证据保留在[首轮记录](implementation-review.md)。

## 改前与改后

MarkdownParser 原先为检索提取纯文本，去掉格式并合并段落；阅读器直接显示该文本，无法还原标题与表格。本轮保持原 parse、contentHash、分块输入和向量契约不变，在 ProcessResult 附带阅读源码，通过共用 captureText 传递给正常索引、恢复收尾及重复上传的快照保存路径。复用既有表，format=1 保留解析文本，format=2 保存 Markdown 阅读源码，无迁移和新依赖。

新 Markdown 正文显示标题、段落、强调、列表、引用、链接、表格与代码，提供阅读/源码切换。正文使用 1rem、限宽与分层间距；表格和代码独立横向滚动。HTML 只显示文字，图片只显示说明，不发起图片加载；Mermaid 保留为代码。页内标题锚点只在抽屉中滚动及聚焦，不改变主路由，跨页目标明确提示。

旧 Markdown 已丢失的格式无法猜回。阅读器提供“恢复 Markdown 排版”，仅在 READ/WRITE、版本、严格原解析文本指纹和快照完整性均通过时，将正常纯文本快照原子升级为 Markdown。任何写页失败均恢复原快照和分页，已有 Markdown 和损坏快照不覆盖；不创建索引任务或调用 provider。

引用仍先核对真实 chunk，再按与旧解析器完全一致的 AST 叶子投影映射到源码。阅读模式高亮对应段落/表格行/代码块，源码模式保留源区间高亮。无法映射时保留独立命中块。定位请求失败会复核同一文档当前权限，仍可读则从头打开并提示；401/403、删除及复核失败继续清空。来源按钮并入卡片操作区，统一字体、图标与点击区域。

本轮没有观察用户实际那次引用请求的 HTTP 状态，因此不能把“focus 404”断言为截图故障的唯一根因。已确认的缺陷是旧实现把任意 focus 错误都当成整篇文档不可读；本轮修复并验证这一失败路径，也验证正常引用实际点击能够打开。

## 本地验证结果

- 全仓 Maven：140 suites / 755 tests，0 failures / errors，22 skipped。跳过项依原测试环境条件，不能视作真实 MySQL、Docker 或 provider 通过。
- 新增 MarkdownReadingSourceTest 3 项，验证源码保留、与既有解析器逐字一致的投影、原 chunk 输入/hash 不变、重复处理仍携带源码、块边界分页、超长块源码回退及 emoji 完整性。
- 新增 MarkdownDocumentReaderTest 6 项，使用生产 MyBatis-Plus、真实 V15 表与隔离 H2/Spring 事务，验证源码保存/全文遍历/实际引用源区间、旧文档格式升级且 Document/分块/任务不变、错误文件拒绝、巨型代码块完整回读、升级写页失败回滚原数据，以及 metadata/content 间版本被替换时 info/focus 明确返回 409。已有索引、恢复、删除、权限和正文补齐回归通过。
- 前端完整串行 181/181；阅读器 18/18。验证普通及失效引用、重新鉴权仍拒绝、完整 Markdown/表格/代码、HTML/恶意链接/远程图片安全、版本不匹配不高亮、阅读/源码切换、超长块回退和旧 Markdown 恢复入口。正式 FrontendBuild（vue-tsc + Vite）PASS，既有主包超过 500 kB 警告保留。
- 使用 ego-browser 的封闭合成预览实际点击知识库与 ChatPanel 引用按钮，验证标题/表格/代码、源码切换、相关段落高亮、位置失效仍从头阅读且无错误高亮、旧 Markdown 恢复表单、页内锚点不关闭阅读器。实测 320 CSS px 浅色界面无页面/抽屉横向溢出，表格自身可横向滚动。图片数为 0，脚本未执行。结果见[浏览器记录](evidence/markdown-browser.json)。
- 已实际查看[深色文章](evidence/markdown-dark-desktop.png)、[浅色窄屏表格](evidence/markdown-light-mobile.png)和[引用定位](evidence/markdown-citation-desktop.png)。预览不代理实际后端，未知业务接口拒绝；浏览器表单与后端真实解析/事务分别验证，不能当作真实数据库端到端验收。
- SensitiveLogs PASS（465 Java）；DocAndScope PASS。OpenSpec CLI 仍未在 PATH 可用，未新增工具或依赖，官方校验跳过；本地核对 8 requirements / 18 scenarios 的结构、完整 GIVEN/WHEN/THEN 与相对文件链接。

## 初稿失败与修正

旧测试预期所有已有 Markdown 都返回 ALREADY_PRESENT、快照只存纯文本；D6 新契约要求明确格式恢复入口并保存源码，已更新这些断言，同时保留 Document/分块/任务不变的断言。新增长文夹具最初不足 16,384 字符，无法验证中间页定位，增加合成段落后保留“引用必须在后页”的断言。首次正式 build 拒绝未使用的 renderer 参数，已修正并正式重跑。

只读复审发现读取源码时版本竞争可能返回 null，以及默认 Markdown 标题缺锚点会导致点击改变路由关闭抽屉；均已修复，分别由 Java 竞争测试与实际浏览器验证。浏览器组件热更新曾关闭当前抽屉，使一次文件选择未执行；重新打开后完成恢复验证，没有向真实服务重传文件。

## 成本与未验边界

模型、embedding、rerank、Judge 和真实 provider 调用均为 0。仅使用本地合成文件和隔离数据库，没有操作用户真实知识库、恢复用户原文件或重启实际后端。当前运行服务需要加载新后端与前端后才具备 D6；已经保存的去格式文本不会自动变回 Markdown，需要提供对应文件恢复排版。

正文仍受 8 MiB UTF-8 限制，恢复文件受 10 MiB 限制。Markdown 目录最多读取并解析这份有界源码，普通翻页仍只读单页；无法完整容纳的超长块按源码显示。阅读高亮是相关可见块，不承诺逐字符排版高亮。跨页标题锚点、远程图片、Mermaid 绘图、PDF/Word 原版式与损坏快照修复不在本次范围。真实 MySQL、实际服务、用户文件、实体设备、读屏和跨浏览器仍待验证。

沿用 commit 授权提交本轮实现和日志；未 push、部署、正式归档或登记用户接受，活动指针保留本项等待试用。

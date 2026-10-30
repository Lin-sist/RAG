## ADDED Requirements

### Requirement: Local Mermaid Flowchart Rendering

D7 确认并实施后，阅读器 SHALL 对完整 mermaid fenced block 中的 flowchart/graph 使用本地打包引擎生成图形，提供图形/源码切换、适应宽度/原始尺寸和局部滚动。MUST NOT 发送文档到 CDN、在线绘图服务或模型 provider，MUST NOT 改变原文、索引或引用坐标。当前 D7 仅提案，D6 继续按代码展示。

图形输入 SHALL 受字符、边数及每页图数量限制；跨页截断、不支持类型、语法或加载失败 SHALL 保留源码并明确说明，MUST NOT 阻断正文。输出 SVG MUST 净化，禁用 HTML 标签、脚本、交互绑定、配置覆盖、外部图片/链接和自定义样式。迟到绘图结果 MUST 受身份/文档/版本/页码及生命周期隔离。

#### Scenario: 本地流程图与引用
- GIVEN 完整、范围内的 flowchart/graph 源码且 D7 已确认并实现
- WHEN 用户从知识库或引用打开文档
- THEN 本地展示图形且可查看源码，引用命中时高亮图块，正文仍可继续阅读，不重建索引或外传源码

#### Scenario: 无法渲染和安全限制
- GIVEN 源码跨页、不支持、超限、解析失败或包含被禁用的配置/交互/资源能力
- WHEN 阅读器处理该块
- THEN 保留可读源码并显示固定原因，不发布未经净化的 SVG，不影响其他正文或发出隐藏外部请求

#### Scenario: 关闭、切换与主题变化
- GIVEN 渲染尚未结束或用户改变主题
- WHEN 关闭抽屉、切文档/版本/页码/身份或重绘
- THEN 旧结果不污染新目标，正常图形适配当前主题且控件可用键盘操作

### Requirement: Safe Markdown Reading Without Reindexing

系统 SHALL 为 Markdown 文档单独保留阅读源码，保持既有检索解析文本、contentHash、分块及向量不变。阅读器 SHALL 安全展示标题、段落、列表、引用、强调、链接、代码和表格，提供源码切换；MUST NOT 执行 HTML、加载远程图片或执行 Mermaid。分页 SHALL 优先使用顶层块边界，超长块相关页明确按源码降级，不丢失内容。已存纯文本 Markdown SHALL 允许在原权限、指纹、事务和限额约束下主动恢复格式，不覆盖已有 Markdown 或损坏快照。

#### Scenario: 新上传与恢复排版
- GIVEN 新上传 Markdown 或旧 Markdown 仅有正常纯文本快照
- WHEN 保存源码或用户提供文本指纹匹配的文件恢复格式
- THEN 阅读器展示保留结构的 Markdown 和表格，原索引及引用身份保持，超长块相关页明确回退源码

#### Scenario: 安全渲染与引用高亮
- GIVEN 源码包含 HTML、恶意链接、图片及经过核验的引用区间
- WHEN 阅读或切换源码
- THEN 不执行内容或自动加载资源，仅高亮实际映射的相关可见块；无法映射时展示独立命中块，不猜位置

### Requirement: Readable Document Survives Unavailable Citation Focus

引用位置读取失败时系统 SHALL 在同一身份和同一文档上重新核验读取权限；仍可读时 SHALL 从头展示文档并说明定位不可用，MUST NOT 猜测高亮。401/403 或复核失败 MUST 清空旧内容，MUST NOT 根据文件名替换文档。

#### Scenario: 位置失效但文档仍可读
- GIVEN 引用 focus 返回 404 或暂时性错误且文档复核可读
- WHEN 用户打开该引用
- THEN 阅读器从头展示同一文档并提示，用户仍可翻页，不重放问答

#### Scenario: 删除或权限失效
- GIVEN 定位或文档复核确认身份失效、无读取权限或文档删除
- WHEN 旧响应到达
- THEN 保持拒绝并清除内容，不降级暴露正文

### Requirement: Retained Text And Two Reader Entry Points

新文档 SHALL 沿用既有自动正文快照，用户无需再次提供文件即可阅读成功保存的完整解析文本。知识库入口 MUST 从头阅读，引用入口 MUST 优先使用已验证的命中位置并高亮，用户 SHALL 能继续阅读正文其余部分。缺少正文的已完成文档 SHALL 可按本项规则主动补齐；超限和保存失败 MUST 明确降级，不宣称分块就是完整正文。本项 MUST NOT 长期保留源文件或改变索引失败隔离。

#### Scenario: 新文档与缺失正文恢复
- GIVEN 新文档完成索引，或某已完成文档没有正文快照
- WHEN 用户从知识库或引用打开阅读器
- THEN 已保存正文直接按对应起点阅读；缺失时说明原因并按权限提供补齐，补齐后沿用原文档及引用，能继续翻页至末尾

### Requirement: Authorized Legacy Text Backfill

系统 SHALL 为有当前知识库 READ 和 WRITE 权限的用户提供旧文档正文补齐能力查询和主动单文件提交。所有请求 MUST 使用服务端 tenant 身份，核验 document 属于该 KB 且状态为 COMPLETED；公共可读 MUST NOT 视为可写。仅允许补齐缺失正文，或按 Safe Markdown Reading Without Reindexing 核验后升级正常 Markdown 纯文本快照，不改变现有读取接口的只读语义。

#### Scenario: 可写用户主动补齐
- GIVEN 当前用户可读写该知识库且文档缺少快照、具有有效内容身份
- WHEN 用户选取文件并明确提交
- THEN 后端受理本项专用解析流程，选择尚未提交时不上传文件

#### Scenario: 只读与资源错配
- GIVEN 用户只有读取权限，或请求跨租户、文档不属于 KB、目标不可读
- WHEN 查询能力或提交补齐
- THEN 已授权只读用户得到 READ_ONLY 且不能写入，其他错配沿用拒绝/缺失语义，不泄露内容或元数据

### Requirement: Strict Parsed Text Identity For Backfill

系统 MUST 直接使用文档既有类型对应的解析器，核对未经归一化的完整输出之 UTF-8 SHA-256 与已存 contentHash 严格一致。MUST NOT 以文件名、相似度、分块拼接或源字节指纹代替解析文本身份，MUST NOT 调用 DocumentProcessor.process。缺失可靠指纹时 SHALL 拒绝补齐。

#### Scenario: 同名不同内容与缺指纹
- GIVEN 文件名相同但解析文本不同，或旧记录没有有效 contentHash
- WHEN 请求补齐
- THEN 明确返回身份不匹配或身份不可用，快照和索引均不变

#### Scenario: 二进制不同但解析文本相同
- GIVEN 文件重新打包后字节不同，但对应解析器输出与原 contentHash 严格相同
- WHEN 提交有效文件
- THEN 可以补齐解析正文，不宣称恢复同一二进制原件或原始版式

#### Scenario: 解析器输出变化
- GIVEN 原文件在当前解析器下输出与历史 contentHash 不同
- WHEN 请求补齐
- THEN 拒绝，不调整解析器、旧指纹或分块来强制通过

### Requirement: Atomic Missing Snapshot Publication

系统 SHALL 在解析完成后以短事务重新校验权限、文档归属、未删除、COMPLETED、expectedRevision 及原内容身份，再使用文档行锁原子插入缺失快照和全部页面。正文沿用 8 MiB UTF-8、真实 UTF-16 分页和代理对边界规则。手工补齐 MUST 返回明确结果，不把静默跳过视为成功。

#### Scenario: 正常保存与重复并发
- GIVEN 文本严格匹配且文档状态未变
- WHEN 一个或多个请求补齐同一文档
- THEN 只形成一份完整快照和页面，返回 FILLED 或经核验的 ALREADY_PRESENT；仅正常 Markdown 纯文本格式恢复可原子升级，其他已有正文不覆盖

#### Scenario: 写页失败与异常旧快照
- GIVEN 任一页写入失败，或已有快照/页面不完整或内容身份冲突
- WHEN 执行保存
- THEN 新事务全部回滚或明确拒绝冲突，不发布半篇正文，不自动修复或覆盖

#### Scenario: 删除、失权或版本变化
- GIVEN 文件解析期间目标被删除、权限失效或文档版本/状态/内容身份改变
- WHEN 保存事务复核
- THEN 拒绝迟到保存；保存先完成时既有删除流程可清除两表，不复活已删除文档

### Requirement: Bounded Parse Only Backfill Lifecycle

源文件 MUST 实际不超过 10 MiB，类型 MUST 对应目标文档已有解析格式，解析正文 MUST 不超过 8 MiB UTF-8。每用户提交 SHALL 限为每分钟 5 次，每进程 SHALL 最多一个本项解析且繁忙不排队。上传仅到当前 RAG 后端，MUST NOT 长期保留源文件、创建索引任务或触发 ask、embedding、rerank、Judge 和其他 provider。

#### Scenario: 大小、空输入、格式与忙碌
- GIVEN 源文件/正文超限、输入为空、扩展名不符、解析失败或并发繁忙
- WHEN 请求补齐
- THEN 使用明确有界错误响应，释放解析许可并保留原阅读能力，不静默截断

#### Scenario: 零索引副作用
- GIVEN 补齐成功、失败或重复提交
- WHEN 比较补齐前后数据与调用
- THEN 仅允许新增正文快照及页面，或原子升级经过核验的正常 Markdown 纯文本快照；文档身份与状态、分块、向量、关键词、任务、输入清理、KB 统计及问答历史均不变，模型调用为 0

#### Scenario: 网络中断与临时资源
- GIVEN 提交后浏览器取消等待、关闭或超时
- WHEN 服务端可能已完成保存
- THEN 界面说明结果待确认，先回读能力和正文，不自动重传或声称事务已取消；源文件不进入持久输入仓，multipart 临时资源按请求清理

### Requirement: Backfill Reader Recovery And Isolation

补齐后阅读器 SHALL 刷新同一文档的正文、真实页目录和既有引用 focus，沿用已核验的纯文本高亮规则。MUST 保留原页面、消息、草稿和滚动，隔离切文档/KB/身份后的迟到响应。正文、路径、指纹、文件名和凭证 MUST NOT 出现在普通日志中；所有响应 MUST no-store。

#### Scenario: 两入口成功回读
- GIVEN 用户从知识库或引用打开缺正文的文档
- WHEN 补齐成功并逐页阅读
- THEN 展示完整解析输出与真实当前/总页数，引用仍核验原 chunk；映射歧义沿用独立命中块，不猜坐标

#### Scenario: 失败和目标切换
- GIVEN 补齐失败，或处理中切换目标、关闭、卸载或切换身份
- WHEN 旧响应到达
- THEN 失败可继续读原分块，旧结果不污染新目标，关闭后保留聊天状态和入口焦点，不重放问答

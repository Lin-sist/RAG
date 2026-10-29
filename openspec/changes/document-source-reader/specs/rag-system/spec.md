## ADDED Requirements

### Requirement: Authenticated Shared Document Text Reader

系统 SHALL 为知识库文档与问答引用提供共用只读阅读器。所有读取 MUST 使用服务端 tenant 身份，校验 KB 阅读权限、document 属于该 KB、chunk 属于该 document。接口 MUST 有界分页，不暴露文件路径，不触发索引、检索或外部 provider。

#### Scenario: 两入口一致
- GIVEN 用户可读知识库，引用有有效 documentId/chunkId
- WHEN 分别从文件标题和引用打开阅读器
- THEN 两入口展示同一文档，引用另外定位实际目标块，不触发 ask 或索引

#### Scenario: 资源错配
- GIVEN 请求跨租户、无阅读权限、文档不属于 KB 或块不属于文档
- WHEN 请求任一阅读端点
- THEN 拒绝或返回既有缺失响应，不泄露正文/片段/标题，不按同名文件查询

#### Scenario: 有界分页与版本
- GIVEN 内容超过读取限额或正文版本已变化
- WHEN 逐页阅读、提交非法游标或旧版本游标
- THEN 单次响应受限且不静默截断，无进展/越界游标被拒绝，文本边界不拆坏代理对；用户能遍历实际末尾，旧版本明确冲突而不混页

### Requirement: Parsed Text Snapshot And Honest Legacy Fallback

系统 SHALL 独立幂等保存新处理文档的解析正文，最多 8 MiB UTF-8，覆盖正常、恢复和重复上传。失败或过大 MUST 仅降低阅读能力，不改变原索引终态、分块、向量、恢复或输入清理。快照 MUST 随文档/KB 删除，未完成文档的快照 MUST 不可读。

#### Scenario: 新文档正文
- GIVEN 完成索引且正文保存成功
- WHEN 用户逐页读至末尾
- THEN 展示解析器产生的全部文本，标明解析文本模式，不宣称原始版式、图片或 OCR

#### Scenario: 历史与无块记录
- GIVEN 无快照但有块，或 COMPLETED 文档实际没有自身分块
- WHEN 打开阅读器
- THEN 前者按实际顺序展示并明确非无损全文，后者说明不可用，不按 chunkCount/同名记录补造正文，不自动重传或重建

#### Scenario: 快照失败与删除
- GIVEN 正文过大、写入失败、索引失败或文档随后删除
- WHEN 索引收尾或删除
- THEN 原终态/输入清理契约不变，阅读诚实降级，失败文档残留快照不可读，删除清除本项快照

#### Scenario: 删除与迟到保存并发
- GIVEN 删除与索引/恢复的快照保存交错执行
- WHEN 独立保存事务获取文档锁并重新核验归属、未删除及任务/内容身份
- THEN 保存与删除采用一致锁序，删除完成后迟到保存不再插入快照，旧任务不能发布不匹配正文

### Requirement: Verified Citation Chunk Focus

系统 MUST 以鉴权后的 documentId/chunkId 精确读取目标块。全文高亮 MUST 验证区间或同正文内唯一映射；歧义或无匹配时 SHALL 独立高亮实际命中块并说明无法全文唯一定位。MUST NOT 猜测文档、坐标或执行内容中的 HTML。

#### Scenario: 可验证命中
- GIVEN 目标块与正文有可核验的唯一对应
- WHEN 打开引用
- THEN 加载对应页、滚动并高亮真实 UTF-16 区间，跨页按交集着色，中文/emoji 不错位

#### Scenario: 无效坐标、重复段落与缺身份
- GIVEN offset 为 -1、空白重组、多处匹配或引用缺少身份
- WHEN 尝试定位
- THEN 仅唯一验证成功才高亮全文，否则展示有身份的命中块及说明；缺身份保留原 snippet，不猜文档或位置

#### Scenario: 不可信文本
- GIVEN 文本含脚本、事件属性、图片和恶意协议
- WHEN 阅读或高亮
- THEN 仅作为纯文本显示，不执行或加载外部资源，不把 snippet 拼成可执行 HTML

### Requirement: Reader State Preservation And Isolation

阅读器 SHALL 保持原聊天消息、输入草稿与阅读位置，提供键盘可达的关闭、命中跳转、分页和错误恢复。模式、读取失败、无内容、目标删除与失权 MUST 可区分。响应 MUST 绑定当前身份、文档及生命周期。

#### Scenario: 关闭返回
- GIVEN 原聊天有草稿且已上翻阅读
- WHEN 打开阅读抽屉后关闭
- THEN 消息、草稿和原滚动保留，焦点返回触发入口，无自动 ask 或成功历史事件

#### Scenario: 迟到响应
- GIVEN 读取时切文档/KB/身份、关闭或卸载
- WHEN 旧请求返回
- THEN 旧正文、高亮、焦点及错误不污染新目标，身份失效清空抽屉内容

#### Scenario: 窄屏和重试
- GIVEN 两主题、320px 窄屏、大字号或读取失败
- WHEN 键盘打开、换页、重试和关闭
- THEN 控件可达且正文不撑宽页面，重试只重读目标，不重放 ask/上传/索引

### Requirement: Truthful Reader Page Catalog

阅读器元数据 SHALL 提供当前文档的实际 pageCursors，正文按已存页、分块按每页 20 块与实际 JSON 字节限制生成。总页数 MUST 来源于目录长度；引用入口 SHALL 对齐包含命中块的实际页，前后翻页沿用目录边界。目录 MUST 有界且逐次授权，超过上限不能返回假总数；旧后端缺目录时 SHALL 明示页码不可用。

#### Scenario: 普通分块与大块分页
- GIVEN 文档有 79 个普通块，或少量块因 JSON 字节上限需要额外分成多页
- WHEN 打开并翻页
- THEN 分别显示实际四页或实际更多页，当前页由真实起点决定，不用 chunkCount 除以 20 伪造总数

#### Scenario: 从中间引用进入
- GIVEN 引用块位于文档第三页或 chunkIndex 有空缺
- WHEN 打开引用并点击上一页
- THEN 初始显示第三页和真实总数，命中块在列表中可见，上一页读取第二页，不把引用窗口当第一页

#### Scenario: 正文分页与目录不一致
- GIVEN 正文含 emoji，或读取时实际下一游标不再符合目录
- WHEN 定位、翻页或继续读取
- THEN 只用已存正文页起点，字符边界完整；目录不一致要求重新读取，不继续显示旧页号

#### Scenario: 缺少或超过目录能力
- GIVEN 旧后端未返回目录，或目录超过 10,000 页
- WHEN 展示页码
- THEN 缺少目录时保留旧读取并说明页码暂不可用，超限明确报告目录不可生成，不显示截断后的假页数

### Requirement: Single In-Place Chunk Highlight

分块模式 SHALL 在正文列表中只展示一次命中块，并提供高亮、引用标记及键盘可达的重新定位。只有完整正文无法唯一映射时，才 SHALL 在全文之外保留独立命中区。

#### Scenario: 命中块只显示一次
- GIVEN 用户从旧文档引用进入分块阅读
- WHEN 展示目标页或翻到别页后重新定位
- THEN 目标内容只出现一次并被标记，重新定位回到目标页；完整正文无法映射时仍保留其独立命中证据

# Enterprise RAG QA System

基于 Java / Spring Boot 与 Vue 3 的模块化知识库 RAG 问答系统，支持混合检索、流式回答、引用溯源与可复现评测。

把技术文档、项目说明和代码资料整理为知识库，通过自然语言提问获取带来源的回答，并回到文档核对依据。项目覆盖从文档上传、异步索引到检索、生成、历史反馈的完整主链路，也关注任务失败后如何恢复、检索效果如何比较，以及一次回答的处理过程如何解释。

**当前定位：可运行、可评测的模块化工程原型。** 适合用于 RAG 工程实践、方案实验和项目演示；生产级多租户运行与完整 Agentic RAG 仍不在已验证范围内。

[演示视频](#演示视频) · [界面预览](#界面预览) · [功能与特点](#功能与特点) · [架构与流程](#架构与流程) · [快速启动](#快速启动) · [评测与验证](#评测与验证) · [能力边界](#能力边界) · [文档导航](#文档导航)

## 演示视频

一次从登录到退出的真实本地演示：创建知识库 → 上传并等待索引 → 同步与流式提问 → 核对引用和正文 → 查看执行轨迹 → 回看历史并提交反馈。视频也展示了主题设置和 MCP 客户端配置引导。

[![点击查看 RAG 完整链路演示](docs/assets/demo-20261101/chat.png)](docs/assets/demo-20261101/rag-demo.mp4)

**[观看或下载演示视频（MP4 · 2 分 50 秒 · 约 11 MB）](docs/assets/demo-20261101/rag-demo.mp4)** · [演示资料与章节](docs/assets/demo-20261101/README.md)

录制于 2026-11-01，使用专用的虚构项目说明和真实模型调用。成片为静音字幕版，等待片段已剪辑，关键步骤穿插同次界面截图，个人历史标题已隐藏。MCP 仅展示接入引导，本次未完成外部客户端连接验证；演示不代表完整质量评测或生产验收。

## 界面预览

下列截图均来自本次运行中的实际前端，展示同一个演示知识库及其问答记录。点击图片可查看大图。

| 登录与知识库 | 文档与回答 |
| --- | --- |
| **登录界面**：粒子动效与账号入口。<br>![登录界面](docs/assets/demo-20261101/login.png) | **异步索引**：上传、处理状态与文档列表。<br>![文档索引完成](docs/assets/demo-20261101/indexing.png) |
| **Markdown 阅读**：从文件或引用打开解析正文。<br>![Markdown 文档阅读](docs/assets/demo-20261101/reader.png) | **执行轨迹**：查看同次问答的阶段和耗时。<br>![问答执行轨迹](docs/assets/demo-20261101/trace.png) |
| **历史记录**：按知识库回看真实保存的问答。<br>![问答历史记录](docs/assets/demo-20261101/history.png) | **外观设置**：浅色、深色与阅读偏好。<br>![外观与阅读设置](docs/assets/demo-20261101/settings.png) |

<details>
<summary>MCP 客户端接入引导</summary>

选择 Codex、Claude Code 或 Cursor 后查看各自的配置步骤；提供配置不代表客户端已经连接成功。

![MCP 客户端选择](docs/assets/demo-20261101/mcp.png)

</details>

## 功能与特点

### 从文档到带来源的回答

- **知识库与文档管理**：支持 PDF、Word（`.docx`）、Markdown、纯文本和代码文件解析，通过异步任务完成分块、向量化与入库，并查询处理状态。
- **混合检索与重排**：结合 Dense 向量召回和 BM25 关键词召回，通过 RRF 融合候选，再进行重排。默认使用启发式重排，可选模型重排，并记录实际 provider 与回退原因。
- **同步与流式问答**：提供 REST 同步接口和 SSE 流式回答。正式前端使用结构化终态，区分完整回答、无答案和失败，避免把中断的文字流当作成功结果。
- **引用与文档阅读**：回答关联来源片段，可从引用或知识库文件打开阅读器，查看解析正文、分页和命中位置。Markdown 阅读格式与检索文本分别保存；缺失正文的旧文档可在文件指纹核验后补齐。
- **历史与反馈**：保存问答记录与引用，支持历史查看和反馈。

### 让处理过程可检查、可比较

- **持久化索引任务**：MySQL 保存任务记录，Redis 提供状态投影；通过租约、心跳、阶段检查点和幂等收尾处理恢复，结果不确定的向量写入不会直接自动重放。
- **身份与访问范围**：数据库认证、JWT 刷新与注销、知识库权限检查，以及由服务端认证身份确定的租户范围，贯穿检索、历史与缓存访问。
- **执行轨迹与观测**：前端可查看检索、重排、生成等阶段的执行信息；另有可选的 OpenTelemetry tracing / metrics 与单机观测参考栈。
- **可复现评测**：提供版本化的 150 条开发评测集、运行元数据和质量门禁工具，分别评估检索、生成、引用、拒答与 LLM Judge。
- **可选 MCP 接入**：提供默认关闭的本机只读 MCP adapter 和客户端配置引导，供支持对应传输与认证方式的客户端访问知识库。

> 阅读器展示的是系统解析保存的内容，不是原版 PDF / Word 的版式预览。Markdown 阅读和旧文档补齐已有实现及本地验证，仍有真实环境验收待完成；具体边界见下文。

## 架构与流程

项目采用 Maven 多模块组织后端，Vue 前端通过 REST / SSE 与后端通信。MySQL 保存业务数据和持久化任务，Redis 承担缓存与状态投影，Milvus 保存文档向量；BM25 关键词索引位于应用进程内。

```mermaid
flowchart TB
    UI["Vue 3 前端 / REST 客户端"] --> API["Spring Boot API · 认证与权限"]
    API --> DOC["文档上传 · 持久化异步任务"]
    DOC --> PARSE["解析 · 分块 · Embedding"]
    PARSE --> MV[(Milvus 向量库)]
    PARSE --> BM["进程内 BM25 索引"]
    DOC --> DB[(MySQL)]
    DOC --> REDIS[(Redis)]
    API --> QUERY["问题检索"]
    QUERY --> MV
    QUERY --> BM
    MV --> FUSE["RRF 融合 · 重排"]
    BM --> FUSE
    FUSE --> GEN["上下文组织 · LLM 生成"]
    GEN --> RESULT["引用校验 · 结构化终态"]
    RESULT --> UI
    RESULT --> DB
```

**文档入库**：上传文件 → 保存索引输入与任务记录 → 解析分块 → Embedding → 写入向量库与文档块 → 更新关键词索引和任务状态。

**知识库问答**：认证与权限检查 → 问题向量化 → Dense / BM25 召回 → RRF 融合 → 重排 → 组织上下文 → 生成回答 → 校验引用 → 返回结果并保存历史。

默认分块配置为 `chunk-size=420`、`chunk-overlap=80`，默认启用混合检索，重排 provider 为 `heuristic`。这些是当前配置，不代表适用于所有资料的最优参数。

<details>
<summary>展开查看：一份文档如何同时用于检索与阅读</summary>

用于检索的文本适合分块与匹配，用于阅读的内容则需要保留结构。两者分别保存，避免为了恢复表格或正文而改动已有向量与引用。

```mermaid
flowchart LR
    FILE["上传文件"] --> PARSER["解析文档"]
    PARSER --> TEXT["检索文本"]
    TEXT --> CHUNKS["分块"]
    CHUNKS --> EMBED["Embedding"]
    EMBED --> VECTOR[(Milvus)]
    CHUNKS --> KEYWORD["BM25 关键词索引"]
    PARSER --> READING["阅读正文 / Markdown 源码"]
    READING --> SNAPSHOT["正文快照与分页"]
    SNAPSHOT --> READER["文档阅读器"]
    CHUNKS -. "命中块映射" .-> READER
    VECTOR --> SEARCH["混合检索"]
    KEYWORD --> SEARCH
    SEARCH --> ANSWER["回答与引用"]
    ANSWER -. "回到对应资料" .-> READER
```

旧文档缺少正文时，用户主动提供对应文件，通过原解析文本指纹核验后只补阅读快照，不重新生成 Embedding。

</details>

<details>
<summary>展开查看：流式文字、完整回答与引用怎样交付</summary>

前端收到文字并不代表这次问答已经成功。结构化流式终态说明最终业务结果，前端据此决定是否展示本次引用；中断的文本不会直接当成完整回答。

```mermaid
sequenceDiagram
    actor User as 用户
    participant UI as Vue 前端
    participant API as 问答 API
    participant RAG as 检索与生成
    User->>UI: 选择知识库并提问
    UI->>API: 请求 structured-v1 流式回答
    API->>API: 校验身份与知识库权限
    API->>RAG: 检索、融合、重排并组织上下文
    loop 回答生成中
        RAG-->>API: 文本增量
        API-->>UI: SSE 文本事件
    end
    RAG-->>API: 最终结果与引用校验信息
    API-->>UI: terminal（业务状态、引用与元数据）
    alt 有效完整回答
        UI-->>User: 展示回答与本次来源
    else 无答案、失败或缺少有效终态
        UI-->>User: 显示对应状态，保留必要提示
    end
```

</details>

### 技术栈

| 层次 | 技术与用途 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.2.1、Spring Security、Maven 多模块 |
| 数据与任务 | MySQL 8、MyBatis-Plus、Flyway、Redis 7 |
| 检索与生成 | Milvus、进程内 BM25、RRF、可插拔重排、OpenAI 兼容模型接口 |
| 前端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus |
| 评测与测试 | Python 评测脚本、JUnit、jqwik、前端 Node 测试、质量门禁 |
| 可选观测 | OpenTelemetry、Collector、Tempo、Prometheus、Grafana |

### 仓库结构

```text
.
├── rag-admin/       # 启动入口、API、业务编排与持久化
├── rag-auth/        # 数据库认证、JWT、身份与安全过滤
├── rag-common/      # 响应、异常、缓存、异步任务与观测基础
├── rag-document/    # 多格式解析、分块与 token 估算
├── rag-core/        # Embedding、向量库、检索、重排、生成与引用
├── rag-frontend/    # Vue 问答、知识库、阅读器、历史与接入界面
├── scripts/         # 评测、回归与本地质量门禁
├── deploy/          # 可选的观测参考栈
├── docs/            # 使用说明、评测数据、报告与规划
├── openspec/        # 能力规格与变更设计
└── docker-compose.yml  # 本地 MySQL、Redis、Milvus 及其依赖
```

## 快速启动

### 1. 准备环境

- JDK 17、Maven 3.6.3+。
- Node.js 与 npm；建议使用 Node.js 22.12+。
- Docker 与 Docker Compose，用于运行 MySQL、Redis、Milvus、etcd 和 MinIO。
- 可访问的模型服务及凭据：默认配置通过 NVIDIA 的 OpenAI 兼容接口调用生成与 Embedding 模型。

以下主流程使用 Windows PowerShell。Docker 只启动依赖服务，前后端仍分别在本机运行。

```powershell
git clone https://github.com/Lin-sist/RAG.git
cd RAG
if (-not (Test-Path .env.local)) { Copy-Item .env.example .env.local }
```

已有 `.env.local` 时保留原文件。按本机情况编辑端口和凭据；该文件已被 Git 忽略，不要将真实凭据写入仓库。

### 2. 配置模型与首次管理员

在 `.env.local` 中补充以下配置，并将占位符替换为自己的值：

```dotenv
NVIDIA_API_KEY=<your-provider-api-key>
JWT_SECRET=<your-random-secret-at-least-32-bytes>
PROXY_ENABLED=false

# 仅首次初始化管理员时开启
AUTH_BOOTSTRAP_ENABLED=true
AUTH_BOOTSTRAP_USERNAME=<your-admin-username>
AUTH_BOOTSTRAP_PASSWORD=<your-strong-password>
```

系统没有固定默认登录账号。首次管理员初始化适用于空用户库，或认领被隔离的历史种子账号；成功后将 `AUTH_BOOTSTRAP_ENABLED` 改为 `false`，删除初始密码配置，并在后续启动时使用关闭后的配置。

默认生成模型为 `qwen/qwen3.5-122b-a10b`，Embedding 为 `nvidia/nemotron-3-embed-1b`，维度为 `2048`。可用环境变量覆盖，具体见[关键配置](#关键配置)。这些值是仓库当前配置，实际可用性取决于模型服务。

文档向量化、问题向量化和回答生成会向配置的 provider 发送文本，并可能产生费用。首次体验建议使用不含敏感信息的小文件。需要本机代理时，再将 `PROXY_ENABLED` 设为 `true`，并配置 `PROXY_HOST` / `PROXY_PORT`。

### 3. 启动依赖与后端

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\start-backend.ps1 -WithDocker
```

脚本会读取 `.env.local`、映射 MySQL / Redis 端口、安装内部 Maven 模块并启动后端，同时默认开启页面执行轨迹。**若 8080 已被 Java 进程占用，脚本会停止该进程**；有其他 Java 服务时，可改用下面的手动方式。

<details>
<summary>手动启动 / Linux 与 macOS</summary>

Linux / macOS 可在配置好 `.env.local` 后使用仓库脚本：

```bash
bash start_backend.sh --with-docker
```

该脚本会读取 `.env.local` 并启动依赖与后端，页面执行轨迹需自行设置 `RAG_EXECUTION_TRACE_ENABLED=true`。

也可通过 IDE 运行 `RagQaApplication.main()`，或使用 Maven：

```bash
docker compose --env-file .env.local up -d
mvn -pl rag-admin -am install -DskipTests
mvn -f rag-admin/pom.xml spring-boot:run
```

**IDE / Maven 不会自动读取 `.env.local`**，需要把模型、JWT、数据库、Redis 和首次管理员配置导出为环境变量或填入 IDE 运行配置。Docker Compose 的 `--env-file` 只影响容器编排。

</details>

### 4. 启动前端

在项目根目录新开一个终端：

```powershell
cd rag-frontend
npm ci
npm run dev
```

| 入口 | 默认地址 |
| --- | --- |
| 前端 | <http://localhost:5173> |
| 后端 | <http://localhost:8080> |
| Swagger UI | <http://localhost:8080/swagger-ui.html> |

登录后，创建知识库、上传文档，等待索引任务完成，再选择知识库提问；可从回答引用打开文档，核对命中内容。

### 关键配置

配置入口为 [`application.yml`](rag-admin/src/main/resources/application.yml) 和 [`.env.example`](.env.example)。本地环境配置可能覆盖基础文件，以实际生效值为准。

| 配置 | 说明 |
| --- | --- |
| `NVIDIA_API_KEY` / `NVIDIA_BASE_URL` | 默认生成与 Embedding 共用的服务凭据和 OpenAI 兼容基础地址 |
| `NVIDIA_CHAT_MODEL` | 生成模型名称 |
| `NVIDIA_EMBED_MODEL` / `NVIDIA_EMBED_DIMENSION` | Embedding 模型与维度；切换时需重新评估向量空间及索引兼容性 |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | MySQL 连接 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DB` | Redis 连接 |
| `JWT_SECRET` | JWT 签名密钥；`prod` profile 会拒绝默认值或无效占位符 |
| `PROXY_ENABLED` / `PROXY_HOST` / `PROXY_PORT` | 外部模型请求的代理配置 |
| `RAG_EXECUTION_TRACE_ENABLED` | 页面执行轨迹开关；PowerShell 启动脚本默认开启 |
| `RAG_INDEX_INPUT_ROOT` | 索引输入目录；本地默认使用 `data/index-inputs`，`prod` 必须显式指定持久化目录 |
| `NVIDIA_RERANK_ENABLED` | 可选 NVIDIA 模型重排开关，默认关闭；另需配置其地址、模型与凭据 |
| `RAG_ROUTER_ENABLED` / `RAG_MCP_ENABLED` | 有界路由与 MCP 开关，均默认关闭 |

Compose 使用本地开发凭据。修改后端连接密码不会同步修改容器密码；自定义 Milvus gRPC 端口时，也需要同步后端的 `rag.vectorstore.milvus.port`。

## 评测与验证

评测采用版本化的 [`rag-eval-dev-v2`](docs/eval/releases/rag-eval-dev-v2-manifest.json) 开发集，共 150 条问题，按问题类型、难度与可回答性组织。脚本保存运行身份、配置及错误信息，便于核对不同运行是否具备可比性。

| 评估对象 | 关注的问题 |
| --- | --- |
| Retrieval | 是否召回相关来源：Recall@K、MRR、Top-1 来源命中 |
| Generation | 回答是否覆盖参考要点；词法指标与语义质量分别解释 |
| Citation | 引用是否关联正确来源，能否支持回答中的表述 |
| No-answer | 缺少答案的问题是否按约定拒答 |
| LLM Judge | 模型评分是否完整、稳定，并经过独立校准 |

当前[检索回归门禁](docs/eval/gates/rag-eval-dev-v2-retrieval-regression-v1.json)已启用，用于固定开发集上的防退化检查。生成侧已有历史单轮基线，但三轮独立参考证据、完整 Judge 真实校准和综合质量阈值激活仍未完成。**检索门禁通过不等于回答质量达标，历史测量也不代表当前 HEAD 的重新验证。**

评测方法、数据与报告入口见[评测指南](docs/eval/RAG_EVAL_GUIDE.md)；现行缺口见[技术债与证据缺口](docs/01-规划与调研/技术债与证据缺口.md)。运行在线评测前需核对调用量、模型、数据出站与费用；`--preflight-only` 仅检查，`--keep-existing` 仅复用已有知识库，都不隐式建库。

### 本地检查命令

以下命令用于代码与文档验证，不是启动在线业务评测：

```powershell
# 后端测试；部分集成测试需要对应基础设施
mvn -q test

# Python 评测工具的离线单元测试
python -B -m unittest discover -s scripts -p 'test_*.py'

# 前端测试与正式构建（含 vue-tsc 类型检查）
npm --prefix rag-frontend test
npm --prefix rag-frontend run build

# 文档链接、差异格式与受保护路径检查
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run_local_quality_gates.ps1 -Mode DocAndScope
```

## 能力边界

下表区分已有实现、仍待验证的部分和后续方向。详细执行记录以对应变更与验收文档为准。

| 状态 | 范围 |
| --- | --- |
| `confirmed` | 文档索引、混合检索、同步 / 结构化 SSE 问答、引用与历史反馈已有实现和相应测试；各能力的接受范围见规格与验收记录。 |
| `partial` | Markdown 阅读、旧文档正文补齐已有实现与本地验证，整体验收及实际 MySQL / 服务重启等证据仍待完成；阅读内容不保留原文件完整排版。 |
| `partial` | 服务端租户范围与权限已有实现和合成隔离测试；真实多租户运行、生产容量、高可用和 SLA 尚未验证。Qdrant / Elasticsearch adapter 尚不满足当前租户强制模式的运行要求。 |
| `partial` | 默认关闭的 MCP 与单事实有界路由已有实现；MCP 外部客户端互操作仍需验证，远程 OAuth 授权未实现。页面接入引导不等于客户端已经接通。 |
| `partial` | 观测组件和单机参考栈已有实现；真实 provider 全链路联调、长稳运行和完整生成质量校准仍有证据缺口。 |
| `planned` | 阅读器 Mermaid 图形渲染目前只有方案；多跳、比较、时序等高级查询路由尚未实现。 |
| `out_of_scope` | 当前版本不承诺原版文件预览、完整多轮对话记忆、生产级多租户 SLA 或通用自主 Agent 平台能力。 |

## 文档导航

| 想了解什么 | 入口 |
| --- | --- |
| 暂停后接手、核对源码与技术债 | [仓库现状与维护交接](docs/02-使用与维护/仓库现状与维护交接.md) |
| 模块职责、调用链与默认行为 | [系统架构](docs/02-使用与维护/系统架构.md) |
| API 请求、认证与调用示例 | [API 调用教程](docs/02-使用与维护/API调用教程.md) |
| MCP 配置、认证与只读边界 | [MCP 使用说明](docs/02-使用与维护/MCP使用说明.md) |
| 评测数据、脚本和指标解释 | [RAG 评测指南](docs/eval/RAG_EVAL_GUIDE.md) |
| 当前能力定位与长期契约 | [项目上下文](openspec/project.md) · [RAG 规格](openspec/specs/rag-system/spec.md) · [评测规格](openspec/specs/evaluation/spec.md) |
| 未完成的问题与验证缺口 | [技术债与证据缺口](docs/01-规划与调研/技术债与证据缺口.md) |
| 当前开发任务与协作约定 | [活动任务](.ai/ACTIVE_TASK.md) · [AGENTS.md](AGENTS.md) |
| 全部文档 | [文档导航](docs/README.md) |

若遇到问题，欢迎在 [Issues](https://github.com/Lin-sist/RAG/issues) 中提供复现步骤、运行环境和脱敏后的错误信息；请勿附带 API Key、访问令牌或私有文档内容。

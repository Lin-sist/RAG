# 实施与验证记录

## 2026-10-28：既有契约内修复（Type B）

本节保留方案确认前的头像读取修复和首页说明清理证据；确认后的交互实现与最终状态见下节。

### 原因与修改

- ProfileController 的头像 GET 未标记 RawResponse，ApiResponseAdvice 将 byte[] 包装为 ApiResponse；图片转换器无法输出该对象，实际返回 500。保存后的即时展示使用内存 Blob URL，因此会掩盖读取故障。
- 仅给头像 GET 加上既有 RawResponse 注解，保持认证、no-store、nosniff、PNG 类型和原数据库存储不变。
- ProfileHttpTest 加载生产 ApiResponseAdvice，弥补此前测试与实际响应处理链的差异。先在未修复代码上复现头像 GET 500，再验证修复后返回 200 和可解码的 256px PNG。
- ChatPanel 空白首页不再显示免责声明，移除常驻快捷键说明。快捷键功能及输入框的辅助技术描述保留；已有回答/历史中的状态说明保留。

### 验证

- Java 21 / Maven：ProfileHttpTest 3/3、ProfileContractTest 7/7 通过，使用真实本地 Tomcat 与隔离 H2，没有写实际账号数据库。
- 前端正式 FrontendBuild 通过，包含 vue-tsc -b 与 vite build；存在既有大 bundle 提示。
- 初次 Maven 在沙箱中依赖解析受限；提权后首个命令遇到 PowerShell 参数解析问题，改用带引号参数与 Java 21 后成功运行并复现预期失败。
- 前端完整串行单测 163/163 通过；SensitiveLogs PASS（450 个 Java 源文件）；DocAndScope 结果见本轮执行输出与热日志。

### 边界

实际运行的后端未重启，实际 MySQL/账号及真实跨重启效果尚未验证。现有证据确认生产响应处理缺陷及隔离环境修复，不据此声称真实环境验收完成。没有模型/provider 调用、新依赖、暂存、提交、push 或部署。

## 2026-10-28：确认后完成交互（Type C，D1–D3）

状态：`REVIEW_READY · ACCEPTANCE_PENDING`。用户明确原 MCP 已验收并要求继续实现，已登记其接受记录并切换唯一活动指针；本 change 尚未自动验收或归档。

### 实现

- AccountProfilePanel 使用可聚焦圆形更换按钮，鼠标悬停/键盘聚焦显示相机；相邻小移除按钮视觉置于圆框右下角，避免嵌套按钮。沿用文件校验、预览、取消和统一保存，没有新增头像持久化方式。
- AppSidebar 提供 8px 拖拽命中区与可访问竖直 separator。支持 pointer capture、方向键 16px、Home/End、双击恢复 300px；240–480px 且不超过视口 45%，刷新记忆，存储失败保留内存交互。拖动结束/取消/失焦/折叠/缩窗/卸载清理指针和文本选择状态；移动抽屉不显示调宽区。
- MCP 的用户接受单独记录，未执行正式归档或 baseline 同步。

### 最终验证与证据

- 前端含 vue-tsc 的正式构建通过；Java 头像相关 HTTP/契约共 10/10 通过，未修改全局包装策略，因此采用聚焦 Java 回归，没有重跑全仓 Maven；Python 业务代码未变，未跑无关评测。
- 项目现有 Chrome 资料回归补充圆框文件选择、取消移除、刷新解码、两主题拖拽/键盘/边界/折叠/本地记忆/窄屏/存储失败，26 组通过；合成接口业务出站与 pageerror 均为 0。
- 测试脚本：`rag-frontend/tests/profile-browser.mjs`；本地忽略目录 `.tmp/profile-sidebar-polish/` 保存 evidence.json 和截图。执行时输出参数应使用仓库根目录下的该绝对路径，避免把证据写入前端未忽略目录。
- ego-browser 完成首页观察，系统截图仅显示部分视口；已另行检查真实隔离 Chrome 的暗色桌面保存态、浅色移动草稿态和侧栏截图，没有以部分视口图片代替完整布局验收。Ego 任务空间与测试浏览器均已关闭。
- 保留中途测试失败：窗口尺寸测试初稿未等待 resize 事件即读取属性，改为等待实际状态后通过；原 Shell SSR 测试禁止出现“换头像”字样，与新圆框 aria-label 冲突，改为断言资料未加载时按钮 disabled，并保留敏感/虚假操作文案检查。
- DocAndScope PASS（11 Markdown / 87 个路径链接，热日志 99 行，后续文档收尾再次执行）；SensitiveLogs PASS（450 Java）。最终串行单测结果见本轮热日志与命令输出。

### 仍需真实环境验证

实际后端须加载新代码后，检查已有账号头像刷新和重启后的读回；本轮未重启或写入实际后端。实际 MySQL、设备/读屏/跨浏览器及用户视觉验收仍未完成。前端构建的大 bundle 提示沿用既有状态；没有新增依赖、模型调用、暂存或提交。

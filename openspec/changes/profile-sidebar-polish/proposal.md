# 头像与侧栏交互精简

状态：`USER_ACCEPTED · ARCHIVE_PENDING`。Type C；2026-10-28 用户明确头像与侧栏可以验收，见[接受记录](acceptance.md)。本地实现与验证见[实施记录](implementation-review.md)，原真实环境缺口保留。

## 为什么改

首页输入区的常驻说明影响画面，头像保存后重新读取失败，头像旁两个按钮占用空间，侧栏宽度无法按阅读需要调整。

## 范围与事实

- `confirmed`：头像读取缺少 RawResponse，全局处理器会包装图片；保存后使用临时预览，无法证明重新读取成功。按既有契约修复，不修改接口或存储。
- `confirmed`：首页有两行常驻说明，侧栏固定 300px；头像提供更换和移除两个独立按钮。
- `planned`：点击头像圆框选择图片；圆框内右下角提供小型移除入口，键盘也可使用，继续显式保存/取消。
- `planned`：桌面展开侧栏可拖动右边缘调宽，240–480px 且最多占视口 45%；支持方向键、Home/End、双击恢复 300px，本地记住宽度。折叠和移动抽屉沿用当前行为。
- `unknown`：实际后端是否已加载最新代码、实际 MySQL 中头像内容及真实重启后的结果。
- `out_of_scope`：API/数据库结构/认证变更、图片云存储、外部调用、新依赖、提交、部署和正式归档。

## 工作流

用户已明确原 mcp-access-console 验收完成，记录 USER_ACCEPTED · ARCHIVE_PENDING 后放入 Parked，本 change 成为唯一活动任务。批准前只执行已有契约内的头像 bugfix 与说明文字清理。

设计见 [design.md](design.md)，进度见 [tasks.md](tasks.md)，契约见 [spec delta](specs/rag-system/spec.md)。

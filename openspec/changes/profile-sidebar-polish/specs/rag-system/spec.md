## ADDED Requirements

### Requirement: Avatar Frame Editing

设置页 SHALL 通过点击头像框直接选择替换图片，并将移除入口放进头像框视觉范围，移除两个独立的大按钮；两个入口均可使用键盘，且继续沿用草稿保存/取消机制。

#### Scenario: 更换或移除后取消
- GIVEN 资料已加载且存在已保存头像
- WHEN 用户点击圆框更换或点击框内移除，然后取消修改
- THEN 不写入服务端并恢复已保存头像

#### Scenario: 保存并重新进入
- GIVEN 用户选择合法图片并成功保存
- WHEN 页面重新加载并重新读取头像
- THEN 服务端返回原始 PNG 图片，前端可解码展示，不依赖上次页面的临时 URL

### Requirement: Adjustable Desktop Sidebar

展开的桌面侧栏 SHALL 提供可拖动且可通过键盘操作的右边缘，宽度限制为 240px 至 min(480px, 视口宽度的 45%)，本地保存有效宽度且存储失败不阻断使用。

#### Scenario: 拖动和刷新
- GIVEN 桌面侧栏展开
- WHEN 拖动边缘到合法宽度并刷新
- THEN 宽度在当前视口允许范围内恢复；拖动越界时停在边界

#### Scenario: 键盘和窄屏
- GIVEN 边缘取得焦点
- WHEN 使用左右方向键或 Home/End
- THEN 宽度步进或到边界，辅助技术可读取当前值；移动抽屉和折叠状态不显示调宽边缘

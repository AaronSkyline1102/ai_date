# 历史验证记录（文件问答功能加入前）

## 验证范围

本次验证分开检查后端数据行为、前端状态、真实浏览器布局和真实 Spring Boot 联调。测试全部使用临时数据，不连接用户现有的 H2 文件，不调用真实模型服务。

| 检查 | 最终结果 | 证据 |
|---|---|---|
| Java 编译与打包 | Maven 编译成功，Spring Boot 可执行 JAR 打包成功 | 构建产物已实际用于联调；源码包不附带 target 目录 |
| 后端单元/集成测试 | 7 项通过，0 失败、0 错误、0 跳过 | [backend.json](verification/backend.json) |
| 前端 DOM 行为 | 11 个场景通过 | [frontend-dom.json](verification/frontend-dom.json)、`tests/frontend/` |
| 富文本专项检查 | 标题/列表/表格/代码、XSS 文本处理、无 CDN 数学降级通过 | `tests/frontend/renderer-test.cjs` |
| Chromium 界面与下载 | 11 项通过 | [browser.json](verification/browser.json) |
| 真实 Spring Boot + Chromium | 7 项通过 | [spring-browser.json](verification/spring-browser.json) |
| 离线预览 | 本地文件打开、聊天/主题/工作台/TXT 下载通过，0 次 HTTP 请求 | [INTERFACE_PREVIEW.html](INTERFACE_PREVIEW.html) |

### 后端编译环境的限定

验证使用 Java 21。当前运行环境的 JDK 缺少 `ct.sym`，不能正常执行 `javac --release 17`；因此仅在测试命令临时使用 `source=17`、`target=17` 编译，生成 Java 17 目标字节码。项目 `pom.xml` 保留原有 Java 17 配置，没有为了测试修改依赖或运行配置。

在具有完整 JDK 17 的本地环境，应按 README 中的普通 `mvn test`、`mvn clean package` 运行。本次没有单独在完整 JDK 17 上再次验收。

## 后端测试具体检查了什么

- 原有 `DateUtilsTest` 的 2 项测试。
- 新增 `ChatHistoryIntegrationTest` 的 5 项真实 Spring/H2/MockMvc 测试：完整导出、会话摘要、标题截断、空会话与清空、参数校验。
- 其中构造了 330 条记录：110 条用户消息、110 条助手消息、110 条工具日志。页面 history 保持最近 200 条原始记录限制，完整导出得到 220 条用户/助手消息，保留顺序、首尾消息和原始 Markdown。
- 另用 H2 JDBC 执行实际 `schema.sql` 和 Mapper SQL，确认重复建表、摘要聚合、参数绑定与可选索引脚本可运行。

测试类只使用真实 Bean 与 H2，不需要 Mockito mock，因此显式选用了所需的 Spring 测试监听器，避免无用的动态代理挂载。

## 前端检查具体覆盖了什么

- A 会话请求尚未返回时切到 B，A 的回答不显示在 B 中。
- 多个历史请求乱序返回时，较早的结果不会覆盖当前会话。
- 后台会话发送失败时，未成功的文字保留为原会话草稿。
- 新建、选择会话、刷新恢复，主题与折叠状态保持。
- TXT 与 Markdown 从完整导出接口读取 250 条消息，包含第一条与最后一条，保留代码和公式源文本，排除工具记录。
- 空导出不会创建误导性的下载文件。
- 用户输入、历史标题、AI 回复、课程和待办中的 HTML 样式文本不会生成可执行节点。
- 中文输入法 Enter 不误发送；Shift+Enter 换行；普通 Enter 发送。
- 401 密钥错误、加载失败和重试状态能够理解并恢复。

## 真实浏览器与真实后端联调

### 界面检查

使用 Chromium 158，通过 Playwright 操作项目实际 HTML/CSS/JS，检查 1440×940 桌面和 390×844 手机视口。界面检查使用模拟 API 数据，验证了深浅主题、历史抽屉、工作台、消息、导出弹窗和真实文件下载；没有页面级 JavaScript 异常。

检查中修正了：

1. 历史摘要晚于消息到达时，长对话提示没有更新。
2. 手机工具条可能挡住用户消息。
3. 手机关闭侧栏后遗留阴影。
4. 编辑窗口动态字段与窗口标题的重复 ID。

### Spring Boot 联调

另外在同一测试进程中启动了真实 Spring Boot 服务，连接独立的 H2 内存数据库，模型使用项目的 `MockLlmClient`。浏览器没有模拟 `/api/` 接口，实际经过 Controller、Service、Mapper 与数据库。

通过的流程包括：

- 浏览器发送“周三有什么课”，模型模拟器调用真实课表工具，用户/助手/工具消息写入数据库。
- 会话摘要只统计两条用户/助手消息；刷新和侧栏切换能恢复数据库历史。
- TXT 下载包含当前会话原文，并排除工具日志。
- 工作台读取 4 条示例待办和 20 条示例课程。
- 通过新编辑弹窗修改临时待办，标记完成，再删除；数据库状态与界面一致。
- 全流程没有页面级 JavaScript 异常。

## 尚未作为通过项宣称的内容

- 真实模型服务的密钥、可用模型名、回答质量与计费。
- 连接真实 MySQL 服务运行全套测试；本次数据库验证使用 H2 的 MySQL 兼容模式。
- 每个浏览器和操作系统的系统通知投递。
- 长期大数据量、多用户、多人并发压力测试。

这些不影响已完成的本地界面和会话功能，但需要在对应实际部署场景中进一步验证。

## 截图

以下均为本次真实浏览器渲染。前五张使用示例 API 数据，最后一张来自真实 Spring/H2 联调（仍为模拟模型及临时数据库）。

- [黑色欢迎页](screenshots/desktop-dark-empty.png)
- [白色主题与待办面板](screenshots/desktop-light-planner.png)
- [黑色聊天与工作台](screenshots/desktop-dark-chat.png)
- [简洁导出窗口](screenshots/desktop-export-dialog.png)
- [手机聊天页](screenshots/mobile-light-chat.png)
- [Spring Boot 联调页面](screenshots/live-spring-light.png)

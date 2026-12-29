# 星序 · 智能日程助手

基于 Spring Boot 和 H2 的个人日程助手。可按课程、复习计划等主题分开聊天，查询课表和管理待办。

### 生成文件和下载

- 在输入框下点「生成文件」，选 Word、Excel、PowerPoint、PDF、TXT 或 Markdown，写明要求并发送。也可以直接输入“帮我生成一份 PPT，介绍数据库索引”。回复下方的链接可直接下载，点「其他格式」可换格式。
- 「下载回复」只保存单条助手回复。顶栏的下载按钮导出当前会话的全部用户和助手消息，包含已发送的附件文字。
- 未开启真实模型时，使用“生成 Word：期末复习计划……”把冒号后的现成正文制成文件，或附上资料转换。自动撰写内容需要配置可用的模型。文件生成模式不调用日程工具。
- 下载时服务器根据已保存的正文生成文件，无需额外调用模型。刷新后可以再次下载，删除会话后链接失效。已下载的文件由浏览器保存。
- Word 支持标题和段落，Excel 按 Markdown 表格或制表符分列，PPT 按标题分页，PDF 支持中文换行分页。默认在 Windows 上组合使用仿宋、黑体和符号字体，其他系统请设置 APP_PDF_FONT 为包含中文字符的 TTF 文件路径。大于 50 万字符的内容请使用 TXT 或 Markdown。

#### 试卷和参考答案

点击「生成文件」，在「文档模板」中选择「参考答案与评分细则」或「模拟试卷」，再选 PDF、Word 或 Markdown。附上试卷并说明要求，例如“按原题号解答，列出每一步的分值，保留不同的等价解法”。真实模型会收到相应的结构要求，输出篇幅、详略及正确性仍取决于模型和原题的完整性。模拟模式仅排版已有正文。

- 用 `#`、`##`、`###` 标出题名、章节和题目，单独一行写 `[分页]` 可强制换页。速查表用首尾带竖线的 Markdown 表格，评分或验算段以「建议评分：」「验算：」开头。
- 行内公式写 `\(A^{-1}\)`，独立公式写 `\[\frac{1}{\sqrt{2}}\begin{pmatrix}1&2\\3&4\end{pmatrix}\]`。也支持单、双美元符号。PDF 与 Word 在本地将常用数学公式渲染为高清图片，Word 的公式不能直接用公式编辑器修改。需要修改时请保留 Markdown 源文。超出支持范围的公式会尝试保留原文。
- 自动复核仅覆盖可识别的独立四则等式、小型整数矩阵乘积和行列式（最多 6×6），以及 `### 22. 逆矩阵（8分）` 下单行列出的分项评分。请人工核对题意、证明和未覆盖的步骤。已丢失的字符或上传文件中仅以图片存在的公式无法靠重新排版恢复。
- 更新已有项目后重新加载 Maven 依赖并重启应用，以加载 JLaTeXMath。

### 试用新版

1. 新建一个对话，点击「记住偏好」，补充“工作日只在晚上复习”并发送。当前会话会将最后一条偏好和最近 10 条消息作为上下文。再次设置可替换，发送 `记住：清除` 可取消长期偏好，历史正文仍保留。
2. 输入“今天有”，按 Tab 或点击建议补全。候选来自本会话最近 30 条消息中的简短提问和常用模板，按 Esc 关闭。输入过程不请求模型。
3. 点击「添加文件」。一次选一份，最大 5 MB。支持 PDF（文字层，最多 100 页）、Word（DOC/DOCX）、Excel（XLS/XLSX）、PowerPoint（PPT/PPTX）、UTF-8 文本、表格数据和代码（TXT、MD、CSV、JSON、Python、Java 等）。不支持文件夹、压缩包、扫描图片识别和加密文档。超过 12,000 字符时需确认截取前段，含问题总长不超过 15,000 字符。点击文件名可移除。
4. 选择 PDF 或 Office 文件后，原件立即传到当前 Spring Boot 服务解析，不加入聊天记录。文本和代码在浏览器内读取。发送时，浏览器把文件正文和问题合并后提交给聊天接口。正文会保存、导出，真实模式下会发给模型，请勿上传敏感内容。附件位于上下文时暂停日程工具，可新建对话继续操作。模拟模式支持将附件提取的文字制成文件。
5. 点击侧栏对话旁的垃圾桶并确认，可删除该会话的消息、附件正文和偏好。课表和待办独立保留。

## 1. 这一版包含什么

| 功能 | 使用方法 |
|---|---|
| 星序聊天界面 | 首次使用浅色外观，空会话显示日期和三个日程入口；发送后切换为消息列表和底部输入区 |
| 可收起的聊天记录侧栏 | 左上角折叠按钮；支持新建、切换、按今天/昨天/更早分组，以及标题搜索 |
| 课表与待办工作台 | 点击右上角“课表与待办”，或左侧“我的待办 / 每周课表”；窄屏以抽屉显示 |
| 保留业务操作 | 可编辑/删除课程，编辑/完成/删除待办；编辑窗口也跟随主题 |
| 黑白两种外观 | 顶栏太阳/月亮按钮一键切换，或左下角设置内选择；记住当前浏览器的选择 |
| 文件下载 | 支持 DOCX、XLSX、PPTX、PDF、TXT、MD |
| 快捷工具栏 | 可单独收起，不占用聊天区域 |
| 密钥与提醒 | 左下角设置可填 APP_API_TOKEN；浏览器到期提醒需要通知权限，并保持页面打开 |
| 手机适配 | 历史和工作台以抽屉打开，不会把主要内容压成很窄的一列 |

导出不包含工具日志，不依赖页面上已加载多少消息。空会话和正在生成回复时，导出按钮不可用。导出内容取自数据库中的原始正文，Markdown 的代码围栏、公式标记等会保留；TXT 也保留原始文本，不是带排版的 PDF。

本版没有添加复杂的长截图、批量导出、账户体系或自动数据库迁移。后续优化建议见 [DATA_DESIGN.md](docs/DATA_DESIGN.md)。

## 2. 先看界面

![新版日程助手](docs/screenshots/star-desktop.png)

[手机深色界面](docs/screenshots/star-mobile.png)


以下为上一版界面示例，不含新增文件、记忆、补全和删除功能。双击打开 [INTERFACE_PREVIEW.html](docs/INTERFACE_PREVIEW.html)，可离线查看和操作界面：

- 新建对话、切换示例聊天；
- 黑白主题与侧栏折叠；
- 打开课表和待办，编辑示例数据；
- 导出示例对话。

**该文件明确标为“界面预览”，使用内存中的示例数据与示例回复。** 它不连接真实大模型或数据库，刷新后恢复样例，不能作为正式应用或数据库备份。正式项目应通过下面的 Spring Boot 服务启动；不要直接双击 `static/index.html`。

## 3. 启动正式项目

### 环境

- Java 17 或更高版本；项目编译目标为 Java 17。
- Maven；项目没有额外的前端构建步骤，不需要为运行页面安装 Node.js。
- 默认 H2 文件数据库，无需另装数据库服务。

### 在手机浏览器访问

将手机与电脑连接到同一可信局域网。在电脑上运行 `ipconfig`，找到当前无线网卡的 IPv4 地址。在项目目录打开 PowerShell，为本次运行生成独立访问口令并启动服务。

```powershell
$env:APP_API_TOKEN = [guid]::NewGuid().ToString('N')
Write-Output $env:APP_API_TOKEN
mvn spring-boot:run
```

用手机浏览器打开 `http://电脑的局域网IPv4地址:8080`，在侧栏设置里填入刚显示的访问口令。电脑端也需填写同一口令。口令与模型密钥分开。设备间需要允许互访，电脑须保持服务运行。此方式使用 HTTP，仅适合可信网络；不建议直接暴露到公网。项目是单用户模式，两端共享会话、课表与待办。

### 推荐先用模拟模式确认项目可运行

在包含 `pom.xml` 的 `ai_date` 目录执行：

```bash
mvn spring-boot:run "-Dspring-boot.run.arguments=--llm.mock=true"
```

打开：<http://localhost:8080>

模拟模式不需要模型密钥，可体验项目现有的模拟意图/工具流程。它不具备真实大模型的通用回答能力。

### 连接真实模型

项目原有的 `application.yml` 默认 `llm.mock: false`，真实服务需要设置 `LLM_API_KEY`。`llm.base-url` 和 `llm.model` 应按你实际使用的服务配置；本版保留原项目的值，没有替你验证某个模型名称是否仍可用。

PowerShell 示例：

```powershell
$env:LLM_API_KEY = "你的模型密钥"
mvn spring-boot:run
```

macOS / Linux 示例：

```bash
export LLM_API_KEY="你的模型密钥"
mvn spring-boot:run
```

`LLM_API_KEY` 是后端模型服务的密钥；网页设置中的 `APP_API_TOKEN` 是访问本应用接口的共享密钥，两者用途不同。

### 打包运行

```bash
mvn clean package
java -jar target/ai_date-1.0-SNAPSHOT.jar --llm.mock=true
```

在真实模型配置就绪后，可以去掉 `--llm.mock=true`。数据库相对应用的启动目录存储，请保持启动位置一致。

## 4. 保留已有数据

默认数据库连接为：

```text
jdbc:h2:file:./data/assistant;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE
```

它是文件数据库，通常生成 `data/assistant.mv.db`，不是内存数据库。停止应用、备份原来的数据目录，再更新源代码；从原来的工作目录启动，就能继续使用已有记录。本次没有改变三张业务表的结构，也没有删除历史记录或重置数据库的步骤。

如果更新现有工程，需一起更新 `static/` 下的全部文件，以及会话摘要/完整导出相关后端代码。只替换 `index.html` 会缺少样式和脚本。

现有的 `DataInitializer` 会在课程为空时写入示例课程和待办。这是原项目行为，本版保留。

## 5. MySQL 运行方式

1. 创建目标数据库，例如 `schedule_assistant`。
2. 在目标数据库执行 `src/main/resources/schema.sql`。
3. 设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。
4. 启用 MySQL profile：

```bash
mvn spring-boot:run "-Dspring-boot.run.profiles=mysql"
```

MySQL profile 中 `spring.sql.init.mode=never`，因此不会自动建表。切换 profile 也不会自动迁移 H2 数据。已有数据迁移需单独安排。

可选消息索引脚本位于 `src/main/resources/db/optional-chat-index.sql`，只建议在确认同名索引不存在后手动执行一次，不会随启动自动执行。

## 6. 主要代码文件

| 文件 | 职责 |
|---|---|
| `src/main/resources/static/index.html` | 页面结构、SVG 图标、对话框与按钮 |
| `src/main/resources/static/styles.css` | 黑白主题、布局、侧栏、工作台、手机适配 |
| `src/main/resources/static/app.js` | 会话切换、请求状态、主题、业务操作、完整导出 |
| `src/main/resources/static/reply-renderer.js` | 从原页独立出来的受控 DOM 富文本与数学降级渲染 |
| `controller/ChatController.java` | 聊天、会话摘要、历史与完整导出接口 |
| `service/MemoryService.java` | 数据库存取、历史范围与标题生成 |
| `mapper/ChatMessageMapper.java` | 会话摘要聚合 SQL |
| `dto/ChatSessionSummary.java` | 侧栏摘要对象 |
| `src/test/java/com/example/assistant/controller/ChatHistoryIntegrationTest.java` | 会话摘要、长对话导出和参数边界测试 |

Java 简写路径的起点为 `src/main/java/com/example/assistant/`。

本版前端不把模型输出插入为 HTML，保留原有受控节点渲染方式。MathJax 可从原有 CDN 异步加载；网络不可用时公式以可读文本降级，不会阻塞整个应用。

## 7. 新增与现有聊天接口

接口响应沿用 `{code, message, data}`：

| 方法 | 路径 | 数据范围 |
|---|---|---|
| POST | `/api/chat/document` | multipart 字段 file，返回 text 与 truncated，不保存会话 |
| POST | `/api/chat` | 提交 `{sessionId, message}`，返回助手回复 |
| GET | `/api/chat/sessions` | 侧栏摘要：`sessionId/title/messageCount/updatedAt` |
| GET | `/api/chat/history?sessionId=...` | 当前会话最近 200 条用户与助手消息 |
| GET | `/api/chat/download?sessionId=...&format=docx` | 返回附件，可加 messageId 仅下载本会话的一条助手消息 |
| GET | `/api/chat/export?sessionId=...` | 当前会话全部 user/assistant 原始记录，不受 200 条限制 |
| DELETE | `/api/chat/history?sessionId=...` | 侧栏确认后清空指定会话记录，必须显式提供非空 sessionId |

历史记录存数据库；浏览器只保存所选会话 ID、外观/折叠等偏好。未发送草稿与接口访问密钥保存在 `sessionStorage`，会话标题及正文不额外缓存在 `localStorage`。

当前仍是**单用户数据空间**。课程和待办统一使用 `APP_DEFAULT_USER_ID`，聊天表不带用户 ID；知道同一访问密钥的人会看到同一部署的会话。若要多个独立账号，需增加用户身份、会话归属和接口权限过滤。

## 8. 测试与交付说明

在本地执行：

```bash
mvn test
```

本版使用 JDK 17 与 H2 内存库通过 20 项 Maven 测试，另通过 20 项 DOM 场景和 3 项渲染检查。前端复测可在 `tests/frontend` 中执行 `npm ci` 和 `npm test`。上一版的构建和浏览器验证记录见 [VALIDATION.md](docs/VALIDATION.md)。默认模型配置、MySQL 实机兼容性及系统通知投递应在你的实际部署环境中再确认。

更详细的数据结构、三张表的全部字段，以及后续可选优化见 [DATA_DESIGN.md](docs/DATA_DESIGN.md)。原压缩包自带的 `OPTIMIZATION_NOTES.md` 也保留，用于查看先前版本的修改说明。

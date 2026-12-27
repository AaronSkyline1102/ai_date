> 本文记录早期设计。当前历史接口仅返回最近 200 条用户与助手消息，最新功能说明见根目录 README。

# 日常智能管家：数据结构、数据库与后续优化

本文依据项目源代码与 `src/main/resources/schema.sql` 编写。它区分了**已经存在的实现**与**后续建议**；建议部分不代表已经实现。

## 1. 项目现在是什么架构

这是一个 Java Web 单体应用：Spring Boot 3.2.5、Java 17、MyBatis-Plus 3.5.5、Maven。后端同时提供网页静态资源和 REST 接口；前端使用原生 HTML/CSS/JavaScript，不需要安装 Node.js 才能运行项目。依赖版本以根目录 [pom.xml](../pom.xml) 为准。

| 层次 | 代码位置（相对项目根目录） | 责任 |
|---|---|---|
| 页面 | `src/main/resources/static/` | 聊天、历史会话、主题、导出、课程和待办交互 |
| 接口层 | `controller/` | 接收请求、校验基本输入、返回统一 JSON |
| 业务层 | `service/` | 课程与待办规则、聊天编排、会话记忆、简报 |
| 数据访问层 | `mapper/` | 使用 MyBatis-Plus 查询和修改数据库 |
| 实体 | `entity/` | Java 对象与表字段的映射 |
| 模型适配层 | `llm/` | 模拟模型或兼容 Chat Completions 协议的真实模型请求 |
| 工具层 | `tools/` | 将课表、待办、周概览、空闲时间功能封装为模型可调用的工具 |
| 配置 | `config/`、`application*.yml` | 数据源、模型参数、共享访问密钥、默认用户、定时任务 |

上表的 Java 目录均位于 `src/main/java/com/example/assistant/`。

### 一次聊天如何流转

1. 浏览器发送 `{sessionId, message}` 到 `POST /api/chat`。
2. `ChatController` 检查会话 ID 和消息长度；`ChatService` 组装系统提示、历史消息和本次问题。
3. `MemoryService` 先把用户问题写入消息表。
4. `LlmClient` 请求模型。模型可直接回答，也可返回工具调用。
5. 如果模型请求工具，`ToolRegistry` 根据工具名找到实现，工具通过业务层查询或修改课程、待办，再将结果交给模型继续回答。
6. 最终回答存入消息表，并返回浏览器。

当前 `max-tool-loops` 默认是 5，限制的是模型交互循环次数；一轮模型结果可以包含多个工具调用。`ChatResponse.trace` 标有 `@JsonIgnore`，不会作为普通聊天回复返回给前端。

依据：[ChatService.java](../src/main/java/com/example/assistant/service/ChatService.java)、[ToolRegistry.java](../src/main/java/com/example/assistant/tools/ToolRegistry.java)、[ChatResponse.java](../src/main/java/com/example/assistant/dto/ChatResponse.java)。

## 2. “数据结构”与“数据库结构”分别是什么

数据结构是程序运行时怎样组织数据；数据库结构是数据持久化时怎样建表。当前项目既使用 Java 集合，也使用关系型数据库，不是把全部内容存进一个 JSON 文件。

| 程序中的结构 | 实际用途 | 代码例子 |
|---|---|---|
| `Course`、`Todo`、`ChatMessageEntity` | 表示一门课、一项待办、一条消息 | `entity/` |
| `List<Course>`、`List<Todo>` | 存储查询结果，按顺序显示课程和待办 | `CourseService`、`TodoService` |
| `List<Map<String,Object>>` | 组装发送给模型的有序消息与工具定义 | `ChatService`、`LlmClient` |
| `LinkedHashMap<String,AgentTool>` | 通过工具名称找到对应实现，同时保留注册顺序 | `ToolRegistry` |
| `JsonNode` | 读取模型回复和工具调用参数 | `ChatService`、各 `AgentTool` |
| `List<ChatSessionSummary>` | 保存聊天侧栏的会话摘要 | `MemoryService`、`ChatMessageMapper` |
| 排序后的时间区间列表 | 计算课程之外的空闲时间 | `FindFreeTimeTool` |

### 空闲时间计算的具体算法

`FindFreeTimeTool` 将课程时间转换成“当天第几分钟”，按开始时间排序，使用一个向前移动的 `cursor` 扫描课程区间。它把相邻课程之间的空隙返回给模型，重叠课程通过 `cursor = max(cursor, end)` 处理。

设某天有 n 节课，排序通常需要 O(n log n)，之后扫描需要 O(n)。这里没有实现复杂的图搜索、优先队列调度器或自动排课优化器。当前时间范围固定为 08:00–22:00，只返回至少 30 分钟的空档；待办只有截止时间，没有持续时长和计划开始时间，因此不能直接作为占用区间参加空档计算。

依据：[FindFreeTimeTool.java](../src/main/java/com/example/assistant/tools/FindFreeTimeTool.java)。

## 3. 实际数据库：3 张业务表

当前保留以下 3 张表，没有独立的用户表、会话表、项目表、附件表、主题设置表或导出记录表。建表定义见 [schema.sql](../src/main/resources/schema.sql)。

### 3.1 `t_course`：课程记录

一条记录表示某门课在某个星期、某个时间段上课。同一课程在不同星期或时间段上课时，当前使用多条记录表示。

| 字段 | SQL 类型 | 可空 / 默认值 | 含义 |
|---|---|---|---|
| `id` | `BIGINT` | 非空，自增主键 | 课程记录 ID |
| `user_id` | `VARCHAR(64)` | 非空 | 数据所属用户标识 |
| `course_name` | `VARCHAR(128)` | 非空 | 课程名称 |
| `teacher` | `VARCHAR(64)` | 可空 | 任课教师 |
| `location` | `VARCHAR(128)` | 可空 | 上课地点 |
| `day_of_week` | `INT` | 非空 | 星期：1 至 7 |
| `start_time` | `VARCHAR(8)` | 非空 | 开始时间，业务约定 `HH:mm` |
| `end_time` | `VARCHAR(8)` | 非空 | 结束时间，业务约定 `HH:mm` |
| `weeks` | `VARCHAR(64)` | 可空 | 周次文本，如 `1-2周,9-10周` |
| `created_at` | `DATETIME` | 可空 | 创建时间，由业务代码设置 |

Java 实体对应 `Long`、`String`、`Integer`、`LocalDateTime`。MyBatis 的下划线转驼峰配置把 `course_name` 映射为 `courseName` 等字段。当前 `CourseService` 会检查名称非空、星期范围以及结束时间晚于开始时间，但数据库没有相应的 `CHECK` 约束，也没有课程冲突约束。

依据：[Course.java](../src/main/java/com/example/assistant/entity/Course.java)、[CourseService.java](../src/main/java/com/example/assistant/service/CourseService.java)。

### 3.2 `t_todo`：待办事项

| 字段 | SQL 类型 | 可空 / 默认值 | 含义 |
|---|---|---|---|
| `id` | `BIGINT` | 非空，自增主键 | 待办 ID |
| `user_id` | `VARCHAR(64)` | 非空 | 数据所属用户标识 |
| `title` | `VARCHAR(255)` | 非空 | 待办标题 |
| `content` | `TEXT` | 可空 | 详细内容 |
| `due_time` | `DATETIME` | 可空 | 截止时间；空值表示未设置 |
| `priority` | `INT` | 默认 2，可空 | 1 高、2 中、3 低 |
| `status` | `INT` | 默认 0，可空 | 0 未完成、1 已完成 |
| `tags` | `VARCHAR(128)` | 可空 | 逗号分隔的标签文本 |
| `created_at` | `DATETIME` | 可空 | 创建时间 |
| `updated_at` | `DATETIME` | 可空 | 最近更新时间 |

当前不存在子任务表、循环任务表或标签关联表。`priority` 和 `status` 在 Java 里是整数，没有独立枚举类型。`TodoService.create` 会强制新任务状态为 0，并默认优先级为 2；`updateStatus` 校验状态只能是 0 或 1。

现有去重逻辑是“同一用户、同一标题、创建于最近 5 分钟”。它是应用查询规则，不是数据库唯一约束，也不是严格的请求幂等机制。

依据：[Todo.java](../src/main/java/com/example/assistant/entity/Todo.java)、[TodoService.java](../src/main/java/com/example/assistant/service/TodoService.java)。

### 3.3 `t_chat_message`：聊天与工具结果

| 字段 | SQL 类型 | 可空 / 默认值 | 含义 |
|---|---|---|---|
| `id` | `BIGINT` | 非空，自增主键 | 消息 ID，也用于确定消息顺序 |
| `session_id` | `VARCHAR(64)` | 非空 | 会话 ID，相同 ID 的消息组成一次会话 |
| `role` | `VARCHAR(16)` | 非空 | `user`、`assistant` 或 `tool` |
| `content` | `TEXT` | 可空 | 文本或工具结果 |
| `tool_name` | `VARCHAR(64)` | 可空 | `role=tool` 时记录工具名称 |
| `created_at` | `DATETIME` | 可空 | 消息创建时间 |

`tool` 记录供内部追踪使用，不属于用户看到的普通对话。系统提示每次请求时动态生成，没有作为系统消息永久写入此表；工具调用的决策消息也没有按完整 `tool_calls/tool_call_id` 结构长期保存，因此这张表不是完整的模型请求审计日志。

当前**没有 `user_id` 字段**，也没有会话标题字段。新侧栏的标题通过同一 `session_id` 的用户消息生成，摘要通过数据库查询聚合，不需要新增一张会话表。

本轮 `GET /api/chat/sessions` 返回 `{sessionId, title, messageCount, updatedAt}` 数组：只统计 `user/assistant`，按最近更新时间及最后消息 ID 排序。标题取第一条用户消息，压缩空白并截取最多 48 个 Unicode 字符后加省略号；无有效标题时显示“新对话”。当前没有会话列表分页，因此会话数量很大时仍有优化空间。

依据：[ChatMessageEntity.java](../src/main/java/com/example/assistant/entity/ChatMessageEntity.java)、[MemoryService.java](../src/main/java/com/example/assistant/service/MemoryService.java)、[ChatMessageMapper.java](../src/main/java/com/example/assistant/mapper/ChatMessageMapper.java)。

### 3.4 表之间是什么关系

| 逻辑联系 | 实际实现 | 是否有数据库外键 |
|---|---|---|
| 用户 → 课程 | `t_course.user_id` | 无；没有用户表 |
| 用户 → 待办 | `t_todo.user_id` | 无；没有用户表 |
| 会话 → 多条消息 | 相同的 `t_chat_message.session_id` | 无；没有会话表 |
| 课程 ↔ 待办 | 由业务和模型一起读取后理解 | 无直接关联字段 |

因此，“一个会话有很多消息”是当前业务约定，不是通过 `t_chat_session` 外键建立的关系。也没有“某条待办由哪条聊天消息创建”的持久化关联。

主建表脚本当前只声明各表主键。本轮另提供 [optional-chat-index.sql](../src/main/resources/db/optional-chat-index.sql)，可在确认没有同名索引后手动执行一次，为消息创建 `(session_id, id)` 复合索引；该脚本不在启动时自动执行，也没有将索引是否已部署假设为既成事实。

## 4. 数据到底保存在哪里

### 默认：H2 文件数据库

`application.yml` 的连接串是：

```text
jdbc:h2:file:./data/assistant;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE
```

`file:` 表示数据写入磁盘，正常重启应用后仍会保留。`./data/assistant` 相对于**启动应用时的工作目录**，通常会生成 `data/assistant.mv.db`。若改变工作目录，可能看起来像“数据没了”，实际是连接到了另一个路径下的新数据库。应从固定目录启动，并备份实际数据目录。

`MODE=MySQL` 是 H2 的兼容模式，不代表后台真的运行 MySQL 服务。默认配置每次启动执行 `schema.sql`；其中 `CREATE TABLE IF NOT EXISTS` 可避免重复建表。它只能创建缺少的表，不会把已有表自动迁移成未来的新字段结构。

H2 网页管理控制台默认关闭。默认数据库用户名为 `sa`，密码由 `DB_PASSWORD` 环境变量提供。

### 可选：MySQL

`application-mysql.yml` 提供 MySQL 数据源配置，使用 `mysql` profile。它明确设置了：

```yaml
spring:
  sql:
    init:
      mode: never
```

这意味着切到 MySQL 后**不会自动执行 `schema.sql`**。需要先创建数据库 `schedule_assistant`（或指定其他库名），在目标库执行建表脚本，再配置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 并启用 profile。此切换也不会自动把 H2 已有数据搬到 MySQL；已有数据迁移需要单独安排。

应用启动示例（命令需在项目根目录执行）：

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=mysql
```

连接信息以 [application.yml](../src/main/resources/application.yml) 和 [application-mysql.yml](../src/main/resources/application-mysql.yml) 为准。

### 浏览器保存什么

| 位置 | 内容 | 能否替代数据库备份 |
|---|---|---|
| 后端数据库 | 课程、待办、聊天消息 | 是核心业务数据，需要单独备份 |
| 浏览器 `localStorage` | 当前会话标识、主题和部分界面偏好 | 不能；它不等于聊天数据库 |
| 浏览器 `sessionStorage` | 当前标签页使用的 API 访问密钥与未发送草稿 | 不能，也不应写进导出文件 |
| 下载的 `.txt` / `.md` | 选中会话的用户与助手对话 | 只保存这一段对话，不包含全部业务表 |

本轮主题设置只保存在当前浏览器，不跨设备同步。清理浏览器存储可能清掉主题和选中会话，但不等于删除服务端消息。反过来，如果删除数据库文件，仅有浏览器界面设置无法恢复课程、待办或聊天。

## 5. 聊天历史、模型记忆、导出是三个不同范围

| 功能 | 数据范围 | 说明 |
|---|---|---|
| 数据库存储 | 已保存的全部消息 | 用户、助手、工具结果均可能存在 |
| 模型短期上下文 | 最近 10 条 `user/assistant` 消息 | 是 10 条消息，不是 10 轮对话；空内容会跳过 |
| 页面恢复历史 | 当前会话最近 200 条记录 | 这一限制作用在原始记录上，含工具记录；实际可见消息数可能少于 200 |
| 会话侧栏 | 按 `session_id` 聚合后的摘要 | 列表不需要加载每个会话的全部正文 |
| 导出当前会话 | 完整的 `user/assistant` 消息 | 从后端取完整内容，排除工具结果，不受页面 200 条限制 |

本轮最简导出提供 TXT 与 Markdown。TXT 适合直接阅读，Markdown 保留原始正文中的标题、代码或公式写法。两种格式都只是内容文件；不会额外读取设置中的访问密钥、模型配置密钥或数据库文件；如果消息正文中本身包含敏感文字，仍会按原文导出。导出不创建 `exports` 表，也没有自动导入功能。

模型只能看到最近的短期上下文，因此“左侧还找得到旧聊天”不代表“模型每次请求都能记住全部旧信息”。如果要长期记忆学习目标、偏好与课程习惯，需要增加独立记忆策略。

依据：[ChatService.java](../src/main/java/com/example/assistant/service/ChatService.java)、[MemoryService.java](../src/main/java/com/example/assistant/service/MemoryService.java)、`src/main/resources/static/`。

## 6. 当前单用户设计的边界

课程和待办接口没有读取登录账户，而是统一使用 `app.default-user-id`，默认值为 `u001`，可由 `APP_DEFAULT_USER_ID` 配置。聊天表不带用户标识，会话 ID 由前端产生或由接口调用者传入。侧栏查询面对的是当前部署中的历史会话，不是经过登录用户权限过滤的个人会话。

`APP_API_TOKEN` 是可选的共享访问密钥；配置后，`ApiTokenFilter` 要求 `/api/` 请求携带正确的 `X-API-Token`。它提供一层入口验证，但多个知道同一密钥的人仍然处于同一个应用数据空间，不能把它理解成独立账户登录和数据隔离。

当前适合个人运行或受控的单用户演示。如果要给多个人独立使用，需要先设计真实用户身份、会话归属和每个接口的权限检查，再开放共享访问。

依据：[CourseController.java](../src/main/java/com/example/assistant/controller/CourseController.java)、[TodoController.java](../src/main/java/com/example/assistant/controller/TodoController.java)、[ApiTokenFilter.java](../src/main/java/com/example/assistant/config/ApiTokenFilter.java)、[AppProperties.java](../src/main/java/com/example/assistant/config/AppProperties.java)。

## 7. 后续优化建议：按实际收益排序

以下建议尚未整体实现，应按需求选择，避免为了界面改版同时进行大规模重构。

### 优先级一：先让日程结果更可靠

| 建议 | 代码中的依据 | 改完后的收益 |
|---|---|---|
| 统一周次与目标日期计算 | `QueryCoursesTool`、`FindFreeTimeTool` 默认使用当前教学周；`DailyBriefService` 按星期取课，没有周次过滤 | 问“下周三”或查看简报时能使用对应日期的课程 |
| 明确单双周规则 | `DateUtils.isCourseActiveInWeek` 提取数字和范围，没有专门单双周语义；未识别文本可能当作生效 | 避免把“1-16周单周”当作每周都有课 |
| 无法确认周次时明确返回状态 | `FindFreeTimeTool` 无学期起始日期时未过滤，但说明文本仍写“已按当前教学周过滤” | 助手可以准确说明不确定性，不给出错误保证 |
| 统一日期、优先级与长度校验 | 创建待办时非法日期可能被解析为 `null`；创建优先级没有与更新相同的范围校验；部分字段缺少长度校验；`updateById` 默认忽略空值，清除已有截止时间需要明确的更新策略 | 错误输入能明确报错，减少不完整记录；支持明确清空日期（本版界面对已设日期要求填写，避免误报保存成功） |
| 统一应用时区 | 业务里广泛调用 `LocalDate.now()` / `LocalDateTime.now()`；JSON 的 `GMT+8` 配置不等于所有业务时钟固定在同一时区 | 部署到其他时区的服务器时，今天、截止时间和提醒一致 |
| 补齐简报失败降级 | `DailyBriefService` 只在回复为空时返回事实文本，模型调用抛异常会直接退出 | 模型服务不可用时仍能显示课程与待办事实 |

如果你最关心“查课与排计划别出错”，这一组比增加更多装饰按钮更有收益。

### 优先级二：完善聊天数据管理

1. **新增真正的会话表。** 建议后续设计 `t_chat_session(id, user_id, title, created_at, updated_at, pinned)`，消息通过 `session_id` 关联。这样可以保存自定义标题、置顶、归档和空会话；当前从消息聚合的方案更轻量，但不适合承载这些完整管理能力。
2. **历史分页与搜索。** 当前页面恢复仅取最近 200 条。可以按消息 ID 向前分页，侧栏按最近更新时间分页，搜索先支持标题，再按需要加入正文检索。
3. **按查询模式完善索引。** 建议关注消息 `(session_id, id)`、课程 `(user_id, day_of_week, start_time)`、待办 `(user_id, status, due_time)`。是否新增要结合已有索引与真实查询计划确认，避免重复索引。
4. **让导出和备份分工明确。** 单会话导出已经可满足保存对话；若要换电脑或迁移服务器，再增加全库备份与恢复。导出聊天文件不能代替恢复数据库的方案。
5. **引入版本化数据库迁移。** 当前重复执行 `CREATE TABLE IF NOT EXISTS` 不负责修改已有列。新增会话表或字段时，应提供明确迁移版本与回滚/备份步骤。

### 优先级三：提高长对话和工具执行体验

| 建议 | 当前情况 | 取舍 |
|---|---|---|
| 流式输出 | 普通 HTTP 请求一次性返回完整 `reply` | 可缩短用户感知等待，但需要前后端流式协议和错误恢复 |
| 长对话摘要与固定记忆 | 模型只用最近 10 条普通消息 | 应先定义哪些偏好要长期保存，避免每次塞入全部聊天导致成本增长 |
| 请求幂等与消息状态 | 用户消息在模型完成前保存；重复请求没有唯一请求 ID | 增加 `request_id`、状态和去重规则，减少刷新重试产生的重复待办 |
| 更可靠的待办去重 | 最近 5 分钟同标题直接复用，未区分不同截止时间，也未处理并发竞争 | 用请求幂等键处理重复提交，保留用户确实需要创建同名事项的能力 |
| 同会话并发控制 | 服务端未显式串行化同一 `session_id` 的请求 | 多标签页同时发送时，应保证上下文顺序和返回归属 |
| 可追溯的工具操作 | 工具结果存表，但没有完整调用 ID、请求 ID 或关联业务记录 | 需要操作历史时再增加关联字段，便于解释“哪次聊天创建了这项待办” |

### 按使用场景再决定的功能

- **多用户登录与权限：** 只有需要多个账号独立使用时再做，但在多人开放部署之前必须完成。
- **持续提醒：** 现有浏览器提醒依赖页面打开和通知授权；后端 `ReminderScheduler` 只把简报写到日志，没有推送通道。要实现关网页也收到提醒，需要独立的投递渠道与任务状态。
- **课程规范化：** 若要支持多学期、重复课程、临时调课，建议将“课程基本信息”和“上课时段/日期”分开，而不是不断扩展自由文本 `weeks`。
- **任务时间安排：** 如需自动占用学习时间，应给待办或计划增加开始时间、预计时长、重复规则等，而不是仅依据截止时间推断空闲。
- **更丰富的导出：** 长截图、PDF、批量导出在确有分享需求时再加。当前 TXT/Markdown 可覆盖最简单的保存需求。

## 8. 阅读代码的推荐入口

| 想了解的问题 | 优先阅读 |
|---|---|
| 系统怎样接收聊天 | `controller/ChatController.java` |
| AI 如何调用真实日程数据 | `service/ChatService.java`、`tools/ToolRegistry.java` |
| 聊天保存和恢复 | `service/MemoryService.java`、`mapper/ChatMessageMapper.java` |
| 数据库有哪些字段 | `src/main/resources/schema.sql`、`entity/` |
| 模型有哪些行为约束 | `service/PromptBuilder.java` |
| 时间和教学周如何计算 | `common/DateUtils.java`、`tools/QueryCoursesTool.java`、`tools/FindFreeTimeTool.java` |
| 真实模型配置 | `config/LlmProperties.java`、`llm/OpenAiCompatibleLlmClient.java`、`application.yml` |
| 部署为何出现不同数据 | `application.yml` 中的 H2 路径、`application-mysql.yml` 中的 profile 配置 |

Java 相对路径仍以 `src/main/java/com/example/assistant/` 为起点。后续改进应先确定你最关心的是日程准确性、聊天体验还是多用户部署，再选择对应的一组改动。

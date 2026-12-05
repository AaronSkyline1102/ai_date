# ai_date 优化说明

## 本次修改

1. **Docker 构建产物**：Dockerfile 的 COPY 路径改为与 pom.xml 中 `artifactId=ai_date`、`version=1.0-SNAPSHOT` 一致的 `ai_date-1.0-SNAPSHOT.jar`。
2. **配置与数据库安全**：关闭默认 H2 Console；数据库密码、MySQL 地址和账号改为环境变量；MySQL profile 不再每次启动执行 schema 初始化；关闭 SQL 参数控制台输出；应用日志级别调整为 INFO；移除大模型原始响应及供应商错误响应正文的日志/异常回显。
3. **API 访问保护**：增加可配置的共享 API Token 过滤器。部署时设置 `APP_API_TOKEN` 后，`/api/**` 必须携带 `X-API-Token`；网页端提供“设置访问密钥”入口。未设置该环境变量时为本地开发兼容模式，不启用令牌校验。它是部署级共享密钥，不等同于完整的多用户账号、角色和权限系统。
4. **数据修改范围**：课程删除、待办删除和状态更新增加 user_id 条件，避免仅凭记录 ID 修改其他用户的数据；待办状态限定为 0/1。
5. **课程周次**：新增教学周计算与周次范围解析，支持 `1-2周,9-10周`、`第3周、5周` 等格式。周概览、课程查询和空闲时间计算会在配置学期起始日期后按教学周过滤。
6. **空闲时间算法**：处理重叠课程、课程超出 08:00-22:00 的边界情况；非法时间格式不再静默转换成 00:00。
7. **AI 异常恢复**：模型调用异常时返回可恢复提示并保存到对话历史；工具错误 JSON 使用 JSON 序列化，避免错误文本破坏 JSON 格式。
8. **会话续聊**：网页会话 ID 持久保存在浏览器 localStorage；刷新/重新打开页面会恢复最近 200 条历史消息，不再每次加载都创建新会话。
9. **前端管理能力**：增加课程删除、待办完成/删除操作；新增浏览器到期提醒。提醒只在用户授权通知且网页保持打开时工作，当前不是后台推送服务。
10. **测试与仓库清理**：增加教学周解析和教学周计算单元测试；将 `target/`、`data/`、`.idea/`、日志加入忽略规则，交付包不包含本机数据库、IDE 工作区和编译产物。

## 运行配置

### 本地开发

```bash
# JDK 17+、Maven 3.9+
mvn clean test
mvn spring-boot:run
```

本地默认使用 H2 文件数据库。AI 调用需要设置 `LLM_API_KEY`；如需离线演示，可将 `llm.mock` 设为 `true`。

### Docker

```bash
docker build -t ai-date .
docker run --rm -p 8080:8080 \
  -e LLM_API_KEY='你的模型密钥' \
  -e APP_API_TOKEN='请替换为足够长的随机密钥' \
  -e SEMESTER_START_DATE='2026-09-07' \
  ai-date
```

网页打开后点击“设置访问密钥”，输入同一个 `APP_API_TOKEN`。学期起始日期应填写第一教学周周一；不配置时不会根据周次字符串过滤课程。

### MySQL

```bash
SPRING_PROFILES_ACTIVE=mysql \
DB_URL='jdbc:mysql://数据库地址:3306/schedule_assistant?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=true' \
DB_USERNAME='数据库用户名' DB_PASSWORD='数据库密码' \
APP_API_TOKEN='长随机密钥' java -jar target/ai_date-1.0-SNAPSHOT.jar
```

## 验证情况与未完成项

- 已用 Node.js 对页面内联 JavaScript 执行语法检查。
- 当前执行环境没有安装 Maven，因此未能在此环境实际运行 `mvn clean test`、Spring Boot 启动测试或 Docker 构建；请在有 JDK 17+、Maven 和 Docker 的环境复测。
- 共享 API Token 是基础访问门禁；项目仍使用单一 `APP_DEFAULT_USER_ID`，尚未实现用户注册/登录、密码哈希、JWT/Session、角色权限及用户数据隔离的完整多租户体系。
- 浏览器提醒依赖网页运行和通知权限；若要网页关闭后仍可靠推送，需要进一步接入 Web Push（VAPID）或邮件/短信推送服务。
- 周次过滤依赖准确的 `SEMESTER_START_DATE`。单双周规则、节假日调课和临时停课目前未纳入课程规则引擎。

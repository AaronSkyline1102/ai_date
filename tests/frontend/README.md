# 可选：前端行为测试

运行正式 Spring Boot 应用不需要 Node.js。这个目录仅供开发时检查会话切换、导出、主题记忆和安全文本渲染。

本测试使用 jsdom 31.0.1，其 Node.js 版本要求已写在 `package.json` 的 `engines` 中。进入当前目录后执行：

```bash
npm install
npm test
```

它通过受控 DOM 与模拟 API 验证 11 组应用行为，以及 3 组富文本渲染断言，输出 `results.json`。不访问真实模型，不修改数据库。

jsdom 不等于真实浏览器布局测试；本次交付另使用 Chromium 检查了桌面/手机页面，并做过真实 Spring Boot/H2 联调。结果与截图在项目的 `docs/` 中。

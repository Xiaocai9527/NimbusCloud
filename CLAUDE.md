# CLAUDE.md

本文件为 Claude Code (claude.ai/code) 在此代码库中工作时提供指导。

## 项目概述

NimbusCloud 是一个基于 Netty 的文件服务器和云存储系统，集成了 AI 聊天功能。项目使用 Java 和 Kotlin 开发，通过 Gradle 构建。

**技术栈：**
- Netty（核心框架）
- Java 21 + Kotlin 1.9.20
- Gradle 7.4+
- MySQL（使用 HikariCP）
- Gson、OkHttp
- 其他：ZXing（二维码）、adblib、jaudiotagger

## 构建和运行命令

**启动服务器：**
```bash
./gradlew start
```

**停止服务器：**
```bash
./gradlew stop
```

**运行测试：**
```bash
./gradlew test
```

**构建项目：**
```bash
./gradlew build
```

**运行单个测试类：**
```bash
./gradlew test --tests TestCase
```

## 架构

### 核心组件

**入口点：** `src/main/java/Main.java`
- 初始化 `PythonScriptScheduler` 用于自动化任务
- 从 `config.properties` 配置 `StarterParams` 凭证
- 启动 `ServerStarter`

**服务器初始化：** `core/src/main/java/space/xiaocai/ServerStarter.java`
- 在端口 8080（默认）上设置 Netty 服务器
- 初始化日志到 `{path}/logs/server_log_YYYYMMDD.log`
- 通过 `DataManager` 配置数据库连接
- 向 `Router` 注册 API 实现
- 设置 Netty 管道：HttpServerCodec → HttpObjectAggregator → ChunkedWriteHandler → CorsHandler → ApiHandler → AuthHandler → CoreServerHandler

### 请求路由系统

**路由器：** `core/src/main/java/space/xiaocai/router/Router.kt`
- 使用反射的基于注解的路由
- 动态注册带有 `@RequestMapper` 注解的方法
- 根据注解解析请求参数：
  - `@RequestBody` - JSON 正文反序列化
  - `@RequestQuery` - URL 查询参数
  - `@RequestPath` - URL 路径段
  - `@RequestPart` - Multipart 表单数据
  - `@RequestContext` - Netty ChannelHandlerContext
  - `@RequestSelf` - 完整的 FullHttpRequest 对象
  - `@IPAddress` - 客户端 IP 地址
- 支持 `@Async` 注解用于异步处理器

### API 层

**API 接口：** `core/src/main/java/space/xiaocai/api/`
- `ChatApi` - AI 聊天端点（OpenAI、Discord、Coze 代理）
- `FileApi` - 文件上传/下载/浏览
- `MediaApi` - 媒体元数据和流式传输
- `AutoScriptApi` - Python 脚本自动化控制
- `UserApi` - 用户管理

**实现：** `core/src/main/java/space/xiaocai/impl/`
- 每个 API 接口都有对应的 `*Impl` 类
- `ChatApiImpl.kt` - 管理聊天后端、API 密钥池、对话上下文、流式响应
- `FileApiImpl.java` - 处理文件操作
- `MediaApiImpl.java` - 使用 jaudiotagger 处理媒体文件
- `AutoScriptApiImpl.kt` - 控制定时 Python 脚本

### 数据层

**数据库：** `core/src/main/java/space/xiaocai/db/DataManager.java`
- 通过 HikariCP 管理 MySQL 连接
- 从 `config.properties` 配置连接：
  - `jdbc_url` - 数据库 URL
  - `sql_user_name` - 用户名
  - `sql_pwd` - 密码

**数据模型：** `core/src/main/java/space/xiaocai/data/`
- API 的请求/响应 POJO
- 使用 Gson 进行 JSON 序列化
- 部分模型使用 AutoValue 和 Gson 扩展

### 配置

**config.properties** - 主配置文件：
- `authorization` - API 授权令牌
- `web_name` / `web_pwd` - Web 界面凭证
- `sql_user_name` / `sql_pwd` - 数据库凭证
- `chat_url` / `chat_key` - AI 聊天后端配置
- `jdbc_url` - MySQL 连接字符串

**路径配置：** `Main.java:getPath()`
- 返回平台特定的文件存储根路径
- Windows：`G:\`
- macOS：`/Users/xiaokun_mac`
- Linux：`/media/xiaokun/Elements`（带回退逻辑）

## 主要功能

### AI 聊天集成
- 代理请求到多个聊天后端（OpenAI、Discord、Coze）
- API 密钥池管理用于速率限制
- 每用户对话上下文
- 流式响应支持
- Web 界面位于 `/h5/ai.html`

### 文件服务器
- 基于 Web 的文件浏览 `http://127.0.0.1:8080/`
- 拖放文件上传
- 视频流式传输支持
- 日志文件上传 API
- 文件分享的二维码生成

### 自动化
- `PythonScriptScheduler` 定时执行 Python 脚本
- 默认脚本：`{path}/tools/updateRules.py`
- 通过 `AutoScriptApi` 控制

## 开发说明

### 添加新的 API 端点

1. 在 `core/src/main/java/space/xiaocai/api/` 中定义接口方法
2. 使用 `@RequestMapper(value = "/path", method = Enums.RequestMethod.POST)` 注解
3. 使用参数注解（`@RequestBody`、`@RequestQuery` 等）
4. 在对应的 `*Impl` 类中实现
5. 在 `ServerStarter.java` 构造函数中注册

### 处理器管道顺序
请求按以下顺序流经处理器：
1. `ApiHandler` - 通过 Router 路由到 API 方法
2. `AuthHandler` - 验证凭证
3. `CoreServerHandler` - 提供静态文件和处理文件操作

### 日志
- 使用 `java.util.logging`
- 日志文件：`{path}/logs/server_log_YYYYMMDD.log`
- 每个文件最大 10MB，50 个文件轮转
- 使用 `LogUtil.logInfo()`、`LogUtil.logError()` 记录日志

### 数据库架构
- 数据库连接在 `config.properties` 中配置
- 架构由 `DataManager` 管理
- 字符编码：UTF-8（在 `custom.cnf` 中配置）

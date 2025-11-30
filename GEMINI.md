# NimbusCloud/雨云项目

## 项目概述

NimbusCloud/雨云是一个基于 Netty 实现的文件服务器和云盘，它还扩展实现了 RestApi 路由功能，可以快速对外提供接口能力。该项目使用 Java 和 Kotlin 混合编写，并利用 Gradle 进行构建。

主要技术栈包括：

*   **核心框架**: Netty
*   **语言**: Java, Kotlin
*   **构建工具**: Gradle
*   **JSON 处理**: Gson
*   **HTTP 客户端**: OkHttp
*   **数据库**: MySQL
*   **其他**: ZXing (二维码), adblib, jaudiotagger

项目的主要功能包括：

*   **核心文件服务器功能**:
    *   提供基于 Web 的文件和目录浏览。
    *   支持文件的上传（包括拖拽上传）和下载。
    *   实现了视频文件的在线流式播放。
    *   提供专门的 API 用于上传日志文件。

*   **Restful API 框架**:
    *   内置一个基于注解的自定义路由框架 (`@RequestMapper`)，可以快速开发新的 API 接口。
    *   支持 JSON、查询参数、multipart/form-data 等多种请求格式。
    *   集成了 CORS 和基础的密码认证。

*   **AI 聊天集成**:
    *   整合了类似 ChatGPT 的功能，并提供了一个 Web 界面 (`ai.html`) 进行交互。
    *   支持连接到多个聊天后端，包括 OpenAI (GPT-3.5-turbo)、Discord 和 Coze。
    *   实现了 API 密钥池管理，以处理多个用户和速率限制。
    *   为每个用户维护对话上下文，以实现连续对话。
    *   支持流式响应，以提供更具响应性的用户体验。
    *   可以充当客户端和聊天后端之间的代理。

*   **自动化与脚本执行**:
    *   具备定时执行 Python 脚本的能力 (`PythonScriptScheduler`)，可用于自动化任务。
    *   提供了 `AutoScriptApi` 来管理和控制这些自动化脚本。

*   **媒体库功能**:
    *   能够读取 MP3 等音频文件的元数据 (`jaudiotagger` 依赖)，暗示了其具备媒体库管理的能力。
    *   `MediaApi` 接口专门用于处理媒体相关的请求。

*   **设备集成与工具**:
    *   集成了 `adblib`，具备通过 Android 调试桥 (ADB) 与安卓设备交互的潜力。
    *   支持生成二维码 (`zxing` 依赖)，可能用于方便地分享文件链接。

## 构建和运行

### 环境要求

*   JDK 11 或更高版本
*   Gradle 7.4 或更高版本

### 启动应用

使用以下命令启动应用程序：

```bash
./gradlew start
```

该命令会执行 `run` 任务来启动服务器。

### 停止应用

使用以下命令停止应用程序：

```bash
./gradlew stop
```

## 开发约定

### API 定义

API 接口在 `core/src/main/java/space/xiaocai/api` 目录中定义。接口使用自定义注解来映射 HTTP 请求，例如：

*   `@RequestMapper`: 定义 URL 路径和 HTTP 方法。
*   `@RequestBody`: 标记要从请求正文中反序列化的参数。
*   `@RequestPath`: 标记要从 URL 路径中提取的参数。
*   `@RequestQuery`: 标记要从 URL 查询字符串中提取的参数。
*   `@RequestPart`: 标记要从 multipart/form-data 请求中提取的部分。

### 路由

`Router.kt` 类负责处理所有传入的 HTTP 请求，并根据请求的 URL 和方法将其分派给正确的 API 方法。它使用反射来动态地注册和调用 API 方法。

### 数据库

项目使用 `DataManager.java` 来管理数据库连接。

### 日志

项目使用 `java.util.logging` 进行日志记录，并将日志输出到文件中。

## Jenkins Pipeline (CI/CD)

项目中的 `Jenkinsfile` 使用声明式 Pipeline 语法 (Declarative Pipeline) 定义了一个自动化的持续集成和持续部署 (CI/CD) 流程。

### Pipeline 语法简介

Jenkins Pipeline 是一种将 CI/CD 流程代码化的脚本。声明式语法结构清晰，核心概念是将整个构建过程划分为不同的阶段 (Stage)，每个阶段包含若干步骤 (Step)。

### `Jenkinsfile` 解析

1.  **`pipeline { ... }`**: 定义整个流水线的根元素。
2.  **`agent any`**: 指定流水线在任何可用的 Jenkins 节点上执行。
3.  **`environment { ... }`**: 定义全局环境变量，如此处的 `DEPLOY_DIR`。
4.  **`stages { ... }`**: 包含所有按顺序执行的阶段 (Stage)。
5.  **`stage('Build & Test')`**: 第一个阶段，用于构建和测试代码。如果失败，流水线将停止。
6.  **`steps { ... }`**: 包含阶段内要执行的具体操作。
7.  **`sh '...'`**: 执行 shell 命令，例如 `./gradlew clean build`。
8.  **`stage('Deploy to Local')`**: 第二个阶段，用于部署应用。
9.  **`dir("...")`**: 切换到指定目录执行命令。
10. **`withEnv([...])`**: 为内部命令设置临时环境变量，`JENKINS_NODE_COOKIE=dontKillMe` 是一个防止 Jenkins 杀死后台进程的技巧。
11. **`post { ... }`**: 定义流水线执行完毕后的操作，例如根据成功 (`success`) 或失败 (`failure`) 发送通知。

该 Pipeline 实现了以下自动化流程：
1.  **构建与测试**: 确保代码质量。
2.  **部署**: 拉取最新代码，停止旧服务，并以 `nohup` 方式在后台启动新服务。
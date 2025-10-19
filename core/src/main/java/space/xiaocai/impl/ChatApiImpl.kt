package space.xiaocai.impl

import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import io.netty.channel.ChannelFuture
import io.netty.channel.ChannelFutureListener
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.*
import io.netty.handler.stream.ChunkedStream
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import space.xiaocai.api.ChatApi
import space.xiaocai.configs.AppConfig
import space.xiaocai.data.*
import space.xiaocai.db.DataManager
import space.xiaocai.interceptor.CustomLogger
import space.xiaocai.util.*
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import java.util.concurrent.*

class ChatApiImpl(private val gson: Gson, private val dataManager: DataManager) : ChatApi {

    // ... (保留其他方法和变量)
    // 伴生对象, 类似java 的类静态变量
    companion object {
        private const val AUTHORIZATION_HEADER = "Authorization"
        private const val SERVER_NAME = HttpResUtil.SERVER_NAME
    }

    // 创建自定义 Logger 实例
    private val customLogger = CustomLogger()

    // 创建 HttpLoggingInterceptor 实例，并设置自定义 Logger
    private val bodyLoggingInterceptor = HttpLoggingInterceptor(customLogger).apply {
        level = HttpLoggingInterceptor.Level.BODY // 设置日志级别
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(100, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .writeTimeout(100, TimeUnit.SECONDS)
        .addInterceptor(bodyLoggingInterceptor)
        .build()

    private val headerLoggingInterceptor = HttpLoggingInterceptor(customLogger).apply {
        level = HttpLoggingInterceptor.Level.NONE // 设置日志级别
    }
    private val proxyClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(1000, TimeUnit.SECONDS)
        .readTimeout(1000, TimeUnit.SECONDS)
        .writeTimeout(1000, TimeUnit.SECONDS)
        .addInterceptor(headerLoggingInterceptor)
        .build()

    private val ipChatMsgRecords = HashMap<String, MutableList<ChatRequestMessage>>()
    private var chatKeys: BlockingQueue<String> = getChatKeys()
    private val singleExecutors = Executors.newSingleThreadExecutor()

    private fun getChatKeys(): BlockingQueue<String> {
        return LinkedBlockingQueue(listOf(*AppConfig.getInstance().chatKey.split(",").toTypedArray()))
    }

    override fun proxyChat(chatRealRequest: ChatRealRequest?): ChatRealResponse {
        if (handleEmptyKey(chatRealRequest!!.context()!!)) {
            return ChatRealResponse.EMPTY
        }
        val key: String
        try {
            LogUtil.logInfo("before take chatKeys size:${chatKeys.size}")
            key = chatKeys.take()
            LogUtil.logInfo("after take chatKeys size:${chatKeys.size}")
        } catch (e: InterruptedException) {
            LogUtil.logError("chat request IOException e:", e)
            throw RuntimeException(e)
        }
        val appConfig = AppConfig.getInstance()
        val url = appConfig.chatUrl

        val proxyRequest = ChatRealRequest.newBuilder().model(chatRealRequest.model())
            .messages(chatRealRequest.messages())
            .stream(true)
            .build();
        val jsonBody = gson.toJson(proxyRequest)
        val mediaType = "application/json".toMediaTypeOrNull()
        val body = RequestBody.create(mediaType, jsonBody.toByteArray())
        val request = Request.Builder()
            .header(AUTHORIZATION_HEADER, "Bearer $key")
            .header(HttpHeaderNames.CONTENT_TYPE.toString(), HttpHeaderValues.APPLICATION_JSON.toString())
            .url(url)
            .post(body)
            .build()

        chatRealRequest.context()?.let {
            LogUtil.logInfo("start enqueue...")
            val callback = ProxyChatCallback(it, key, gson, chatKeys, singleExecutors, Collections.emptyList())
            proxyClient.newCall(request).enqueue(callback)
        }
        return ChatRealResponse.EMPTY
    }

    private fun handleEmptyKey(context: ChannelHandlerContext): Boolean {
        if (chatKeys.isEmpty()) {
            writeAndFlush(
                OutChatResponse.create(
                    "服务器 token 耗尽, 请联系管理员更新...qq:838494268",
                    Const.EMPTY,
                    0,
                    0.0
                ), context
            )
            return true
        }
        return false;
    }

    override fun chat(chatRequest: ChatRequest): ChatResponse {
        if (handleEmptyKey(chatRequest.context()!!)) {
            return ChatResponse.EMPTY
        }
        val key: String
        try {
            LogUtil.logInfo("before take chatKeys size:${chatKeys.size}")
            key = chatKeys.take()
            LogUtil.logInfo("after take chatKeys size:${chatKeys.size}")
        } catch (e: InterruptedException) {
            LogUtil.logError("chat request IOException e:", e)
            HttpResUtil.serverError(chatRequest.context()!!)
            throw RuntimeException(e)
        }

        val appConfig = AppConfig.getInstance()
        val url = appConfig.chatUrl
        val message = chatRequest.content()
        val requestMessage = ChatRequestMessage.create("user", message)
        val messageList: MutableList<ChatRequestMessage>
        if (ipChatMsgRecords.containsKey(chatRequest.ipAddress())) {
            messageList = ipChatMsgRecords[chatRequest.ipAddress()]!!
            if (messageList.size >= 10) {
                messageList.removeAt(0)
                messageList.removeAt(0)
            }
        } else {
            messageList = ArrayList()
            ipChatMsgRecords[chatRequest.ipAddress()!!] = messageList
        }

        LogUtil.logInfo(
            "chat server ip nums:${ipChatMsgRecords.size},chat url:${
                chatRequest.ipAddress()
            },chat messages size:${messageList.size}"
        )
        messageList.add(requestMessage)

        val chatRealRequest = ChatRealRequest.newBuilder().model("gpt-3.5-turbo")
            .messages(messageList)
            .stream(false)
            .build()
        val jsonBody = gson.toJson(chatRealRequest)
        val mediaType = "application/json".toMediaTypeOrNull()
        val body = RequestBody.create(mediaType, jsonBody.toByteArray())
        val request = Request.Builder()
            .header(AUTHORIZATION_HEADER, "Bearer $key")
            .header(HttpHeaderNames.CONTENT_TYPE.toString(), HttpHeaderValues.APPLICATION_JSON.toString())
            .url(url)
            .post(body)
            .build()

        val chatCallback = ChatCallback(
            chatRequest,
            dataManager,
            messageList,
            gson,
            ipChatMsgRecords,
            chatKeys,
            key,
            singleExecutors
        )
        client.newCall(request).enqueue(chatCallback)
        return ChatResponse.EMPTY
    }

    override fun chatStream(chatRequest: ChatRequest): ChatResponse {
        if (handleEmptyKey(chatRequest.context()!!)) {
            return ChatResponse.EMPTY
        }
        val key: String
        try {
            LogUtil.logInfo("before take chatKeys size:${chatKeys.size}")
            key = chatKeys.take()
            LogUtil.logInfo("after take chatKeys size:${chatKeys.size}")
        } catch (e: InterruptedException) {
            LogUtil.logError("chat request IOException e:", e)
            HttpResUtil.serverError(chatRequest.context()!!)
            throw RuntimeException(e)
        }

        val appConfig = AppConfig.getInstance()
        val url = appConfig.chatUrl
        val message = chatRequest.content()
        val requestMessage = ChatRequestMessage.create("user", message)
        val messageList: MutableList<ChatRequestMessage>
        if (ipChatMsgRecords.containsKey(chatRequest.ipAddress())) {
            messageList = ipChatMsgRecords[chatRequest.ipAddress()]!!
            if (messageList.size >= 10) {
                messageList.removeAt(0)
                messageList.removeAt(0)
            }
        } else {
            messageList = ArrayList()
            ipChatMsgRecords[chatRequest.ipAddress()!!] = messageList
        }

        LogUtil.logInfo(
            "chat server ip nums:${ipChatMsgRecords.size},chat url:${
                chatRequest.ipAddress()
            },chat messages size:${messageList.size}"
        )
        messageList.add(requestMessage)
        //LogUtil.logInfo("messageList:$messageList")

        val chatRealRequest = ChatRealRequest.newBuilder().model("gpt-3.5-turbo")
            .messages(messageList)
            .stream(true)
            .build()
        val jsonBody = gson.toJson(chatRealRequest)
        val mediaType = "application/json".toMediaTypeOrNull()
        val body = RequestBody.create(mediaType, jsonBody.toByteArray())
        val request = Request.Builder()
            .header(AUTHORIZATION_HEADER, "Bearer $key")
            .header(HttpHeaderNames.CONTENT_TYPE.toString(), HttpHeaderValues.APPLICATION_JSON.toString())
            .url(url)
            .post(body)
            .build()

        val callback = ProxyChatCallback(chatRequest.context()!!, key, gson, chatKeys, singleExecutors, messageList)
        proxyClient.newCall(request).enqueue(callback)
        return ChatResponse.EMPTY
    }

    override fun chatStreamCopy(chatRequest: ChatRequest): ChatResponse {
        if (handleEmptyKey(chatRequest.context()!!)) {
            return ChatResponse.EMPTY
        }
        val key: String
        try {
            LogUtil.logInfo("before take chatKeys size:${chatKeys.size}")
            key = chatKeys.take()
            LogUtil.logInfo("after take chatKeys size:${chatKeys.size}")
        } catch (e: InterruptedException) {
            LogUtil.logError("chat request IOException e:", e)
            HttpResUtil.serverError(chatRequest.context()!!)
            throw RuntimeException(e)
        }

        val appConfig = AppConfig.getInstance()
        val url = appConfig.chatUrl
        val message = chatRequest.content()
        val requestMessage = ChatRequestMessage.create("user", message)
        val messageList: MutableList<ChatRequestMessage>
        if (ipChatMsgRecords.containsKey(chatRequest.ipAddress())) {
            messageList = ipChatMsgRecords[chatRequest.ipAddress()]!!
            if (messageList.size >= 10) {
                messageList.removeAt(0)
                messageList.removeAt(0)
            }
        } else {
            messageList = ArrayList()
            ipChatMsgRecords[chatRequest.ipAddress()!!] = messageList
        }

        LogUtil.logInfo(
            "chat server ip nums:${ipChatMsgRecords.size},chat url:${
                chatRequest.ipAddress()
            },chat messages size:${messageList.size}"
        )
        messageList.add(requestMessage)
        LogUtil.logInfo("messageList:$messageList")

        val chatRealRequest = ChatRealRequest.newBuilder().model("gpt-3.5-turbo")
            .messages(messageList)
            .stream(true)
            .build()
        val jsonBody = gson.toJson(chatRealRequest)
        val mediaType = "application/json".toMediaTypeOrNull()
        val body = RequestBody.create(mediaType, jsonBody.toByteArray())
        val request = Request.Builder()
            .header(AUTHORIZATION_HEADER, "Bearer $key")
            .header(HttpHeaderNames.CONTENT_TYPE.toString(), HttpHeaderValues.APPLICATION_JSON.toString())
            .url(url)
            .post(body)
            .build()

//        val callback = ChatStreamCallback(chatRequest.context()!!, key, gson, chatKeys, singleExecutors, messageList)
//        proxyClient.newCall(request).enqueue(callback)
        return ChatResponse.EMPTY
    }

    override fun chatStreamDiscord(promt: String, context: ChannelHandlerContext): ChatResponse {
        LogUtil.logInfo("chat discord promt:%s", promt)
        val callback = DiscordChatStreamCallback(context, gson)
        val request = Request.Builder()
            .url("http://127.0.0.1:9000/api/ChatStream?name=0abea51770e5dd7d&prompt=${promt}")
            .build()
        proxyClient.newCall(request).enqueue(callback)
        return ChatResponse.EMPTY
    }

    override fun cozeStream(chatRequest: ChatRequest): ChatResponse {
        LogUtil.logInfo("cozeStream chatRequest:$chatRequest")
        val context = chatRequest.context()
        val client = OkHttpClient.Builder()
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .build()

        // 构建数据
        val message = Message(
            role = "user",
            content = chatRequest.content(),
            contentType = "text"
        )
        val requestData = RequestData(
            botId = "7378924231100481537",
            userId = "123456789",
            stream = true,
            autoSaveHistory = true,
            additionalMessages = listOf(message)
        )

        // 将数据类转换为 JSON
        val json = Gson().toJson(requestData)

        val requestBody = RequestBody.create("application/json; charset=utf-8".toMediaType(), json)

        val request = Request.Builder()
            .url("https://api.coze.com/v3/chat")
            .post(requestBody)
            .addHeader("Authorization", "Bearer pat_YdL0AJgLWEcEeDLTnn646T9r7Oqs26icox2tBfggnpGgwkCfnLwzB8BqQocz7GJW")
            .addHeader("Content-Type", "application/json")
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                LogUtil.logError("proxyChat request IOException e:", e)
                ChatUtil.handleInnerError(singleExecutors, gson, context)
            }

            override fun onResponse(call: Call, response: Response) {
                LogUtil.logInfo("proxy res suc:${response.isSuccessful}")
                if (!response.isSuccessful) {
                    LogUtil.logError(
                        "proxyChat request error, response code:${response.code}, message:${response.message}"
                    )
                    ChatUtil.handleWhenError(singleExecutors, gson, context)
                    if (response.code == 403) {
                        AppConfig.getInstance().chatKey = chatKeys.joinToString { "," }
                    }
                } else {
                    val stream = response.body!!.byteStream()
                    val res: HttpResponse = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
                    // Write the initial response
                    context?.write(res)
                    // Write the content using ChunkedStream
                    val sendFileFuture: ChannelFuture? = context?.writeAndFlush(ChunkedStream(stream))
                    sendFileFuture?.addListener(ChannelFutureListener.CLOSE)
                }
            }
        })
        return ChatResponse.EMPTY
    }

    private fun writeAndFlush(chatResponse: OutChatResponse?, context: ChannelHandlerContext) {
        val buf: ByteBuf = Unpooled.wrappedBuffer(
            gson.toJson(chatResponse).toByteArray(Charsets.UTF_8)
        )
        val res = DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, buf, true)
        val headers = res.headers()
        headers.add(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE)
        headers.add(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8")
        context.writeAndFlush(res)?.addListener(ChannelFutureListener.CLOSE)
    }

    override fun updateToken(tokens: ChatToken) {
        val appConfig = AppConfig.getInstance()
        val url = appConfig.updateTokenUrl
        val chatKey = tokens.tokens().joinToString(",")
        LogUtil.logInfo("updateToken chatKey:$chatKey")
        appConfig.chatKey = chatKey
        chatKeys = getChatKeys()
        val requestBody = gson.toJson(tokens.tokens())
        val body = requestBody.toRequestBody("application/json".toMediaTypeOrNull())
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Authorization", appConfig.authorization)
            .patch(body)
            .build()

        try {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                LogUtil.logError(
                    "updateToken request error, response code:${response.code}, message:${response.message}"
                )
                throw IOException("Unexpected code $response")
            }
            LogUtil.logInfo("updateToken success ,value:$tokens ")
        } catch (e: IOException) {
            LogUtil.logError("updateToken request IOException e:", e)
            throw RuntimeException(e)
        }
    }

    override fun addToken(token: String) {
        val trimmedToken = token.trim()
        LogUtil.logInfo("chatKeys:$chatKeys")
        if (!chatKeys.contains(trimmedToken)) {
            chatKeys.add(trimmedToken)
            val joinToString = chatKeys.toTypedArray().joinToString(separator = ",")
            LogUtil.logInfo("joinToString:$joinToString")
            AppConfig.getInstance().chatKey = joinToString
        }
    }

    override fun updateClashSubs(subs: String?) {
        // save subs to path/tools/clashSubs.txt
        val path = PathUtil.getPath()
        // tools exit
        val toolsDir = File(path, "tools")
        val clashSubsFile = File(toolsDir, "clashSubs.txt")
        try {
            // 确保 tools 目录存在
            if (!toolsDir.exists()) {
                toolsDir.mkdirs()
            }

            // 写入内容到文件（如果文件不存在会自动创建，如果存在会覆盖内容）
            clashSubsFile.writeText(subs ?: "", Charsets.UTF_8)

            LogUtil.logInfo("Clash订阅已成功保存到: ${clashSubsFile.absolutePath}")
        } catch (e: Exception) {
            LogUtil.logError("保存Clash订阅失败: ${e.message}")
        }

    }

    override fun clearChat(chatClearRequest: ChatClearRequest?) {
        val ipAddress = chatClearRequest?.ipAddress()
        LogUtil.logInfo("clear chat ipAddress:$ipAddress;res:${ipChatMsgRecords.remove(ipAddress)}")
    }

    override fun addMessage(chatMessage: ChatMessage) {
        LogUtil.logInfo("addMessage ip:%s,message:%s", chatMessage.ipAddress(), chatMessage.message())
        val messageList: MutableList<ChatRequestMessage>
        if (ipChatMsgRecords.containsKey(chatMessage.ipAddress())) {
            messageList = ipChatMsgRecords[chatMessage.ipAddress()]!!
            messageList.add(ChatRequestMessage.create("assistant", chatMessage.message()))
        } else {
            messageList = ArrayList()
            ipChatMsgRecords[chatMessage.ipAddress()!!] = messageList
        }
        LogUtil.logInfo("messageList size:%d", messageList.size)
    }

    override fun getChatListToday(): List<ChatResponse> {
        return dataManager.chatResponseToday
    }

    override fun getChatListSizeToday(): ChatCount {
        return ChatCount.create(chatListToday.size)
    }

    override fun getChatListHistory(): List<ChatResponse> {
        return dataManager.allChatResponse
    }


    private class ProxyChatCallback(
        private val context: ChannelHandlerContext,
        private val key: String,
        private val gson: Gson,
        private val chatKeys: BlockingQueue<String>,
        private val singleExecutors: ExecutorService,
        private val messageList: MutableList<ChatRequestMessage>
    ) : Callback {

        override fun onFailure(call: Call, e: IOException) {
            LogUtil.logError("proxyChat request IOException e:", e)
            chatKeys.offer(key)
            ChatUtil.handleInnerError(singleExecutors, gson, context)
        }

        override fun onResponse(call: Call, response: Response) {
            chatKeys.offer(key)
            LogUtil.logInfo("proxy res suc:${response.isSuccessful}")
            if (!response.isSuccessful) {
                LogUtil.logError(
                    "proxyChat request error, response code:${response.code}, message:${response.message}"
                )
                ChatUtil.handleWhenError(singleExecutors, gson, context)
                if (response.code == 403) {
                    chatKeys.remove(key)
                    AppConfig.getInstance().chatKey = chatKeys.joinToString { "," }
                }
            } else {
                val stream = response.body!!.byteStream()
                val res: HttpResponse = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
                //res.headers().set(HttpHeaderNames.CONTENT_LENGTH, stream.available())

                // Write the initial response
                context.write(res)
                // Write the content using ChunkedStream
                val sendFileFuture: ChannelFuture = context.writeAndFlush(ChunkedStream(stream))
                sendFileFuture.addListener(ChannelFutureListener.CLOSE)
            }
        }
    }

    private class ChatCallback(
        private val chatRequest: ChatRequest,
        private val dataManager: DataManager,
        private val messageList: MutableList<ChatRequestMessage>,
        private val gson: Gson,
        private val ipChatMsgRecords: MutableMap<String, MutableList<ChatRequestMessage>>,
        private val chatKeys: BlockingQueue<String>,
        private val key: String,
        private val singleExecutors: ExecutorService
    ) : Callback {

        private val startTime: Long = System.currentTimeMillis()

        override fun onFailure(call: Call, e: IOException) {
            LogUtil.logError("chat request IOException e:", e)
            chatKeys.offer(key)
            LogUtil.logInfo("onFailure offer chatKeys size:${chatKeys.size}")
            //do not remove all, remove last question and first qa
            if (messageList.size > 2) {
                messageList.removeAt(messageList.size - 1)
                messageList.removeAt(0)
                messageList.removeAt(0)
            }
            if (messageList.isEmpty()) {
                ipChatMsgRecords.remove(chatRequest.ipAddress())
            }
            chatRequest.context()?.let { ChatUtil.handleWhenError(singleExecutors, gson, it) }
        }

        @Throws(IOException::class)
        override fun onResponse(call: Call, response: Response) {
            chatKeys.offer(key)
            LogUtil.logInfo("onResponse offer key :${key}; and chatKeys size:${chatKeys.size}")
            try {
                val json = response.body!!.string()
                val chatRealResponse = gson.fromJson(json, ChatRealResponse::class.java)

                val endTime = System.currentTimeMillis()

                // 计算执行时间并转换为秒
                val elapsedTimeInSeconds = (endTime - startTime) / 1000.0
                val chatResponse = ChatResponse.create(
                    chatRealResponse.choices()[0].message().content(),
                    chatRequest.content(),
                    System.currentTimeMillis(),
                    elapsedTimeInSeconds,
                    chatRequest.ipAddress()
                )
                val saveId = dataManager.saveChat(chatResponse)
                LogUtil.logInfo("insert id:$saveId")

                messageList.add(ChatRequestMessage.create("assistant", chatResponse.content()))

                chatRequest.context()?.let { ChatUtil.writeAndFlush(newChatResponse(chatResponse), gson, it) }
            } catch (e: Exception) {
                chatRequest.context()?.let { ChatUtil.handleWhenError(singleExecutors, gson, it) }
                chatKeys.remove(key)
                AppConfig.getInstance().chatKey = chatKeys.joinToString { "," }
                LogUtil.logError("onResponse error:", e)
            }
        }

        private fun newChatResponse(chatResponse: ChatResponse): OutChatResponse {
            return OutChatResponse.create(
                chatResponse.content(),
                chatResponse.title(),
                chatResponse.dateTime(),
                chatResponse.thinkTime()
            )
        }

    }

        override fun proxyChatCompletions(geminiChatRequest: GeminiChatRequest, context: ChannelHandlerContext): ChatResponse {
            val apiKey = "123456" // 您可以在这里修改您的 API Key
            val url = "http://127.0.0.1:5345/models/gemini-2.5-flash:streamGenerateContent?alt=sse&key=$apiKey"
    
            val mediaType = "application/json; charset=utf-8".toMediaType()
    
            // 从 GeminiChatRequest 构建 contents
            val contents = geminiChatRequest.messages.map { message ->
                val messageParts = when (val content = message.content) {
                    is String -> {
                        // 旧逻辑：如果 content 是字符串，则只包含一个 text part
                        listOf(mapOf("text" to content))
                    }
                    is List<*> -> {
                        // 新逻辑：如果 content 是列表，则解析为多模态 parts
                        (content as List<Map<String, Any>>).mapNotNull { part ->
                            when (part["type"] as? String) {
                                "text" -> mapOf("text" to part["text"])
                                "image_url" -> {
                                    val imageUrl = part["image_url"] as? Map<String, String>
                                    val url = imageUrl?.get("url")
                                    if (url != null && url.startsWith("data:image")) {
                                        val (mimeType, base64Data) = url.split(",").let {
                                            it[0].substringAfter(":").substringBefore(";") to it[1]
                                        }
                                        // Gemini API 需要的 inline_data 格式
                                        mapOf("inline_data" to mapOf("mime_type" to mimeType, "data" to base64Data))
                                    } else {
                                        null // 忽略无效的图片
                                    }
                                }
                                else -> null // 忽略未知类型
                            }
                        }
                    }
                    else -> {
                        // 兜底处理，或可以记录一个警告
                        emptyList()
                    }
                }

                mapOf(
                    "role" to if (message.role == "assistant") "model" else "user",
                    "parts" to messageParts
                )
            }
    
            // 动态构建请求体
            val requestData = mapOf(
                "contents" to contents,
                "generationConfig" to mapOf(
                    "temperature" to 0.7,
                    "maxOutputTokens" to 40960,
                    "thinkingConfig" to mapOf(
                        "includeThoughts" to true
                    )
                ),
                "tools" to listOf(
                    mapOf(
                        "google_search" to emptyMap<String, Any>()
                    )
                )
            )
            val jsonBody = gson.toJson(requestData)
            val requestBody = jsonBody.toRequestBody(mediaType)
    
            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream")
                .build()
    
            val ipAddress = HttpResUtil.getIpAddressFromChannel(context)
            proxyClient.newCall(request).enqueue(GeminiStreamCallback(context, dataManager, geminiChatRequest, ipAddress, gson))
            return ChatResponse.EMPTY // 返回 null 表示我们自己处理了响应
        }
    
    
        // --- START OF NEW INNER CLASS ---
        private class GeminiStreamCallback(
            private val context: ChannelHandlerContext,
            private val dataManager: DataManager,
            private val originalRequest: GeminiChatRequest,
            private val ipAddress: String,
            private val gson: Gson
        ) : Callback {
            private val fullContent = StringBuilder()
    
            override fun onFailure(call: Call, e: IOException) {
                LogUtil.logError("Gemini proxy request failed: $e")
                val errorResponse = DefaultFullHttpResponse(
                    HttpVersion.HTTP_1_1,
                    HttpResponseStatus.INTERNAL_SERVER_ERROR,
                    Unpooled.copiedBuffer("Proxy request failed: ${e.message}", Charset.defaultCharset())
                )
                context.writeAndFlush(errorResponse).addListener(ChannelFutureListener.CLOSE)
            }
    
            override fun onResponse(call: Call, response: Response) {
                try {
                    if (!response.isSuccessful) {
                        LogUtil.logError("Gemini proxy request got non-successful response: ${response.code}")
                        val errorResponse = DefaultFullHttpResponse(
                            HttpVersion.HTTP_1_1,
                            HttpResponseStatus.valueOf(response.code),
                            Unpooled.copiedBuffer("Upstream server error", Charset.defaultCharset())
                        )
                        context.writeAndFlush(errorResponse).addListener(ChannelFutureListener.CLOSE)
                        return
                    }
    
                    // 1. 发送初始的 HTTP 响应头
                    val httpResponse: HttpResponse = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
                    httpResponse.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/event-stream; charset=UTF-8")
                    httpResponse.headers().set(HttpHeaderNames.TRANSFER_ENCODING, HttpHeaderValues.CHUNKED)
                    context.write(httpResponse)
    
                    // 2. 将响应体作为数据流转发并拼接内容
                    val inputStream = response.body?.byteStream()
                    if (inputStream != null) {
                        val reader = inputStream.bufferedReader()
                        reader.useLines { lines ->
                            lines.forEach { line ->
                                if (context.channel().isOpen) {
                                    if (line.startsWith("data:")) {
                                        val data = line.substring(5).trim()
                                        if (data != "[DONE]") {
                                            try {
                                                val streamResponse = gson.fromJson(data, GeminiStreamResponse::class.java)
                                                streamResponse.candidates.firstOrNull()?.content?.parts?.firstOrNull()?.text?.let {
                                                    fullContent.append(it)
                                                }
                                            } catch (e: Exception) {
                                                // Ignore parsing errors
                                            }
                                        }
                                    }
                                    context.writeAndFlush(Unpooled.copiedBuffer("$line\n", Charsets.UTF_8))
                                }
                            }
                        }
                    }
                } finally {
                    // 3. 保存数据并发送结束块
                    saveChatRecord()
                    if (context.channel().isOpen) {
                        context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT).addListener(ChannelFutureListener.CLOSE)
                    }
                }
            }
    
            private fun saveChatRecord() {
                val content = fullContent.toString()
                if (content.isNotEmpty()) {
                    val userMessageContent = originalRequest.messages.lastOrNull { it.role == "user" }?.content
                    val title = when (userMessageContent) {
                        is String -> userMessageContent
                        is List<*> -> {
                            (userMessageContent as? List<Map<String, Any>>)?.firstOrNull { it["type"] == "text" }?.get("text") as? String ?: "[Image]"
                        }
                        else -> "No user message"
                    }
                    val chatResponse = ChatResponse.create(
                        content,
                        title, // Use the extracted text as the title
                        System.currentTimeMillis(),
                        0.0,
                        ipAddress
                    )
                    dataManager.saveChat(chatResponse)
                    LogUtil.logInfo("Gemini chat saved for ip: $ipAddress, title: $title")
                }
            }
        }    // --- END OF NEW INNER CLASS ---


    // --- START OF ReAct IMPLEMENTATION ---

    // 定义 ReAct 循环中模型可能返回的行动计划的数据结构
    data class ActionPlan(val thought: String?, val tool_call: ToolCall?)
    data class ToolCall(val name: String?, val args: Map<String, String>?)

    fun proxyChatCompletionsReAct(body: String, context: ChannelHandlerContext): ChatResponse {
        val apiKey = "123456"
        val url = "http://127.0.0.1:5345/models/gemini-2.5-pro:generateContent?alt=sse"
        // 立即初始化SSE响应头
        initializeSseResponse(context)

        singleExecutors.submit {
            try {
                val userText = extractUserText(body)
                val planPrompt = buildPlanPrompt(userText)
                // 1. 发送思考事件
                streamSseMessage(context, "thought", "正在思考如何回答...\n\n")
                val modelResponseText = callGeminiSync(planPrompt, apiKey, url)
                val actionPlan = parseActionPlan(modelResponseText)
                if (actionPlan?.tool_call?.name == "google_search") {
                    // 2. 发送工具调用事件
                    streamSseMessage(context, "thought", "${actionPlan.thought ?: "需要搜索网络..."}\n\n")
                    val query = actionPlan.tool_call.args?.get("query") ?: userText
                    streamSseMessage(context, "thought", "正在搜索: '$query'...\n\n")
                    val searchResult = executeGoogleSearch(query)
                    LogUtil.logInfo("executeGoogleSearch result:$searchResult")
                    // 3. 发送总结事件并流式返回最终结果
                    streamSseMessage(context, "thought", "正在根据搜索结果总结答案...\n\n")
                    val summaryPrompt = buildSummaryPrompt(userText, searchResult)
                    streamGeminiResponse(summaryPrompt, apiKey, "$url?alt=sse", context)
                } else {
                    // 如果模型直接回答，则直接流式返回
                    LogUtil.logInfo("Model decided to answer directly.")
                    streamSseMessage(context, "final_answer", modelResponseText)
                    closeSseStream(context)
                }
            } catch (e: Exception) {
                LogUtil.logError("ReAct loop failed: $e", e)
                streamSseMessage(context, "error", "处理请求时发生错误: ${e.message}")
                closeSseStream(context)
            }
        }
        return ChatResponse.EMPTY
    }

    // 新增：初始化SSE响应的方法
    private fun initializeSseResponse(context: ChannelHandlerContext) {
        val httpResponse = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
        httpResponse.headers().set(HttpHeaderNames.CONTENT_TYPE, "text/event-stream; charset=UTF-8")
        httpResponse.headers().set(HttpHeaderNames.CACHE_CONTROL, "no-cache")
        httpResponse.headers().set(HttpHeaderNames.CONNECTION, "keep-alive")
        httpResponse.headers().set(HttpHeaderNames.TRANSFER_ENCODING, HttpHeaderValues.CHUNKED)
        httpResponse.headers().set("Access-Control-Allow-Origin", "*")
        context.writeAndFlush(httpResponse)
    }

    private fun extractUserText(body: String): String {
        return try {
            val requestMap = gson.fromJson<Map<String, Any>>(body, object : TypeToken<Map<String, Any>>() {}.type)
            val contents = requestMap["contents"] as List<Map<String, Any>>
            val parts = contents[0]["parts"] as List<Map<String, Any>>
            parts[0]["text"] as String
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid request body format")
        }
    }

    private fun buildPlanPrompt(userText: String): String {
        return """
        你是一个能够使用工具的AI助手。可用的工具有：
        - google_search(query: string): 当你需要查询实时信息、天气、新闻或任何你不确定的知识时使用。

        分析用户接下来的问题。如果你认为需要使用工具，请严格按照以下JSON格式返回你的思考过程和下一步行动。
        {
          "thought": "这里是你的思考过程，解释为什么需要使用工具",
          "tool_call": {
            "name": "google_search",
            "args": {
              "query": "要搜索的关键词"
            }
          }
        }
        如果问题很简单，你能够直接回答，请直接回答该问题。

        用户问题: \"$userText\"
        """.trimIndent()
    }

    private fun buildSummaryPrompt(userText: String, searchResult: String): String {
        return """
        你是一个AI助手。请根据以下信息，回答用户的问题。
        已知信息: \"$searchResult\"
        用户问题: \"$userText\"
        """.trimIndent()
    }

    private fun callGeminiSync(prompt: String, apiKey: String, url: String): String {
        // 确保同步调用不使用 SSE 参数
        val syncUrl = url.replace("?alt=sse", "").replace("&alt=sse", "")

        val requestBody =
            mapOf("contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to prompt)))))
        val request = Request.Builder()
            .url(syncUrl)  // 使用清理后的URL
            .post(gson.toJson(requestBody).toRequestBody("application/json".toMediaType()))
            .header("X-goog-api-key", apiKey)
            .build()
        proxyClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Unexpected code ${response.code} - ${response.body?.string()}")
            val responseBody = response.body?.string() ?: ""
            LogUtil.logInfo("Sync call response body: $responseBody")

            val simpleResponse =
                gson.fromJson<Map<String, Any>>(responseBody, object : TypeToken<Map<String, Any>>() {}.type)
            val candidates = simpleResponse["candidates"] as List<Map<String, Any>>
            val content = candidates[0]["content"] as Map<String, Any>
            val parts = content["parts"] as List<Map<String, Any>>
            return parts[0]["text"] as String
        }
    }

    private fun extractJsonFromMarkdown(text: String): String {
        // 查找被 ```json ... ``` 包裹的内容
        val pattern = "```json\\s*([\\s\\S]*?)\\s*```".toRegex()
        val matchResult = pattern.find(text)
        // 如果找到匹配项，返回第一个捕获组的内容，否则返回原始文本
        return matchResult?.groups?.get(1)?.value?.trim() ?: text
    }

    private fun parseActionPlan(responseText: String): ActionPlan? {
        val cleanJson = extractJsonFromMarkdown(responseText)
        return try {
            gson.fromJson(cleanJson, ActionPlan::class.java)
        } catch (e: JsonSyntaxException) {
            LogUtil.logInfo("Failed to parse response as ActionPlan, treating as direct answer.")
            null
        }
    }

    private fun executeGoogleSearch(query: String): String {
        LogUtil.logInfo("Executing Tavily search for: $query")

        // 特殊查询优先处理
        return when {
            query.contains("时间") || query.contains("日期") || query.contains("today") -> {
                getCurrentDateTime()
            }

//            query.contains("计算") || query.matches(".*\\d+\\s*[+\\-*/]\\s*\\d+.*".toRegex()) -> {
//                calculateMathExpression(query)
//            }

            else -> {
                searchWithTavily(query)
            }
        }
    }

    private fun getCurrentDateTime(): String {
        return try {
            val now = LocalDateTime.now()
            val beijingTime = LocalDateTime.now(ZoneId.of("Asia/Shanghai"))

            val formatter = DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm:ss E", Locale.CHINESE)
            val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
            val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

            val result = StringBuilder()
            result.append("🕐 **当前时间信息**\n\n")
            result.append("📅 **完整时间:** ${beijingTime.format(formatter)}\n")
            result.append("⏰ **当前时刻:** ${beijingTime.format(timeFormatter)}\n")
            result.append("📆 **今日日期:** ${beijingTime.format(dateFormatter)}\n")
            result.append("🌍 **时区:** 北京时间 (GMT+8)\n")

            // 添加额外的时间信息
            val dayOfYear = beijingTime.dayOfYear
            val weekOfYear = beijingTime.get(java.time.temporal.WeekFields.of(Locale.CHINA).weekOfYear())

            result.append("📊 **其他信息:**\n")
            result.append("   • 今年第 $dayOfYear 天\n")
            result.append("   • 今年第 $weekOfYear 周\n")
            result.append("   • 本月第 ${beijingTime.dayOfMonth} 天\n")

            // 添加问候语
            val greeting = when (beijingTime.hour) {
                in 5..8 -> "🌅 早上好！"
                in 9..11 -> "☀️ 上午好！"
                in 12..13 -> "🌞 中午好！"
                in 14..17 -> "🌤️ 下午好！"
                in 18..19 -> "🌇 傍晚好！"
                in 20..23 -> "🌙 晚上好！"
                else -> "🌃 夜深了，注意休息！"
            }

            result.append("\n$greeting")
            result.toString()

        } catch (e: Exception) {
            LogUtil.logError("Failed to get current time: ${e.message}", e)
            "获取当前时间时发生错误: ${e.message}"
        }
    }
    // 获取多时区时间
    private fun getMultiTimezoneInfo(): String {
        return try {
            val timezones = mapOf(
                "北京" to "Asia/Shanghai",
                "东京" to "Asia/Tokyo",
                "纽约" to "America/New_York",
                "伦敦" to "Europe/London",
                "巴黎" to "Europe/Paris"
            )

            val result = StringBuilder("🌍 **世界时间**\n\n")
            val formatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

            timezones.forEach { (city, timezone) ->
                val time = LocalDateTime.now(ZoneId.of(timezone))
                result.append("🌐 $city: ${time.format(formatter)}\n")
            }

            result.toString()
        } catch (e: Exception) {
            "获取世界时间时发生错误: ${e.message}"
        }
    }

    private fun searchWithTavily(query: String): String {
        return try {
            val apiKey = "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" // 替换为你的 API Key
            val url = "https://api.tavily.com/search"

            val requestBody = createTavilyRequestBody(query,apiKey)
            val mediaType = "application/json; charset=utf-8".toMediaType()

            val request = Request.Builder()
                .url(url)
                .post(requestBody.toRequestBody(mediaType))
                .header("Content-Type", "application/json")
                .build()

            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    LogUtil.logError("Tavily API failed: ${response.code}")
                    return "Tavily 搜索服务暂时不可用 (${response.code})"
                }

                val responseBody = response.body?.string() ?: ""
                LogUtil.logInfo("Tavily response: $responseBody")

                val searchResult = gson.fromJson<TavilyResponse>(responseBody, TavilyResponse::class.java)
                formatTavilyResults(searchResult, query)
            }
        } catch (e: Exception) {
            LogUtil.logError("Tavily search failed: ${e.message}", e)
            "Tavily 搜索时发生错误: ${e.message}"
        }
    }

    private fun createTavilyRequestBody(query: String, apiKey: String): String {
        val requestData = mapOf(
            "api_key" to apiKey, // 替换为你的 API Key
            "query" to query,
            "search_depth" to "basic", // "basic" 或 "advanced"
            "include_answer" to true,
            "include_raw_content" to false,
            "max_results" to 5,
            "include_domains" to emptyList<String>(),
            "exclude_domains" to emptyList<String>()
        )

        return gson.toJson(requestData)
    }

    // Tavily API 响应数据结构
    data class TavilyResponse(
        val answer: String?,
        val query: String?,
        val response_time: Double?,
        val images: List<String>?,
        val results: List<TavilyResult>?
    )
    data class TavilyResult(
        val title: String?,
        val url: String?,
        val content: String?,
        val raw_content: String?,
        val score: Double?
    )
    private fun formatTavilyResults(response: TavilyResponse, originalQuery: String): String {
        val result = StringBuilder()

        // 如果有直接答案，优先显示
        if (!response.answer.isNullOrBlank()) {
            result.append("📝 **直接答案:**\n")
            result.append("${response.answer}\n\n")
        }

        // 显示搜索结果
        val results = response.results
        if (!results.isNullOrEmpty()) {
            result.append("🔍 **相关搜索结果:**\n\n")

            results.take(3).forEachIndexed { index, item ->
                result.append("**${index + 1}. ${item.title}**\n")
                if (!item.content.isNullOrBlank()) {
                    // 限制内容长度，避免太长
                    val content = if (item.content.length > 200) {
                        item.content.take(200) + "..."
                    } else {
                        item.content
                    }
                    result.append("$content\n")
                }
                if (!item.url.isNullOrBlank()) {
                    result.append("🔗 [查看原文](${item.url})\n")
                }
                result.append("\n")
            }
        }

        // 如果有图片结果
        if (!response.images.isNullOrEmpty()) {
            result.append("🖼️ **相关图片:**\n")
            response.images.take(3).forEach { imageUrl ->
                result.append("• $imageUrl\n")
            }
            result.append("\n")
        }

        // 添加查询信息
        result.append("---\n")
        result.append("🕐 搜索用时: ${String.format("%.2f", response.response_time ?: 0.0)}秒\n")
        result.append("🔍 查询: \"$originalQuery\"")

        return if (result.isNotEmpty()) {
            result.toString()
        } else {
            "未找到关于 \"$originalQuery\" 的相关信息"
        }
    }

    data class DuckDuckGoResponse(
        val Abstract: String?,
        val AbstractText: String?,
        val AbstractURL: String?,
        val Answer: String?,
        val AnswerType: String?,
        val RelatedTopics: List<DuckDuckGoTopic>?
    )

    data class DuckDuckGoTopic(
        val Text: String?,
        val FirstURL: String?
    )

    private fun formatDuckDuckGoResults(result: DuckDuckGoResponse, query: String): String {
        val response = StringBuilder()

        // 优先使用直接答案
        if (!result.Answer.isNullOrBlank()) {
            response.append("答案: ${result.Answer}\n\n")
        }

        // 使用摘要信息
        if (!result.AbstractText.isNullOrBlank()) {
            response.append("相关信息: ${result.AbstractText}\n")
            if (!result.AbstractURL.isNullOrBlank()) {
                response.append("来源: ${result.AbstractURL}\n\n")
            }
        }

        // 相关主题
        result.RelatedTopics?.take(3)?.forEachIndexed { index, topic ->
            if (!topic.Text.isNullOrBlank()) {
                response.append("${index + 1}. ${topic.Text}\n")
                if (!topic.FirstURL.isNullOrBlank()) {
                    response.append("   链接: ${topic.FirstURL}\n")
                }
            }
        }

        return if (response.isNotEmpty()) {
            "关于 \"$query\" 的搜索结果:\n\n$response"
        } else {
            "未找到关于 \"$query\" 的相关信息"
        }
    }


    private fun streamGeminiResponse(prompt: String, apiKey: String, url: String, context: ChannelHandlerContext) {
        val requestBody =
            mapOf("contents" to listOf(mapOf("role" to "user", "parts" to listOf(mapOf("text" to prompt)))))
        val request = Request.Builder()
            .url(url)
            .post(gson.toJson(requestBody).toRequestBody("application/json".toMediaType()))
            .header("X-goog-api-key", apiKey)
            .build()
        proxyClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                LogUtil.logError("Gemini stream request failed: ${e.message}", e)
                streamSseMessage(context, "error", "调用模型总结答案失败: ${e.message}")
                closeSseStream(context)
            }
            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    LogUtil.logError("Gemini stream response failed: ${response.code}")
                    streamSseMessage(context, "error", "模型总结答案返回错误: ${response.code}")
                    closeSseStream(context)
                    return
                }
                LogUtil.logInfo("Gemini stream response headers: ${response.headers}")
                LogUtil.logInfo("Content-Type: ${response.header("Content-Type")}")

                val inputStream = response.body?.byteStream()
                if (inputStream != null) {
                    try {
                        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
                        val buffer = StringBuilder()
                        var line: String?

                        while (reader.readLine().also { line = it } != null) {
                            LogUtil.logInfo("Raw line from Gemini: '$line'")

                            if (line!!.startsWith("data: ")) {
                                // 直接转发 Gemini 的 SSE 数据
                                val sseMessage = "$line\n\n"
                                val nettyBuffer = Unpooled.copiedBuffer(sseMessage, StandardCharsets.UTF_8)
                                val chunk = DefaultHttpContent(nettyBuffer)
                                context.writeAndFlush(chunk)
                                LogUtil.logInfo("Forwarded SSE message: $sseMessage")
                            } else if (line!!.isEmpty()) {
                                // 空行，可能是 SSE 消息分隔符
                                continue
                            } else if (!line!!.startsWith("data:")) {
                                // 可能是非标准格式，尝试作为完整JSON处理
                                buffer.append(line)
                            }
                        }

                        // 如果accumulate了一些非SSE格式的数据，尝试作为完整响应处理
                        if (buffer.isNotEmpty()) {
                            LogUtil.logInfo("Processing accumulated non-SSE data: ${buffer.toString()}")
                            // 模拟流式输出：将完整响应分块发送
                            simulateStreamingFromCompleteResponse(buffer.toString(), context)
                        }

                    } catch (e: Exception) {
                        LogUtil.logError("Error reading Gemini stream: ${e.message}", e)
                        streamSseMessage(context, "error", "读取响应流时出错: ${e.message}")
                    } finally {
                        try {
                            inputStream.close()
                        } catch (e: Exception) {
                            LogUtil.logError("Error closing stream: ${e.message}", e)
                        }
                        closeSseStream(context)
                    }
                } else {
                    LogUtil.logError("Gemini response body is null")
                    streamSseMessage(context, "error", "响应体为空")
                    closeSseStream(context)
                }
            }
        })
    }

    // 新增：如果Gemini返回的是完整JSON而不是SSE，模拟流式输出
    private fun simulateStreamingFromCompleteResponse(responseText: String, context: ChannelHandlerContext) {
        try {
            // 解析完整的 Gemini 响应
            val geminiResponse =
                gson.fromJson<Map<String, Any>>(responseText, object : TypeToken<Map<String, Any>>() {}.type)
            val candidates = geminiResponse["candidates"] as List<Map<String, Any>>
            val content = candidates[0]["content"] as Map<String, Any>
            val parts = content["parts"] as List<Map<String, Any>>
            val fullText = parts[0]["text"] as String

            LogUtil.logInfo("Simulating streaming for text: $fullText")

            // 将文本分块流式发送
            val chunks = fullText.chunked(50) // 每50字符一块
            for ((i, chunk) in chunks.withIndex()) {
                val streamingResponse = mapOf(
                    "candidates" to listOf(
                        mapOf(
                            "content" to mapOf(
                                "parts" to listOf(mapOf("text" to chunk)),
                                "role" to "model"
                            ),
                            "finishReason" to if (i == chunks.size - 1) "STOP" else null
                        ).filterValues { it != null }
                    )
                )

                val sseMessage = "data: ${gson.toJson(streamingResponse)}\n\n"
                val buffer = Unpooled.copiedBuffer(sseMessage, StandardCharsets.UTF_8)
                val httpContent = DefaultHttpContent(buffer)
                context.writeAndFlush(httpContent)

                // 添加小延迟模拟真实流式效果
                Thread.sleep(50)
            }

        } catch (e: Exception) {
            LogUtil.logError("Error simulating streaming: ${e.message}", e)
            streamSseMessage(context, "error", "模拟流式输出时出错: ${e.message}")
        }
    }

    private fun streamSseMessage(context: ChannelHandlerContext, eventType: String, data: String) {
        val fakeGeminiJson = gson.toJson(
            mapOf(
                "candidates" to listOf(
                    mapOf(
                        "content" to mapOf(
                            "parts" to listOf(mapOf("text" to data)),
                            "role" to "model"
                        )
                    )
                )
            )
        )
        val sseMessage = "data: $fakeGeminiJson\n\n"
        val buffer = Unpooled.copiedBuffer(sseMessage, StandardCharsets.UTF_8)
        val chunk = DefaultHttpContent(buffer)
        context.writeAndFlush(chunk)
    }

    private fun closeSseStream(context: ChannelHandlerContext) {
        context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
            .addListener(ChannelFutureListener.CLOSE)
    }

    // --- END OF ReAct IMPLEMENTATION ---
}
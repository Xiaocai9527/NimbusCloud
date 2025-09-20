package space.xiaocai.impl

import com.google.gson.Gson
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
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.*
import java.util.concurrent.*

class ChatApiImpl(private val gson: Gson, private val dataManager: DataManager) : ChatApi {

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
            LogUtil.logError("chat request IOException e:$e")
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
            LogUtil.logError("chat request IOException e:$e")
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
            LogUtil.logError("chat request IOException e:$e")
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
            LogUtil.logError("chat request IOException e:$e")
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

        val callback = ChatStreamCallback(chatRequest.context()!!, key, gson, chatKeys, singleExecutors, messageList)
        proxyClient.newCall(request).enqueue(callback)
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
                LogUtil.logError("proxyChat request IOException e:$e")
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
            LogUtil.logError("updateToken request IOException e:$e")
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
            LogUtil.logError("proxyChat request IOException e:$e")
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
            LogUtil.logError("chat request IOException e:$e")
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
                LogUtil.logError("onResponse error:${e}")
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

    override fun proxyChatCompletions(body: String, context: ChannelHandlerContext): ChatResponse {
        val apiKey = "123456" // 您可以在这里修改您的 API Key
        val url = "http://127.0.0.1:5345/models/gemini-2.5-pro:streamGenerateContent?alt=sse"

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = body.toRequestBody(mediaType)

        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("Content-Type", "application/json")
            .header("X-goog-api-key", apiKey)
            .build()

        proxyClient.newCall(request).enqueue(object : Callback {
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

                // 2. 将响应体作为数据流转发
                val inputStream = response.body?.byteStream()
                if (inputStream != null) {
                    context.writeAndFlush(ChunkedStream(inputStream)).addListener { future ->
                        if (future.isSuccess) {
                            LogUtil.logInfo("Successfully streamed response to client.")
                            // 3. 发送一个空的结束块来优雅地关闭 chunked 响应
                            context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
                                .addListener(ChannelFutureListener.CLOSE)
                        } else {
                            LogUtil.logError("Stream to client failed.", future.cause())
                            context.close()
                        }
                    }
                } else {
                    // 如果没有响应体，也需要发送结束块
                    context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
                        .addListener(ChannelFutureListener.CLOSE)
                }
            }
        })
        return ChatResponse.EMPTY // 返回 null 表示我们自己处理了响应
    }
}

package space.xiaocai.impl

import com.google.gson.Gson
import io.netty.channel.ChannelFuture
import io.netty.channel.ChannelFutureListener
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.DefaultHttpResponse
import io.netty.handler.codec.http.HttpResponse
import io.netty.handler.codec.http.HttpResponseStatus
import io.netty.handler.codec.http.HttpVersion
import io.netty.handler.stream.ChunkedStream
import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.BlockingQueue
import java.util.concurrent.ExecutorService
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import space.xiaocai.data.ChatRealStreamResponse
import space.xiaocai.data.ChatRequestMessage
import space.xiaocai.util.ChatUtil
import space.xiaocai.util.LogUtil

class ChatStreamCallback(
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
        ChatUtil.handleWhenError(singleExecutors, gson, context)
    }

    override fun onResponse(call: Call, response: Response) {
        chatKeys.offer(key)
        LogUtil.logInfo("proxy res suc:${response.isSuccessful}")
        if (!response.isSuccessful) {
            LogUtil.logError(
                    "proxyChat request error, response code:${response.code}, message:${response.message}"
            )
            ChatUtil.handleWhenError(singleExecutors, gson, context)
            // chatKeys.remove(key)
            // AppConfig.getInstance().chatKey = chatKeys.joinToString { "," }
        } else {
            val responseBody = response.body
            if (responseBody != null) {
                val byteArray = responseBody.bytes()
                // val stream = ByteArrayInputStream(byteArray)
                val json = String(byteArray, Charset.forName("UTF-8"))
                // LogUtil.logInfo("json:$json")
                val replacedInput = json.trimIndent().replace("data: ", "")
                // Split by newline
                val jsonStrings = replacedInput.split("\n").filter { it.isNotBlank() }
                var contentValue = ""

                for (jsonString in jsonStrings) {
                    //                        LogUtil.logInfo("jsonString:$jsonString")
                    try {
                        val chatRealResponse =
                                gson.fromJson(jsonString, ChatRealStreamResponse::class.java)
                        val delta = chatRealResponse.choices().firstOrNull()?.delta()?.content()
                        contentValue += delta ?: ""
                    } catch (e: java.lang.Exception) {
                        LogUtil.logError("gson error:${e.message}")
                    }
                }
                LogUtil.logInfo("contentValue:$contentValue")
                messageList.add(ChatRequestMessage.create("assistant", contentValue))
                val res: HttpResponse =
                        DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
                context.write(res)

                // Write the content using ChunkedStream
                val sendFileFuture: ChannelFuture =
                        context.writeAndFlush(ChunkedStream(contentValue.byteInputStream()))
                sendFileFuture.addListener(ChannelFutureListener.CLOSE)
            }
        }
    }
}

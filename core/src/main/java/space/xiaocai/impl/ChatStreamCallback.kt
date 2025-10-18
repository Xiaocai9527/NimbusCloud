package space.xiaocai.impl

import com.google.gson.Gson
import io.netty.channel.ChannelHandlerContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import space.xiaocai.data.ChatRealRequest
import space.xiaocai.data.ChatRealStreamResponse
import space.xiaocai.data.ChatResponse
import space.xiaocai.db.DataManager
import space.xiaocai.util.HttpResUtil
import space.xiaocai.util.LogUtil
import java.io.IOException
import java.util.concurrent.BlockingQueue

class ChatStreamCallback(
    private val self: ChannelHandlerContext,
    private val dataManager: DataManager,
    private val chatRealRequest: ChatRealRequest,
    private val ipAddress: String,
    private val chatKeys: BlockingQueue<String>,
    private val key: String
) : Callback {
    private val fullContent = StringBuilder()
    private val gson = Gson()

    override fun onFailure(call: Call, e: IOException) {
        LogUtil.logError("proxyChat request IOException e:", e)
        chatKeys.offer(key) // Return key on failure
        self.close()
    }

    override fun onResponse(call: Call, response: Response) {
        try {
            val reader = response.body?.charStream()?.buffered()
            reader?.use {
                var line: String? = ""
                while (self.channel().isOpen && it.readLine().also { line = it } != null) {
                    if (line.isNullOrEmpty() || !line!!.startsWith("data:")) {
                        continue
                    }
                    val data = line!!.substring(5).trim()
                    if (data == "[DONE]") {
                        break
                    }
                    try {
                        val chatRealStreamResponse = gson.fromJson(data, ChatRealStreamResponse::class.java)
                        chatRealStreamResponse.choices().firstOrNull()?.delta()?.content()?.let { content ->
                            fullContent.append(content)
                        }
                        // Forward the original SSE data to the client
                        self.writeAndFlush(HttpResUtil.getSSEData(line!!))
                    } catch (e: Exception) {
                        LogUtil.logInfo("error $e")
                    }
                }
            }
            // Stream is finished, save the data
            saveChatRecord()
        } finally {
            chatKeys.offer(key) // Always return key after response
            self.writeAndFlush(HttpResUtil.getSSEEnd())
            self.close()
        }
    }

    private fun saveChatRecord() {
        val title = chatRealRequest.messages().lastOrNull { it.role() == "user" }?.content() ?: "No Title"
        val content = fullContent.toString()
        if (content.isNotEmpty()) {
            val chatResponse = ChatResponse.create(
                content,
                title,
                System.currentTimeMillis(),
                0.0, // Think time is not calculated in stream mode
                ipAddress
            )
            dataManager.saveChat(chatResponse)
            LogUtil.logInfo("Chat saved for ip: $ipAddress, title: $title")
        }
    }
}

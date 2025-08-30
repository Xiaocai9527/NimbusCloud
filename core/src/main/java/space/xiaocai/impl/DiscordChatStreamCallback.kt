package space.xiaocai.impl

import com.google.gson.Gson
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.*
import io.netty.handler.stream.ChunkedStream
import java.io.IOException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import space.xiaocai.data.OutChatResponse
import space.xiaocai.util.ChatUtil.writeAndFlush
import space.xiaocai.util.Const
import space.xiaocai.util.LogUtil

class DiscordChatStreamCallback(
        private val context: ChannelHandlerContext,
        private val gson: Gson
) : Callback {
    override fun onFailure(call: Call, e: IOException) {
        LogUtil.logInfo("chat discord DiscordChatStreamCallback error:${e.message}")
        writeAndFlush(OutChatResponse.create("服务器内部错误,请重试...", Const.EMPTY, 0, 0.0), gson, context)
    }

    @Throws(IOException::class)
    override fun onResponse(call: Call, response: Response) {
        LogUtil.logInfo("chat discord DiscordChatStreamCallback onResponse")
        val okHeaders = response.headers

        val res = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
        val headers = res.headers()

        // 复制OkHttp的headers到Netty的headers中去
        okHeaders.names().forEach { headerName ->
            okHeaders.values(headerName).forEach { headerValue ->
                headers.add(headerName, headerValue)
            }
        }

        headers.forEach { entry -> LogUtil.logInfo("key:%s,value:%s", entry.key, entry.value) }

        context.writeAndFlush(res)
        // 获取OkHttp的响应体流
        val inputStream = response.body?.byteStream()

        // 检查是否为空
        if (inputStream != null) {
            // 创建Netty的ChunkedStream

            // Use ChunkedStream wrapped in HttpChunkedInput for proper chunked transfer
            val httpChunkedInput = HttpChunkedInput(ChunkedStream(inputStream, 64))
            // 写入并刷新ChunkedStream, 使用ChunkedWriteHandler来处理分块传输
            context.writeAndFlush(httpChunkedInput).addListener { future ->
                if (!future.isSuccess) {
                    // 如果写入失败，关闭Channel
                    context.close()
                }
            }
        } else {
            // 如果响应体为空，关闭ChannelHandlerContext
            context.close()
        }

        //        try {
        //            response.body!!.byteStream().use { inputStream ->  // Try-with-resources for
        // auto-closing
        //                val buffer = ByteArray(8192) // Adjust size as needed
        //                var read: Int
        //                while ((inputStream.read(buffer).also { read = it }) != -1) {
        //                    // Create a new ByteBuf for each chunk read and write it to the
        // context
        //                    val byteBuf = context.alloc().buffer(read)
        //                    byteBuf.writeBytes(buffer, 0, read)
        //                    context.writeAndFlush(DefaultHttpContent(byteBuf))
        //                }`
        //                // End the response
        //                context.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
        //            }
        //        } catch (e: Exception) {
        //            e.printStackTrace()
        //            context.close()
        //        }

    }
}

package space.xiaocai.util

import com.google.gson.Gson
import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import io.netty.channel.ChannelFutureListener
import io.netty.channel.ChannelHandlerContext
import io.netty.handler.codec.http.*
import space.xiaocai.ServerStarter
import space.xiaocai.data.OutChatResponse
import java.io.IOException
import java.util.concurrent.ExecutorService

object ChatUtil {

    fun handleWhenError(singleExecutors: ExecutorService, gson: Gson, context: ChannelHandlerContext?) {
        singleExecutors.execute {
            trySsh2StartServer()
        }
        Thread.sleep(2000)
        ChatUtil.writeAndFlush(
            OutChatResponse.create("服务器内部错误,请重试...", Const.EMPTY, 0, 0.0),
            gson, context
        )
    }

    fun handleInnerError(singleExecutors: ExecutorService, gson: Gson, context: ChannelHandlerContext?){
        singleExecutors.execute {
            trySsh2StartServer()
        }
        Thread.sleep(2000)
        var response = OutChatResponse.create("服务器内部错误,请重试...", Const.EMPTY, 0, 0.0)
        val buf: ByteBuf = Unpooled.wrappedBuffer(
            gson.toJson(response).toByteArray(Charsets.UTF_8)
        )
        val res = DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.INTERNAL_SERVER_ERROR,
            buf, true)
        val headers = res.headers()
        headers.add(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE)
        headers.add(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8")
        context?.writeAndFlush(res)?.addListener(ChannelFutureListener.CLOSE)
    }

    fun trySsh2StartServer() {
        try {
            val scriptPath = "${ServerStarter.path}/tools/start_ssh_server.sh"
            val processBuilder = ProcessBuilder("/bin/sh", scriptPath)

            // 在控制台输出命令
            LogUtil.logInfo("Executing script: $scriptPath")

            val process = processBuilder.start()
            val inputStream = process.inputStream.bufferedReader().readText()
            val errorStream = process.errorStream.bufferedReader().readText()

            // 等待进程执行完毕
            val exitCode = process.waitFor()
            LogUtil.logInfo("Output: $inputStream")
            LogUtil.logInfo("Error: $errorStream")
            LogUtil.logInfo("Exit code: $exitCode")
        } catch (e: IOException) {
            e.printStackTrace()
            LogUtil.logError("ssh server error:%s", e)
        } catch (e: InterruptedException) {
            e.printStackTrace()
            LogUtil.logError("ssh server error:%s", e)
        }
    }

    fun writeAndFlush(chatResponse: OutChatResponse, gson: Gson, context: ChannelHandlerContext?) {
        val buf: ByteBuf = Unpooled.wrappedBuffer(
            gson.toJson(chatResponse).toByteArray(Charsets.UTF_8)
        )
        val res = DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, buf, true)
        val headers = res.headers()
        headers.add(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE)
        headers.add(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8")
        context?.writeAndFlush(res)?.addListener(ChannelFutureListener.CLOSE)
    }
}
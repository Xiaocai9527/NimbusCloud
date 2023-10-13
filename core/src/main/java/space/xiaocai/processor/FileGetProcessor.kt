package space.xiaocai.processor

import io.netty.channel.*
import io.netty.handler.codec.http.*
import io.netty.handler.ssl.SslHandler
import io.netty.handler.stream.ChunkedFile
import space.xiaocai.util.HttpResUtil
import space.xiaocai.util.LogUtil
import space.xiaocai.util.MediaResourceUtil
import space.xiaocai.util.QRCodeGenerator
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.net.URISyntaxException
import java.net.URLConnection
import java.nio.file.Files
import java.nio.file.Paths
import java.util.regex.Pattern

class FileGetProcessor(private val request: HttpRequest, private val ctx: ChannelHandlerContext) : FileProcessor {

    companion object {
        private val pattern = Pattern.compile("\\.log(\\.\\d+)?$")
    }

    private val currentUri: String = request.uri()
    private val host: String = request.headers().get(HttpHeaderNames.HOST)

    init {
        LogUtil.logInfo("request headers:%s", request.headers().toString())
        LogUtil.logInfo("mHost:%s , referrer:%s", host, request.headers().get(HttpHeaderNames.REFERER))
    }

    override fun handleFile(file: File) {
        if (!file.exists()) {
            HttpResUtil.sendError(ctx, HttpResponseStatus.NOT_FOUND, "file not found")
            return
        }
        LogUtil.logInfo("file is dir:${file.isDirectory}")
        if (file.isDirectory) {
            handleDir(file, ctx)
        } else {
            try {
                handleFile(file, ctx)
            } catch (e: IOException) {
                LogUtil.logError("handleFile error: ${e.message}")
            }
        }
    }

    private fun handleDir(dir: File, ctx: ChannelHandlerContext) {
        try {
            Files.list(Paths.get(dir.path))
                .filter { path -> path.toString().endsWith(".apk") }
                .forEach { path ->
                    val replace = path.fileName.toString().replace(".apk", ".png")
                    try {
                        val uri = URI("http://$host$currentUri${path.fileName}")
                        QRCodeGenerator.generateQRCode(uri.toString(), "$path$currentUri$replace")
                    } catch (e: URISyntaxException) {
                        LogUtil.logError("uri error:${e.message}")
                    }
                }
        } catch (e: IOException) {
            LogUtil.logError("handleDir generate qrcode error :${e.message}")
        }

        HttpResUtil.sendGetDirOk(dir, ctx, request)
    }

    private fun handleFile(file: File, ctx: ChannelHandlerContext) {
        val name = file.name

        if (name.endsWith(".mp4") || name.endsWith(".mp3")) {
            MediaResourceUtil.useRandomAccessFile(request, file, ctx)
        } else {
            var raf: RandomAccessFile? = null
            var fileLength: Long = -1
            try {
                raf = RandomAccessFile(file, "r")
                fileLength = raf.length()
            } catch (e: Exception) {
                HttpResUtil.sendError(ctx, HttpResponseStatus.INTERNAL_SERVER_ERROR, " RandomAccessFile file error")
                return
            } finally {
                if (fileLength < 0 && raf != null) {
                    raf.close()
                }
            }

            val response = DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK)
            val guessName = URLConnection.guessContentTypeFromName(name)
            LogUtil.logInfo("guessName:$guessName")
            response.headers().set(HttpHeaderNames.CONTENT_TYPE, guessName ?: "application/octet-stream")

            response.headers().set(HttpHeaderNames.CONTENT_LENGTH, fileLength)
            if (HttpUtil.isKeepAlive(request)) {
                response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.KEEP_ALIVE)
            }
            response.headers().set(HttpHeaderNames.TRANSFER_ENCODING, HttpHeaderValues.CHUNKED)
            ctx.write(response)

            val runtime = Runtime.getRuntime()
            val totalMemory = runtime.totalMemory()
            val freeMemory = runtime.freeMemory()
            LogUtil.logInfo("totalMemory:$totalMemory ; freeMemory:$freeMemory")

            val sendFileFuture: ChannelFuture
            if (ctx.pipeline().get(SslHandler::class.java) == null) {
                sendFileFuture = ctx.write(DefaultFileRegion(raf!!.channel, 0, fileLength), ctx.newProgressivePromise())
            } else {
                val chunkedFile = ChunkedFile(raf)
                val chunkedInput = HttpChunkedInput(chunkedFile)
                sendFileFuture = ctx.write(chunkedInput, ctx.newProgressivePromise())
            }

            sendFileFuture.addListener(object : ChannelProgressiveFutureListener {
                override fun operationProgressed(future: ChannelProgressiveFuture, progress: Long, total: Long) {
                    if (total < 0) {
                        LogUtil.logInfo("Transfer progress: $progress")
                    } else {
                        LogUtil.logInfo("Transfer progress: $progress / $total")
                    }
                }

                override fun operationComplete(future: ChannelProgressiveFuture) {
                    LogUtil.logInfo("Transfer complete.")
                }
            })

            val lastContentFuture = ctx.writeAndFlush(LastHttpContent.EMPTY_LAST_CONTENT)
            if (!HttpUtil.isKeepAlive(request)) {
                lastContentFuture.addListener(ChannelFutureListener.CLOSE)
            }
        }
    }
}

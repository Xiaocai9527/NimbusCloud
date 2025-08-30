package space.xiaocai.handler;

import java.io.InputStream;

import com.google.gson.Gson;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.DefaultHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpResponse;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.stream.ChunkedStream;
import io.netty.util.ReferenceCountUtil;
import space.xiaocai.annotations.Async;
import space.xiaocai.router.Router;
import space.xiaocai.util.LogUtil;

public class ApiHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private final Router router;
    private final Gson gson;

    public ApiHandler(Router router, Gson gson) {
        super(false);
        this.router = router;
        this.gson = gson;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest msg) throws Exception {
        boolean filter = router.filter(msg);
        LogUtil.logInfo("context:%s", ctx);
        LogUtil.logInfo("ApiHandler request uri:%s; filter:%b,header:%s", msg.uri(), filter, msg.headers());
        if (msg.uri().contains("preventCache=")) {
            return;
        }
        if (filter) {
            ctx.fireChannelRead(msg);
        } else {
            try {
                Object result = router.dispatch(msg, ctx);
                LogUtil.logInfo("result:%s", result);
                if (result == null) {
                    DefaultFullHttpResponse response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
                            HttpResponseStatus.OK);
                    ChannelFuture channelFuture = ctx.writeAndFlush(response);
                    if (!HttpUtil.isKeepAlive(msg)) {
                        channelFuture.addListener(ChannelFutureListener.CLOSE);
                    }
                } else if (result instanceof InputStream) {
                    InputStream stream = (InputStream) result;

                    HttpResponse response = new DefaultHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK);
                    HttpUtil.setContentLength(response, stream.available()); // assuming available() provides accurate
                                                                             // length

                    String originDomain = msg.headers().get(HttpHeaderNames.ORIGIN);
                    if (!isEmpty(originDomain)) {
                        response.headers().set(HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN, originDomain);
                        response.headers().set(HttpHeaderNames.VARY, HttpHeaderNames.ORIGIN);
                    }

                    // Write the initial response
                    ctx.write(response);

                    // Write the content using ChunkedStream
                    ChannelFuture sendFileFuture = ctx.writeAndFlush(new ChunkedStream(stream));
                    sendFileFuture.addListener(ChannelFutureListener.CLOSE);
                } else {
                    LogUtil.logInfo("isAnnotationPresent class:%b", result.getClass().isAnnotationPresent(Async.class));
                    if (result.getClass().isAnnotationPresent(Async.class)) {
                        LogUtil.logInfo("ignore ,since res is Async");
                        return;
                    }
                    String json = gson.toJson(result);
                    ByteBuf buf = Unpooled.wrappedBuffer(json.getBytes("UTF-8"));
                    DefaultHttpResponse response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1,
                            HttpResponseStatus.OK, buf, true);

                    response.headers().add(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
                    response.headers().add(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");
                    String originDomain = msg.headers().get(HttpHeaderNames.ORIGIN);
                    if (!isEmpty(originDomain)) {
                        response.headers().set(HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN, originDomain);
                        response.headers().set(HttpHeaderNames.VARY, HttpHeaderNames.ORIGIN);
                    }
                    ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
                }
            } finally {
                ReferenceCountUtil.release(msg);
            }
        }
    }

    public static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }
}

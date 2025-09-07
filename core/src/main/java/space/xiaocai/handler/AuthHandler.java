package space.xiaocai.handler;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.*;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.ServerCookieDecoder;
import space.xiaocai.util.LogUtil;
import space.xiaocai.util.SessionManager;

import org.jetbrains.annotations.NotNull;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class AuthHandler extends ChannelInboundHandlerAdapter {

    public AuthHandler() {
        // 构造函数不再需要用户名和密码
    }

    @Override
    public void channelRead(@NotNull ChannelHandlerContext ctx, @NotNull Object msg) throws Exception {
        if (msg instanceof FullHttpRequest) {
            FullHttpRequest request = (FullHttpRequest) msg;

            // 1. 检查是否是白名单路径
            if (noNeedAuth(request)) {
                ctx.fireChannelRead(request);
                return;
            }

            // 2. 检查 Session 是否有效
            String sessionId = parseSessionId(request);
            if (SessionManager.isSessionValid(sessionId)) {
                // Session 有效，放行
                ctx.fireChannelRead(request);
            } else {
                // Session 无效，重定向到登录页
                sendRedirect(ctx, "/login.html");
            }
        } else {
            // 如果不是HTTP请求，则直接传递给下一个处理程序
            ctx.fireChannelRead(msg);
        }
    }

    private String parseSessionId(FullHttpRequest request) {
        String cookieHeader = request.headers().get(HttpHeaderNames.COOKIE);
        if (cookieHeader != null) {
            Set<Cookie> cookies = ServerCookieDecoder.STRICT.decode(cookieHeader);
            for (Cookie cookie : cookies) {
                if ("SESSIONID".equals(cookie.name())) {
                    return cookie.value();
                }
            }
        }
        return null;
    }

    private void sendRedirect(ChannelHandlerContext ctx, String location) {
        FullHttpResponse response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.FOUND);
        response.headers().set(HttpHeaderNames.LOCATION, location);
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, 0);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private boolean noNeedAuth(FullHttpRequest request) {
        String decode = URLDecoder.decode(request.uri(), StandardCharsets.UTF_8);
        LogUtil.logInfo("Checking auth for decoded URI: %s", decode);

        // 新增白名单路径
        if (decode.equals("/login.html") || decode.equals("/api/login")) {
            return true;
        }

        // 检查静态资源等
        boolean isStaticAsset = decode.endsWith(".css") || decode.endsWith(".js");
        if (isStaticAsset) {
            return true;
        }

        // 原有的白名单逻辑
        boolean weddingRecord = decode.endsWith("wedding_record_low.mp4");
        boolean pdf = decode.endsWith(".pdf");
        boolean mp4 = decode.endsWith(".mp4");
        boolean png = decode.endsWith(".png");
        boolean apk = decode.endsWith(".apk");
        boolean mp3 = decode.endsWith(".mp3");
        boolean mp3Url = decode.contains("musics");
        boolean log = decode.endsWith(".txt") || decode.endsWith(".log");
        return weddingRecord || pdf || mp4 || png || apk || mp3 || mp3Url || log
                || decode.endsWith("ai.html")
                || decode.endsWith("newAi.html")
                || decode.contains("/ai/");
//                || decode.contains("/tools/");
    }
}

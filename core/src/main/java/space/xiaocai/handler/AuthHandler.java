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
            boolean sessionValid = SessionManager.isSessionValid(sessionId);
            LogUtil.logInfo("sessionId:%s, sessionValid:%s", sessionId, sessionValid);
            if (sessionValid) {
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
        String uri;
        try {
            uri = URLDecoder.decode(request.uri(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            // Handle decoding error, maybe deny access
            return false;
        }

        LogUtil.logInfo("Checking auth for decoded URI: %s", uri);

        // 1. 核心认证豁免路径
        if (uri.equals("/login.html") || uri.equals("/api/login") || uri.equals("/favicon.svg")) {
            return true;
        }

        // 2. 静态资源
        if (uri.startsWith("/main.css") || uri.startsWith("/main.js")) {
            return true;
        }
        
        // 3. AI 相关的公开路径
        if (uri.endsWith("ai.html") || uri.endsWith("newAi.html") || uri.contains("/ai/")) {
            return true;
        }

        // 4. 其他您定义的特殊文件类型或路径
        boolean isSpecialFile = uri.endsWith("wedding_record_low.mp4") ||
                                uri.endsWith(".pdf") ||
                                uri.endsWith(".mp4") ||
                                uri.endsWith(".png") ||
                                uri.endsWith(".apk") ||
                                uri.endsWith(".mp3") ||
                                uri.endsWith(".txt") ||
                                uri.endsWith(".log");

        if (isSpecialFile) {
            return true;
        }

        return uri.contains("musics");
    }
}

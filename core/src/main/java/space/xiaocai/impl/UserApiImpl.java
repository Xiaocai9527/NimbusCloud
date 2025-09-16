package space.xiaocai.impl;

import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.ServerCookieDecoder;
import space.xiaocai.annotations.RequestBody;
import space.xiaocai.annotations.RequestContext;
import space.xiaocai.annotations.RequestSelf;
import space.xiaocai.api.UserApi;
import space.xiaocai.configs.AppConfig;
import space.xiaocai.data.LoginRequest;
import space.xiaocai.util.HttpResUtil;
import space.xiaocai.util.SessionManager;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

public class UserApiImpl implements UserApi {

    private final Gson gson = new Gson();

    @Override
    public Void login(@RequestBody LoginRequest loginRequest, @RequestContext ChannelHandlerContext ctx) {
        FullHttpResponse response;
        if (AppConfig.isValidUser(loginRequest.getUsername(), loginRequest.getPassword())) {
            // 登录成功, 创建 session
            String sessionId = SessionManager.createSession(loginRequest.getUsername());

            // 创建成功的 JSON 响应体
            Map<String, Object> result = Map.of("success", true, "message", "登录成功");
            String jsonBody = gson.toJson(result);
            byte[] bodyBytes = jsonBody.getBytes(StandardCharsets.UTF_8);

            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.OK, Unpooled.wrappedBuffer(bodyBytes));
            response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");

            // 设置 Set-Cookie 头
            // HttpOnly 增加安全性，防止 JS 脚本获取 cookie
            // Path=/ 表示 cookie 对整个网站有效
            String cookieString = String.format("SESSIONID=%s; Path=/; HttpOnly", sessionId);
            response.headers().set(HttpHeaderNames.SET_COOKIE, cookieString);

        } else {
            // 登录失败
            Map<String, Object> result = Map.of("success", false, "message", "用户名或密码错误");
            String jsonBody = gson.toJson(result);
            byte[] bodyBytes = jsonBody.getBytes(StandardCharsets.UTF_8);

            response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, HttpResponseStatus.UNAUTHORIZED, Unpooled.wrappedBuffer(bodyBytes));
            response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");
        }

        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, response.content().readableBytes());
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);

        // 返回 null, 告诉 ApiHandler 我们已经处理了响应
        return null;
    }

    @Override
    public Map<String, Object> checkLogin(@RequestContext ChannelHandlerContext ctx, @RequestSelf FullHttpRequest request) {
        String sessionId = parseSessionId(request);
        boolean sessionValid = SessionManager.isSessionValid(sessionId);
        if (sessionValid) {
            return Map.of("success", true, "message", "已登录");
        } else {
            HttpResUtil.sendError(ctx, HttpResponseStatus.UNAUTHORIZED, "Not login");
            return Map.of("success", false, "message", "未登录");
        }
    }

    private String parseSessionId(FullHttpRequest request) {
        String cookieHeader = request.headers().get(HttpHeaderNames.COOKIE);
        if (cookieHeader != null) {
            Set<io.netty.handler.codec.http.cookie.Cookie> cookies = ServerCookieDecoder.STRICT.decode(cookieHeader);
            for (Cookie cookie : cookies) {
                if ("SESSIONID".equals(cookie.name())) {
                    return cookie.value();
                }
            }
        }
        return null;
    }
}

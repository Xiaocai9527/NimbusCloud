package space.xiaocai.api;

import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.*;
import space.xiaocai.configs.AppConfig;
import space.xiaocai.data.LoginRequest;
import space.xiaocai.util.SessionManager;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public class UserApi implements IUserApi {

    private final Gson gson = new Gson();

    @Override
    public Void login(LoginRequest loginRequest, ChannelHandlerContext ctx) {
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
}

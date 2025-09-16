package space.xiaocai.api;

import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.FullHttpRequest;
import space.xiaocai.annotations.RequestBody;
import space.xiaocai.annotations.RequestContext;
import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.annotations.RequestSelf;
import space.xiaocai.data.LoginRequest;

import java.util.Map;

public interface UserApi {
    @RequestMapper(value = "/api/login", method = Enums.RequestMethod.POST)
    Void login(@RequestBody LoginRequest loginRequest, @RequestContext ChannelHandlerContext ctx);

    @RequestMapper(value = "/api/user/check", method = Enums.RequestMethod.GET)
    Map<String, Object> checkLogin(@RequestContext ChannelHandlerContext ctx, @RequestSelf FullHttpRequest request);
}

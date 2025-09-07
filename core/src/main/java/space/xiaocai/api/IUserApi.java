package space.xiaocai.api;

import io.netty.channel.ChannelHandlerContext;
import space.xiaocai.annotations.RequestBody;
import space.xiaocai.annotations.RequestContext;
import space.xiaocai.annotations.RequestMapper;
import space.xiaocai.data.LoginRequest;

public interface IUserApi {
    @RequestMapper(value = "/api/login", method = Enums.RequestMethod.POST)
    Void login(@RequestBody LoginRequest loginRequest, @RequestContext ChannelHandlerContext ctx);
}

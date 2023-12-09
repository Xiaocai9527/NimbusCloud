package space.xiaocai.impl;

import com.google.gson.Gson;
import io.netty.channel.ChannelHandlerContext;
import org.jetbrains.annotations.NotNull;
import space.xiaocai.data.ChatRealRequest;
import space.xiaocai.data.ChatRequest;
import space.xiaocai.data.IpAddressOwner;

public class AsyncRequestParser extends RequestWithIpParser {

    private final ChannelHandlerContext ctx;

    public AsyncRequestParser(@NotNull Gson gson, @NotNull Class<?> typeValue, String ipAddress, ChannelHandlerContext ctx) {
        super(gson, typeValue, ipAddress);
        this.ctx = ctx;
    }

    @Override
    public IpAddressOwner parse(String json) {
        if (typeValue.isAssignableFrom(ChatRequest.class)) {
            ChatRequest chatRequest = (ChatRequest) gson.fromJson(json, typeValue);
            chatRequest = ChatRequest.create(chatRequest.content(), ipAddress, ctx);
            return chatRequest;
        } else if (typeValue.isAssignableFrom(ChatRealRequest.class)) {
            ChatRealRequest chatRealRequest = (ChatRealRequest) gson.fromJson(json, typeValue);
            chatRealRequest = chatRealRequest.builder().context(ctx).build();
            return chatRealRequest;
        }
        return super.parse(json);
    }
}

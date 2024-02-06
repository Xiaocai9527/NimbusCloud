package space.xiaocai.impl;

import io.netty.channel.ChannelHandlerContext;
import org.jetbrains.annotations.NotNull;

import com.google.gson.Gson;

import space.xiaocai.data.*;

public class RequestWithIpParser extends SimpleRequestParser<IpAddressOwner> {

    protected final String ipAddress;

    public RequestWithIpParser(@NotNull Gson gson, @NotNull Class<?> typeValue, String ipAddress) {
        super(gson, typeValue);
        this.ipAddress = ipAddress;
    }

    @Override
    public IpAddressOwner parse(String json) {
        if (typeValue.isAssignableFrom(ChatClearRequest.class)) {
            return ChatClearRequest.create(ipAddress);
        } else if (typeValue.isAssignableFrom(ChatMessage.class)) {
            ChatMessage chatMessage = (ChatMessage) gson.fromJson(json, typeValue);
            return ChatMessage.create(chatMessage.message(), ipAddress);
        }

        return ((IpAddressOwner) super.parse(json));
    }
}

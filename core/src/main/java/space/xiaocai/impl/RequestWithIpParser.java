package space.xiaocai.impl;

import io.netty.channel.ChannelHandlerContext;
import org.jetbrains.annotations.NotNull;

import com.google.gson.Gson;

import space.xiaocai.data.ChatRequest;
import space.xiaocai.data.IpAddressOwner;

public class RequestWithIpParser extends SimpleRequestParser<IpAddressOwner> {

    protected final String ipAddress;

    public RequestWithIpParser(@NotNull Gson gson, @NotNull Class<?> typeValue, String ipAddress) {
        super(gson, typeValue);
        this.ipAddress = ipAddress;
    }

    @Override
    public IpAddressOwner parse(String json) {
//        if (typeValue.isAssignableFrom(ChatRequest.class)) {
//            ChatRequest chatRequest = (ChatRequest) gson.fromJson(json, typeValue);
//            chatRequest = ChatRequest.create(chatRequest.content(), ipAddress);
//            return chatRequest;
//        }

        return ((IpAddressOwner) super.parse(json));
    }
}

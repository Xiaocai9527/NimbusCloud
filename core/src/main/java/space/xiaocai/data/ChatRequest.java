package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import io.netty.channel.ChannelHandlerContext;
import space.xiaocai.annotations.IPAddress;

import javax.annotation.Nullable;

@IPAddress
@AutoValue
@GenerateTypeAdapter
public abstract class ChatRequest implements IpAddressOwner {
    public abstract String content();

    @Nullable
    public abstract String ipAddress();

    @Nullable
    public abstract ChannelHandlerContext context();


    public static ChatRequest create(String content,
                                     @Nullable String ipAddress,
                                     @Nullable ChannelHandlerContext context) {
        return new AutoValue_ChatRequest(content, ipAddress, context);
    }
}

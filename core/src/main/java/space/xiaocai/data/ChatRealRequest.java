package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import io.netty.channel.ChannelHandlerContext;
import space.xiaocai.annotations.IPAddress;

import javax.annotation.Nullable;
import java.util.List;

@IPAddress
@AutoValue
@GenerateTypeAdapter
public abstract class ChatRealRequest implements IpAddressOwner {
    public abstract String model();
    public abstract List<ChatRequestMessage> messages();
    public abstract boolean stream();
    @Nullable
    public abstract String ipAddress();
    @Nullable
    public abstract ChannelHandlerContext context();
    public abstract Builder builder();
    public static Builder newBuilder() {
        return new AutoValue_ChatRealRequest.Builder();
    }

    @AutoValue.Builder
    public abstract static class Builder {
        public abstract Builder model(String model);

        public abstract Builder messages(List<ChatRequestMessage> messages);

        public abstract Builder stream(boolean stream);

        public abstract Builder ipAddress(String ipAddress);

        public abstract Builder context(ChannelHandlerContext context);

        public abstract ChatRealRequest build();
    }
}

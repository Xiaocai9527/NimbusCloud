package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import space.xiaocai.annotations.IPAddress;

import javax.annotation.Nullable;

@IPAddress
@AutoValue
@GenerateTypeAdapter
public abstract class ChatMessage implements IpAddressOwner {
    public abstract String message();
    @Nullable
    public abstract String ipAddress();

    public static ChatMessage create(String message, String ipAddress) {
        return new AutoValue_ChatMessage(message, ipAddress);
    }

}

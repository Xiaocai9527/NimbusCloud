package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import space.xiaocai.annotations.IPAddress;

import javax.annotation.Nullable;

@IPAddress
@AutoValue
@GenerateTypeAdapter
public abstract class ChatClearRequest implements IpAddressOwner {
    @Nullable
    public abstract String ipAddress();

    public static ChatClearRequest create(String ipAddress) {
        return new AutoValue_ChatClearRequest(ipAddress);
    }

}

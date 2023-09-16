package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import space.xiaocai.annotations.IPAddressParam;

import javax.annotation.Nullable;

@IPAddressParam
@AutoValue
@GenerateTypeAdapter
public abstract class ChatRequest {
    public abstract String content();
    @Nullable
    public abstract String ip();

    public static ChatRequest create(String content,
                                     @Nullable String ip) {
        return new AutoValue_ChatRequest(content, ip);
    }
}

package space.xiaocai.data;

import com.google.auto.value.AutoValue;
import com.ryanharter.auto.value.gson.GenerateTypeAdapter;
import space.xiaocai.annotations.Async;

import java.util.Collections;
import java.util.List;

@AutoValue.CopyAnnotations
@Async
@AutoValue
@GenerateTypeAdapter
public abstract class ChatRealStreamResponse {

    public static final ChatRealStreamResponse EMPTY = create("");

    public abstract String id();
    public abstract List<ChoiceStream> choices();

    public static ChatRealStreamResponse create(String id) {
        return new AutoValue_ChatRealStreamResponse("", Collections.singletonList(
                new AutoValue_ChoiceStream(0,
                        new AutoValue_DeltaMessage( "请重试..."))
        ));
    }
}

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
public abstract class ChatRealResponse {

    public static final ChatRealResponse EMPTY = create("");

    public abstract String id();
    public abstract List<Choice> choices();

    public static ChatRealResponse create(String id) {
        return new AutoValue_ChatRealResponse("", Collections.singletonList(
                new AutoValue_Choice(0,
                        new AutoValue_ChoiceMessage("", "请重试..."))
        ));
    }
}

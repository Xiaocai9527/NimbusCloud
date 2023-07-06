package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class ChatResponse {
    public abstract String content();
    public abstract String title();
    public abstract long dateTime();

    public static ChatResponse create(String content,
                                      String title,
                                      long dateTime) {
        return new AutoValue_ChatResponse(content, title, dateTime);
    }
}

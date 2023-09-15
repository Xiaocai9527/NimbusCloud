package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class ChatResponse {
    public abstract String content();
    public abstract String title();
    public abstract long dateTime();
    public abstract double thinkTime();

    public static ChatResponse create(String content,
                                      String title,
                                      long dateTime,
                                      double thinkTime) {
        return new AutoValue_ChatResponse(content, title, dateTime, thinkTime);
    }
}

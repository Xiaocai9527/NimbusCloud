package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class OutChatResponse {
    public abstract String content();
    public abstract String title();
    public abstract long dateTime();
    public abstract double thinkTime();

    public static OutChatResponse create(String content,
                                      String title,
                                      long dateTime,
                                      double thinkTime) {
        return new AutoValue_OutChatResponse(content, title, dateTime, thinkTime);
    }
}

package space.xiaocai.router;

import com.google.auto.value.AutoValue;
import space.xiaocai.api.Enums;

@AutoValue
public abstract class MethodKey {
    public abstract String url();
    public abstract Enums.RequestMethod requestMethod();

    public static MethodKey create(String url, Enums.RequestMethod requestMethod) {
        return new AutoValue_MethodKey(url, requestMethod);
    }

}

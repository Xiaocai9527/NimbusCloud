package space.xiaocai.data;

import com.google.auto.value.AutoValue;

import java.util.List;

@AutoValue
public abstract class MusicList {
    
    public abstract List<MusicItem> items();
    
    public static MusicList create(List<MusicItem> items) {
        return new AutoValue_MusicList(items);
    }
}

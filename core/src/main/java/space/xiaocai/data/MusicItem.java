package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class MusicItem {
    
    public abstract String id();
    public abstract String title();
    public abstract String artist();
    public abstract String album();
    public abstract String coverUrl();
    public abstract String duration();
    public abstract String audioUrl();
    
    public static MusicItem create(String id, String title, String artist, String album, 
                                 String coverUrl, String duration, String audioUrl) {
        return new AutoValue_MusicItem(id, title, artist, album, coverUrl, duration, audioUrl);
    }
}
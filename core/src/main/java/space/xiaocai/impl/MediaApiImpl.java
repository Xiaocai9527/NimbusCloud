package space.xiaocai.impl;

import com.google.gson.Gson;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import space.xiaocai.ServerStarter;
import space.xiaocai.api.MediaApi;
import space.xiaocai.data.MusicItem;
import space.xiaocai.data.MusicList;
import space.xiaocai.util.LogUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public class MediaApiImpl implements MediaApi {
    
    private final Gson gson;
    
    public MediaApiImpl(Gson gson) {
        this.gson = gson;
    }
    
    @Override
    public MusicList getMusicList() {
        List<MusicItem> musicItems = new ArrayList<>();
        String musicPath = ServerStarter.path + File.separator + "musics";
        
        try {
            Path musicDir = Paths.get(musicPath);
            if (!Files.exists(musicDir) || !Files.isDirectory(musicDir)) {
                LogUtil.logError("Music directory does not exist: " + musicPath);
                return MusicList.create(musicItems);
            }
            
            try (Stream<Path> paths = Files.walk(musicDir, 1)) {
                paths.filter(Files::isRegularFile)
                     .filter(path -> {
                         String fileName = path.getFileName().toString().toLowerCase();
                         return fileName.endsWith(".mp3") || fileName.endsWith(".mp4");
                     })
                     .forEach(path -> {
                         try {
                             MusicItem item = extractMusicMetadata(path, musicItems.size() + 1);
                             if (item != null) {
                                 musicItems.add(item);
                                 LogUtil.logInfo("Added music file: " + path.getFileName().toString());
                             }
                         } catch (Exception e) {
                             LogUtil.logError("Error processing file " + path.getFileName() + ": " + e.getMessage());
                             // Fallback to basic info if metadata extraction fails
                             String fileName = path.getFileName().toString();
                             String nameWithoutExt = fileName.substring(0, fileName.lastIndexOf('.'));
                             String id = String.valueOf(musicItems.size() + 1);
                             String audioUrl = "https://xiaocai.space/musics/" + fileName;
                             
                             MusicItem fallbackItem = MusicItem.create(id, nameWithoutExt, "Unknown Artist", 
                                     "Unknown Album", "https://picsum.photos/id/" + id + "/200", "3:00", audioUrl);
                             musicItems.add(fallbackItem);
                         }
                     });
            }
            
        } catch (IOException e) {
            LogUtil.logError("Error reading music directory: " + e.getMessage());
        }
        
        LogUtil.logInfo("Total music files found: " + musicItems.size());
        return MusicList.create(musicItems);
    }
    
    private MusicItem extractMusicMetadata(Path filePath, int index) {
        String fileName = filePath.getFileName().toString();
        String fileExt = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        try {
            // Only process audio files that jaudiotagger can handle
            if (!fileExt.equals("mp3") && !fileExt.equals("flac") && !fileExt.equals("m4a") && !fileExt.equals("ogg")) {
                // For MP4 video files, use basic info
                String nameWithoutExt = fileName.substring(0, fileName.lastIndexOf('.'));
                String id = String.valueOf(index + 10);
                String audioUrl = "https://xiaocai.space/musics/" + fileName;
                return MusicItem.create(id, nameWithoutExt, "Unknown Artist", "Unknown Album", 
                        "https://picsum.photos/id/" + id + "/200", "3:00", audioUrl);
            }
            
            AudioFile audioFile = AudioFileIO.read(filePath.toFile());
            Tag tag = audioFile.getTag();
            
            String id = String.valueOf(index + 10);
            String title = getTagValue(tag, FieldKey.TITLE);
            String artist = getTagValue(tag, FieldKey.ARTIST);
            String album = getTagValue(tag, FieldKey.ALBUM);
            String coverUrl = "https://picsum.photos/id/" + id + "/200";
            String duration = formatDuration(audioFile.getAudioHeader().getTrackLength());
            String audioUrl = "https://xiaocai.space/musics/" + fileName;
            
            // Use filename as fallback for title if empty
            if (title.isEmpty() || title.startsWith("Unknown")) {
                title = fileName.substring(0, fileName.lastIndexOf('.'));
            }
            
            return MusicItem.create(id, title, artist, album, coverUrl, duration, audioUrl);
            
        } catch (Exception e) {
            LogUtil.logError("Failed to extract metadata from " + filePath.getFileName() + ": " + e.getMessage());
            String nameWithoutExt = fileName.substring(0, fileName.lastIndexOf('.'));
            String id = String.valueOf(index + 10);
            String audioUrl = "https://xiaocai.space/musics/" + fileName;
            return MusicItem.create(id, nameWithoutExt, "Unknown Artist", "Unknown Album",
                    "https://picsum.photos/id/" + id + "/200", "3:00", audioUrl);
        }
    }
    
    private String getTagValue(Tag tag, FieldKey fieldKey) {
        if (tag == null) {
            return getDefaultValue(fieldKey);
        }
        
        try {
            String value = tag.getFirst(fieldKey);
            return (value == null || value.trim().isEmpty()) ? getDefaultValue(fieldKey) : value.trim();
        } catch (Exception e) {
            return getDefaultValue(fieldKey);
        }
    }
    
    private String getDefaultValue(FieldKey fieldKey) {
        switch (fieldKey) {
            case TITLE:
                return "Unknown Title";
            case ARTIST:
                return "Unknown Artist";
            case ALBUM:
                return "Unknown Album";
            default:
                return "Unknown";
        }
    }
    
    private String formatDuration(int seconds) {
        if (seconds <= 0) {
            return "3:00";
        }
        
        int minutes = seconds / 60;
        int remainingSeconds = seconds % 60;
        return String.format("%d:%02d", minutes, remainingSeconds);
    }
}
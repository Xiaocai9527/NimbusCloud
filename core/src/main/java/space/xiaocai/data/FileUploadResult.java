package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class FileUploadResult {
    
    public abstract boolean success();
    public abstract String message();
    public abstract String filePath();
    public abstract String md5Hash();
    public abstract long fileSize();
    public abstract long timestamp();
    
    public static FileUploadResult create(boolean success, String message, String filePath, 
                                        String md5Hash, long fileSize, long timestamp) {
        return new AutoValue_FileUploadResult(success, message, filePath, md5Hash, fileSize, timestamp);
    }
    
    public static FileUploadResult success(String filePath, String md5Hash, long fileSize) {
        return create(true, "File uploaded successfully", filePath, md5Hash, fileSize, System.currentTimeMillis());
    }
    
    public static FileUploadResult failure(String message) {
        return create(false, message, "", "", 0, System.currentTimeMillis());
    }
}
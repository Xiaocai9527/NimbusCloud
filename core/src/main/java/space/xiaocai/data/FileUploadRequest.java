package space.xiaocai.data;

import com.google.auto.value.AutoValue;

@AutoValue
public abstract class FileUploadRequest {
    
    public abstract String fileName();
    public abstract String fileContent(); // Base64编码的文件内容
    public abstract String md5Hash();
    public abstract long fileSize();
    
    public static FileUploadRequest create(String fileName, String fileContent, String md5Hash, long fileSize) {
        return new AutoValue_FileUploadRequest(fileName, fileContent, md5Hash, fileSize);
    }
}
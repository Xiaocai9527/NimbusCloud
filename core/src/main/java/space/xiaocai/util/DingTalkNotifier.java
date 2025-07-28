package space.xiaocai.util;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

import com.google.gson.Gson;

public class DingTalkNotifier {
    
    private static final String DINGTALK_WEBHOOK_URL = 
        "https://oapi.dingtalk.com/robot/send?access_token=03b5838f875b1f9fdc0dd8d705c7a2cdfe33eca36ea3be6a5872d93f6495dee8";
    
    private final HttpClient httpClient;
    private final Gson gson;
    private final String baseDownloadUrl;
    
    public DingTalkNotifier(Gson gson, String baseDownloadUrl) {
        this.httpClient = HttpClient.newHttpClient();
        this.gson = gson;
        this.baseDownloadUrl = baseDownloadUrl;
    }
    
    public CompletableFuture<Boolean> sendFileUploadNotification(String fileName, long fileSize, String filePath) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                DingTalkMessage message = createFileUploadMessage(fileName, fileSize, filePath);
                String jsonPayload = gson.toJson(message);
                
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(DINGTALK_WEBHOOK_URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                    .build();
                
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                
                if (response.statusCode() == 200) {
                    LogUtil.logInfo("DingTalk notification sent successfully for file: " + fileName);
                    return true;
                } else {
                    LogUtil.logError("Failed to send DingTalk notification. Status: " + response.statusCode() + 
                                   ", Response: " + response.body());
                    return false;
                }
                
            } catch (IOException | InterruptedException e) {
                LogUtil.logError("Error sending DingTalk notification: " + e.getMessage());
                return false;
            }
        });
    }
    
    private DingTalkMessage createFileUploadMessage(String fileName, long fileSize, String filePath) {
        String formattedSize = formatFileSize(fileSize);
        String downloadUrl = buildDownloadUrl(fileName, filePath);
        String uploadTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        
        String markdownText = String.format(
            "### 📎 日志文件上传通知\n\n" +
            "**文件名称：** %s\n\n" +
            "**文件大小：** %s\n\n" +
            "**下载链接：** [点击下载](%s)\n\n" +
            "**上传时间：** %s\n\n" +
            "> 请及时下载查看日志内容",
            fileName, formattedSize, downloadUrl, uploadTime
        );
        
        DingTalkMessage message = new DingTalkMessage();
        message.msgtype = "markdown";
        message.markdown = new DingTalkMessage.Markdown();
        message.markdown.title = "日志文件上传通知";
        message.markdown.text = markdownText;
        
        return message;
    }
    
    private String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + "B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.1fKB", bytes / 1024.0);
        } else if (bytes < 1024 * 1024 * 1024) {
            return String.format("%.1fMB", bytes / (1024.0 * 1024.0));
        } else {
            return String.format("%.1fGB", bytes / (1024.0 * 1024.0 * 1024.0));
        }
    }
    
    private String buildDownloadUrl(String fileName, String filePath) {
        // 构建下载链接，这里需要根据你的实际服务器配置
        return baseDownloadUrl + "/c_logs/" + fileName;
    }
    
    // DingTalk 消息结构
    public static class DingTalkMessage {
        public String msgtype;
        public Markdown markdown;
        
        public static class Markdown {
            public String title;
            public String text;
        }
    }
}


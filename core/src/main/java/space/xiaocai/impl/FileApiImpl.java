package space.xiaocai.impl;

import com.google.gson.Gson;
import io.netty.handler.codec.http.multipart.FileUpload;
import io.netty.handler.codec.http.multipart.HttpPostRequestDecoder;
import space.xiaocai.ServerStarter;
import space.xiaocai.api.FileApi;
import space.xiaocai.data.FileInfo;
import space.xiaocai.data.FileUploadResult;
import space.xiaocai.util.DingTalkNotifier;
import space.xiaocai.util.LogUtil;

import javax.annotation.Nonnull;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class FileApiImpl implements FileApi {

    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024; // 50MB

    private final Gson gson;
    private final DingTalkNotifier dingTalkNotifier;

    public FileApiImpl(Gson gson) {
        this.gson = gson;
        this.dingTalkNotifier = new DingTalkNotifier(gson, "https://xiaocai.space");
    }

    @Override
    public FileUploadResult uploadLogFile(@Nonnull Map<String, Object> multipartData) {

        HttpPostRequestDecoder decoder = null;
        try {
            // 从multipart数据中提取文件和参数
            FileUpload fileUpload = null;
            String md5Hash = null;

            for (Map.Entry<String, Object> entry : multipartData.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();

                if (value instanceof FileUpload) {
                    fileUpload = (FileUpload) value;
                    LogUtil.logInfo("Found file upload: " + key + " -> " + fileUpload.getFilename());
                } else if (value instanceof String && "md5".equals(key)) {
                    md5Hash = (String) value;
                    LogUtil.logInfo("Found MD5 hash: " + md5Hash);
                }
                if (value instanceof HttpPostRequestDecoder) {
                    decoder = (HttpPostRequestDecoder) value;
                }
            }

            // 验证必要参数
            if (fileUpload == null) {
                return FileUploadResult.failure("No file found in upload request");
            }

            if (md5Hash == null || md5Hash.trim().isEmpty()) {
                return FileUploadResult.failure("MD5 hash is required");
            }

            String fileName = fileUpload.getFilename();
            if (fileName == null || fileName.trim().isEmpty()) {
                return FileUploadResult.failure("File name cannot be empty");
            }

            long fileSize = fileUpload.length();
            if (fileSize <= 0) {
                return FileUploadResult.failure("File content cannot be empty");
            }

            if (fileSize > MAX_FILE_SIZE) {
                return FileUploadResult.failure("File size exceeds maximum limit of " + MAX_FILE_SIZE + " bytes");
            }

            // 验证文件名安全性（防止路径遍历攻击）
            if (fileName.contains(".." ) || fileName.contains("/") || fileName.contains("\\")) {
                return FileUploadResult.failure("Invalid file name: contains illegal characters");
            }

            // 验证文件扩展名（只允许日志文件）
            String lowerFileName = fileName.toLowerCase();
            if (!lowerFileName.endsWith(".log") && !lowerFileName.endsWith(".txt")) {
                return FileUploadResult.failure("Only .log and .txt files are allowed");
            }

            // 获取文件内容并计算MD5
            byte[] fileContent;
            try {
                fileContent = fileUpload.get();
            } catch (IOException e) {
                LogUtil.logError("Failed to read file content: " + e.getMessage());
                return FileUploadResult.failure("Failed to read file content");
            }

            String calculatedMd5 = calculateMd5(fileContent);
            if (!calculatedMd5.equalsIgnoreCase(md5Hash.trim())) {
                LogUtil.logError("MD5 verification failed for file: " + fileName +
                        ". Expected: " + md5Hash + ", Calculated: " + calculatedMd5);
                return FileUploadResult.failure("File integrity check failed");
            }

            // 创建c_logs目录
            String logsPath = ServerStarter.path + File.separator + "c_logs";
            Path logsDir = Paths.get(logsPath);

            if (!Files.exists(logsDir)) {
                try {
                    Files.createDirectories(logsDir);
                    LogUtil.logInfo("Created c_logs directory: " + logsPath);
                } catch (IOException e) {
                    LogUtil.logError("Failed to create c_logs directory: " + e.getMessage());
                    return FileUploadResult.failure("Failed to create logs directory");
                }
            }

            // 生成唯一文件名避免冲突
            String uniqueFileName = generateUniqueFileName(fileName, logsDir);
            Path filePath = logsDir.resolve(uniqueFileName);

            // 写入文件
            try {
                Files.write(filePath, fileContent, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                LogUtil.logInfo("Successfully uploaded log file: " + uniqueFileName +
                        " (Size: " + fileSize + " bytes, MD5: " + calculatedMd5 + ")");

                // 异步发送 DingTalk 通知
                dingTalkNotifier.sendFileUploadNotification(uniqueFileName, fileSize, filePath.toString())
                        .thenAccept(success -> {
                            if (success) {
                                LogUtil.logInfo("DingTalk notification sent for file: " + uniqueFileName);
                            } else {
                                LogUtil.logError("Failed to send DingTalk notification for file: " + uniqueFileName);
                            }
                        })
                        .exceptionally(throwable -> {
                            LogUtil.logError("Exception in DingTalk notification: " + throwable.getMessage());
                            return null;
                        });

                return FileUploadResult.success(filePath.toString(), calculatedMd5, fileSize);

            } catch (IOException e) {
                LogUtil.logError("Failed to write file " + uniqueFileName + ": " + e.getMessage());
                return FileUploadResult.failure("Failed to save file: " + e.getMessage());
            }

        } catch (Exception e) {
            LogUtil.logError("Unexpected error during file upload: " + e.getMessage());
            return FileUploadResult.failure("Internal server error");
        } finally {
            // destory decoder
            if (decoder != null) {
                decoder.destroy();
            }
        }
    }

    @Override
    public List<FileInfo> listFiles(String path) {
        LogUtil.logInfo("Request to list files for path: %s", path);

        // 安全检查：防止路径为空或包含 ".."
        if (path == null || path.contains("..")) {
            LogUtil.logError("Invalid path requested: %s", path);
            return Collections.emptyList();
        }

        // 构建绝对路径
        Path targetPath = Paths.get(ServerStarter.path, path).normalize();
        File targetDir = targetPath.toFile();

        // 检查路径是否存在且为目录
        if (!targetDir.exists() || !targetDir.isDirectory()) {
            LogUtil.logError("Path does not exist or is not a directory: %s", targetPath);
            return Collections.emptyList();
        }

        File[] files = targetDir.listFiles();
        if (files == null) {
            LogUtil.logError("Failed to list files for path: %s", targetPath);
            return Collections.emptyList();
        }

        List<FileInfo> fileInfos = new ArrayList<>();
        for (File file : files) {
            String type = file.isDirectory() ? "directory" : "file";
            long size = file.isFile() ? file.length() : 0;
            fileInfos.add(new FileInfo(file.getName(), type, size, file.lastModified()));
        }

        // 排序：文件夹在前，文件在后，然后按名称排序
        fileInfos.sort((f1, f2) -> {
            if (f1.getType().equals("directory") && !f2.getType().equals("directory")) {
                return -1;
            }
            if (!f1.getType().equals("directory") && f2.getType().equals("directory")) {
                return 1;
            }
            return f1.getName().compareToIgnoreCase(f2.getName());
        });

        return fileInfos;
    }

    @Override
    public FileUploadResult uploadFiles(@Nonnull Map<String, Object> multipartData) {
        HttpPostRequestDecoder decoder = null;
        try {
            List<FileUpload> fileUploads = new ArrayList<>();
            String path = null;

            for (Map.Entry<String, Object> entry : multipartData.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();

                if (value instanceof FileUpload) {
                    fileUploads.add((FileUpload) value);
                } else if ("path".equals(key) && value instanceof String) {
                    path = (String) value;
                } else if (value instanceof HttpPostRequestDecoder) {
                    decoder = (HttpPostRequestDecoder) value;
                }
            }

            if (fileUploads.isEmpty()) {
                return FileUploadResult.failure("No files to upload.");
            }

            // 安全检查：防止路径遍历
            if (path == null || path.contains("..")) {
                return FileUploadResult.failure("Invalid target path.");
            }

            Path targetDir = Paths.get(ServerStarter.path, path).normalize();

            // 确保目标是 ServerStarter.path 的子目录
            if (!targetDir.startsWith(Paths.get(ServerStarter.path))) {
                return FileUploadResult.failure("Target path is outside of the allowed directory.");
            }

            if (!Files.exists(targetDir)) {
                try {
                    Files.createDirectories(targetDir);
                } catch (IOException e) {
                    LogUtil.logError("Failed to create directory: " + targetDir, e);
                    return FileUploadResult.failure("Failed to create target directory.");
                }
            }

            for (FileUpload fileUpload : fileUploads) {
                String fileName = fileUpload.getFilename();
                Path filePath = targetDir.resolve(fileName);
                try {
                    // 使用 getChunk 操作来避免将整个文件加载到内存中
                    fileUpload.renameTo(filePath.toFile());
                    LogUtil.logInfo("Successfully saved file: " + filePath);
                } catch (IOException e) {
                    LogUtil.logError("Failed to save file: " + filePath, e);
                    // 如果一个文件失败，可以决定是继续还是中止
                    return FileUploadResult.failure("Failed to save file: " + fileName);
                }
            }

            return FileUploadResult.success("All files uploaded successfully.", "", fileUploads.size());

        } catch (Exception e) {
            LogUtil.logError("Unexpected error during file upload: " + e.getMessage(), e);
            return FileUploadResult.failure("Internal server error.");
        } finally {
            if (decoder != null) {
                decoder.destroy();
            }
        }
    }

    /**
     * 计算文件内容的MD5哈希值
     */
    private String calculateMd5(byte[] fileContent) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(fileContent);

            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();

        } catch (NoSuchAlgorithmException e) {
            LogUtil.logError("MD5 algorithm not available: " + e.getMessage());
            throw new RuntimeException("MD5 calculation failed", e);
        }
    }

    /**
     * 生成唯一文件名避免文件名冲突
     */
    private String generateUniqueFileName(String originalFileName, Path directory) {
        String baseName = originalFileName;
        String extension = "";

        int lastDotIndex = originalFileName.lastIndexOf('.');
        if (lastDotIndex != -1) {
            baseName = originalFileName.substring(0, lastDotIndex);
            extension = originalFileName.substring(lastDotIndex);
        }

        String uniqueFileName = originalFileName;
        int counter = 1;

        while (Files.exists(directory.resolve(uniqueFileName))) {
            uniqueFileName = baseName + "_" + counter + extension;
            counter++;
        }

        return uniqueFileName;
    }

    @Override
    public List<FileInfo> searchFiles(String q) {
        LogUtil.logInfo("Async global search started for query: %s", q);
        if (q == null || q.trim().isEmpty()) {
            return Collections.emptyList();
        }

        List<FileInfo> results = new ArrayList<>();
        Path rootPath = Paths.get(ServerStarter.path);
        String lowerCaseQuery = q.toLowerCase();

        recursiveSearch(rootPath.toFile(), rootPath, lowerCaseQuery, results);

        LogUtil.logInfo("Async global search finished. Found %d results.", results.size());
        return results;
    }

    private void recursiveSearch(File currentFile, Path rootPath, String lowerCaseQuery, List<FileInfo> results) {
        if (!currentFile.canRead()) {
            return; // Skip unreadable files/directories
        }

        // 1. Check the file/directory itself for name match
        if (currentFile.getName().toLowerCase().contains(lowerCaseQuery)) {
            if (currentFile.isFile()) {
                String relativePath = rootPath.relativize(currentFile.toPath().getParent()).toString();
                results.add(new FileInfo(
                        currentFile.getName(),
                        "file",
                        currentFile.length(),
                        currentFile.lastModified(),
                        File.separator + relativePath,
                        null
                ));
            }
        } else if (currentFile.isFile() && isTextFile(currentFile.toPath())) {
            // 2. If it's a text file and name didn't match, check content
            try {
                List<String> lines = Files.readAllLines(currentFile.toPath());
                for (String line : lines) {
                    if (line.toLowerCase().contains(lowerCaseQuery)) {
                        String relativePath = rootPath.relativize(currentFile.toPath().getParent()).toString();
                        results.add(new FileInfo(
                                currentFile.getName(),
                                "file",
                                currentFile.length(),
                                currentFile.lastModified(),
                                File.separator + relativePath,
                                line.trim()
                        ));
                        break; // Found a match, stop reading this file
                    }
                }
            } catch (IOException e) {
                LogUtil.logError("Error reading file content for search: " + currentFile.getAbsolutePath(), e);
            }
        }

        // 3. If it's a directory, recurse into its children
        String fileName = currentFile.getName();
        if (currentFile.isDirectory()
                && !fileName.startsWith(".")
                && !fileName.contains("晶晶")
                && !fileName.contains("log")) {
            File[] children = currentFile.listFiles();
            if (children != null) {
                for (File child : children) {
                    recursiveSearch(child, rootPath, lowerCaseQuery, results);
                }
            }
        }
    }

    private boolean isTextFile(Path path) {
        String fileName = path.getFileName().toString().toLowerCase();
        return fileName.endsWith(".txt") || fileName.endsWith(".md");
//                || fileName.endsWith(".java");
                //fileName.endsWith(".js") || fileName.endsWith(".html") || fileName.endsWith(".css") ||
                //fileName.endsWith(".log") || fileName.endsWith(".xml") || fileName.endsWith(".json");
    }
}

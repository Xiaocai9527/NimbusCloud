package space.xiaocai.data;

public class FileInfo {
    private String name;
    private String type; // "directory" or "file"
    private long size;
    private long lastModified;

    public FileInfo(String name, String type, long size, long lastModified) {
        this.name = name;
        this.type = type;
        this.size = size;
        this.lastModified = lastModified;
    }

    // Getters and setters
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public long getSize() {
        return size;
    }

    public void setSize(long size) {
        this.size = size;
    }

    public long getLastModified() {
        return lastModified;
    }

    public void setLastModified(long lastModified) {
        this.lastModified = lastModified;
    }
}

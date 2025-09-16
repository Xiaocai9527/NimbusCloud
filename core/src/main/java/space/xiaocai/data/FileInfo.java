package space.xiaocai.data;

public class FileInfo {
    private String name;
    private String type; // "directory" or "file"
    private long size;
    private long lastModified;
    private String path; // For search results, the relative path to the file
    private String snippet; // For search results, a snippet of the matched content

    public FileInfo(String name, String type, long size, long lastModified) {
        this.name = name;
        this.type = type;
        this.size = size;
        this.lastModified = lastModified;
    }

    public FileInfo(String name, String type, long size, long lastModified, String path, String snippet) {
        this.name = name;
        this.type = type;
        this.size = size;
        this.lastModified = lastModified;
        this.path = path;
        this.snippet = snippet;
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

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getSnippet() {
        return snippet;
    }

    public void setSnippet(String snippet) {
        this.snippet = snippet;
    }

    @Override
    public String toString() {
        return "FileInfo{" +
                "name='" + name + '\'' +
                ", type='" + type + '\'' +
                ", size=" + size +
                ", lastModified=" + lastModified +
                ", path='" + path + '\'' +
                ", snippet='" + snippet + '\'' +
                '}';
    }
}

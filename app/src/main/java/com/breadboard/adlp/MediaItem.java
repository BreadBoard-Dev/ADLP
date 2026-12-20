package com.breadboard.adlp;

import java.util.Objects;

public class MediaItem {

    public enum MediaType {
        VIDEO,
        AUDIO,
        IMAGE,
        STREAM
    }

    private final String url;
    private final String title;
    private final MediaType type;
    private final String mimeType;
    private final String sourceUrl;
    private long byteSize = -1;
    private String formattedSize = "";

    public MediaItem(String url, String title, MediaType type, String mimeType, String sourceUrl) {
        this.url = url;
        this.title = (title != null && !title.trim().isEmpty()) ? title : extractFileName(url);
        this.type = type;
        this.mimeType = mimeType;
        this.sourceUrl = sourceUrl;
    }

    public long getByteSize() {
        return byteSize;
    }

    public void setByteSize(long byteSize) {
        this.byteSize = byteSize;
        if (byteSize > 0) {
            this.formattedSize = DownloadInfo.formatFileSize(byteSize);
        }
    }

    public String getFormattedSize() {
        return formattedSize;
    }

    public void setFormattedSize(String formattedSize) {
        this.formattedSize = formattedSize != null ? formattedSize : "";
    }

    public String getUrl() {
        return url;
    }

    public String getTitle() {
        return title;
    }

    public MediaType getType() {
        return type;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public String getFileExtension() {
        if (url == null) return "";
        String cleanUrl = url.split("\\?")[0];
        int lastDot = cleanUrl.lastIndexOf('.');
        if (lastDot > 0 && lastDot < cleanUrl.length() - 1) {
            String ext = cleanUrl.substring(lastDot + 1).toLowerCase();
            if (ext.length() <= 5 && ext.matches("[a-z0-9]+")) {
                return ext;
            }
        }
        switch (type) {
            case VIDEO: return "mp4";
            case AUDIO: return "mp3";
            case IMAGE: return "jpg";
            case STREAM: return "m3u8";
            default: return "bin";
        }
    }

    private static String extractFileName(String url) {
        if (url == null || url.isEmpty()) return "media_file";
        try {
            String path = url.split("\\?")[0];
            int lastSlash = path.lastIndexOf('/');
            if (lastSlash >= 0 && lastSlash < path.length() - 1) {
                String name = path.substring(lastSlash + 1);
                if (!name.isEmpty()) return name;
            }
        } catch (Exception ignored) {
        }
        return "media_file_" + System.currentTimeMillis();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MediaItem mediaItem = (MediaItem) o;
        return Objects.equals(url, mediaItem.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(url);
    }
}

package com.breadboard.adlp;

import android.app.DownloadManager;

import java.util.Locale;
import java.util.Objects;

public class DownloadInfo {

    private final long id;
    private final String title;
    private final String uri;
    private final String localUri;
    private final String mimeType;
    private final long bytesDownloaded;
    private final long totalBytes;
    private final int status;
    private final int reason;
    private final long timestamp;

    public DownloadInfo(long id, String title, String uri, String localUri, String mimeType,
                        long bytesDownloaded, long totalBytes, int status, int reason, long timestamp) {
        this.id = id;
        this.title = title != null && !title.isEmpty() ? title : "Download_" + id;
        this.uri = uri != null ? uri : "";
        this.localUri = localUri != null ? localUri : "";
        this.mimeType = mimeType != null ? mimeType : "";
        this.bytesDownloaded = Math.max(0, bytesDownloaded);
        this.totalBytes = totalBytes;
        this.status = status;
        this.reason = reason;
        this.timestamp = timestamp;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getUri() {
        return uri;
    }

    public String getLocalUri() {
        return localUri;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getBytesDownloaded() {
        return bytesDownloaded;
    }

    public long getTotalBytes() {
        return totalBytes;
    }

    public int getStatus() {
        return status;
    }

    public int getReason() {
        return reason;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public boolean isFinished() {
        return status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED;
    }

    public boolean isSuccessful() {
        return status == DownloadManager.STATUS_SUCCESSFUL;
    }

    public boolean isDownloading() {
        return status == DownloadManager.STATUS_RUNNING;
    }

    public boolean isPending() {
        return status == DownloadManager.STATUS_PENDING;
    }

    public boolean isFailed() {
        return status == DownloadManager.STATUS_FAILED;
    }

    public boolean isPaused() {
        return status == DownloadManager.STATUS_PAUSED;
    }

    public int getProgressPercentage() {
        if (status == DownloadManager.STATUS_SUCCESSFUL) {
            return 100;
        }
        if (totalBytes > 0) {
            return (int) Math.min(100, Math.max(0, (bytesDownloaded * 100) / totalBytes));
        }
        return 0;
    }

    public String getFormattedSize() {
        if (totalBytes > 0) {
            return formatFileSize(totalBytes);
        } else if (bytesDownloaded > 0) {
            return formatFileSize(bytesDownloaded);
        }
        return "Unknown size";
    }

    public String getFormattedProgress() {
        if (status == DownloadManager.STATUS_SUCCESSFUL) {
            return getFormattedSize();
        } else if (status == DownloadManager.STATUS_FAILED) {
            return "Download failed";
        } else if (status == DownloadManager.STATUS_PAUSED) {
            return "Paused • " + formatFileSize(bytesDownloaded);
        } else if (totalBytes > 0) {
            return String.format(Locale.getDefault(), "%s / %s (%d%%)",
                    formatFileSize(bytesDownloaded),
                    formatFileSize(totalBytes),
                    getProgressPercentage());
        } else if (bytesDownloaded > 0) {
            return formatFileSize(bytesDownloaded) + " downloaded";
        } else {
            return "Starting download...";
        }
    }

    public MediaItem.MediaType getMediaType() {
        if (mimeType.startsWith("video/") || title.endsWith(".mp4") || title.endsWith(".mkv") || title.endsWith(".webm") || title.endsWith(".m3u8")) {
            return MediaItem.MediaType.VIDEO;
        } else if (mimeType.startsWith("audio/") || title.endsWith(".mp3") || title.endsWith(".aac") || title.endsWith(".wav") || title.endsWith(".m4a") || title.endsWith(".ogg")) {
            return MediaItem.MediaType.AUDIO;
        } else if (mimeType.startsWith("image/") || title.endsWith(".jpg") || title.endsWith(".jpeg") || title.endsWith(".png") || title.endsWith(".gif") || title.endsWith(".webp")) {
            return MediaItem.MediaType.IMAGE;
        }
        return MediaItem.MediaType.VIDEO; // Default fallback
    }

    public static String formatFileSize(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        digitGroups = Math.min(digitGroups, units.length - 1);
        return String.format(Locale.getDefault(), "%.1f %s", bytes / Math.pow(1024, digitGroups), units[digitGroups]);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DownloadInfo that = (DownloadInfo) o;
        return id == that.id &&
                bytesDownloaded == that.bytesDownloaded &&
                totalBytes == that.totalBytes &&
                status == that.status &&
                Objects.equals(title, that.title);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, bytesDownloaded, totalBytes, status, title);
    }
}

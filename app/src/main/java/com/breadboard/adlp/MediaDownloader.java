package com.breadboard.adlp;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;

public class MediaDownloader {

    public static long download(Context context, MediaItem mediaItem) {
        if (context == null || mediaItem == null || mediaItem.getUrl() == null) {
            return -1;
        }

        try {
            Uri uri = Uri.parse(mediaItem.getUrl());
            DownloadManager downloadManager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);

            if (downloadManager == null) {
                Toast.makeText(context, "DownloadManager service not available", Toast.LENGTH_SHORT).show();
                return -1;
            }

            DownloadManager.Request request = new DownloadManager.Request(uri);

            // User-Agent to mimic browser request
            request.addRequestHeader("User-Agent",
                    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");

            if (mediaItem.getSourceUrl() != null && !mediaItem.getSourceUrl().isEmpty()) {
                request.addRequestHeader("Referer", mediaItem.getSourceUrl());
            }

            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(true);

            String extension = mediaItem.getFileExtension();
            String sanitizedTitle = mediaItem.getTitle().replaceAll("[^a-zA-Z0-9._-]", "_");
            if (!sanitizedTitle.toLowerCase().endsWith("." + extension)) {
                sanitizedTitle = sanitizedTitle + "." + extension;
            }

            String subDir = getSubDirectory(mediaItem.getType());
            request.setDestinationInExternalPublicDir(subDir, sanitizedTitle);
            request.setTitle(sanitizedTitle);
            request.setDescription("Downloading " + mediaItem.getType().name().toLowerCase() + "...");

            if (mediaItem.getMimeType() != null && !mediaItem.getMimeType().isEmpty()) {
                request.setMimeType(mediaItem.getMimeType());
            }

            long downloadId = downloadManager.enqueue(request);
            return downloadId;

        } catch (Exception e) {
            Toast.makeText(context, "Failed to start download: " + e.getLocalizedMessage(), Toast.LENGTH_LONG).show();
            return -1;
        }
    }

    private static String getSubDirectory(MediaItem.MediaType type) {
        switch (type) {
            case VIDEO:
            case STREAM:
                return Environment.DIRECTORY_MOVIES;
            case AUDIO:
                return Environment.DIRECTORY_MUSIC;
            case IMAGE:
                return Environment.DIRECTORY_PICTURES;
            default:
                return Environment.DIRECTORY_DOWNLOADS;
        }
    }
}

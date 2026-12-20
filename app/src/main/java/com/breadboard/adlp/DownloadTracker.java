package com.breadboard.adlp;

import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class DownloadTracker {

    public static List<DownloadInfo> queryAllDownloads(Context context) {
        List<DownloadInfo> list = new ArrayList<>();
        if (context == null) return list;

        DownloadManager downloadManager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloadManager == null) return list;

        DownloadManager.Query query = new DownloadManager.Query();
        try (Cursor cursor = downloadManager.query(query)) {
            if (cursor != null) {
                int idCol = cursor.getColumnIndex(DownloadManager.COLUMN_ID);
                int titleCol = cursor.getColumnIndex(DownloadManager.COLUMN_TITLE);
                int uriCol = cursor.getColumnIndex(DownloadManager.COLUMN_URI);
                int localUriCol = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
                int mimeCol = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE);
                int bytesCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                int totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                int statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                int reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
                int timeCol = cursor.getColumnIndex(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP);

                while (cursor.moveToNext()) {
                    long id = idCol >= 0 ? cursor.getLong(idCol) : -1;
                    String title = titleCol >= 0 ? cursor.getString(titleCol) : "";
                    String uri = uriCol >= 0 ? cursor.getString(uriCol) : "";
                    String localUri = localUriCol >= 0 ? cursor.getString(localUriCol) : "";
                    String mimeType = mimeCol >= 0 ? cursor.getString(mimeCol) : "";
                    long bytesDownloaded = bytesCol >= 0 ? cursor.getLong(bytesCol) : 0;
                    long totalBytes = totalCol >= 0 ? cursor.getLong(totalCol) : 0;
                    int status = statusCol >= 0 ? cursor.getInt(statusCol) : 0;
                    int reason = reasonCol >= 0 ? cursor.getInt(reasonCol) : 0;
                    long timestamp = timeCol >= 0 ? cursor.getLong(timeCol) : 0;

                    list.add(new DownloadInfo(
                            id, title, uri, localUri, mimeType,
                            bytesDownloaded, totalBytes, status, reason, timestamp
                    ));
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Sort descending by timestamp (newest first)
        list.sort((a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
        return list;
    }

    public static void removeDownload(Context context, long downloadId) {
        if (context == null || downloadId <= 0) return;
        DownloadManager downloadManager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloadManager != null) {
            downloadManager.remove(downloadId);
        }
    }

    public static int clearCompletedDownloads(Context context) {
        if (context == null) return 0;
        List<DownloadInfo> downloads = queryAllDownloads(context);
        int clearedCount = 0;
        DownloadManager downloadManager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloadManager == null) return 0;

        for (DownloadInfo info : downloads) {
            if (info.isFinished()) {
                downloadManager.remove(info.getId());
                clearedCount++;
            }
        }
        return clearedCount;
    }

    public static void openDownloadedFile(Context context, DownloadInfo downloadInfo) {
        if (context == null || downloadInfo == null) return;

        DownloadManager downloadManager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloadManager == null) return;

        Uri contentUri = null;

        try {
            contentUri = downloadManager.getUriForDownloadedFile(downloadInfo.getId());
        } catch (Exception ignored) {
        }

        if (contentUri == null && downloadInfo.getLocalUri() != null && !downloadInfo.getLocalUri().isEmpty()) {
            try {
                Uri rawUri = Uri.parse(downloadInfo.getLocalUri());
                if ("file".equalsIgnoreCase(rawUri.getScheme()) && rawUri.getPath() != null) {
                    File file = new File(rawUri.getPath());
                    if (file.exists()) {
                        contentUri = FileProvider.getUriForFile(
                                context,
                                context.getPackageName() + ".fileprovider",
                                file
                        );
                    }
                } else {
                    contentUri = rawUri;
                }
            } catch (Exception ignored) {
            }
        }

        if (contentUri == null) {
            Toast.makeText(context, "Downloaded file not found on storage", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Intent.ACTION_VIEW);
        String mimeType = downloadInfo.getMimeType();
        if (mimeType == null || mimeType.trim().isEmpty()) {
            mimeType = "*/*";
        }

        intent.setDataAndType(contentUri, mimeType);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(context, "Could not open file: " + e.getLocalizedMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void retryDownload(Context context, DownloadInfo downloadInfo) {
        if (context == null || downloadInfo == null) return;
        if (downloadInfo.getUri() == null || downloadInfo.getUri().isEmpty()) {
            Toast.makeText(context, "Cannot retry download: missing original URL", Toast.LENGTH_SHORT).show();
            return;
        }

        // Remove failed entry first
        removeDownload(context, downloadInfo.getId());

        // Re-enqueue using MediaDownloader
        MediaItem mediaItem = new MediaItem(
                downloadInfo.getUri(),
                downloadInfo.getTitle(),
                downloadInfo.getMediaType(),
                downloadInfo.getMimeType(),
                ""
        );

        MediaDownloader.download(context, mediaItem);
    }
}

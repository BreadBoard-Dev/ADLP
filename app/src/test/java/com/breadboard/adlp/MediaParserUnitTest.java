package com.breadboard.adlp;

import org.junit.Test;

import static org.junit.Assert.*;

public class MediaParserUnitTest {

    @Test
    public void testMediaItemFileExtension() {
        MediaItem itemMp4 = new MediaItem("https://example.com/video.mp4?token=123", "Sample Video", MediaItem.MediaType.VIDEO, "video/mp4", "https://example.com");
        assertEquals("mp4", itemMp4.getFileExtension());

        MediaItem itemM3u8 = new MediaItem("https://example.com/live/playlist.m3u8", "Live Stream", MediaItem.MediaType.STREAM, "application/x-mpegurl", "https://example.com");
        assertEquals("m3u8", itemM3u8.getFileExtension());

        MediaItem itemNoExt = new MediaItem("https://example.com/get_video_stream", "Dynamic Stream", MediaItem.MediaType.VIDEO, "video/mp4", "https://example.com");
        assertEquals("mp4", itemNoExt.getFileExtension());
    }

    @Test
    public void testMediaItemSizeFormatting() {
        MediaItem item = new MediaItem("https://example.com/music.mp3", "Song Title", MediaItem.MediaType.AUDIO, "audio/mpeg", "https://example.com");
        item.setByteSize(10485760); // 10 MB
        assertEquals("10.0 MB", item.getFormattedSize());
    }

    @Test
    public void testDownloadInfoProgress() {
        DownloadInfo infoDownloading = new DownloadInfo(
                101, "video_sample.mp4", "https://example.com/video_sample.mp4",
                "file:///storage/emulated/0/Movies/video_sample.mp4", "video/mp4",
                5242880, 10485760, 2, 0, System.currentTimeMillis() // STATUS_RUNNING = 2
        );

        assertTrue(infoDownloading.isDownloading());
        assertEquals(50, infoDownloading.getProgressPercentage());
        assertEquals(MediaItem.MediaType.VIDEO, infoDownloading.getMediaType());
    }

    @Test
    public void testDownloadInfoFormatting() {
        assertEquals("0 B", DownloadInfo.formatFileSize(0));
        assertEquals("500.0 B", DownloadInfo.formatFileSize(500));
        assertEquals("1.0 KB", DownloadInfo.formatFileSize(1024));
        assertEquals("5.0 MB", DownloadInfo.formatFileSize(5 * 1024 * 1024));
        assertEquals("2.5 GB", DownloadInfo.formatFileSize((long) (2.5 * 1024 * 1024 * 1024)));
    }
}

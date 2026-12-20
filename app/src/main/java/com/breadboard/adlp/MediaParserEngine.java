package com.breadboard.adlp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MediaParserEngine {

    public interface OnMediaFoundListener {
        void onMediaDiscovered(MediaItem item);
        void onMediaSizeUpdated(MediaItem item);
        void onParsingProgress(String status);
        void onParsingComplete(int totalCount);
        void onWebProgressChanged(int progress);
        void onPageTitleReceived(String title, String url);
        void onClearMediaList();
    }

    private final OnMediaFoundListener listener;
    private final Set<String> discoveredUrls = Collections.synchronizedSet(new HashSet<>());
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(8);

    private WebView sniffingWebView;
    private String currentTargetUrl;
    private boolean isParsing = false;

    // Media Regex Patterns
    private static final Pattern VIDEO_PATTERN = Pattern.compile("(?i)(\\.(mp4|webm|mkv|mov|avi|flv)|mime=video|videoplayback|/get_file/|/get_video|/video_file|/stream/)");
    private static final Pattern AUDIO_PATTERN = Pattern.compile("(?i)(\\.(mp3|m4a|aac|wav|ogg|flac)|mime=audio)");
    private static final Pattern IMAGE_PATTERN = Pattern.compile("(?i)\\.(jpg|jpeg|png|gif|webp|bmp|svg)(\\?.*)?$");
    private static final Pattern STREAM_PATTERN = Pattern.compile("(?i)(\\.(m3u8|mpd)|manifest/hls|master\\.m3u8|index\\.m3u8|playlist\\.m3u8)");

    // Script Inline Video Pattern
    private static final Pattern SCRIPT_MEDIA_PATTERN = Pattern.compile("(?i)https?://[^\\s\"'<>\\\\]+?\\.(mp4|m3u8|webm|mpd|mov|flv)(\\?[^\\s\"'<>\\\\]*)?");

    // Ad Host & Tracker Filter Pattern
    private static final Pattern AD_HOST_PATTERN = Pattern.compile(
            "(?i)(doubleclick|googlesyndication|googleadservices|adnxs|adroll|outbrain|taboola|popads|popunder|adsterra|exoclick|juicyads|propellerads|adform|rubiconproject|pubmatic|casalemedia|openx|yieldmo|amazon-adsystem|syndication|adservice|analytics|telemetry|pixel)"
    );

    // Javascript injection snippet for live media detection (iframe, XHR/Fetch hook, event listeners, mutation observer)
    private static final String JS_MEDIA_SNIFFER_SCRIPT =
            "(function() {" +
                    "  if (window.__mediaSnifferInjected) return;" +
                    "  window.__mediaSnifferInjected = true;" +
                    "  function reportMedia(src, type) {" +
                    "    if (!src || typeof src !== 'string') return;" +
                    "    if (src.indexOf('blob:') === 0 || src.indexOf('data:') === 0) return;" +
                    "    if (typeof AndroidMediaBridge !== 'undefined' && AndroidMediaBridge.onMediaDetected) {" +
                    "      AndroidMediaBridge.onMediaDetected(src, type || 'media');" +
                    "    }" +
                    "  }" +
                    "  function checkElement(el) {" +
                    "    if (!el) return;" +
                    "    var src = el.src || (el.dataset && el.dataset.src);" +
                    "    if (src) reportMedia(src, el.tagName);" +
                    "    var currentSrc = el.currentSrc;" +
                    "    if (currentSrc && currentSrc !== src) reportMedia(currentSrc, el.tagName);" +
                    "    if (el.querySelectorAll) {" +
                    "      el.querySelectorAll('source').forEach(function(s) {" +
                    "        if (s.src) reportMedia(s.src, 'SOURCE');" +
                    "      });" +
                    "    }" +
                    "  }" +
                    "  document.querySelectorAll('video, audio, source, img').forEach(checkElement);" +
                    "  document.querySelectorAll('iframe').forEach(function(frame) {" +
                    "    if (frame.src) reportMedia(frame.src, 'IFRAME');" +
                    "    try {" +
                    "      var doc = frame.contentDocument || frame.contentWindow.document;" +
                    "      if (doc) doc.querySelectorAll('video, audio, source, img').forEach(checkElement);" +
                    "    } catch(e) {}" +
                    "  });" +
                    "  ['play', 'playing', 'loadstart', 'canplay', 'loadedmetadata', 'change', 'click'].forEach(function(evt) {" +
                    "    document.addEventListener(evt, function(e) {" +
                    "      if (e.target) checkElement(e.target);" +
                    "    }, true);" +
                    "  });" +
                    "  try {" +
                    "    var origOpen = XMLHttpRequest.prototype.open;" +
                    "    XMLHttpRequest.prototype.open = function(method, url) {" +
                    "      if (url) reportMedia(url.toString(), 'XHR');" +
                    "      return origOpen.apply(this, arguments);" +
                    "    };" +
                    "    var origFetch = window.fetch;" +
                    "    if (origFetch) {" +
                    "      window.fetch = function(input, init) {" +
                    "        var url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');" +
                    "        if (url) reportMedia(url.toString(), 'FETCH');" +
                    "        return origFetch.apply(this, arguments);" +
                    "      };" +
                    "    }" +
                    "  } catch(err) {}" +
                    "  try {" +
                    "    var observer = new MutationObserver(function(mutations) {" +
                    "      mutations.forEach(function(mutation) {" +
                    "        if (mutation.type === 'childList') {" +
                    "          mutation.addedNodes.forEach(function(node) {" +
                    "            if (node.nodeType === 1) {" +
                    "              if (node.tagName === 'VIDEO' || node.tagName === 'AUDIO' || node.tagName === 'SOURCE' || node.tagName === 'IFRAME') {" +
                    "                checkElement(node);" +
                    "              }" +
                    "              if (node.querySelectorAll) {" +
                    "                node.querySelectorAll('video, audio, source, iframe').forEach(checkElement);" +
                    "              }" +
                    "            }" +
                    "          });" +
                    "        } else if (mutation.type === 'attributes') {" +
                    "          checkElement(mutation.target);" +
                    "        }" +
                    "      });" +
                    "    });" +
                    "    observer.observe(document.documentElement || document.body, {" +
                    "      childList: true," +
                    "      subtree: true," +
                    "      attributes: true," +
                    "      attributeFilter: ['src', 'data-src']" +
                    "    });" +
                    "  } catch(err) {}" +
                    "})()";

    public MediaParserEngine(Context context, OnMediaFoundListener listener) {
        this.listener = listener;
    }

    public class MediaJSBridge {
        @JavascriptInterface
        public void onMediaDetected(String url, String tag) {
            if (url != null && !url.trim().isEmpty()) {
                mainHandler.post(() -> checkAndAddByUrlPattern(url, null));
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    public void attachWebView(WebView webView) {
        this.sniffingWebView = webView;
        if (webView == null) return;

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setUserAgentString("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");

        // Enable Cookies & Third Party Cookies for iframe video embeds
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        // Attach Javascript Bridge for Real-time Media Callbacks
        webView.addJavascriptInterface(new MediaJSBridge(), "AndroidMediaBridge");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                super.onProgressChanged(view, newProgress);
                mainHandler.post(() -> {
                    if (listener != null) {
                        listener.onWebProgressChanged(newProgress);
                    }
                });
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                super.onReceivedTitle(view, title);
                mainHandler.post(() -> {
                    if (listener != null) {
                        listener.onPageTitleReceived(title, view.getUrl());
                    }
                });
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                // Block unwanted popup ad windows
                return false;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                currentTargetUrl = url;
                discoveredUrls.clear();
                isParsing = true;

                mainHandler.post(() -> {
                    if (listener != null) {
                        listener.onClearMediaList();
                        listener.onParsingProgress("Loading webpage...");
                    }
                });

                final String urlToParse = url;
                executor.execute(() -> parseWithJsoup(urlToParse));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String url = request.getUrl().toString();
                    if (AD_HOST_PATTERN.matcher(url).find()) {
                        // Block navigating to ad popups/redirects
                        return true;
                    }
                }
                return super.shouldOverrideUrlLoading(view, request);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String resourceUrl = request.getUrl().toString();
                    checkAndAddByUrlPattern(resourceUrl, null);
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onLoadResource(WebView view, String url) {
                super.onLoadResource(view, url);
                if (url != null) {
                    checkAndAddByUrlPattern(url, null);
                    // Inject sniffer script periodically as resources load
                    view.evaluateJavascript(JS_MEDIA_SNIFFER_SCRIPT, null);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                notifyProgress("Extracting rendered DOM elements & video frames...");

                // Inject live media listener, XHR/Fetch hook, and mutation observer
                view.evaluateJavascript(JS_MEDIA_SNIFFER_SCRIPT, value -> mainHandler.postDelayed(() -> {
                    if (isParsing) {
                        notifyProgress("Webpage loaded. Ready for play/ad-skip...");
                        if (listener != null) {
                            listener.onParsingComplete(discoveredUrls.size());
                        }
                    }
                }, 1000));
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                checkAndAddByUrlPattern(url, null));
    }

    public void loadUrl(String inputUrl) {
        if (inputUrl == null || inputUrl.trim().isEmpty()) {
            notifyProgress("Invalid URL provided.");
            return;
        }

        String formattedUrl = inputUrl.trim();
        if (!formattedUrl.startsWith("http://") && !formattedUrl.startsWith("https://")) {
            formattedUrl = "https://" + formattedUrl;
        }

        this.currentTargetUrl = formattedUrl;
        this.discoveredUrls.clear();
        this.isParsing = true;

        if (sniffingWebView != null) {
            sniffingWebView.loadUrl(formattedUrl);
        } else {
            final String urlToParse = formattedUrl;
            executor.execute(() -> parseWithJsoup(urlToParse));
        }
    }

    public void parseUrl(String inputUrl) {
        loadUrl(inputUrl);
    }

    public void stop() {
        isParsing = false;
        if (sniffingWebView != null) {
            sniffingWebView.stopLoading();
        }
    }

    private void parseWithJsoup(String pageUrl) {
        try {
            Document doc = Jsoup.connect(pageUrl)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .timeout(10000)
                    .followRedirects(true)
                    .get();

            // Extract OpenGraph / Meta media
            Elements metaTags = doc.select("meta[property^=og:], meta[name^=twitter:], meta[property^=media]");
            for (Element meta : metaTags) {
                String property = meta.attr("property");
                if (property.isEmpty()) {
                    property = meta.attr("name");
                }
                String content = meta.attr("content");

                if (!content.isEmpty()) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, content);
                    if (property.contains("video")) {
                        addMedia(absUrl, doc.title(), MediaItem.MediaType.VIDEO, "video/mp4");
                    } else if (property.contains("image")) {
                        addMedia(absUrl, doc.title(), MediaItem.MediaType.IMAGE, "image/jpeg");
                    } else if (property.contains("audio")) {
                        addMedia(absUrl, doc.title(), MediaItem.MediaType.AUDIO, "audio/mpeg");
                    }
                }
            }

            // Extract HTML5 <video> and <source>
            Elements videos = doc.select("video, video source");
            for (Element vid : videos) {
                String src = vid.attr("src");
                if (!src.isEmpty()) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, src);
                    String typeStr = vid.attr("type");
                    addMedia(absUrl, doc.title(), MediaItem.MediaType.VIDEO, typeStr.isEmpty() ? "video/mp4" : typeStr);
                }
            }

            // Extract HTML5 <audio> and <source>
            Elements audios = doc.select("audio, audio source");
            for (Element aud : audios) {
                String src = aud.attr("src");
                if (!src.isEmpty()) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, src);
                    String typeStr = aud.attr("type");
                    addMedia(absUrl, doc.title(), MediaItem.MediaType.AUDIO, typeStr.isEmpty() ? "audio/mpeg" : typeStr);
                }
            }

            // Extract <img> and data-src attributes
            Elements images = doc.select("img[src], img[data-src]");
            for (Element img : images) {
                String src = img.attr("src");
                if (src.isEmpty()) {
                    src = img.attr("data-src");
                }
                if (!src.isEmpty() && !src.startsWith("data:")) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, src);
                    String alt = img.attr("alt");
                    addMedia(absUrl, alt.isEmpty() ? doc.title() : alt, MediaItem.MediaType.IMAGE, "image/jpeg");
                }
            }

            // Extract <iframe> and <embed> tags (embedded video players)
            Elements iframes = doc.select("iframe[src], embed[src]");
            for (Element iframe : iframes) {
                String src = iframe.attr("src");
                if (!src.isEmpty() && !src.startsWith("javascript:")) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, src);
                    checkAndAddByUrlPattern(absUrl, doc.title());
                    // Recursively inspect iframe source for video links
                    if (!Objects.equals(absUrl, pageUrl)) {
                        executor.execute(() -> parseIframeJsoup(absUrl));
                    }
                }
            }

            // Scan inline <script> tags for embedded video URLs (e.g. file: "http...", sources: [...])
            Elements scripts = doc.select("script");
            for (Element script : scripts) {
                String scriptText = script.html();
                Matcher matcher = SCRIPT_MEDIA_PATTERN.matcher(scriptText);
                while (matcher.find()) {
                    String foundUrl = matcher.group();
                    checkAndAddByUrlPattern(foundUrl, doc.title());
                }
            }

            // Extract <a> links pointing directly to media files
            Elements links = doc.select("a[href]");
            for (Element link : links) {
                String href = link.attr("href");
                if (!href.isEmpty() && !href.startsWith("javascript:")) {
                    String absUrl = resolveAbsoluteUrl(pageUrl, href);
                    checkAndAddByUrlPattern(absUrl, link.text());
                }
            }

            notifyProgress("Static HTML parsing complete.");
        } catch (Exception e) {
            notifyProgress("Browsing page via Web Engine...");
        }
    }

    private void parseIframeJsoup(String iframeUrl) {
        try {
            Document doc = Jsoup.connect(iframeUrl)
                    .userAgent("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                    .timeout(8000)
                    .followRedirects(true)
                    .get();

            Elements videos = doc.select("video, video source");
            for (Element vid : videos) {
                String src = vid.attr("src");
                if (!src.isEmpty()) {
                    String absUrl = resolveAbsoluteUrl(iframeUrl, src);
                    addMedia(absUrl, doc.title(), MediaItem.MediaType.VIDEO, "video/mp4");
                }
            }

            Elements scripts = doc.select("script");
            for (Element script : scripts) {
                String scriptText = script.html();
                Matcher matcher = SCRIPT_MEDIA_PATTERN.matcher(scriptText);
                while (matcher.find()) {
                    String foundUrl = matcher.group();
                    checkAndAddByUrlPattern(foundUrl, doc.title());
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void checkAndAddByUrlPattern(String url, String customTitle) {
        if (url == null || url.trim().isEmpty() || url.startsWith("data:") || url.startsWith("blob:")) {
            return;
        }

        String cleanUrl = url.trim();

        // Ignore known ad domain URLs and tracker links
        if (AD_HOST_PATTERN.matcher(cleanUrl).find()) {
            return;
        }

        if (VIDEO_PATTERN.matcher(cleanUrl).find()) {
            addMedia(cleanUrl, customTitle, MediaItem.MediaType.VIDEO, "video/mp4");
        } else if (AUDIO_PATTERN.matcher(cleanUrl).find()) {
            addMedia(cleanUrl, customTitle, MediaItem.MediaType.AUDIO, "audio/mpeg");
        } else if (STREAM_PATTERN.matcher(cleanUrl).find()) {
            addMedia(cleanUrl, customTitle, MediaItem.MediaType.STREAM, "application/x-mpegurl");
        } else if (IMAGE_PATTERN.matcher(cleanUrl).find()) {
            addMedia(cleanUrl, customTitle, MediaItem.MediaType.IMAGE, "image/jpeg");
        }
    }

    private void addMedia(String mediaUrl, String title, MediaItem.MediaType type, String mimeType) {
        if (mediaUrl == null || mediaUrl.isEmpty()) return;

        if (discoveredUrls.add(mediaUrl)) {
            MediaItem item = new MediaItem(mediaUrl, title, type, mimeType, currentTargetUrl);
            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onMediaDiscovered(item);
                }
            });

            // Calculate media size asynchronously
            fetchMediaSize(item);
        }
    }

    private void fetchMediaSize(MediaItem item) {
        if (item == null || item.getUrl() == null) return;
        if (item.getType() == MediaItem.MediaType.STREAM) {
            return;
        }

        executor.execute(() -> {
            try {
                URL url = new URL(item.getUrl());
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("HEAD");
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
                if (item.getSourceUrl() != null && !item.getSourceUrl().isEmpty()) {
                    conn.setRequestProperty("Referer", item.getSourceUrl());
                }
                conn.connect();

                long length = conn.getContentLengthLong();
                conn.disconnect();

                if (length <= 0) {
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("Range", "bytes=0-0");
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(4000);
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
                    if (item.getSourceUrl() != null && !item.getSourceUrl().isEmpty()) {
                        conn.setRequestProperty("Referer", item.getSourceUrl());
                    }
                    conn.connect();

                    String contentRange = conn.getHeaderField("Content-Range");
                    if (contentRange != null && contentRange.contains("/")) {
                        String total = contentRange.substring(contentRange.lastIndexOf("/") + 1).trim();
                        try {
                            length = Long.parseLong(total);
                        } catch (Exception ignored) {}
                    }
                    if (length <= 0) {
                        length = conn.getContentLengthLong();
                    }
                    conn.disconnect();
                }

                if (length > 0) {
                    item.setByteSize(length);
                } else {
                    item.setFormattedSize("Unknown size");
                }
            } catch (Exception e) {
                item.setFormattedSize("Unknown size");
            }

            mainHandler.post(() -> {
                if (listener != null) {
                    listener.onMediaSizeUpdated(item);
                }
            });
        });
    }

    private String resolveAbsoluteUrl(String baseUrl, String relativeUrl) {
        try {
            URI base = new URI(baseUrl);
            URI resolved = base.resolve(relativeUrl);
            return resolved.toString();
        } catch (Exception e) {
            return relativeUrl;
        }
    }

    private void notifyProgress(String status) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onParsingProgress(status);
            }
        });
    }
}

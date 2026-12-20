package com.breadboard.adlp;

import android.Manifest;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.breadboard.adlp.databinding.ActivityMainBinding;
import com.breadboard.adlp.databinding.LayoutBottomSheetMediaBinding;
import com.breadboard.adlp.databinding.LayoutDownloadsTabBinding;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private LayoutBottomSheetMediaBinding sheetBinding;
    private LayoutDownloadsTabBinding downloadsBinding;
    private BottomSheetDialog bottomSheetDialog;

    private MediaAdapter mediaAdapter;
    private DownloadsAdapter downloadsAdapter;
    private MediaParserEngine parserEngine;
    private MediaItem pendingDownloadItem;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isAutoRefreshRunning = false;

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshDownloadsList();
            if (isAutoRefreshRunning) {
                handler.postDelayed(this, 1000);
            }
        }
    };

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshDownloadsList();
        }
    };

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (pendingDownloadItem != null) {
                    performDownload(pendingDownloadItem);
                    pendingDownloadItem = null;
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        downloadsBinding = binding.layoutDownloadsContainer;

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int statusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int navBarBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;

            binding.toolbar.setPadding(0, statusBarTop, 0, 0);
            binding.bottomNavigation.setPadding(0, 0, 0, navBarBottom);

            return insets;
        });

        setSupportActionBar(binding.toolbar);

        setupBottomSheet();
        setupDownloadsTab();
        setupBottomNavigation();
        setupParserEngine();
        setupInputAndListeners();
        setupBackNavigation();

        // Load initial default webpage
        String initialUrl = getString(R.string.default_url);
        binding.editTextUrl.setText(initialUrl);
        startBrowsing(initialUrl);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        ContextCompat.registerReceiver(this, downloadReceiver, filter, ContextCompat.RECEIVER_EXPORTED);

        refreshDownloadsList();
        if (binding.bottomNavigation.getSelectedItemId() == R.id.nav_downloads) {
            startDownloadsAutoRefresh();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(downloadReceiver);
        } catch (Exception ignored) {
        }
        stopDownloadsAutoRefresh();
    }

    private void setupBottomSheet() {
        bottomSheetDialog = new BottomSheetDialog(this);
        sheetBinding = LayoutBottomSheetMediaBinding.inflate(getLayoutInflater());
        bottomSheetDialog.setContentView(sheetBinding.getRoot());

        mediaAdapter = new MediaAdapter(this::checkPermissionAndDownload);
        sheetBinding.recyclerViewMedia.setLayoutManager(new LinearLayoutManager(this));
        sheetBinding.recyclerViewMedia.setAdapter(mediaAdapter);

        sheetBinding.btnCloseSheet.setOnClickListener(v -> bottomSheetDialog.dismiss());

        sheetBinding.btnDownloadAll.setOnClickListener(v -> {
            List<MediaItem> itemsToDownload = mediaAdapter.getFilteredItems();
            if (itemsToDownload.isEmpty()) {
                Toast.makeText(this, "No media items to download", Toast.LENGTH_SHORT).show();
                return;
            }
            for (MediaItem item : itemsToDownload) {
                checkPermissionAndDownload(item);
            }
            Toast.makeText(this, "Downloading " + itemsToDownload.size() + " items...", Toast.LENGTH_SHORT).show();
        });

        sheetBinding.chipGroupFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_filter_videos)) {
                mediaAdapter.setFilter(MediaItem.MediaType.VIDEO);
            } else if (checkedIds.contains(R.id.chip_filter_audios)) {
                mediaAdapter.setFilter(MediaItem.MediaType.AUDIO);
            } else if (checkedIds.contains(R.id.chip_filter_images)) {
                mediaAdapter.setFilter(MediaItem.MediaType.IMAGE);
            } else {
                mediaAdapter.setFilter(null);
            }
            updateMediaCountStatus();
        });
    }

    private void setupDownloadsTab() {
        downloadsAdapter = new DownloadsAdapter(new DownloadsAdapter.OnDownloadActionListener() {
            @Override
            public void onOpenClick(DownloadInfo item) {
                DownloadTracker.openDownloadedFile(MainActivity.this, item);
            }

            @Override
            public void onCancelOrDeleteClick(DownloadInfo item) {
                DownloadTracker.removeDownload(MainActivity.this, item.getId());
                refreshDownloadsList();
            }

            @Override
            public void onRetryClick(DownloadInfo item) {
                DownloadTracker.retryDownload(MainActivity.this, item);
                refreshDownloadsList();
            }
        });

        downloadsBinding.recyclerViewDownloads.setLayoutManager(new LinearLayoutManager(this));
        downloadsBinding.recyclerViewDownloads.setAdapter(downloadsAdapter);

        downloadsBinding.btnClearCompleted.setOnClickListener(v -> {
            int cleared = DownloadTracker.clearCompletedDownloads(this);
            refreshDownloadsList();
            if (cleared > 0) {
                Toast.makeText(this, "Cleared " + cleared + " completed downloads", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "No completed downloads to clear", Toast.LENGTH_SHORT).show();
            }
        });

        downloadsBinding.chipGroupDownloadsFilters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chip_download_filter_in_progress)) {
                downloadsAdapter.setFilterMode(DownloadsAdapter.FilterMode.IN_PROGRESS);
            } else if (checkedIds.contains(R.id.chip_download_filter_completed)) {
                downloadsAdapter.setFilterMode(DownloadsAdapter.FilterMode.COMPLETED);
            } else if (checkedIds.contains(R.id.chip_download_filter_failed)) {
                downloadsAdapter.setFilterMode(DownloadsAdapter.FilterMode.FAILED);
            } else {
                downloadsAdapter.setFilterMode(DownloadsAdapter.FilterMode.ALL);
            }
            updateDownloadsEmptyState();
        });
    }

    private void setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_browser) {
                binding.layoutBrowserContainer.setVisibility(View.VISIBLE);
                downloadsBinding.getRoot().setVisibility(View.GONE);
                if (mediaAdapter.getTotalCount() > 0) {
                    binding.fabDownloadMedia.show();
                }
                stopDownloadsAutoRefresh();
                return true;
            } else if (itemId == R.id.nav_downloads) {
                binding.layoutBrowserContainer.setVisibility(View.GONE);
                downloadsBinding.getRoot().setVisibility(View.VISIBLE);
                binding.fabDownloadMedia.hide();
                refreshDownloadsList();
                startDownloadsAutoRefresh();
                return true;
            }
            return false;
        });
    }

    private void setupParserEngine() {
        parserEngine = new MediaParserEngine(this, new MediaParserEngine.OnMediaFoundListener() {
            @Override
            public void onMediaDiscovered(MediaItem item) {
                mediaAdapter.addMediaItem(item);
                updateMediaCountStatus();
            }

            @Override
            public void onMediaSizeUpdated(MediaItem item) {
                mediaAdapter.updateMediaItem(item);
            }

            @Override
            public void onParsingProgress(String status) {
                binding.textStatus.setText(status);
            }

            @Override
            public void onParsingComplete(int totalCount) {
                updateMediaCountStatus();
            }

            @Override
            public void onWebProgressChanged(int progress) {
                if (progress < 100) {
                    binding.webProgressBar.setVisibility(View.VISIBLE);
                    binding.webProgressBar.setProgress(progress);
                } else {
                    binding.webProgressBar.setVisibility(View.GONE);
                }
                updateNavButtons();
            }

            @Override
            public void onPageTitleReceived(String title, String url) {
                if (url != null && !binding.editTextUrl.hasFocus()) {
                    binding.editTextUrl.setText(url);
                }
                if (title != null && !title.isEmpty()) {
                    binding.textStatus.setText(title);
                }
            }

            @Override
            public void onClearMediaList() {
                mediaAdapter.clear();
                updateMediaCountStatus();
            }
        });

        parserEngine.attachWebView(binding.webViewBrowser);
    }

    private void setupInputAndListeners() {
        binding.inputLayoutUrl.setEndIconOnClickListener(v -> pasteFromClipboard());
        binding.btnFetch.setOnClickListener(v -> loadUrlFromInput());

        binding.editTextUrl.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadUrlFromInput();
                return true;
            }
            return false;
        });

        binding.btnWebBack.setOnClickListener(v -> {
            if (binding.webViewBrowser.canGoBack()) {
                binding.webViewBrowser.goBack();
            }
        });

        binding.btnWebForward.setOnClickListener(v -> {
            if (binding.webViewBrowser.canGoForward()) {
                binding.webViewBrowser.goForward();
            }
        });

        binding.btnWebRefresh.setOnClickListener(v -> binding.webViewBrowser.reload());

        binding.fabDownloadMedia.setOnClickListener(v -> bottomSheetDialog.show());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (bottomSheetDialog.isShowing()) {
                    bottomSheetDialog.dismiss();
                } else if (binding.bottomNavigation.getSelectedItemId() == R.id.nav_downloads) {
                    binding.bottomNavigation.setSelectedItemId(R.id.nav_browser);
                } else if (binding.webViewBrowser.canGoBack()) {
                    binding.webViewBrowser.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void loadUrlFromInput() {
        String url = binding.editTextUrl.getText() != null ?
                binding.editTextUrl.getText().toString().trim() : "";

        if (url.isEmpty()) {
            binding.inputLayoutUrl.setError(getString(R.string.error_enter_url));
            return;
        }

        binding.inputLayoutUrl.setError(null);
        hideKeyboard();
        startBrowsing(url);
    }

    private void startBrowsing(String url) {
        parserEngine.loadUrl(url);
    }

    private void updateMediaCountStatus() {
        int total = mediaAdapter.getTotalCount();
        int filtered = mediaAdapter.getFilteredCount();

        binding.fabDownloadMedia.setText(getString(R.string.btn_detected_media, total));

        if (total == 0) {
            sheetBinding.textEmptyState.setVisibility(View.VISIBLE);
            sheetBinding.recyclerViewMedia.setVisibility(View.GONE);
            sheetBinding.btnDownloadAll.setVisibility(View.GONE);
            sheetBinding.textMediaCountStatus.setText(R.string.status_no_media);
            binding.fabDownloadMedia.hide();
        } else {
            sheetBinding.textEmptyState.setVisibility(View.GONE);
            sheetBinding.recyclerViewMedia.setVisibility(View.VISIBLE);
            sheetBinding.btnDownloadAll.setVisibility(View.VISIBLE);
            sheetBinding.btnDownloadAll.setText(getString(R.string.btn_download_all, total));
            sheetBinding.textMediaCountStatus.setText(getString(R.string.status_display_count, filtered, total));
            if (binding.bottomNavigation.getSelectedItemId() == R.id.nav_browser) {
                binding.fabDownloadMedia.show();
            }
        }
    }

    private void updateNavButtons() {
        binding.btnWebBack.setEnabled(binding.webViewBrowser.canGoBack());
        binding.btnWebForward.setEnabled(binding.webViewBrowser.canGoForward());
    }

    private void refreshDownloadsList() {
        List<DownloadInfo> downloads = DownloadTracker.queryAllDownloads(this);
        downloadsAdapter.updateDownloads(downloads);

        int inProgress = downloadsAdapter.getInProgressCount();
        int completed = downloadsAdapter.getCompletedCount();

        downloadsBinding.textInProgressCount.setText(String.valueOf(inProgress));
        downloadsBinding.textCompletedCount.setText(String.valueOf(completed));

        if (downloadsBinding.textDownloadsSummary != null) {
            downloadsBinding.textDownloadsSummary.setText(
                    getString(R.string.status_download_summary, inProgress, completed));
        }

        // Update badge on Downloads tab
        BadgeDrawable badge = binding.bottomNavigation.getOrCreateBadge(R.id.nav_downloads);
        if (inProgress > 0) {
            badge.setNumber(inProgress);
            badge.setVisible(true);
        } else {
            badge.setVisible(false);
        }

        updateDownloadsEmptyState();
    }

    private void updateDownloadsEmptyState() {
        if (downloadsAdapter.getDisplayedCount() == 0) {
            downloadsBinding.layoutDownloadsEmpty.setVisibility(View.VISIBLE);
            downloadsBinding.recyclerViewDownloads.setVisibility(View.GONE);
        } else {
            downloadsBinding.layoutDownloadsEmpty.setVisibility(View.GONE);
            downloadsBinding.recyclerViewDownloads.setVisibility(View.VISIBLE);
        }
    }

    private void startDownloadsAutoRefresh() {
        if (!isAutoRefreshRunning) {
            isAutoRefreshRunning = true;
            handler.post(autoRefreshRunnable);
        }
    }

    private void stopDownloadsAutoRefresh() {
        isAutoRefreshRunning = false;
        handler.removeCallbacks(autoRefreshRunnable);
    }

    private void pasteFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && clipboard.hasPrimaryClip()) {
            ClipData clipData = clipboard.getPrimaryClip();
            if (clipData != null && clipData.getItemCount() > 0) {
                CharSequence pastedText = clipData.getItemAt(0).getText();
                if (pastedText != null) {
                    binding.editTextUrl.setText(pastedText.toString().trim());
                    Toast.makeText(this, "URL pasted", Toast.LENGTH_SHORT).show();
                }
            }
        } else {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkPermissionAndDownload(MediaItem item) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingDownloadItem = item;
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                return;
            }
        }
        performDownload(item);
    }

    private void performDownload(MediaItem item) {
        long downloadId = MediaDownloader.download(this, item);
        refreshDownloadsList();

        if (downloadId != -1) {
            Snackbar.make(binding.getRoot(),
                            getString(R.string.download_started, item.getTitle()),
                            Snackbar.LENGTH_LONG)
                    .setAction(R.string.action_view_downloads, v ->
                            binding.bottomNavigation.setSelectedItemId(R.id.nav_downloads))
                    .show();
        }
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopDownloadsAutoRefresh();
        if (parserEngine != null) {
            parserEngine.stop();
        }
    }
}

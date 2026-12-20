package com.breadboard.adlp;

import android.app.DownloadManager;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.breadboard.adlp.databinding.ItemDownloadBinding;

import java.util.ArrayList;
import java.util.List;

public class DownloadsAdapter extends RecyclerView.Adapter<DownloadsAdapter.ViewHolder> {

    public enum FilterMode {
        ALL,
        IN_PROGRESS,
        COMPLETED,
        FAILED
    }

    public interface OnDownloadActionListener {
        void onOpenClick(DownloadInfo item);
        void onCancelOrDeleteClick(DownloadInfo item);
        void onRetryClick(DownloadInfo item);
    }

    private final List<DownloadInfo> allItems = new ArrayList<>();
    private final List<DownloadInfo> displayedItems = new ArrayList<>();
    private final OnDownloadActionListener listener;
    private FilterMode currentFilter = FilterMode.ALL;

    public DownloadsAdapter(OnDownloadActionListener listener) {
        this.listener = listener;
    }

    public void updateDownloads(List<DownloadInfo> newItems) {
        allItems.clear();
        if (newItems != null) {
            allItems.addAll(newItems);
        }
        applyFilter();
    }

    public void setFilterMode(FilterMode filterMode) {
        this.currentFilter = filterMode;
        applyFilter();
    }

    private void applyFilter() {
        displayedItems.clear();
        for (DownloadInfo item : allItems) {
            if (matchesFilter(item, currentFilter)) {
                displayedItems.add(item);
            }
        }
        notifyDataSetChanged();
    }

    private boolean matchesFilter(DownloadInfo item, FilterMode filterMode) {
        switch (filterMode) {
            case IN_PROGRESS:
                return item.isDownloading() || item.isPending() || item.isPaused();
            case COMPLETED:
                return item.isSuccessful();
            case FAILED:
                return item.isFailed();
            case ALL:
            default:
                return true;
        }
    }

    public int getInProgressCount() {
        int count = 0;
        for (DownloadInfo item : allItems) {
            if (item.isDownloading() || item.isPending() || item.isPaused()) {
                count++;
            }
        }
        return count;
    }

    public int getCompletedCount() {
        int count = 0;
        for (DownloadInfo item : allItems) {
            if (item.isSuccessful()) {
                count++;
            }
        }
        return count;
    }

    public int getTotalCount() {
        return allItems.size();
    }

    public int getDisplayedCount() {
        return displayedItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemDownloadBinding binding = ItemDownloadBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(displayedItems.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return displayedItems.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemDownloadBinding binding;

        public ViewHolder(ItemDownloadBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(DownloadInfo item, OnDownloadActionListener listener) {
            binding.textDownloadTitle.setText(item.getTitle());

            // Extract Host domain for clean subtitle
            String domain = item.getUri();
            if (domain != null) {
                try {
                    Uri uri = Uri.parse(domain);
                    if (uri.getHost() != null) {
                        domain = uri.getHost();
                    }
                } catch (Exception ignored) {}
            }
            binding.textDownloadUrl.setText(domain);

            // Format line: EXT • Progress Size (e.g. MP4 • 17.9 MB)
            String format = "FILE";
            if (item.getTitle() != null) {
                int lastDot = item.getTitle().lastIndexOf('.');
                if (lastDot > 0 && lastDot < item.getTitle().length() - 1) {
                    String sub = item.getTitle().substring(lastDot + 1).toUpperCase();
                    if (sub.length() <= 5) {
                        format = sub;
                    }
                }
            }
            binding.textDownloadProgressSize.setText(format + "  •  " + item.getFormattedProgress());

            // Icon by media type
            int iconRes;
            switch (item.getMediaType()) {
                case VIDEO:
                case STREAM:
                    iconRes = R.drawable.ic_play;
                    break;
                case AUDIO:
                    iconRes = R.drawable.ic_play;
                    break;
                case IMAGE:
                default:
                    iconRes = R.drawable.ic_download;
                    break;
            }
            binding.imgDownloadIcon.setImageResource(iconRes);

            // Status chip text
            String statusText;
            switch (item.getStatus()) {
                case DownloadManager.STATUS_RUNNING:
                    statusText = "Downloading";
                    break;
                case DownloadManager.STATUS_PENDING:
                    statusText = "Pending";
                    break;
                case DownloadManager.STATUS_PAUSED:
                    statusText = "Paused";
                    break;
                case DownloadManager.STATUS_SUCCESSFUL:
                    statusText = "Completed";
                    break;
                case DownloadManager.STATUS_FAILED:
                default:
                    statusText = "Failed";
                    break;
            }
            binding.chipDownloadStatus.setText(statusText);

            // Progress Indicator
            if (item.isDownloading() || item.isPending() || item.isPaused()) {
                binding.progressDownload.setVisibility(View.VISIBLE);
                if (item.getTotalBytes() > 0) {
                    binding.progressDownload.setIndeterminate(false);
                    binding.progressDownload.setProgress(item.getProgressPercentage());
                } else {
                    binding.progressDownload.setIndeterminate(true);
                }
            } else {
                binding.progressDownload.setVisibility(View.GONE);
            }

            // Buttons visibility
            if (item.isSuccessful()) {
                binding.btnOpenFile.setVisibility(View.VISIBLE);
                binding.btnRetryDownload.setVisibility(View.GONE);
                binding.btnCancelDeleteDownload.setText(R.string.btn_delete);
            } else if (item.isFailed()) {
                binding.btnOpenFile.setVisibility(View.GONE);
                binding.btnRetryDownload.setVisibility(View.VISIBLE);
                binding.btnCancelDeleteDownload.setText(R.string.btn_delete);
            } else {
                // In progress / pending / paused
                binding.btnOpenFile.setVisibility(View.GONE);
                binding.btnRetryDownload.setVisibility(View.GONE);
                binding.btnCancelDeleteDownload.setText(R.string.btn_cancel);
            }

            // Listeners
            binding.btnOpenFile.setOnClickListener(v -> {
                if (listener != null) listener.onOpenClick(item);
            });

            binding.btnRetryDownload.setOnClickListener(v -> {
                if (listener != null) listener.onRetryClick(item);
            });

            binding.btnCancelDeleteDownload.setOnClickListener(v -> {
                if (listener != null) listener.onCancelOrDeleteClick(item);
            });
        }
    }
}

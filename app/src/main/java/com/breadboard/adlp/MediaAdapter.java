package com.breadboard.adlp;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.breadboard.adlp.databinding.ItemMediaBinding;

import java.util.ArrayList;
import java.util.List;

public class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.ViewHolder> {

    public interface OnMediaClickListener {
        void onDownloadClick(MediaItem item);
    }

    private final List<MediaItem> allItems = new ArrayList<>();
    private final List<MediaItem> filteredItems = new ArrayList<>();
    private final OnMediaClickListener listener;
    private MediaItem.MediaType currentFilter = null;

    public MediaAdapter(OnMediaClickListener listener) {
        this.listener = listener;
    }

    public void addMediaItem(MediaItem item) {
        if (!allItems.contains(item)) {
            allItems.add(item);
            if (matchesFilter(item, currentFilter)) {
                filteredItems.add(item);
                notifyItemInserted(filteredItems.size() - 1);
            }
        }
    }

    public void updateMediaItem(MediaItem item) {
        int index = filteredItems.indexOf(item);
        if (index >= 0) {
            notifyItemChanged(index);
        }
    }

    public void clear() {
        int count = filteredItems.size();
        allItems.clear();
        filteredItems.clear();
        if (count > 0) {
            notifyItemRangeRemoved(0, count);
        }
    }

    public void setFilter(MediaItem.MediaType filter) {
        this.currentFilter = filter;
        filteredItems.clear();
        for (MediaItem item : allItems) {
            if (matchesFilter(item, filter)) {
                filteredItems.add(item);
            }
        }
        notifyDataSetChanged();
    }

    public List<MediaItem> getFilteredItems() {
        return new ArrayList<>(filteredItems);
    }

    public List<MediaItem> getAllItems() {
        return new ArrayList<>(allItems);
    }

    public int getTotalCount() {
        return allItems.size();
    }

    public int getFilteredCount() {
        return filteredItems.size();
    }

    private boolean matchesFilter(MediaItem item, MediaItem.MediaType filter) {
        if (filter == null) return true;
        if (filter == MediaItem.MediaType.VIDEO && item.getType() == MediaItem.MediaType.STREAM) return true;
        return item.getType() == filter;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMediaBinding binding = ItemMediaBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(filteredItems.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return filteredItems.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemMediaBinding binding;

        public ViewHolder(ItemMediaBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(MediaItem item, OnMediaClickListener listener) {
            binding.textTitle.setText(item.getTitle());

            // Format line: EXT • Size (e.g., WEBP • 2.0 KB)
            String ext = item.getType() != null ? item.getType().name() : "FILE";
            if (item.getUrl() != null) {
                int lastDot = item.getUrl().lastIndexOf('.');
                if (lastDot > 0 && lastDot < item.getUrl().length() - 1) {
                    String sub = item.getUrl().substring(lastDot + 1).toUpperCase();
                    if (sub.contains("?")) {
                        sub = sub.substring(0, sub.indexOf('?'));
                    }
                    if (sub.length() <= 5 && !sub.contains("/")) {
                        ext = sub;
                    }
                }
            }
            String formattedSize = item.getFormattedSize();
            if (formattedSize == null || formattedSize.isEmpty()) {
                formattedSize = "Unknown size";
            }
            binding.textUrl.setText(ext + "  •  " + formattedSize);

            int iconRes;
            switch (item.getType()) {
                case VIDEO:
                case STREAM:
                    iconRes = R.drawable.ic_play;
                    break;
                case AUDIO:
                    iconRes = R.drawable.ic_play;
                    break;
                case IMAGE:
                default:
                    iconRes = R.drawable.ic_globe;
                    break;
            }
            binding.imgTypeIcon.setImageResource(iconRes);

            binding.btnDownload.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDownloadClick(item);
                }
            });
        }
    }
}

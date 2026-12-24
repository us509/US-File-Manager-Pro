package com.usman.usfilemanagerpro;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FileAdapter extends RecyclerView.Adapter<FileAdapter.FileViewHolder> {

    public interface OnFileClickListener {
        void onItemClick(FileItem item);
        void onItemLongClick(FileItem item);
    }

    private final Context context;
    private final OnFileClickListener listener;
    private List<FileItem> items = new ArrayList<>();
    private final Set<String> selectedPaths = new HashSet<>();

    public FileAdapter(Context context, OnFileClickListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setItems(List<FileItem> newItems) {
        this.items = newItems;
        notifyDataSetChanged();
    }

    public void toggleSelection(File file) {
        String path = file.getAbsolutePath();
        if (selectedPaths.contains(path)) {
            selectedPaths.remove(path);
        } else {
            selectedPaths.add(path);
        }
        notifyDataSetChanged();
    }

    public void clearSelection() {
        selectedPaths.clear();
        notifyDataSetChanged();
    }

    public boolean isSelectionMode() {
        return !selectedPaths.isEmpty();
    }

    public int getSelectedCount() {
        return selectedPaths.size();
    }

    public List<File> getSelectedFiles() {
        List<File> list = new ArrayList<>();
        for (String path : selectedPaths) {
            File f = new File(path);
            if (f.exists()) list.add(f);
        }
        return list;
    }

    @NonNull
    @Override
    public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_file_card, parent, false);
        return new FileViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
        FileItem item = items.get(position);
        boolean isSelected = selectedPaths.contains(item.file.getAbsolutePath());

        holder.tvFileName.setText(item.name);
        holder.tvIconBadge.setText(FileUtils.getCategoryBadgeText(item));

        GradientDrawable badgeBg = (GradientDrawable) holder.tvIconBadge.getBackground().mutate();
        badgeBg.setColor(ContextCompat.getColor(context, FileUtils.getCategoryColorRes(item)));

        String sizeOrCount = item.isDirectory
                ? item.childCount + (item.childCount == 1 ? " item" : " items")
                : FileUtils.formatSize(item.size);
        String dateText = FileUtils.formatDate(item.lastModified);
        holder.tvFileMeta.setText(sizeOrCount + " • " + dateText);

        holder.cardRoot.setBackgroundResource(isSelected ? R.drawable.bg_card_selected : R.drawable.bg_card);
        holder.tvSelectionMark.setVisibility(isSelected ? View.VISIBLE : View.GONE);

        // Single-swipe TalkBack & Jieshuo smart description
        String spoken = item.name + ", "
                + FileUtils.getSpokenType(item) + ", "
                + sizeOrCount + ", "
                + dateText
                + (isSelected ? ", Selected" : "");
        holder.cardRoot.setContentDescription(spoken);

        holder.cardRoot.setOnClickListener(v -> listener.onItemClick(item));
        holder.cardRoot.setOnLongClickListener(v -> {
            listener.onItemLongClick(item);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class FileViewHolder extends RecyclerView.ViewHolder {
        final LinearLayout cardRoot;
        final TextView tvIconBadge;
        final TextView tvFileName;
        final TextView tvFileMeta;
        final TextView tvSelectionMark;

        FileViewHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.cardRoot);
            tvIconBadge = itemView.findViewById(R.id.tvIconBadge);
            tvFileName = itemView.findViewById(R.id.tvFileName);
            tvFileMeta = itemView.findViewById(R.id.tvFileMeta);
            tvSelectionMark = itemView.findViewById(R.id.tvSelectionMark);
        }
    }
}

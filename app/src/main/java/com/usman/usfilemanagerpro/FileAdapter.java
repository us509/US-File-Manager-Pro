package com.usman.usfilemanagerpro;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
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
    private boolean forceSelectionMode = false;

    public FileAdapter(Context context, OnFileClickListener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void setItems(List<FileItem> newItems) {
        this.items = (newItems == null) ? new ArrayList<>() : newItems;
        // Strictly keep selections scoped ONLY to the currently loaded folder/category items
        Set<String> validPaths = new HashSet<>();
        for (FileItem fi : this.items) {
            validPaths.add(fi.file.getAbsolutePath());
        }
        selectedPaths.retainAll(validPaths);
        notifyDataSetChanged();
    }

    public List<FileItem> getItems() {
        return items;
    }

    public void setForceSelectionMode(boolean force) {
        this.forceSelectionMode = force;
        if (!force) selectedPaths.clear();
        notifyDataSetChanged();
    }

    public void toggleSelection(FileItem item) {
        String key = item.file.getAbsolutePath();
        if (selectedPaths.contains(key)) {
            selectedPaths.remove(key);
        } else {
            selectedPaths.add(key);
        }
        notifyDataSetChanged();
    }

    public void selectAllInCurrentView(boolean select) {
        selectedPaths.clear();
        if (select) {
            for (FileItem item : items) {
                selectedPaths.add(item.file.getAbsolutePath());
            }
        }
        notifyDataSetChanged();
    }


    public void setSelectedPaths(Set<String> paths) {
        selectedPaths.clear();
        if (paths != null) {
            selectedPaths.addAll(paths);
        }
        forceSelectionMode = !selectedPaths.isEmpty();
        notifyDataSetChanged();
    }

    public void clearSelection() {
        forceSelectionMode = false;
        selectedPaths.clear();
        notifyDataSetChanged();
    }

    public boolean isSelectionMode() {
        return forceSelectionMode || !selectedPaths.isEmpty();
    }

    public boolean isAllSelected() {
        return !items.isEmpty() && selectedPaths.size() == items.size();
    }

    public int getSelectedCount() {
        int count = 0;
        for (FileItem item : items) {
            if (selectedPaths.contains(item.file.getAbsolutePath())) count++;
        }
        return count;
    }

    public List<FileItem> getSelectedItems() {
        List<FileItem> list = new ArrayList<>();
        for (FileItem item : items) {
            if (selectedPaths.contains(item.file.getAbsolutePath())) {
                list.add(item);
            }
        }
        return list;
    }

    public List<File> getSelectedFiles() {
        List<File> list = new ArrayList<>();
        for (FileItem item : getSelectedItems()) {
            if (item.file.exists()) list.add(item.file);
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
        boolean inSelection = isSelectionMode();
        boolean isSelected = selectedPaths.contains(item.file.getAbsolutePath());

        holder.tvFileName.setText(item.name);
        holder.tvIconBadge.setText(FileUtils.getCategoryBadgeText(item));

        GradientDrawable badgeBg = (GradientDrawable) holder.tvIconBadge.getBackground().mutate();
        badgeBg.setColor(ContextCompat.getColor(context, FileUtils.getCategoryColorRes(item)));

        String metaLine;
        if (item.extraSubtitle != null) {
            metaLine = item.extraSubtitle;
        } else {
            String sizeOrCount = item.isDirectory
                    ? item.childCount + (item.childCount == 1 ? " item" : " items")
                    : FileUtils.formatSize(item.size);
            metaLine = sizeOrCount + " • " + FileUtils.formatDate(item.lastModified);
        }
        boolean isLocked = (item.trashId == null || "FAV".equals(item.trashId) || item.trashId.startsWith("DUP_")) && LockManager.isDirectlyLocked(context, item.file);
        String displayMeta = isLocked ? (metaLine + " • LOCKED") : metaLine;
        holder.tvFileMeta.setText(displayMeta);

        holder.cbItemSelect.setVisibility(inSelection ? View.VISIBLE : View.GONE);
        holder.cbItemSelect.setChecked(isSelected);
        holder.cardRoot.setBackgroundResource(isSelected ? R.drawable.bg_card_selected : R.drawable.bg_card);

        String spoken = item.name + ", "
                + FileUtils.getSpokenType(item) + ", "
                + metaLine.replace("•", ",")
                + (isLocked ? ", Locked" : "")
                + (inSelection ? (isSelected ? ", Checked" : ", Not checked") : "");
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
        final CheckBox cbItemSelect;
        final TextView tvIconBadge;
        final TextView tvFileName;
        final TextView tvFileMeta;

        FileViewHolder(@NonNull View itemView) {
            super(itemView);
            cardRoot = itemView.findViewById(R.id.cardRoot);
            cbItemSelect = itemView.findViewById(R.id.cbItemSelect);
            tvIconBadge = itemView.findViewById(R.id.tvIconBadge);
            tvFileName = itemView.findViewById(R.id.tvFileName);
            tvFileMeta = itemView.findViewById(R.id.tvFileMeta);
        }
    }
}

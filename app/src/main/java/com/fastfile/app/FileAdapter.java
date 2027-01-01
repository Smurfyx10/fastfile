package com.fastfile.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** List adapter for folders and files. */
public final class FileAdapter extends BaseAdapter {

    private final Context context;
    private final LayoutInflater inflater;
    private final ArrayList<FileItem> items = new ArrayList<>();
    private final HashSet<String> selected = new HashSet<>();
    private boolean selectionMode;

    public FileAdapter(Context context) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public FileItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).path.hashCode();
    }

    public void setItems(List<FileItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public void setSelection(HashSet<String> paths, boolean mode) {
        selected.clear();
        selected.addAll(paths);
        selectionMode = mode;
        notifyDataSetChanged();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_file, parent, false);
            Fonts.apply(convertView);
            holder = new ViewHolder();
            holder.icon = (ImageView) convertView.findViewById(R.id.itemIcon);
            holder.name = (TextView) convertView.findViewById(R.id.itemName);
            holder.meta = (TextView) convertView.findViewById(R.id.itemMeta);
            holder.check = (ImageView) convertView.findViewById(R.id.itemCheck);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        FileItem item = items.get(position);
        holder.name.setText(item.name);
        holder.meta.setText(metaFor(item));
        holder.icon.setImageResource(FileUtils.iconFor(item));
        holder.icon.setContentDescription(context.getString(
                item.directory ? R.string.cd_folder : R.string.cd_file));

        boolean isSelected = selectionMode && selected.contains(item.path);
        convertView.setActivated(isSelected);
        holder.check.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        holder.check.setImageResource(isSelected ? R.drawable.ic_check_circle : R.drawable.ic_circle);
        holder.check.setContentDescription(context.getString(
                isSelected ? R.string.cd_selected : R.string.cd_not_selected));
        return convertView;
    }

    private static String metaFor(FileItem item) {
        StringBuilder builder = new StringBuilder();
        if (item.directory) {
            builder.append("Folder");
        } else {
            builder.append(FileUtils.formatSize(item.size));
        }
        if (item.dateText != null && item.dateText.length() > 0) {
            builder.append("  \u2022  ").append(item.dateText);
        }
        return builder.toString();
    }

    private static final class ViewHolder {
        ImageView icon;
        TextView name;
        TextView meta;
        ImageView check;
    }
}

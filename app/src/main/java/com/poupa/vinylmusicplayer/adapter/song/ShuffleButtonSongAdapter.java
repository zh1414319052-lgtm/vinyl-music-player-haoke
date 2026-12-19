package com.poupa.vinylmusicplayer.adapter.song;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.afollestad.materialdialogs.MaterialDialog;
import com.kabouzeid.appthemehelper.ThemeStore;
import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.databinding.ItemGridBinding;
import com.poupa.vinylmusicplayer.databinding.ItemListBinding;
import com.poupa.vinylmusicplayer.databinding.ItemListSingleRowBinding;
import com.poupa.vinylmusicplayer.helper.MusicPlayerRemote;
import com.poupa.vinylmusicplayer.interfaces.PaletteColorHolder;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.sort.SongSortOrder;
import com.poupa.vinylmusicplayer.sort.SortOrder;
import com.poupa.vinylmusicplayer.ui.activities.base.AbsThemeActivity;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;

import java.util.List;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class ShuffleButtonSongAdapter extends AbsOffsetSongAdapter {
    @Nullable
    private Runnable onSortChangedListener;

    public ShuffleButtonSongAdapter(@NonNull final AbsThemeActivity activity, List<? extends Song> dataSet, @LayoutRes int itemLayoutRes, boolean usePalette, @Nullable PaletteColorHolder palette) {
        super(activity, dataSet, itemLayoutRes, usePalette, palette);
    }

    public void setOnSortChangedListener(@Nullable Runnable listener) {
        this.onSortChangedListener = listener;
    }

    @NonNull
    @Override
    public SongAdapter.ViewHolder onCreateViewHolder(@NonNull final ViewGroup parent, final int viewType) {
        if (viewType == OFFSET_ITEM) {
            final View headerView = LayoutInflater.from(activity).inflate(R.layout.item_songs_action_header, parent, false);
            return new HeaderViewHolder(headerView);
        }
        return super.onCreateViewHolder(parent, viewType);
    }

    @NonNull
    @Override
    protected SongAdapter.ViewHolder createViewHolder(@NonNull ItemListSingleRowBinding binding) {
        return new ShuffleButtonSongAdapter.ViewHolder(binding);
    }

    @NonNull
    @Override
    protected SongAdapter.ViewHolder createViewHolder(@NonNull ItemListBinding binding) {
        return new ShuffleButtonSongAdapter.ViewHolder(binding);
    }

    @NonNull
    @Override
    protected SongAdapter.ViewHolder createViewHolder(@NonNull ItemGridBinding binding) {
        return new ShuffleButtonSongAdapter.ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull final SongAdapter.ViewHolder holder, int position) {
        if (holder instanceof HeaderViewHolder headerHolder) {
            final TextView sortSummary = headerHolder.sortSummary;
            if (sortSummary != null) {
                final SortOrder<Song> order = SongSortOrder.fromPreference(PreferenceUtil.getInstance().getSongSortOrder());
                final String orderLabel = activity.getString(order.menuTextId);
                sortSummary.setText(activity.getString(R.string.songs_count_and_sort, dataSet.size(), orderLabel));
                sortSummary.setOnClickListener(v -> showSortDialog());
            }
            if (headerHolder.shufflePill != null) {
                headerHolder.shufflePill.setOnClickListener(v -> MusicPlayerRemote.openAndShuffleQueue(dataSet, true));
            }
            return;
        }
        if (holder.getItemViewType() == OFFSET_ITEM) {
            int accentColor = ThemeStore.accentColor(activity);
            if (holder.title != null) {
                holder.title.setText(activity.getResources().getString(R.string.action_shuffle_all).toUpperCase());
                holder.title.setTextColor(accentColor);
                holder.title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
            if (holder.text != null) {
                holder.text.setVisibility(View.GONE);
            }
            if (holder.menu != null) {
                holder.menu.setVisibility(View.GONE);
            }
            if (holder.image != null) {
                final int padding = activity.getResources().getDimensionPixelSize(R.dimen.default_item_margin) / 2;
                holder.image.setPadding(padding, padding, padding, padding);
                holder.image.setColorFilter(accentColor);
                holder.image.setImageResource(R.drawable.ic_shuffle_white_24dp);
            }
            if (holder.separator != null) {
                holder.separator.setVisibility(View.VISIBLE);
            }
            if (holder.shortSeparator != null) {
                holder.shortSeparator.setVisibility(View.GONE);
            }
        } else {
            super.onBindViewHolder(holder, position - 1);
        }
    }

    private void showSortDialog() {
        final String current = PreferenceUtil.getInstance().getSongSortOrder();
        final List<SortOrder<Song>> orders = SongSortOrder.getSupportedOrders();
        final CharSequence[] labels = new CharSequence[orders.size()];
        int selected = 0;
        for (int i = 0; i < orders.size(); i++) {
            labels[i] = activity.getString(orders.get(i).menuTextId);
            if (orders.get(i).preferenceValue.equals(current)) {
                selected = i;
            }
        }
        new MaterialDialog.Builder(activity)
                .title(R.string.action_sort_order)
                .items(labels)
                .itemsCallbackSingleChoice(selected, (dialog, itemView, which, text) -> {
                    PreferenceUtil.getInstance().setSongSortOrder(orders.get(which).preferenceValue);
                    if (onSortChangedListener != null) {
                        onSortChangedListener.run();
                    }
                    return true;
                })
                .show();
    }

    private class HeaderViewHolder extends SongAdapter.ViewHolder {
        @Nullable
        final View shufflePill;
        @Nullable
        final TextView sortSummary;

        HeaderViewHolder(@NonNull View headerView) {
            super(headerView);
            this.shufflePill = headerView.findViewById(R.id.shuffle_pill_button);
            this.sortSummary = headerView.findViewById(R.id.songs_sort_summary);
        }
    }

    public class ViewHolder extends AbsOffsetSongAdapter.ViewHolder {
        public ViewHolder(@NonNull ItemListSingleRowBinding binding) {
            super(binding);
        }

        public ViewHolder(@NonNull ItemListBinding binding) {
            super(binding);
        }

        public ViewHolder(@NonNull ItemGridBinding binding) {
            super(binding);
        }

        @Override
        public void onClick(View v) {
            if (getItemViewType() == OFFSET_ITEM) {
                MusicPlayerRemote.openAndShuffleQueue(dataSet, true);
                return;
            }
            super.onClick(v);
        }
    }
}

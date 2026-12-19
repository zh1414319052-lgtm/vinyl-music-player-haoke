package com.poupa.vinylmusicplayer.ui.fragments.mainactivity.library.pager;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.loader.app.LoaderManager;
import androidx.loader.content.Loader;
import androidx.recyclerview.widget.GridLayoutManager;

import com.poupa.vinylmusicplayer.R;
import com.poupa.vinylmusicplayer.adapter.song.ShuffleButtonSongAdapter;
import com.poupa.vinylmusicplayer.adapter.song.SongAdapter;
import com.poupa.vinylmusicplayer.interfaces.LoaderIds;
import com.poupa.vinylmusicplayer.loader.SongLoader;
import com.poupa.vinylmusicplayer.misc.WrappedAsyncTaskLoader;
import com.poupa.vinylmusicplayer.model.Song;
import com.poupa.vinylmusicplayer.util.PreferenceUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Karim Abou Zeid (kabouzeid)
 */
public class SongsFragment extends AbsLibraryPagerRecyclerViewCustomGridSizeFragment<SongAdapter, GridLayoutManager> implements LoaderManager.LoaderCallbacks<ArrayList<Song>> {

    private static final int LOADER_ID = LoaderIds.SONGS_FRAGMENT;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getLoaderManager().initLoader(LOADER_ID, null, this);
    }

    @NonNull
    @Override
    protected GridLayoutManager createLayoutManager() {
        return new GridLayoutManager(getActivity(), getGridSize());
    }

    @NonNull
    @Override
    protected SongAdapter createAdapter() {
        int itemLayoutRes = getItemLayoutRes();
        notifyLayoutResChanged(itemLayoutRes);
        boolean usePalette = loadUsePalette();
        List<? extends Song> dataSet = getAdapter() == null ? new ArrayList<>() : getAdapter().getDataSet();

        if (getGridSize() <= getMaxGridSizeForList()) {
            final ShuffleButtonSongAdapter shuffleAdapter = new ShuffleButtonSongAdapter(
                    getLibraryFragment().getMainActivity(),
                    dataSet,
                    itemLayoutRes,
                    usePalette,
                    getLibraryFragment().getMainActivity());
            shuffleAdapter.setOnSortChangedListener(this::reload);
            return shuffleAdapter;
        }
        return new SongAdapter(
                getLibraryFragment().getMainActivity(),
                dataSet,
                itemLayoutRes,
                usePalette,
                getLibraryFragment().getMainActivity());
    }

    @Override
    protected int getEmptyMessage() {
        return R.string.no_songs;
    }

    @Override
    public void onPlayingMetaChanged() {
        super.onPlayingMetaChanged();

        // give the adapter a chance to update the decoration
        getAdapter().notifyDataSetChanged();
    }

    @Override
    public void onPlayStateChanged() {
        super.onPlayStateChanged();

        // give the adapter a chance to update the decoration
        getAdapter().notifyDataSetChanged();
    }

    @Override
    protected String loadSortOrder() {
        return PreferenceUtil.getInstance().getSongSortOrder();
    }

    @Override
    protected void saveSortOrder(String sortOrder) {
        PreferenceUtil.getInstance().setSongSortOrder(sortOrder);
    }

    @Override
    protected int loadGridSize() {
        return PreferenceUtil.getInstance().getSongGridSize(getActivity());
    }

    @Override
    protected void saveGridSize(int gridSize) {
        PreferenceUtil.getInstance().setSongGridSize(gridSize);
    }

    @Override
    protected int loadGridSizeLand() {
        return PreferenceUtil.getInstance().getSongGridSizeLand(getActivity());
    }

    @Override
    protected void saveGridSizeLand(int gridSize) {
        PreferenceUtil.getInstance().setSongGridSizeLand(gridSize);
    }

    @Override
    public void saveShowFooter(boolean showFooter) {
        // TODO
    }

    @Override
    public boolean loadShowFooter() {
        return true; // TODO
    }

    @Override
    public void setShowFooter(boolean showFooter) {
        // TODO
    }

    @Override
    public void saveUsePalette(boolean usePalette) {
        PreferenceUtil.getInstance().setSongColoredFooters(usePalette);
    }

    @Override
    public boolean loadUsePalette() {
        return PreferenceUtil.getInstance().songColoredFooters();
    }

    @Override
    public void setUsePalette(boolean usePalette) {
        getAdapter().usePalette(usePalette);
    }

    @Override
    protected void setGridSize(int gridSize) {
        getLayoutManager().setSpanCount(gridSize);
        getAdapter().notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Loader<ArrayList<Song>> onCreateLoader(int id, Bundle args) {
        return new AsyncSongLoader(getActivity());
    }

    @Override
    public void onLoadFinished(@NonNull Loader<ArrayList<Song>> loader, ArrayList<Song> data) {
        getAdapter().swapDataSet(data);
        updatePinyinIndexBar(data);
    }

    @Override
    public void onLoaderReset(@NonNull Loader<ArrayList<Song>> loader) {
        getAdapter().swapDataSet(new ArrayList<>());
        updatePinyinIndexBar(new ArrayList<>());
    }

    private void updatePinyinIndexBar(@NonNull List<Song> songs) {
        if (!(pinyinIndexBar instanceof com.poupa.vinylmusicplayer.views.PinyinIndexBar bar)) {
            return;
        }
        final boolean showBar = (getGridSize() <= getMaxGridSizeForList()) && !songs.isEmpty();
        bar.setVisibility(showBar ? android.view.View.VISIBLE : android.view.View.GONE);
        if (!showBar) {
            return;
        }
        final com.poupa.vinylmusicplayer.sort.SortOrder<Song> order =
                com.poupa.vinylmusicplayer.sort.SongSortOrder.fromPreference(loadSortOrder());
        final java.util.LinkedHashSet<String> sectionSet = new java.util.LinkedHashSet<>();
        for (Song s : songs) {
            final String letter = order.sectionNameBuilder.apply(s);
            if (letter != null && !letter.isEmpty()) {
                sectionSet.add(letter.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
            }
        }
        final ArrayList<String> list = new ArrayList<>(sectionSet);
        if (!list.isEmpty()) {
            bar.setSections(list);
            final String initial = list.get(0);
            bar.setActiveSection(initial);
        }
        bar.setOnSectionSelectedListener(new com.poupa.vinylmusicplayer.views.PinyinIndexBar.OnSectionSelectedListener() {
            @Override
            public void onSectionSelected(@NonNull String section, float touchY) {
                if (pinyinIndexBubble != null) {
                    pinyinIndexBubble.setText(section);
                    pinyinIndexBubble.setVisibility(android.view.View.VISIBLE);
                }
                final List<? extends Song> ds = getAdapter().getDataSet();
                final int offset = (getAdapter() instanceof com.poupa.vinylmusicplayer.adapter.song.AbsOffsetSongAdapter) ? 1 : 0;
                for (int i = 0; i < ds.size(); i++) {
                    final String sec = order.sectionNameBuilder.apply(ds.get(i));
                    if (sec != null && !sec.isEmpty()
                            && sec.substring(0, 1).equalsIgnoreCase(section)) {
                        getLayoutManager().scrollToPositionWithOffset(i + offset, 0);
                        break;
                    }
                }
            }

            @Override
            public void onSectionTouchReleased() {
                if (pinyinIndexBubble != null) {
                    pinyinIndexBubble.setVisibility(android.view.View.GONE);
                }
            }
        });
        getRecyclerView().clearOnScrollListeners();
        getRecyclerView().addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull androidx.recyclerview.widget.RecyclerView rv, int dx, int dy) {
                final int firstPos = getLayoutManager().findFirstVisibleItemPosition();
                final int offset = (getAdapter() instanceof com.poupa.vinylmusicplayer.adapter.song.AbsOffsetSongAdapter) ? 1 : 0;
                final int dataIdx = Math.max(0, firstPos - offset);
                final List<? extends Song> ds = getAdapter().getDataSet();
                if (dataIdx < ds.size()) {
                    final String sec = order.sectionNameBuilder.apply(ds.get(dataIdx));
                    if (sec != null && !sec.isEmpty()) {
                        bar.setActiveSection(sec.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
                    }
                }
            }
        });
    }

    private static class AsyncSongLoader extends WrappedAsyncTaskLoader<ArrayList<Song>> {
        public AsyncSongLoader(Context context) {
            super(context);
        }

        @Override
        public ArrayList<Song> loadInBackground() {
            return SongLoader.getAllSongs();
        }
    }

    @Override
    public void reload() {
        try {
            LoaderManager.getInstance(this).restartLoader(LOADER_ID, null, this);
        } catch (IllegalStateException ignored) {}
    }
}

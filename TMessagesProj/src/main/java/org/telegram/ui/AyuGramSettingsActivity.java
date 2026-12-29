package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.GhostMode;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

/** AyuGram-compatible privacy and local-history controls backed by kgram's native policy. */
public class AyuGramSettingsActivity extends BaseFragment {

    private static final int VIEW_HEADER = 0;
    private static final int VIEW_CHECK = 1;
    private static final int VIEW_INFO = 2;

    private final ArrayList<Item> items = new ArrayList<>();
    private RecyclerListView listView;
    private ListAdapter adapter;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.AyuGramSettings));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frame = new FrameLayout(context);
        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setAdapter(adapter = new ListAdapter());
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= items.size() || items.get(position).viewType != VIEW_CHECK) {
                return;
            }
            Item item = items.get(position);
            GhostMode.set(item.key, !GhostMode.get(item.key));
            ((TextCheckCell) view).setChecked(GhostMode.get(item.key));
        });
        frame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        fragmentView = frame;
        buildItems();
        return fragmentView;
    }

    private void buildItems() {
        items.clear();
        items.add(new Item(VIEW_HEADER, null, R.string.AyuGramPrivacyHeader));
        items.add(new Item(VIEW_CHECK, "no_read", R.string.AyuGramNoRead));
        items.add(new Item(VIEW_CHECK, "no_typing", R.string.AyuGramNoTyping));
        items.add(new Item(VIEW_CHECK, "no_online", R.string.AyuGramNoOnline));
        items.add(new Item(VIEW_INFO, null, R.string.AyuGramPrivacyInfo));
        items.add(new Item(VIEW_HEADER, null, R.string.AyuGramLocalHeader));
        items.add(new Item(VIEW_CHECK, "keep_deleted", R.string.AyuGramKeepDeleted));
        items.add(new Item(VIEW_INFO, null, R.string.AyuGramLocalInfo));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private static class Item {
        final int viewType;
        final String key;
        final int title;

        Item(int viewType, String key, int title) {
            this.viewType = viewType;
            this.key = key;
            this.title = title;
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            if (viewType == VIEW_HEADER) {
                view = new HeaderCell(getContext());
            } else if (viewType == VIEW_CHECK) {
                view = new TextCheckCell(getContext());
            } else {
                view = new TextInfoPrivacyCell(getContext());
            }
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Item item = items.get(position);
            if (item.viewType == VIEW_HEADER) {
                ((HeaderCell) holder.itemView).setText(LocaleController.getString(item.title));
            } else if (item.viewType == VIEW_CHECK) {
                boolean divider = position + 1 < items.size() && items.get(position + 1).viewType == VIEW_CHECK;
                ((TextCheckCell) holder.itemView).setTextAndCheck(LocaleController.getString(item.title), GhostMode.get(item.key), divider);
            } else {
                ((TextInfoPrivacyCell) holder.itemView).setText(LocaleController.getString(item.title));
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).viewType;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() == VIEW_CHECK;
        }
    }
}

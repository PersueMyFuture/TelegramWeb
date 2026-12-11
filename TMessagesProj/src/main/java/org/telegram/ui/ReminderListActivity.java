package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageReminder;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class ReminderListActivity extends BaseFragment {

    private RecyclerListView listView;
    private ListAdapter adapter;
    private final ArrayList<JSONObject> items = new ArrayList<>();
    private final SimpleDateFormat format = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);

        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("定时提醒");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter());
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView.setOnItemClickListener((view, position) -> {
            if (adapter.isRow(position)) {
                openChat(adapter.getItem(position));
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (!adapter.isRow(position)) {
                return false;
            }
            final JSONObject object = adapter.getItem(position);
            AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
            builder.setTitle("取消定时提醒");
            builder.setMessage("删除这条定时提醒？");
            builder.setPositiveButton("删除", (dialog, which) -> {
                MessageReminder.cancel(ApplicationLoader.applicationContext, object.optLong("d"), object.optInt("m"));
                loadItems();
            });
            builder.setNegativeButton("取消", null);
            showDialog(builder.create());
            return true;
        });

        loadItems();
        return fragmentView;
    }

    private void openChat(JSONObject object) {
        try {
            android.content.Intent intent = new android.content.Intent(ApplicationLoader.applicationContext, org.telegram.ui.LaunchActivity.class);
            intent.setAction("com.tmessages.openchat" + Math.random() + Integer.MAX_VALUE);
            intent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
            long dialogId = object.optLong("d");
            if (dialogId > 0) {
                intent.putExtra("userId", dialogId);
            } else {
                intent.putExtra("chatId", -dialogId);
            }
            intent.putExtra("message_id", object.optInt("m"));
            intent.putExtra("currentAccount", object.optInt("a"));
            getParentActivity().startActivity(intent);
        } catch (Exception ignore) {
        }
    }

    private void loadItems() {
        items.clear();
        final JSONArray list = MessageReminder.getList();
        for (int i = 0; i < list.length(); i++) {
            JSONObject object = list.optJSONObject(i);
            if (object != null) {
                items.add(object);
            }
        }
        items.sort((a, b) -> Long.compare(a.optLong("t"), b.optLong("t")));
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter != null) {
            loadItems();
        }
    }

    private class ListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int VIEW_TYPE_HEADER = 0;
        private static final int VIEW_TYPE_ROW = 1;
        private static final int VIEW_TYPE_INFO = 2;

        boolean isRow(int position) {
            return position >= 1 && position <= items.size();
        }

        JSONObject getItem(int position) {
            return items.get(position - 1);
        }

        @Override
        public int getItemCount() {
            return items.isEmpty() ? 2 : items.size() + 2;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == 0) {
                return VIEW_TYPE_HEADER;
            }
            if (items.isEmpty() || position == items.size() + 1) {
                return VIEW_TYPE_INFO;
            }
            return VIEW_TYPE_ROW;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case VIEW_TYPE_HEADER:
                    view = new HeaderCell(parent.getContext());
                    break;
                case VIEW_TYPE_INFO:
                    view = new TextInfoPrivacyCell(parent.getContext());
                    break;
                default:
                    view = new TextSettingsCell(parent.getContext());
                    break;
            }
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case VIEW_TYPE_HEADER: {
                    HeaderCell cell = (HeaderCell) holder.itemView;
                    cell.setText("已设置的提醒 (" + items.size() + ")");
                    break;
                }
                case VIEW_TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    cell.setText(items.isEmpty()
                            ? "还没有定时提醒。在聊天里长按消息，选择「定时提醒」即可添加。"
                            : "点击提醒可跳转到对应消息，长按可删除。");
                    break;
                }
                case VIEW_TYPE_ROW: {
                    JSONObject object = getItem(position);
                    TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                    String text = object.optString("x");
                    if (text == null || text.isEmpty()) {
                        text = "这条消息";
                    }
                    cell.setTextAndValue(text, format.format(new Date(object.optLong("t"))), position < items.size());
                    break;
                }
            }
        }
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }
}

/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui;

import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.DownloadController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.ProxyRotationController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.utils.proxy.ProxySettings;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SlideChooseView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProxyListActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private final static boolean IS_PROXY_ROTATION_AVAILABLE = true;
    private static final int MENU_DELETE = 0;
    private static final int MENU_SHARE = 1;

    private ListAdapter listAdapter;
    private RecyclerListView listView;
    @SuppressWarnings("FieldCanBeLocal")
    private LinearLayoutManager layoutManager;

    private int currentConnectionState;

    private boolean useProxySettings;

    private int rowCount;
    @Keep
    private int useProxyRow;
    private int useProxyShadowRow;
    private int connectionsHeaderRow;
    private int proxyStartRow;
    private int proxyEndRow;
    @Keep
    private int proxyAddRow;
    private int proxyShadowRow;
    private int rotationRow;
    private int rotationTimeoutRow;
    private int rotationTimeoutInfoRow;
    private int deleteAllRow;
    private int ipv6Row;
    private int groupModeRow;
    private int importClipboardRow;
    private boolean preferIpV6;

    private int groupMode = -1; // -1 = no grouping, 0 = last connected, 1 = availability, 2 = import time
    private final LinkedHashMap<String, ArrayList<SharedConfig.ProxyInfo>> proxyGroups = new LinkedHashMap<>();
    private final ArrayList<Object> proxyItems = new ArrayList<>();
    private final HashSet<String> collapsedGroups = new HashSet<>();

    private ItemTouchHelper itemTouchHelper;
    private ActionBarMenuItem shareMenuItem;
    private ActionBarMenuItem deleteMenuItem;

    private List<SharedConfig.ProxyInfo> selectedItems = new ArrayList<>();
    private List<SharedConfig.ProxyInfo> proxyList = new ArrayList<>();
    private boolean wasCheckedAllList;
    private GestureDetector headerGestureDetector;
    private int headerGestureAttachTries;

    public class TextDetailProxyCell extends FrameLayout implements Theme.Colorable {

        @Override
        public void updateColors() {
            try {
                if (valueTextView != null && valueTextView.getTag() instanceof Integer) {
                    final int newColor = Theme.getColor((Integer) valueTextView.getTag());
                    if (newColor == color) {
                        return;
                    }
                    color = newColor;
                    valueTextView.setTextColor(color);
                    if (checkDrawable != null) {
                        checkDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }

        private TextView textView;
        private TextView valueTextView;
        private ImageView checkImageView;
        private SharedConfig.ProxyInfo currentInfo;
        private Drawable checkDrawable;

        private CheckBox2 checkBox;
        private boolean isSelected;
        private boolean isSelectionEnabled;

        private int color;
        private TextView timeView;

        public TextDetailProxyCell(Context context) {
            super(context);

            textView = new TextView(context);
            ThemeBind.textColor(textView, Theme.key_windowBackgroundWhiteBlackText);
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            textView.setLines(1);
            textView.setMaxLines(1);
            textView.setSingleLine(true);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            textView.setGravity((LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            addView(textView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, (LocaleController.isRTL ? 56 : 21), 10, (LocaleController.isRTL ? 21 : 56), 0));

            valueTextView = new TextView(context);
            valueTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            valueTextView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            valueTextView.setLines(1);
            valueTextView.setMaxLines(1);
            valueTextView.setSingleLine(true);
            valueTextView.setCompoundDrawablePadding(AndroidUtilities.dp(6));
            valueTextView.setEllipsize(TextUtils.TruncateAt.END);
            valueTextView.setPadding(0, 0, 0, 0);
            addView(valueTextView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, (LocaleController.isRTL ? 56 : 21), 35, (LocaleController.isRTL ? 21 : 56), 0));

            timeView = new TextView(context);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            timeView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            timeView.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
            timeView.setSingleLine(true);
            timeView.setEllipsize(TextUtils.TruncateAt.END);
            timeView.setVisibility(GONE);
            addView(timeView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP, (LocaleController.isRTL ? 56 : 21), 52, (LocaleController.isRTL ? 21 : 56), 0));

            checkImageView = new ImageView(context);
            checkImageView.setImageResource(R.drawable.msg_info);
            ThemeBind.colorFilter(checkImageView, Theme.key_windowBackgroundWhiteGrayText3, PorterDuff.Mode.MULTIPLY);
            checkImageView.setScaleType(ImageView.ScaleType.CENTER);
            checkImageView.setContentDescription(getString(R.string.Edit));
            addView(checkImageView, LayoutHelper.createFrame(48, 48, (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP, 8, 8, 8, 0));
            checkImageView.setOnClickListener(v -> presentFragment(new ProxySettingsActivity(currentInfo)));

            checkBox = new CheckBox2(context, 21);
            checkBox.setColor(Theme.key_checkbox, Theme.key_radioBackground, Theme.key_checkboxCheck);
            checkBox.setDrawBackgroundAsArc(14);
            checkBox.setVisibility(GONE);
            addView(checkBox, LayoutHelper.createFrame(24, 24, (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL, 16, 0, 8, 0));

            setWillNotDraw(false);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int height = timeView != null && timeView.getVisibility() == VISIBLE ? 84 : 64;
            super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(height) + 1, MeasureSpec.EXACTLY));
        }

        public void setProxy(SharedConfig.ProxyInfo proxyInfo) {
            textView.setText(proxyInfo.settings.getType() == ProxySettings.Type.WEB
                    ? proxyInfo.settings.getAddress() + " (WEB)"
                    : proxyInfo.settings.getAddress() + ":" + proxyInfo.settings.getPort());
            currentInfo = proxyInfo;
            String timeText = null;
            if (groupMode == 2) {
                timeText = getString(R.string.ProxyImportTimeLabel) + ": " + formatProxyTime(proxyInfo.importTime);
            } else if (groupMode == 0) {
                timeText = getString(R.string.ProxyLastConnectTimeLabel) + ": " + (proxyInfo.lastConnectedTime > 0 ? formatProxyTime(proxyInfo.lastConnectedTime) : getString(R.string.ProxyGroupNever));
            }
            if (timeView != null) {
                if (timeText != null) {
                    timeView.setVisibility(VISIBLE);
                    timeView.setText(timeText);
                } else {
                    timeView.setVisibility(GONE);
                }
                requestLayout();
            }
        }

        public void updateStatus() {
            int colorKey;
            if (SharedConfig.currentProxy == currentInfo && useProxySettings) {
                if (currentConnectionState == ConnectionsManager.ConnectionStateConnected || currentConnectionState == ConnectionsManager.ConnectionStateUpdating) {
                    if (currentInfo.lastConnectedTime == 0) {
                        currentInfo.lastConnectedTime = System.currentTimeMillis();
                        SharedConfig.saveProxyList();
                    }
                    colorKey = Theme.key_windowBackgroundWhiteBlueText6;
                    if (currentInfo.ping != 0) {
                        valueTextView.setText(getString(R.string.Connected) + ", " + LocaleController.formatString("Ping", R.string.Ping, currentInfo.ping));
                    } else {
                        valueTextView.setText(getString(R.string.Connected));
                    }
                    if (!currentInfo.checking && !currentInfo.available) {
                        currentInfo.availableCheckTime = 0;
                    }
                } else {
                    colorKey = Theme.key_windowBackgroundWhiteGrayText2;
                    valueTextView.setText(getString(R.string.Connecting));
                }
            } else {
                if (currentInfo.checking) {
                    valueTextView.setText(getString(R.string.Checking));
                    colorKey = Theme.key_windowBackgroundWhiteGrayText2;
                } else if (currentInfo.available) {
                    if (currentInfo.ping != 0) {
                        valueTextView.setText(getString(R.string.Available) + ", " + LocaleController.formatString("Ping", R.string.Ping, currentInfo.ping));
                    } else {
                        valueTextView.setText(getString(R.string.Available));
                    }
                    colorKey = Theme.key_windowBackgroundWhiteGreenText;
                } else {
                    valueTextView.setText(getString(R.string.Unavailable));
                    colorKey = Theme.key_text_RedRegular;
                }
            }
            color = Theme.getColor(colorKey);
            valueTextView.setTag(colorKey);
            valueTextView.setTextColor(color);
            if (checkDrawable != null) {
                checkDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
            }
        }

        public void setSelectionEnabled(boolean enabled, boolean animated) {
            if (isSelectionEnabled == enabled && animated) {
                return;
            }
            isSelectionEnabled = enabled;

            float fromX = 0, toX = LocaleController.isRTL ? -AndroidUtilities.dp(32) : AndroidUtilities.dp(32);
            if (!animated) {
                float x = enabled ? toX : fromX;
                textView.setTranslationX(x);
                valueTextView.setTranslationX(x);
                checkImageView.setTranslationX(x);
                checkBox.setTranslationX((LocaleController.isRTL ? AndroidUtilities.dp(32) : -AndroidUtilities.dp(32)) + x);
                checkImageView.setVisibility(enabled ? GONE : VISIBLE);
                checkImageView.setAlpha(1f);
                checkImageView.setScaleX(1f);
                checkImageView.setScaleY(1f);
                checkBox.setVisibility(enabled ? VISIBLE : GONE);
                checkBox.setAlpha(1f);
                checkBox.setScaleX(1f);
                checkBox.setScaleY(1f);
            } else {
                ValueAnimator animator = ValueAnimator.ofFloat(enabled ? 0 : 1, enabled ? 1 : 0).setDuration(200);
                animator.setInterpolator(CubicBezierInterpolator.DEFAULT);
                animator.addUpdateListener(animation -> {
                    float val = (float) animation.getAnimatedValue();
                    float x = AndroidUtilities.lerp(fromX, toX, val);
                    textView.setTranslationX(x);
                    valueTextView.setTranslationX(x);
                    checkImageView.setTranslationX(x);
                    checkBox.setTranslationX((LocaleController.isRTL ? AndroidUtilities.dp(32) : -AndroidUtilities.dp(32)) + x);

                    float scale = 0.5f + val * 0.5f;
                    checkBox.setScaleX(scale);
                    checkBox.setScaleY(scale);
                    checkBox.setAlpha(val);

                    scale = 0.5f + (1f - val) * 0.5f;
                    checkImageView.setScaleX(scale);
                    checkImageView.setScaleY(scale);
                    checkImageView.setAlpha(1f - val);
                });
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationStart(Animator animation) {
                        if (enabled) {
                            checkBox.setAlpha(0f);
                            checkBox.setVisibility(VISIBLE);
                        } else {
                            checkImageView.setAlpha(0f);
                            checkImageView.setVisibility(VISIBLE);
                        }
                    }

                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (enabled) {
                            checkImageView.setVisibility(GONE);
                        } else {
                            checkBox.setVisibility(GONE);
                        }
                    }
                });
                animator.start();
            }
        }

        public void setItemSelected(boolean selected, boolean animated) {
            if (selected == isSelected && animated) {
                return;
            }
            isSelected = selected;
            checkBox.setChecked(selected, animated);
        }

        public void setChecked(boolean checked) {
            if (checked) {
                if (checkDrawable == null) {
                    checkDrawable = getResources().getDrawable(R.drawable.proxy_check).mutate();
                }
                if (checkDrawable != null) {
                    checkDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
                }
                if (LocaleController.isRTL) {
                    valueTextView.setCompoundDrawablesWithIntrinsicBounds(null, null, checkDrawable, null);
                } else {
                    valueTextView.setCompoundDrawablesWithIntrinsicBounds(checkDrawable, null, null, null);
                }
            } else {
                valueTextView.setCompoundDrawablesWithIntrinsicBounds(null, null, null, null);
            }
        }

        public void setValue(CharSequence value) {
            valueTextView.setText(value);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateStatus();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawLine(LocaleController.isRTL ? 0 : AndroidUtilities.dp(20), getMeasuredHeight() - 1, getMeasuredWidth() - (LocaleController.isRTL ? AndroidUtilities.dp(20) : 0), getMeasuredHeight() - 1, Theme.dividerPaint);
        }
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        preferIpV6 = MessagesController.getInstance(currentAccount).getMainSettings().getBoolean("preferIpV6", false);

        SharedConfig.loadProxyList();
        currentConnectionState = ConnectionsManager.getInstance(currentAccount).getConnectionState();

        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.proxyChangedByRotation);
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.proxySettingsChanged);
        NotificationCenter.getGlobalInstance().addWeakObserver(this, NotificationCenter.proxyCheckDone);
        NotificationCenter.getInstance(currentAccount).addWeakObserver(this, NotificationCenter.didUpdateConnectionState);

        final SharedPreferences preferences = MessagesController.getGlobalMainSettings();
        useProxySettings = preferences.getBoolean("proxy_enabled", false) && !SharedConfig.proxyList.isEmpty();

        updateRows(true);

        return true;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.proxyChangedByRotation);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.proxySettingsChanged);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.proxyCheckDone);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.didUpdateConnectionState);
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonDrawable(new BackDrawable(false));
        simpleActionBar.setTitle(getString(R.string.ProxySettings));
        if (parentLayout != null && parentLayout.isLayersLayout()) {
            simpleActionBar.setOccupyStatusBar(false);
        }
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        groupMode = MessagesController.getGlobalMainSettings().getInt("proxy_group_mode", -1);
        String savedCollapsed = MessagesController.getGlobalMainSettings().getString("proxy_collapsed_groups", "");
        if (!savedCollapsed.isEmpty()) {
            collapsedGroups.addAll(java.util.Arrays.asList(savedCollapsed.split("\n")));
        }
        listAdapter = new ListAdapter(context);

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;

        listView = new RecyclerListView(context);
        listView.setSections();
        ((DefaultItemAnimator) listView.getItemAnimator()).setDelayAnimations(false);
        ((DefaultItemAnimator) listView.getItemAnimator()).setTranslationInterpolator(CubicBezierInterpolator.DEFAULT);
        listView.setSectionsDrawBackground(true);
        listView.setVerticalScrollBarEnabled(false);
        listView.setLayoutManager(layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));
        listView.setAdapter(listAdapter);
        listView.post(this::attachHeaderDoubleTap);
        listView.setOnItemClickListener((view, position) -> {
            if (position == useProxyRow) {
                if (SharedConfig.currentProxy == null) {
                    if (!proxyList.isEmpty()) {
                        SharedConfig.currentProxy = proxyList.get(0);

                        if (!useProxySettings) {
                            SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
                            SharedConfig.currentProxy.settings.toSharedPreferences(editor);
                            editor.commit();
                        }
                    } else {
                        presentFragment(new ProxySettingsActivity());
                        return;
                    }
                }
                useProxySettings = !useProxySettings;
                updateRows(true);

                SharedPreferences preferences = MessagesController.getGlobalMainSettings();

                TextCheckCell textCheckCell = (TextCheckCell) view;
                textCheckCell.setChecked(useProxySettings);

                SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
                editor.putBoolean("proxy_enabled", useProxySettings);
                editor.commit();

                ConnectionsManager.setProxySettings(useProxySettings, SharedConfig.currentProxy.settings);
                NotificationCenter.getGlobalInstance().removeObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
                NotificationCenter.getGlobalInstance().addWeakObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);

                updateProxyCells();
            } else if (position == rotationRow) {
                SharedConfig.proxyRotationEnabled = !SharedConfig.proxyRotationEnabled;
                TextCheckCell textCheckCell = (TextCheckCell) view;
                textCheckCell.setChecked(SharedConfig.proxyRotationEnabled);
                SharedConfig.saveConfig();

                updateRows(true);
            } else if (position == ipv6Row) {
                preferIpV6 = !preferIpV6;
                ((TextCheckCell) view).setChecked(preferIpV6);
                MessagesController.getInstance(currentAccount).getMainSettings()
                        .edit().putBoolean("preferIpV6", preferIpV6)
                        .putBoolean("forceTryIpV6", preferIpV6).apply();
                ConnectionsManager.getInstance(currentAccount).setForceTryIpV6(preferIpV6);
            } else if (position == importClipboardRow) {
                importProxiesFromClipboard();
            } else if (position >= proxyStartRow && position < proxyEndRow) {
                Object rowItem = proxyItems.get(position - proxyStartRow);
                if (rowItem instanceof String) {
                    return;
                }
                if (!selectedItems.isEmpty()) {
                    listAdapter.toggleSelected(position);
                    return;
                }
                SharedConfig.ProxyInfo info = (SharedConfig.ProxyInfo) rowItem;
                info.lastConnectedTime = System.currentTimeMillis();
                SharedConfig.saveProxyList();
                useProxySettings = true;
                SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
                info.settings.toSharedPreferences(editor);
                editor.putBoolean("proxy_enabled", useProxySettings);
                editor.commit();
                SharedConfig.currentProxy = info;
                updateRows(false);
                updateProxyCells();
                RecyclerListView.Holder holder = (RecyclerListView.Holder) listView.findViewHolderForAdapterPosition(useProxyRow);
                if (holder != null) {
                    TextCheckCell textCheckCell = (TextCheckCell) holder.itemView;
                    textCheckCell.setChecked(true);
                }
                ConnectionsManager.setProxySettings(useProxySettings, SharedConfig.currentProxy.settings);
            } else if (position == proxyAddRow) {
                presentFragment(new ProxySettingsActivity());
            } else if (position == deleteAllRow) {
                AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                builder.setMessage(getString(R.string.DeleteAllProxiesConfirm));
                builder.setNegativeButton(getString(R.string.Cancel), null);
                builder.setTitle(getString(R.string.DeleteProxyTitle));
                builder.setPositiveButton(getString(R.string.Delete), (dialog, which) -> {
                    for (SharedConfig.ProxyInfo info : proxyList) {
                        SharedConfig.deleteProxy(info);
                    }
                    useProxySettings = false;
                    NotificationCenter.getGlobalInstance().removeObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
                    NotificationCenter.getGlobalInstance().addWeakObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);
                    updateRows(true);
                    if (listAdapter != null) {
                        listAdapter.notifyItemChanged(useProxyRow, ListAdapter.PAYLOAD_CHECKED_CHANGED);
                        listAdapter.clearSelected();
                    }
                });
                AlertDialog dialog = builder.create();
                showDialog(dialog);
                TextView button = (TextView) dialog.getButton(DialogInterface.BUTTON_POSITIVE);
                if (button != null) {
                    ThemeBind.textColor(button, Theme.key_text_RedBold);
                }
            }
        });
        listView.setOnItemLongClickListener((view, position) -> {
            if (position >= proxyStartRow && position < proxyEndRow) {
                Object rowItem = proxyItems.get(position - proxyStartRow);
                if (rowItem instanceof String) {
                    selectGroup((String) rowItem);
                } else {
                    listAdapter.toggleSelected(position);
                }
                return true;
            }
            return false;
        });

        SimpleActionBarMenu actionMode = simpleActionBar.createActionMode();

        shareMenuItem = actionMode.addItemWithWidth(MENU_SHARE, R.drawable.msg_share, AndroidUtilities.dp(54));
        shareMenuItem.setContentDescription(getString(R.string.StickersShare));
        deleteMenuItem = actionMode.addItemWithWidth(MENU_DELETE, R.drawable.msg_delete, AndroidUtilities.dp(54));
        deleteMenuItem.setContentDescription(getString(R.string.Delete));

        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                switch (id) {
                    case -1:
                        if (selectedItems.isEmpty()) {
                            finishFragment();
                        } else {
                            listAdapter.clearSelected();
                        }
                        break;
                    case MENU_DELETE:
                        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
                        builder.setMessage(getString(selectedItems.size() > 1 ? R.string.DeleteProxyMultiConfirm : R.string.DeleteProxyConfirm));
                        builder.setNegativeButton(getString(R.string.Cancel), null);
                        builder.setTitle(getString(R.string.DeleteProxyTitle));
                        builder.setPositiveButton(getString(R.string.Delete), (dialog, which) -> {
                            for (SharedConfig.ProxyInfo info : selectedItems) {
                                SharedConfig.deleteProxy(info);
                            }
                            if (SharedConfig.currentProxy == null) {
                                useProxySettings = false;
                            }
                            NotificationCenter.getGlobalInstance().removeObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);
                            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
                            NotificationCenter.getGlobalInstance().addWeakObserver(ProxyListActivity.this, NotificationCenter.proxySettingsChanged);
                            updateRows(true);
                            if (listAdapter != null) {
                                if (SharedConfig.currentProxy == null) {
                                    listAdapter.notifyItemChanged(useProxyRow, ListAdapter.PAYLOAD_CHECKED_CHANGED);
                                }
                                listAdapter.clearSelected();
                            }
                        });
                        AlertDialog dialog = builder.create();
                        showDialog(dialog);
                        TextView button = (TextView) dialog.getButton(DialogInterface.BUTTON_POSITIVE);
                        if (button != null) {
                            ThemeBind.textColor(button, Theme.key_text_RedBold);
                        }
                        break;
                    case MENU_SHARE:
                        StringBuilder links = new StringBuilder();
                        for (SharedConfig.ProxyInfo info : selectedItems) {
                            if (links.length() > 0) {
                                links.append("\n\n");
                            }
                            links.append(info.settings.getLink());
                        }

                        Intent shareIntent = new Intent(Intent.ACTION_SEND);
                        shareIntent.setType("text/plain");
                        shareIntent.putExtra(Intent.EXTRA_TEXT, links.toString());
                        Intent chooserIntent = Intent.createChooser(shareIntent, getString(selectedItems.size() > 1 ? R.string.ShareLinks : R.string.ShareLink));
                        chooserIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        context.startActivity(chooserIntent);

                        if (listAdapter != null) {
                            listAdapter.clearSelected();
                        }
                        break;
                }
            }
        });

        return fragmentView;
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (!selectedItems.isEmpty()) {
            if (invoked) listAdapter.clearSelected();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    private void attachHeaderDoubleTap() {
        if (headerGestureDetector == null) {
            headerGestureDetector = new GestureDetector(simpleActionBar.getContext(), new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (listView != null && layoutManager != null) {
                        listView.stopScroll();
                        layoutManager.scrollToPositionWithOffset(0, 0);
                    }
                    return true;
                }
            });
        }
        SimpleTextView title = simpleActionBar.getTitleTextView();
        if (title == null) {
            if (++headerGestureAttachTries < 10) {
                if (listView != null) {
                    listView.postDelayed(this::attachHeaderDoubleTap, 200);
                }
            }
            return;
        }
        title.setClickable(true);
        title.setOnTouchListener((v, event) -> {
            headerGestureDetector.onTouchEvent(event);
            return true;
        });
    }

    private void updateRows(boolean notify) {
        rowCount = 0;
        useProxyRow = rowCount++;
        ipv6Row = rowCount++;
        if (useProxySettings && SharedConfig.currentProxy != null && SharedConfig.proxyList.size() > 1 && IS_PROXY_ROTATION_AVAILABLE) {
            rotationRow = rowCount++;
            if (SharedConfig.proxyRotationEnabled) {
                rotationTimeoutRow = rowCount++;
                rotationTimeoutInfoRow = rowCount++;
            } else {
                rotationTimeoutRow = -1;
                rotationTimeoutInfoRow = -1;
            }
        } else {
            rotationRow = -1;
            rotationTimeoutRow = -1;
            rotationTimeoutInfoRow = -1;
        }
        if (rotationTimeoutInfoRow == -1) {
            useProxyShadowRow = rowCount++;
        } else {
            useProxyShadowRow = -1;
        }
        proxyAddRow = rowCount++;
        importClipboardRow = rowCount++;
        connectionsHeaderRow = rowCount++;
        groupModeRow = rowCount++;

        if (notify) {
            proxyList.clear();
            proxyList.addAll(SharedConfig.proxyList);

            boolean checking = false;
            if (!wasCheckedAllList) {
                for (SharedConfig.ProxyInfo info : proxyList) {
                    if (info.checking || info.availableCheckTime == 0) {
                        checking = true;
                        break;
                    }
                }
                if (!checking) {
                    wasCheckedAllList = true;
                }
            }

            boolean isChecking = checking;
            Collections.sort(proxyList, (o1, o2) -> {
                long bias1 = SharedConfig.currentProxy == o1 ? -200000 : 0;
                if (!o1.available) {
                    bias1 += 100000;
                }
                long bias2 = SharedConfig.currentProxy == o2 ? -200000 : 0;
                if (!o2.available) {
                    bias2 += 100000;
                }
                return Long.compare(isChecking && o1 != SharedConfig.currentProxy ? SharedConfig.proxyList.indexOf(o1) * 10000L : o1.ping + bias1,
                        isChecking && o2 != SharedConfig.currentProxy ? SharedConfig.proxyList.indexOf(o2) * 10000L : o2.ping + bias2);
            });
        }

        buildProxyRows();
        if (!proxyItems.isEmpty()) {
            proxyStartRow = rowCount;
            rowCount += proxyItems.size();
            proxyEndRow = rowCount;
        } else {
            proxyStartRow = -1;
            proxyEndRow = -1;
        }
        proxyShadowRow = rowCount++;
        if (proxyList.size() >= 10) {
            deleteAllRow = rowCount++;
        } else {
            deleteAllRow = -1;
        }
        checkProxyList();
        if (notify && listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    private void buildProxyRows() {
        proxyGroups.clear();
        proxyItems.clear();
        if (proxyList.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (groupMode < 0) {
            ArrayList<SharedConfig.ProxyInfo> sorted = new ArrayList<>(proxyList);
            Collections.sort(sorted, (o1, o2) -> Long.compare(o2.lastConnectedTime, o1.lastConnectedTime));
            proxyItems.addAll(sorted);
            return;
        }
        for (String key : groupCategoryNames(groupMode)) {
            proxyGroups.put(key, new ArrayList<>());
        }
        for (SharedConfig.ProxyInfo info : proxyList) {
            String key = groupKeyFor(info, now);
            ArrayList<SharedConfig.ProxyInfo> group = proxyGroups.get(key);
            if (group == null) {
                group = new ArrayList<>();
                proxyGroups.put(key, group);
            }
            group.add(info);
        }
        for (Map.Entry<String, ArrayList<SharedConfig.ProxyInfo>> entry : proxyGroups.entrySet()) {
            ArrayList<SharedConfig.ProxyInfo> group = entry.getValue();
            if (groupMode == 1) {
                Collections.sort(group, (o1, o2) -> {
                    int r1 = pingRank(o1), r2 = pingRank(o2);
                    if (r1 != r2) return Integer.compare(r1, r2);
                    return Long.compare(o1.ping, o2.ping);
                });
            } else if (groupMode == 2) {
                Collections.sort(group, (o1, o2) -> Long.compare(o2.importTime, o1.importTime));
            } else {
                Collections.sort(group, (o1, o2) -> Long.compare(o2.lastConnectedTime, o1.lastConnectedTime));
            }
            proxyItems.add(entry.getKey());
            if (!collapsedGroups.contains(entry.getKey())) {
                proxyItems.addAll(group);
            }
        }
    }

    private String[] groupCategoryNames(int mode) {
        if (mode == 1) {
            return new String[]{
                    getString(R.string.ProxyGroupExcellent),
                    getString(R.string.ProxyGroupGood),
                    getString(R.string.ProxyGroupPoor),
                    getString(R.string.ProxyGroupUnavailable)
            };
        }
        return new String[]{
                getString(R.string.ProxyGroupWithin3Days),
                getString(R.string.ProxyGroupWithinWeek),
                getString(R.string.ProxyGroupWithinMonth),
                getString(R.string.ProxyGroupOverMonth),
                getString(R.string.ProxyGroupNever)
        };
    }

    private static int pingRank(SharedConfig.ProxyInfo info) {
        if (!info.available) {
            return 4;
        }
        if (info.ping < 200) {
            return 1;
        } else if (info.ping <= 500) {
            return 2;
        }
        return 3;
    }

    private String groupKeyFor(SharedConfig.ProxyInfo info, long now) {
        if (groupMode == 1) {
            int rank = pingRank(info);
            if (rank == 1) return getString(R.string.ProxyGroupExcellent);
            if (rank == 2) return getString(R.string.ProxyGroupGood);
            if (rank == 3) return getString(R.string.ProxyGroupPoor);
            return getString(R.string.ProxyGroupUnavailable);
        }
        long time = groupMode == 2 ? info.importTime : info.lastConnectedTime;
        if (time <= 0) {
            return getString(R.string.ProxyGroupNever);
        }
        long diff = now - time;
        if (diff <= 3L * 24 * 60 * 60 * 1000) {
            return getString(R.string.ProxyGroupWithin3Days);
        } else if (diff <= 7L * 24 * 60 * 60 * 1000) {
            return getString(R.string.ProxyGroupWithinWeek);
        } else if (diff <= 30L * 24 * 60 * 60 * 1000) {
            return getString(R.string.ProxyGroupWithinMonth);
        }
        return getString(R.string.ProxyGroupOverMonth);
    }

    private void refreshProxyChecks() {
        for (SharedConfig.ProxyInfo info : SharedConfig.proxyList) {
            info.checking = false;
            info.availableCheckTime = 0;
        }
        wasCheckedAllList = false;
        checkProxyList();
        updateRows(true);
    }

    private void toggleGroup(String key) {
        if (!collapsedGroups.remove(key)) {
            collapsedGroups.add(key);
        }
        StringBuilder sb = new StringBuilder();
        for (String group : collapsedGroups) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(group);
        }
        MessagesController.getGlobalMainSettings().edit().putString("proxy_collapsed_groups", sb.toString()).apply();
        updateRows(true);
    }

    private void selectGroup(String key) {
        ArrayList<SharedConfig.ProxyInfo> group = proxyGroups.get(key);
        if (group == null || group.isEmpty() || listAdapter == null) {
            return;
        }
        boolean allSelected = true;
        for (SharedConfig.ProxyInfo info : group) {
            if (!selectedItems.contains(info)) {
                allSelected = false;
                break;
            }
        }
        for (SharedConfig.ProxyInfo info : group) {
            if (allSelected) {
                selectedItems.remove(info);
            } else if (!selectedItems.contains(info)) {
                selectedItems.add(info);
            }
        }
        listAdapter.notifyDataSetChanged();
        listAdapter.checkActionMode();
    }

    private void updateProxyCells() {
        if (listView == null) {
            return;
        }
        for (int a = proxyStartRow; a < proxyEndRow; a++) {
            RecyclerListView.Holder holder = (RecyclerListView.Holder) listView.findViewHolderForAdapterPosition(a);
            if (holder != null && holder.itemView instanceof TextDetailProxyCell) {
                TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                cell.setChecked(cell.currentInfo == SharedConfig.currentProxy);
                cell.updateStatus();
            }
        }
    }

    private int getAdapterPositionForProxy(SharedConfig.ProxyInfo proxyInfo) {
        if (proxyStartRow < 0) {
            return -1;
        }
        for (int a = 0, count = proxyItems.size(); a < count; a++) {
            if (proxyItems.get(a) == proxyInfo) {
                return proxyStartRow + a;
            }
        }
        return -1;
    }

    private static String formatProxyTime(long millis) {
        if (millis <= 0) {
            return "";
        }
        try {
            return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(millis));
        } catch (Exception e) {
            return "";
        }
    }

    private void importProxiesFromClipboard() {
        if (getParentActivity() == null) {
            return;
        }
        int added = 0;
        try {
            ClipboardManager clipboard = (ClipboardManager) getParentActivity().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                ClipData clipData = clipboard.getPrimaryClip();
                if (clipData != null && clipData.getItemCount() > 0) {
                    CharSequence text = clipData.getItemAt(0).coerceToText(getParentActivity());
                    if (!TextUtils.isEmpty(text)) {
                        String[] parts = text.toString().split("[\\s,;]+");
                        for (String part : parts) {
                            if (TextUtils.isEmpty(part)) {
                                continue;
                            }
                            ProxySettings settings = parseProxyFromText(part);
                            if (settings == null || !settings.isValid()) {
                                continue;
                            }
                            boolean exists = false;
                            for (int a = 0, count = proxyList.size(); a < count; a++) {
                                if (proxyList.get(a).settings.equals(settings)) {
                                    exists = true;
                                    break;
                                }
                            }
                            if (exists) {
                                continue;
                            }
                            SharedConfig.addProxy(new SharedConfig.ProxyInfo(settings));
                            added++;
                        }
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        if (added > 0) {
            updateRows(true);
            Toast.makeText(getParentActivity(), LocaleController.formatString(R.string.ProxyImportFromClipboardSuccess, added), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(getParentActivity(), getString(R.string.ProxyImportFromClipboardNoProxy), Toast.LENGTH_SHORT).show();
        }
    }

    private ProxySettings parseProxyFromText(String text) {
        String link = text.trim();
        while (!link.isEmpty() && "\"'<([{\u300c\u300e".indexOf(link.charAt(0)) >= 0) {
            link = link.substring(1);
        }
        while (!link.isEmpty() && "\"'>.,])}\u300d\u300f".indexOf(link.charAt(link.length() - 1)) >= 0) {
            link = link.substring(0, link.length() - 1);
        }
        if (link.length() < 3) {
            return null;
        }
        boolean looksLikeLink = link.startsWith("tg:") || link.startsWith("http://") || link.startsWith("https://")
                || link.contains("t.me/proxy") || link.contains("t.me/socks") || link.contains("t.me/webproxy")
                || link.contains("telegram.me/proxy") || link.contains("telegram.me/socks")
                || link.contains("telegram.dog/proxy") || link.contains("telegram.dog/socks");
        if (looksLikeLink) {
            String uriText = link;
            if (!uriText.startsWith("tg:") && !uriText.startsWith("http://") && !uriText.startsWith("https://")) {
                uriText = "https://" + uriText;
            }
            ProxySettings settings = ProxySettings.fromUri(Uri.parse(uriText));
            if (settings != null && settings.isValid()) {
                return settings;
            }
            return null;
        }
        String[] parts = link.split(":");
        if (parts.length == 3) {
            String address = parts[0].trim();
            String secret = parts[2].trim();
            if (TextUtils.isEmpty(address) || TextUtils.isEmpty(secret)) {
                return null;
            }
            int port;
            try {
                port = Integer.parseInt(parts[1].trim());
            } catch (Exception e) {
                return null;
            }
            if (port <= 0 || port > 65535) {
                return null;
            }
            ProxySettings settings = ProxySettings.builder()
                    .setAddress(address)
                    .setPort(port)
                    .setSecret(secret)
                    .setType(ProxySettings.Type.MTPROTO)
                    .build();
            return settings.isValid() ? settings : null;
        }
        return null;
    }

    private void checkProxyList() {
        for (int a = 0, count = proxyList.size(); a < count; a++) {
            final SharedConfig.ProxyInfo proxyInfo = proxyList.get(a);
            if (proxyInfo.checking || SystemClock.elapsedRealtime() - proxyInfo.availableCheckTime < 2 * 60 * 1000) {
                continue;
            }
            proxyInfo.checking = true;
            ConnectionsManager.getInstance(currentAccount).checkProxy(proxyInfo.settings, time -> AndroidUtilities.runOnUIThread(() -> {
                proxyInfo.availableCheckTime = SystemClock.elapsedRealtime();
                proxyInfo.checking = false;
                if (time == -1) {
                    proxyInfo.available = false;
                    proxyInfo.ping = 0;
                } else {
                    proxyInfo.ping = time;
                    proxyInfo.available = true;
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxyCheckDone, proxyInfo);
            }));
        }
    }

    @Override
    protected void onDialogDismiss(Dialog dialog) {
        DownloadController.getInstance(currentAccount).checkAutodownloadSettings();
    }

    @Override
    public void onResume() {
        super.onResume();
        int storedGroupMode = MessagesController.getGlobalMainSettings().getInt("proxy_group_mode", -1);
        if (storedGroupMode != groupMode) {
            groupMode = storedGroupMode;
            updateRows(true);
        }
        if (listAdapter != null) {
            listAdapter.notifyDataSetChanged();
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.proxyChangedByRotation) {
            listView.forAllChild(view -> {
                RecyclerView.ViewHolder holder = listView.getChildViewHolder(view);
                if (holder.itemView instanceof TextDetailProxyCell) {
                    TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                    cell.setChecked(cell.currentInfo == SharedConfig.currentProxy);
                    cell.updateStatus();
                }
            });

            updateRows(false);
        } else if (id == NotificationCenter.proxySettingsChanged) {
            updateRows(true);
        } else if (id == NotificationCenter.didUpdateConnectionState) {
            int state = ConnectionsManager.getInstance(account).getConnectionState();
            if (currentConnectionState != state) {
                currentConnectionState = state;
                if (listView != null && SharedConfig.currentProxy != null) {
                    int idx = getAdapterPositionForProxy(SharedConfig.currentProxy);
                    if (idx >= 0) {
                        RecyclerListView.Holder holder = (RecyclerListView.Holder) listView.findViewHolderForAdapterPosition(idx);
                        if (holder != null && holder.itemView instanceof TextDetailProxyCell) {
                            TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                            cell.updateStatus();
                        }
                    }

                    if (currentConnectionState == ConnectionsManager.ConnectionStateConnected) {
                        updateRows(true);
                    }
                }
            }
        } else if (id == NotificationCenter.proxyCheckDone) {
            if (listView != null) {
                SharedConfig.ProxyInfo proxyInfo = (SharedConfig.ProxyInfo) args[0];
                int idx = getAdapterPositionForProxy(proxyInfo);
                if (idx >= 0) {
                    RecyclerListView.Holder holder = (RecyclerListView.Holder) listView.findViewHolderForAdapterPosition(idx);
                    if (holder != null && holder.itemView instanceof TextDetailProxyCell) {
                        TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                        cell.updateStatus();
                    }
                }

                boolean checking = false;
                if (!wasCheckedAllList) {
                    for (SharedConfig.ProxyInfo info : proxyList) {
                        if (info.checking || info.availableCheckTime == 0) {
                            checking = true;
                            break;
                        }
                    }
                    if (!checking) {
                        wasCheckedAllList = true;
                    }
                }
                if (!checking) {
                    updateRows(true);
                }
            }
        }
    }

    private class ProxyGroupCell extends FrameLayout {
        private final TextView titleView;
        private final TextView selectAllView;
        private final TextView chevronView;
        private boolean allSelected;

        public ProxyGroupCell(Context context) {
            super(context);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

            LinearLayoutWrapper layout = new LinearLayoutWrapper(context);
            addView(layout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48));

            titleView = new TextView(context);
            titleView.setTextSize(14);
            titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setGravity(Gravity.CENTER_VERTICAL);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            titleView.setSingleLine(true);
            layout.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, 21, 0, 8, 0));

            selectAllView = new TextView(context);
            selectAllView.setTextSize(13);
            selectAllView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            selectAllView.setTypeface(AndroidUtilities.bold());
            selectAllView.setGravity(Gravity.CENTER);
            selectAllView.setText(getString(R.string.ProxySelectAll));
            selectAllView.setPadding(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8), 0);
            selectAllView.setClickable(true);
            layout.addView(selectAllView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));

            chevronView = new TextView(context);
            chevronView.setTextSize(12);
            chevronView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
            chevronView.setGravity(Gravity.CENTER);
            chevronView.setPadding(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(21), 0);
            layout.addView(chevronView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.MATCH_PARENT));

            selectAllView.setOnClickListener(v -> {
                Object tag = getTag();
                if (tag instanceof String) {
                    selectGroup((String) tag);
                }
            });

            OnClickListener toggle = v -> {
                Object tag = getTag();
                if (tag instanceof String) {
                    toggleGroup((String) tag);
                }
            };
            titleView.setOnClickListener(toggle);
            chevronView.setOnClickListener(toggle);
        }

        private void bind(String title, boolean collapsed, boolean allSelected) {
            this.allSelected = allSelected;
            titleView.setText(title);
            chevronView.setText(collapsed ? "\u25B6" : "\u25BC");
            selectAllView.setTextColor(Theme.getColor(allSelected ? Theme.key_windowBackgroundWhiteBlueText : Theme.key_windowBackgroundWhiteGrayText2));
        }
    }

    private static class LinearLayoutWrapper extends android.widget.LinearLayout {
        public LinearLayoutWrapper(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
        }
    }

    private class ProxyGroupSpinnerCell extends FrameLayout {
        private final Spinner spinner;
        private boolean binding;

        public ProxyGroupSpinnerCell(Context context) {
            super(context);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

            TextView label = new TextView(context);
            label.setTextSize(16);
            label.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            label.setText(getString(R.string.ProxyGroupMode));
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setSingleLine(true);
            addView(label, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 48, Gravity.LEFT | Gravity.CENTER_VERTICAL, 21, 0, 0, 0));

            spinner = new Spinner(context);
            spinner.setBackground(null);
            spinner.setPadding(AndroidUtilities.dp(10), 0, 0, 0);

            final int groupControlTextColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            GradientDrawable groupControlBackground = new GradientDrawable();
            groupControlBackground.setShape(GradientDrawable.RECTANGLE);
            groupControlBackground.setCornerRadius(AndroidUtilities.dp(8));
            int alpha = (groupControlTextColor >>> 24) * 16 / 255;
            groupControlBackground.setColor((groupControlTextColor & 0x00FFFFFF) | (alpha << 24));
            groupControlBackground.setStroke(AndroidUtilities.dp(1), groupControlTextColor);
            LinearLayout groupControl = new LinearLayout(context);
            groupControl.setOrientation(LinearLayout.HORIZONTAL);
            groupControl.setGravity(Gravity.CENTER_VERTICAL);
            groupControl.setBackground(groupControlBackground);
            groupControl.addView(spinner, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            ImageView groupArrow = new ImageView(context);
            groupArrow.setImageResource(R.drawable.ic_arrow_drop_down);
            groupArrow.setScaleType(ImageView.ScaleType.CENTER);
            groupArrow.setColorFilter(new PorterDuffColorFilter(groupControlTextColor, PorterDuff.Mode.MULTIPLY));
            groupArrow.setContentDescription(getString(R.string.ProxyGroupMode));
            groupArrow.setOnClickListener(v -> spinner.performClick());
            groupControl.addView(groupArrow, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
            addView(groupControl, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, 34, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 56, 0));
            final String[] options = new String[]{
                    getString(R.string.ProxyGroupNone),
                    getString(R.string.ProxyGroupByRecent),
                    getString(R.string.ProxyGroupByAvailability),
                    getString(R.string.ProxyGroupByImport)
            };
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(context, 0, options) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    TextView textView;
                    if (convertView instanceof TextView) {
                        textView = (TextView) convertView;
                    } else {
                        textView = (TextView) LayoutInflater.from(context).inflate(android.R.layout.simple_spinner_item, parent, false);
                    }
                    textView.setText(options[position]);
                    textView.setTextSize(15);
                    textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                    return textView;
                }

                @Override
                public View getDropDownView(int position, View convertView, ViewGroup parent) {
                    TextView textView = (TextView) LayoutInflater.from(context).inflate(android.R.layout.simple_spinner_dropdown_item, parent, false);
                    textView.setText(options[position]);
                    textView.setTextSize(16);
                    textView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                    return textView;
                }
            };
            spinner.setAdapter(adapter);
            spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    if (binding) {
                        return;
                    }
                    int mode = position - 1;
                    if (mode == groupMode) {
                        return;
                    }
                    groupMode = mode;
                    MessagesController.getGlobalMainSettings().edit().putInt("proxy_group_mode", mode).apply();
                    updateRows(true);
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });

            ImageView refreshView = new ImageView(context);
            refreshView.setImageResource(R.drawable.msg_retry);
            refreshView.setScaleType(ImageView.ScaleType.CENTER);
            ThemeBind.colorFilter(refreshView, Theme.key_windowBackgroundWhiteGrayText2, PorterDuff.Mode.MULTIPLY);
            refreshView.setContentDescription(getString(R.string.ProxyRefresh));
            refreshView.setOnClickListener(v -> refreshProxyChecks());
            addView(refreshView, LayoutHelper.createFrame(40, 48, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        }

        void setMode(int mode) {
            binding = true;
            spinner.setSelection(Math.max(0, mode + 1), false);
            binding = false;
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final static int VIEW_TYPE_SHADOW = 0,
            VIEW_TYPE_TEXT_SETTING = 1,
            VIEW_TYPE_HEADER = 2,
            VIEW_TYPE_TEXT_CHECK = 3,
            VIEW_TYPE_INFO = 4,
            VIEW_TYPE_PROXY_DETAIL = 5,
            VIEW_TYPE_SLIDE_CHOOSER = 6,
            VIEW_TYPE_PROXY_GROUP = 7,
            VIEW_TYPE_PROXY_GROUP_SPINNER = 8;

        public static final int PAYLOAD_CHECKED_CHANGED = 0;
        public static final int PAYLOAD_SELECTION_CHANGED = 1;
        public static final int PAYLOAD_SELECTION_MODE_CHANGED = 2;

        private Context mContext;

        public ListAdapter(Context context) {
            mContext = context;

            setHasStableIds(true);
        }

        public void toggleSelected(int position) {
            if (position < proxyStartRow || position >= proxyEndRow) {
                return;
            }
            Object rowItem = proxyItems.get(position - proxyStartRow);
            if (!(rowItem instanceof SharedConfig.ProxyInfo)) {
                return;
            }
            SharedConfig.ProxyInfo info = (SharedConfig.ProxyInfo) rowItem;
            if (selectedItems.contains(info)) {
                selectedItems.remove(info);
            } else {
                selectedItems.add(info);
            }
            notifyItemChanged(position, PAYLOAD_SELECTION_CHANGED);
            checkActionMode();
        }

        public void clearSelected() {
            selectedItems.clear();
            notifyItemRangeChanged(proxyStartRow, proxyEndRow - proxyStartRow, PAYLOAD_SELECTION_CHANGED);
            checkActionMode();
        }

        private void checkActionMode() {
            int selectedCount = selectedItems.size();
            boolean actionModeShowed = simpleActionBar.isActionModeShowed();
            if (selectedCount > 0) {
                simpleActionBar.setActionModeCount(selectedCount, actionModeShowed);
                if (!actionModeShowed) {
                    simpleActionBar.showActionMode();
                    notifyItemRangeChanged(proxyStartRow, proxyEndRow - proxyStartRow, PAYLOAD_SELECTION_MODE_CHANGED);
                }
            } else if (actionModeShowed) {
                simpleActionBar.hideActionMode();
                notifyItemRangeChanged(proxyStartRow, proxyEndRow - proxyStartRow, PAYLOAD_SELECTION_MODE_CHANGED);
            }
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case VIEW_TYPE_SHADOW: {
                    break;
                }
                case VIEW_TYPE_TEXT_SETTING: {
                    TextSettingsCell textCell = (TextSettingsCell) holder.itemView;
                    ThemeBind.textColor(textCell.getTextView(), Theme.key_windowBackgroundWhiteBlackText);
                    ThemeBind.textColor(textCell.getTextView(), Theme.key_windowBackgroundWhiteBlackText);
                    if (position == proxyAddRow) {
                        textCell.setText(getString(R.string.AddProxy), deleteAllRow != -1);
                    } else if (position == importClipboardRow) {
                        textCell.setText(getString(R.string.ProxyImportFromClipboard), proxyShadowRow != -1);
                    } else if (position == deleteAllRow) {
                        ThemeBind.textColor(textCell.getTextView(), Theme.key_text_RedRegular);
                        textCell.setText(getString(R.string.DeleteAllProxies), false);
                    }
                    break;
                }
                case VIEW_TYPE_HEADER: {
                    HeaderCell headerCell = (HeaderCell) holder.itemView;
                    if (position == connectionsHeaderRow) {
                        headerCell.setText(getString(R.string.ProxyConnections));
                    }
                    break;
                }
                case VIEW_TYPE_TEXT_CHECK: {
                    TextCheckCell checkCell = (TextCheckCell) holder.itemView;
                    if (position == useProxyRow) {
                        checkCell.setTextAndCheck(getString(R.string.UseProxySettings), useProxySettings, rotationRow != -1);
                    } else if (position == ipv6Row) {
                        checkCell.setTextAndCheck(getString(R.string.PreferIPv6), preferIpV6, rotationRow != -1);
                    } else if (position == rotationRow) {
                        checkCell.setTextAndCheck(getString(R.string.UseProxyRotation), SharedConfig.proxyRotationEnabled, true);
                    }
                    break;
                }
                case VIEW_TYPE_INFO: {
                    TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                    if (position == rotationTimeoutInfoRow) {
                        cell.setText(getString(R.string.ProxyRotationTimeoutInfo));
                    }
                    break;
                }
                case VIEW_TYPE_PROXY_DETAIL: {
                    TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                    SharedConfig.ProxyInfo info = (SharedConfig.ProxyInfo) proxyItems.get(position - proxyStartRow);
                    cell.setProxy(info);
                    cell.setChecked(SharedConfig.currentProxy == info);
                    cell.setItemSelected(selectedItems.contains(info), false);
                    cell.setSelectionEnabled(!selectedItems.isEmpty(), false);
                    break;
                }
                case VIEW_TYPE_PROXY_GROUP_SPINNER: {
                    ProxyGroupSpinnerCell cell = (ProxyGroupSpinnerCell) holder.itemView;
                    cell.setMode(groupMode);
                    break;
                }
                case VIEW_TYPE_PROXY_GROUP: {
                    ProxyGroupCell cell = (ProxyGroupCell) holder.itemView;
                    String key = (String) proxyItems.get(position - proxyStartRow);
                    ArrayList<SharedConfig.ProxyInfo> group = proxyGroups.get(key);
                    int total = group != null ? group.size() : 0;
                    int selected = 0;
                    if (group != null) {
                        for (SharedConfig.ProxyInfo info : group) {
                            if (selectedItems.contains(info)) {
                                selected++;
                            }
                        }
                    }
                    cell.bind(key + " (" + total + ")", collapsedGroups.contains(key), total > 0 && selected == total);
                    cell.setTag(key);
                    break;
                }
                case VIEW_TYPE_SLIDE_CHOOSER: {
                    if (position == rotationTimeoutRow) {
                        SlideChooseView chooseView = (SlideChooseView) holder.itemView;
                        ArrayList<Integer> options = new ArrayList<>(ProxyRotationController.ROTATION_TIMEOUTS);
                        String[] values = new String[options.size()];
                        for (int i = 0; i < options.size(); i++) {
                            values[i] = LocaleController.formatString(R.string.ProxyRotationTimeoutSeconds, options.get(i));
                        }
                        chooseView.setCallback(i -> {
                            SharedConfig.proxyRotationTimeout = i;
                            SharedConfig.saveConfig();
                        });
                        chooseView.setOptions(SharedConfig.proxyRotationTimeout, values);
                    }
                    break;
                }
            }
        }

        @SuppressWarnings("unchecked")
        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, @NonNull List payloads) {
            if (holder.getItemViewType() == VIEW_TYPE_PROXY_DETAIL && !payloads.isEmpty()) {
                TextDetailProxyCell cell = (TextDetailProxyCell) holder.itemView;
                if (payloads.contains(PAYLOAD_SELECTION_CHANGED)) {
                    cell.setItemSelected(selectedItems.contains(proxyItems.get(position - proxyStartRow)), true);
                }
                if (payloads.contains(PAYLOAD_SELECTION_MODE_CHANGED)) {
                    cell.setSelectionEnabled(!selectedItems.isEmpty(), true);
                }
            } else if (holder.getItemViewType() == VIEW_TYPE_TEXT_CHECK && payloads.contains(PAYLOAD_CHECKED_CHANGED)) {
                TextCheckCell checkCell = (TextCheckCell) holder.itemView;
                if (position == useProxyRow) {
                    checkCell.setChecked(useProxySettings);
                } else if (position == rotationRow) {
                    checkCell.setChecked(SharedConfig.proxyRotationEnabled);
                }
            } else {
                super.onBindViewHolder(holder, position, payloads);
            }
        }

        @Override
        public void onViewAttachedToWindow(RecyclerView.ViewHolder holder) {
            int viewType = holder.getItemViewType();
            if (viewType == VIEW_TYPE_TEXT_CHECK) {
                TextCheckCell checkCell = (TextCheckCell) holder.itemView;
                int position = holder.getAdapterPosition();
                if (position == useProxyRow) {
                    checkCell.setChecked(useProxySettings);
                } else if (position == ipv6Row) {
                    checkCell.setChecked(preferIpV6);
                } else if (position == rotationRow) {
                    checkCell.setChecked(SharedConfig.proxyRotationEnabled);
                }
            }
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            return position == useProxyRow || position == rotationRow || position == ipv6Row || position == groupModeRow || position == importClipboardRow || position == proxyAddRow || position == deleteAllRow || position >= proxyStartRow && position < proxyEndRow;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case VIEW_TYPE_SHADOW:
                    view = new ShadowSectionCell(mContext);
                    break;
                case VIEW_TYPE_TEXT_SETTING:
                    view = new TextSettingsCell(mContext);
                    ThemeBind.backgroundColor(view, Theme.key_windowBackgroundWhite);
                    break;
                case VIEW_TYPE_HEADER:
                    view = new HeaderCell(mContext);
                    ThemeBind.backgroundColor(view, Theme.key_windowBackgroundWhite);
                    break;
                case VIEW_TYPE_TEXT_CHECK:
                    view = new TextCheckCell(mContext);
                    ThemeBind.backgroundColor(view, Theme.key_windowBackgroundWhite);
                    break;
                case VIEW_TYPE_INFO:
                    view = new TextInfoPrivacyCell(mContext);
                    break;
                case VIEW_TYPE_SLIDE_CHOOSER:
                    view = new SlideChooseView(mContext);
                    ThemeBind.backgroundColor(view, Theme.key_windowBackgroundWhite);
                    break;
                case VIEW_TYPE_PROXY_GROUP:
                    view = new ProxyGroupCell(mContext);
                    break;
                case VIEW_TYPE_PROXY_GROUP_SPINNER:
                    view = new ProxyGroupSpinnerCell(mContext);
                    break;
                case VIEW_TYPE_PROXY_DETAIL:
                default:
                    view = new TextDetailProxyCell(mContext);
                    ThemeBind.backgroundColor(view, Theme.key_windowBackgroundWhite);
                    break;
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public long getItemId(int position) {
            // Random stable ids, could be anything non-repeating
            if (position == useProxyShadowRow) {
                return -1;
            } else if (position == proxyShadowRow) {
                return -2;
            } else if (position == proxyAddRow) {
                return -3;
            } else if (position == useProxyRow) {
                return -4;
            } else if (position == connectionsHeaderRow) {
                return -6;
            } else if (position == deleteAllRow) {
                return -8;
            } else if (position == rotationRow) {
                return -9;
            } else if (position == rotationTimeoutRow) {
                return -10;
            } else if (position == rotationTimeoutInfoRow) {
                return -11;
            } else if (position == groupModeRow) {
                return -12;
            } else if (position == importClipboardRow) {
                return -13;
            } else if (position >= proxyStartRow && position < proxyEndRow) {
                return proxyItems.get(position - proxyStartRow).hashCode();
            } else {
                return -7;
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == useProxyShadowRow || position == proxyShadowRow) {
                return VIEW_TYPE_SHADOW;
            } else if (position == proxyAddRow || position == deleteAllRow || position == importClipboardRow) {
                return VIEW_TYPE_TEXT_SETTING;
            } else if (position == groupModeRow) {
                return VIEW_TYPE_PROXY_GROUP_SPINNER;
            } else if (position >= proxyStartRow && position < proxyEndRow && proxyItems.get(position - proxyStartRow) instanceof String) {
                return VIEW_TYPE_PROXY_GROUP;
            } else if (position == useProxyRow || position == rotationRow || position == ipv6Row) {
                return VIEW_TYPE_TEXT_CHECK;
            } else if (position == connectionsHeaderRow) {
                return VIEW_TYPE_HEADER;
            } else if (position == rotationTimeoutRow) {
                return VIEW_TYPE_SLIDE_CHOOSER;
            } else if (position >= proxyStartRow && position < proxyEndRow) {
                return VIEW_TYPE_PROXY_DETAIL;
            } else {
                return VIEW_TYPE_INFO;
            }
        }
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        ArrayList<ThemeDescription> themeDescriptions = new ArrayList<>();


//        themeDescriptions.add(new ThemeDescription(actionBar, ThemeDescription.FLAG_BACKGROUND, null, null, null, null, Theme.key_actionBarDefault));




        themeDescriptions.add(new ThemeDescription(listView, ThemeDescription.FLAG_TEXTCOLOR | ThemeDescription.FLAG_CHECKTAG | ThemeDescription.FLAG_IMAGECOLOR, new Class[]{TextDetailProxyCell.class}, new String[]{"valueTextView"}, null, null, null, Theme.key_windowBackgroundWhiteBlueText6));
        themeDescriptions.add(new ThemeDescription(listView, ThemeDescription.FLAG_TEXTCOLOR | ThemeDescription.FLAG_CHECKTAG | ThemeDescription.FLAG_IMAGECOLOR, new Class[]{TextDetailProxyCell.class}, new String[]{"valueTextView"}, null, null, null, Theme.key_windowBackgroundWhiteGrayText2));
        themeDescriptions.add(new ThemeDescription(listView, ThemeDescription.FLAG_TEXTCOLOR | ThemeDescription.FLAG_CHECKTAG | ThemeDescription.FLAG_IMAGECOLOR, new Class[]{TextDetailProxyCell.class}, new String[]{"valueTextView"}, null, null, null, Theme.key_windowBackgroundWhiteGreenText));
        themeDescriptions.add(new ThemeDescription(listView, ThemeDescription.FLAG_TEXTCOLOR | ThemeDescription.FLAG_CHECKTAG | ThemeDescription.FLAG_IMAGECOLOR, new Class[]{TextDetailProxyCell.class}, new String[]{"valueTextView"}, null, null, null, Theme.key_text_RedRegular));


        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell.class}, new String[]{"checkBox"}, null, null, null, Theme.key_switchTrack));
        themeDescriptions.add(new ThemeDescription(listView, 0, new Class[]{TextCheckCell.class}, new String[]{"checkBox"}, null, null, null, Theme.key_switchTrackChecked));


        return themeDescriptions;
    }

    /** theme editor: colors this page shows (former ThemeDescription keys) */
    @Override
    public void addThemeColorKeys(HashSet<Integer> keys) {
        super.addThemeColorKeys(keys);
        keys.add(Theme.key_windowBackgroundWhiteGrayText4);
        keys.add(Theme.key_windowBackgroundGrayShadow);
        keys.add(Theme.key_windowBackgroundWhiteGrayText2);
        keys.add(Theme.key_windowBackgroundWhiteBlackText);
        keys.add(Theme.key_windowBackgroundWhiteBlueHeader);
        keys.add(Theme.key_windowBackgroundWhiteGrayText3);
        keys.add(Theme.key_windowBackgroundWhiteValueText);
        keys.add(Theme.key_divider);
        keys.add(Theme.key_listSelector);
        keys.add(Theme.key_actionBarDefaultSelector);
        keys.add(Theme.key_actionBarDefaultTitle);
        keys.add(Theme.key_actionBarDefaultIcon);
        keys.add(Theme.key_actionBarDefault);
        keys.add(Theme.key_windowBackgroundWhite);
    }
}

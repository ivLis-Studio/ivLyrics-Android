package kr.ivlis.ivlyricsandroid;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Providers in the order they are tried. The ones in use can be dragged to another place; the ones that
 * are off stand below them, out of the way. Rows keep their views across updates, so a change only moves
 * what it concerns.
 */
final class SettingsProviderList {
    interface Listener {
        void onOpen(String id);

        void onToggle(String id, boolean enabled);

        /** Places count within the rows that can be dragged. */
        void onMove(int from, int to);
    }

    static final class Item {
        final String id;
        final String name;
        final String detail;
        final boolean warning;
        final boolean enabled;
        final String toggleLabel;

        /** @param warning the detail says what keeps the provider from working */
        Item(String id, String name, String detail, boolean warning, boolean enabled, String toggleLabel) {
            this.id = id;
            this.name = name;
            this.detail = detail == null ? "" : detail;
            this.warning = warning;
            this.enabled = enabled;
            this.toggleLabel = toggleLabel;
        }
    }

    final LinearLayout view;
    private final Context context;
    private final SettingsKit kit;
    private final Listener listener;
    private final String moveUp;
    private final String moveDown;
    /** Off rows keep their place when the order counts for them too. */
    private final boolean separate;
    private final LinearLayout used;
    private final TextView unusedLabel;
    private final LinearLayout unused;
    private final Map<String, Row> rows = new HashMap<>();
    private final SettingsReorder reorder;
    private boolean updating;

    SettingsProviderList(Context context, SettingsKit kit, boolean separate, String unusedTitle, String moveUp,
                         String moveDown, Listener listener) {
        this.context = context;
        this.kit = kit;
        this.separate = separate;
        this.moveUp = moveUp;
        this.moveDown = moveDown;
        this.listener = listener;
        view = kit.vertical();
        used = kit.group();
        reorder = new SettingsReorder(used, kit, listener::onMove);
        view.addView(used, SettingsKit.matchWrap());
        unusedLabel = kit.groupLabel(unusedTitle);
        view.addView(unusedLabel, SettingsKit.matchWrap());
        unused = kit.group();
        view.addView(unused, SettingsKit.matchWrap());
    }

    /** @param scene the page around the list, whose content moves along when rows change places */
    void show(List<Item> items, ViewGroup scene) {
        List<Row> on = new ArrayList<>();
        List<Row> off = new ArrayList<>();
        for (Item item : items) {
            Row row = rows.get(item.id);
            if (row == null) rows.put(item.id, row = new Row(item.id));
            (item.enabled || !separate ? on : off).add(row);
        }
        boolean moved = !same(used, on) || !same(unused, off);
        if (moved) {
            reorder.cancel();
            SettingsMotion.layoutChange(scene);
        }
        boolean animate = moved && SettingsMotion.enabled(view);
        updating = true;
        for (Item item : items) rows.get(item.id).show(item, item.enabled || !separate, on.size() > 1);
        updating = false;
        if (moved) {
            place(used, on, animate);
            place(unused, off, animate);
        }
        used.setVisibility(on.isEmpty() ? View.GONE : View.VISIBLE);
        unused.setVisibility(off.isEmpty() ? View.GONE : View.VISIBLE);
        unusedLabel.setVisibility(off.isEmpty() ? View.GONE : View.VISIBLE);
        ((LinearLayout.LayoutParams) unusedLabel.getLayoutParams()).topMargin = on.isEmpty() ? 0 : kit.dp(22);
    }

    private static boolean same(ViewGroup group, List<Row> rows) {
        if (group.getChildCount() != rows.size()) return false;
        for (int index = 0; index < rows.size(); index++) if (group.getChildAt(index) != rows.get(index).view) return false;
        return true;
    }

    private void place(LinearLayout group, List<Row> rows, boolean animate) {
        for (int index = group.getChildCount() - 1; index >= 0; index--) {
            View child = group.getChildAt(index);
            boolean stays = false;
            for (Row row : rows) stays |= row.view == child;
            if (!stays) group.removeViewAt(index);
        }
        for (int index = 0; index < rows.size(); index++) {
            LinearLayout row = rows.get(index).view;
            if (group.getChildCount() > index && group.getChildAt(index) == row) continue;
            boolean arrives = row.getParent() != group;
            if (row.getParent() instanceof ViewGroup) ((ViewGroup) row.getParent()).removeView(row);
            group.addView(row, index, SettingsKit.matchWrap());
            if (arrives && animate) {
                // It left the other list; here it fades in while its new neighbours make room.
                row.setAlpha(0f);
                row.animate().alpha(1f).setStartDelay(90L).setDuration(SettingsMotion.STATE_MS).start();
            }
        }
    }

    /** The rows that can be dragged, in order. */
    LinearLayout used() {
        return used;
    }

    /** The part of a provider's row that opens its page. */
    View opener(String id) {
        Row row = rows.get(id);
        return row == null ? null : row.texts;
    }

    private final class Row {
        final LinearLayout view;
        private final String id;
        private final ImageView handle;
        private final LinearLayout texts;
        private final TextView name;
        private final TextView detail;
        private final Switch toggle;

        Row(String id) {
            this.id = id;
            view = kit.horizontal();
            view.setTag(id);
            view.setMinimumHeight(kit.dp(68));
            handle = new ImageView(context);
            handle.setImageDrawable(kit.icon("grip", kit.p.text4, 22f));
            handle.setScaleType(ImageView.ScaleType.CENTER);
            // Screen readers move a row with the actions below instead of dragging it.
            handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.addView(handle, new LinearLayout.LayoutParams(kit.dp(52), ViewGroup.LayoutParams.MATCH_PARENT));
            reorder.attach(view, handle);

            texts = kit.vertical();
            texts.setGravity(Gravity.CENTER_VERTICAL);
            texts.setMinimumHeight(kit.dp(68));
            name = kit.rowLabel("");
            texts.addView(name, SettingsKit.matchWrap());
            detail = kit.rowDescription("");
            texts.addView(detail, SettingsKit.topMargin(SettingsKit.matchWrap(), kit.dp(4)));
            texts.setBackground(kit.rowPress());
            texts.setClickable(true);
            texts.setFocusable(true);
            texts.setOnClickListener(target -> listener.onOpen(id));
            texts.setAccessibilityDelegate(new MoveActions());
            // The texts decide how tall the row is; a match-parent child would be left out of that.
            view.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            toggle = new Switch(context);
            kit.styleSwitch(toggle);
            toggle.setPaddingRelative(kit.dp(12), 0, kit.dp(20), 0);
            toggle.setMinimumHeight(kit.dp(68));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                if (updating) return;
                Runnable change = () -> reorder.whenAtRest(() -> listener.onToggle(id, checked));
                // The row moves to the other list once its switch has visibly turned.
                if (SettingsMotion.enabled(button)) button.postDelayed(change, SettingsMotion.STATE_MS);
                else change.run();
            });
            view.addView(toggle, SettingsKit.wrap());
        }

        void show(Item item, boolean movable, boolean several) {
            handle.setVisibility(movable ? several ? View.VISIBLE : View.INVISIBLE : View.GONE);
            texts.setPaddingRelative(movable ? kit.dp(4) : kit.dp(SettingsKit.ROW_INSET), kit.dp(12), kit.dp(8), kit.dp(12));
            if (!TextUtils.equals(name.getText(), item.name)) name.setText(item.name);
            name.setTextColor(item.enabled ? kit.p.text : kit.p.text2);
            if (!TextUtils.equals(detail.getText(), item.detail)) detail.setText(item.detail);
            detail.setTextColor(item.warning ? kit.p.warn : kit.p.text3);
            detail.setVisibility(item.detail.isEmpty() ? View.GONE : View.VISIBLE);
            texts.setContentDescription(item.detail.isEmpty() ? item.name : item.name + ", " + item.detail);
            toggle.setContentDescription(item.toggleLabel);
            if (toggle.isChecked() != item.enabled) toggle.setChecked(item.enabled);
        }

        private final class MoveActions extends View.AccessibilityDelegate {
            private static final int UP = 0x01021001;
            private static final int DOWN = 0x01021002;

            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
                int place = used.indexOfChild(view);
                if (place > 0) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(UP, moveUp));
                if (place >= 0 && place < used.getChildCount() - 1) {
                    info.addAction(new AccessibilityNodeInfo.AccessibilityAction(DOWN, moveDown));
                }
            }

            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                int place = used.indexOfChild(view);
                int target = action == UP ? place - 1 : action == DOWN ? place + 1 : -1;
                if (place < 0 || target < 0 || target >= used.getChildCount()) {
                    return super.performAccessibilityAction(host, action, args);
                }
                listener.onMove(place, target);
                host.announceForAccessibility((target + 1) + " / " + used.getChildCount());
                return true;
            }
        }
    }
}

package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

// Small red numeric badge overlaid on an ActionBarMenuItem.
public class ReminderBadge extends TextView {

    public ReminderBadge(Context context) {
        super(context);
        setGravity(Gravity.CENTER);
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 9);
        setTypeface(AndroidUtilities.bold());
        setTextColor(0xffffffff);
        setIncludeFontPadding(false);
        setSingleLine(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xffe53935);
        setBackground(bg);
        setMinWidth(AndroidUtilities.dp(16));
        setPadding(AndroidUtilities.dp(2), 0, AndroidUtilities.dp(2), 0);
        setVisibility(View.GONE);
    }

    public void setCount(int count) {
        if (count <= 0) {
            setVisibility(View.GONE);
            return;
        }
        setVisibility(View.VISIBLE);
        setText(count > 99 ? "99+" : String.valueOf(count));
    }
}

package com.example.internshipms.view;

import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;

/**
 * Turns the notification bell's dotUnread MaterialCardView into a numbered badge
 * ("1", "2", ..., "9+") matching the Web UI across all student and company screens.
 */
public final class NotificationBadgeHelper {

    private static final String TAG_BADGE_TEXT = "unread_badge_text";

    private NotificationBadgeHelper() {
    }

    public static void bind(@Nullable View dotView, int count) {
        if (dotView == null) return;
        if (count <= 0) {
            dotView.setVisibility(View.GONE);
            return;
        }

        if (dotView instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) dotView;
            float density = card.getResources().getDisplayMetrics().density;
            int minSize = Math.round(16 * density);
            int margin = Math.round(1 * density);

            ViewGroup.LayoutParams lp = card.getLayoutParams();
            if (lp != null) {
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                lp.height = minSize;
                if (lp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
                    flp.topMargin = margin;
                    flp.setMarginEnd(margin);
                }
                card.setLayoutParams(lp);
            }
            card.setMinimumWidth(minSize);
            card.setRadius(minSize / 2f);
            card.setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(
                    card.getContext(), com.example.internshipms.R.color.tint_red));

            TextView tv = card.findViewWithTag(TAG_BADGE_TEXT);
            if (tv == null) {
                tv = new TextView(card.getContext());
                tv.setTag(TAG_BADGE_TEXT);
                tv.setGravity(Gravity.CENTER);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                tv.setIncludeFontPadding(false);
                int hPad = Math.round(4 * density);
                tv.setPadding(hPad, 0, hPad, 0);
                tv.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER));
                card.addView(tv);
            }
            tv.setText(count > 9 ? "9+" : String.valueOf(count));
        }

        dotView.setVisibility(View.VISIBLE);
    }
}

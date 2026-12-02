package com.example.internshipms.view;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;

/**
 * Adds consistent focus highlight (#10B981 border + icon tint) and IME_ACTION_SEARCH
 * keyboard dismissal across search bars in both student and company screens.
 */
public final class SearchBarHelper {

    private static final int FOCUS_COLOR = Color.parseColor("#10B981");

    private SearchBarHelper() {
    }

    /** Attaches both focus highlight and keyboard search-action dismissal. */
    public static void attach(@Nullable EditText editText) {
        attach(editText, true);
    }

    /**
     * Attaches focus highlight and optionally handles {@link EditorInfo#IME_ACTION_SEARCH}
     * by hiding the soft keyboard and clearing focus.
     */
    public static void attach(@Nullable EditText editText, boolean handleSearchAction) {
        if (editText == null) return;

        MaterialCardView card = findEnclosingCard(editText);
        ImageView searchIcon = findSearchIcon(editText);

        ColorStateList origStrokeColor = card != null ? card.getStrokeColorStateList() : null;
        int origStrokeWidth = card != null ? card.getStrokeWidth() : 0;
        ColorStateList origIconTint = searchIcon != null ? searchIcon.getImageTintList() : null;
        int focusStrokeWidth = Math.max(origStrokeWidth,
                Math.round(1.5f * editText.getResources().getDisplayMetrics().density));

        editText.setOnFocusChangeListener((v, hasFocus) -> {
            if (card != null) {
                if (hasFocus) {
                    card.setStrokeColor(FOCUS_COLOR);
                    card.setStrokeWidth(focusStrokeWidth);
                } else {
                    if (origStrokeColor != null) {
                        card.setStrokeColor(origStrokeColor);
                    }
                    card.setStrokeWidth(origStrokeWidth);
                }
            }
            if (searchIcon != null) {
                searchIcon.setImageTintList(hasFocus
                        ? ColorStateList.valueOf(FOCUS_COLOR)
                        : origIconTint);
            }
        });

        if (handleSearchAction) {
            editText.setOnEditorActionListener((v, actionId, event) -> {
                boolean isSearch = actionId == EditorInfo.IME_ACTION_SEARCH
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN);
                if (isSearch) {
                    hideKeyboardAndClearFocus(editText);
                    return true;
                }
                return false;
            });
        }
    }

    public static void hideKeyboardAndClearFocus(@Nullable EditText editText) {
        if (editText == null) return;
        InputMethodManager imm = (InputMethodManager)
                editText.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(editText.getWindowToken(), 0);
        }
        editText.clearFocus();
    }

    @Nullable
    private static MaterialCardView findEnclosingCard(View view) {
        ViewParent parent = view.getParent();
        for (int depth = 0; depth < 3 && parent != null; depth++) {
            if (parent instanceof MaterialCardView) {
                return (MaterialCardView) parent;
            }
            parent = parent.getParent();
        }
        return null;
    }

    @Nullable
    private static ImageView findSearchIcon(EditText editText) {
        ViewParent parent = editText.getParent();
        if (!(parent instanceof ViewGroup)) return null;
        ViewGroup row = (ViewGroup) parent;
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child == editText) break;
            if (child instanceof ImageView) {
                return (ImageView) child;
            }
        }
        return null;
    }
}

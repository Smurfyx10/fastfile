package com.fastfile.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

/** Roboto font loading and view styling for Fastfile. */
public final class Fonts {

    private static Typeface regular;
    private static Typeface bold;

    private Fonts() {
    }

    public static Typeface regular(Context context) {
        if (regular == null) {
            regular = Typeface.createFromAsset(context.getApplicationContext().getAssets(),
                    "fonts/Roboto-Regular.ttf");
        }
        return regular;
    }

    public static Typeface bold(Context context) {
        if (bold == null) {
            bold = Typeface.createFromAsset(context.getApplicationContext().getAssets(),
                    "fonts/Roboto-Bold.ttf");
        }
        return bold;
    }

    public static void apply(View view) {
        if (view == null) {
            return;
        }
        if (view instanceof TextView) {
            apply((TextView) view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                apply(group.getChildAt(i));
            }
        }
    }

    public static void apply(Dialog dialog) {
        if (dialog == null) {
            return;
        }
        Window window = dialog.getWindow();
        if (window != null) {
            apply(window.getDecorView());
        }
    }

    private static void apply(TextView view) {
        Context context = view.getContext();
        Typeface current = view.getTypeface();
        boolean isBold = (current != null && current.isBold())
                || (view.getPaintFlags() & Paint.FAKE_BOLD_TEXT_FLAG) != 0;
        view.setTypeface(isBold ? bold(context) : regular(context));
    }

    /** Returns text with the Roboto Regular font, for framework popup menu titles. */
    public static CharSequence span(Context context, CharSequence text) {
        SpannableString spanned = new SpannableString(text);
        spanned.setSpan(new TypefaceSpan(regular(context)), 0, spanned.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return spanned;
    }

    private static final class TypefaceSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        TypefaceSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            paint.setTypeface(typeface);
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(typeface);
        }
    }
}

package com.fastfile.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Small preference wrapper. Every getter reads the current value from memory. */
public final class Prefs {

    private static final String FILE_NAME = "fastfile_prefs";
    private static final String KEY_ROOT = "root_enabled";
    private static final String KEY_HIDDEN = "show_hidden";
    private static final String KEY_FOLDERS_FIRST = "folders_first";
    private static final String KEY_SORT = "sort_mode";
    private static final String KEY_STORAGE_ASKED = "storage_asked";

    public static final int SORT_NAME_ASC = 0;
    public static final int SORT_NAME_DESC = 1;
    public static final int SORT_DATE_NEW = 2;
    public static final int SORT_DATE_OLD = 3;
    public static final int SORT_SIZE_DESC = 4;
    public static final int SORT_SIZE_ASC = 5;
    public static final int SORT_TYPE = 6;

    private final SharedPreferences prefs;

    public Prefs(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
    }

    public boolean isRootEnabled() {
        return prefs.getBoolean(KEY_ROOT, false);
    }

    public void setRootEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ROOT, enabled).apply();
    }

    public boolean showHidden() {
        return prefs.getBoolean(KEY_HIDDEN, false);
    }

    public void setShowHidden(boolean show) {
        prefs.edit().putBoolean(KEY_HIDDEN, show).apply();
    }

    public boolean foldersFirst() {
        return prefs.getBoolean(KEY_FOLDERS_FIRST, true);
    }

    public void setFoldersFirst(boolean foldersFirst) {
        prefs.edit().putBoolean(KEY_FOLDERS_FIRST, foldersFirst).apply();
    }

    public int sortMode() {
        int mode = prefs.getInt(KEY_SORT, SORT_NAME_ASC);
        if (mode < SORT_NAME_ASC || mode > SORT_TYPE) {
            return SORT_NAME_ASC;
        }
        return mode;
    }

    public void setSortMode(int mode) {
        prefs.edit().putInt(KEY_SORT, mode).apply();
    }

    public boolean wasStorageAsked() {
        return prefs.getBoolean(KEY_STORAGE_ASKED, false);
    }

    public void setStorageAsked(boolean asked) {
        prefs.edit().putBoolean(KEY_STORAGE_ASKED, asked).apply();
    }
}

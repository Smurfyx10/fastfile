package com.fastfile.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main file list for Fastfile. */
public final class MainActivity extends Activity {

    private static final int REQUEST_STORAGE = 41;

    private static final int EMPTY_ACTION_NONE = 0;
    private static final int EMPTY_ACTION_PERMISSION = 1;
    private static final int EMPTY_ACTION_SETTINGS = 2;

    private static final int MENU_NEW_FOLDER = 1;
    private static final int MENU_NEW_FILE = 2;
    private static final int MENU_SORT = 3;
    private static final int MENU_SELECT_ALL = 4;
    private static final int MENU_GO_TO_PATH = 5;
    private static final int MENU_ROOT_FOLDER = 6;
    private static final int MENU_REFRESH = 7;
    private static final int MENU_SETTINGS = 8;

    private static final int SELECT_MENU_RENAME = 1;
    private static final int SELECT_MENU_SHARE = 2;
    private static final int SELECT_MENU_DETAILS = 3;

    private static final String[] SORT_LABELS = {
            "Name (A to Z)", "Name (Z to A)", "Newest first", "Oldest first",
            "Largest first", "Smallest first", "Type"
    };

    private Prefs prefs;
    private FileAdapter adapter;

    private ListView listView;
    private View emptyView;
    private LinearLayout topNormal;
    private LinearLayout topSelection;
    private LinearLayout pathBar;
    private LinearLayout searchBar;
    private LinearLayout clipboardBar;
    private TextView permissionBanner;
    private TextView txtPath;
    private TextView selectionTitle;
    private TextView statusBar;
    private TextView emptyTitle;
    private TextView emptySubtitle;
    private TextView clipboardText;
    private Button emptyAction;
    private Button btnPaste;
    private ImageButton fab;
    private ImageButton btnHome;
    private ImageButton btnUp;
    private ImageButton btnSearch;
    private ImageButton btnMore;
    private ImageButton btnMoreSelection;
    private ImageButton btnClearSearch;
    private ImageButton btnCloseSelection;
    private ImageButton btnCopySelection;
    private ImageButton btnMoveSelection;
    private ImageButton btnDeleteSelection;
    private ImageButton btnCancelClipboard;
    private EditText editSearch;
    private ProgressBar loading;

    private final ArrayList<FileItem> allItems = new ArrayList<>();
    private final HashSet<String> selected = new HashSet<>();
    private final ArrayList<String> backStack = new ArrayList<>();

    private String homeDir;
    private String currentDir;
    private String searchQuery = "";
    private boolean searchOpen;
    private boolean selectionMode;
    private boolean ignoreSearchChanges;
    private int emptyActionMode = EMPTY_ACTION_NONE;
    private ClipboardEntry clipboard;

    private int loadGeneration;
    private ExecutorService loadExecutor;
    private Handler mainHandler;
    private ProgressDialog operationDialog;

    // ------------------------------------------------------------------ lifecycle
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        File external = Environment.getExternalStorageDirectory();
        homeDir = FileUtils.normalize(external != null ? external.getAbsolutePath() : "/");

        setContentView(R.layout.activity_main);
        Fonts.apply(getWindow().getDecorView());
        bindViews();

        boolean restored = savedInstanceState != null;
        if (restored) {
            currentDir = FileUtils.normalize(savedInstanceState.getString("currentDir", homeDir));
            ArrayList<String> savedStack = savedInstanceState.getStringArrayList("backStack");
            if (savedStack != null) {
                backStack.addAll(savedStack);
            }
            ArrayList<String> savedSelected = savedInstanceState.getStringArrayList("selected");
            if (savedSelected != null) {
                selected.addAll(savedSelected);
            }
            selectionMode = !selected.isEmpty();

            String savedQuery = savedInstanceState.getString("searchQuery", "");
            if (savedQuery != null && savedQuery.length() > 0) {
                searchQuery = savedQuery;
                searchOpen = true;
                pathBar.setVisibility(View.GONE);
                searchBar.setVisibility(View.VISIBLE);
                ignoreSearchChanges = true;
                editSearch.setText(savedQuery);
                editSearch.setSelection(editSearch.getText().length());
                ignoreSearchChanges = false;
            }
            String[] savedClipboard = savedInstanceState.getStringArray("clipboard");
            if (savedClipboard != null && savedClipboard.length > 1) {
                ArrayList<String> paths = new ArrayList<>();
                for (int i = 1; i < savedClipboard.length; i++) {
                    paths.add(savedClipboard[i]);
                }
                clipboard = new ClipboardEntry(paths, "move".equals(savedClipboard[0]));
            }
        } else {
            currentDir = homeDir;
        }

        adapter = new FileAdapter(this);
        listView.setAdapter(adapter);
        listView.setEmptyView(emptyView);
        setupListeners();

        loadExecutor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());

        updatePathUi();
        updatePermissionBanner();
        updateClipboardBar();
        updateSelectionUi();

        if (!restored) {
            // Ask once at first start. The banner and the empty state can ask again later.
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (!prefs.isRootEnabled() && !hasStorageAccess()) {
                        requestStorageAccess(false);
                    }
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionBanner();
        loadDirectory(currentDir, false);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("currentDir", currentDir);
        outState.putStringArrayList("backStack", new ArrayList<>(backStack));
        outState.putStringArrayList("selected", new ArrayList<>(selected));
        outState.putString("searchQuery", searchQuery);
        if (clipboard != null) {
            String[] saved = new String[clipboard.paths.size() + 1];
            saved[0] = clipboard.move ? "move" : "copy";
            for (int i = 0; i < clipboard.paths.size(); i++) {
                saved[i + 1] = clipboard.paths.get(i);
            }
            outState.putStringArray("clipboard", saved);
        }
    }

    @Override
    protected void onDestroy() {
        if (loadExecutor != null) {
            loadExecutor.shutdownNow();
        }
        if (operationDialog != null) {
            try {
                operationDialog.dismiss();
            } catch (Exception ignored) {
            }
            operationDialog = null;
        }
        super.onDestroy();
    }

    private void bindViews() {
        listView = (ListView) findViewById(R.id.list);
        emptyView = findViewById(R.id.emptyView);
        emptyTitle = (TextView) findViewById(R.id.emptyTitle);
        emptySubtitle = (TextView) findViewById(R.id.emptySubtitle);
        emptyAction = (Button) findViewById(R.id.emptyAction);
        loading = (ProgressBar) findViewById(R.id.loading);
        topNormal = (LinearLayout) findViewById(R.id.topNormal);
        topSelection = (LinearLayout) findViewById(R.id.topSelection);
        pathBar = (LinearLayout) findViewById(R.id.pathBar);
        searchBar = (LinearLayout) findViewById(R.id.searchBar);
        clipboardBar = (LinearLayout) findViewById(R.id.clipboardBar);
        permissionBanner = (TextView) findViewById(R.id.permissionBanner);
        txtPath = (TextView) findViewById(R.id.txtPath);
        selectionTitle = (TextView) findViewById(R.id.selectionTitle);
        statusBar = (TextView) findViewById(R.id.statusBar);
        clipboardText = (TextView) findViewById(R.id.clipboardText);
        btnPaste = (Button) findViewById(R.id.btnPaste);
        fab = (ImageButton) findViewById(R.id.fab);
        btnHome = (ImageButton) findViewById(R.id.btnHome);
        btnUp = (ImageButton) findViewById(R.id.btnUp);
        btnSearch = (ImageButton) findViewById(R.id.btnSearch);
        btnMore = (ImageButton) findViewById(R.id.btnMore);
        btnMoreSelection = (ImageButton) findViewById(R.id.btnMoreSelection);
        btnClearSearch = (ImageButton) findViewById(R.id.btnClearSearch);
        btnCloseSelection = (ImageButton) findViewById(R.id.btnCloseSelection);
        btnCopySelection = (ImageButton) findViewById(R.id.btnCopySelection);
        btnMoveSelection = (ImageButton) findViewById(R.id.btnMoveSelection);
        btnDeleteSelection = (ImageButton) findViewById(R.id.btnDeleteSelection);
        btnCancelClipboard = (ImageButton) findViewById(R.id.btnCancelClipboard);
        editSearch = (EditText) findViewById(R.id.editSearch);
    }

    // ------------------------------------------------------------------ listeners
    private void setupListeners() {
        btnSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSearch();
            }
        });
        btnMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMainMenu();
            }
        });
        btnHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDirectory(homeDir, true);
            }
        });
        btnUp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String parent = FileUtils.parentOf(currentDir);
                if (!parent.equals(currentDir)) {
                    openDirectory(parent, true);
                }
            }
        });
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddMenu();
            }
        });

        btnCloseSelection.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitSelection();
            }
        });
        btnCopySelection.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginClipboard(false);
            }
        });
        btnMoveSelection.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginClipboard(true);
            }
        });
        btnDeleteSelection.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete();
            }
        });
        btnMoreSelection.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSelectionMenu();
            }
        });

        btnPaste.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                beginPaste();
            }
        });
        btnCancelClipboard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clipboard = null;
                updateClipboardBar();
            }
        });

        permissionBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestStorageAccess(true);
            }
        });
        emptyAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (emptyActionMode == EMPTY_ACTION_PERMISSION) {
                    requestStorageAccess(true);
                } else if (emptyActionMode == EMPTY_ACTION_SETTINGS) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                }
            }
        });

        listView.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                FileItem item = adapter.getItem(position);
                if (selectionMode) {
                    toggleSelection(item.path);
                } else if (item.directory) {
                    openDirectory(item.path, true);
                } else {
                    openFile(item);
                }
            }
        });
        listView.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                FileItem item = adapter.getItem(position);
                if (!selectionMode) {
                    enterSelection(item.path);
                } else {
                    toggleSelection(item.path);
                }
                return true;
            }
        });

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (ignoreSearchChanges || selectionMode) {
                    return;
                }
                searchQuery = s.toString().trim();
                applyFilterAndSort();
            }
        });
        btnClearSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selectionMode) {
                    return;
                }
                ignoreSearchChanges = true;
                editSearch.setText("");
                ignoreSearchChanges = false;
                searchQuery = "";
                applyFilterAndSort();
                editSearch.requestFocus();
            }
        });
    }

    // ------------------------------------------------------------------ search bar
    private void openSearch() {
        if (searchOpen) {
            return;
        }
        searchOpen = true;
        pathBar.setVisibility(View.GONE);
        searchBar.setVisibility(View.VISIBLE);
        editSearch.setEnabled(true);
        editSearch.requestFocus();
        showKeyboard(editSearch);
    }

    private void closeSearch() {
        if (!searchOpen) {
            return;
        }
        resetSearchUi();
        applyFilterAndSort();
    }

    private void resetSearchUi() {
        ignoreSearchChanges = true;
        editSearch.setText("");
        ignoreSearchChanges = false;
        searchQuery = "";
        searchOpen = false;
        searchBar.setVisibility(View.GONE);
        pathBar.setVisibility(View.VISIBLE);
        editSearch.setEnabled(!selectionMode);
        hideKeyboard();
    }

    private void showKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) {
            focus = pathBar;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && focus != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    // ------------------------------------------------------------------ directory loading
    private void openDirectory(final String dir, final boolean addToBackStack) {
        if (searchOpen) {
            resetSearchUi();
        }
        if (selectionMode) {
            selectionMode = false;
            selected.clear();
            updateSelectionUi();
        }
        hideKeyboard();
        loadDirectory(FileUtils.normalize(dir), addToBackStack);
    }

    private void loadDirectory(final String dir, final boolean addToBackStack) {
        final String target = FileUtils.normalize(dir);
        if (addToBackStack && currentDir != null && !currentDir.equals(target)) {
            backStack.add(currentDir);
            if (backStack.size() > 100) {
                backStack.remove(0);
            }
        }
        currentDir = target;
        updatePathUi();

        final int generation = ++loadGeneration;
        loading.setVisibility(View.VISIBLE);
        if (adapter.getCount() == 0) {
            setEmpty("Loading\u2026", "", EMPTY_ACTION_NONE);
        }
        final boolean useRoot = prefs.isRootEnabled();

        loadExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final FileSystem.ListResult result = FileSystem.list(target, useRoot);
                if (mainHandler == null) {
                    return;
                }
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != loadGeneration || isFinishing()) {
                            return;
                        }
                        loading.setVisibility(View.GONE);
                        applyListResult(result, useRoot);
                    }
                });
            }
        });
    }

    private void applyListResult(FileSystem.ListResult result, boolean useRoot) {
        if (result.error != null) {
            allItems.clear();
            if (selectionMode) {
                selectionMode = false;
                selected.clear();
            }
            adapter.setSelection(selected, false);
            adapter.setItems(new ArrayList<FileItem>());
            updateSelectionUi();

            String title = "Can't open this folder";
            String subtitle = result.error;
            int action = EMPTY_ACTION_NONE;
            if (!useRoot && !hasStorageAccess()) {
                title = "Storage access needed";
                subtitle = "Allow access so Fastfile can read your files.";
                action = EMPTY_ACTION_PERMISSION;
            } else if (!useRoot) {
                String lower = subtitle == null ? "" : subtitle.toLowerCase(Locale.US);
                if (lower.contains("cannot read") || lower.contains("permission") || lower.contains("denied")) {
                    action = EMPTY_ACTION_SETTINGS;
                }
            }
            setEmpty(title, subtitle, action);
            updateStatus();
            return;
        }

        allItems.clear();
        if (result.items != null) {
            allItems.addAll(result.items);
        }
        applyFilterAndSort();
    }

    private void applyFilterAndSort() {
        String query = searchQuery.toLowerCase(Locale.US);
        boolean showHidden = prefs.showHidden();
        ArrayList<FileItem> filtered = new ArrayList<>();
        for (FileItem item : allItems) {
            if (!showHidden && item.name.startsWith(".")) {
                continue;
            }
            if (query.length() > 0 && !item.name.toLowerCase(Locale.US).contains(query)) {
                continue;
            }
            filtered.add(item);
        }

        final int sortMode = prefs.sortMode();
        final boolean foldersFirst = prefs.foldersFirst();
        Collections.sort(filtered, new Comparator<FileItem>() {
            @Override
            public int compare(FileItem a, FileItem b) {
                return compareItems(a, b, sortMode, foldersFirst);
            }
        });

        if (!selected.isEmpty()) {
            HashSet<String> available = new HashSet<>();
            for (FileItem item : filtered) {
                available.add(item.path);
            }
            Iterator<String> iterator = selected.iterator();
            while (iterator.hasNext()) {
                if (!available.contains(iterator.next())) {
                    iterator.remove();
                }
            }
            if (selected.isEmpty()) {
                selectionMode = false;
            }
        }

        adapter.setSelection(selected, selectionMode);
        adapter.setItems(filtered);
        updateEmptyForList();
        updateSelectionUi();
        updateStatus();
    }

    private static int compareItems(FileItem a, FileItem b, int sortMode, boolean foldersFirst) {
        if (a.directory != b.directory && foldersFirst) {
            return a.directory ? -1 : 1;
        }
        int compare = 0;
        switch (sortMode) {
            case Prefs.SORT_NAME_DESC:
                compare = b.name.compareToIgnoreCase(a.name);
                break;
            case Prefs.SORT_DATE_NEW:
                compare = compareLong(b.lastModified, a.lastModified);
                break;
            case Prefs.SORT_DATE_OLD:
                compare = compareLong(a.lastModified, b.lastModified);
                break;
            case Prefs.SORT_SIZE_DESC:
                compare = compareLong(b.size, a.size);
                break;
            case Prefs.SORT_SIZE_ASC:
                compare = compareLong(a.size, b.size);
                break;
            case Prefs.SORT_TYPE:
                compare = FileUtils.sortRank(a) - FileUtils.sortRank(b);
                break;
            default:
                compare = a.name.compareToIgnoreCase(b.name);
                break;
        }
        if (compare == 0) {
            compare = a.name.compareToIgnoreCase(b.name);
        }
        return compare;
    }

    private static int compareLong(long a, long b) {
        if (a < b) {
            return -1;
        }
        if (a > b) {
            return 1;
        }
        return 0;
    }

    private void updateEmptyForList() {
        if (adapter.getCount() > 0) {
            return;
        }
        if (searchQuery.length() > 0) {
            setEmpty("No matches", "No files or folders match \"" + searchQuery + "\".", EMPTY_ACTION_NONE);
        } else if (allItems.size() > 0 && !prefs.showHidden()) {
            setEmpty("Only hidden items are here",
                    "Turn on Show hidden files in Settings to see them.",
                    EMPTY_ACTION_SETTINGS);
        } else {
            setEmpty(getString(R.string.empty_title), getString(R.string.empty_subtitle), EMPTY_ACTION_NONE);
        }
    }

    private void setEmpty(String title, String subtitle, int actionMode) {
        emptyActionMode = actionMode;
        emptyTitle.setText(title);
        emptySubtitle.setText(subtitle == null ? "" : subtitle);
        emptySubtitle.setVisibility(subtitle == null || subtitle.length() == 0 ? View.GONE : View.VISIBLE);
        if (actionMode == EMPTY_ACTION_PERMISSION) {
            emptyAction.setText("Allow access");
            emptyAction.setVisibility(View.VISIBLE);
        } else if (actionMode == EMPTY_ACTION_SETTINGS) {
            emptyAction.setText("Open settings");
            emptyAction.setVisibility(View.VISIBLE);
        } else {
            emptyAction.setVisibility(View.GONE);
        }
    }

    private void updatePathUi() {
        txtPath.setText(currentDir);
        boolean atRoot = "/".equals(currentDir);
        btnUp.setEnabled(!atRoot);
        btnUp.setAlpha(atRoot ? 0.35f : 1.0f);
    }

    private void updateStatus() {
        int count = adapter.getCount();
        StringBuilder builder = new StringBuilder();
        builder.append(count).append(count == 1 ? " item" : " items");
        long free = FileUtils.freeSpace(currentDir);
        if (free < 0) {
            free = FileUtils.freeSpace(homeDir);
        }
        if (free >= 0) {
            builder.append("  \u2022  ").append(FileUtils.formatSize(free)).append(" free");
        }
        if (selectionMode && !selected.isEmpty()) {
            builder.append("  \u2022  ").append(selected.size()).append(" selected");
        }
        statusBar.setText(builder.toString());
    }

    // ------------------------------------------------------------------ selection and clipboard
    private void updateSelectionUi() {
        if (selectionMode && selected.isEmpty()) {
            selectionMode = false;
        }
        topNormal.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        topSelection.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        fab.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        selectionTitle.setText(selected.size() + " selected");
        editSearch.setEnabled(!selectionMode);
        adapter.setSelection(selected, selectionMode);
    }

    private void enterSelection(String path) {
        selectionMode = true;
        selected.clear();
        selected.add(path);
        hideKeyboard();
        updateSelectionUi();
        updateStatus();
    }

    private void toggleSelection(String path) {
        if (!selected.remove(path)) {
            selected.add(path);
        }
        if (selected.isEmpty()) {
            selectionMode = false;
        }
        updateSelectionUi();
        updateStatus();
    }

    private void exitSelection() {
        selectionMode = false;
        selected.clear();
        updateSelectionUi();
        updateStatus();
    }

    private void selectAll() {
        if (adapter.getCount() == 0) {
            toast("There is nothing to select.");
            return;
        }
        selectionMode = true;
        selected.clear();
        for (int i = 0; i < adapter.getCount(); i++) {
            selected.add(adapter.getItem(i).path);
        }
        hideKeyboard();
        updateSelectionUi();
        updateStatus();
    }

    private void beginClipboard(boolean move) {
        if (selected.isEmpty()) {
            return;
        }
        ArrayList<String> paths = new ArrayList<>(selected);
        Collections.sort(paths, String.CASE_INSENSITIVE_ORDER);
        clipboard = new ClipboardEntry(paths, move);
        selectionMode = false;
        selected.clear();
        updateSelectionUi();
        updateClipboardBar();
        int count = paths.size();
        toast((count == 1 ? "1 item " : count + " items ") + (move ? "cut" : "copied")
                + ". Open a folder and tap Paste.");
    }

    private void updateClipboardBar() {
        if (clipboard == null || clipboard.paths.isEmpty()) {
            clipboard = null;
            clipboardBar.setVisibility(View.GONE);
            return;
        }
        clipboardBar.setVisibility(View.VISIBLE);
        int count = clipboard.paths.size();
        clipboardText.setText(count + (count == 1 ? " item " : " items ") + (clipboard.move ? "cut" : "copied"));
    }

    private void beginPaste() {
        if (clipboard == null || clipboard.paths.isEmpty()) {
            updateClipboardBar();
            return;
        }
        final ClipboardEntry entry = clipboard;
        final String destDir = currentDir;
        final boolean root = prefs.isRootEnabled();

        for (String src : entry.paths) {
            if (FileSystem.isDirectory(src, root) && FileUtils.isUnderOrSame(destDir, src)) {
                showAlert("Cannot paste here", "You cannot copy or move a folder into itself.");
                return;
            }
        }
        resolvePaste(new ArrayList<>(entry.paths), 0, new ArrayList<PasteItem>(), false, entry, destDir, root);
    }

    private void resolvePaste(final List<String> sources, final int index, final ArrayList<PasteItem> plan,
                              final boolean skippedMissing, final ClipboardEntry entry,
                              final String destDir, final boolean root) {
        if (index >= sources.size()) {
            finishPastePlan(plan, skippedMissing, entry, destDir, root);
            return;
        }
        final String src = sources.get(index);
        final String name = FileUtils.nameOf(src);
        if (!FileSystem.exists(src, root)) {
            resolvePaste(sources, index + 1, plan, true, entry, destDir, root);
            return;
        }

        final String target = FileUtils.join(destDir, name);
        if (src.equals(target)) {
            if (!entry.move) {
                String unique = FileSystem.uniquePath(root, destDir, name, FileSystem.isDirectory(src, root));
                plan.add(new PasteItem(src, unique));
            }
            resolvePaste(sources, index + 1, plan, skippedMissing, entry, destDir, root);
            return;
        }

        if (FileSystem.exists(target, root)) {
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("File already exists")
                    .setMessage("\"" + name + "\" already exists in this folder.")
                    .setPositiveButton("Replace", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            plan.add(new PasteItem(src, target));
                            resolvePaste(sources, index + 1, plan, skippedMissing, entry, destDir, root);
                        }
                    })
                    .setNeutralButton("Keep both", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            String unique = FileSystem.uniquePath(root, destDir, name, FileSystem.isDirectory(src, root));
                            plan.add(new PasteItem(src, unique));
                            resolvePaste(sources, index + 1, plan, skippedMissing, entry, destDir, root);
                        }
                    })
                    .setNegativeButton("Skip", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            resolvePaste(sources, index + 1, plan, skippedMissing, entry, destDir, root);
                        }
                    })
                    .setCancelable(true)
                    .create();
            dialog.show();
            Fonts.apply(dialog);
            return;
        }

        plan.add(new PasteItem(src, target));
        resolvePaste(sources, index + 1, plan, skippedMissing, entry, destDir, root);
    }

    private void finishPastePlan(final ArrayList<PasteItem> plan, boolean skippedMissing,
                                 final ClipboardEntry entry, String destDir, final boolean root) {
        if (plan.isEmpty()) {
            if (skippedMissing) {
                clipboard = null;
                updateClipboardBar();
                toast("The copied items no longer exist.");
            } else if (entry.move) {
                toast("Nothing to move. The items are already in this folder.");
            } else {
                toast("Nothing to paste.");
            }
            return;
        }
        if (skippedMissing) {
            toast("Some items no longer exist and were skipped.");
        }
        final boolean move = entry.move;
        runOperation(move ? "Moving" : "Copying", new OperationJob() {
            @Override
            public OpResult run(final ProgressSink sink) {
                FileSystem.Progress fileProgress = new FileSystem.Progress() {
                    @Override
                    public void onProgress(String message) {
                        sink.update(message);
                    }
                };
                int done = 0;
                for (PasteItem item : plan) {
                    String itemName = FileUtils.nameOf(item.src);
                    sink.update((move ? "Moving " : "Copying ") + itemName);
                    if (FileSystem.exists(item.dst, root)) {
                        FileSystem.Result removed = FileSystem.delete(item.dst, root);
                        if (!removed.ok) {
                            return OpResult.fail("Could not replace " + itemName + ": " + removed.error + doneSuffix(done));
                        }
                    }
                    FileSystem.Result result = move
                            ? FileSystem.move(item.src, item.dst, root, fileProgress)
                            : FileSystem.copy(item.src, item.dst, root, fileProgress);
                    if (!result.ok) {
                        if (!move) {
                            FileSystem.delete(item.dst, root);
                        }
                        return OpResult.fail("Could not " + (move ? "move " : "copy ") + itemName + ": "
                                + result.error + doneSuffix(done));
                    }
                    done++;
                }
                return OpResult.ok((move ? "Moved " : "Copied ") + done + (done == 1 ? " item." : " items."));
            }
        }, new OperationCallback() {
            @Override
            public void onFinished(OpResult result) {
                if (result.ok) {
                    clipboard = null;
                    updateClipboardBar();
                    selectionMode = false;
                    selected.clear();
                    updateSelectionUi();
                    toast(result.message);
                } else {
                    toastLong(result.message);
                }
                loadDirectory(currentDir, false);
            }
        });
    }

    private void confirmDelete() {
        if (selected.isEmpty()) {
            return;
        }
        final ArrayList<String> paths = new ArrayList<>(selected);
        Collections.sort(paths, String.CASE_INSENSITIVE_ORDER);
        final int count = paths.size();
        final boolean root = prefs.isRootEnabled();
        showDialog(new AlertDialog.Builder(this)
                .setTitle("Delete " + count + (count == 1 ? " item?" : " items?"))
                .setMessage("This cannot be undone.")
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        runDelete(paths, root);
                    }
                })
                .setNegativeButton("Cancel", null));
    }

    private void runDelete(final ArrayList<String> paths, final boolean root) {
        runOperation("Deleting", new OperationJob() {
            @Override
            public OpResult run(ProgressSink sink) {
                int done = 0;
                for (String path : paths) {
                    String itemName = FileUtils.nameOf(path);
                    sink.update("Deleting " + itemName);
                    FileSystem.Result result = FileSystem.delete(path, root);
                    if (!result.ok) {
                        return OpResult.fail("Could not delete " + itemName + ": " + result.error + doneSuffix(done));
                    }
                    done++;
                }
                return OpResult.ok("Deleted " + done + (done == 1 ? " item." : " items."));
            }
        }, new OperationCallback() {
            @Override
            public void onFinished(OpResult result) {
                if (result.ok) {
                    toast(result.message);
                } else {
                    toastLong(result.message);
                }
                if (clipboard != null) {
                    ArrayList<String> remaining = new ArrayList<>();
                    for (String clipboardPath : clipboard.paths) {
                        boolean gone = false;
                        for (String deletedPath : paths) {
                            if (FileUtils.isUnderOrSame(clipboardPath, deletedPath)) {
                                gone = true;
                                break;
                            }
                        }
                        if (!gone) {
                            remaining.add(clipboardPath);
                        }
                    }
                    if (remaining.isEmpty()) {
                        clipboard = null;
                    } else {
                        clipboard = new ClipboardEntry(remaining, clipboard.move);
                    }
                    updateClipboardBar();
                }
                selectionMode = false;
                selected.clear();
                updateSelectionUi();
                loadDirectory(currentDir, false);
            }
        });
    }

    // ------------------------------------------------------------------ menus and dialogs
    private void showMainMenu() {
        PopupMenu popup = new PopupMenu(this, btnMore);
        popup.getMenu().add(0, MENU_NEW_FOLDER, 0, Fonts.span(this, "New folder"));
        popup.getMenu().add(0, MENU_NEW_FILE, 1, Fonts.span(this, "New file"));
        popup.getMenu().add(0, MENU_SORT, 2, Fonts.span(this, "Sort by"));
        popup.getMenu().add(0, MENU_SELECT_ALL, 3, Fonts.span(this, "Select all"));
        popup.getMenu().add(0, MENU_GO_TO_PATH, 4, Fonts.span(this, "Go to path"));
        if (prefs.isRootEnabled()) {
            popup.getMenu().add(0, MENU_ROOT_FOLDER, 5, Fonts.span(this, "Root folder"));
        }
        popup.getMenu().add(0, MENU_REFRESH, 6, Fonts.span(this, "Refresh"));
        popup.getMenu().add(0, MENU_SETTINGS, 7, Fonts.span(this, "Settings"));
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                return handleMenuAction(item.getItemId());
            }
        });
        popup.show();
    }

    private void showAddMenu() {
        PopupMenu popup = new PopupMenu(this, fab);
        popup.getMenu().add(0, MENU_NEW_FOLDER, 0, Fonts.span(this, "New folder"));
        popup.getMenu().add(0, MENU_NEW_FILE, 1, Fonts.span(this, "New file"));
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                return handleMenuAction(item.getItemId());
            }
        });
        popup.show();
    }

    private boolean handleMenuAction(int id) {
        switch (id) {
            case MENU_NEW_FOLDER:
                promptNewItem(true);
                return true;
            case MENU_NEW_FILE:
                promptNewItem(false);
                return true;
            case MENU_SORT:
                showSortDialog();
                return true;
            case MENU_SELECT_ALL:
                selectAll();
                return true;
            case MENU_GO_TO_PATH:
                promptGoToPath();
                return true;
            case MENU_ROOT_FOLDER:
                openDirectory("/", true);
                return true;
            case MENU_REFRESH:
                if (searchOpen) {
                    hideKeyboard();
                }
                loadDirectory(currentDir, false);
                return true;
            case MENU_SETTINGS:
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            default:
                return false;
        }
    }

    private void showSelectionMenu() {
        if (selected.isEmpty()) {
            return;
        }
        PopupMenu popup = new PopupMenu(this, btnMoreSelection);
        if (selected.size() == 1) {
            popup.getMenu().add(0, SELECT_MENU_RENAME, 0, Fonts.span(this, "Rename"));
        }
        popup.getMenu().add(0, SELECT_MENU_SHARE, 1, Fonts.span(this, "Share"));
        popup.getMenu().add(0, SELECT_MENU_DETAILS, 2, Fonts.span(this, "Details"));
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case SELECT_MENU_RENAME:
                        promptRename();
                        return true;
                    case SELECT_MENU_SHARE:
                        shareSelected();
                        return true;
                    case SELECT_MENU_DETAILS:
                        showDetails();
                        return true;
                    default:
                        return false;
                }
            }
        });
        popup.show();
    }

    private void showSortDialog() {
        showDialog(new AlertDialog.Builder(this)
                .setTitle("Sort by")
                .setSingleChoiceItems(SORT_LABELS, prefs.sortMode(), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.setSortMode(which);
                        dialog.dismiss();
                        applyFilterAndSort();
                    }
                })
                .setNegativeButton("Cancel", null));
    }

    private void promptGoToPath() {
        showInputDialog("Go to path", currentDir, "Go", new InputHandler() {
            @Override
            public void onInput(String value) {
                String path = value.trim();
                if (!path.startsWith("/")) {
                    toast("Enter a full path that starts with /.");
                    return;
                }
                openDirectory(FileUtils.normalize(path), true);
            }
        });
    }

    private void promptNewItem(final boolean folder) {
        showInputDialog(folder ? "New folder" : "New file", folder ? "New folder" : "New file.txt",
                "Create", new InputHandler() {
                    @Override
                    public void onInput(String value) {
                        String name = value.trim();
                        if (!isValidName(name)) {
                            toast("Enter a valid name. A name cannot be empty, a dot only, or contain /.");
                            return;
                        }
                        startNewItem(folder, FileUtils.join(currentDir, name));
                    }
                });
    }

    private void startNewItem(final boolean folder, final String path) {
        final boolean root = prefs.isRootEnabled();
        runOperation(folder ? "New folder" : "New file", new OperationJob() {
            @Override
            public OpResult run(ProgressSink sink) {
                sink.update(folder ? "Creating folder\u2026" : "Creating file\u2026");
                FileSystem.Result result = folder
                        ? FileSystem.mkdir(path, root)
                        : FileSystem.createFile(path, root);
                if (!result.ok) {
                    return OpResult.fail(result.error);
                }
                return OpResult.ok(folder ? "Folder created." : "File created.");
            }
        }, new OperationCallback() {
            @Override
            public void onFinished(OpResult result) {
                if (result.ok) {
                    toast(result.message);
                    loadDirectory(currentDir, false);
                } else {
                    toastLong("Could not create the item: " + result.message);
                }
            }
        });
    }

    private void promptRename() {
        if (selected.size() != 1) {
            return;
        }
        final String oldPath = selected.iterator().next();
        final String oldName = FileUtils.nameOf(oldPath);
        final String parent = FileUtils.parentOf(oldPath);
        showInputDialog("Rename", oldName, "Rename", new InputHandler() {
            @Override
            public void onInput(String value) {
                final String newName = value.trim();
                if (!isValidName(newName)) {
                    toast("Enter a valid name. A name cannot be empty, a dot only, or contain /.");
                    return;
                }
                if (newName.equals(oldName)) {
                    return;
                }
                final boolean root = prefs.isRootEnabled();
                final String newPath = FileUtils.join(parent, newName);
                if (FileSystem.exists(newPath, root)) {
                    toast("An item with that name already exists.");
                    return;
                }
                startRename(oldPath, newPath, root);
            }
        });
    }

    private void startRename(final String oldPath, final String newPath, final boolean root) {
        runOperation("Renaming", new OperationJob() {
            @Override
            public OpResult run(ProgressSink sink) {
                sink.update("Renaming " + FileUtils.nameOf(oldPath));
                FileSystem.Result result = FileSystem.rename(oldPath, newPath, root);
                if (!result.ok) {
                    return OpResult.fail(result.error);
                }
                return OpResult.ok("Renamed.");
            }
        }, new OperationCallback() {
            @Override
            public void onFinished(OpResult result) {
                if (result.ok) {
                    if (clipboard != null) {
                        ArrayList<String> updated = new ArrayList<>();
                        for (String clipboardPath : clipboard.paths) {
                            if (clipboardPath.equals(oldPath)) {
                                updated.add(newPath);
                            } else if (FileUtils.isUnderOrSame(clipboardPath, oldPath)) {
                                updated.add(newPath + clipboardPath.substring(oldPath.length()));
                            } else {
                                updated.add(clipboardPath);
                            }
                        }
                        clipboard = new ClipboardEntry(updated, clipboard.move);
                        updateClipboardBar();
                    }
                    selectionMode = false;
                    selected.clear();
                    updateSelectionUi();
                    toast(result.message);
                } else {
                    toastLong("Could not rename the item: " + result.message);
                }
                loadDirectory(currentDir, false);
            }
        });
    }

    private static boolean isValidName(String name) {
        return name != null && name.length() > 0 && !".".equals(name) && !"..".equals(name)
                && name.indexOf('/') < 0 && name.indexOf('\0') < 0;
    }

    private void showInputDialog(String title, String initial, String positive, final InputHandler handler) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_input, null);
        final EditText input = (EditText) content.findViewById(R.id.dialogInput);
        input.setText(initial);
        input.setSelection(0, input.getText().length());
        showDialog(new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(content)
                .setPositiveButton(positive, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        handler.onInput(input.getText().toString());
                    }
                })
                .setNegativeButton("Cancel", null));
    }

    // ------------------------------------------------------------------ details, share, open
    private FileItem findItem(String path) {
        for (FileItem item : allItems) {
            if (item.path.equals(path)) {
                return item;
            }
        }
        return null;
    }

    private void showDetails() {
        if (selected.isEmpty()) {
            return;
        }
        StringBuilder builder = new StringBuilder();
        if (selected.size() == 1) {
            FileItem item = findItem(selected.iterator().next());
            if (item == null) {
                toast("The item no longer exists.");
                return;
            }
            builder.append("Name\n").append(item.name).append("\n\n");
            builder.append("Path\n").append(item.path).append("\n\n");
            builder.append("Type\n").append(FileUtils.typeLabel(item)).append("\n\n");
            if (!item.directory) {
                builder.append("Size\n").append(FileUtils.formatSize(item.size)).append("\n\n");
            }
            if (item.dateText != null && item.dateText.length() > 0) {
                builder.append("Modified\n").append(item.dateText).append("\n\n");
            }
            if (item.details != null && item.details.length() > 0) {
                builder.append("Permissions\n").append(item.details).append("\n\n");
            }
            while (builder.length() >= 2 && builder.charAt(builder.length() - 1) == '\n') {
                builder.deleteCharAt(builder.length() - 1);
            }
        } else {
            long total = 0;
            int folders = 0;
            int files = 0;
            for (String path : selected) {
                FileItem item = findItem(path);
                if (item == null) {
                    continue;
                }
                if (item.directory) {
                    folders++;
                } else {
                    files++;
                    total += item.size;
                }
            }
            builder.append(selected.size()).append(" items selected\n\n");
            builder.append(folders).append(folders == 1 ? " folder\n" : " folders\n");
            builder.append(files).append(files == 1 ? " file, " : " files, ");
            builder.append(FileUtils.formatSize(total)).append(" in top-level files");
        }
        showDialog(new AlertDialog.Builder(this)
                .setTitle("Details")
                .setMessage(builder.toString())
                .setPositiveButton("Close", null));
    }

    private void shareSelected() {
        if (selected.isEmpty()) {
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        String commonMime = null;
        boolean sameMime = true;
        for (String path : selected) {
            File file = new File(path);
            if (file.isDirectory()) {
                toast("Folders cannot be shared. Select files only.");
                return;
            }
            if (!file.canRead()) {
                toast("Share works only for files that Fastfile can read. Copy the file to storage first.");
                return;
            }
            String mime = FileUtils.mimeForOpen(file.getName());
            if (commonMime == null) {
                commonMime = mime;
            } else if (!commonMime.equals(mime)) {
                sameMime = false;
            }
            uris.add(FastfileProvider.uriFor(file));
        }
        if (uris.isEmpty()) {
            return;
        }
        Intent intent;
        if (uris.size() == 1) {
            intent = new Intent(Intent.ACTION_SEND);
            intent.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            intent.setType(commonMime == null ? "*/*" : commonMime);
        } else {
            intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            intent.setType(sameMime && commonMime != null ? commonMime : "*/*");
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(intent, "Share with"));
        } catch (ActivityNotFoundException e) {
            toast("No app can share these files.");
        } catch (Exception e) {
            toast("Could not share these files.");
        }
    }

    private void openFile(FileItem item) {
        if (prefs.isRootEnabled() && !new File(item.path).canRead()) {
            toast("Fastfile cannot open a file that needs root. Copy it to storage first.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(FastfileProvider.uriFor(new File(item.path)), FileUtils.mimeForOpen(item.name));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast("No app can open this file.");
        } catch (Exception e) {
            toast("Could not open this file.");
        }
    }

    // ------------------------------------------------------------------ storage permission
    private boolean hasStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void updatePermissionBanner() {
        permissionBanner.setVisibility(!prefs.isRootEnabled() && !hasStorageAccess() ? View.VISIBLE : View.GONE);
    }

    private void requestStorageAccess(boolean userInitiated) {
        if (hasStorageAccess()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception second) {
                    toastLong("Open Settings and allow storage access for Fastfile.");
                }
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            boolean asked = prefs.wasStorageAsked();
            if (userInitiated && asked
                    && !shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                try {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    toastLong("Open Settings and allow storage access for Fastfile.");
                }
            } else {
                prefs.setStorageAsked(true);
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, REQUEST_STORAGE);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_STORAGE) {
            updatePermissionBanner();
            if (hasStorageAccess()) {
                toast("Storage access granted.");
            }
            loadDirectory(currentDir, false);
        }
    }

    // ------------------------------------------------------------------ background operations
    private void runOperation(String title, OperationJob job, OperationCallback callback) {
        new OperationTask(title, job, callback).execute();
    }

    private static String doneSuffix(int done) {
        if (done <= 0) {
            return "";
        }
        return " (" + done + (done == 1 ? " item was" : " items were") + " completed before the error.)";
    }

    private interface ProgressSink {
        void update(String message);
    }

    private interface OperationJob {
        OpResult run(ProgressSink sink);
    }

    private interface OperationCallback {
        void onFinished(OpResult result);
    }

    private interface InputHandler {
        void onInput(String value);
    }

    private static final class OpResult {
        final boolean ok;
        final String message;

        private OpResult(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }

        static OpResult ok(String message) {
            return new OpResult(true, message);
        }

        static OpResult fail(String message) {
            return new OpResult(false, message == null ? "Unknown error." : message);
        }
    }

    private final class OperationTask extends AsyncTask<Void, String, OpResult> {
        private final String title;
        private final OperationJob job;
        private final OperationCallback callback;
        private ProgressDialog dialog;

        OperationTask(String title, OperationJob job, OperationCallback callback) {
            this.title = title;
            this.job = job;
            this.callback = callback;
        }

        @Override
        protected void onPreExecute() {
            dialog = new ProgressDialog(MainActivity.this);
            dialog.setTitle(title);
            dialog.setMessage("Preparing\u2026");
            dialog.setIndeterminate(true);
            dialog.setCancelable(false);
            dialog.setCanceledOnTouchOutside(false);
            dialog.show();
            Fonts.apply(dialog);
            operationDialog = dialog;
        }

        @Override
        protected OpResult doInBackground(Void... params) {
            try {
                return job.run(new ProgressSink() {
                    @Override
                    public void update(String message) {
                        publishProgress(message);
                    }
                });
            } catch (Throwable t) {
                String message = t.getMessage();
                if (message == null || message.length() == 0) {
                    message = t.toString();
                }
                return OpResult.fail(message);
            }
        }

        @Override
        protected void onProgressUpdate(String... values) {
            if (dialog != null && dialog.isShowing() && values != null && values.length > 0) {
                dialog.setMessage(values[0]);
            }
        }

        @Override
        protected void onPostExecute(OpResult result) {
            if (dialog != null) {
                try {
                    dialog.dismiss();
                } catch (Exception ignored) {
                }
            }
            if (operationDialog == dialog) {
                operationDialog = null;
            }
            if (isFinishing()) {
                return;
            }
            callback.onFinished(result);
        }
    }

    private static final class ClipboardEntry {
        final ArrayList<String> paths;
        final boolean move;

        ClipboardEntry(ArrayList<String> paths, boolean move) {
            this.paths = paths;
            this.move = move;
        }
    }

    private static final class PasteItem {
        final String src;
        final String dst;

        PasteItem(String src, String dst) {
            this.src = src;
            this.dst = dst;
        }
    }

    // ------------------------------------------------------------------ small helpers
    private AlertDialog showDialog(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.create();
        dialog.show();
        Fonts.apply(dialog);
        return dialog;
    }

    private void showAlert(String title, String message) {
        showDialog(new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null));
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void toastLong(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onBackPressed() {
        if (selectionMode) {
            exitSelection();
            return;
        }
        if (searchOpen) {
            closeSearch();
            return;
        }
        if (!backStack.isEmpty()) {
            String previous = null;
            boolean useRoot = prefs.isRootEnabled();
            while (!backStack.isEmpty()) {
                String candidate = backStack.remove(backStack.size() - 1);
                if (FileSystem.exists(candidate, useRoot)) {
                    previous = candidate;
                    break;
                }
            }
            if (previous != null) {
                loadDirectory(previous, false);
                return;
            }
        }
        if ("/".equals(currentDir) || currentDir.equals(homeDir)) {
            super.onBackPressed();
            return;
        }
        if (FileUtils.isUnderOrSame(currentDir, homeDir)) {
            loadDirectory(FileUtils.parentOf(currentDir), false);
            return;
        }
        loadDirectory(homeDir, false);
    }
}

package com.fastfile.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Settings screen. The root switch checks for root as soon as it is turned on. */
public final class SettingsActivity extends Activity {

    private Prefs prefs;
    private Switch switchRoot;
    private Switch switchHidden;
    private Switch switchFoldersFirst;
    private TextView txtRootSummary;
    private ProgressBar rootProgress;
    private View rowRoot;
    private View rowHidden;
    private View rowFoldersFirst;
    private boolean suppressRootListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Fonts.apply(getWindow().getDecorView());
        prefs = new Prefs(this);

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        rowRoot = findViewById(R.id.rowRoot);
        switchRoot = (Switch) findViewById(R.id.switchRoot);
        switchHidden = (Switch) findViewById(R.id.switchHidden);
        switchFoldersFirst = (Switch) findViewById(R.id.switchFoldersFirst);
        txtRootSummary = (TextView) findViewById(R.id.txtRootSummary);
        rootProgress = (ProgressBar) findViewById(R.id.rootProgress);
        rowHidden = findViewById(R.id.rowHidden);
        rowFoldersFirst = findViewById(R.id.rowFoldersFirst);

        // Root access.
        switchRoot.setChecked(prefs.isRootEnabled());
        txtRootSummary.setText(prefs.isRootEnabled() ? R.string.root_summary_on : R.string.root_summary_off);
        switchRoot.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (!suppressRootListener) {
                    onRootToggled(isChecked);
                }
            }
        });
        rowRoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (switchRoot.isEnabled()) {
                    switchRoot.toggle();
                }
            }
        });

        // Hidden files.
        switchHidden.setChecked(prefs.showHidden());
        switchHidden.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.setShowHidden(isChecked);
            }
        });
        rowHidden.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchHidden.toggle();
            }
        });

        // Folders first.
        switchFoldersFirst.setChecked(prefs.foldersFirst());
        switchFoldersFirst.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.setFoldersFirst(isChecked);
            }
        });
        rowFoldersFirst.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchFoldersFirst.toggle();
            }
        });
    }

    private void onRootToggled(boolean enabled) {
        if (!enabled) {
            prefs.setRootEnabled(false);
            txtRootSummary.setText(R.string.root_summary_off);
            return;
        }

        setRootBusy(true);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean granted = FileSystem.isRootAvailable(60);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        suppressRootListener = true;
                        switchRoot.setChecked(granted);
                        suppressRootListener = false;
                        prefs.setRootEnabled(granted);
                        setRootBusy(false);
                        txtRootSummary.setText(granted ? R.string.root_summary_on : R.string.root_summary_off);
                        if (granted) {
                            Toast.makeText(SettingsActivity.this,
                                    "Root access is on. Open the main menu and tap Root folder.",
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(SettingsActivity.this,
                                    "Root access was not granted. Make sure su works on this device.",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }, "fastfile-root-check").start();
    }

    private void setRootBusy(boolean busy) {
        switchRoot.setEnabled(!busy);
        rowRoot.setEnabled(!busy);
        rootProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            txtRootSummary.setText("Requesting root access. Check the root manager prompt.");
        }
    }
}

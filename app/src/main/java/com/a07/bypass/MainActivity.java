package com.a07.bypass;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG_DARK = Color.parseColor("#0E0E10");
    private static final int CARD_DARK = Color.parseColor("#18181C");
    private static final int STROKE_DARK = Color.parseColor("#27272A");
    private static final int STROKE_CHIP = Color.parseColor("#3F3F46");
    private static final int GREEN = Color.parseColor("#22C55E");
    private static final int GREEN_TEXT = Color.parseColor("#052E16");
    private static final int RED = Color.parseColor("#DC2626");
    private static final int AMBER = Color.parseColor("#F59E0B");
    private static final int AMBER_TEXT = Color.parseColor("#451A03");
    private static final int BTN_DARK = Color.parseColor("#27272A");
    private static final int TEXT_MAIN = Color.parseColor("#F4F4F5");
    private static final int TEXT_MUTED = Color.parseColor("#A1A1AA");

    private static final int[] ICL_OPTIONS_5V = {2000000, 2500000, 3000000};
    private static final String[] ICL_LABELS_5V = {"2.0 A\n~10W", "2.5 A\n~12.5W", "3.0 A\n~15W"};

    private static final int[] ICL_OPTIONS_HV = {1000000, 1500000, 2000000};
    private static final String[] ICL_LABELS_HV = {"1.0 A\n~9W", "1.5 A\n~13.5W", "2.0 A\n~18W"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean isBusy = false;
    private volatile boolean isRefreshing = false;
    private volatile boolean lastRootGranted = false;
    private volatile boolean lastBypassOn = false;
    private volatile String lastCfgMode = BypassStatus.MODE_5V;
    private volatile int lastCfgIclUa = BypassStatus.DEFAULT_ICL_UA;
    private volatile String lastHvDisable = "1";

    private TextView tvBadge;
    private TextView tvHeroSub;
    private TextView tvHeroWarn;
    private TextView tvProfileHint;
    private TextView tvMetrics;
    private Button btnToggle;
    private Button btnVolt5v;
    private Button btnVoltHv;
    private final Button[] btnIcl = new Button[3];
    private Button btnAddTile;
    private Button btnInstallScript;
    private Button btnRefresh;
    private Toast activeToast;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!isBusy && !isRefreshing) {
                refreshStatus();
            }
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureSystemBars();
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isBusy) {
            refreshStatus();
        }
        handler.removeCallbacks(pollTask);
        handler.postDelayed(pollTask, 3000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(pollTask);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (activeToast != null) {
            activeToast.cancel();
            activeToast = null;
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    private void configureSystemBars() {
        Window window = getWindow();
        if (window == null) return;
        window.setStatusBarColor(BG_DARK);
        window.setNavigationBarColor(BG_DARK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            View decor = window.getDecorView();
            decor.post(() -> {
                if (!isUiAlive()) return;
                WindowInsetsController ctrl = window.getInsetsController();
                if (ctrl != null) {
                    ctrl.setSystemBarsAppearance(0,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
            });
        } else {
            int flags = window.getDecorView().getSystemUiVisibility();
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG_DARK);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int padH = dp(20);
        final int padTop = dp(24);
        final int padBottom = dp(28);
        root.setPadding(padH, padTop, padH, padBottom);

        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            int leftInset;
            int rightInset;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                topInset = bars.top;
                bottomInset = bars.bottom;
                leftInset = bars.left;
                rightInset = bars.right;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
                leftInset = insets.getSystemWindowInsetLeft();
                rightInset = insets.getSystemWindowInsetRight();
            }
            root.setPadding(padH + leftInset, padTop + topInset, padH + rightInset, padBottom + bottomInset);
            return insets;
        });

        TextView title = new TextView(this);
        title.setText("Bypass Charging A07");
        title.setTextColor(TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("UPM6922P \u2022 Smart Charging Control v1.3");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        LinearLayout statusCard = makeCard();
        statusCard.setGravity(Gravity.CENTER_HORIZONTAL);
        statusCard.setPadding(dp(20), dp(22), dp(20), dp(22));

        tvBadge = new TextView(this);
        tvBadge.setText("LOADING...");
        tvBadge.setTextColor(TEXT_MAIN);
        tvBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        tvBadge.setTypeface(Typeface.DEFAULT_BOLD);
        tvBadge.setGravity(Gravity.CENTER);
        statusCard.addView(tvBadge);

        tvHeroSub = new TextView(this);
        tvHeroSub.setText("Reading charger sensors...");
        tvHeroSub.setTextColor(TEXT_MUTED);
        tvHeroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvHeroSub.setGravity(Gravity.CENTER);
        tvHeroSub.setPadding(0, dp(8), 0, 0);
        statusCard.addView(tvHeroSub);

        tvHeroWarn = new TextView(this);
        tvHeroWarn.setText("");
        tvHeroWarn.setTextColor(AMBER);
        tvHeroWarn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvHeroWarn.setTypeface(Typeface.DEFAULT_BOLD);
        tvHeroWarn.setGravity(Gravity.CENTER);
        tvHeroWarn.setPadding(0, dp(8), 0, 0);
        tvHeroWarn.setVisibility(View.GONE);
        statusCard.addView(tvHeroWarn);

        root.addView(statusCard, withBottomMargin(dp(14)));

        btnToggle = makeButton("ENABLE BYPASS", GREEN, GREEN_TEXT);
        btnToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btnToggle.setTypeface(Typeface.DEFAULT_BOLD);
        btnToggle.setOnClickListener(v -> toggleBypass());
        root.addView(btnToggle, withBottomMargin(dp(14), dp(54)));

        LinearLayout profileCard = makeCard();
        TextView voltTitle = new TextView(this);
        voltTitle.setText("VOLTAGE & CURRENT PROFILE");
        voltTitle.setTextColor(TEXT_MUTED);
        voltTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        voltTitle.setTypeface(Typeface.DEFAULT_BOLD);
        voltTitle.setPadding(0, 0, 0, dp(10));
        profileCard.addView(voltTitle);

        LinearLayout voltRow = new LinearLayout(this);
        voltRow.setOrientation(LinearLayout.HORIZONTAL);

        btnVolt5v = makeChipButton("5V (Safe)");
        btnVolt5v.setOnClickListener(v -> onVoltageSelected(BypassStatus.MODE_5V));
        LinearLayout.LayoutParams lpVLeft = new LinearLayout.LayoutParams(0, dp(44), 1.0f);
        lpVLeft.rightMargin = dp(5);
        voltRow.addView(btnVolt5v, lpVLeft);

        btnVoltHv = makeChipButton("9V / Auto (Exp)");
        btnVoltHv.setOnClickListener(v -> onVoltageSelected(BypassStatus.MODE_HV));
        LinearLayout.LayoutParams lpVRight = new LinearLayout.LayoutParams(0, dp(44), 1.0f);
        lpVRight.leftMargin = dp(5);
        voltRow.addView(btnVoltHv, lpVRight);

        profileCard.addView(voltRow, withBottomMargin(dp(10)));

        LinearLayout iclRow = new LinearLayout(this);
        iclRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int slot = i;
            btnIcl[i] = makeChipButton(ICL_LABELS_5V[i]);
            btnIcl[i].setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btnIcl[i].setLineSpacing(dp(1), 1.0f);
            btnIcl[i].setOnClickListener(v -> onCurrentSlotSelected(slot));
            LinearLayout.LayoutParams lpIcl = new LinearLayout.LayoutParams(0, dp(52), 1.0f);
            if (i > 0) lpIcl.leftMargin = dp(4);
            if (i < 2) lpIcl.rightMargin = dp(4);
            iclRow.addView(btnIcl[i], lpIcl);
        }
        profileCard.addView(iclRow, withBottomMargin(dp(10)));

        tvProfileHint = new TextView(this);
        tvProfileHint.setText("Forces 5V (hv_disable=1) \u2022 Verified on A07");
        tvProfileHint.setTextColor(TEXT_MUTED);
        tvProfileHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvProfileHint.setLineSpacing(dp(2), 1.0f);
        profileCard.addView(tvProfileHint);

        root.addView(profileCard, withBottomMargin(dp(14)));

        LinearLayout detailCard = makeCard();
        TextView detailTitle = new TextView(this);
        detailTitle.setText("SENSOR STATUS");
        detailTitle.setTextColor(TEXT_MUTED);
        detailTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        detailTitle.setTypeface(Typeface.DEFAULT_BOLD);
        detailTitle.setPadding(0, 0, 0, dp(10));
        detailCard.addView(detailTitle);

        tvMetrics = new TextView(this);
        tvMetrics.setText("-");
        tvMetrics.setTextColor(TEXT_MAIN);
        tvMetrics.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvMetrics.setTypeface(Typeface.MONOSPACE);
        tvMetrics.setLineSpacing(dp(4), 1.0f);
        detailCard.addView(tvMetrics);
        root.addView(detailCard, withBottomMargin(dp(14)));

        btnAddTile = makeButton("ADD TO QUICK SETTINGS", BTN_DARK, TEXT_MAIN);
        btnAddTile.setOnClickListener(v -> requestAddQsTile());
        root.addView(btnAddTile, withBottomMargin(dp(10), dp(48)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        btnInstallScript = makeButton("REINSTALL bp.sh", BTN_DARK, TEXT_MAIN);
        btnInstallScript.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnInstallScript.setOnClickListener(v -> installScriptAction());
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(
                0, dp(46), 1.0f);
        lpLeft.rightMargin = dp(6);
        row.addView(btnInstallScript, lpLeft);

        btnRefresh = makeButton("REFRESH", BTN_DARK, TEXT_MAIN);
        btnRefresh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btnRefresh.setOnClickListener(v -> refreshStatus());
        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(
                0, dp(46), 1.0f);
        lpRight.leftMargin = dp(6);
        row.addView(btnRefresh, lpRight);

        root.addView(row, withBottomMargin(dp(16)));

        TextView note = new TextView(this);
        note.setText("Note: Grant root access for 'Bypass A07' in KernelSU Next -> Superuser tab. "
                + "Disable bypass before unplugging your charger to restore normal 25W fast charging. "
                + "9V / Auto mode is experimental and capped at 2.0 A (~18 W max).");
        note.setTextColor(TEXT_MUTED);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setLineSpacing(dp(2), 1.0f);
        root.addView(note);

        scroll.addView(root);
        setContentView(scroll);
        scroll.requestApplyInsets();
        updateProfileButtons(lastCfgMode, lastCfgIclUa, false);
    }

    private boolean isUiAlive() {
        return !isFinishing() && !isDestroyed();
    }

    private void showToast(String message, int duration) {
        if (!isUiAlive()) return;
        if (activeToast != null) {
            activeToast.cancel();
        }
        activeToast = Toast.makeText(this, message, duration);
        activeToast.show();
    }

    private void setActionButtonsEnabled(boolean enabled) {
        float alpha = enabled ? 1.0f : 0.6f;
        btnToggle.setEnabled(enabled);
        btnToggle.setAlpha(alpha);
        btnInstallScript.setEnabled(enabled);
        btnInstallScript.setAlpha(alpha);
        btnRefresh.setEnabled(enabled);
        btnRefresh.setAlpha(alpha);
        boolean profileEnabled = enabled && lastRootGranted;
        float profileAlpha = profileEnabled ? 1.0f : 0.5f;
        btnVolt5v.setEnabled(profileEnabled);
        btnVolt5v.setAlpha(profileAlpha);
        btnVoltHv.setEnabled(profileEnabled);
        btnVoltHv.setAlpha(profileAlpha);
        for (Button b : btnIcl) {
            b.setEnabled(profileEnabled);
            b.setAlpha(profileAlpha);
        }
    }

    private void updateProfileButtons(String mode, int iclUa, boolean rootReady) {
        boolean isHv = BypassStatus.MODE_HV.equals(mode);
        styleChip(btnVolt5v, !isHv, GREEN, GREEN_TEXT);
        styleChip(btnVoltHv, isHv, AMBER, AMBER_TEXT);

        int[] opts = isHv ? ICL_OPTIONS_HV : ICL_OPTIONS_5V;
        String[] labels = isHv ? ICL_LABELS_HV : ICL_LABELS_5V;
        int accent = isHv ? AMBER : GREEN;
        int accentText = isHv ? AMBER_TEXT : GREEN_TEXT;

        for (int i = 0; i < 3; i++) {
            btnIcl[i].setText(labels[i]);
            styleChip(btnIcl[i], iclUa == opts[i], accent, accentText);
        }

        if (isHv) {
            tvProfileHint.setText("Experimental (hv_disable=0) \u2022 Capped at 2.0 A (~18W). Watch Status, ADC & Temp for charge-back.");
            tvProfileHint.setTextColor(AMBER);
        } else {
            tvProfileHint.setText("Forces 5V (hv_disable=1) \u2022 Verified safe on A07. Use 3.0 A only with a good 25W adapter & cable.");
            tvProfileHint.setTextColor(TEXT_MUTED);
        }

        boolean enabled = rootReady && !isBusy;
        float alpha = enabled ? 1.0f : 0.5f;
        btnVolt5v.setEnabled(enabled);
        btnVolt5v.setAlpha(alpha);
        btnVoltHv.setEnabled(enabled);
        btnVoltHv.setAlpha(alpha);
        for (Button b : btnIcl) {
            b.setEnabled(enabled);
            b.setAlpha(alpha);
        }
    }

    private void styleChip(Button btn, boolean selected, int activeBg, int activeText) {
        if (selected) {
            btn.setBackground(roundRect(activeBg, 0, dp(12)));
            btn.setTextColor(activeText);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            btn.setBackground(roundRect(BTN_DARK, STROKE_CHIP, dp(12)));
            btn.setTextColor(TEXT_MAIN);
            btn.setTypeface(Typeface.DEFAULT);
        }
    }

    private void onVoltageSelected(String targetMode) {
        if (isBusy) return;
        if (!lastRootGranted) {
            showToast("Grant root access in KernelSU Next first", Toast.LENGTH_LONG);
            return;
        }
        boolean actualMismatch = lastBypassOn && (
                (BypassStatus.MODE_5V.equals(targetMode) && !"1".equals(lastHvDisable))
                || (BypassStatus.MODE_HV.equals(targetMode) && !"0".equals(lastHvDisable)));
        if (targetMode.equals(lastCfgMode) && !actualMismatch) {
            return;
        }
        if (BypassStatus.MODE_HV.equals(targetMode)) {
            int nextIcl = Math.min(2000000, lastCfgIclUa);
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Enable 9V / Auto Mode?")
                    .setMessage("This sets hv_disable=0 so compatible chargers can negotiate 9V while keeping Smart Charging bypass active.\n\n"
                            + "Current limit will be capped at 2.0 A (~18 W max). This mode is experimental on UPM6922P — "
                            + "check Status, ADC, and Temp right after applying. Switch back to 5V if it shows Charging or runs hot.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Use 9V / Auto", (d, w) -> applyProfile(BypassStatus.MODE_HV, nextIcl))
                    .show();
        } else {
            int nextIcl = ShellHelper.normalizeIcl(BypassStatus.MODE_5V, lastCfgIclUa);
            applyProfile(BypassStatus.MODE_5V, nextIcl);
        }
    }

    private void onCurrentSlotSelected(int slot) {
        if (isBusy) return;
        if (!lastRootGranted) {
            showToast("Grant root access in KernelSU Next first", Toast.LENGTH_LONG);
            return;
        }
        boolean isHv = BypassStatus.MODE_HV.equals(lastCfgMode);
        int[] opts = isHv ? ICL_OPTIONS_HV : ICL_OPTIONS_5V;
        int targetIcl = opts[slot];
        if (targetIcl == lastCfgIclUa) {
            return;
        }
        applyProfile(lastCfgMode, targetIcl);
    }

    private void applyProfile(String mode, int iclUa) {
        if (isBusy) return;
        isBusy = true;
        final boolean wasActive = lastBypassOn;
        setActionButtonsEnabled(false);
        executor.execute(() -> {
            BypassStatus result;
            try {
                result = ShellHelper.setProfile(getApplicationContext(), mode, iclUa, true);
            } catch (Throwable t) {
                result = new BypassStatus();
                result.rootGranted = false;
                String msg = t.getMessage();
                result.errorMessage = (msg == null || msg.trim().isEmpty()) ? "Error" : msg;
            }
            final BypassStatus st = result;
            handler.post(() -> {
                isBusy = false;
                if (!isUiAlive()) return;
                setActionButtonsEnabled(true);
                render(st);
                if (!st.rootGranted || !st.errorMessage.isEmpty()) {
                    String msg = st.errorMessage.isEmpty()
                            ? "Failed to update profile"
                            : "Profile failed: " + st.errorMessage;
                    showToast(msg, Toast.LENGTH_LONG);
                } else if (wasActive) {
                    showToast("Applied " + st.getProfileSummary(), Toast.LENGTH_SHORT);
                } else {
                    showToast("Saved " + st.getProfileSummary(), Toast.LENGTH_SHORT);
                }
            });
        });
    }

    private void refreshStatus() {
        if (isBusy || isRefreshing) return;
        isRefreshing = true;
        executor.execute(() -> {
            BypassStatus result;
            try {
                result = ShellHelper.readStatus();
            } catch (Throwable t) {
                result = new BypassStatus();
                result.rootGranted = false;
                String msg = t.getMessage();
                result.errorMessage = (msg == null || msg.trim().isEmpty()) ? "Error reading status" : msg;
            }
            final BypassStatus st = result;
            handler.post(() -> {
                isRefreshing = false;
                if (isUiAlive() && !isBusy) {
                    render(st);
                }
            });
        });
    }

    private void toggleBypass() {
        if (isBusy) return;
        if (!lastRootGranted) {
            showToast("Grant root access in KernelSU Next first", Toast.LENGTH_LONG);
            refreshStatus();
            return;
        }
        isBusy = true;
        final boolean targetOn = !lastBypassOn;
        setActionButtonsEnabled(false);
        btnToggle.setText(targetOn ? "ENABLING..." : "DISABLING...");

        executor.execute(() -> {
            BypassStatus result;
            try {
                result = ShellHelper.setBypass(getApplicationContext(), targetOn);
            } catch (Throwable t) {
                result = new BypassStatus();
                result.rootGranted = false;
                String msg = t.getMessage();
                result.errorMessage = (msg == null || msg.trim().isEmpty()) ? "Error" : msg;
            }
            final BypassStatus st = result;
            handler.post(() -> {
                isBusy = false;
                if (!isUiAlive()) return;
                setActionButtonsEnabled(true);
                render(st);
                if (!st.rootGranted) {
                    String msg = st.errorMessage.isEmpty()
                            ? "Grant root access in KernelSU Next first"
                            : "Root failed: " + st.errorMessage;
                    showToast(msg, Toast.LENGTH_LONG);
                } else if (targetOn && st.isBypassActive()) {
                    String rail = st.getUsbRailTag();
                    showToast("Bypass ON (" + rail + ", ADC " + st.adcMa + " mA)", Toast.LENGTH_SHORT);
                } else if (!targetOn && !st.isBypassActive()) {
                    showToast("Bypass OFF (normal charging)", Toast.LENGTH_SHORT);
                } else {
                    String extra = st.errorMessage.isEmpty()
                            ? ("en=" + st.scEnable + " ibat=" + st.scIbat + " hv=" + st.hvDisable)
                            : st.errorMessage;
                    showToast("Failed to apply (" + extra + ")", Toast.LENGTH_LONG);
                }
            });
        });
    }

    private void installScriptAction() {
        if (isBusy) return;
        isBusy = true;
        setActionButtonsEnabled(false);
        btnInstallScript.setText("INSTALLING...");
        executor.execute(() -> {
            boolean ok = false;
            String installErr = "";
            BypassStatus result;
            try {
                ShellHelper.ExecResult ir = ShellHelper.installScript(getApplicationContext());
                ok = ir.code == 0 && ir.output.contains("INSTALL_OK");
                if (!ok) {
                    installErr = ir.output.trim();
                }
                result = ShellHelper.readStatus();
            } catch (Throwable t) {
                result = new BypassStatus();
                result.rootGranted = false;
                String msg = t.getMessage();
                result.errorMessage = (msg == null || msg.trim().isEmpty()) ? "Error" : msg;
            }
            final boolean installed = ok;
            final String errDetail = installErr;
            final BypassStatus st = result;
            handler.post(() -> {
                isBusy = false;
                if (!isUiAlive()) return;
                btnInstallScript.setText("REINSTALL bp.sh");
                setActionButtonsEnabled(true);
                render(st);
                if (installed) {
                    showToast("bp.sh v4 installed", Toast.LENGTH_SHORT);
                } else {
                    String msg = errDetail.isEmpty()
                            ? "Failed to install bp.sh (check root access)"
                            : "Install failed: " + errDetail;
                    showToast(msg, Toast.LENGTH_LONG);
                }
            });
        });
    }

    private void requestAddQsTile() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                StatusBarManager sbm = getSystemService(StatusBarManager.class);
                if (sbm != null) {
                    sbm.requestAddTileService(
                            new ComponentName(this, BypassTileService.class),
                            getString(R.string.tile_label),
                            Icon.createWithResource(this, R.drawable.ic_bypass_on),
                            getMainExecutor(),
                            result -> {
                                if (!isUiAlive()) return;
                                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                                    showToast("Tile added to Quick Settings", Toast.LENGTH_SHORT);
                                } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                    showToast("Tile is already in Quick Settings", Toast.LENGTH_SHORT);
                                } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED) {
                                    showToast("Tile was not added", Toast.LENGTH_SHORT);
                                }
                            }
                    );
                    return;
                }
            } catch (Throwable ignored) {}
        }
        showToast("Open Quick Settings -> Edit -> add 'Bypass'", Toast.LENGTH_LONG);
    }

    private void render(BypassStatus st) {
        if (!st.rootGranted) {
            lastRootGranted = false;
            lastBypassOn = false;
            tvBadge.setText("NO ROOT");
            tvBadge.setTextColor(AMBER);
            tvHeroSub.setText("Open KernelSU Next -> Superuser -> enable Bypass A07");
            tvHeroWarn.setVisibility(View.GONE);
            btnToggle.setText("ROOT ACCESS REQUIRED");
            btnToggle.setBackground(roundRect(BTN_DARK, STROKE_DARK, dp(14)));
            btnToggle.setTextColor(TEXT_MUTED);
            updateProfileButtons(lastCfgMode, lastCfgIclUa, false);
            tvMetrics.setText("Error: " + st.errorMessage);
            return;
        }

        lastRootGranted = true;
        lastBypassOn = st.isBypassActive();
        lastCfgMode = st.cfgMode;
        lastCfgIclUa = st.cfgIclUa;
        lastHvDisable = st.hvDisable;
        updateProfileButtons(lastCfgMode, lastCfgIclUa, true);

        if (lastBypassOn) {
            tvBadge.setText("BYPASS ACTIVE \u2022 " + st.getUsbRailTag());
            tvBadge.setTextColor(st.isChargingBackWarning() ? AMBER : GREEN);
            String loopNote = st.loopActive ? "Battery idle" : "Loop stopped";
            String vPart = st.getUsbVoltageMv() > 0 ? (" \u2022 " + st.getUsbVoltageMv() + " mV") : "";
            tvHeroSub.setText(loopNote + vPart + " \u2022 ADC " + st.adcMa + " mA \u2022 " + st.getFormattedTemp());

            if (st.isChargingBackWarning()) {
                tvHeroWarn.setText("Warning: charging detected! Switch back to 5V or check cable.");
                tvHeroWarn.setTextColor(RED);
                tvHeroWarn.setVisibility(View.VISIBLE);
            } else if (st.isHighTempWarning()) {
                tvHeroWarn.setText("Warning: battery temp >= 44 C. Lower current limit or OC.");
                tvHeroWarn.setTextColor(AMBER);
                tvHeroWarn.setVisibility(View.VISIBLE);
            } else {
                tvHeroWarn.setVisibility(View.GONE);
            }

            btnToggle.setText("DISABLE BYPASS");
            btnToggle.setBackground(roundRect(RED, 0, dp(14)));
            btnToggle.setTextColor(Color.WHITE);
        } else {
            tvBadge.setText("BYPASS OFF");
            tvBadge.setTextColor(TEXT_MAIN);
            tvHeroSub.setText("Status: " + st.batteryStatus + " \u2022 " + st.capacity + "% \u2022 " + st.getFormattedTemp());
            tvHeroWarn.setVisibility(View.GONE);
            btnToggle.setText("ENABLE BYPASS (" + (st.isHvProfile() ? "9V" : "5V") + ")");
            btnToggle.setBackground(roundRect(GREEN, 0, dp(14)));
            btnToggle.setTextColor(GREEN_TEXT);
        }

        String scriptState;
        if (!st.hasScript) {
            scriptState = "NOT INSTALLED";
        } else if (st.scriptUpToDate) {
            scriptState = "INSTALLED (v4)";
        } else {
            scriptState = "UPDATE NEEDED (v4)";
        }

        String text = "Status  : " + st.batteryStatus + "\n"
                + "Battery : " + st.capacity + "%\n"
                + "V_USB   : " + st.getFormattedUsbVoltage() + "\n"
                + "ADC     : " + st.adcMa + " mA\n"
                + "Current : " + st.currentUa + " uA\n"
                + "Input   : " + st.inputUa + " uA (lim: " + st.inputLimitUa + ")\n"
                + "HV_Dis  : " + st.hvDisable + " (hv_chg: " + st.hvChgEnable + ")\n"
                + "SC      : en=" + st.scEnable + " ibat=" + st.scIbat + " soc=" + st.scSoc + "\n"
                + "Temp    : " + st.getFormattedTemp() + "\n"
                + "Profile : " + st.getProfileSummary() + "\n"
                + "Loop    : " + (st.loopActive ? "ACTIVE" : "INACTIVE") + "\n"
                + "bp.sh   : " + scriptState;
        tvMetrics.setText(text);
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(roundRect(CARD_DARK, STROKE_DARK, dp(16)));
        return card;
    }

    private Button makeButton(String text, int bgColor, int textColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setBackground(roundRect(bgColor, 0, dp(14)));
        return b;
    }

    private Button makeChipButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(6), dp(4), dp(6));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        b.setTextColor(TEXT_MAIN);
        b.setBackground(roundRect(BTN_DARK, STROKE_CHIP, dp(12)));
        return b;
    }

    private GradientDrawable roundRect(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokeColor != 0) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    private LinearLayout.LayoutParams withBottomMargin(int bottomPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomPx;
        return lp;
    }

    private LinearLayout.LayoutParams withBottomMargin(int bottomPx, int heightPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                heightPx);
        lp.bottomMargin = bottomPx;
        return lp;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}

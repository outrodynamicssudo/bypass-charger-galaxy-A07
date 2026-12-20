package com.a07.bypass;

import android.app.Activity;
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
    private static final int GREEN = Color.parseColor("#22C55E");
    private static final int RED = Color.parseColor("#DC2626");
    private static final int AMBER = Color.parseColor("#F59E0B");
    private static final int BTN_DARK = Color.parseColor("#27272A");
    private static final int TEXT_MAIN = Color.parseColor("#F4F4F5");
    private static final int TEXT_MUTED = Color.parseColor("#A1A1AA");

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean isBusy = false;
    private volatile boolean isRefreshing = false;
    private volatile boolean lastRootGranted = false;
    private volatile boolean lastBypassOn = false;

    private TextView tvBadge;
    private TextView tvHeroSub;
    private TextView tvMetrics;
    private Button btnToggle;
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
        subtitle.setText("UPM6922P \u2022 Smart Charging Control v1.2");
        subtitle.setTextColor(TEXT_MUTED);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setPadding(0, dp(4), 0, dp(20));
        root.addView(subtitle);

        LinearLayout statusCard = makeCard();
        statusCard.setGravity(Gravity.CENTER_HORIZONTAL);
        statusCard.setPadding(dp(20), dp(24), dp(20), dp(24));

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

        root.addView(statusCard, withBottomMargin(dp(16)));

        btnToggle = makeButton("ENABLE BYPASS", GREEN, Color.parseColor("#052E16"));
        btnToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btnToggle.setTypeface(Typeface.DEFAULT_BOLD);
        btnToggle.setOnClickListener(v -> toggleBypass());
        root.addView(btnToggle, withBottomMargin(dp(16), dp(54)));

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
        tvMetrics.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvMetrics.setTypeface(Typeface.MONOSPACE);
        tvMetrics.setLineSpacing(dp(4), 1.0f);
        detailCard.addView(tvMetrics);
        root.addView(detailCard, withBottomMargin(dp(16)));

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

        root.addView(row, withBottomMargin(dp(18)));

        TextView note = new TextView(this);
        note.setText("Note: Grant root access for 'Bypass A07' in KernelSU Next -> Superuser tab. "
                + "Always disable bypass before unplugging your charger to restore normal 25W fast charging.");
        note.setTextColor(TEXT_MUTED);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setLineSpacing(dp(2), 1.0f);
        root.addView(note);

        scroll.addView(root);
        setContentView(scroll);
        scroll.requestApplyInsets();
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
        float alpha = enabled ? 1.0f : 0.65f;
        btnToggle.setEnabled(enabled);
        btnToggle.setAlpha(alpha);
        btnInstallScript.setEnabled(enabled);
        btnInstallScript.setAlpha(alpha);
        btnRefresh.setEnabled(enabled);
        btnRefresh.setAlpha(alpha);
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
                    showToast("Bypass ON (ADC " + st.adcMa + " mA)", Toast.LENGTH_SHORT);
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
                    showToast("bp.sh v3 installed", Toast.LENGTH_SHORT);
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
            btnToggle.setText("ROOT ACCESS REQUIRED");
            btnToggle.setBackground(roundRect(BTN_DARK, STROKE_DARK, dp(14)));
            btnToggle.setTextColor(TEXT_MUTED);
            tvMetrics.setText("Error: " + st.errorMessage);
            return;
        }

        lastRootGranted = true;
        lastBypassOn = st.isBypassActive();
        if (lastBypassOn) {
            tvBadge.setText("BYPASS ACTIVE");
            tvBadge.setTextColor(GREEN);
            String loopNote = st.loopActive ? "Battery idle" : "Loop stopped";
            tvHeroSub.setText(loopNote + " \u2022 ADC " + st.adcMa + " mA \u2022 Temp " + st.getFormattedTemp());
            btnToggle.setText("DISABLE BYPASS");
            btnToggle.setBackground(roundRect(RED, 0, dp(14)));
            btnToggle.setTextColor(Color.WHITE);
        } else {
            tvBadge.setText("BYPASS OFF");
            tvBadge.setTextColor(TEXT_MAIN);
            tvHeroSub.setText("Status: " + st.batteryStatus + " \u2022 " + st.capacity + "% \u2022 " + st.getFormattedTemp());
            btnToggle.setText("ENABLE BYPASS");
            btnToggle.setBackground(roundRect(GREEN, 0, dp(14)));
            btnToggle.setTextColor(Color.parseColor("#052E16"));
        }

        String scriptState;
        if (!st.hasScript) {
            scriptState = "NOT INSTALLED";
        } else if (st.scriptUpToDate) {
            scriptState = "INSTALLED (v3)";
        } else {
            scriptState = "UPDATE NEEDED";
        }

        String text = "Status  : " + st.batteryStatus + "\n"
                + "Battery : " + st.capacity + "%\n"
                + "ADC     : " + st.adcMa + " mA\n"
                + "Current : " + st.currentUa + " uA\n"
                + "Input   : " + st.inputUa + " uA (lim: " + st.inputLimitUa + ")\n"
                + "HV_Dis  : " + st.hvDisable + "\n"
                + "SC      : en=" + st.scEnable + " ibat=" + st.scIbat + " soc=" + st.scSoc + "\n"
                + "Temp    : " + st.getFormattedTemp() + "\n"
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

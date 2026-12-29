package com.a07.bypass;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    // Calm OLED dark palette — tonal separation instead of loud neon/borders
    private static final int BG_DARK = Color.parseColor("#0A0A0C");
    private static final int SURFACE = Color.parseColor("#16161A");
    private static final int SURFACE_TRACK = Color.parseColor("#0E0E11");
    private static final int SURFACE_ACTIVE = Color.parseColor("#27272E");
    private static final int SURFACE_ACTIVE_STROKE = Color.parseColor("#34343C");
    private static final int DIVIDER = Color.parseColor("#232329");

    private static final int TEXT_PRIMARY = Color.parseColor("#F2F2F4");
    private static final int TEXT_SECONDARY = Color.parseColor("#8E8E93");
    private static final int TEXT_TERTIARY = Color.parseColor("#63636B");

    private static final int ACCENT_GREEN = Color.parseColor("#30B87A");
    private static final int ACCENT_GREEN_SOFT = Color.parseColor("#12291F");
    private static final int ACCENT_GREEN_TEXT = Color.parseColor("#5CD49B");

    private static final int ACCENT_AMBER = Color.parseColor("#E5A037");
    private static final int ACCENT_AMBER_SOFT = Color.parseColor("#292011");
    private static final int ACCENT_AMBER_TEXT = Color.parseColor("#F0B85E");

    private static final int ACCENT_RED = Color.parseColor("#E5535B");
    private static final int ACCENT_RED_SOFT = Color.parseColor("#2B1517");
    private static final int ACCENT_RED_STROKE = Color.parseColor("#4D2226");
    private static final int ACCENT_RED_TEXT = Color.parseColor("#FF7A80");

    private static final int BTN_MUTED = Color.parseColor("#202025");
    private static final int RIPPLE_LIGHT = Color.parseColor("#26FFFFFF");
    private static final int RIPPLE_DARK = Color.parseColor("#1F000000");

    private static final int[] ICL_OPTIONS_5V = {2000000, 2500000, 3000000};
    private static final String[] ICL_AMPS_5V = {"2.0 A", "2.5 A", "3.0 A"};
    private static final String[] ICL_WATTS_5V = {"~10 W", "~12.5 W", "~15 W"};

    private static final int[] ICL_OPTIONS_HV = {1000000, 1500000, 2000000};
    private static final String[] ICL_AMPS_HV = {"1.0 A", "1.5 A", "2.0 A"};
    private static final String[] ICL_WATTS_HV = {"~9 W", "~13.5 W", "~18 W"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean isBusy = false;
    private volatile boolean isRefreshing = false;
    private volatile boolean lastRootGranted = false;
    private volatile boolean lastBypassOn = false;
    private volatile String lastCfgMode = BypassStatus.MODE_5V;
    private volatile int lastCfgIclUa = BypassStatus.DEFAULT_ICL_UA;
    private volatile String lastHvDisable = "1";

    // Header
    private ImageButton btnRefresh;

    // Hero card
    private View statusDot;
    private TextView tvStatusLabel;
    private TextView tvRailBadge;
    private TextView tvHeroPrimary;
    private TextView tvHeroRightTop;
    private TextView tvHeroRightBottom;
    private TextView tvHeroWarn;
    private TextView btnToggle;

    // Profile card
    private TextView btnVolt5v;
    private TextView btnVoltHv;
    private final TextView[] btnIcl = new TextView[3];
    private TextView tvProfileHint;

    // Telemetry card
    private TextView tvMetricUsb;
    private TextView tvMetricTemp;
    private TextView tvMetricAdc;
    private TextView tvMetricInput;
    private TextView tvRowStatus;
    private TextView tvRowCurrent;
    private TextView tvRowHvDis;
    private TextView tvRowSc;
    private TextView tvRowLoop;
    private TextView tvRowScript;
    private TextView tvRowProfile;
    private LinearLayout telemetryContent;
    private TextView tvTelemetryError;

    // Utilities
    private LinearLayout rowAddTile;
    private LinearLayout rowInstallScript;
    private TextView tvInstallSub;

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
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final int padH = dp(18);
        final int padTop = dp(20);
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

        // Header
        root.addView(buildHeader(), withBottomMargin(dp(18)));

        // Hero power card
        root.addView(buildHeroCard(), withBottomMargin(dp(22)));

        // Charging profile section
        root.addView(makeSectionLabel("Charging profile"));
        root.addView(buildProfileCard(), withBottomMargin(dp(22)));

        // Telemetry section
        root.addView(makeSectionLabel("Telemetry"));
        root.addView(buildTelemetryCard(), withBottomMargin(dp(22)));

        // Utilities section
        root.addView(makeSectionLabel("Utilities"));
        root.addView(buildUtilitiesCard(), withBottomMargin(dp(18)));

        // Quiet disclaimer footer
        TextView note = new TextView(this);
        note.setText("Grant root access for Bypass A07 in KernelSU Next under Superuser. "
                + "Disable bypass before unplugging to restore 25W fast charging. "
                + "9V Auto is experimental and capped at 2.0 A (~18 W max).");
        note.setTextColor(TEXT_TERTIARY);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setLineSpacing(dp(3), 1.0f);
        note.setPadding(dp(4), 0, dp(4), 0);
        root.addView(note);

        scroll.addView(root);
        setContentView(scroll);
        scroll.requestApplyInsets();
        updateProfileButtons(lastCfgMode, lastCfgIclUa, false);
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), 0, dp(2), 0);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("Bypass A07");
        title.setTextColor(TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setLetterSpacing(-0.02f);
        titles.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Galaxy A07 \u00B7 UPM6922P \u00B7 v1.3");
        subtitle.setTextColor(TEXT_SECONDARY);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subtitle.setPadding(0, dp(2), 0, 0);
        titles.addView(subtitle);

        header.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        btnRefresh = new ImageButton(this);
        btnRefresh.setImageResource(R.drawable.ic_refresh);
        btnRefresh.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        btnRefresh.setContentDescription("Refresh status");
        btnRefresh.setBackground(ripple(SURFACE, 0, dp(20), RIPPLE_LIGHT));
        btnRefresh.setPadding(dp(10), dp(10), dp(10), dp(10));
        btnRefresh.setOnClickListener(v -> refreshStatus());
        header.addView(btnRefresh, new LinearLayout.LayoutParams(dp(40), dp(40)));

        return header;
    }

    private View buildHeroCard() {
        LinearLayout card = makeSurfaceCard(dp(24));
        card.setPadding(dp(20), dp(18), dp(20), dp(20));

        // Status row
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        statusDot = new View(this);
        statusDot.setBackground(circle(TEXT_TERTIARY));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(8);
        topRow.addView(statusDot, dotLp);

        tvStatusLabel = new TextView(this);
        tvStatusLabel.setText("Reading sensors");
        tvStatusLabel.setTextColor(TEXT_SECONDARY);
        tvStatusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvStatusLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        topRow.addView(tvStatusLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        tvRailBadge = new TextView(this);
        tvRailBadge.setText("...");
        tvRailBadge.setTextColor(TEXT_SECONDARY);
        tvRailBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvRailBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvRailBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvRailBadge.setBackground(roundRect(BTN_MUTED, 0, dp(10)));
        topRow.addView(tvRailBadge);

        card.addView(topRow, withBottomMargin(dp(16)));

        // Hero numeric row
        LinearLayout valueRow = new LinearLayout(this);
        valueRow.setOrientation(LinearLayout.HORIZONTAL);
        valueRow.setGravity(Gravity.CENTER_VERTICAL);

        tvHeroPrimary = new TextView(this);
        tvHeroPrimary.setText("--%");
        tvHeroPrimary.setTextColor(TEXT_PRIMARY);
        tvHeroPrimary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40);
        tvHeroPrimary.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvHeroPrimary.setFontFeatureSettings("tnum");
        tvHeroPrimary.setLetterSpacing(-0.03f);
        tvHeroPrimary.setIncludeFontPadding(false);
        valueRow.addView(tvHeroPrimary, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.END);

        tvHeroRightTop = new TextView(this);
        tvHeroRightTop.setText("Checking");
        tvHeroRightTop.setTextColor(TEXT_PRIMARY);
        tvHeroRightTop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvHeroRightTop.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvHeroRightTop.setFontFeatureSettings("tnum");
        rightCol.addView(tvHeroRightTop);

        tvHeroRightBottom = new TextView(this);
        tvHeroRightBottom.setText("-- \u00B0C \u00B7 -- mA");
        tvHeroRightBottom.setTextColor(TEXT_SECONDARY);
        tvHeroRightBottom.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvHeroRightBottom.setFontFeatureSettings("tnum");
        tvHeroRightBottom.setPadding(0, dp(3), 0, 0);
        rightCol.addView(tvHeroRightBottom);

        valueRow.addView(rightCol);
        card.addView(valueRow, withBottomMargin(dp(18)));

        // Optional inline warning banner
        tvHeroWarn = new TextView(this);
        tvHeroWarn.setText("");
        tvHeroWarn.setTextColor(ACCENT_AMBER_TEXT);
        tvHeroWarn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvHeroWarn.setLineSpacing(dp(2), 1.0f);
        tvHeroWarn.setPadding(dp(12), dp(10), dp(12), dp(10));
        tvHeroWarn.setBackground(roundRect(ACCENT_AMBER_SOFT, 0, dp(12)));
        tvHeroWarn.setVisibility(View.GONE);
        card.addView(tvHeroWarn, withBottomMargin(dp(14)));

        // Primary action button integrated into hero card
        btnToggle = new TextView(this);
        btnToggle.setText("Enable bypass");
        btnToggle.setTextColor(BG_DARK);
        btnToggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btnToggle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btnToggle.setGravity(Gravity.CENTER);
        btnToggle.setClickable(true);
        btnToggle.setFocusable(true);
        btnToggle.setBackground(ripple(TEXT_PRIMARY, 0, dp(16), RIPPLE_DARK));
        btnToggle.setOnClickListener(v -> toggleBypass());
        card.addView(btnToggle, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)));

        return card;
    }

    private View buildProfileCard() {
        LinearLayout card = makeSurfaceCard(dp(22));
        card.setPadding(dp(14), dp(14), dp(14), dp(16));

        // Voltage segmented track
        LinearLayout voltTrack = new LinearLayout(this);
        voltTrack.setOrientation(LinearLayout.HORIZONTAL);
        voltTrack.setPadding(dp(4), dp(4), dp(4), dp(4));
        voltTrack.setBackground(roundRect(SURFACE_TRACK, 0, dp(14)));

        btnVolt5v = makeSegmentView("5V Safe");
        btnVolt5v.setOnClickListener(v -> onVoltageSelected(BypassStatus.MODE_5V));
        LinearLayout.LayoutParams lpVLeft = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
        lpVLeft.rightMargin = dp(2);
        voltTrack.addView(btnVolt5v, lpVLeft);

        btnVoltHv = makeSegmentView("9V Auto");
        btnVoltHv.setOnClickListener(v -> onVoltageSelected(BypassStatus.MODE_HV));
        LinearLayout.LayoutParams lpVRight = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
        lpVRight.leftMargin = dp(2);
        voltTrack.addView(btnVoltHv, lpVRight);

        card.addView(voltTrack, withBottomMargin(dp(10)));

        // Current limit segmented track
        LinearLayout iclTrack = new LinearLayout(this);
        iclTrack.setOrientation(LinearLayout.HORIZONTAL);
        iclTrack.setPadding(dp(4), dp(4), dp(4), dp(4));
        iclTrack.setBackground(roundRect(SURFACE_TRACK, 0, dp(14)));

        for (int i = 0; i < 3; i++) {
            final int slot = i;
            btnIcl[i] = makeSegmentView("");
            btnIcl[i].setLineSpacing(dp(2), 1.0f);
            btnIcl[i].setFontFeatureSettings("tnum");
            btnIcl[i].setOnClickListener(v -> onCurrentSlotSelected(slot));
            LinearLayout.LayoutParams lpIcl = new LinearLayout.LayoutParams(0, dp(52), 1.0f);
            if (i > 0) lpIcl.leftMargin = dp(2);
            if (i < 2) lpIcl.rightMargin = dp(2);
            iclTrack.addView(btnIcl[i], lpIcl);
        }

        card.addView(iclTrack, withBottomMargin(dp(12)));

        tvProfileHint = new TextView(this);
        tvProfileHint.setText("Forces 5V (hv_disable=1). Verified safe on A07.");
        tvProfileHint.setTextColor(TEXT_SECONDARY);
        tvProfileHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvProfileHint.setLineSpacing(dp(2), 1.0f);
        tvProfileHint.setPadding(dp(4), 0, dp(4), 0);
        card.addView(tvProfileHint);

        return card;
    }

    private View buildTelemetryCard() {
        LinearLayout card = makeSurfaceCard(dp(22));
        card.setPadding(0, 0, 0, 0);

        telemetryContent = new LinearLayout(this);
        telemetryContent.setOrientation(LinearLayout.VERTICAL);

        // 2x2 quick metric strip
        LinearLayout gridRow1 = new LinearLayout(this);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        tvMetricUsb = addMetricCell(gridRow1, "USB rail", "-");
        gridRow1.addView(makeVerticalDivider());
        tvMetricTemp = addMetricCell(gridRow1, "Battery temp", "-");
        telemetryContent.addView(gridRow1);

        telemetryContent.addView(makeHairlineDivider(0));

        LinearLayout gridRow2 = new LinearLayout(this);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        tvMetricAdc = addMetricCell(gridRow2, "ADC current", "-");
        gridRow2.addView(makeVerticalDivider());
        tvMetricInput = addMetricCell(gridRow2, "Input current", "-");
        telemetryContent.addView(gridRow2);

        telemetryContent.addView(makeHairlineDivider(0));

        // Detailed key-value rows
        LinearLayout rowsWrap = new LinearLayout(this);
        rowsWrap.setOrientation(LinearLayout.VERTICAL);
        rowsWrap.setPadding(dp(18), dp(8), dp(18), dp(10));

        tvRowStatus = addKeyValueRow(rowsWrap, "Battery status", "-");
        tvRowCurrent = addKeyValueRow(rowsWrap, "Battery current", "-");
        tvRowHvDis = addKeyValueRow(rowsWrap, "HV disable", "-");
        tvRowSc = addKeyValueRow(rowsWrap, "Smart charging", "-");
        tvRowLoop = addKeyValueRow(rowsWrap, "Watcher loop", "-");
        tvRowScript = addKeyValueRow(rowsWrap, "Helper script", "-");
        tvRowProfile = addKeyValueRow(rowsWrap, "Saved profile", "-");

        telemetryContent.addView(rowsWrap);
        card.addView(telemetryContent);

        tvTelemetryError = new TextView(this);
        tvTelemetryError.setText("");
        tvTelemetryError.setTextColor(TEXT_SECONDARY);
        tvTelemetryError.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvTelemetryError.setLineSpacing(dp(3), 1.0f);
        tvTelemetryError.setPadding(dp(18), dp(18), dp(18), dp(18));
        tvTelemetryError.setVisibility(View.GONE);
        card.addView(tvTelemetryError);

        return card;
    }

    private View buildUtilitiesCard() {
        LinearLayout card = makeSurfaceCard(dp(22));
        card.setPadding(0, dp(4), 0, dp(4));

        rowAddTile = makeActionRow("Add to Quick Settings", "Toggle bypass from Control Center", null);
        rowAddTile.setBackground(ripple(Color.TRANSPARENT, 0, dp(18), RIPPLE_LIGHT));
        rowAddTile.setOnClickListener(v -> requestAddQsTile());
        card.addView(rowAddTile);

        card.addView(makeHairlineDivider(dp(18)));

        TextView[] subHolder = new TextView[1];
        rowInstallScript = makeActionRow("Reinstall bp.sh", "Restore v4 script to /data/local/tmp", subHolder);
        tvInstallSub = subHolder[0];
        rowInstallScript.setBackground(ripple(Color.TRANSPARENT, 0, dp(18), RIPPLE_LIGHT));
        rowInstallScript.setOnClickListener(v -> installScriptAction());
        card.addView(rowInstallScript);

        return card;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(6), 0, dp(6), dp(8));
        return tv;
    }

    private LinearLayout makeSurfaceCard(int radiusPx) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(SURFACE, 0, radiusPx));
        return card;
    }

    private TextView makeSegmentView(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTextColor(TEXT_SECONDARY);
        tv.setPadding(dp(4), dp(4), dp(4), dp(4));
        return tv;
    }

    private TextView addMetricCell(LinearLayout row, String label, String initialVal) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(18), dp(14), dp(14), dp(14));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(TEXT_SECONDARY);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        cell.addView(lbl);

        TextView val = new TextView(this);
        val.setText(initialVal);
        val.setTextColor(TEXT_PRIMARY);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        val.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        val.setFontFeatureSettings("tnum");
        val.setPadding(0, dp(4), 0, 0);
        cell.addView(val);

        row.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        return val;
    }

    private TextView addKeyValueRow(LinearLayout parent, String label, String initialVal) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(TEXT_SECONDARY);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        row.addView(lbl, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView val = new TextView(this);
        val.setText(initialVal);
        val.setTextColor(TEXT_PRIMARY);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        val.setFontFeatureSettings("tnum");
        val.setGravity(Gravity.END);
        LinearLayout.LayoutParams lpVal = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        lpVal.leftMargin = dp(12);
        row.addView(val, lpVal);

        parent.addView(row);
        return val;
    }

    private LinearLayout makeActionRow(String title, String subtitle, TextView[] subOut) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(dp(18), dp(14), dp(14), dp(14));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT_PRIMARY);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        texts.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(TEXT_SECONDARY);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        if (subOut != null && subOut.length > 0) {
            subOut[0] = s;
        }

        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));

        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        LinearLayout.LayoutParams lpChev = new LinearLayout.LayoutParams(dp(20), dp(20));
        lpChev.leftMargin = dp(8);
        row.addView(chev, lpChev);

        return row;
    }

    private View makeHairlineDivider(int horizontalMarginPx) {
        View line = new View(this);
        line.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = horizontalMarginPx;
        lp.rightMargin = horizontalMarginPx;
        line.setLayoutParams(lp);
        return line;
    }

    private View makeVerticalDivider() {
        View line = new View(this);
        line.setBackgroundColor(DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                Math.max(1, dp(1)), LinearLayout.LayoutParams.MATCH_PARENT);
        line.setLayoutParams(lp);
        return line;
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
        float alpha = enabled ? 1.0f : 0.55f;
        btnToggle.setEnabled(enabled);
        btnToggle.setAlpha(alpha);
        rowInstallScript.setEnabled(enabled);
        rowInstallScript.setAlpha(alpha);
        btnRefresh.setEnabled(enabled);
        btnRefresh.setAlpha(alpha);
        boolean profileEnabled = enabled && lastRootGranted;
        float profileAlpha = profileEnabled ? 1.0f : 0.45f;
        btnVolt5v.setEnabled(profileEnabled);
        btnVolt5v.setAlpha(profileAlpha);
        btnVoltHv.setEnabled(profileEnabled);
        btnVoltHv.setAlpha(profileAlpha);
        for (TextView b : btnIcl) {
            b.setEnabled(profileEnabled);
            b.setAlpha(profileAlpha);
        }
    }

    private void updateProfileButtons(String mode, int iclUa, boolean rootReady) {
        boolean isHv = BypassStatus.MODE_HV.equals(mode);

        styleSegment(btnVolt5v, !isHv, SURFACE_ACTIVE, SURFACE_ACTIVE_STROKE, ACCENT_GREEN_TEXT);
        styleSegment(btnVoltHv, isHv, ACCENT_AMBER_SOFT, Color.parseColor("#4D391A"), ACCENT_AMBER_TEXT);

        int[] opts = isHv ? ICL_OPTIONS_HV : ICL_OPTIONS_5V;
        String[] amps = isHv ? ICL_AMPS_HV : ICL_AMPS_5V;
        String[] watts = isHv ? ICL_WATTS_HV : ICL_WATTS_5V;
        int accentSub = isHv ? ACCENT_AMBER_TEXT : ACCENT_GREEN_TEXT;

        for (int i = 0; i < 3; i++) {
            boolean selected = (iclUa == opts[i]);
            btnIcl[i].setText(formatIclLabel(amps[i], watts[i], selected, accentSub));
            if (selected) {
                btnIcl[i].setBackground(ripple(SURFACE_ACTIVE, SURFACE_ACTIVE_STROKE, dp(11), RIPPLE_LIGHT));
            } else {
                btnIcl[i].setBackground(ripple(Color.TRANSPARENT, 0, dp(11), RIPPLE_LIGHT));
            }
        }

        if (isHv) {
            tvProfileHint.setText("Experimental (hv_disable=0) \u00B7 Capped at 2.0 A (~18 W). Watch Status, ADC & Temp for charge-back.");
            tvProfileHint.setTextColor(ACCENT_AMBER_TEXT);
        } else {
            tvProfileHint.setText("Forces 5V (hv_disable=1) \u00B7 Verified safe on A07. Use 3.0 A only with a healthy 25W adapter & cable.");
            tvProfileHint.setTextColor(TEXT_SECONDARY);
        }

        boolean enabled = rootReady && !isBusy;
        float alpha = enabled ? 1.0f : 0.45f;
        btnVolt5v.setEnabled(enabled);
        btnVolt5v.setAlpha(alpha);
        btnVoltHv.setEnabled(enabled);
        btnVoltHv.setAlpha(alpha);
        for (TextView b : btnIcl) {
            b.setEnabled(enabled);
            b.setAlpha(alpha);
        }
    }

    private CharSequence formatIclLabel(String amp, String watt, boolean selected, int selectedSubColor) {
        String full = amp + "\n" + watt;
        SpannableString ss = new SpannableString(full);
        int ampEnd = amp.length();
        int wattStart = ampEnd + 1;
        ss.setSpan(new StyleSpan(selected ? Typeface.BOLD : Typeface.NORMAL), 0, ampEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new AbsoluteSizeSpan(13, true), 0, ampEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new ForegroundColorSpan(selected ? TEXT_PRIMARY : TEXT_SECONDARY), 0, ampEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        ss.setSpan(new AbsoluteSizeSpan(11, true), wattStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new ForegroundColorSpan(selected ? selectedSubColor : TEXT_TERTIARY), wattStart, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ss;
    }

    private void styleSegment(TextView view, boolean selected, int activeBg, int activeStroke, int activeText) {
        if (selected) {
            view.setBackground(ripple(activeBg, activeStroke, dp(11), RIPPLE_LIGHT));
            view.setTextColor(activeText);
            view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        } else {
            view.setBackground(ripple(Color.TRANSPARENT, 0, dp(11), RIPPLE_LIGHT));
            view.setTextColor(TEXT_SECONDARY);
            view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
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
                            + "Current limit will be capped at 2.0 A (~18 W max). This mode is experimental on UPM6922P \u2014 "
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
        btnToggle.setText(targetOn ? "Enabling..." : "Disabling...");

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
        tvInstallSub.setText("Installing bp.sh v4...");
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
                tvInstallSub.setText("Restore v4 script to /data/local/tmp");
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

            statusDot.setBackground(circle(ACCENT_AMBER));
            tvStatusLabel.setText("Root required");
            tvStatusLabel.setTextColor(ACCENT_AMBER_TEXT);
            tvRailBadge.setText("NO ROOT");
            tvRailBadge.setTextColor(ACCENT_AMBER_TEXT);
            tvRailBadge.setBackground(roundRect(ACCENT_AMBER_SOFT, 0, dp(10)));

            tvHeroPrimary.setText("--%");
            tvHeroRightTop.setText("KernelSU Next");
            tvHeroRightBottom.setText("Grant Superuser access");
            tvHeroWarn.setVisibility(View.GONE);

            btnToggle.setText("Root access required");
            btnToggle.setTextColor(TEXT_SECONDARY);
            btnToggle.setBackground(ripple(BTN_MUTED, 0, dp(16), RIPPLE_LIGHT));

            updateProfileButtons(lastCfgMode, lastCfgIclUa, false);

            telemetryContent.setVisibility(View.GONE);
            tvTelemetryError.setVisibility(View.VISIBLE);
            tvTelemetryError.setText("Unable to read charger sensors.\n" + st.errorMessage);
            return;
        }

        lastRootGranted = true;
        lastBypassOn = st.isBypassActive();
        lastCfgMode = st.cfgMode;
        lastCfgIclUa = st.cfgIclUa;
        lastHvDisable = st.hvDisable;
        updateProfileButtons(lastCfgMode, lastCfgIclUa, true);

        String capText = "-".equals(st.capacity) ? "--%" : (st.capacity + "%");
        tvHeroPrimary.setText(capText);

        if (lastBypassOn) {
            boolean chargeWarn = st.isChargingBackWarning();
            statusDot.setBackground(circle(chargeWarn ? ACCENT_AMBER : ACCENT_GREEN));
            tvStatusLabel.setText(chargeWarn ? "Charge-back detected" : "Bypass active");
            tvStatusLabel.setTextColor(chargeWarn ? ACCENT_AMBER_TEXT : ACCENT_GREEN_TEXT);

            tvRailBadge.setText(st.getUsbRailTag());
            tvRailBadge.setTextColor(chargeWarn ? ACCENT_AMBER_TEXT : ACCENT_GREEN_TEXT);
            tvRailBadge.setBackground(roundRect(chargeWarn ? ACCENT_AMBER_SOFT : ACCENT_GREEN_SOFT, 0, dp(10)));

            tvHeroRightTop.setText(st.loopActive ? "Battery idle" : "Loop stopped");
            int usbMv = st.getUsbVoltageMv();
            String rightSub = (usbMv > 0 ? (usbMv + " mV \u00B7 ") : "")
                    + st.adcMa + " mA \u00B7 " + st.getFormattedTemp().replace(" C", "\u00B0C");
            tvHeroRightBottom.setText(rightSub);

            if (chargeWarn) {
                tvHeroWarn.setText("Charging detected while bypass is active. Switch back to 5V or check your cable.");
                tvHeroWarn.setTextColor(ACCENT_RED_TEXT);
                tvHeroWarn.setBackground(roundRect(ACCENT_RED_SOFT, ACCENT_RED_STROKE, dp(12)));
                tvHeroWarn.setVisibility(View.VISIBLE);
            } else if (st.isHighTempWarning()) {
                tvHeroWarn.setText("Battery temperature is 44 \u00B0C or higher. Lower the current limit.");
                tvHeroWarn.setTextColor(ACCENT_AMBER_TEXT);
                tvHeroWarn.setBackground(roundRect(ACCENT_AMBER_SOFT, 0, dp(12)));
                tvHeroWarn.setVisibility(View.VISIBLE);
            } else {
                tvHeroWarn.setVisibility(View.GONE);
            }

            btnToggle.setText("Disable bypass");
            btnToggle.setTextColor(ACCENT_RED_TEXT);
            btnToggle.setBackground(ripple(ACCENT_RED_SOFT, ACCENT_RED_STROKE, dp(16), RIPPLE_LIGHT));
        } else {
            statusDot.setBackground(circle(TEXT_TERTIARY));
            tvStatusLabel.setText("Bypass inactive");
            tvStatusLabel.setTextColor(TEXT_SECONDARY);

            tvRailBadge.setText("OFF");
            tvRailBadge.setTextColor(TEXT_SECONDARY);
            tvRailBadge.setBackground(roundRect(BTN_MUTED, 0, dp(10)));

            tvHeroRightTop.setText(st.batteryStatus);
            tvHeroRightBottom.setText(st.getFormattedTemp().replace(" C", "\u00B0C") + " \u00B7 " + st.adcMa + " mA");
            tvHeroWarn.setVisibility(View.GONE);

            btnToggle.setText("Enable bypass (" + (st.isHvProfile() ? "9V" : "5V") + ")");
            btnToggle.setTextColor(BG_DARK);
            btnToggle.setBackground(ripple(TEXT_PRIMARY, 0, dp(16), RIPPLE_DARK));
        }

        // Populate telemetry
        telemetryContent.setVisibility(View.VISIBLE);
        tvTelemetryError.setVisibility(View.GONE);

        tvMetricUsb.setText(st.getFormattedUsbVoltage());
        tvMetricTemp.setText(st.getFormattedTemp().replace(" C", " \u00B0C"));
        tvMetricTemp.setTextColor(st.isHighTempWarning() ? ACCENT_AMBER_TEXT : TEXT_PRIMARY);
        tvMetricAdc.setText(st.adcMa + " mA");
        tvMetricInput.setText(st.inputUa + " \u00B5A (lim: " + st.inputLimitUa + ")");

        tvRowStatus.setText(st.batteryStatus);
        tvRowCurrent.setText(st.currentUa + " \u00B5A");
        tvRowHvDis.setText(st.hvDisable + " (hv_chg: " + st.hvChgEnable + ")");
        tvRowSc.setText("en=" + st.scEnable + " \u00B7 ibat=" + st.scIbat + " \u00B7 soc=" + st.scSoc);

        tvRowLoop.setText(st.loopActive ? "Active" : "Inactive");
        tvRowLoop.setTextColor(st.loopActive ? ACCENT_GREEN_TEXT : TEXT_SECONDARY);

        if (!st.hasScript) {
            tvRowScript.setText("Not installed");
            tvRowScript.setTextColor(ACCENT_AMBER_TEXT);
        } else if (st.scriptUpToDate) {
            tvRowScript.setText("bp.sh v4");
            tvRowScript.setTextColor(TEXT_PRIMARY);
        } else {
            tvRowScript.setText("Update needed (v4)");
            tvRowScript.setTextColor(ACCENT_AMBER_TEXT);
        }

        tvRowProfile.setText(st.getProfileSummary());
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

    private GradientDrawable circle(int fillColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fillColor);
        return d;
    }

    private RippleDrawable ripple(int fillColor, int strokeColor, int radiusPx, int rippleColor) {
        GradientDrawable content = roundRect(fillColor, strokeColor, radiusPx);
        GradientDrawable mask = roundRect(Color.WHITE, 0, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private LinearLayout.LayoutParams withBottomMargin(int bottomPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomPx;
        return lp;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}

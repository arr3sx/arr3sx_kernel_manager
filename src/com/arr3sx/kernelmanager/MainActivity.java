package com.arr3sx.kernelmanager;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String SYS_ROOT = "/sys/kernel/arr3sx";
    private static final String[] PROFILE_NAMES = {"Balanced", "Performance", "Extreme", "Battery"};
    private static final String[] THERMAL_MODE_NAMES = {"Stock", "Custom", "Full Off"};
    private static final int THERMAL_MIN_C = 55;
    private static final int THERMAL_MAX_C = 110;

    private int[] bigFreqKhz = {
            0, 2860000, 2704000, 2652000, 2496000, 2314000, 2106000, 1794000, 1469000, 1066000, 650000
    };
    private int[] litFreqKhz = {
            0, 1794000, 1690000, 1586000, 1456000, 1248000, 1053000, 832000, 455000
    };

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<Button, GradientDrawable> buttonShapes = new HashMap<>();
    private final Map<Button, Integer> buttonColors = new HashMap<>();
    private final Map<Button, ValueAnimator> buttonAnims = new HashMap<>();

    private ThemePrefs prefs;
    private M3Colors colors;
    private WallpaperManager.OnColorsChangedListener wallpaperListener;
    private Typeface fontRegular;
    private Typeface fontMedium;
    private Typeface fontBold;
    private Typeface fontBlack;

    private boolean updatingUi = false;
    private boolean spinnersInitialized = false;
    private boolean thermalSeekInitialized = false;
    private boolean freqsLoaded = false;
    private boolean polling = false;
    private int lastProfile = -1;
    private int lastThermalMode = -1;

    private TextView tvKernelChip;
    private LinearLayout tileTemp;
    private TextView tvBigVal, tvBigSub;
    private TextView tvLitVal, tvLitSub;
    private TextView tvTempVal, tvTempSub;
    private TextView tvCoreVal, tvCoreSub;

    private TextView tvBigLockLabel;
    private TextView tvLitLockLabel;
    private TextView tvThermalDesc;
    private TextView tvThermalBigVal;
    private TextView tvThermalSubVal;
    private LinearLayout customThermalPanel;
    private SeekBar seekThermalLimit;

    private Button[] profileButtons = new Button[4];
    private Button[] thermalButtons = new Button[3];
    private Switch swOverclock;
    private Switch swOcpGuard;
    private Spinner spBigLock;
    private Spinner spLitLock;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!polling) return;
            refreshStatus();
            mainHandler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = ThemePrefs.load(this);
        setTheme(prefs.isDark(this) ? R.style.AppTheme_Dark : R.style.AppTheme_Light);
        super.onCreate(savedInstanceState);
        loadFonts();
        colors = M3Colors.resolve(this, prefs);
        setContentView(buildUi());
        applySystemBars();
        registerWallpaperListener();
        loadDynamicFrequencies();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (refreshDynamicColorsIfNeeded()) return;
        polling = true;
        mainHandler.post(pollTask);
    }

    @Override
    protected void onPause() {
        polling = false;
        mainHandler.removeCallbacks(pollTask);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterWallpaperListener();
        for (ValueAnimator a : buttonAnims.values()) a.cancel();
        buttonAnims.clear();
        io.shutdownNow();
        super.onDestroy();
    }

    private void loadFonts() {
        Typeface base = getResources().getFont(R.font.google_sans_flex);
        fontRegular = Typeface.create(base, 400, false);
        fontMedium = Typeface.create(base, 500, false);
        fontBold = Typeface.create(base, 700, false);
        fontBlack = Typeface.create(base, 800, false);
    }

    private void registerWallpaperListener() {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            if (wm == null) return;
            wallpaperListener = new WallpaperManager.OnColorsChangedListener() {
                @Override
                public void onColorsChanged(WallpaperColors wallpaperColors, int which) {
                    if ((which & WallpaperManager.FLAG_SYSTEM) != 0) {
                        refreshDynamicColorsIfNeeded();
                    }
                }
            };
            wm.addOnColorsChangedListener(wallpaperListener, mainHandler);
        } catch (RuntimeException ignored) {
            wallpaperListener = null;
        }
    }

    private void unregisterWallpaperListener() {
        if (wallpaperListener == null) return;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            if (wm != null) wm.removeOnColorsChangedListener(wallpaperListener);
        } catch (RuntimeException ignored) {
        }
        wallpaperListener = null;
    }

    private boolean refreshDynamicColorsIfNeeded() {
        M3Colors latest = M3Colors.resolve(this, prefs);
        if (latest.seed != colors.seed || latest.dark != colors.dark) {
            recreate();
            return true;
        }
        return false;
    }

    private void applySystemBars() {
        Window window = getWindow();
        window.setStatusBarColor(colors.surface);
        window.setNavigationBarColor(colors.surface);
        window.setBackgroundDrawable(new ColorDrawable(colors.surface));
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = window.getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(colors.dark ? 0 : mask, mask);
            }
        } else {
            int flags = 0;
            if (!colors.dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    private void loadDynamicFrequencies() {
        io.execute(() -> {
            int[] big = parseFreqList(RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_available_frequencies"));
            int[] lit = parseFreqList(RootShell.readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies"));
            mainHandler.post(() -> {
                if (big != null && big.length > 1) {
                    bigFreqKhz = big;
                    setSpinnerAdapter(spBigLock, buildFreqLabels(bigFreqKhz));
                }
                if (lit != null && lit.length > 1) {
                    litFreqKhz = lit;
                    setSpinnerAdapter(spLitLock, buildFreqLabels(litFreqKhz));
                }
                freqsLoaded = true;
                spinnersInitialized = false;
            });
        });
    }

    private int[] parseFreqList(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        List<Integer> list = new ArrayList<>();
        for (String tok : raw.trim().split("\\s+")) {
            int v = parseInt(tok, -1);
            if (v > 0) list.add(v);
        }
        if (list.isEmpty()) return null;
        Collections.sort(list, Collections.reverseOrder());
        int[] out = new int[list.size() + 1];
        out[0] = 0;
        for (int i = 0; i < list.size(); i++) out[i + 1] = list.get(i);
        return out;
    }

    private String[] buildFreqLabels(int[] freqs) {
        String[] labels = new String[freqs.length];
        labels[0] = "Unlocked (Dynamic)";
        for (int i = 1; i < freqs.length; i++) {
            int mhz = freqs[i] / 1000;
            labels[i] = mhz + " MHz" + (i == 1 && mhz >= 2800 ? "  (OC)" : "");
        }
        return labels;
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(colors.surface);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(36));
        scroll.addView(root);

        // Expressive hero header
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(2), 0, 0, dp(16));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("arr3sx");
        title.setTextColor(colors.onSurface);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setLetterSpacing(-0.02f);
        title.setTypeface(fontBlack);

        TextView subtitle = new TextView(this);
        subtitle.setText("Kernel Manager");
        subtitle.setTextColor(colors.onSurfaceVariant);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setTypeface(fontMedium);

        titleCol.addView(title);
        titleCol.addView(subtitle);

        ImageButton themeButton = new ImageButton(this);
        themeButton.setImageResource(R.drawable.ic_palette);
        themeButton.setColorFilter(colors.onSurfaceVariant);
        themeButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        themeButton.setPadding(dp(12), dp(12), dp(12), dp(12));
        themeButton.setContentDescription("Appearance and colors");
        GradientDrawable themeShape = makeShape(colors.surfaceContainerHigh, null, 24);
        themeButton.setBackground(new RippleDrawable(ripple(colors.onSurfaceVariant), themeShape, themeShape));
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        themeLp.setMargins(dp(12), 0, 0, 0);
        themeButton.setLayoutParams(themeLp);
        themeButton.setOnClickListener(v -> showThemeDialog());

        headerRow.addView(titleCol);
        headerRow.addView(themeButton);
        root.addView(headerRow);

        tvKernelChip = new TextView(this);
        tvKernelChip.setText("Checking…");
        tvKernelChip.setTextColor(colors.onSurfaceVariant);
        tvKernelChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvKernelChip.setTypeface(fontBold);
        tvKernelChip.setPadding(dp(14), dp(8), dp(14), dp(8));
        tvKernelChip.setBackground(makeShape(colors.surfaceContainerHigh, null, 24));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(dp(2), 0, 0, dp(18));
        tvKernelChip.setLayoutParams(chipLp);
        root.addView(tvKernelChip);

        // Bento telemetry grid
        LinearLayout bentoRow1 = new LinearLayout(this);
        bentoRow1.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow1.setPadding(0, 0, 0, dp(10));

        LinearLayout tileBig = makeBentoTile(colors.primaryContainer, colors.onPrimaryContainer,
                "BIG CLUSTER", true);
        tvBigVal = (TextView) tileBig.getChildAt(1);
        tvBigSub = (TextView) tileBig.getChildAt(2);

        LinearLayout tileLit = makeBentoTile(colors.secondaryContainer, colors.onSecondaryContainer,
                "LITTLE CLUSTER", false);
        tvLitVal = (TextView) tileLit.getChildAt(1);
        tvLitSub = (TextView) tileLit.getChildAt(2);

        bentoRow1.addView(tileBig);
        bentoRow1.addView(tileLit);
        root.addView(bentoRow1);

        LinearLayout bentoRow2 = new LinearLayout(this);
        bentoRow2.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow2.setPadding(0, 0, 0, dp(18));

        tileTemp = makeBentoTile(colors.successContainer, colors.onSuccessContainer, "SOC TEMP", true);
        tvTempVal = (TextView) tileTemp.getChildAt(1);
        tvTempSub = (TextView) tileTemp.getChildAt(2);

        LinearLayout tileCore = makeBentoTile(colors.surfaceContainerHigh, colors.onSurface, "CORES & OCP", false);
        tvCoreVal = (TextView) tileCore.getChildAt(1);
        tvCoreSub = (TextView) tileCore.getChildAt(2);

        bentoRow2.addView(tileTemp);
        bentoRow2.addView(tileCore);
        root.addView(bentoRow2);

        // Performance state
        LinearLayout profileCard = makeCard("Performance State",
                "Tune the scheduler for your workload.");
        LinearLayout pRow1 = new LinearLayout(this);
        pRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout pRow2 = new LinearLayout(this);
        pRow2.setOrientation(LinearLayout.HORIZONTAL);
        pRow2.setPadding(0, dp(8), 0, 0);

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button btn = makeButton(PROFILE_NAMES[i], colors.surfaceContainerHigh, colors.onSurface, 52);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
            lp.setMargins(i % 2 == 0 ? 0 : dp(4), 0, i % 2 == 0 ? dp(4) : 0, 0);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> applyNode("profile", String.valueOf(idx),
                    "Profile: " + PROFILE_NAMES[idx]));
            profileButtons[i] = btn;
            (i < 2 ? pRow1 : pRow2).addView(btn);
        }
        profileCard.addView(pRow1);
        profileCard.addView(pRow2);
        root.addView(profileCard);

        // Thermal protection
        LinearLayout thermalCard = makeCard("Thermal Protection",
                "Choose how the kernel reacts to heat.");
        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            Button btn = makeButton(THERMAL_MODE_NAMES[i], colors.surfaceContainerHigh, colors.onSurface, 48);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
            lp.setMargins(i == 0 ? 0 : dp(4), 0, i == 2 ? 0 : dp(4), 0);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> applyThermalMode(mode, THERMAL_MIN_C + seekThermalLimit.getProgress()));
            thermalButtons[i] = btn;
            tRow.addView(btn);
        }
        thermalCard.addView(tRow);

        tvThermalDesc = new TextView(this);
        tvThermalDesc.setText("Stock thermal protection active.");
        tvThermalDesc.setTextColor(colors.success);
        tvThermalDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvThermalDesc.setTypeface(fontRegular);
        tvThermalDesc.setPadding(dp(4), dp(12), dp(4), dp(4));
        thermalCard.addView(tvThermalDesc);

        customThermalPanel = new LinearLayout(this);
        customThermalPanel.setOrientation(LinearLayout.VERTICAL);
        customThermalPanel.setBackground(makeShape(colors.surfaceContainerHigh, null, 24));
        customThermalPanel.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams ctpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctpLp.setMargins(0, dp(10), 0, 0);
        customThermalPanel.setLayoutParams(ctpLp);

        LinearLayout tempControlRow = new LinearLayout(this);
        tempControlRow.setOrientation(LinearLayout.HORIZONTAL);
        tempControlRow.setGravity(Gravity.CENTER_VERTICAL);

        Button btnMinus = makeButton("-5°", colors.warningContainer, colors.onWarningContainer, 44);
        btnMinus.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(44)));
        btnMinus.setOnClickListener(v -> {
            int next = Math.max(0, seekThermalLimit.getProgress() - 5);
            seekThermalLimit.setProgress(next);
        });

        LinearLayout tempCenter = new LinearLayout(this);
        tempCenter.setOrientation(LinearLayout.VERTICAL);
        tempCenter.setGravity(Gravity.CENTER);
        tempCenter.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvThermalBigVal = new TextView(this);
        tvThermalBigVal.setText("85°C");
        tvThermalBigVal.setTextColor(colors.warning);
        tvThermalBigVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        tvThermalBigVal.setTypeface(fontBlack);
        tvThermalBigVal.setGravity(Gravity.CENTER);

        tvThermalSubVal = new TextView(this);
        tvThermalSubVal.setText("Switch-on: 70°C");
        tvThermalSubVal.setTextColor(colors.onSurfaceVariant);
        tvThermalSubVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvThermalSubVal.setTypeface(fontRegular);
        tvThermalSubVal.setGravity(Gravity.CENTER);

        tempCenter.addView(tvThermalBigVal);
        tempCenter.addView(tvThermalSubVal);

        Button btnPlus = makeButton("+5°", colors.warningContainer, colors.onWarningContainer, 44);
        btnPlus.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(44)));
        btnPlus.setOnClickListener(v -> {
            int next = Math.min(THERMAL_MAX_C - THERMAL_MIN_C, seekThermalLimit.getProgress() + 5);
            seekThermalLimit.setProgress(next);
        });

        tempControlRow.addView(btnMinus);
        tempControlRow.addView(tempCenter);
        tempControlRow.addView(btnPlus);
        customThermalPanel.addView(tempControlRow);

        seekThermalLimit = new SeekBar(this);
        seekThermalLimit.setMax(THERMAL_MAX_C - THERMAL_MIN_C);
        seekThermalLimit.setProgress(85 - THERMAL_MIN_C);
        seekThermalLimit.setPadding(dp(4), dp(12), dp(4), dp(14));
        seekThermalLimit.setProgressTintList(ColorStateList.valueOf(colors.warning));
        seekThermalLimit.setProgressBackgroundTintList(ColorStateList.valueOf(colors.surfaceContainerHighest));
        seekThermalLimit.setThumbTintList(ColorStateList.valueOf(colors.warning));
        seekThermalLimit.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int c = THERMAL_MIN_C + progress;
                tvThermalBigVal.setText(c + "°C");
                tvThermalSubVal.setText("Switch-on: " + Math.max(45, c - 15) + "°C");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        customThermalPanel.addView(seekThermalLimit);

        Button btnApplyThermal = makeButton("Apply Custom Temp",
                colors.warningContainer, colors.onWarningContainer, 48);
        btnApplyThermal.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        btnApplyThermal.setOnClickListener(v ->
                applyThermalMode(1, THERMAL_MIN_C + seekThermalLimit.getProgress()));
        customThermalPanel.addView(btnApplyThermal);
        customThermalPanel.setVisibility(View.GONE);
        thermalCard.addView(customThermalPanel);
        root.addView(thermalCard);

        // Overclock & OCP guard
        LinearLayout ocCard = makeCard("Overclock & Protection",
                "Unlock headroom or protect the power rail.");
        swOverclock = addSwitchTile(ocCard,
                "Overclock Support",
                "2.86 GHz single / 2.65 GHz dual / 2.50 GHz triple / 2.31 GHz quad",
                colors.primary,
                checked -> applyNode("oc_enable", checked ? "1" : "0",
                        checked ? "Overclock enabled" : "Stock frequency cap restored"));

        swOcpGuard = addSwitchTile(ocCard,
                "Dynamic BUCK2 OCP Guard",
                "Graceful step-down & 10s auto-recovery on over-current",
                colors.success,
                checked -> applyNode("ocp_guard", checked ? "1" : "0",
                        checked ? "OCP guard enabled" : "OCP guard disabled"));
        root.addView(ocCard);

        // Frequency locking
        LinearLayout lockCard = makeCard("Frequency Locking",
                "Pin each cluster to a fixed clock.");
        tvBigLockLabel = addFieldLabel(lockCard, "Big Cluster (Active: Unlocked)");
        spBigLock = addSpinner(lockCard, buildFreqLabels(bigFreqKhz));
        tvLitLockLabel = addFieldLabel(lockCard, "Little Cluster (Active: Unlocked)");
        spLitLock = addSpinner(lockCard, buildFreqLabels(litFreqKhz));

        TextView lockHint = new TextView(this);
        lockHint.setText("Locks above 2314 MHz automatically coordinate safe big-core count via cpuhotplug.");
        lockHint.setTextColor(colors.onSurfaceVariant);
        lockHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lockHint.setTypeface(fontRegular);
        lockHint.setPadding(dp(2), dp(10), dp(2), dp(14));
        lockCard.addView(lockHint);

        LinearLayout lockBtns = new LinearLayout(this);
        lockBtns.setOrientation(LinearLayout.HORIZONTAL);

        Button btnApplyLock = makeButton("Apply Lock", colors.primary, colors.onPrimary, 50);
        LinearLayout.LayoutParams lpApply = new LinearLayout.LayoutParams(0, dp(50), 1f);
        lpApply.setMargins(0, 0, dp(5), 0);
        btnApplyLock.setLayoutParams(lpApply);
        btnApplyLock.setOnClickListener(v -> {
            int bigIdx = Math.min(spBigLock.getSelectedItemPosition(), bigFreqKhz.length - 1);
            int litIdx = Math.min(spLitLock.getSelectedItemPosition(), litFreqKhz.length - 1);
            int bigKhz = bigFreqKhz[Math.max(0, bigIdx)];
            int litKhz = litFreqKhz[Math.max(0, litIdx)];
            io.execute(() -> {
                applySafeBigCoresForFreq(bigKhz);
                boolean ok1 = RootShell.writeNode(SYS_ROOT + "/freq_lock_big", String.valueOf(bigKhz));
                boolean ok2 = RootShell.writeNode(SYS_ROOT + "/freq_lock_lit", String.valueOf(litKhz));
                mainHandler.post(() -> {
                    Toast.makeText(this, (ok1 && ok2) ? "Frequency lock applied" : "Root write failed",
                            Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            });
        });

        Button btnUnlockAll = makeButton("Unlock All", colors.surfaceContainerHigh, colors.onSurface, 50);
        LinearLayout.LayoutParams lpUnlock = new LinearLayout.LayoutParams(0, dp(50), 1f);
        lpUnlock.setMargins(dp(5), 0, 0, 0);
        btnUnlockAll.setLayoutParams(lpUnlock);
        btnUnlockAll.setOnClickListener(v -> io.execute(() -> {
            RootShell.writeNode(SYS_ROOT + "/freq_lock_big", "0");
            RootShell.writeNode(SYS_ROOT + "/freq_lock_lit", "0");
            applySafeBigCoresForFreq(0);
            mainHandler.post(() -> {
                spBigLock.setSelection(0, false);
                spLitLock.setSelection(0, false);
                Toast.makeText(this, "Frequencies unlocked & all cores online", Toast.LENGTH_SHORT).show();
                refreshStatus();
            });
        }));

        lockBtns.addView(btnApplyLock);
        lockBtns.addView(btnUnlockAll);
        lockCard.addView(lockBtns);
        root.addView(lockCard);

        TextView footer = new TextView(this);
        footer.setText("Material 3 · Tonal Spot · Dynamic (" + M3Colors.hex(colors.seed) + ")");
        footer.setTypeface(fontRegular);
        footer.setTextColor(colors.onSurfaceVariant);
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(6), 0, 0);
        root.addView(footer);

        return scroll;
    }

    // ---------------------------------------------------------------------------------------
    // Material 3 Expressive components
    // ---------------------------------------------------------------------------------------

    private LinearLayout makeCard(String titleText, String supportingText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeShape(colors.surfaceContainer, null, 28));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(16));
        card.setLayoutParams(lp);

        TextView header = new TextView(this);
        header.setText(titleText);
        header.setTextColor(colors.onSurface);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        header.setTypeface(fontBold);
        header.setPadding(dp(2), 0, 0, dp(4));
        card.addView(header);

        if (supportingText != null) {
            TextView supporting = new TextView(this);
            supporting.setText(supportingText);
            supporting.setTextColor(colors.onSurfaceVariant);
            supporting.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        supporting.setTypeface(fontRegular);
            supporting.setPadding(dp(2), 0, 0, dp(14));
            card.addView(supporting);
        }
        return card;
    }

    private LinearLayout makeBentoTile(int bg, int fg, String label, boolean isLeft) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(makeShape(bg, null, 28));
        tile.setPadding(dp(16), dp(16), dp(16), dp(16));
        tile.setMinimumHeight(dp(112));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(isLeft ? 0 : dp(5), 0, isLeft ? dp(5) : 0, 0);
        tile.setLayoutParams(lp);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(fg);
        tvLabel.setAlpha(0.8f);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvLabel.setLetterSpacing(0.08f);
        tvLabel.setTypeface(fontBold);

        TextView tvVal = new TextView(this);
        tvVal.setText("--");
        tvVal.setTextColor(fg);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        tvVal.setTypeface(fontBlack);
        tvVal.setPadding(0, dp(4), 0, dp(2));

        TextView tvSub = new TextView(this);
        tvSub.setText("--");
        tvSub.setTextColor(fg);
        tvSub.setAlpha(0.85f);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTypeface(fontRegular);

        tile.addView(tvLabel);
        tile.addView(tvVal);
        tile.addView(tvSub);
        return tile;
    }

    private void tintTile(LinearLayout tile, int bg, int fg) {
        tile.setBackground(makeShape(bg, null, 28));
        for (int i = 0; i < tile.getChildCount(); i++) {
            View child = tile.getChildAt(i);
            if (child instanceof TextView) ((TextView) child).setTextColor(fg);
        }
    }

    private Button makeButton(String text, int container, int content, int heightDp) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(fontBold);
        btn.setTextColor(content);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(10), 0, dp(10), 0);
        btn.setStateListAnimator(null);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(0);
        btn.setMinimumHeight(0);

        GradientDrawable shape = new GradientDrawable();
        shape.setColor(container);
        shape.setCornerRadius(dp(heightDp / 2));
        buttonShapes.put(btn, shape);
        buttonColors.put(btn, container);
        btn.setBackground(new RippleDrawable(ripple(content), shape, shape));
        return btn;
    }

    /** Material 3 Expressive shape morph: corner radius + container color animate together. */
    private void styleButton(Button btn, int container, int content, int radiusDp, boolean animate) {
        GradientDrawable shape = buttonShapes.get(btn);
        if (shape == null) return;
        ValueAnimator running = buttonAnims.remove(btn);
        if (running != null) running.cancel();

        int fromColor = buttonColors.containsKey(btn) ? buttonColors.get(btn) : container;
        int fromText = btn.getCurrentTextColor();
        float fromRadius = shape.getCornerRadius();
        float toRadius = dp(radiusDp);

        if (!animate) {
            shape.setColor(container);
            shape.setCornerRadius(toRadius);
            btn.setTextColor(content);
            buttonColors.put(btn, container);
            btn.invalidate();
            return;
        }

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(180);
        ArgbEvaluator evaluator = new ArgbEvaluator();
        anim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            int color = (Integer) evaluator.evaluate(t, fromColor, container);
            shape.setColor(color);
            shape.setCornerRadius(fromRadius + (toRadius - fromRadius) * t);
            btn.setTextColor((Integer) evaluator.evaluate(t, fromText, content));
            buttonColors.put(btn, color);
            btn.invalidate();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (buttonAnims.get(btn) == animation) buttonAnims.remove(btn);
            }
        });
        buttonAnims.put(btn, anim);
        anim.start();
    }

    private Switch addSwitchTile(LinearLayout parent, String titleText, String subtitleText,
                                 int titleColor, ToggleCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(makeShape(colors.surfaceContainerHigh, null, 22));
        row.setPadding(dp(16), dp(14), dp(12), dp(14));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(rlp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(titleText);
        tvTitle.setTextColor(titleColor);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTitle.setTypeface(fontBold);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitleText);
        tvSub.setTextColor(colors.onSurfaceVariant);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTypeface(fontRegular);
        tvSub.setPadding(0, dp(2), dp(10), 0);

        textCol.addView(tvTitle);
        textCol.addView(tvSub);

        Switch sw = new Switch(this);
        tintSwitch(sw);
        sw.setShowText(false);
        sw.setContentDescription(titleText);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingUi) cb.onToggle(isChecked);
        });

        row.addView(textCol);
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private void tintSwitch(Switch sw) {
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{}
        };
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{colors.onPrimary, colors.outline}));
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{colors.primary, colors.surfaceContainerHighest}));
    }

    private TextView addFieldLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(colors.onSurfaceVariant);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(fontMedium);
        tv.setPadding(dp(2), dp(6), 0, dp(6));
        parent.addView(tv);
        return tv;
    }

    private Spinner addSpinner(LinearLayout parent, String[] items) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable shape = makeShape(colors.surfaceContainerHigh, colors.outlineVariant, 20);
        wrap.setBackground(new RippleDrawable(ripple(colors.onSurface), shape, shape));
        wrap.setPadding(dp(16), 0, dp(12), 0);
        wrap.setMinimumHeight(dp(52));

        Spinner sp = new Spinner(this);
        sp.setAdapter(new M3SpinnerAdapter(items));
        sp.setBackground(null);
        sp.setPadding(0, 0, 0, 0);
        sp.setPopupBackgroundDrawable(makeShape(colors.surfaceContainerHigh, colors.outlineVariant, 16));
        sp.setDropDownVerticalOffset(dp(6));
        wrap.addView(sp, new LinearLayout.LayoutParams(0, dp(52), 1f));

        TextView arrow = new TextView(this);
        arrow.setText("▾");
        arrow.setTextColor(colors.onSurfaceVariant);
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        arrow.setPadding(dp(8), 0, dp(2), 0);
        wrap.addView(arrow);

        wrap.setOnClickListener(v -> sp.performClick());
        parent.addView(wrap);
        return sp;
    }

    private void setSpinnerAdapter(Spinner sp, String[] items) {
        sp.setAdapter(new M3SpinnerAdapter(items));
    }

    private final class M3SpinnerAdapter extends ArrayAdapter<String> {
        M3SpinnerAdapter(String[] items) {
            super(MainActivity.this, android.R.layout.simple_spinner_item, items);
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            TextView tv = (TextView) super.getView(position, convertView, parent);
            tv.setTextColor(colors.onSurface);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setTypeface(fontMedium);
            tv.setPadding(0, 0, 0, 0);
            return tv;
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
            tv.setTextColor(colors.onSurface);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setBackgroundColor(colors.surfaceContainerHigh);
            tv.setTypeface(fontRegular);
            tv.setPadding(dp(16), dp(14), dp(16), dp(14));
            return tv;
        }
    }

    private void setSpinnerByKhz(Spinner sp, int[] values, int target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) {
                if (sp.getSelectedItemPosition() != i) {
                    sp.setSelection(i, false);
                }
                return;
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Appearance dialog: theme mode + live dynamic color status (SPEC_2025, Tonal Spot)
    // ---------------------------------------------------------------------------------------

    private void showThemeDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(6), dp(6), dp(6), dp(6));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(makeShape(colors.surfaceContainerHigh, null, 28));
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        scroll.addView(box);

        TextView title = new TextView(this);
        title.setText("Appearance");
        title.setTextColor(colors.onSurface);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(fontBlack);
        box.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("All colors are generated dynamically from your device using Material 3 (SPEC_2025 · Tonal Spot).");
        subtitle.setTextColor(colors.onSurfaceVariant);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTypeface(fontRegular);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        box.addView(subtitle);

        addSectionLabel(box, "Theme mode");
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] modes = {"System", "Light", "Dark"};
        for (int i = 0; i < modes.length; i++) {
            final int mode = i;
            Button btn = makeButton(modes[i], colors.surfaceContainerHighest, colors.onSurfaceVariant, 46);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            lp.setMargins(i == 0 ? 0 : dp(4), 0, i == 2 ? 0 : dp(4), 0);
            btn.setLayoutParams(lp);
            boolean active = prefs.mode == mode;
            styleButton(btn, active ? colors.primaryContainer : colors.surfaceContainerHighest,
                    active ? colors.onPrimaryContainer : colors.onSurfaceVariant, 23, false);
            btn.setOnClickListener(v -> {
                dialog.dismiss();
                applyThemeChange(mode);
            });
            modeRow.addView(btn);
        }
        box.addView(modeRow);

        LinearLayout infoRow = new LinearLayout(this);
        infoRow.setOrientation(LinearLayout.HORIZONTAL);
        infoRow.setGravity(Gravity.CENTER_VERTICAL);
        infoRow.setBackground(makeShape(colors.surfaceContainerHighest, null, 20));
        infoRow.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irlp.setMargins(0, dp(16), 0, dp(4));
        infoRow.setLayoutParams(irlp);

        View swatch = new View(this);
        swatch.setBackground(makeShape(colors.primary, colors.outlineVariant, 14));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(28), dp(28));
        slp.setMargins(0, 0, dp(14), 0);
        swatch.setLayoutParams(slp);

        LinearLayout infoText = new LinearLayout(this);
        infoText.setOrientation(LinearLayout.VERTICAL);
        infoText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView infoTitle = new TextView(this);
        infoTitle.setText("Dynamic colors active");
        infoTitle.setTextColor(colors.onSurface);
        infoTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        infoTitle.setTypeface(fontBold);

        TextView infoSub = new TextView(this);
        infoSub.setText("Seed " + M3Colors.hex(colors.seed) + " · Tonal Spot · SPEC_2025");
        infoSub.setTextColor(colors.onSurfaceVariant);
        infoSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        infoSub.setTypeface(fontRegular);
        infoSub.setPadding(0, dp(2), 0, 0);

        infoText.addView(infoTitle);
        infoText.addView(infoSub);
        infoRow.addView(swatch);
        infoRow.addView(infoText);
        box.addView(infoRow);

        Button done = makeButton("Done", colors.primary, colors.onPrimary, 50);
        LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        doneLp.setMargins(0, dp(18), 0, 0);
        done.setLayoutParams(doneLp);
        done.setOnClickListener(v -> dialog.dismiss());
        box.addView(done);

        dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(window.getAttributes());
            lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.55f;
            lp.gravity = Gravity.CENTER;
            window.setAttributes(lp);
        }
        dialog.show();
    }

    private void addSectionLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(colors.onSurfaceVariant);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setLetterSpacing(0.06f);
        tv.setTypeface(fontBold);
        tv.setPadding(dp(2), dp(18), 0, dp(8));
        parent.addView(tv);
    }

    private void applyThemeChange(int mode) {
        prefs.mode = mode;
        prefs.save(this);
        recreate();
    }

    // ---------------------------------------------------------------------------------------
    // Kernel control
    // ---------------------------------------------------------------------------------------

    private void applySafeBigCoresForFreq(int bigKhz) {
        int maxBig = bigFreqKhz.length > 1 ? bigFreqKhz[1] : 2860000;
        if (bigKhz > 2652000) {
            RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "5");
            RootShell.writeNode("/sys/power/cpufreq_max_limit", String.valueOf(bigKhz));
            RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", String.valueOf(bigKhz));
        } else if (bigKhz == 2652000) {
            RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "6");
            RootShell.writeNode("/sys/power/cpufreq_max_limit", "2652000");
            RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", "2652000");
        } else if (bigKhz == 2496000) {
            RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "7");
            RootShell.writeNode("/sys/power/cpufreq_max_limit", "2496000");
            RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", "2496000");
        } else {
            RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "8");
            RootShell.writeNode("/sys/power/cpufreq_max_limit", "-1");
            RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", String.valueOf(maxBig));
        }
    }

    private void applyThermalMode(int mode, int limitC) {
        io.execute(() -> {
            int clamped = Math.max(THERMAL_MIN_C, Math.min(THERMAL_MAX_C, limitC));
            if (mode == 0) {
                for (int z = 0; z <= 2; z++) {
                    RootShell.writeNode("/sys/class/thermal/thermal_zone" + z + "/trip_point_1_temp", "60000");
                    RootShell.writeNode("/sys/class/thermal/thermal_zone" + z + "/trip_point_2_temp", "83000");
                }
                RootShell.writeNode(SYS_ROOT + "/thermal_mode", "0");
            } else if (mode == 1) {
                int swOnMc = Math.max(45, clamped - 15) * 1000;
                int ctrlMc = clamped * 1000;
                RootShell.writeNode(SYS_ROOT + "/thermal_limit_c", String.valueOf(clamped));
                RootShell.writeNode(SYS_ROOT + "/thermal_mode", "1");
                for (int z = 0; z <= 2; z++) {
                    RootShell.writeNode("/sys/class/thermal/thermal_zone" + z + "/trip_point_1_temp", String.valueOf(swOnMc));
                    RootShell.writeNode("/sys/class/thermal/thermal_zone" + z + "/trip_point_2_temp", String.valueOf(ctrlMc));
                }
            } else {
                RootShell.writeNode(SYS_ROOT + "/thermal_mode", "2");
            }
            mainHandler.post(() -> {
                String msg = mode == 0 ? "Thermal: Stock protection restored"
                        : (mode == 1 ? "Thermal: Custom limit " + clamped + "°C applied"
                        : "Thermal: Full Off (SW limits & SW reboot bypassed)");
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                refreshStatus();
            });
        });
    }

    private void applyNode(String node, String value, String toastMsg) {
        if (updatingUi) return;
        io.execute(() -> {
            boolean ok = RootShell.writeNode(SYS_ROOT + "/" + node, value);
            mainHandler.post(() -> {
                Toast.makeText(this, ok ? toastMsg : "Root or /sys/kernel/arr3sx unavailable",
                        Toast.LENGTH_SHORT).show();
                refreshStatus();
            });
        });
    }

    private void refreshStatus() {
        io.execute(() -> {
            String raw = RootShell.readNode(SYS_ROOT + "/status");
            String tempRaw = RootShell.readNode("/sys/class/thermal/thermal_zone0/temp");
            String onlineRaw = RootShell.readNode("/sys/devices/system/cpu/online");
            String maxBigRaw = RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq");
            Map<String, String> map = new HashMap<>();
            if (!raw.isEmpty()) {
                for (String line : raw.split("\n")) {
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        map.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
                    }
                }
            }
            mainHandler.post(() -> updateUi(map, tempRaw, onlineRaw, maxBigRaw));
        });
    }

    private void updateUi(Map<String, String> m, String tempRaw, String onlineRaw, String maxBigRaw) {
        if (m.isEmpty()) {
            tvKernelChip.setText("● No Hook");
            tvKernelChip.setTextColor(colors.onErrorContainer);
            tvKernelChip.setBackground(makeShape(colors.errorContainer, null, 24));
            return;
        }
        updatingUi = true;
        try {
            String kName = m.getOrDefault("kernel", "arr3sx_kernel");
            String kVer = m.getOrDefault("version", "1.0");
            tvKernelChip.setText("● " + kName + " " + kVer);
            tvKernelChip.setTextColor(colors.onPrimaryContainer);
            tvKernelChip.setBackground(makeShape(colors.primaryContainer, null, 24));

            int bigCur = parseInt(m.get("big_cur_khz"), 0);
            int litCur = parseInt(m.get("lit_cur_khz"), 0);
            int bigLock = parseInt(m.get("freq_lock_big"), 0);
            int litLock = parseInt(m.get("freq_lock_lit"), 0);
            int maxBig = parseInt(maxBigRaw, 0);

            tvBigVal.setText((bigCur / 1000) + " MHz");
            tvBigSub.setText(bigLock > 0 ? "Locked " + (bigLock / 1000) + " MHz"
                    : "Max " + (maxBig / 1000) + " MHz");

            tvLitVal.setText((litCur / 1000) + " MHz");
            tvLitSub.setText(litLock > 0 ? "Locked " + (litLock / 1000) + " MHz" : "Dynamic");

            float tempC = parseInt(tempRaw, 0) / 1000f;
            tvTempVal.setText(String.format("%.1f°C", tempC));
            int tMode = parseInt(m.get("thermal_mode"), parseInt(m.get("thermal_bypass"), 0) == 1 ? 2 : 0);
            int tLimitC = parseInt(m.get("thermal_limit_c"), 85);
            tvTempSub.setText(tMode == 0 ? "Stock" : (tMode == 1 ? "Limit " + tLimitC + "°C" : "Full Off"));

            if (tempC >= 80f) {
                tintTile(tileTemp, colors.errorContainer, colors.onErrorContainer);
            } else if (tempC >= 65f) {
                tintTile(tileTemp, colors.warningContainer, colors.onWarningContainer);
            } else {
                tintTile(tileTemp, colors.successContainer, colors.onSuccessContainer);
            }

            int ocpGuard = parseInt(m.get("ocp_guard"), 1);
            int ocpEvents = parseInt(m.get("ocp_events"), 0);
            tvCoreVal.setText(onlineRaw.isEmpty() ? "--" : onlineRaw);
            tvCoreSub.setText("OCP " + (ocpGuard == 1 ? "ON" : "OFF") + " • " + ocpEvents + " ev");

            tvBigLockLabel.setText("Big Cluster (Active: "
                    + (bigLock > 0 ? (bigLock / 1000) + " MHz" : "Unlocked") + ")");
            tvLitLockLabel.setText("Little Cluster (Active: "
                    + (litLock > 0 ? (litLock / 1000) + " MHz" : "Unlocked") + ")");

            int profile = parseInt(m.get("profile"), 1);
            if (profile != lastProfile) {
                for (int i = 0; i < 4; i++) {
                    boolean active = (i == profile);
                    int fill = active ? (i == 2 ? colors.errorContainer : colors.primaryContainer)
                            : colors.surfaceContainerHigh;
                    int fg = active ? (i == 2 ? colors.onErrorContainer : colors.onPrimaryContainer)
                            : colors.onSurface;
                    styleButton(profileButtons[i], fill, fg, active ? 26 : 16, lastProfile >= 0);
                }
                lastProfile = profile;
            }

            if (tMode != lastThermalMode) {
                for (int i = 0; i < 3; i++) {
                    boolean active = (i == tMode);
                    int fill = active ? (i == 0 ? colors.successContainer
                            : (i == 1 ? colors.warningContainer : colors.errorContainer))
                            : colors.surfaceContainerHigh;
                    int fg = active ? (i == 0 ? colors.onSuccessContainer
                            : (i == 1 ? colors.onWarningContainer : colors.onErrorContainer))
                            : colors.onSurface;
                    styleButton(thermalButtons[i], fill, fg, active ? 24 : 16, lastThermalMode >= 0);
                }
                lastThermalMode = tMode;
            }

            customThermalPanel.setVisibility(tMode == 1 ? View.VISIBLE : View.GONE);
            if (tMode == 0) {
                tvThermalDesc.setText("Stock thermal protection active (60°C switch-on / 83°C throttle / 115°C critical).");
                tvThermalDesc.setTextColor(colors.success);
            } else if (tMode == 1) {
                tvThermalDesc.setText("Custom limit active: switch-on " + Math.max(45, tLimitC - 15)
                        + "°C, target " + tLimitC + "°C.");
                tvThermalDesc.setTextColor(colors.warning);
                if (!thermalSeekInitialized) {
                    int clamped = Math.max(THERMAL_MIN_C, Math.min(THERMAL_MAX_C, tLimitC));
                    seekThermalLimit.setProgress(clamped - THERMAL_MIN_C);
                    thermalSeekInitialized = true;
                }
            } else {
                tvThermalDesc.setText("All software thermal limits & software critical reboot disabled.");
                tvThermalDesc.setTextColor(colors.error);
            }

            swOverclock.setChecked(parseInt(m.get("oc_enable"), 1) == 1);
            swOcpGuard.setChecked(ocpGuard == 1);

            if (!spinnersInitialized && freqsLoaded) {
                setSpinnerByKhz(spBigLock, bigFreqKhz, bigLock);
                setSpinnerByKhz(spLitLock, litFreqKhz, litLock);
                spinnersInitialized = true;
            }
        } finally {
            updatingUi = false;
        }
    }

    // ---------------------------------------------------------------------------------------
    // Small helpers
    // ---------------------------------------------------------------------------------------

    private GradientDrawable makeShape(int fill, Integer stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        if (stroke != null) {
            d.setStroke(dp(1), stroke);
        }
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private ColorStateList ripple(int content) {
        return ColorStateList.valueOf(Color.argb(36, Color.red(content), Color.green(content), Color.blue(content)));
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private int parseInt(String s, int fallback) {
        if (s == null || s.isEmpty()) return fallback;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private interface ToggleCallback {
        void onToggle(boolean checked);
    }
}

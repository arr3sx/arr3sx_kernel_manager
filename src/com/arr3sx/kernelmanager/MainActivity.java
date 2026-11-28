package com.arr3sx.kernelmanager;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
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

    // Material 3 Expressive Dark Tonal Palette
    private static final String M3_SURFACE = "#111318";
    private static final String M3_SURFACE_CONTAINER = "#1D2026";
    private static final String M3_SURFACE_HIGH = "#272B34";
    private static final String M3_ON_SURFACE = "#E2E2E9";
    private static final String M3_ON_SURFACE_VAR = "#A9AFBE";
    private static final String M3_OUTLINE_VAR = "#3B404D";

    private static final String M3_PRIMARY = "#ADC6FF";
    private static final String M3_ON_PRIMARY = "#0E2F60";
    private static final String M3_PRIMARY_CONTAINER = "#2B4578";
    private static final String M3_ON_PRIMARY_CONTAINER = "#D8E2FF";

    private static final String M3_SECONDARY_CONTAINER = "#384357";
    private static final String M3_ON_SECONDARY_CONTAINER = "#DAE2F9";

    private static final String M3_TERTIARY_CONTAINER = "#4E3856";
    private static final String M3_ON_TERTIARY_CONTAINER = "#F8D8FF";

    private static final String M3_SUCCESS_CONTAINER = "#164A2D";
    private static final String M3_ON_SUCCESS = "#9CF4B8";

    private static final String M3_WARNING_CONTAINER = "#563F00";
    private static final String M3_ON_WARNING = "#FFDF9C";

    private static final String M3_ERROR_CONTAINER = "#7C181C";
    private static final String M3_ON_ERROR = "#FFDAD6";

    private int[] bigFreqKhz = {
            0, 2860000, 2704000, 2652000, 2496000, 2314000, 2106000, 1794000, 1469000, 1066000, 650000
    };
    private int[] litFreqKhz = {
            0, 1794000, 1690000, 1586000, 1456000, 1248000, 1053000, 832000, 455000
    };

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean updatingUi = false;
    private boolean spinnersInitialized = false;
    private boolean thermalSeekInitialized = false;
    private boolean freqsLoaded = false;
    private boolean polling = false;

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
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        loadDynamicFrequencies();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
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
        io.shutdownNow();
        super.onDestroy();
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
        scroll.setBackgroundColor(Color.parseColor(M3_SURFACE));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(26), dp(18), dp(36));
        scroll.addView(root);

        // Expressive Hero Header
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(2), 0, dp(2), dp(18));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("arr3sx");
        title.setTextColor(Color.parseColor(M3_ON_SURFACE));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));

        TextView subtitle = new TextView(this);
        subtitle.setText("Kernel Manager");
        subtitle.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        titleCol.addView(title);
        titleCol.addView(subtitle);

        tvKernelChip = new TextView(this);
        tvKernelChip.setText("Checking...");
        tvKernelChip.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        tvKernelChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvKernelChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvKernelChip.setPadding(dp(14), dp(8), dp(14), dp(8));
        tvKernelChip.setBackground(makeShape(M3_SURFACE_HIGH, null, 24));

        headerRow.addView(titleCol);
        headerRow.addView(tvKernelChip);
        root.addView(headerRow);

        // Bento Telemetry Grid (2x2 Expressive Squircle Tiles)
        LinearLayout bentoRow1 = new LinearLayout(this);
        bentoRow1.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow1.setPadding(0, 0, 0, dp(10));

        LinearLayout tileBig = makeBentoTile(M3_PRIMARY_CONTAINER, M3_ON_PRIMARY_CONTAINER, "BIG CLUSTER", true);
        tvBigVal = (TextView) tileBig.getChildAt(1);
        tvBigSub = (TextView) tileBig.getChildAt(2);

        LinearLayout tileLit = makeBentoTile(M3_SECONDARY_CONTAINER, M3_ON_SECONDARY_CONTAINER, "LITTLE CLUSTER", false);
        tvLitVal = (TextView) tileLit.getChildAt(1);
        tvLitSub = (TextView) tileLit.getChildAt(2);

        bentoRow1.addView(tileBig);
        bentoRow1.addView(tileLit);
        root.addView(bentoRow1);

        LinearLayout bentoRow2 = new LinearLayout(this);
        bentoRow2.setOrientation(LinearLayout.HORIZONTAL);
        bentoRow2.setPadding(0, 0, 0, dp(18));

        tileTemp = makeBentoTile(M3_SUCCESS_CONTAINER, M3_ON_SUCCESS, "SOC TEMP", true);
        tvTempVal = (TextView) tileTemp.getChildAt(1);
        tvTempSub = (TextView) tileTemp.getChildAt(2);

        LinearLayout tileCore = makeBentoTile(M3_TERTIARY_CONTAINER, M3_ON_TERTIARY_CONTAINER, "CORES & OCP", false);
        tvCoreVal = (TextView) tileCore.getChildAt(1);
        tvCoreSub = (TextView) tileCore.getChildAt(2);

        bentoRow2.addView(tileTemp);
        bentoRow2.addView(tileCore);
        root.addView(bentoRow2);

        // Section 1: Performance State
        LinearLayout profileCard = makeExpressiveCard("Performance State");
        LinearLayout pRow1 = new LinearLayout(this);
        pRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout pRow2 = new LinearLayout(this);
        pRow2.setOrientation(LinearLayout.HORIZONTAL);
        pRow2.setPadding(0, dp(8), 0, 0);

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button btn = makeExpressiveButton(PROFILE_NAMES[i], M3_SURFACE_HIGH, M3_ON_SURFACE, 16);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
            lp.setMargins(i % 2 == 0 ? 0 : dp(4), 0, i % 2 == 0 ? dp(4) : 0, 0);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> applyNode("profile", String.valueOf(idx), "Profile: " + PROFILE_NAMES[idx]));
            profileButtons[i] = btn;
            (i < 2 ? pRow1 : pRow2).addView(btn);
        }
        profileCard.addView(pRow1);
        profileCard.addView(pRow2);
        root.addView(profileCard);

        // Section 2: Thermal Protection (3 Modes)
        LinearLayout thermalCard = makeExpressiveCard("Thermal Protection");
        LinearLayout tRow = new LinearLayout(this);
        tRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            Button btn = makeExpressiveButton(THERMAL_MODE_NAMES[i], M3_SURFACE_HIGH, M3_ON_SURFACE, 16);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            lp.setMargins(i == 0 ? 0 : dp(4), 0, i == 2 ? 0 : dp(4), 0);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> applyThermalMode(mode, THERMAL_MIN_C + seekThermalLimit.getProgress()));
            thermalButtons[i] = btn;
            tRow.addView(btn);
        }
        thermalCard.addView(tRow);

        tvThermalDesc = new TextView(this);
        tvThermalDesc.setText("Stock thermal protection active.");
        tvThermalDesc.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        tvThermalDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvThermalDesc.setPadding(dp(4), dp(12), dp(4), dp(4));
        thermalCard.addView(tvThermalDesc);

        customThermalPanel = new LinearLayout(this);
        customThermalPanel.setOrientation(LinearLayout.VERTICAL);
        customThermalPanel.setBackground(makeShape(M3_SURFACE_HIGH, null, 20));
        customThermalPanel.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams ctpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctpLp.setMargins(0, dp(10), 0, 0);
        customThermalPanel.setLayoutParams(ctpLp);

        LinearLayout tempControlRow = new LinearLayout(this);
        tempControlRow.setOrientation(LinearLayout.HORIZONTAL);
        tempControlRow.setGravity(Gravity.CENTER_VERTICAL);

        Button btnMinus = makeExpressiveButton("-5°", M3_WARNING_CONTAINER, M3_ON_WARNING, 22);
        btnMinus.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(42)));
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
        tvThermalBigVal.setTextColor(Color.parseColor(M3_ON_WARNING));
        tvThermalBigVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        tvThermalBigVal.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tvThermalBigVal.setGravity(Gravity.CENTER);

        tvThermalSubVal = new TextView(this);
        tvThermalSubVal.setText("Switch-on: 70°C");
        tvThermalSubVal.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        tvThermalSubVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvThermalSubVal.setGravity(Gravity.CENTER);

        tempCenter.addView(tvThermalBigVal);
        tempCenter.addView(tvThermalSubVal);

        Button btnPlus = makeExpressiveButton("+5°", M3_WARNING_CONTAINER, M3_ON_WARNING, 22);
        btnPlus.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(42)));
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
        seekThermalLimit.setPadding(dp(4), dp(10), dp(4), dp(12));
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

        Button btnApplyThermal = makeExpressiveButton("Apply Custom Temp", M3_WARNING_CONTAINER, M3_ON_WARNING, 24);
        btnApplyThermal.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        btnApplyThermal.setOnClickListener(v ->
                applyThermalMode(1, THERMAL_MIN_C + seekThermalLimit.getProgress()));
        customThermalPanel.addView(btnApplyThermal);
        customThermalPanel.setVisibility(View.GONE);
        thermalCard.addView(customThermalPanel);
        root.addView(thermalCard);

        // Section 3: Overclock & OCP Guard
        LinearLayout ocCard = makeExpressiveCard("Overclock & Protection");
        swOverclock = addExpressiveSwitchTile(ocCard,
                "Overclock Support",
                "Enables 2.86 GHz single / 2.65 GHz dual / 2.50 GHz triple / 2.31 GHz quad",
                M3_PRIMARY,
                checked -> applyNode("oc_enable", checked ? "1" : "0",
                        checked ? "Overclock enabled" : "Stock frequency cap restored"));

        swOcpGuard = addExpressiveSwitchTile(ocCard,
                "Dynamic BUCK2 OCP Guard",
                "Graceful step-down & 10s auto-recovery on over-current",
                M3_ON_SUCCESS,
                checked -> applyNode("ocp_guard", checked ? "1" : "0",
                        checked ? "OCP guard enabled" : "OCP guard disabled"));
        root.addView(ocCard);

        // Section 4: Frequency Locking
        LinearLayout lockCard = makeExpressiveCard("Frequency Locking");
        tvBigLockLabel = addFieldLabel(lockCard, "Big Cluster (Active: Unlocked)");
        spBigLock = addExpressiveSpinner(lockCard, buildFreqLabels(bigFreqKhz));
        tvLitLockLabel = addFieldLabel(lockCard, "Little Cluster (Active: Unlocked)");
        spLitLock = addExpressiveSpinner(lockCard, buildFreqLabels(litFreqKhz));

        TextView lockHint = new TextView(this);
        lockHint.setText("Locks above 2314 MHz automatically coordinate safe big-core count via cpuhotplug.");
        lockHint.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        lockHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lockHint.setPadding(dp(2), dp(10), dp(2), dp(14));
        lockCard.addView(lockHint);

        LinearLayout lockBtns = new LinearLayout(this);
        lockBtns.setOrientation(LinearLayout.HORIZONTAL);

        Button btnApplyLock = makeExpressiveButton("Apply Lock", M3_PRIMARY, M3_ON_PRIMARY, 24);
        LinearLayout.LayoutParams lpApply = new LinearLayout.LayoutParams(0, dp(48), 1f);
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
                    Toast.makeText(this, (ok1 && ok2) ? "Frequency lock applied" : "Root write failed", Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            });
        });

        Button btnUnlockAll = makeExpressiveButton("Unlock All", M3_SURFACE_HIGH, M3_ON_SURFACE, 24);
        LinearLayout.LayoutParams lpUnlock = new LinearLayout.LayoutParams(0, dp(48), 1f);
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

        return scroll;
    }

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
                Toast.makeText(this, ok ? toastMsg : "Root or /sys/kernel/arr3sx unavailable", Toast.LENGTH_SHORT).show();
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
            tvKernelChip.setTextColor(Color.parseColor(M3_ON_ERROR));
            tvKernelChip.setBackground(makeShape(M3_ERROR_CONTAINER, null, 24));
            return;
        }
        updatingUi = true;
        try {
            String kName = m.getOrDefault("kernel", "arr3sx_kernel");
            String kVer = m.getOrDefault("version", "1.0");
            tvKernelChip.setText("● " + kName + " " + kVer);
            tvKernelChip.setTextColor(Color.parseColor(M3_ON_SUCCESS));
            tvKernelChip.setBackground(makeShape(M3_SUCCESS_CONTAINER, null, 24));

            int bigCur = parseInt(m.get("big_cur_khz"), 0);
            int litCur = parseInt(m.get("lit_cur_khz"), 0);
            int bigLock = parseInt(m.get("freq_lock_big"), 0);
            int litLock = parseInt(m.get("freq_lock_lit"), 0);
            int maxBig = parseInt(maxBigRaw, 0);

            tvBigVal.setText((bigCur / 1000) + " MHz");
            tvBigSub.setText(bigLock > 0 ? "Locked " + (bigLock / 1000) + " MHz" : "Max " + (maxBig / 1000) + " MHz");

            tvLitVal.setText((litCur / 1000) + " MHz");
            tvLitSub.setText(litLock > 0 ? "Locked " + (litLock / 1000) + " MHz" : "Dynamic");

            float tempC = parseInt(tempRaw, 0) / 1000f;
            tvTempVal.setText(String.format("%.1f°C", tempC));
            int tMode = parseInt(m.get("thermal_mode"), parseInt(m.get("thermal_bypass"), 0) == 1 ? 2 : 0);
            int tLimitC = parseInt(m.get("thermal_limit_c"), 85);
            tvTempSub.setText(tMode == 0 ? "Stock" : (tMode == 1 ? "Limit " + tLimitC + "°C" : "Full Off"));

            if (tempC >= 80f) {
                tileTemp.setBackground(makeShape(M3_ERROR_CONTAINER, null, 28));
                tvTempVal.setTextColor(Color.parseColor(M3_ON_ERROR));
            } else if (tempC >= 65f) {
                tileTemp.setBackground(makeShape(M3_WARNING_CONTAINER, null, 28));
                tvTempVal.setTextColor(Color.parseColor(M3_ON_WARNING));
            } else {
                tileTemp.setBackground(makeShape(M3_SUCCESS_CONTAINER, null, 28));
                tvTempVal.setTextColor(Color.parseColor(M3_ON_SUCCESS));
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
            for (int i = 0; i < 4; i++) {
                boolean active = (i == profile);
                String fill = active ? (i == 2 ? M3_ERROR_CONTAINER : M3_PRIMARY_CONTAINER) : M3_SURFACE_HIGH;
                String fg = active ? (i == 2 ? M3_ON_ERROR : M3_ON_PRIMARY_CONTAINER) : M3_ON_SURFACE;
                profileButtons[i].setBackground(makeRipple(fill, active ? 26 : 16));
                profileButtons[i].setTextColor(Color.parseColor(fg));
            }

            for (int i = 0; i < 3; i++) {
                boolean active = (i == tMode);
                String fill = active ? (i == 0 ? M3_SUCCESS_CONTAINER : (i == 1 ? M3_WARNING_CONTAINER : M3_ERROR_CONTAINER)) : M3_SURFACE_HIGH;
                String fg = active ? (i == 0 ? M3_ON_SUCCESS : (i == 1 ? M3_ON_WARNING : M3_ON_ERROR)) : M3_ON_SURFACE;
                thermalButtons[i].setBackground(makeRipple(fill, active ? 26 : 16));
                thermalButtons[i].setTextColor(Color.parseColor(fg));
            }
            customThermalPanel.setVisibility(tMode == 1 ? View.VISIBLE : View.GONE);
            if (tMode == 0) {
                tvThermalDesc.setText("Stock thermal protection active (60°C switch-on / 83°C throttle / 115°C critical).");
                tvThermalDesc.setTextColor(Color.parseColor(M3_ON_SUCCESS));
            } else if (tMode == 1) {
                tvThermalDesc.setText("Custom limit active: switch-on " + Math.max(45, tLimitC - 15) + "°C, target " + tLimitC + "°C.");
                tvThermalDesc.setTextColor(Color.parseColor(M3_ON_WARNING));
                if (!thermalSeekInitialized) {
                    int clamped = Math.max(THERMAL_MIN_C, Math.min(THERMAL_MAX_C, tLimitC));
                    seekThermalLimit.setProgress(clamped - THERMAL_MIN_C);
                    thermalSeekInitialized = true;
                }
            } else {
                tvThermalDesc.setText("All software thermal limits & software critical reboot disabled.");
                tvThermalDesc.setTextColor(Color.parseColor(M3_ON_ERROR));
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

    private LinearLayout makeBentoTile(String bgHex, String fgHex, String label, boolean isLeft) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(makeShape(bgHex, null, 28));
        tile.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(isLeft ? 0 : dp(5), 0, isLeft ? dp(5) : 0, 0);
        tile.setLayoutParams(lp);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(Color.parseColor(fgHex));
        tvLabel.setAlpha(0.8f);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView tvVal = new TextView(this);
        tvVal.setText("--");
        tvVal.setTextColor(Color.parseColor(fgHex));
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        tvVal.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        tvVal.setPadding(0, dp(4), 0, dp(2));

        TextView tvSub = new TextView(this);
        tvSub.setText("--");
        tvSub.setTextColor(Color.parseColor(fgHex));
        tvSub.setAlpha(0.85f);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);

        tile.addView(tvLabel);
        tile.addView(tvVal);
        tile.addView(tvSub);
        return tile;
    }

    private LinearLayout makeExpressiveCard(String titleText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeShape(M3_SURFACE_CONTAINER, null, 28));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(14));
        card.setLayoutParams(lp);

        TextView header = new TextView(this);
        header.setText(titleText);
        header.setTextColor(Color.parseColor(M3_ON_SURFACE));
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        header.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.setPadding(dp(2), 0, 0, dp(12));
        card.addView(header);
        return card;
    }

    private Button makeExpressiveButton(String text, String fillHex, String textHex, int radiusDp) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setTextColor(Color.parseColor(textHex));
        btn.setBackground(makeRipple(fillHex, radiusDp));
        btn.setStateListAnimator(null);
        return btn;
    }

    private interface ToggleCallback {
        void onToggle(boolean checked);
    }

    private Switch addExpressiveSwitchTile(LinearLayout parent, String title, String subtitle,
                                           String titleColor, ToggleCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(makeShape(M3_SURFACE_HIGH, null, 20));
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(rlp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor(titleColor));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setPadding(0, dp(2), dp(8), 0);

        textCol.addView(tvTitle);
        textCol.addView(tvSub);

        Switch sw = new Switch(this);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingUi) cb.onToggle(isChecked);
        });

        row.addView(textCol);
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private TextView addFieldLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(M3_ON_SURFACE_VAR));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(2), dp(6), 0, dp(6));
        parent.addView(tv);
        return tv;
    }

    private Spinner addExpressiveSpinner(LinearLayout parent, String[] items) {
        Spinner sp = new Spinner(this);
        setSpinnerAdapter(sp, items);
        sp.setBackground(makeShape(M3_SURFACE_HIGH, M3_OUTLINE_VAR, 18));
        sp.setPadding(dp(12), dp(10), dp(12), dp(10));
        parent.addView(sp);
        return sp;
    }

    private void setSpinnerAdapter(Spinner sp, String[] items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(adapter);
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

    private GradientDrawable makeShape(String fillHex, String strokeHex, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.parseColor(fillHex));
        if (strokeHex != null) {
            d.setStroke(dp(1), Color.parseColor(strokeHex));
        }
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private Drawable makeRipple(String fillHex, int radiusDp) {
        GradientDrawable content = makeShape(fillHex, null, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), content, content);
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
}

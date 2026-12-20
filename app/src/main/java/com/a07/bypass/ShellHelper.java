package com.a07.bypass;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public final class ShellHelper {
    public static final String SCRIPT_PATH = "/data/local/tmp/bp.sh";
    public static final String SCRIPT_TMP_PATH = "/data/local/tmp/bp.sh.tmp";
    public static final String SCRIPT_VER_TAG = "# BP_VER=3";
    private static final int MAX_OUTPUT_CHARS = 65536;

    private ShellHelper() {}

    public static final class ExecResult {
        public final int code;
        public final String output;

        public ExecResult(int code, String output) {
            this.code = code;
            this.output = output;
        }
    }

    public static ExecResult runSu(String command, int timeoutSec) {
        Process process = null;
        InputStream inStream = null;
        Thread readerThread = null;
        final StringBuilder sb = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", command);
            pb.redirectErrorStream(true);
            process = pb.start();
            try {
                process.getOutputStream().close();
            } catch (Throwable ignored) {}

            final InputStream streamRef = process.getInputStream();
            inStream = streamRef;
            readerThread = new Thread(() -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(streamRef, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        synchronized (sb) {
                            if (sb.length() < MAX_OUTPUT_CHARS) {
                                sb.append(line).append('\n');
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }, "su-reader");
            readerThread.setDaemon(true);
            readerThread.start();

            boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!finished) {
                cleanupProcess(process, inStream);
                return new ExecResult(-2, "Timeout (" + timeoutSec + "s)");
            }

            try {
                readerThread.join(350);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (readerThread.isAlive()) {
                try {
                    inStream.close();
                } catch (Throwable ignored) {}
            }

            String out;
            synchronized (sb) {
                out = sb.toString();
            }
            return new ExecResult(process.exitValue(), out);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            cleanupProcess(process, inStream);
            return new ExecResult(-3, "Interrupted");
        } catch (Throwable t) {
            cleanupProcess(process, inStream);
            String msg = t.getMessage();
            return new ExecResult(-1, (msg == null || msg.trim().isEmpty()) ? "Shell execution error" : msg);
        }
    }

    private static void cleanupProcess(Process process, InputStream inStream) {
        if (inStream != null) {
            try {
                inStream.close();
            } catch (Throwable ignored) {}
        }
        if (process != null) {
            try {
                process.destroyForcibly();
            } catch (Throwable ignored) {}
        }
    }

    public static ExecResult installScript(Context context) {
        try {
            File localCopy = new File(context.getFilesDir(), "bp.sh");
            try (InputStream in = context.getAssets().open("bp.sh");
                 FileOutputStream out = new FileOutputStream(localCopy, false)) {
                byte[] buf = new byte[4096];
                int len;
                while ((len = in.read(buf)) != -1) {
                    out.write(buf, 0, len);
                }
                out.flush();
            }
            String src = localCopy.getAbsolutePath().replace("'", "'\\''");
            String cmd = "rm -f " + SCRIPT_TMP_PATH
                    + " && cat '" + src + "' > " + SCRIPT_TMP_PATH
                    + " && chmod 755 " + SCRIPT_TMP_PATH
                    + " && mv -f " + SCRIPT_TMP_PATH + " " + SCRIPT_PATH
                    + " && echo INSTALL_OK";
            return runSu(cmd, 8);
        } catch (Throwable t) {
            String msg = t.getMessage();
            return new ExecResult(-1, (msg == null || msg.trim().isEmpty()) ? "Failed to prepare bp.sh" : msg);
        }
    }

    public static BypassStatus readStatus() {
        String cmd = "p=$(cat /data/local/tmp/bp.pid 2>/dev/null); "
                + "loop=0; "
                + "case \"$p\" in \"\"|*[!0-9]*) ;; *) kill -0 \"$p\" 2>/dev/null && loop=1 ;; esac; "
                + "has=0; ver=0; "
                + "if [ -f " + SCRIPT_PATH + " ]; then has=1; "
                + "grep -q '^" + SCRIPT_VER_TAG + "$' " + SCRIPT_PATH + " 2>/dev/null && ver=1; fi; "
                + "echo \"STATUS=$(cat /sys/class/power_supply/battery/status 2>/dev/null)\"; "
                + "echo \"CAP=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null)\"; "
                + "echo \"ADC=$(cat /sys/devices/platform/charger/ADC_Charging_Current 2>/dev/null)\"; "
                + "echo \"CUR=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null)\"; "
                + "echo \"INP=$(cat /sys/devices/platform/charger/input_current 2>/dev/null)\"; "
                + "echo \"ICL=$(cat /sys/class/power_supply/mtk-master-charger/input_current_limit 2>/dev/null)\"; "
                + "echo \"HVD=$(cat /sys/class/power_supply/battery/hv_disable 2>/dev/null)\"; "
                + "echo \"SC_EN=$(cat /sys/devices/platform/charger/enable_sc 2>/dev/null)\"; "
                + "echo \"SC_IL=$(cat /sys/devices/platform/charger/sc_ibat_limit 2>/dev/null)\"; "
                + "echo \"SC_SOC=$(cat /sys/devices/platform/charger/sc_tuisoc 2>/dev/null)\"; "
                + "echo \"TEMP=$(cat /sys/class/power_supply/battery/temp 2>/dev/null)\"; "
                + "echo \"LOOP=$loop\"; "
                + "echo \"HAS_SCRIPT=$has\"; "
                + "echo \"VER_OK=$ver\"";

        BypassStatus st = new BypassStatus();
        ExecResult res = runSu(cmd, 8);
        if (res.code != 0 || !res.output.contains("STATUS=")) {
            st.rootGranted = false;
            st.errorMessage = res.output.trim().isEmpty()
                    ? "Root access has not been granted in KernelSU Next"
                    : res.output.trim();
            return st;
        }

        st.rootGranted = true;
        String[] lines = res.output.split("\\r?\\n");
        for (String line : lines) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            switch (key) {
                case "STATUS": st.batteryStatus = val.isEmpty() ? "-" : val; break;
                case "CAP": st.capacity = val.isEmpty() ? "-" : val; break;
                case "ADC": st.adcMa = val.isEmpty() ? "-" : val; break;
                case "CUR": st.currentUa = val.isEmpty() ? "-" : val; break;
                case "INP": st.inputUa = val.isEmpty() ? "-" : val; break;
                case "ICL": st.inputLimitUa = val.isEmpty() ? "-" : val; break;
                case "HVD": st.hvDisable = val.isEmpty() ? "0" : val; break;
                case "SC_EN": st.scEnable = val.isEmpty() ? "0" : val; break;
                case "SC_IL": st.scIbat = val.isEmpty() ? "-" : val; break;
                case "SC_SOC": st.scSoc = val.isEmpty() ? "-" : val; break;
                case "TEMP": st.tempRaw = val; break;
                case "LOOP": st.loopActive = "1".equals(val); break;
                case "HAS_SCRIPT": st.hasScript = "1".equals(val); break;
                case "VER_OK": st.scriptUpToDate = "1".equals(val); break;
                default: break;
            }
        }
        return st;
    }

    public static BypassStatus setBypass(Context context, boolean enable) {
        BypassStatus before = readStatus();
        if (!before.rootGranted) {
            return before;
        }
        if (!before.hasScript || !before.scriptUpToDate) {
            ExecResult installRes = installScript(context);
            if (installRes.code != 0 || !installRes.output.contains("INSTALL_OK")) {
                String detail = installRes.output.trim();
                before.errorMessage = detail.isEmpty()
                        ? "Failed to install bp.sh v3 to /data/local/tmp"
                        : "Failed to install bp.sh v3: " + detail;
                return before;
            }
        }
        String action = enable ? "on" : "off";
        ExecResult res = runSu("/system/bin/sh " + SCRIPT_PATH + " " + action, 8);
        try {
            Thread.sleep(enable ? 700 : 400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        BypassStatus after = readStatus();
        if (res.code != 0 && after.errorMessage.isEmpty()) {
            after.errorMessage = res.output.trim().isEmpty()
                    ? ("Shell command exited with code " + res.code)
                    : res.output.trim();
        }
        return after;
    }
}

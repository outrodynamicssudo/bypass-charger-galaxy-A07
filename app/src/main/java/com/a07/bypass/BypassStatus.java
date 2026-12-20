package com.a07.bypass;

public final class BypassStatus {
    public boolean rootGranted;
    public boolean hasScript;
    public boolean scriptUpToDate;
    public boolean loopActive;
    public String batteryStatus = "-";
    public String capacity = "-";
    public String adcMa = "-";
    public String currentUa = "-";
    public String inputUa = "-";
    public String inputLimitUa = "-";
    public String hvDisable = "0";
    public String scEnable = "0";
    public String scIbat = "-";
    public String scSoc = "-";
    public String tempRaw = "";
    public String errorMessage = "";

    public boolean isBypassActive() {
        return rootGranted
                && "1".equals(scEnable)
                && "0".equals(scIbat)
                && "1".equals(hvDisable);
    }

    public String getFormattedTemp() {
        if (tempRaw == null || tempRaw.trim().isEmpty()) {
            return "-";
        }
        try {
            int val = Integer.parseInt(tempRaw.trim());
            String sign = val < 0 ? "-" : "";
            int abs = Math.abs(val);
            return sign + (abs / 10) + "." + (abs % 10) + " C";
        } catch (NumberFormatException e) {
            return tempRaw;
        }
    }

    public String getShortTemp() {
        if (tempRaw == null || tempRaw.trim().isEmpty()) {
            return "";
        }
        try {
            int val = Integer.parseInt(tempRaw.trim());
            return (val / 10) + "\u00B0C";
        } catch (NumberFormatException e) {
            return "";
        }
    }
}

package com.a07.bypass;

public final class BypassStatus {
    public static final String MODE_5V = "5v";
    public static final String MODE_HV = "hv";
    public static final int DEFAULT_ICL_UA = 2000000;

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
    public String usbVoltageRaw = "";
    public String hvDisable = "0";
    public String hvChgEnable = "-";
    public String scEnable = "0";
    public String scIbat = "-";
    public String scSoc = "-";
    public String tempRaw = "";
    public String cfgMode = MODE_5V;
    public int cfgIclUa = DEFAULT_ICL_UA;
    public String errorMessage = "";

    public boolean isBypassActive() {
        return rootGranted
                && "1".equals(scEnable)
                && "0".equals(scIbat);
    }

    public boolean isHvProfile() {
        return MODE_HV.equals(cfgMode);
    }

    public boolean isActualHvAllowed() {
        return "0".equals(hvDisable);
    }

    public int getUsbVoltageMv() {
        if (usbVoltageRaw == null || usbVoltageRaw.trim().isEmpty()) {
            return -1;
        }
        try {
            int val = Integer.parseInt(usbVoltageRaw.trim());
            if (val <= 0) return -1;
            return val > 100000 ? (val / 1000) : val;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public String getUsbRailTag() {
        int mv = getUsbVoltageMv();
        if (mv >= 7000) {
            return "9V";
        }
        if (mv >= 4000) {
            return "5V";
        }
        return isActualHvAllowed() ? "HV" : "5V";
    }

    public String getFormattedUsbVoltage() {
        int mv = getUsbVoltageMv();
        if (mv < 0) {
            return "-";
        }
        String rail = mv >= 7000 ? " (~9V)" : (mv >= 4000 ? " (~5V)" : "");
        return mv + " mV" + rail;
    }

    public boolean isChargingBackWarning() {
        if (!isBypassActive()) {
            return false;
        }
        if ("Charging".equalsIgnoreCase(batteryStatus)) {
            return true;
        }
        try {
            if (!"-".equals(adcMa) && Integer.parseInt(adcMa.trim()) > 150) {
                return true;
            }
        } catch (NumberFormatException ignored) {}
        return false;
    }

    public boolean isHighTempWarning() {
        if (tempRaw == null || tempRaw.trim().isEmpty()) {
            return false;
        }
        try {
            return Integer.parseInt(tempRaw.trim()) >= 440;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public String getFormattedCurrentLimit() {
        int tenths = Math.round(cfgIclUa / 100000.0f);
        return (tenths / 10) + "." + (tenths % 10) + " A";
    }

    public String getEstimatedWattsLabel() {
        int nominalV = isHvProfile() ? 9 : 5;
        double w = nominalV * (cfgIclUa / 1_000_000.0);
        if (Math.abs(w - Math.rint(w)) < 0.05) {
            return "~" + Math.round(w) + "W";
        }
        return String.format(java.util.Locale.US, "~%.1fW", w);
    }

    public String getProfileSummary() {
        return (isHvProfile() ? "9V / Auto" : "5V") + " / " + getFormattedCurrentLimit() + " (" + getEstimatedWattsLabel() + ")";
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

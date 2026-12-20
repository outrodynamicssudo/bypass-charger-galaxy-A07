package com.a07.bypass;

import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BypassTileService extends TileService {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean busy = false;
    private volatile boolean destroyed = false;

    @Override
    public void onTileAdded() {
        super.onTileAdded();
        refreshAsync();
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        refreshAsync();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (busy || destroyed) {
            return;
        }
        busy = true;
        setBusyHint();
        executor.execute(() -> {
            try {
                BypassStatus current = ShellHelper.readStatus();
                if (!current.rootGranted) {
                    applyStatus(current, null);
                    return;
                }
                boolean targetOn = !current.isBypassActive();
                BypassStatus updated = ShellHelper.setBypass(getApplicationContext(), targetOn);
                String overrideSub = null;
                if (updated.rootGranted && updated.isBypassActive() != targetOn) {
                    overrideSub = "Apply failed";
                }
                applyStatus(updated, overrideSub);
            } catch (Throwable t) {
                BypassStatus err = new BypassStatus();
                err.rootGranted = false;
                applyStatus(err, null);
            } finally {
                busy = false;
            }
        });
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    private void refreshAsync() {
        if (destroyed || busy) {
            return;
        }
        executor.execute(() -> {
            try {
                BypassStatus status = ShellHelper.readStatus();
                applyStatus(status, null);
            } catch (Throwable t) {
                BypassStatus err = new BypassStatus();
                err.rootGranted = false;
                applyStatus(err, null);
            }
        });
    }

    private void setBusyHint() {
        mainHandler.post(() -> {
            if (destroyed) return;
            Tile tile = getQsTile();
            if (tile == null) return;
            tile.setLabel(getString(R.string.tile_label));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle("Working...");
            }
            safeUpdate(tile);
        });
    }

    private void applyStatus(final BypassStatus st, final String subtitleOverride) {
        mainHandler.post(() -> {
            if (destroyed) return;
            Tile tile = getQsTile();
            if (tile == null) return;

            tile.setLabel(getString(R.string.tile_label));
            if (!st.rootGranted) {
                tile.setState(Tile.STATE_UNAVAILABLE);
                tile.setIcon(Icon.createWithResource(this, R.drawable.ic_bypass_off));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.setSubtitle("No Root");
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.setStateDescription("No root access");
                }
            } else if (st.isBypassActive()) {
                tile.setState(Tile.STATE_ACTIVE);
                tile.setIcon(Icon.createWithResource(this, R.drawable.ic_bypass_on));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (subtitleOverride != null) {
                        tile.setSubtitle(subtitleOverride);
                    } else if (st.isChargingBackWarning()) {
                        tile.setSubtitle(st.getUsbRailTag() + " \u2022 Charging!");
                    } else {
                        String rail = st.getUsbRailTag();
                        String temp = st.getShortTemp();
                        String core = "-".equals(st.adcMa) ? rail : rail + " \u2022 " + st.adcMa + "mA";
                        tile.setSubtitle(temp.isEmpty() ? core : core + " \u2022 " + temp);
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.setStateDescription(st.isChargingBackWarning() ? "Active (charging warning)" : "Active");
                }
            } else {
                tile.setState(Tile.STATE_INACTIVE);
                tile.setIcon(Icon.createWithResource(this, R.drawable.ic_bypass_off));
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (subtitleOverride != null) {
                        tile.setSubtitle(subtitleOverride);
                    } else {
                        String temp = st.getShortTemp();
                        String core = "-".equals(st.capacity) ? "OFF" : "OFF \u2022 " + st.capacity + "%";
                        tile.setSubtitle(temp.isEmpty() ? core : core + " \u2022 " + temp);
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.setStateDescription("Inactive");
                }
            }
            safeUpdate(tile);
        });
    }

    private void safeUpdate(Tile tile) {
        try {
            tile.updateTile();
        } catch (Throwable ignored) {}
    }
}

# Bypass Charging A07 (Quick Settings Tile) - v1.2

Lightweight pure-Java Android root utility (no external dependencies) for toggling hardware-level bypass charging (`bp.sh`) on Samsung Galaxy A07 4G (Helio G99 / UPM6922P) from the app or directly from Quick Settings / Control Center.

**Package ID:** `com.a07.bypass`

## Requirements
- Root access via KernelSU Next (or compatible `su` binary)
- Android 8.0+ (API 26+)

## Build with GitHub Actions
Push this repository to GitHub on `main` or `master` (or trigger **Run workflow** in the **Actions** tab). Download the compiled `app-debug.apk` from the **`BypassA07-APK`** workflow artifact.

## Usage
1. Install `app-debug.apk` and grant root access to **Bypass A07** in KernelSU Next under the **Superuser** tab.
2. Open the app, verify sensor readings, and tap **ENABLE BYPASS** (or tap **ADD TO QUICK SETTINGS** to add the `Bypass` tile).
3. Always disable bypass before unplugging the charger so 25W fast charging resumes normally.

> Note: If upgrading from an APK built with a different ephemeral debug keystore (common across fresh GitHub Actions runs), uninstall the previous APK first if Android reports a signature conflict.

## Changes in v1.2
- **Full English UI & scripts:** Translated all strings, tile labels, toasts, sensor metrics, `bp.sh` output, and README to English.
- **Race-free watcher startup:** `bp.sh` v3 writes a unique `starting:<token>` marker before launching `_loop`, preventing delayed startups from recreating `bp.pid` if `off` is called immediately.
- **Safe PID termination:** Verifies `/proc/<pid>/cmdline` references `bp.sh` before sending `SIGTERM` (compatible with legacy v1 and v2/v3 loops).
- **Atomic script installation:** Writes to `/data/local/tmp/bp.sh.tmp`, applies `chmod 755`, then moves atomically into place.
- **Guaranteed dark theme & window insets:** Forces `Theme.Material.NoActionBar` with white status/navigation bar icons even when system light mode is active, plus proper `WindowInsets` padding for Android 14-17 cutouts and gesture bars.
- **UI & service hardening:** Prevents queued polling pile-ups (`isRefreshing` guard), disables action buttons cleanly while busy, cancels overlapping toasts, checks `isDestroyed()`/`isFinishing()`, fixes negative temperature formatting, handles Quick Settings tile failure feedback (`Apply failed`), and matches `# BP_VER=3` strictly with `^# BP_VER=3$`.

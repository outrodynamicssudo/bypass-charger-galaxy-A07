# Bypass Charging A07 (Quick Settings Tile) - v1.3

| Bypass OFF (5V / 9V Profile) | Devcheck (battery)
| :---: | :---: |
| <img src="screenshotqp.png" width="260" alt="Bypass OFF" /> | <img src="screenshotqq.png" width="260" alt="Devcheck" /> |

Lightweight pure-Java Android root utility (no external dependencies) for toggling hardware-level bypass charging (`bp.sh`) on Samsung Galaxy A07 4G (Helio G99 / UPM6922P) from the app or directly from Quick Settings / Control Center.

**Package ID:** `com.a07.bypass`

## Requirements
- Root access via KernelSU Next (or compatible `su` binary)
- Samsung Galaxy a07 4g (maybe it works on other phones) I only tested it on Samsung A07 4G due to phone limitations

## Build with GitHub Actions
Push this repository to GitHub on `main` or `master` (or trigger **Run workflow** in the **Actions** tab). Download the compiled `app-debug.apk` from the **`BypassA07-APK`** workflow artifact.

## Usage
1. Install `app-debug.apk` and grant root access to **Bypass A07** in KernelSU Next under the **Superuser** tab.
2. Choose a **Voltage & Current Profile** (`5V (Safe)` with `2.0 A` / `2.5 A` / `3.0 A`, or experimental `9V / Auto` with `1.0 A` / `1.5 A` / `2.0 A`).
3. Tap **ENABLE BYPASS** (or tap **ADD TO QUICK SETTINGS** to toggle using your saved profile directly from Control Center).
4. Always disable bypass before unplugging the charger so 25W fast charging resumes normally.

> Note: If upgrading from an APK built with a different ephemeral debug keystore (common across fresh GitHub Actions runs), uninstall the previous APK first if Android reports a signature conflict.

## Voltage & Current CLI (`bp.sh` v4)
- `bp.sh` — print live sensor telemetry including `V_USB`, `HV_Dis`, `hv_chg`, active profile, and watcher status
- `bp.sh config <5v|hv> <icl_uA>` — save voltage mode and input current limit to `/data/local/tmp/bp.conf`
- `bp.sh on [5v|hv] [icl_uA]` — enable bypass (uses saved `/data/local/tmp/bp.conf` if omitted)
- `bp.sh off` — stop watcher and restore normal charging

## Safety Notes
- **`5V (Safe)`** (`hv_disable=1`) is verified safe on Samsung Galaxy A07 4G at `2.0 A` (~10 W) and `3.0 A` (~15 W) with `Status: Not charging`. Use `3.0 A` only with a healthy 25W adapter and cable.
- **`9V / Auto (Exp)`** (`hv_disable=0`) is experimental and capped at `2.0 A` (~18 W max). Watch **Status**, **ADC**, **V_USB**, and **Temp** — the app and Quick Settings tile display a warning if battery charging resumes.

## Changes in v1.3
- **Voltage & Current Limit selector:** Switch between `5V (Safe)` (`2.0 A`, `2.5 A`, `3.0 A`) and experimental `9V / Auto` (`1.0 A`, `1.5 A`, `2.0 A`, with confirmation dialog and 2.0 A cap).
- **Persistent profile (`bp.conf`):** Both the app and Quick Settings tile share the selected mode and current limit via `/data/local/tmp/bp.conf`.
- **Mode-aware watcher (`bp.sh` v4):** Keeps `hv_disable=1` in `5v` mode and `hv_disable=0` in `hv` mode without fighting your selection.
- **Live USB rail readout & safety warnings:** Displays `V_USB` (mV and rail tag) and `hv_chg`, detects active charging-back (`Status: Charging` or `ADC > 150 mA`), and flags battery temp >= 44 C.

> **⚠️ Disclaimer (Do At Your Own Risk / DWYOR)**
> This tool modifies low-level charging and power-supply sysfs nodes with root privileges. I am not responsible for any damage, bricked devices, battery degradation, overheating, charger/cable failure, data loss, or voided warranty resulting from using this app or script. Proceed entirely at your own risk.

## Tested On
- **Device:** Samsung Galaxy A07 4G (Helio G99 / UPM6922P) (Temproot Dirty Frag)
- **Software:** One UI 9 (November Security Patch). 

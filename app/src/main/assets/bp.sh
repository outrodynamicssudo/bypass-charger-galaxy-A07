#!/system/bin/sh
# BP_VER=4
ICL=/sys/class/power_supply/mtk-master-charger/input_current_limit
INP=/sys/devices/platform/charger/input_current
CUR=/sys/class/power_supply/battery/current_now
ADC=/sys/devices/platform/charger/ADC_Charging_Current
STAT=/sys/class/power_supply/battery/status
CAP=/sys/class/power_supply/battery/capacity
TEMP=/sys/class/power_supply/battery/temp
VUSB=/sys/class/power_supply/usb/voltage_now
HVD=/sys/class/power_supply/battery/hv_disable
HV_CHG=/sys/devices/platform/charger/High_voltage_chg_enable
SC_EN=/sys/devices/platform/charger/enable_sc
SC_IL=/sys/devices/platform/charger/sc_ibat_limit
SC_SOC=/sys/devices/platform/charger/sc_tuisoc
INPUT_SUSPEND=/sys/class/power_supply/battery/input_suspend
SLATE_MODE=/sys/class/power_supply/battery/batt_slate_mode
MTK_CURRENT_CMD=/proc/mtk_battery_cmd/current_cmd
PID=/data/local/tmp/bp.pid
CONF=/data/local/tmp/bp.conf
CONF_TMP=/data/local/tmp/bp.conf.tmp
DEFAULT_SELF=/data/local/tmp/bp.sh

SCRIPT_DIR=$(cd "$(dirname "$0")" 2>/dev/null && pwd)
case "$0" in
  /*) SELF="$0" ;;
  *)
    if [ -n "$SCRIPT_DIR" ]; then
      SELF="$SCRIPT_DIR/$(basename "$0")"
    else
      SELF="$DEFAULT_SELF"
    fi
    ;;
esac
[ -f "$SELF" ] || SELF="$DEFAULT_SELF"

write_node() {
  [ -e "$1" ] && printf '%s\n' "$2" > "$1" 2>/dev/null
  return 0
}

normalize_mode() {
  case "$1" in
    5v|5V|5|safe|low) echo "5v" ;;
    hv|HV|9v|9V|9|auto|AUTO) echo "hv" ;;
    *) echo "5v" ;;
  esac
}

normalize_icl() {
  m="$1"
  v="$2"
  case "$v" in
    ""|*[!0-9]*) v=2000000 ;;
  esac
  [ "$v" -lt 500000 ] && v=500000
  if [ "$m" = "hv" ]; then
    [ "$v" -gt 2000000 ] && v=2000000
  else
    [ "$v" -gt 3000000 ] && v=3000000
  fi
  echo "$v"
}

load_conf() {
  CFG_MODE="5v"
  CFG_ICL="2000000"
  if [ -r "$CONF" ]; then
    while IFS='=' read -r k v; do
      case "$k" in
        MODE) CFG_MODE=$(normalize_mode "$v") ;;
        ICL) CFG_ICL="$v" ;;
      esac
    done < "$CONF"
  fi
  CFG_ICL=$(normalize_icl "$CFG_MODE" "$CFG_ICL")
}

save_conf() {
  m=$(normalize_mode "$1")
  v=$(normalize_icl "$m" "$2")
  rm -f "$CONF_TMP"
  printf 'MODE=%s\nICL=%s\n' "$m" "$v" > "$CONF_TMP" && mv -f "$CONF_TMP" "$CONF"
  CFG_MODE="$m"
  CFG_ICL="$v"
}

stop_old_loop() {
  oldpid=$(cat "$PID" 2>/dev/null)
  rm -f "$PID"
  case "$oldpid" in
    ""|*[!0-9]*) return 0 ;;
  esac
  if [ "$oldpid" != "$$" ] && [ -r "/proc/$oldpid/cmdline" ]; then
    if tr '\0' ' ' < "/proc/$oldpid/cmdline" 2>/dev/null | grep -q "bp\.sh"; then
      kill "$oldpid" 2>/dev/null
    fi
  fi
  return 0
}

hvd_for_mode() {
  if [ "$1" = "hv" ]; then
    echo 0
  else
    echo 1
  fi
}

case "$1" in
  _loop)
    trap "" HUP
    exec </dev/null >/dev/null 2>&1
    expected="starting:$2"
    [ -n "$2" ] && [ "$(cat "$PID" 2>/dev/null)" = "$expected" ] || exit 0
    mode=$(normalize_mode "$3")
    target_hvd=$(hvd_for_mode "$mode")
    echo "$$" > "$PID" || exit 0
    while [ -f "$PID" ] && [ "$(cat "$PID" 2>/dev/null)" = "$$" ]; do
      sleep 5
      [ -f "$PID" ] && [ "$(cat "$PID" 2>/dev/null)" = "$$" ] || exit 0
      [ "$(cat "$HVD" 2>/dev/null)" != "$target_hvd" ] && write_node "$HVD" "$target_hvd"
      [ "$(cat "$SC_EN" 2>/dev/null)" != "1" ] && write_node "$SC_EN" 1
      [ "$(cat "$SC_IL" 2>/dev/null)" != "0" ] && write_node "$SC_IL" 0
      cap=$(cat "$CAP" 2>/dev/null)
      cur_tgt=$(cat "$SC_SOC" 2>/dev/null)
      case "$cap:$cur_tgt" in
        ""|:*|*:|*[!0-9:]*) ;;
        *)
          if [ "$cur_tgt" -ge "$cap" ]; then
            tgt=$((cap - 5))
            [ "$tgt" -lt 10 ] && tgt=10
            write_node "$SC_SOC" "$tgt"
          fi
          ;;
      esac
    done
    exit 0
    ;;
  config)
    load_conf
    if [ -n "$2" ]; then
      new_mode=$(normalize_mode "$2")
    else
      new_mode="$CFG_MODE"
    fi
    if [ -n "$3" ]; then
      new_icl=$(normalize_icl "$new_mode" "$3")
    else
      new_icl=$(normalize_icl "$new_mode" "$CFG_ICL")
    fi
    save_conf "$new_mode" "$new_icl"
    echo "CONFIG_OK MODE=$CFG_MODE ICL=$CFG_ICL"
    exit 0
    ;;
  on)
    load_conf
    if [ -n "$2" ]; then
      mode=$(normalize_mode "$2")
    else
      mode="$CFG_MODE"
    fi
    if [ -n "$3" ]; then
      icl=$(normalize_icl "$mode" "$3")
    else
      icl=$(normalize_icl "$mode" "$CFG_ICL")
    fi
    save_conf "$mode" "$icl"
    target_hvd=$(hvd_for_mode "$mode")
    [ -f /data/local/tmp/vb.sh ] && /system/bin/sh /data/local/tmp/vb.sh off </dev/null >/dev/null 2>&1
    stop_old_loop
    cap=$(cat "$CAP" 2>/dev/null)
    case "$cap" in
      ""|*[!0-9]*) tgt=10 ;;
      *) tgt=$((cap - 5)); [ "$tgt" -lt 10 ] && tgt=10 ;;
    esac
    write_node "$INPUT_SUSPEND" 0
    write_node "$SLATE_MODE" 0
    write_node "$MTK_CURRENT_CMD" "0 0"
    write_node "$HVD" "$target_hvd"
    write_node "$ICL" "$icl"
    write_node "$SC_EN" 1
    write_node "$SC_IL" 0
    write_node "$SC_SOC" "$tgt"
    ts=$(date +%s%N 2>/dev/null)
    case "$ts" in
      ""|*[!0-9]*) ts=$(date +%s 2>/dev/null || echo 0) ;;
    esac
    token="$$.$ts"
    printf 'starting:%s\n' "$token" > "$PID"
    if command -v setsid >/dev/null 2>&1; then
      (setsid /system/bin/sh "$SELF" _loop "$token" "$mode" </dev/null >/dev/null 2>&1 &)
    elif command -v nohup >/dev/null 2>&1; then
      (nohup /system/bin/sh "$SELF" _loop "$token" "$mode" </dev/null >/dev/null 2>&1 &)
    else
      (/system/bin/sh "$SELF" _loop "$token" "$mode" </dev/null >/dev/null 2>&1 &)
    fi
    echo "BYPASS v4 ON (mode=$mode, hv_dis=$target_hvd, icl=$icl, soc=$tgt%)"
    exit 0
    ;;
  off)
    stop_old_loop
    write_node "$SC_EN" 0
    write_node "$SC_IL" 2000
    write_node "$SC_SOC" 80
    write_node "$HVD" 0
    write_node "$ICL" -1
    echo "BYPASS OFF -> normal charging restored"
    exit 0
    ;;
  *)
    load_conf
    t=$(cat "$TEMP" 2>/dev/null)
    p=$(cat "$PID" 2>/dev/null)
    v=$(cat "$VUSB" 2>/dev/null)
    echo "Status  : $(cat "$STAT" 2>/dev/null)"
    echo "Battery : $(cat "$CAP" 2>/dev/null)%"
    case "$v" in
      ""|*[!0-9]*) echo "V_USB   : -" ;;
      *)
        if [ "$v" -gt 100000 ]; then
          echo "V_USB   : $((v / 1000)) mV"
        else
          echo "V_USB   : ${v} mV"
        fi
        ;;
    esac
    echo "ADC     : $(cat "$ADC" 2>/dev/null) mA"
    echo "Current : $(cat "$CUR" 2>/dev/null) uA"
    echo "Input   : $(cat "$INP" 2>/dev/null) uA (limit: $(cat "$ICL" 2>/dev/null))"
    echo "HV_Dis  : $(cat "$HVD" 2>/dev/null) (hv_chg: $(cat "$HV_CHG" 2>/dev/null))"
    echo "SC      : en=$(cat "$SC_EN" 2>/dev/null) ibat=$(cat "$SC_IL" 2>/dev/null) soc=$(cat "$SC_SOC" 2>/dev/null)"
    echo "Profile : mode=$CFG_MODE icl=$CFG_ICL"
    case "$t" in
      ""|*[!0-9-]*|-) ;;
      *)
        if [ "$t" -lt 0 ]; then
          at=$((-t))
          echo "Temp    : -$((at / 10)).$((at % 10)) C"
        else
          echo "Temp    : $((t / 10)).$((t % 10)) C"
        fi
        ;;
    esac
    case "$p" in
      ""|*[!0-9]*) echo "Loop    : INACTIVE" ;;
      *) kill -0 "$p" 2>/dev/null && echo "Loop    : ACTIVE" || echo "Loop    : INACTIVE" ;;
    esac
    ;;
esac

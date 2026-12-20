#!/system/bin/sh
# BP_VER=3
ICL=/sys/class/power_supply/mtk-master-charger/input_current_limit
INP=/sys/devices/platform/charger/input_current
CUR=/sys/class/power_supply/battery/current_now
ADC=/sys/devices/platform/charger/ADC_Charging_Current
STAT=/sys/class/power_supply/battery/status
CAP=/sys/class/power_supply/battery/capacity
TEMP=/sys/class/power_supply/battery/temp
HVD=/sys/class/power_supply/battery/hv_disable
SC_EN=/sys/devices/platform/charger/enable_sc
SC_IL=/sys/devices/platform/charger/sc_ibat_limit
SC_SOC=/sys/devices/platform/charger/sc_tuisoc
INPUT_SUSPEND=/sys/class/power_supply/battery/input_suspend
SLATE_MODE=/sys/class/power_supply/battery/batt_slate_mode
MTK_CURRENT_CMD=/proc/mtk_battery_cmd/current_cmd
PID=/data/local/tmp/bp.pid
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

case "$1" in
  _loop)
    trap "" HUP
    exec </dev/null >/dev/null 2>&1
    expected="starting:$2"
    [ -n "$2" ] && [ "$(cat "$PID" 2>/dev/null)" = "$expected" ] || exit 0
    echo "$$" > "$PID" || exit 0
    while [ -f "$PID" ] && [ "$(cat "$PID" 2>/dev/null)" = "$$" ]; do
      sleep 5
      [ -f "$PID" ] && [ "$(cat "$PID" 2>/dev/null)" = "$$" ] || exit 0
      [ "$(cat "$HVD" 2>/dev/null)" != "1" ] && write_node "$HVD" 1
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
  on)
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
    write_node "$HVD" 1
    write_node "$ICL" 2000000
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
      (setsid /system/bin/sh "$SELF" _loop "$token" </dev/null >/dev/null 2>&1 &)
    elif command -v nohup >/dev/null 2>&1; then
      (nohup /system/bin/sh "$SELF" _loop "$token" </dev/null >/dev/null 2>&1 &)
    else
      (/system/bin/sh "$SELF" _loop "$token" </dev/null >/dev/null 2>&1 &)
    fi
    echo "BYPASS v3 ON (hv_dis=1, soc=$tgt%)"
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
    t=$(cat "$TEMP" 2>/dev/null)
    p=$(cat "$PID" 2>/dev/null)
    echo "Status  : $(cat "$STAT" 2>/dev/null)"
    echo "Battery : $(cat "$CAP" 2>/dev/null)%"
    echo "ADC     : $(cat "$ADC" 2>/dev/null) mA"
    echo "Current : $(cat "$CUR" 2>/dev/null) uA"
    echo "Input   : $(cat "$INP" 2>/dev/null) uA (limit: $(cat "$ICL" 2>/dev/null))"
    echo "HV_Dis  : $(cat "$HVD" 2>/dev/null)"
    echo "SC      : en=$(cat "$SC_EN" 2>/dev/null) ibat=$(cat "$SC_IL" 2>/dev/null) soc=$(cat "$SC_SOC" 2>/dev/null)"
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

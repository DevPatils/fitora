#!/usr/bin/env bash
# Usage: gps-run.sh <seconds> <speed_mps> [start_offset_m] [state_file]
# Feeds the emulator one GPS fix per second moving due north from 51.5, -0.12.
# Persists the travelled distance in state_file so successive calls continue the route.
SECS=$1; SPEED=$2; STATE=${4:-/tmp/fitora-gps-state}
D=$(cat "$STATE" 2>/dev/null || echo "${3:-0}")
ADB=/c/Android/Sdk/platform-tools/adb.exe
for ((i=0; i<SECS; i++)); do
  D=$(awk -v d="$D" -v s="$SPEED" 'BEGIN{printf "%.3f", d+s}')
  LAT=$(awk -v d="$D" 'BEGIN{printf "%.7f", 51.5 + d/111195.0797}')
  "$ADB" emu geo fix -0.1200000 "$LAT" > /dev/null 2>&1
  echo "$D" > "$STATE"
  sleep 1
done
echo "distance_fed_m=$D"

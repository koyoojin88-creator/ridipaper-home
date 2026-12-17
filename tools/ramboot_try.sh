#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
# 맥 전용(ioreg). fastboot 모드가 나타날 때마다 ADB 전용 이미지를 RAM 부팅하고, USB 변화를 시각과 함께 남긴다. recovery ADB 가 붙으면 끝낸다.
cd "$(dirname "$0")/.."
A=${ADB:-adb}
end=$(( $(date +%s) + ${1:-600} ))
prev=""
while (( $(date +%s) < end )); do
  cur=$(ioreg -p IOUSB -l -w0 | grep -E '"(USB Product Name|idProduct)"' | paste - - | grep -v -E 'iPhone|Hub|Serial|LAN' | sed -E 's/[[:space:]]+/ /g')
  if [[ "$cur" != "$prev" ]]; then echo "$(date +%H:%M:%S) ${cur:-(없음)}"; prev="$cur"; fi
  if echo "$cur" | grep -q '"idProduct" = 3330'; then
    FB_SETTLE=1 tools/bin/fbboot build/adb_ramboot.img --ram-only 5 | grep -E 'OKAY|실패|거절' | tr '\n' ' '; echo
  fi
  if $A devices 2>/dev/null | grep -qw recovery; then echo "$(date +%H:%M:%S) recovery ADB 연결"; exit 0; fi
  sleep 0.5
done
echo "시간 끝"; exit 1

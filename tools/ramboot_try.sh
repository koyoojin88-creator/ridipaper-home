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
    out=$(FB_SETTLE=1 tools/bin/fbboot build/adb_ramboot.img --ram-only 5)
    rc=$?
    echo "$out" | grep -E 'OKAY|실패|거절' | tr '\n' ' '; echo
    if (( rc == 0 )); then
      # 보낸 뒤에도 장치가 잠깐 fastboot 으로 남아 있다. 그 사이 다시 보내면 '보내기 실패: LIBUSB_ERROR_IO' 가 찍혔다(2026-12-18).
      # 장치가 사라질 때까지(길어야 20초) 다시 보내지 않는다. 기기가 fastboot 으로 되돌아오면 그때 다시 보낸다.
      for (( i = 0; i < 40; i++ )); do
        ioreg -p IOUSB -l -w0 | grep -q '"idProduct" = 3330' || break
        sleep 0.5
      done
      echo "$(date +%H:%M:%S) 보냄, 부팅 기다림"
    fi
  fi
  if $A devices 2>/dev/null | grep -qw recovery; then echo "$(date +%H:%M:%S) recovery ADB 연결"; exit 0; fi
  sleep 0.5
done
echo "시간 끝"; exit 1

# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
# install_launcher.sh 가 source 한다. 기종이 RIDIPAPER(ro.product.model)인 평소 모드 기기 하나를 골라 ANDROID_SERIAL 로 내보낸다.
# 같이 꽂아 둔 휴대폰이나 에뮬레이터에 잘못 깔지 않게 하려는 것이다.
pick_device() {   # $1 = adb 경로. 고르면 0, 없으면 1.
  local s m
  # USB 로 붙은 것을 먼저 보고, 그다음 무선(주소:5555)으로 붙은 것을 본다. 같은 기기가 둘로 보일 수 있다.
  for s in $("$1" devices 2>/dev/null | awk '$2=="device" && $1 !~ /^emulator-/ && $1 !~ /:/ {print $1}') \
           $("$1" devices 2>/dev/null | awk '$2=="device" && $1 !~ /^emulator-/ && $1 ~ /:/ {print $1}'); do
    m=$("$1" -s "$s" shell getprop ro.product.model 2>/dev/null | tr -d '\r')
    if [ "$m" = "${RIDI_MODEL:-RIDIPAPER}" ]; then
      export ANDROID_SERIAL="$s"
      return 0
    fi
  done
  return 1
}

#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
# fbget·fbboot·usbdesc 를 빌드해 tools/bin/ 에 둔다. libusb-1.0 이 필요하다.
#   tools/build_tools.sh                  pkg-config 로 찾는다(brew install libusb pkg-config)
#   LIBUSB=<설치한 폴더> tools/build_tools.sh  직접 빌드한 libusb(--prefix 로 준 폴더)를 쓴다
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p bin
if [[ -n "${LIBUSB:-}" ]]; then
  FLAGS=(-I "$LIBUSB/include/libusb-1.0"); LIBS=("$LIBUSB/lib/libusb-1.0.a" -framework IOKit -framework CoreFoundation -framework Security)
else
  read -ra FLAGS <<< "$(pkg-config --cflags libusb-1.0)"; read -ra LIBS <<< "$(pkg-config --libs libusb-1.0)"
fi
for t in fbget fbboot usbdesc; do cc -O2 -Wall "${FLAGS[@]}" "$t.c" "${LIBS[@]}" -o "bin/$t"; done
ls bin

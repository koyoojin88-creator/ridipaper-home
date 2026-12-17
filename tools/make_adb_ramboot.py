#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
"""PaperProKitchen 의 recovery_adb_r13.img 에서 커널은 그대로 두고, 램디스크를 'ADB 만 켜는' 판으로 바꿔 새 boot 이미지를 만든다.

목적은 fastboot boot 으로 RAM 에만 올려 eMMC 를 읽기 전용으로 백업하는 것이다. 그래서 원본에서 아래를 뺀다.
- TWRP(recovery 서비스): 켜질 때 /cache 를 마운트해 로그·설정을 쓰고, postrecoveryboot.sh 로 /data 를 마운트한다.
- sbin/postrecoveryboot.sh: /data 를 rw 로 마운트하고 파일을 옮길 수 있다.
- script/update_ridi_mod.zip: 루팅 패키지. 쓰지 않으므로 뺀다.
더하는 것: ro.secure=0(adbd 를 root 로), 부팅 때 USB 를 adb 단독으로 켜는 init 블록.
아무 파티션도 마운트하지 않는다(init.rc 에 mount_all·fstab 이 없다).

  python3 -I tools/make_adb_ramboot.py <원본 img> <새 img>
"""
import gzip
import hashlib
import struct
import sys
from pathlib import Path

DROP = {"sbin/postrecoveryboot.sh", "script/update_ridi_mod.zip", "init.recovery.service.rc"}

ADB_RC = b"""
# --- ridipaper: RAM-only ADB backup boot ---
on boot
    setprop sys.usb.config adb

on property:sys.usb.config=adb
    write /sys/class/android_usb/android0/enable 0
    write /sys/class/android_usb/android0/idVendor 18d1
    write /sys/class/android_usb/android0/idProduct 4ee7
    write /sys/class/android_usb/android0/functions adb
    write /sys/class/android_usb/android0/enable 1
    start adbd
    setprop sys.usb.state adb
"""


def parse_cpio(cpio):
    pos, out = 0, []
    while pos < len(cpio):
        hdr = cpio[pos:pos + 110]
        f = [int(hdr[6 + i * 8:14 + i * 8], 16) for i in range(13)]
        namesize, filesize = f[11], f[6]
        nstart = pos + 110
        name = cpio[nstart:nstart + namesize - 1].decode()
        dstart = (nstart + namesize + 3) & ~3
        body = cpio[dstart:dstart + filesize]
        pos = (dstart + filesize + 3) & ~3
        out.append([name, f, body])
        if name == "TRAILER!!!":
            break
    return out


def build_cpio(entries):
    buf = bytearray()
    for name, f, body in entries:
        f = list(f)
        f[6] = len(body)
        nb = name.encode() + b"\0"
        f[11] = len(nb)
        buf += b"070701" + b"".join(b"%08X" % v for v in f) + nb
        buf += b"\0" * ((-len(buf)) % 4)
        buf += body
        buf += b"\0" * ((-len(buf)) % 4)
    return bytes(buf)


def main():
    src, dst = Path(sys.argv[1]), Path(sys.argv[2])
    data = src.read_bytes()
    assert data[:8] == b"ANDROID!"
    ksize, kaddr, rsize, raddr, ssize, saddr, tags, page = struct.unpack_from("<8I", data, 8)
    assert ssize == 0
    pages = lambda n: (n + page - 1) // page
    kernel = data[page:page + ksize]
    roff = page + pages(ksize) * page
    entries = parse_cpio(gzip.decompress(data[roff:roff + rsize]))

    kept, changed = [], []
    for e in entries:
        name = e[0]
        if name in DROP:
            changed.append(f"뺌 {name}")
            continue
        if name == "init.rc":
            body = e[2].replace(b"import /init.recovery.service.rc\n", b"# (removed) import /init.recovery.service.rc\n")
            body += ADB_RC
            e[2] = body
            changed.append("고침 init.rc (TWRP 서비스 import 제거, adb 블록 추가)")
        if name == "default.prop":
            e[2] = e[2].replace(b"ro.secure=1", b"ro.secure=0")
            changed.append("고침 default.prop (ro.secure=0)")
        kept.append(e)
    ramdisk = gzip.compress(build_cpio(kept), 9)

    hdr = bytearray(data[:page])
    struct.pack_into("<I", hdr, 16, len(ramdisk))
    # id 필드(576..608)는 SHA1(kernel, ksize, ramdisk, rsize, second, ssize) 이다
    sha = hashlib.sha1()
    for blob in (kernel, ramdisk, b""):
        sha.update(blob)
        sha.update(struct.pack("<I", len(blob)))
    hdr[576:608] = sha.digest() + b"\0" * 12
    pad = lambda b: b + b"\0" * ((-len(b)) % page)
    dst.write_bytes(bytes(hdr) + pad(kernel) + pad(ramdisk))
    print("\n".join(changed))
    print(f"새 이미지 {dst} {dst.stat().st_size} bytes, ramdisk {len(ramdisk)} bytes")


if __name__ == "__main__":
    main()

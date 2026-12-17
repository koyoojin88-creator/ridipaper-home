#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
"""안드로이드 boot/recovery 이미지(헤더 v0)를 풀어 kernel, ramdisk 와 램디스크 안 파일들을 꺼낸다.

  python3 -I tools/unpack_bootimg.py <이미지> <출력폴더>

램디스크(gzip cpio newc)는 파일 이름을 검사해 출력폴더 밖으로 나가는 경로는 건너뛴다. 심볼릭 링크는 만들지 않고 목록에만 적는다.
"""
import gzip
import struct
import sys
from pathlib import Path


def main():
    img, out = Path(sys.argv[1]), Path(sys.argv[2])
    data = img.read_bytes()
    assert data[:8] == b"ANDROID!", "boot 이미지가 아니다"
    (ksize, kaddr, rsize, raddr, ssize, saddr, tags, page) = struct.unpack_from("<8I", data, 8)
    name = data[48:64].split(b"\0")[0].decode(errors="replace")
    cmdline = data[64:576].split(b"\0")[0].decode(errors="replace")
    out.mkdir(parents=True, exist_ok=True)
    info = (f"page={page} kernel={ksize}@0x{kaddr:08x} ramdisk={rsize}@0x{raddr:08x} "
            f"second={ssize} tags=0x{tags:08x}\nname={name!r}\ncmdline={cmdline!r}\n")
    (out / "header.txt").write_text(info)
    print(info)

    def pages(n):
        return (n + page - 1) // page

    koff = page
    roff = koff + pages(ksize) * page
    (out / "kernel").write_bytes(data[koff:koff + ksize])
    rd = data[roff:roff + rsize]
    (out / "ramdisk.cpio.gz").write_bytes(rd)

    cpio = gzip.decompress(rd)
    root = (out / "ramdisk").resolve()
    root.mkdir(exist_ok=True)
    listing = []
    pos = 0
    while pos < len(cpio):
        hdr = cpio[pos:pos + 110]
        assert hdr[:6] in (b"070701", b"070702"), f"cpio 머리 이상 @{pos}"
        f = [int(hdr[6 + i * 8:14 + i * 8], 16) for i in range(13)]
        mode, filesize, namesize = f[1], f[6], f[11]
        nstart = pos + 110
        fname = cpio[nstart:nstart + namesize - 1].decode(errors="replace")
        dstart = (nstart + namesize + 3) & ~3
        body = cpio[dstart:dstart + filesize]
        pos = (dstart + filesize + 3) & ~3
        if fname == "TRAILER!!!":
            break
        kind = {0o040000: "dir", 0o100000: "file", 0o120000: "link"}.get(mode & 0o170000, "other")
        target = (root / fname).resolve()
        if not str(target).startswith(str(root)):
            listing.append(f"건너뜀(경로 밖) {fname}")
            continue
        if kind == "dir":
            target.mkdir(parents=True, exist_ok=True)
        elif kind == "file":
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(body)
        listing.append(f"{kind:5} {oct(mode & 0o7777):>6} {filesize:>9} {fname}"
                       + (f" -> {body.decode(errors='replace')}" if kind == "link" else ""))
    (out / "ramdisk-list.txt").write_text("\n".join(listing) + "\n")
    print(f"램디스크 항목 {len(listing)}개, 목록: {out / 'ramdisk-list.txt'}")


if __name__ == "__main__":
    main()

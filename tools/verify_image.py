#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# © 2026 고유진
"""RAM 부팅한 기기에서 받은 덤프를 4MB 조각마다 기기의 SHA1 과 견주고, 다른 조각은 다시 받아 끼운다.

  python3 tools/verify_image.py <덤프 파일> </dev/block/...>

기기에서는 읽기만 한다. 고치는 것은 맥의 덤프 파일뿐이다. 기기가 잰 해시는 <덤프 파일>.chunks.txt 에 남긴다.
7.8GB 를 받는 중 비트 하나가 뒤집힌 일이 있어 만들었다. 모두 같으면 0, 남은 것이 있으면 1 로 끝난다.
"""
import hashlib
import os
import re
import subprocess
import sys

B = 4194304
ADB = os.environ.get("ADB", "adb")


def main():
    img, dev = sys.argv[1], sys.argv[2]
    if not re.fullmatch(r"/dev/block/[a-z0-9]+", dev):
        sys.exit("장치 경로가 이상하다: " + dev)
    n = (os.path.getsize(img) + B - 1) // B
    # dd skip= 을 조각마다 부르면 갈수록 느려진다. 한 번 열어 차례로 읽는다.
    loop = (f"i=0; while [ $i -lt {n} ]; do h=$(dd bs={B} count=1 2>/dev/null | sha1sum); "
            f'echo "$i ${{h%% *}}"; i=$((i+1)); done < {dev}')
    print(f"기기에서 조각 {n}개의 해시를 잰다")
    out = subprocess.run([ADB, "shell", loop], capture_output=True, text=True).stdout
    want = dict(re.findall(r"^(\d+) ([0-9a-f]{40})\s*$", out, re.M))
    with open(img + ".chunks.txt", "w") as f:
        f.writelines(f"{k} {v}\n" for k, v in want.items())
    if len(want) != n:
        sys.exit(f"기기 해시가 모자란다: {len(want)}/{n}")
    left = 0
    with open(img, "r+b") as f:
        for i in range(n):
            f.seek(i * B)
            old = f.read(B)
            if hashlib.sha1(old).hexdigest() == want[str(i)]:
                continue
            for _ in range(3):
                new = subprocess.run([ADB, "exec-out", f"dd if={dev} bs={B} skip={i} count=1 2>/dev/null"],
                                     capture_output=True).stdout
                if len(new) == len(old) and hashlib.sha1(new).hexdigest() == want[str(i)]:
                    f.seek(i * B)
                    f.write(new)
                    print(f"조각 {i}: 다시 받아 고쳤다")
                    break
            else:
                left += 1
                print(f"조각 {i}: 세 번 받아도 다르다")
    print("모두 같다" if not left else f"다른 조각 {left}개가 남았다")
    return 1 if left else 0


if __name__ == "__main__":
    sys.exit(main())

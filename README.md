# 리디페이퍼에 내 런처 올리기

6인치 리디페이퍼(RP1)를 통째로 백업하고, ADB 를 켜고, 직접 만든 홈 화면을 올리는 도구와 기록이다.
리디 앱은 그대로 두고 책도 전처럼 읽는다. 기기를 켰을 때 뜨는 홈 화면만 바뀐다.

![에뮬레이터에서 뜬 홈 화면과 기기 설정](docs/img/screens.png)

위 그림은 에뮬레이터에서 떴다. 리디페이퍼에서는 첫 칸이 리디 서재다.

## 시작하기 전에

**기기 한 대에서만 해 봤다.** 기종은 RP1, 리디 펌웨어는 1.2.4, 컴퓨터는 애플 실리콘 맥이다. 다른 기종이나 펌웨어에서는 어떻게 될지 모른다.

- 시스템을 고치는 일이라 기기가 켜지지 않게 될 수 있고, 수리를 거절당할 수 있다. 잃어도 되는 기기로 하고, 결과는 스스로 책임진다.
- 1~2단계는 기기에 아무것도 쓰지 않는다. 3단계는 data 파티션에 파일 둘, 4단계는 system 파티션에 파일 하나를 쓴다.
- 백업으로 기기를 되살리는 것은 해 보지 않았다.
- 리디 펌웨어를 업데이트하면 system 이 덮여 런처가 없어질 수 있다. 1.2.5 알림이 왔지만 받지 않고 1.2.4 에 머물렀다.
- 리디의 DRM 과 계정은 건드리지 않는다. 루팅 앱(su)도 넣지 않는다.

이 저장소에는 리디 펌웨어, 남이 만든 커널, 지어 둔 이미지와 APK 가 없다. 필요한 것은 각자 받아서 짓는다.

## 내 기기가 맞는지 보기

기기 부트로더의 fastboot 은 USB 장치 클래스가 255 다. 맥의 공식 fastboot(37.0.1)은 이 기기를 찾지 못해서, libusb 로 직접 말하는 작은 도구를 만들었다.

```sh
brew install libusb pkg-config
tools/build_tools.sh
tools/bin/fbget 60 getvar:product
```

마지막 줄을 돌려 두고, 꺼진 기기에서 전원 버튼과 오른쪽 위 넘김 버튼을 같이 누른다. `i.mx6sl NTX Smart Device` 가 나오면 같은 계열의 보드다.
그래도 같은 기종이라는 보장은 아니다. 기기의 정보 화면에서 펌웨어 번호도 본다. `fbget` 은 값을 묻기만 하고 다른 명령은 거절한다.

Rockchip 칩을 쓴 초기 기종(아래 2016년 저장소의 대상)에는 이 방법이 맞지 않는다. 페이퍼 프로는 [PaperProKitchen](https://github.com/limerainne/PaperProKitchen)을 본다.

## 1. 메모리에만 올라가는 부팅 이미지 만들기

PaperProKitchen 이 페이퍼 프로용으로 내놓은 리커버리에서 커널은 그대로 두고 램디스크만 바꾼다. 저장장치를 마운트하는 부분과 루팅 꾸러미를 빼고, 켜지면 ADB 만 열게 한다.

1. [PaperProKitchen 릴리스](https://github.com/limerainne/PaperProKitchen/releases)에서 `recovery_adb_r13.img` 를 받는다.
2. 받은 파일의 SHA-256 이 아래와 같은지 본다.

```sh
shasum -a 256 recovery_adb_r13.img
# f11489c436a2fc513390d932532112b8c11a3c1e8ba3ea9f51fbc9da78ac63f7
mkdir -p build
python3 -I tools/make_adb_ramboot.py recovery_adb_r13.img build/adb_ramboot.img
```

만든 이미지에는 남의 커널과 프로그램이 들어 있다. 그 저장소에는 라이선스 표시가 없으니(2026-12-17 확인) 다시 나눠 주지 않는다.

## 2. 통째로 백업하기

`adb`([platform-tools](https://developer.android.com/tools/releases/platform-tools))가 있어야 한다. `ramboot_try.sh` 는 맥 전용이다.

```sh
tools/ramboot_try.sh
```

돌려 두고 앞에서처럼 전원 버튼과 오른쪽 위 넘김 버튼으로 켠다. 10~30초 안에 이미지를 보내지 못하면 평소처럼 켜진다.
**한 번에 안 될 수 있다.** 2026-11-15 에 여섯 번 해서 세 번 됐고, 나머지는 평소 부팅으로 빠졌다. 2026-12-18 에는 이미지를 세 번 보내 두 번 됐고, 한 번은 기기가 fastboot 으로 되돌아왔다. 원인은 못 밝혔다. 안 되면 끄고 다시 한다.
이미지를 보내면 `<< OKAY` 두 번과 `보냄, 부팅 기다림` 이 찍히고, fastboot 장치가 사라질 때까지 다시 보내지 않는다. 기기가 fastboot 으로 되돌아오면 그때 다시 보낸다.

`recovery ADB 연결` 이 나오면 저장장치 전체(7.8GB)를 받는다. 35분 걸렸다.

```sh
mkdir -p backup
adb exec-out 'dd if=/dev/block/mmcblk0 bs=4194304 2>/dev/null' > backup/mmcblk0.img
python3 tools/verify_image.py backup/mmcblk0.img /dev/block/mmcblk0
```

둘째 명령은 4MB 조각마다 기기와 해시를 견주고, 다른 조각은 다시 받는다. 처음 받은 파일에서 비트 하나가 뒤집혀 있었으니 꼭 돌린다. `모두 같다` 가 나오기 전에는 다음으로 가지 않는다.
받은 파일은 다른 디스크에도 복사해 둔다. 책과 계정 정보가 들어 있으니 남에게 주거나 인터넷에 올리지 않는다.

## 3. 평소에도 ADB 켜기

⚠️ 여기서부터 기기에 쓴다. 2단계의 부팅 상태에서 이어서 한다.

```sh
adb push ~/.android/adbkey.pub /tmp/adbkey.pub
adb shell 'set -e
mkdir -p /mnt/d
mount -t ext4 -o rw /dev/block/mmcblk0p7 /mnt/d
printf "mtp,adb" > /mnt/d/property/persist.sys.usb.config
chown 0:0 /mnt/d/property/persist.sys.usb.config
chmod 600 /mnt/d/property/persist.sys.usb.config
cat /tmp/adbkey.pub > /mnt/d/misc/adb/adb_keys
chown 1000:2000 /mnt/d/misc/adb/adb_keys
chmod 640 /mnt/d/misc/adb/adb_keys
sync
umount /mnt/d'
```

`adb_keys` 에 넣은 키를 가진 컴퓨터만 붙을 수 있다. 명령 사이에 `couldn't find any tzdata` 가 찍히는 것은 괜찮다.

## 4. 런처 올리기

리디 앱은 홈 화면 우선순위가 1000 이다. 보통 앱으로 깐 런처는 매니페스트에 1001 을 적어도 무시돼서, 런처를 시스템 앱 자리에 한 번 넣어야 한다.

짓는 데는 Android Studio 와 SDK(build-tools 36.0.0, platform 36)가 필요하다. Gradle 은 쓰지 않는다.

```sh
tools/build_launcher.sh        # → build/launcher/home.apk
```

서명 키는 `build/launcher/debug.keystore` 에 저절로 생긴다. 이 파일을 잃으면 나중에 업데이트를 덮어 깔 수 없으니 따로 둔다.

2단계의 부팅 상태에서 넣는다.

```sh
adb push build/launcher/home.apk /tmp/RPHome.apk
adb shell 'set -e
mkdir -p /mnt/s
mount -t ext4 -o rw /dev/block/mmcblk0p5 /mnt/s
cp /tmp/RPHome.apk /mnt/s/app/RPHome.apk
chown 0:0 /mnt/s/app/RPHome.apk
chmod 644 /mnt/s/app/RPHome.apk
sync
sha1sum /mnt/s/app/RPHome.apk /tmp/RPHome.apk
umount /mnt/s'
adb reboot
```

해시 두 줄이 같아야 한다. 다시 켜지면 런처가 홈으로 뜬다. 그 뒤의 업데이트는 평소 상태에서 `tools/install_launcher.sh` 로 덮어 깐다.

## 런처 쓰는 법

| 조작 | 하는 일 |
|---|---|
| 칸 누르기 | 연다 |
| 넘김 버튼 | 고른 칸을 옮긴다 |
| 왼쪽 퀵버튼 짧게 | 런처에서는 고른 칸을 연다. 다른 앱에서는 런처로 돌아온다 |
| 위 넘김 버튼 길게 | 화면 전체를 새로 그린다 |
| 칸을 길게 누르기 | 폴더에 넣기, 빼기, 이름 바꾸기. 빈 자리를 길게 누르면 아무 일도 없다 |

- 리디도 퀵버튼 신호를 같이 받아 자기 설정대로 움직인다. 리디의 '퀵 버튼 설정'을 새로 고침으로 바꿔 두고 썼다.
- 메모와 손글씨는 내부 저장소의 `Notes` 폴더에 남는다. 런처에는 인터넷 권한이 없다.
- 내부 저장소의 `Fonts` 폴더에 .ttf 나 .otf 를 넣으면 기기 설정에서 글꼴로 고를 수 있다.
- 기기 설정의 "전체 새로 고침"은 값은 바뀌지만 리디 앱에서 효과가 있는지는 확인하지 못했다.

책은 [KOReader](https://github.com/koreader/koreader/releases)(v2026.07.1, 32비트 ARM)로도 읽었다. `adb install` 로 깔면 첫 화면에 나온다.

## 되돌리기

넣은 것을 거꾸로 지우는 순서다. 2단계의 부팅 상태에서 한다. 런처 되돌리기는 2026-12-18 에 해 봤고, ADB 되돌리기는 해 보지 않았다.

런처는 덮어 깐 업데이트가 있으면 먼저 평소 상태에서 `adb uninstall local.ridipaper.home` 을 한다. 그다음 2단계처럼 켜서 system 의 `app/RPHome.apk` 를 지운다.

```sh
adb shell 'set -e
mkdir -p /mnt/s
mount -t ext4 -o rw /dev/block/mmcblk0p5 /mnt/s
rm /mnt/s/app/RPHome.apk
sync
umount /mnt/s'
adb reboot
```

다시 켜지면 리디 서재가 홈으로 뜬다. 리디 로그인과 책은 그대로였다. 런처의 설정(폴더, 글꼴 고른 것)은 이때 지워진다. 기기 기록에 `System package local.ridipaper.home no longer exists; wiping its data` 가 찍힌다.

ADB 는 `/dev/block/mmcblk0p7` 을 쓰기로 마운트해 3단계에서 만든 파일 둘을 지운다. `adb_keys` 가 원래 있던 기기라면 백업에서 되돌린다. 지우면 컴퓨터에서 평소 상태의 기기에 닿을 수 없다.

## 확인한 것과 못 한 것

1~4단계의 기기 명령은 2026-11-15 에 처음 돌렸다. 2026-12-18 에 이 저장소의 도구와 런처로 같은 기기(RP1, 펌웨어 1.2.4)에서 2~4단계와 런처 되돌리기를 다시 했다.
그 기기는 이미 ADB 가 켜져 있고 다른 키로 서명한 런처를 쓰던 것이라, 처음 하는 기기와 똑같은 조건은 아니다.

| 항목 | 상태 |
|---|---|
| 런처 1.0 | 쓰던 런처(1.13)에서 개인 서버와 루트가 필요한 기능을 뺀 판이다. 2026-12-18 기기에 4단계대로 넣어 홈으로 떴다. 칸 누르기, 넘김 버튼, 퀵버튼, 위 넘김 버튼 길게, 폴더 만들기(한글 이름), 메모, 손글씨, 기기 설정(조명, 글꼴)을 손으로 써 봤다. 손글씨 그림이 `Notes` 에 저장되는지는 보지 않았다 |
| `install_launcher.sh` | 2026-12-18 기기에서 같은 APK 를 덮어 깔아 `Success`, 오류 창이 뜨지 않았다 |
| `make_adb_ramboot.py` | 만들 때마다 바이트는 다르지만(묶은 시각이 들어간다) 커널, 램디스크의 파일, 머리 정보가 기기에서 쓴 이미지와 같다. 2026-12-18 이 이미지로 기기를 띄웠다 |
| `verify_image.py` | 2026-12-18 기기의 system(p5, 384MB)과 data(p7, 512MB) 파티션을 받아 돌려 `모두 같다` 가 나왔다. 저장장치 전체로는 돌리지 않았다. 망가진 조각을 다시 받는 것은 가짜 adb 로만 봤다 |
| `ramboot_try.sh` | 2026-12-18 기기에서 돌려 메모리 부팅이 됐다. 그때 보낸 뒤 0.5초 만에 같은 장치에 한 번 더 보내려다 `보내기 실패: LIBUSB_ERROR_IO` 가 찍혀서, 장치가 사라질 때까지 기다리게 고쳤다. 고친 판은 가짜 장치로만 돌려 봤다 |
| 3·4단계 명령 | 2026-12-18 글자 그대로 돌렸다. 3단계는 이미 켜 둔 기기라 같은 값을 다시 쓴 것이다 |
| 되돌리기 | 런처는 2026-12-18 에 해 봤다. ADB 는 해 보지 않았다 |
| `build_tools.sh` | 직접 지은 libusb 1.0.27 로 빌드했다. brew 로 깐 libusb 로는 해 보지 않았다 |

## 앞선 작업과 다른 점

| 저장소 | 대상 | 방식 |
|---|---|---|
| [ridi-paper-root-image](https://github.com/d3m3vilurr/ridi-paper-root-image)(2016) | 리디페이퍼, Rockchip | 리눅스의 rkflashkit 으로 system 을 받아 루팅하고 다시 쓴다 |
| [ridi-paper-pro-root-image](https://github.com/d3m3vilurr/ridi-paper-pro-root-image)(2018) | 페이퍼 프로 | fastboot 으로 고친 리커버리를 띄워 루팅한다 |
| [PaperProKitchen](https://github.com/limerainne/PaperProKitchen)(2018) | 페이퍼 프로 | 루팅, 앱 설치, 리디 앱 기능 변경을 묶은 도구. 다른 세대는 다른 방법을 찾으라고 적혀 있다 |
| 이 저장소(2026) | 6인치 RP1 | 루팅 앱 없이 백업, ADB, 런처만 다룬다. 맥에서 fastboot 을 못 잡는 문제를 푼 도구가 있다 |

1단계는 PaperProKitchen 의 리커버리가 있어서 할 수 있었다. 그 리커버리의 출처는 그 저장소의 [CREDITS](https://github.com/limerainne/PaperProKitchen/blob/master/CREDITS.md)에 적혀 있다.

기기에서 잰 사실은 [docs/device.md](docs/device.md)에 모았다.

리디와는 관계없는 개인 작업이다. 리디페이퍼는 리디의 제품 이름이다.

## 라이선스

[GPL-3.0-or-later](LICENSE). 머리에 표시가 없는 파일(문서, 그림, 아이콘)도 같다.
PaperProKitchen 의 리커버리와 그것으로 만든 부팅 이미지는 남의 것이라 여기에 들지 않는다.

© 2026 고유진

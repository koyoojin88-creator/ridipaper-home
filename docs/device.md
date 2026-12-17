# 기기에서 잰 사실

2026-11-15 부터 리디페이퍼 한 대(리디 펌웨어 1.2.4, 빌드 2024-02-24)에서 잰 것이다.

## 하드웨어와 시스템

- `ro.product.model=RIDIPAPER`, `ro.product.name=RP1`. 안드로이드 4.4.2, Netronix 보드 `E60QU0`.
- Freescale i.MX6SL(Cortex-A9 한 코어, 최대 996MHz), 메모리 991,752kB, eMMC 7,820,083,200바이트. 화면 1072×1448.
- 입력 장치: `gpio-keys`(버튼), `cyttsp5_mt`(터치), `kionix_accel`(가속도계).
- 평소 부팅의 SELinux 는 꺼져 있다. `ro.secure=1`, `ro.debuggable=0`.
- 셸에 `head`·`tail`·`tr` 이 없다. `busybox tail` 처럼 부른다.

## USB

| 상태 | VID:PID | 메모 |
|---|---|---|
| 평소 | `1f85:6ae4` | 처음에는 MTP 만 나온다. ADB 를 켜도 번호는 같다 |
| fastboot | `18d1:0d02` | 장치 클래스 255/255/255, 인터페이스 255/66/3, OUT 0x02, IN 0x83. fastboot 0.5 |
| 이 저장소의 이미지로 RAM 부팅 | `18d1:4ee7` | `adb devices` 에 `recovery` 로 나온다 |

- fastboot 은 `version` 과 `product` 만 답하고, 물어본 다른 값(`all`, `secure`, `unlocked`, `max-download-size`, `partition-size:*`)에는 "unknown var" 라고 한다.
- `adb reboot bootloader` 로는 fastboot 에 들어가지 않고 평소처럼 켜진다. 버튼으로만 들어간다.
- 오른쪽 버튼과 전원으로 순정 리커버리가 뜬 적도 있다. 이때는 USB 장치가 보이지 않았다. 위아래 어느 버튼이었는지는 적어 두지 않았다.

## 파티션

| 번호 | 시작 섹터 | 섹터 수 | 쓰임 |
|---|---|---|---|
| p1 | 2048 | 12224 | boot |
| p2 | 38912 | 65536 | recovery |
| p3 | 104449 | 2 | 확장 파티션 |
| p4 | 3211221 | 12029612 | 내부 저장소 |
| p5 | 106498 | 786416 | system |
| p6 | 894962 | 1236993 | cache |
| p7 | 2134003 | 1048577 | data |
| p8 | 3184628 | 16368 | device |
| p9 | 3203044 | 8176 | misc |

p5 와 p7 은 마운트해서 확인했다. 나머지 쓰임은 페이퍼 프로 리커버리의 표를 따라 적었다.

## 버튼

| 버튼 | 리눅스 키 | 안드로이드 키 |
|---|---|---|
| 오른쪽 위 | KEY_F21(191) | PAGE_UP |
| 오른쪽 아래 | KEY_F22(192) | PAGE_DOWN |
| 왼쪽 퀵버튼 | KEY_F1(59) | PROG_RED |

퀵버튼은 앱에 키로 오지 않는다. 시스템이 가로채 방송으로 바꿔 보낸다. 짧게 누르면 `com.ridi.paper.ACTION.RUN_QUICK_ACTION`, 길게 누르면 `com.ridi.paper.ACTION.SHOW_QUICK_LAUNCHER` 다.

## 홈 화면

- 리디의 홈은 `com.ridi.paper/com.ridi.books.viewer.common.activity.SetupWizardActivity` 이고 우선순위가 1000 이다.
- 런처를 `/system/app` 에 한 번 넣어 두면, 그 위에 `adb install -r` 로 덮어 깔아도 우선순위 1001 이 유지된다.
- 런처가 화면에 떠 있을 때 덮어 깔면 "홈(이)가 중지되었습니다" 창이 떠서 키를 가로챈다. `tools/install_launcher.sh` 는 설정 화면을 앞에 세운 뒤 깔아 이를 피한다.

## e-ink 갱신

- `android.view.View` 에 상수가 있다. 갱신 방식은 PARTIAL=0, FULL=32. 파형은 INIT=0, DU=1, GC16=2, GC4=3, A2=4, GL16=5.
- `invalidate(int)` 와 `invalidate(Rect, int)` 가 이 값을 받는다. 공개된 SDK 에는 없어서 리플렉션으로 부른다.
- 화면 전체를 새로 그릴 때는 34(FULL|GC16)를 쓴다. `logcat` 의 `update_to_display` 줄에 `updatemode=22`(16진수)로 찍힌다.

## 조명

- `Settings.System` 의 `screen_brightness`(0~255)를 바꾸면 앞 조명이 바로 따라온다.
- `front_light_switch` 는 바꿔도 조명이 그대로다. 그래서 런처는 조명을 끌 때 밝기를 0 으로 둔다.

## 화면 뜨기

평소 모드의 ADB 에서는 `exec-out` 이 되지 않아 파일로 떠서 가져온다. 그림은 가로로 나온다.

```sh
adb shell screencap -p /sdcard/x.png && adb pull /sdcard/x.png
```

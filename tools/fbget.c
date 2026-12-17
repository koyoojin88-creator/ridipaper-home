// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
// 최소 fastboot 질의 도구. 맥의 fastboot 이 장치 클래스 255 인 Netronix fastboot 을 못 잡아서 libusb 로 직접 말한다.
// getvar 만 보낸다. 다른 명령(boot, flash, erase, oem, reboot 등)은 코드에서 거부한다.
// 빌드: tools/build_tools.sh
// 사용: tools/bin/fbget [대기초] getvar:all getvar:product ...
#include <libusb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define VID 0x18d1
#define PID 0x0d02
#define EP_OUT 0x02
#define EP_IN 0x83

static int send_cmd(libusb_device_handle *h, const char *cmd) {
    if (strncmp(cmd, "getvar:", 7) != 0) { printf("거부: getvar 만 보낸다 (%s)\n", cmd); return -1; }
    int n = 0;
    int r = libusb_bulk_transfer(h, EP_OUT, (unsigned char *)cmd, (int)strlen(cmd), &n, 2000);
    if (r) { printf("보내기 실패 %s: %s\n", cmd, libusb_error_name(r)); return r; }
    printf(">> %s\n", cmd);
    for (int i = 0; i < 400; i++) {
        unsigned char buf[257] = {0};
        r = libusb_bulk_transfer(h, EP_IN, buf, 256, &n, 3000);
        if (r) { printf("받기 실패: %s\n", libusb_error_name(r)); return r; }
        buf[n] = 0;
        printf("<< %s\n", buf);
        if (!strncmp((char *)buf, "OKAY", 4) || !strncmp((char *)buf, "FAIL", 4)) return 0;
    }
    return 0;
}

int main(int argc, char **argv) {
    int wait_s = argc > 1 ? atoi(argv[1]) : 30;
    libusb_context *ctx;
    if (libusb_init(&ctx)) return 1;
    libusb_device_handle *h = NULL;
    for (int t = 0; t < wait_s * 10 && !h; t++) {
        h = libusb_open_device_with_vid_pid(ctx, VID, PID);
        if (!h) usleep(100000);
    }
    if (!h) { printf("%04x:%04x 를 %d초 동안 못 찾음\n", VID, PID, wait_s); return 1; }
    int cfg = 0;
    libusb_get_configuration(h, &cfg);
    if (cfg != 1) printf("set_configuration(1): %s\n", libusb_error_name(libusb_set_configuration(h, 1)));
    int r = libusb_claim_interface(h, 0);
    if (r) { printf("claim 실패: %s\n", libusb_error_name(r)); return 1; }
    for (int i = 2; i < argc; i++) send_cmd(h, argv[i]);
    libusb_release_interface(h, 0);
    libusb_close(h);
    libusb_exit(ctx);
    return 0;
}

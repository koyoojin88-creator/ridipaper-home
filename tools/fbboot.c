// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
// fastboot 으로 이미지를 RAM 에 올려 한 번 부팅만 한다(download + boot). flash·erase·oem 은 이 도구에 없다.
// 맥 공식 fastboot 이 장치 클래스 255 인 Netronix fastboot 을 못 잡아서 libusb 로 직접 말한다.
// 빌드: tools/build_tools.sh
// 사용: tools/bin/fbboot <boot.img> --ram-only [대기초]
#include <libusb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define VID 0x18d1
#define PID 0x0d02
#define EP_OUT 0x02
#define EP_IN 0x83

static int reply(libusb_device_handle *h, char *out, int timeout_ms) {
    for (int i = 0; i < 100; i++) {
        unsigned char buf[257] = {0};
        int n = 0, r = libusb_bulk_transfer(h, EP_IN, buf, 256, &n, timeout_ms);
        if (r) { printf("받기 실패: %s\n", libusb_error_name(r)); return -1; }
        buf[n] = 0;
        printf("<< %s\n", buf);
        if (!strncmp((char *)buf, "INFO", 4)) continue;
        if (out) strcpy(out, (char *)buf);
        return 0;
    }
    return -1;
}

static int cmd(libusb_device_handle *h, const char *c, char *out, int timeout_ms) {
    int n = 0, r = libusb_bulk_transfer(h, EP_OUT, (unsigned char *)c, (int)strlen(c), &n, 3000);
    printf(">> %s\n", c);
    if (r) { printf("보내기 실패: %s\n", libusb_error_name(r)); return -1; }
    return reply(h, out, timeout_ms);
}

int main(int argc, char **argv) {
    if (argc < 3 || strcmp(argv[2], "--ram-only")) { fprintf(stderr, "usage: fbboot <boot.img> --ram-only [wait_s]\n"); return 2; }
    int wait_s = argc > 3 ? atoi(argv[3]) : 60;
    FILE *fp = fopen(argv[1], "rb");
    if (!fp) { perror(argv[1]); return 1; }
    fseek(fp, 0, SEEK_END);
    long size = ftell(fp);
    fseek(fp, 0, SEEK_SET);
    unsigned char *img = malloc(size);
    if (fread(img, 1, size, fp) != (size_t)size) { printf("읽기 실패\n"); return 1; }
    fclose(fp);
    if (memcmp(img, "ANDROID!", 8)) { printf("boot 이미지가 아니다\n"); return 1; }

    libusb_context *ctx;
    if (libusb_init(&ctx)) return 1;
    libusb_device_handle *h = NULL;
    printf("fastboot 장치 %04x:%04x 기다리는 중(%d초)\n", VID, PID, wait_s);
    for (int t = 0; t < wait_s * 10 && !h; t++) {
        h = libusb_open_device_with_vid_pid(ctx, VID, PID);
        if (!h) usleep(100000);
    }
    if (!h) { printf("못 찾음\n"); return 1; }
    // 버튼을 누른 채로 바로 보내면 평소 부팅으로 넘어간 일이 두 번 있었다. 손을 뗄 시간을 준다.
    int settle = getenv("FB_SETTLE") ? atoi(getenv("FB_SETTLE")) : 6;
    printf("장치 잡음, %d초 기다린 뒤 보낸다\n", settle);
    sleep(settle);
    int cfg = 0;
    libusb_get_configuration(h, &cfg);
    if (cfg != 1) libusb_set_configuration(h, 1);
    if (libusb_claim_interface(h, 0)) { printf("claim 실패\n"); return 1; }

    char resp[300], c[64];
    snprintf(c, sizeof c, "download:%08lx", size);
    if (cmd(h, c, resp, 5000) || strncmp(resp, "DATA", 4)) { printf("download 거절\n"); return 1; }
    long sent = 0;
    while (sent < size) {
        int chunk = size - sent > 1 << 20 ? 1 << 20 : (int)(size - sent), n = 0;
        int r = libusb_bulk_transfer(h, EP_OUT, img + sent, chunk, &n, 10000);
        if (r) { printf("전송 실패 @%ld: %s\n", sent, libusb_error_name(r)); return 1; }
        sent += n;
    }
    printf("보냄 %ld bytes\n", sent);
    if (reply(h, resp, 15000) || strncmp(resp, "OKAY", 4)) { printf("download 완료 응답 이상\n"); return 1; }
    cmd(h, "boot", resp, 15000);
    libusb_release_interface(h, 0);
    libusb_close(h);
    libusb_exit(ctx);
    return 0;
}

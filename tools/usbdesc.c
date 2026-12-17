// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
// 지정한 VID:PID 장치의 설정·인터페이스·엔드포인트 디스크립터를 읽어 출력한다. 읽기만 한다.
// 빌드: tools/build_tools.sh
// 사용: tools/bin/usbdesc 18d1 0d02 [초]   // 장치가 나타날 때까지 [초] 기다린다(기본 60)
#include <libusb.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

int main(int argc, char **argv) {
    if (argc < 3) { fprintf(stderr, "usage: usbdesc VID PID [wait_s]\n"); return 2; }
    unsigned vid = strtoul(argv[1], NULL, 16), pid = strtoul(argv[2], NULL, 16);
    int wait_s = argc > 3 ? atoi(argv[3]) : 60;
    libusb_context *ctx;
    if (libusb_init(&ctx)) return 1;
    for (int t = 0; t < wait_s * 10; t++) {
        libusb_device **list;
        ssize_t n = libusb_get_device_list(ctx, &list);
        for (ssize_t i = 0; i < n; i++) {
            struct libusb_device_descriptor d;
            libusb_get_device_descriptor(list[i], &d);
            if (d.idVendor != vid || d.idProduct != pid) continue;
            printf("device %04x:%04x class=%u sub=%u proto=%u bcdDevice=%04x configs=%u\n",
                   d.idVendor, d.idProduct, d.bDeviceClass, d.bDeviceSubClass, d.bDeviceProtocol,
                   d.bcdDevice, d.bNumConfigurations);
            for (int c = 0; c < d.bNumConfigurations; c++) {
                struct libusb_config_descriptor *cfg;
                if (libusb_get_config_descriptor(list[i], c, &cfg)) { printf(" config %d: 읽기 실패\n", c); continue; }
                printf(" config %d value=%u interfaces=%u\n", c, cfg->bConfigurationValue, cfg->bNumInterfaces);
                for (int k = 0; k < cfg->bNumInterfaces; k++) {
                    const struct libusb_interface *itf = &cfg->interface[k];
                    for (int a = 0; a < itf->num_altsetting; a++) {
                        const struct libusb_interface_descriptor *id = &itf->altsetting[a];
                        printf("  if %u alt %u class=%u sub=%u proto=%u eps=%u\n", id->bInterfaceNumber,
                               id->bAlternateSetting, id->bInterfaceClass, id->bInterfaceSubClass,
                               id->bInterfaceProtocol, id->bNumEndpoints);
                        for (int e = 0; e < id->bNumEndpoints; e++)
                            printf("   ep 0x%02x attr=%u maxpkt=%u\n", id->endpoint[e].bEndpointAddress,
                                   id->endpoint[e].bmAttributes, id->endpoint[e].wMaxPacketSize);
                    }
                }
                libusb_free_config_descriptor(cfg);
            }
            libusb_free_device_list(list, 1);
            libusb_exit(ctx);
            return 0;
        }
        libusb_free_device_list(list, 1);
        usleep(100000);
    }
    printf("장치 %04x:%04x 를 %d초 동안 못 찾음\n", vid, pid, wait_s);
    libusb_exit(ctx);
    return 1;
}

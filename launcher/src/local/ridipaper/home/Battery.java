// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.content.Intent;
import android.os.BatteryManager;

/** 배터리 잔량과 충전 상태. 홈 머리줄(아이콘)과 기기 설정("충전 중 75%" · "충전 완료 100%" · "배터리 75%")이 같이 쓴다. */
final class Battery {
    private Battery() { }

    static final int DRAIN = 0, CHARGING = 1, FULL = 2;

    /** 0~100, 값이 없으면 -1. */
    static int pct(Intent bat) {
        if (bat == null) return -1;
        int lv = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return lv < 0 ? -1 : lv * 100 / Math.max(sc, 1);
    }

    static int mode(Intent bat) {
        if (bat == null || bat.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0) return DRAIN;
        int st = bat.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        return st == BatteryManager.BATTERY_STATUS_FULL ? FULL : CHARGING;
    }

    /** 글로 쓸 때(기기 설정). 값이 없으면 "". */
    static String label(Intent bat) {
        int pct = pct(bat);
        if (pct < 0) return "";
        int m = mode(bat);
        return (m == FULL ? "충전 완료 " : m == CHARGING ? "충전 중 " : "배터리 ") + pct + "%";
    }
}

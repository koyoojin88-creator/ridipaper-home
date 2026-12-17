// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

/**
 * 머리줄 상태 아이콘: 배터리(충전 중이면 번개), Wi-Fi(세기·꺼짐), 블루투스(켬·연결).
 * 기기 글꼴에 ⚡ 같은 기호가 없을 수 있어 글자 대신 선으로 그린다. 흑백 e-ink 라 꺼진 부분은 옅은 회색으로 둔다.
 * h 는 아이콘 높이(px).
 */
final class StatusIcons {
    static final int GRAY = 0xFFB4B4B4;
    static final int WIFI_OFF = 0, WIFI_SEARCHING = 1, WIFI_CONNECTED = 2;
    static final int BT_OFF = 0, BT_ON = 1, BT_CONNECTED = 2;

    private static Paint stroke(int color, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    // ── 배터리: 몸통 + 오른쪽 꼭지, 안은 남은 만큼 채움. 충전기가 꽂혀 있으면 가운데 흰 번개(검은 테두리). ──

    static float batteryWidth(float h) { return h * 1.95f; }

    static void drawBattery(Canvas cv, float x, float y, float h, int pct, int mode) {
        float s = Math.max(2f, h * 0.09f);
        float bw = h * 1.75f;
        RectF body = new RectF(x + s / 2, y + h * 0.12f, x + bw, y + h * 0.88f);
        cv.drawRoundRect(body, h * 0.14f, h * 0.14f, stroke(Color.BLACK, s));
        cv.drawRect(x + bw + s * 0.4f, y + h * 0.36f, x + h * 1.95f, y + h * 0.64f, fill(Color.BLACK));
        if (pct >= 0) {
            float in = s * 1.9f;
            float left = body.left + in, right = body.right - in;
            float w = (right - left) * Math.max(0, Math.min(100, pct)) / 100f;
            if (w > 0) cv.drawRect(left, body.top + in, left + Math.max(w, s), body.bottom - in, fill(Color.BLACK));
        }
        if (mode != Battery.DRAIN) {
            float bh = h * 0.78f, bwid = bh * 0.62f;
            float cx = body.centerX(), cy = body.centerY();
            float ox = cx - bwid / 2, oy = cy - bh / 2;
            float[] u = { 0.64f, 0f, 0.04f, 0.58f, 0.44f, 0.58f, 0.34f, 1f, 0.96f, 0.40f, 0.56f, 0.40f };
            Path bolt = new Path();
            for (int i = 0; i < u.length; i += 2) {
                float px = ox + u[i] * bwid, py = oy + u[i + 1] * bh;
                if (i == 0) bolt.moveTo(px, py); else bolt.lineTo(px, py);
            }
            bolt.close();
            cv.drawPath(bolt, stroke(Color.BLACK, s * 1.6f));   // 빈 칸 위에서는 검은 테두리, 채운 칸 위에서는 흰 속이 보인다
            cv.drawPath(bolt, fill(Color.WHITE));
        }
    }

    // ── Wi-Fi: 아래 꼭짓점에서 퍼지는 부채꼴 세 줄과 점. 붙으면 세기만큼 검게, 찾는 중이면 모두 회색, 꺼지면 회색 위에 빗금. ──

    static float wifiWidth(float h) { return h * 1.3f; }

    static void drawWifi(Canvas cv, float x, float y, float h, int state, int level) {
        float cx = x + wifiWidth(h) / 2, by = y + h * 0.93f;
        float sw = Math.max(2f, h * 0.13f);
        int dark = state == WIFI_CONNECTED ? Math.max(1, Math.min(3, level)) : 0;
        float[] rs = { 0.32f, 0.58f, 0.84f };
        for (int i = 0; i < 3; i++) {
            float r = h * rs[i];
            RectF o = new RectF(cx - r, by - r, cx + r, by + r);
            cv.drawArc(o, -135, 90, false, stroke(i < dark ? Color.BLACK : GRAY, sw));
        }
        cv.drawCircle(cx, by - h * 0.02f, h * 0.09f, fill(state == WIFI_CONNECTED ? Color.BLACK : GRAY));
        if (state == WIFI_OFF) {
            float a = x + h * 0.12f, b = y + h * 0.08f, c = x + wifiWidth(h) - h * 0.12f, d = y + h * 0.95f;
            cv.drawLine(a, b, c, d, stroke(Color.WHITE, sw * 2.4f));
            cv.drawLine(a, b, c, d, stroke(Color.BLACK, sw));
        }
    }

    // ── 블루투스: 룬 글자. 켜져 있으면 검은 선, 기기가 붙으면 검은 네모 안에 흰 선. 꺼져 있으면 그리지 않는다. ──

    static float btWidth(float h) { return h * 0.9f; }

    static void drawBluetooth(Canvas cv, float x, float y, float h, int state) {
        if (state == BT_OFF) return;
        float w = btWidth(h);
        int line = Color.BLACK;
        if (state == BT_CONNECTED) {
            cv.drawRoundRect(new RectF(x, y, x + w, y + h), h * 0.18f, h * 0.18f, fill(Color.BLACK));
            line = Color.WHITE;
        }
        float m = x + w / 2, l = m - h * 0.2f, r = m + h * 0.2f;
        float t = y + h * 0.12f, b = y + h * 0.88f, u = y + h * 0.31f, d = y + h * 0.69f;
        Path p = new Path();
        p.moveTo(l, u); p.lineTo(r, d); p.lineTo(m, b); p.lineTo(m, t); p.lineTo(r, u); p.lineTo(l, d);
        cv.drawPath(p, stroke(line, Math.max(2f, h * 0.1f)));
    }

    // ── 상태 읽기 ──

    static int wifiState(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI);
        if (ni != null && ni.isConnected()) return WIFI_CONNECTED;
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        int s = wm == null ? WifiManager.WIFI_STATE_UNKNOWN : wm.getWifiState();
        return s == WifiManager.WIFI_STATE_ENABLED || s == WifiManager.WIFI_STATE_ENABLING ? WIFI_SEARCHING : WIFI_OFF;
    }

    /** 0~3. 붙어 있지 않으면 0. */
    static int wifiLevel(Context c) {
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
        return wi == null ? 0 : WifiManager.calculateSignalLevel(wi.getRssi(), 4);
    }

    static int btState() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a == null || !a.isEnabled()) return BT_OFF;
            // 4 = BluetoothProfile.INPUT_DEVICE(키보드, 4.4 에서는 숨은 상수)
            int[] profiles = { BluetoothProfile.HEADSET, BluetoothProfile.A2DP, 4 };
            for (int pr : profiles) {
                if (a.getProfileConnectionState(pr) == BluetoothProfile.STATE_CONNECTED) return BT_CONNECTED;
            }
            return BT_ON;
        } catch (RuntimeException e) {   // 권한·서비스가 없을 때
            return BT_OFF;
        }
    }

    /** 홈 머리줄용: 아이콘 하나를 담은 비트맵. 블루투스가 꺼져 있으면 null. */
    static Bitmap battery(int pct, int mode, int h) {
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(batteryWidth(h)) + 2, h, Bitmap.Config.ARGB_8888);
        drawBattery(new Canvas(b), 1, 0, h, pct, mode);
        return b;
    }

    static Bitmap wifi(int state, int level, int h) {
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(wifiWidth(h)), h, Bitmap.Config.ARGB_8888);
        drawWifi(new Canvas(b), 0, 0, h, state, level);
        return b;
    }

    static Bitmap bluetooth(int state, int h) {
        if (state == BT_OFF) return null;
        Bitmap b = Bitmap.createBitmap((int) Math.ceil(btWidth(h)), h, Bitmap.Config.ARGB_8888);
        drawBluetooth(new Canvas(b), 0, 0, h, state);
        return b;
    }
}

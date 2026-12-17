// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.StatFs;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 기기 설정. 리디 앱에 들어가지 않고 조명·와이파이·화면을 바꾼다.
 * 넘김 버튼으로 줄을 고르고, 퀵버튼·아래 버튼 길게·줄을 누르면 다음 값으로 바꾼다. 값이 있는 줄은 오른쪽 [-] [+] 를 눌러도 된다.
 * 위 버튼 길게: 화면 전체 새로 고침. 뒤로: 홈.
 *
 * 값은 시스템 설정(Settings.System)에 그대로 쓴다. 리디 설정 화면이 쓰는 칸과 같아서 리디 앱에서도 같은 값으로 보인다.
 * 기기에서 잰 것: screen_brightness 0~255 를 바꾸면 조명(mxc_msp430_fl)이 0~100 으로 바로 따라온다.
 * front_light_switch 는 바꿔도 조명이 그대로라서, 조명 끄기는 밝기를 0 으로 두고 앞 밝기를 기억하는 식으로 한다.
 */
public class SettingsActivity extends Activity {
    static final String TAG = HomeActivity.TAG;
    static final String PREFS = "settings";

    /** 한 줄. 값을 읽어 글로 보여 주고, step(+1/-1)으로 바꾼다. 값이 없는 줄(누르면 무엇을 여는 줄)은 step 만 쓴다. */
    abstract class Row {
        final String label;
        Row(String label) { this.label = label; }
        abstract String value();
        abstract void step(int d);
        boolean hasPlusMinus() { return true; }
    }

    final List<Row> rows = new ArrayList<Row>();
    final List<TextView> valueViews = new ArrayList<TextView>();
    final List<LinearLayout> rowViews = new ArrayList<LinearLayout>();
    int selected = 0;
    TextView header, info;
    String battery = "";
    final Handler handler = new Handler();

    final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                battery = Battery.label(i);
            }
            refreshValues();
        }
    };

    // ── 값 읽고 쓰기 ──

    ContentResolver cr() { return getContentResolver(); }

    int sys(String key, int def) {
        try { return Settings.System.getInt(cr(), key, def); } catch (Exception e) { return def; }
    }

    boolean putSys(String key, int v) {
        try { return Settings.System.putInt(cr(), key, v); }
        catch (Exception e) { Log.w(TAG, "settings put " + key, e); return false; }
    }

    /**
     * 다음(+)은 지금 값보다 큰 첫 칸, 앞(−)은 지금 값보다 작은 마지막 칸. 끝에 닿으면 끝 칸에 머문다.
     * 지금 값이 칸 사이에 있어도(리디 앱이 210 으로 둔 밝기 등) + 는 늘 올리고 − 는 늘 내린다.
     */
    static int next(int[] steps, int now, int d) {
        if (d > 0) { for (int s : steps) if (s > now) return s; return steps[steps.length - 1]; }
        for (int i = steps.length - 1; i >= 0; i--) if (steps[i] < now) return steps[i];
        return steps[0];
    }

    static final int[] BRIGHT = {0, 13, 26, 38, 51, 64, 77, 90, 102, 115, 128, 140, 153, 166, 179, 191, 204, 217, 230, 242, 255};
    static final int[] OFF_MIN = {1, 2, 3, 5, 10, 15, 30, 60};
    static final int[] REFRESH = {1, 2, 3, 4, 5, 6, 8, 10, 15, 20};

    int pct(int b) { return Math.round(b * 100f / 255f); }

    void buildRows() {
        rows.clear();
        rows.add(new Row("글꼴") {
            String value() { return Look.fontName(Look.prefs(SettingsActivity.this).getString(Look.FONT, "")); }
            void step(int d) {
                List<java.io.File> fs = Look.fonts();
                List<String> opts = new ArrayList<String>();
                opts.add("");
                for (java.io.File f : fs) opts.add(f.getPath());
                int at = Math.max(0, opts.indexOf(Look.prefs(SettingsActivity.this).getString(Look.FONT, "")));
                String nx = opts.get((at + d + opts.size()) % opts.size());
                Look.prefs(SettingsActivity.this).edit().putString(Look.FONT, nx).commit();
                rebuild();
            }
        });
        rows.add(new Row("글자 크기") {
            String value() { return Look.scaleName(SettingsActivity.this); }
            void step(int d) {
                float now = Look.scale(SettingsActivity.this);
                int at = 1;
                for (int i = 0; i < Look.SCALES.length; i++) if (Math.abs(Look.SCALES[i] - now) < 0.01f) at = i;
                int nx = Math.max(0, Math.min(Look.SCALES.length - 1, at + d));
                Look.prefs(SettingsActivity.this).edit().putFloat(Look.SCALE, Look.SCALES[nx]).commit();
                rebuild();
            }
        });
        rows.add(new Row("조명") {
            String value() { return sys("screen_brightness", 0) > 0 ? "켜짐" : "꺼짐"; }
            void step(int d) {
                int b = sys("screen_brightness", 0);
                if (b > 0) {
                    getSharedPreferences(PREFS, 0).edit().putInt("last_brightness", b).commit();
                    putSys("screen_brightness", 0);
                } else {
                    putSys("screen_brightness", getSharedPreferences(PREFS, 0).getInt("last_brightness", 128));
                }
            }
            boolean hasPlusMinus() { return false; }
        });
        rows.add(new Row("조명 밝기") {
            String value() { int b = sys("screen_brightness", 0); return b == 0 ? "꺼짐" : pct(b) + "%"; }
            void step(int d) {
                if (putSys("screen_brightness_mode", 0)) { /* 자동 밝기는 쓰지 않는다 */ }
                putSys("screen_brightness", next(BRIGHT, sys("screen_brightness", 128), d));
            }
        });
        rows.add(new Row("전체 새로 고침") {
            String value() { int n = sys("screen_refresh_frequency", 6); return n + "쪽마다"; }
            void step(int d) { putSys("screen_refresh_frequency", next(REFRESH, sys("screen_refresh_frequency", 6), d)); }
        });
        rows.add(new Row("화면 꺼짐") {
            String value() { return (sys(Settings.System.SCREEN_OFF_TIMEOUT, 180000) / 60000) + "분 뒤"; }
            void step(int d) {
                int m = next(OFF_MIN, sys(Settings.System.SCREEN_OFF_TIMEOUT, 180000) / 60000, d);
                putSys(Settings.System.SCREEN_OFF_TIMEOUT, m * 60000);
            }
        });
        rows.add(new Row("덮개 열면 켜기") {
            String value() { return sys("hall_sensor_switch", 1) == 1 ? "켜짐" : "꺼짐"; }
            void step(int d) { putSys("hall_sensor_switch", sys("hall_sensor_switch", 1) == 1 ? 0 : 1); }
            boolean hasPlusMinus() { return false; }
        });
        rows.add(new Row("Wi-Fi") {
            String value() {
                WifiManager w = (WifiManager) getSystemService(WIFI_SERVICE);
                if (w == null) return "?";
                if (!w.isWifiEnabled()) return "꺼짐";
                WifiInfo i = w.getConnectionInfo();
                String ssid = i == null ? null : i.getSSID();
                return ssid == null || ssid.length() == 0 || ssid.contains("unknown") ? "켜짐(연결 안 됨)" : ssid.replace("\"", "");
            }
            void step(int d) {
                WifiManager w = (WifiManager) getSystemService(WIFI_SERVICE);
                if (w != null) w.setWifiEnabled(!w.isWifiEnabled());
                handler.postDelayed(new Runnable() { public void run() { refreshValues(); } }, 2500);
            }
            boolean hasPlusMinus() { return false; }
        });
        rows.add(new Row("Wi-Fi 네트워크 고르기") {
            String value() { return "›"; }
            void step(int d) { launch(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
            boolean hasPlusMinus() { return false; }
        });
        rows.add(new Row("안드로이드 설정 열기") {
            String value() { return "›"; }
            void step(int d) { launch(new Intent(Settings.ACTION_SETTINGS)); }
            boolean hasPlusMinus() { return false; }
        });
    }

    /** 글꼴·글자 크기가 바뀌면 화면을 새로 짠다. 고른 줄은 그대로 둔다. */
    void rebuild() {
        int keep = selected;
        rowViews.clear();
        valueViews.clear();
        buildRows();
        setContentView(buildView());
        selected = keep;
        refreshValues();
        HomeActivity.fullRefresh(getWindow().getDecorView());
    }

    void launch(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); overridePendingTransition(0, 0); }
        catch (Exception e) { Log.w(TAG, "open settings failed", e); }
    }

    // ── 화면 ──

    TextView text(float sp, boolean bold) {
        TextView t = new TextView(this);
        Look.style(t, sp, bold);   // 고른 글꼴과 글자 크기
        return t;
    }

    View rule(int h) {
        View v = new View(this);
        v.setBackgroundColor(Color.BLACK);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    TextView button(String s, final int idx, final int d) {
        TextView b = text(26, true);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        b.setLayoutParams(new LinearLayout.LayoutParams(96, ViewGroup.LayoutParams.MATCH_PARENT));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { selected = idx; act(d); }
        });
        return b;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildRows();
        setContentView(buildView());
    }

    View buildView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(32, 24, 32, 24);
        header = text(22, true);
        header.setText("기기 설정");
        header.setPadding(0, 0, 0, 16);
        root.addView(header);
        root.addView(rule(2));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        for (int i = 0; i < rows.size(); i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(20, 0, 8, 0);
            TextView name = text(22, false);
            name.setText(rows.get(i).label);
            r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView val = text(22, true);
            val.setGravity(Gravity.RIGHT);
            r.addView(val, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (rows.get(i).hasPlusMinus()) {
                r.addView(button("−", idx, -1));
                r.addView(button("+", idx, +1));
            } else {
                View pad = new View(this);
                r.addView(pad, new LinearLayout.LayoutParams(24, 1));
            }
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { selected = idx; act(+1); }
            });
            list.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            rowViews.add(r);
            valueViews.add(val);
        }
        root.addView(rule(2));
        info = text(15, false);
        info.setPadding(0, 12, 0, 0);
        root.addView(info);
        return root;
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        registerReceiver(changes, f);
        refreshValues();
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(changes); } catch (IllegalArgumentException ignored) { }
    }

    void act(int d) {
        try { rows.get(selected).step(d); } catch (Exception e) { Log.w(TAG, "setting step", e); }
        refreshValues();
    }

    void refreshValues() {
        for (int i = 0; i < rows.size(); i++) {
            String v;
            try { v = rows.get(i).value(); } catch (Exception e) { v = "?"; }
            valueViews.get(i).setText(v);
            boolean on = i == selected;
            rowViews.get(i).setBackgroundColor(on ? Color.BLACK : Color.WHITE);
            for (int k = 0; k < rowViews.get(i).getChildCount(); k++) {
                View c = rowViews.get(i).getChildAt(k);
                if (c instanceof TextView) ((TextView) c).setTextColor(on ? Color.WHITE : Color.BLACK);
            }
        }
        info.setText(deviceInfo() + "\n넘김 버튼: 고르기 · 퀵버튼/줄 누르기: 바꾸기 · 위 버튼 길게: 새로 고침 · 뒤로: 홈");
    }

    String ipText() {
        WifiManager w = (WifiManager) getSystemService(WIFI_SERVICE);
        WifiInfo i = w == null ? null : w.getConnectionInfo();
        int ip = i == null ? 0 : i.getIpAddress();
        return ip == 0 ? "" : String.format(Locale.US, "%d.%d.%d.%d", ip & 255, (ip >> 8) & 255, (ip >> 16) & 255, (ip >> 24) & 255);
    }

    String deviceInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append(battery);
        try {
            StatFs s = new StatFs(Environment.getExternalStorageDirectory().getPath());
            long free = (long) s.getAvailableBlocks() * s.getBlockSize();
            sb.append(sb.length() > 0 ? " · " : "").append(String.format(Locale.US, "남은 저장 공간 %.1fGB", free / 1e9));
        } catch (Exception ignored) { }
        String ip = ipText();
        if (ip.length() > 0) sb.append(" · 주소 ").append(ip);
        return sb.toString();
    }

    void move(int d) {
        selected = (selected + d + rows.size()) % rows.size();
        refreshValues();
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent e) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) e.startTracking();
                return true;
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override public boolean onKeyLongPress(int keyCode, KeyEvent e) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN: act(+1); return true;
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP:
                HomeActivity.fullRefresh(getWindow().getDecorView()); return true;
        }
        return super.onKeyLongPress(keyCode, e);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent e) {
        boolean shortPress = !e.isCanceled() && (e.getFlags() & KeyEvent.FLAG_LONG_PRESS) == 0;
        if (!shortPress) return super.onKeyUp(keyCode, e);
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP: move(-1); return true;
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN: move(1); return true;
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: act(+1); return true;
        }
        return super.onKeyUp(keyCode, e);
    }
}

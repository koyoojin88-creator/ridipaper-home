// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/**
 * 리디페이퍼(Netronix i.MX6SL, 안드로이드 4.4.2)용 홈 화면. 3×4 아이콘 격자이고, 칸을 길게 누르면 폴더로 묶는다.
 * 흰 바탕 검은 글씨, 애니메이션 없음. 칸을 누르거나, 넘김 버튼으로 고르고 퀵버튼으로 연다. 고른 칸은 굵은 테두리로 표시한다.
 * 글꼴·글자 크기는 기기 설정에서 고른다(Look). e-ink 갱신 API 는 기기 프레임워크에만 있어서 리플렉션으로 찾는다(View.EINK_*).
 */
public class HomeActivity extends Activity {
    static final String TAG = "RPHome";
    static final int COLS = 3, ROWS = 4, PER_PAGE = COLS * ROWS;

    static class Entry {
        final String label;
        final ComponentName component;
        Drawable icon;    // 앱 아이콘. 없으면 badge 를 그린다.
        String badgeSmall, badgeBig;
        String art, count;   // 그림 아이콘 이름(assets/icons)과 그 위에 얹을 숫자. 그림을 못 읽으면 badge 로 대신한다.
        String key;          // 폴더 배치에 쓰는 고정 열쇠(컴포넌트 이름)
        List<Entry> kids;    // 폴더 칸이면 안에 든 칸들(이때 component 는 null)
        Entry(String label, ComponentName component) { this.label = label; this.component = component; }
    }

    static volatile boolean resumed = false;
    final List<Entry> entries = new ArrayList<Entry>();
    final List<View> tiles = new ArrayList<View>();
    int selected = 0;
    String openFolder;          // 열려 있는 폴더 이름. null 이면 맨 위
    int selectedOutside;        // 폴더를 열기 전 고른 자리(닫을 때 돌아간다)
    TextView clock, status, pageText, hint;
    LinearLayout grid;
    final Handler handler = new Handler();
    int batteryPct = -1, batteryMode = Battery.DRAIN;
    String statusKey = "";   // 머리줄 아이콘이 그대로면 다시 그리지 않는다(Wi-Fi 세기 알림이 잦다)
    String einkInfo = "";

    final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            batteryPct = Battery.pct(i);
            batteryMode = Battery.mode(i);
            updateHeader();
        }
    };

    // Wi-Fi 켬·끔·세기, 블루투스 켬·끔·연결이 바뀌면 머리줄 아이콘을 다시 그린다.
    final BroadcastReceiver radios = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateHeader(); }
    };

    // 퀵버튼(PROG_RED)은 시스템 정책(android.policy)이 가로채 리디용 브로드캐스트로 바꿔 보낸다. 앱에는 키로 오지 않는다.
    static final String QUICK_SHORT = "com.ridi.paper.ACTION.RUN_QUICK_ACTION";
    static final String QUICK_LONG = "com.ridi.paper.ACTION.SHOW_QUICK_LAUNCHER";

    final BroadcastReceiver quick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Log.i(TAG, "quick broadcast " + i.getAction() + " extras=" + i.getExtras());
            if (QUICK_SHORT.equals(i.getAction())) open();
            else if (QUICK_LONG.equals(i.getAction())) fullRefresh();
        }
    };

    // 홈이 떠 있는 동안 앱을 깔거나 지우면 칸을 다시 읽는다.
    final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { reload(); }
    };

    final Runnable tick = new Runnable() {
        @Override public void run() {
            updateHeader();
            handler.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };

    LinearLayout root;
    String builtWith = "";   // 글꼴·크기가 바뀌면 화면을 새로 짠다

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        einkInfo = probeEink();
        Log.i(TAG, "eink: " + einkInfo);
    }

    void build() {
        builtWith = Look.prefs(this).getString(Look.FONT, "") + "|" + Look.scale(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(28, 18, 28, 14);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        clock = new TextView(this);
        Look.style(clock, 26, true);
        clock.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeFolder(); } });   // 폴더 안에서 "‹ 이름"을 누르면 닫는다
        top.addView(clock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        status = new TextView(this);
        Look.style(status, 16, false);
        status.setGravity(Gravity.RIGHT);
        statusKey = "";
        top.addView(status);
        root.addView(top);
        root.addView(rule(3));

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(0, 10, 0, 10);
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(rule(2));
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER);
        TextView prev = arrow("‹", -1), next = arrow("›", +1);
        pageText = new TextView(this);
        Look.style(pageText, 18, false);
        pageText.setGravity(Gravity.CENTER);
        foot.addView(prev, new LinearLayout.LayoutParams(140, ViewGroup.LayoutParams.WRAP_CONTENT));
        foot.addView(pageText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        foot.addView(next, new LinearLayout.LayoutParams(140, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(foot);
        hint = new TextView(this);
        Look.style(hint, 13, false);
        hint.setGravity(Gravity.CENTER);
        hint.setText("칸 누르기 · 길게 누르면 폴더 · 넘김 버튼으로 고르고 퀵버튼으로 열기 · 위 버튼 길게: 새로 고침");
        root.addView(hint);
        setContentView(root);
    }

    TextView arrow(String s, final int d) {
        TextView t = new TextView(this);
        Look.style(t, 34, true);
        t.setText(s);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { turnPage(d); }
        });
        return t;
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        String want = Look.prefs(this).getString(Look.FONT, "") + "|" + Look.scale(this);
        if (root == null || !want.equals(builtWith)) build();
        loadEntries();
        render();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        IntentFilter rf = new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION);
        rf.addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION);
        rf.addAction(android.net.wifi.WifiManager.RSSI_CHANGED_ACTION);
        rf.addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED);
        rf.addAction(android.bluetooth.BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
        rf.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED);
        rf.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED);
        registerReceiver(radios, rf);
        IntentFilter qf = new IntentFilter(QUICK_SHORT);
        qf.addAction(QUICK_LONG);
        qf.setPriority(1000);
        registerReceiver(quick, qf);
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
        handler.post(tick);
        handler.postDelayed(new Runnable() { public void run() { fullRefresh(); } }, 150);
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(tick);
        try { unregisterReceiver(battery); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(radios); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(quick); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(packages); } catch (IllegalArgumentException ignored) { }
    }

    View rule(int h) {
        View v = new View(this);
        v.setBackgroundColor(Color.BLACK);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    /** 지금 홈에 보이는 폴더(안이 빈 폴더는 옮기기 메뉴에 내지 않는다). */
    final List<String> shownFolders = new ArrayList<String>();

    void loadEntries() {
        entries.clear();
        List<Entry> items = new ArrayList<Entry>();
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
        List<Entry> others = new ArrayList<Entry>();
        Entry ridi = null;
        for (ResolveInfo ri : ris) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
            if (pkg.equals("com.android.settings")) continue;   // 기기 설정 칸 안에서 연다
            Entry e = new Entry(pkg.equals("com.ridi.paper") ? "리디 서재" : String.valueOf(ri.loadLabel(pm)), cn);
            e.key = cn.flattenToShortString();
            e.icon = ri.loadIcon(pm);
            if (pkg.equals("com.ridi.paper")) ridi = e; else others.add(e);
        }
        Collections.sort(others, new Comparator<Entry>() {
            public int compare(Entry a, Entry b) { return a.label.compareTo(b.label); }
        });
        // 앞줄: 리디 서재, 메모, 손글씨, 기기 설정. 그 뒤로 나머지 앱 이름순.
        if (ridi != null) items.add(ridi);
        Entry memo = new Entry("메모", new ComponentName(this, MemoActivity.class));
        memo.badgeSmall = "메모";
        memo.badgeBig = "글";
        memo.art = "memo";
        memo.key = memo.component.flattenToShortString();
        items.add(memo);
        Entry draw = new Entry("손글씨", new ComponentName(this, DrawActivity.class));
        draw.badgeSmall = "손글씨";
        draw.badgeBig = "펜";
        draw.art = "draw";
        draw.key = draw.component.flattenToShortString();
        items.add(draw);
        Entry set = new Entry("기기 설정", new ComponentName(this, SettingsActivity.class));
        set.art = "settings";   // 안드로이드 설정 앱의 로봇 아이콘 대신 톱니
        set.badgeSmall = "기기";
        set.badgeBig = "설정";
        set.key = set.component.flattenToShortString();
        items.add(set);
        // 폴더: 처음 한 번은 리디·KOReader 를 뺀 나머지 앱을 "앱" 폴더에 모은다. 그 뒤로는 길게 눌러 옮긴다.
        // 그 뒤에 새로 깐 앱도 "앱" 폴더로 가고, 지운 앱은 폴더에서 빠진다(Folders.sync).
        Folders fo = Folders.load(this);
        // apps: 칸 열쇠 전부. skip: 새로 보여도 "앱" 폴더에 넣지 않을 것(리디·KOReader·런처 자기 칸).
        List<String> apps = new ArrayList<String>(), skip = new ArrayList<String>();
        for (Entry o : items) { apps.add(o.key); skip.add(o.key); }
        for (Entry o : others) {
            apps.add(o.key);
            if (o.component.getPackageName().equals("org.koreader.launcher")) skip.add(o.key);
        }
        if (fo.fresh) {
            for (Entry o : others) if (!skip.contains(o.key)) fo.put(o.key, "앱");
            fo.inbox = "앱";
            fo.seen.addAll(apps);
            fo.save(this);
        } else if (fo.sync(apps, skip)) fo.save(this);
        Map<String, Entry> boxes = new LinkedHashMap<String, Entry>();
        for (String name : fo.order) {
            Entry f = new Entry(name, (ComponentName) null);
            f.kids = new ArrayList<Entry>();
            f.key = "folder:" + name;
            f.art = "folder";
            f.badgeSmall = "폴더";
            f.badgeBig = name.length() > 2 ? name.substring(0, 2) : name;
            boxes.put(name, f);
        }
        List<Entry> top = new ArrayList<Entry>(), rest = new ArrayList<Entry>();
        for (Entry e : items) { Entry f = boxes.get(fo.map.get(e.key)); if (f != null) f.kids.add(e); else top.add(e); }
        for (Entry e : others) { Entry f = boxes.get(fo.map.get(e.key)); if (f != null) f.kids.add(e); else rest.add(e); }
        shownFolders.clear();
        for (Entry f : boxes.values()) if (!f.kids.isEmpty()) { f.count = String.valueOf(f.kids.size()); top.add(f); shownFolders.add(f.label); }   // 기기 설정 뒤, 나머지 앱 앞
        top.addAll(rest);
        Entry inside = openFolder == null ? null : boxes.get(openFolder);
        if (openFolder != null && (inside == null || inside.kids.isEmpty())) { openFolder = null; inside = null; selected = selectedOutside; }
        entries.addAll(inside != null ? inside.kids : top);
        if (selected >= entries.size()) selected = Math.max(0, entries.size() - 1);
    }

    void render() {
        grid.removeAllViews();
        tiles.clear();
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        int page = selected / PER_PAGE;
        int start = page * PER_PAGE;
        int icon = Math.round(118 * Math.min(Look.scale(this), 1.2f));
        for (int r = 0; r < ROWS; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < COLS; c++) {
                int i = start + r * COLS + c;
                View cell = i < entries.size() ? tile(i, icon) : new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(8, 8, 8, 8);
                row.addView(cell, lp);
            }
            grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        pageText.setText((page + 1) + " / " + pages);
        updateHeader();
    }

    View tile(final int i, int iconSize) {
        Entry e = entries.get(i);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(10, 10, 10, 10);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(18);
        if (i == selected) bg.setStroke(6, Color.BLACK);
        t.setBackgroundDrawable(bg);
        ImageView iv = new ImageView(this);
        if (e.icon != null) {
            iv.setImageDrawable(e.icon);
            iv.setColorFilter(Look.gray());
        } else {
            android.graphics.Bitmap art = e.art == null ? null : Look.art(this, e.art, e.count, iconSize);
            iv.setImageBitmap(art != null ? art : Look.badge(this, e.badgeSmall == null ? "" : e.badgeSmall, e.badgeBig == null ? "?" : e.badgeBig, iconSize));
        }
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        t.addView(iv, new LinearLayout.LayoutParams(iconSize, iconSize));
        TextView label = new TextView(this);
        Look.style(label, 17, i == selected);
        label.setText(e.label);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setLineSpacing(4, 1.05f);   // 글꼴에 따라(리디바탕 등) 두 줄이 겹쳐 보였다
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(0, 8, 0, 0);
        t.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { selected = i; open(); }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) { menu(i); return true; }
        });
        tiles.add(t);
        return t;
    }

    /** 칸 하나의 고름 표시(굵은 테두리, 굵은 이름)를 켜거나 끈다. pos 는 이 쪽 안의 자리. */
    void mark(int pos, boolean on) {
        if (pos < 0 || pos >= tiles.size()) return;
        LinearLayout t = (LinearLayout) tiles.get(pos);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(18);
        if (on) bg.setStroke(6, Color.BLACK);
        t.setBackgroundDrawable(bg);
        TextView label = (TextView) t.getChildAt(1);
        Look.style(label, 17, on);
    }

    void updateHeader() {
        if (clock == null) return;
        clock.setText(openFolder != null ? "‹ " + openFolder
                : new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREA).format(new Date()));
        updateStatusIcons();
    }

    /** 오른쪽 위: [배터리] 77%  [Wi-Fi]  [블루투스]. 글자 대신 그린 아이콘이다(StatusIcons). */
    void updateStatusIcons() {
        int ws = StatusIcons.wifiState(this);
        int wl = ws == StatusIcons.WIFI_CONNECTED ? StatusIcons.wifiLevel(this) : 0;
        int bt = StatusIcons.btState();
        String key = batteryPct + "/" + batteryMode + "/" + ws + "/" + wl + "/" + bt + "/" + status.getTextSize();
        if (key.equals(statusKey)) return;
        statusKey = key;
        int h = Math.round(status.getTextSize() * 1.05f);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        icon(sb, StatusIcons.battery(batteryPct, batteryMode, h));
        if (batteryPct >= 0) sb.append(" ").append(String.valueOf(batteryPct)).append("%");
        sb.append("   ");
        icon(sb, StatusIcons.wifi(ws, wl, h));
        android.graphics.Bitmap b = StatusIcons.bluetooth(bt, h);
        if (b != null) { sb.append("   "); icon(sb, b); }
        status.setText(sb);
        status.setContentDescription((batteryMode == Battery.CHARGING ? "충전 중 " : batteryMode == Battery.FULL ? "충전 완료 " : "배터리 ")
                + batteryPct + "%, Wi-Fi " + (ws == StatusIcons.WIFI_CONNECTED ? "연결" : ws == StatusIcons.WIFI_SEARCHING ? "켜짐" : "꺼짐")
                + (bt == StatusIcons.BT_CONNECTED ? ", 블루투스 연결" : bt == StatusIcons.BT_ON ? ", 블루투스 켜짐" : ""));
    }

    void icon(android.text.SpannableStringBuilder sb, android.graphics.Bitmap b) {
        int s = sb.length();
        sb.append("\uFFFC");
        sb.setSpan(new android.text.style.ImageSpan(this, b, android.text.style.ImageSpan.ALIGN_BASELINE), s, s + 1,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    void turnPage(int d) {
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        int page = (selected / PER_PAGE + d + pages) % pages;
        selected = Math.min(entries.size() - 1, page * PER_PAGE);
        render();
        fullRefresh();
    }

    void open() {
        if (entries.isEmpty()) return;
        Entry en = entries.get(selected);
        if (en.kids != null) { openFolder(en.label); return; }
        if (en.component.getPackageName().equals(getPackageName())) {
            // 이 런처 안의 화면(기기 설정). NEW_TASK|RESET_TASK 로 열면 홈의 clearTaskOnLaunch 때문에 곧바로 지워진다.
            startActivity(new Intent().setComponent(en.component));
            overridePendingTransition(0, 0);
            return;
        }
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(en.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try { startActivity(i); overridePendingTransition(0, 0); }
        catch (Exception e) { Log.w(TAG, "open failed", e); }
    }

    void openFolder(String name) {
        selectedOutside = selected;
        openFolder = name;
        selected = 0;
        reload();
    }

    void closeFolder() {
        if (openFolder == null) return;
        openFolder = null;
        selected = selectedOutside;
        reload();
    }

    @Override protected void onNewIntent(Intent i) {   // 홈으로 돌아오면(퀵버튼) 폴더를 닫는다
        super.onNewIntent(i);
        if (openFolder != null) { openFolder = null; selected = selectedOutside; }
    }

    /** 칸을 길게 누르면: 폴더로 넣기·옮기기·빼기, 폴더 칸이면 이름 바꾸기·풀기. */
    void menu(final int i) {
        if (i >= entries.size()) return;
        final Entry e = entries.get(i);
        final Folders fo = Folders.load(this);
        final List<String> labels = new ArrayList<String>();
        final List<Runnable> acts = new ArrayList<Runnable>();
        if (e.kids != null) {
            labels.add("이름 바꾸기");
            acts.add(new Runnable() { public void run() { askName("폴더 이름", e.label, new Named() { public void got(String n) {
                fo.rename(e.label, n); fo.save(HomeActivity.this); reload(); } }); } });
            labels.add("폴더 풀기(안의 것을 밖으로)");
            acts.add(new Runnable() { public void run() { fo.dissolve(e.label); fo.save(HomeActivity.this); reload(); } });
        } else {
            if (openFolder != null) {
                labels.add("폴더에서 빼기");
                acts.add(new Runnable() { public void run() { fo.take(e.key); fo.save(HomeActivity.this); reload(); } });
            }
            for (final String name : fo.order) {
                if (name.equals(openFolder) || !shownFolders.contains(name)) continue;
                labels.add("'" + name + "' 폴더로 옮기기");
                acts.add(new Runnable() { public void run() { fo.put(e.key, name); fo.dropEmpty(); fo.save(HomeActivity.this); reload(); } });
            }
            labels.add("새 폴더 만들어 넣기");
            acts.add(new Runnable() { public void run() { askName("새 폴더 이름", "", new Named() { public void got(String n) {
                fo.put(e.key, n); fo.dropEmpty(); fo.save(HomeActivity.this); reload(); } }); } });
        }
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_HOLO_LIGHT)
                .setTitle(e.label)
                .setItems(labels.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) { acts.get(which).run(); }
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    interface Named { void got(String name); }

    void askName(String title, String now, final Named done) {
        final android.widget.EditText in = new android.widget.EditText(this);
        Look.style(in, 20, false);
        in.setText(now);
        in.setSingleLine(true);
        in.setSelection(in.getText().length());
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_HOLO_LIGHT)
                .setTitle(title)
                .setView(in)
                .setPositiveButton("확인", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String n = in.getText().toString().trim();
                        if (n.length() > 0) done.got(n.length() > 20 ? n.substring(0, 20) : n);
                    }
                })
                .setNegativeButton("취소", null)
                .show();
    }

    void reload() {
        loadEntries();
        render();
        fullRefresh();
    }

    void move(int d) {
        if (entries.isEmpty()) return;
        int old = selected, oldPage = selected / PER_PAGE;
        selected = (selected + d + entries.size()) % entries.size();
        if (selected / PER_PAGE != oldPage) { render(); fullRefresh(); return; }
        // 같은 쪽이면 두 칸의 테두리와 글자 굵기만 바꾼다.
        mark(old % PER_PAGE, false);
        mark(selected % PER_PAGE, true);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent e) {
        Log.i(TAG, "key down " + keyCode + " repeat=" + e.getRepeatCount());
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN:
                // 짧게 누르면 손을 뗄 때 움직이고, 길게 누르면 onKeyLongPress 가 따로 처리한다.
                if (e.getRepeatCount() == 0) e.startTracking();
                return true;
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) e.startTracking();
                return true;
            case KeyEvent.KEYCODE_BACK: if (e.getRepeatCount() == 0) e.startTracking(); return true;
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override public boolean onKeyLongPress(int keyCode, KeyEvent e) {
        Log.i(TAG, "key long " + keyCode);
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN: open(); return true;
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_DPAD_CENTER: fullRefresh(); return true;
        }
        return super.onKeyLongPress(keyCode, e);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent e) {
        boolean shortPress = !e.isCanceled() && (e.getFlags() & KeyEvent.FLAG_LONG_PRESS) == 0;
        if (!shortPress) return super.onKeyUp(keyCode, e);
        switch (keyCode) {
            case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_DPAD_UP: move(-1); return true;
            case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_DPAD_DOWN: move(1); return true;
            case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: open(); return true;
            case KeyEvent.KEYCODE_BACK: closeFolder(); return true;   // 폴더 안이면 닫는다
        }
        return super.onKeyUp(keyCode, e);
    }

    /** 기기 프레임워크의 e-ink 상수·메서드를 찾아 문자열로 남긴다. 다음 판에서 갱신 방식을 고를 근거다. */
    String probeEink() {
        StringBuilder sb = new StringBuilder();
        try {
            for (Field f : View.class.getFields()) {
                if (f.getName().startsWith("EINK_")) sb.append(f.getName()).append('=').append(f.getInt(null)).append(' ');
            }
            for (Method m : View.class.getMethods()) {
                if (m.getName().toLowerCase(Locale.US).contains("eink")) sb.append(m.toGenericString()).append(" | ");
            }
            Field a = Intent.class.getField("ACTION_EINK_REFRESH");
            sb.append("ACTION_EINK_REFRESH=").append(a.get(null));
        } catch (Throwable t) { sb.append("probe error ").append(t); }
        return sb.toString();
    }

    /** 화면 전체를 GC16 으로 한 번 깨끗이 다시 그린다. API 를 못 찾으면 그냥 다시 그리기만 한다. */
    void fullRefresh() { fullRefresh(getWindow().getDecorView()); }

    static void fullRefresh(View root) {
        try {
            int full = View.class.getField("EINK_UPDATE_MODE_FULL").getInt(null);
            int gc16 = View.class.getField("EINK_WAVEFORM_MODE_GC16").getInt(null);
            Method m = null;
            for (Method c : View.class.getMethods()) {
                if (c.getName().equals("invalidate") && c.getParameterTypes().length == 1
                        && c.getParameterTypes()[0] == int.class) { m = c; break; }
            }
            if (m != null) {
                // 시험용: `adb shell setprop debug.rphome.mode <값>` 으로 갱신 모드를 바꿔 볼 수 있다(재부팅하면 사라진다).
                int mode = (Integer) Class.forName("android.os.SystemProperties")
                        .getMethod("getInt", String.class, int.class).invoke(null, "debug.rphome.mode", full | gc16);
                m.invoke(root, mode);
                Log.i(TAG, "full refresh via invalidate(int) mode=" + mode);
                return;
            }
        } catch (Throwable t) { Log.w(TAG, "eink refresh", t); }
        Log.i(TAG, "full refresh fallback: plain invalidate");
        root.invalidate();
    }
}

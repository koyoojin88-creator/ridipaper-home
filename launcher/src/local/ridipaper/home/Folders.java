// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 홈 칸의 폴더. 칸마다 고정 열쇠(Entry.key)가 있고,
 * 어느 열쇠가 어느 폴더에 들어 있는지와 폴더 순서를 설정(prefs)의 JSON 한 칸에 둔다.
 *   {"order": ["앱", …], "map": {"org.foo/.Main": "앱", …}, "inbox": "앱", "seen": ["org.foo/.Main", …]}
 * 처음 한 번(값이 없을 때)은 부르는 쪽이 기본 폴더를 만든다(HomeActivity.loadEntries).
 * inbox 는 그 기본 폴더 이름이고(이름을 바꾸면 따라가고 풀면 비운다), seen 은 지금까지 본 앱 열쇠다.
 *   처음 보는 앱은 inbox 폴더가 있으면 그리로 넣는다.
 */
final class Folders {
    static final String PREF = "folders";
    final List<String> order = new ArrayList<String>();
    final Map<String, String> map = new LinkedHashMap<String, String>();
    final boolean fresh;   // 저장된 값이 없었다(처음)
    String inbox;
    final java.util.Set<String> seen = new java.util.HashSet<String>();

    private Folders(boolean fresh) { this.fresh = fresh; }

    static SharedPreferences prefs(Context c) { return Look.prefs(c); }

    static Folders load(Context c) {
        String s = prefs(c).getString(PREF, null);
        Folders f = new Folders(s == null);
        if (s == null) return f;
        try {
            JSONObject j = new JSONObject(s);
            JSONArray o = j.optJSONArray("order");
            if (o != null) for (int i = 0; i < o.length(); i++) f.order.add(o.getString(i));
            f.inbox = j.isNull("inbox") ? null : j.optString("inbox", null);
            JSONArray sn = j.optJSONArray("seen");
            if (sn != null) for (int i = 0; i < sn.length(); i++) f.seen.add(sn.getString(i));
            JSONObject m = j.optJSONObject("map");
            if (m != null) {
                JSONArray names = m.names();
                if (names != null) for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i), v = m.getString(k);
                    if (f.order.contains(v)) f.map.put(k, v);
                }
            }
        } catch (Exception ignored) { }
        return f;
    }

    void save(Context c) {
        try {
            JSONObject j = new JSONObject();
            JSONArray o = new JSONArray();
            for (String n : order) o.put(n);
            JSONObject m = new JSONObject();
            for (Map.Entry<String, String> e : map.entrySet()) m.put(e.getKey(), e.getValue());
            j.put("order", o);
            j.put("map", m);
            j.put("inbox", inbox == null ? JSONObject.NULL : inbox);
            JSONArray sn = new JSONArray();
            for (String k : seen) sn.put(k);
            j.put("seen", sn);
            prefs(c).edit().putString(PREF, j.toString()).commit();
        } catch (Exception ignored) { }
    }

    void put(String key, String folder) {
        if (!order.contains(folder)) order.add(folder);
        map.put(key, folder);
    }

    void take(String key) { map.remove(key); dropEmpty(); }

    void rename(String from, String to) {
        if (from.equals(to) || to.length() == 0) return;
        int i = order.indexOf(from);
        if (i < 0) return;
        if (order.contains(to)) order.remove(i); else order.set(i, to);   // 같은 이름이 있으면 합친다
        if (from.equals(inbox)) inbox = to;
        for (Map.Entry<String, String> e : map.entrySet()) if (e.getValue().equals(from)) e.setValue(to);
    }

    /** 폴더를 풀어 안의 것을 모두 밖으로. */
    void dissolve(String folder) {
        java.util.Iterator<Map.Entry<String, String>> it = map.entrySet().iterator();
        while (it.hasNext()) if (it.next().getValue().equals(folder)) it.remove();
        order.remove(folder);
        if (folder.equals(inbox)) inbox = null;
    }

    /** 지금 깔려 있는 앱 열쇠(apps)에 맞춘다. 지워진 앱은 폴더와 seen 에서 빼고(빈 폴더는 없앤다), 처음 보는 앱은 inbox 폴더에 넣는다.
     *  skip 은 inbox 에 넣지 않을 열쇠(KOReader). 바뀐 것이 있으면 true. */
    boolean sync(java.util.Collection<String> apps, java.util.Collection<String> skip) {
        boolean changed = false;
        java.util.Iterator<Map.Entry<String, String>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            String k = it.next().getKey();
            if (apps.contains(k)) continue;
            it.remove();
            changed = true;
        }
        if (seen.retainAll(apps)) changed = true;
        for (String k : apps) {
            if (seen.add(k)) {
                changed = true;
                if (inbox != null && order.contains(inbox) && !skip.contains(k) && !map.containsKey(k)) map.put(k, inbox);
            }
        }
        int before = order.size();
        dropEmpty();
        return changed || order.size() != before;
    }

    /** 빈 폴더는 없앤다. */
    void dropEmpty() {
        java.util.Iterator<String> it = order.iterator();
        while (it.hasNext()) if (!map.containsValue(it.next())) it.remove();
    }
}

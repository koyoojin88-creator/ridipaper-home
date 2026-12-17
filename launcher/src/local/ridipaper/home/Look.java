// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Environment;
import android.util.Log;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 런처 화면의 겉모양: 글꼴과 글자 크기(기기 설정에서 고른다), e-ink 용 흑백 아이콘.
 *
 * 글꼴은 내부 저장소의 Fonts 폴더(/storage/sdcard1/Fonts)에 있는 .ttf/.otf 를 고른다. USB 로 넣는다. 한글이 없는 글꼴을 고르면 한글은 시스템 글꼴로 대신 나온다.
 */
final class Look {
    static final String FONT = "font_path", SCALE = "text_scale";
    static final float[] SCALES = {0.85f, 1.0f, 1.15f, 1.3f, 1.5f};
    static final String[] SCALE_NAMES = {"작게", "보통", "크게", "더 크게", "아주 크게"};
    private static String cachedPath;
    private static Typeface cached;

    private Look() { }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(SettingsActivity.PREFS, 0); }

    static File fontDir() { return new File(Environment.getExternalStorageDirectory(), "Fonts"); }

    /** Fonts 폴더의 글꼴 파일. 이름순. */
    static List<File> fonts() {
        List<File> out = new ArrayList<File>();
        File[] all = fontDir().listFiles();
        if (all != null) for (File f : all) {
            String n = f.getName().toLowerCase(java.util.Locale.US);
            if (f.isFile() && !n.startsWith(".") && (n.endsWith(".ttf") || n.endsWith(".otf"))) out.add(f);
        }
        Collections.sort(out);
        return out;
    }

    static String fontName(String path) {
        if (path == null || path.length() == 0) return "기본";
        String n = new File(path).getName().replaceFirst("\\.(ttf|otf|TTF|OTF)$", "");
        n = n.replace("-Regular", "").replace("-Bold", " 굵게");
        String[][] ko = {{"NanumMyeongjo", "나눔명조"}, {"NanumGothic", "나눔고딕"}, {"RIDIBatang", "리디바탕"}, {"GowunBatang", "고운바탕"},
                {"Pretendard", "프리텐다드"}, {"IBMPlexSansKR", "IBM Plex 고딕"}};
        for (String[] k : ko) n = n.replace(k[0], k[1]);
        return n;
    }

    static synchronized Typeface typeface(Context c) {
        String p = prefs(c).getString(FONT, "");
        if (p.equals(cachedPath) && cached != null) return cached;
        Typeface t = Typeface.DEFAULT;
        if (p.length() > 0 && new File(p).isFile()) {
            try { t = Typeface.createFromFile(p); }
            catch (Throwable e) { Log.w(HomeActivity.TAG, "글꼴을 못 읽었다 " + p, e); }
        }
        cachedPath = p;
        cached = t;
        return t;
    }

    static float scale(Context c) { return prefs(c).getFloat(SCALE, 1.0f); }

    static String scaleName(Context c) {
        float s = scale(c);
        for (int i = 0; i < SCALES.length; i++) if (Math.abs(SCALES[i] - s) < 0.01f) return SCALE_NAMES[i];
        return Math.round(s * 100) + "%";
    }

    /** 글자 크기(sp, 보통 기준)와 굵기를 고른 글꼴·배율로 입힌다. */
    static void style(TextView t, float sp, boolean bold) {
        Context c = t.getContext();
        t.setTextSize(sp * scale(c));
        Typeface tf = typeface(c);
        t.setTypeface(bold ? Typeface.create(tf, Typeface.BOLD) : tf);
        t.setTextColor(Color.BLACK);
    }

    /** 컬러 앱 아이콘을 e-ink 에서 또렷한 흑백으로. */
    static ColorMatrixColorFilter gray() {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0);
        ColorMatrix contrast = new ColorMatrix(new float[] {
                1.3f, 0, 0, 0, -30, 0, 1.3f, 0, 0, -30, 0, 0, 1.3f, 0, -30, 0, 0, 0, 1, 0});
        m.postConcat(contrast);
        return new ColorMatrixColorFilter(m);
    }

    private static final java.util.Map<String, Bitmap> arts = new java.util.HashMap<String, Bitmap>();

    /**
     * 런처 자기 칸의 그림 아이콘(APK assets/icons/<이름>.png, 192px 흑백 선 그림).
     * count 가 있으면(폴더 안의 개수) 오른쪽 위에 검은 동그라미 숫자를 얹는다. 그림이 없으면 null(부르는 쪽이 글자 상자로 대신한다).
     */
    static Bitmap art(Context c, String name, String count, int size) {
        Bitmap src;
        synchronized (arts) {
            src = arts.get(name);
            if (src == null && !arts.containsKey(name)) {
                try {
                    java.io.InputStream in = c.getAssets().open("icons/" + name + ".png");
                    try { src = android.graphics.BitmapFactory.decodeStream(in); } finally { in.close(); }
                } catch (Exception e) { Log.w(HomeActivity.TAG, "아이콘 그림 없음 " + name + ": " + e); }
                arts.put(name, src);
            }
        }
        if (src == null) return null;
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cv.drawBitmap(src, null, new RectF(0, 0, size, size), p);
        if (count != null && count.length() > 0) {
            float r = size * 0.17f, cx = size - r - 1, cy = r + 1;
            p.setColor(Color.WHITE);
            cv.drawCircle(cx, cy, r + size * 0.03f, p);   // 흰 테두리로 그림과 떼어 놓는다
            p.setColor(Color.BLACK);
            cv.drawCircle(cx, cy, r, p);
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(r * (count.length() > 2 ? 0.9f : 1.2f));
            Paint.FontMetrics fm = p.getFontMetrics();
            cv.drawText(count, cx, cy - (fm.ascent + fm.descent) / 2, p);
        }
        return b;
    }

    /** 그림 아이콘을 못 읽었을 때 대신 쓰는 아이콘: 둥근 네모 테두리 안에 작은 글과 큰 글. */
    static Bitmap badge(Context c, String small, String big, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.BLACK);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size / 22f);
        float in = size * 0.06f;
        cv.drawRoundRect(new RectF(in, in, size - in, size - in), size * 0.16f, size * 0.16f, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create(typeface(c), Typeface.BOLD));
        p.setTextSize(size * 0.16f);
        float room = size * 0.74f;   // 테두리 안에 들어가게 줄인다
        if (p.measureText(small) > room) p.setTextSize(p.getTextSize() * room / p.measureText(small));
        cv.drawText(small, size / 2f, size * 0.33f, p);
        p.setTextSize(size * (big.length() <= 2 ? 0.40f : 0.26f));
        cv.drawText(big, size / 2f, size * 0.78f, p);
        return b;
    }
}

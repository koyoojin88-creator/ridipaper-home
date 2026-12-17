// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 손글씨판. 손가락으로 쓰고 그린다(서명, 약도, 짧은 메모). 이 기기의 터치(cyttsp5_mt)는 손가락용이라 펜 압력은 없다.
 * 저장: 내부 저장소 Notes/손글씨 YYYY-MM-DD HHmmss.png.
 * e-ink: 획은 바뀐 작은 영역만 빠른 흑백 파형(DU)으로 다시 그리고(모드를 받는 invalidate(Rect,int) 를 리플렉션으로 찾는다, 없으면 보통 invalidate),
 * 지우기·저장 뒤에는 화면 전체를 새로 고쳐 잔상을 지운다.
 */
public class DrawActivity extends Activity {
    TextView state, pen;
    Board board;
    final Handler ui = new Handler();
    boolean thick;

    TextView button(String label) {
        TextView t = new TextView(this);
        Look.style(t, 17, true);
        t.setText(label);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(3, Color.BLACK);
        g.setCornerRadius(12);
        t.setBackgroundDrawable(g);
        t.setPadding(20, 10, 20, 10);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(24, 18, 24, 12);
        TextView title = new TextView(this);
        Look.style(title, 22, true);
        title.setText("손글씨");
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pen = button("가는 펜");
        pen.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            thick = !thick;
            pen.setText(thick ? "굵은 펜" : "가는 펜");
            board.ink.setStrokeWidth(thick ? 12 : 5);
        } });
        TextView clear = button("지우기");
        clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            board.clear();
            state.setText("지웠어요");
            HomeActivity.fullRefresh(getWindow().getDecorView());
        } });
        TextView save = button("저장");
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { save(); } });
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = 12;
        top.addView(pen, gap);
        top.addView(clear, new LinearLayout.LayoutParams(gap));
        top.addView(save, new LinearLayout.LayoutParams(gap));
        root.addView(top);
        board = new Board(this);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bl.setMargins(16, 0, 16, 8);
        root.addView(board, bl);
        state = new TextView(this);
        Look.style(state, 14, false);
        state.setPadding(24, 0, 24, 14);
        state.setText("손가락으로 쓰세요. 저장하면 Notes 폴더에 그림으로 남아요");
        root.addView(state);
        setContentView(root);
    }

    void save() {
        if (board.empty) { state.setText("아직 아무것도 안 썼어요"); return; }
        final String name = "손글씨 " + new SimpleDateFormat("yyyy-MM-dd HHmmss", Locale.US).format(new Date()) + ".png";
        final byte[] png;
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            board.trimmed().compress(Bitmap.CompressFormat.PNG, 100, buf);
            png = buf.toByteArray();
            File dir = MemoActivity.dir();
            dir.mkdirs();
            File out = new File(dir, name), tmp = new File(dir, "." + name + ".part");
            OutputStream os = new FileOutputStream(tmp);
            try { os.write(png); } finally { os.close(); }
            if (!tmp.renameTo(out)) throw new java.io.IOException("이름을 못 바꾼다");
            state.setText("저장했어요: Notes/" + name);
        } catch (Exception e) {
            state.setText("저장 못 했어요: " + e.getMessage());
            return;
        }
    }

    /** 그리는 칸. 흰 바탕 그림에 획을 쌓는다. */
    static class Board extends View {
        final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint frame = new Paint();
        Bitmap bmp;
        Canvas cv;
        final Path path = new Path();
        float lx, ly;
        boolean empty = true;
        int minX, minY, maxX, maxY;
        static Method fast;   // invalidate(Rect, int)
        static int fastMode = -1;

        Board(Context c) {
            super(c);
            ink.setColor(Color.BLACK);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(5);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            frame.setColor(Color.BLACK);
            frame.setStyle(Paint.Style.STROKE);
            frame.setStrokeWidth(3);
            if (fastMode < 0) {
                try {
                    fast = View.class.getMethod("invalidate", Rect.class, int.class);
                    fastMode = View.class.getField("EINK_WAVEFORM_MODE_DU").getInt(null)
                            | View.class.getField("EINK_UPDATE_MODE_PARTIAL").getInt(null);
                } catch (Throwable t) { fast = null; fastMode = 0; Log.i(HomeActivity.TAG, "draw: 빠른 갱신 없음 " + t); }
            }
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            Bitmap nb = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
            nb.eraseColor(Color.WHITE);
            if (bmp != null) new Canvas(nb).drawBitmap(bmp, 0, 0, null);
            bmp = nb;
            cv = new Canvas(bmp);
        }

        void clear() {
            if (bmp != null) bmp.eraseColor(Color.WHITE);
            empty = true;
            invalidate();
        }

        /** 쓴 자리만 여백 40px 을 두고 잘라 낸 그림(서명이 큰 흰 바탕에 묻히지 않게). */
        Bitmap trimmed() {
            int pad = 40;
            int x0 = Math.max(0, minX - pad), y0 = Math.max(0, minY - pad);
            int x1 = Math.min(bmp.getWidth(), maxX + pad), y1 = Math.min(bmp.getHeight(), maxY + pad);
            if (x1 - x0 < 10 || y1 - y0 < 10) return bmp;
            return Bitmap.createBitmap(bmp, x0, y0, x1 - x0, y1 - y0);
        }

        void grow(float x, float y) {
            int r = (int) ink.getStrokeWidth() + 2;
            if (empty) { minX = maxX = (int) x; minY = maxY = (int) y; empty = false; }
            minX = Math.min(minX, (int) x - r); minY = Math.min(minY, (int) y - r);
            maxX = Math.max(maxX, (int) x + r); maxY = Math.max(maxY, (int) y + r);
        }

        void refresh(Rect r) {
            if (fast != null) {
                try { fast.invoke(this, r, fastMode); return; } catch (Throwable ignored) { fast = null; }
            }
            invalidate(r);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    path.reset();
                    path.moveTo(x, y);
                    cv.drawPoint(x, y, ink);
                    lx = x; ly = y;
                    grow(x, y);
                    int r0 = (int) ink.getStrokeWidth() + 4;
                    refresh(new Rect((int) x - r0, (int) y - r0, (int) x + r0, (int) y + r0));
                    return true;
                case MotionEvent.ACTION_MOVE:
                    Rect dirty = new Rect((int) lx, (int) ly, (int) lx, (int) ly);
                    for (int i = 0; i <= e.getHistorySize(); i++) {
                        float hx = i < e.getHistorySize() ? e.getHistoricalX(i) : x;
                        float hy = i < e.getHistorySize() ? e.getHistoricalY(i) : y;
                        path.lineTo(hx, hy);   // 곡선으로 이으면 토막 끝(중간점)과 다음 시작점이 어긋나 틈이 생겼다
                        dirty.union((int) hx, (int) hy);
                        grow(hx, hy);
                        lx = hx; ly = hy;
                    }
                    cv.drawPath(path, ink);
                    path.reset();
                    path.moveTo(lx, ly);
                    int r = (int) ink.getStrokeWidth() + 4;
                    dirty.inset(-r, -r);
                    refresh(dirty);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    path.lineTo(x, y);
                    cv.drawPath(path, ink);
                    path.reset();
                    int ru = (int) ink.getStrokeWidth() + 4;   // 마지막 토막만 다시 그린다(판 전체를 다시 그리면 획마다 느려진다)
                    Rect last = new Rect((int) Math.min(lx, x) - ru, (int) Math.min(ly, y) - ru, (int) Math.max(lx, x) + ru, (int) Math.max(ly, y) + ru);
                    refresh(last);
                    return true;
            }
            return false;
        }

        @Override protected void onDraw(Canvas c) {
            if (bmp != null) c.drawBitmap(bmp, 0, 0, null);
            c.drawRect(1, 1, getWidth() - 2, getHeight() - 2, frame);
        }
    }
}

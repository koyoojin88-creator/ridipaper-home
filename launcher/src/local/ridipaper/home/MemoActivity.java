// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 메모장. 블루투스 키보드나 화면 자판으로 쓴다. e-ink 라 글자를 칠 때마다 화면 전체를 다시 그리지 않고, 쓰기를 멈추면 3초 뒤 저장한다.
 * 저장: 내부 저장소 Notes/메모 YYYY-MM-DD.txt(하루에 한 파일, 이어 쓴다).
 */
public class MemoActivity extends Activity {
    EditText body;
    TextView state;
    File file;
    String saved = "";
    final Handler ui = new Handler();
    final Runnable autosave = new Runnable() { public void run() { save(); } };

    static File dir() { return new File(Environment.getExternalStorageDirectory(), "Notes"); }

    TextView text(float sp, boolean bold) {
        TextView t = new TextView(this);
        Look.style(t, sp, bold);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        file = new File(dir(), "메모 " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()) + ".txt");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setPadding(32, 24, 32, 24);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(22, true);
        title.setText(file.getName().replace(".txt", ""));
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(top);
        body = new EditText(this);
        Look.style(body, 21, false);
        body.setGravity(Gravity.TOP);
        body.setLineSpacing(0, 1.25f);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        lp.setMargins(0, 16, 0, 8);
        root.addView(body, lp);
        state = text(14, false);
        root.addView(state);
        setContentView(root);
        saved = read();
        body.setText(saved);
        body.setSelection(body.getText().length());
        body.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(Editable s) { ui.removeCallbacks(autosave); ui.postDelayed(autosave, 3000); }
        });
        state.setText("저장: " + file.getPath());
    }

    String read() {
        if (!file.isFile()) return "";
        try {
            InputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                return new String(out.toByteArray(), "UTF-8");
            } finally { in.close(); }
        } catch (Exception e) { return ""; }
    }

    void save() {
        String now = body.getText().toString();
        if (now.equals(saved)) return;
        try {
            dir().mkdirs();
            File tmp = new File(file.getPath() + ".part");
            OutputStream os = new FileOutputStream(tmp);
            try { os.write(now.getBytes("UTF-8")); } finally { os.close(); }
            if (!tmp.renameTo(file)) throw new java.io.IOException("이름을 못 바꾼다");
            saved = now;
            state.setText("저장함 " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + " · " + file.getName());
        } catch (Exception e) {
            state.setText("저장 못 함: " + e.getMessage());
        }
    }

    @Override protected void onPause() {
        super.onPause();
        ui.removeCallbacks(autosave);
        save();
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
// © 2026 고유진
package local.ridipaper.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 퀵버튼 짧게(com.ridi.paper.ACTION.RUN_QUICK_ACTION)를 런처 밖에서 받으면 홈(이 런처)으로 돌아온다.
 * 리디 서재 첫 화면에서는 뒤로 가기가 먹지 않아서, 리디에서 빠져나오는 길로 쓴다.
 * 런처가 화면에 떠 있을 때는 HomeActivity 의 동적 리시버가 '열기'로 처리하므로 여기서는 아무것도 하지 않는다.
 * 리디도 같은 신호로 자기 퀵 동작(퀵 버튼 설정)을 실행하므로, 리디 쪽 설정을 '없음' 같은 것으로 두면 겹치지 않는다.
 */
public class QuickReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Log.i(HomeActivity.TAG, "static quick " + i.getAction() + " resumed=" + HomeActivity.resumed);
        if (HomeActivity.resumed) return;
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setClassName(c.getPackageName(), HomeActivity.class.getName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        c.startActivity(home);
    }
}

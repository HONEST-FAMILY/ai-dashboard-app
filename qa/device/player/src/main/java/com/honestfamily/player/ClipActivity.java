package com.honestfamily.player;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.os.PersistableBundle;
import android.util.Log;

public class ClipActivity extends Activity {
    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) return;
        ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
        if (clip == null) {
            Log.i("QaPlayer", "clip none ");
            return;
        }
        PersistableBundle more = clip.getDescription().getExtras();
        boolean secret = more != null && more.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE);
        Log.i("QaPlayer", "clip " + (secret ? "secret " : "open ") + clip.getItemAt(0).getText());
    }
}

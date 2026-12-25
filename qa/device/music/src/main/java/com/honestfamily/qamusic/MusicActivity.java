package com.honestfamily.qamusic;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.TextView;

public class MusicActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        TextView view = new TextView(this);
        view.setText("시험 뮤직 화면");
        view.setTextSize(32);
        setContentView(view);
        open(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        open(intent);
    }

    private void open(Intent intent) {
        Log.i("QaMusic", "opened " + intent.getAction() + " data=" + intent.getDataString() + " query=" + intent.getStringExtra(SearchManager.QUERY)
                + " focus=" + intent.getStringExtra("android.intent.extra.focus") + " artist=" + intent.getStringExtra("android.intent.extra.artist")
                + " at " + SystemClock.elapsedRealtime());
    }
}

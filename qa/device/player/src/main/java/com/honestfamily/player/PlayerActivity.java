package com.honestfamily.player;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

public class PlayerActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        TextView view = new TextView(this);
        view.setText("영상 재생 중");
        view.setTextSize(40);
        setContentView(view);
        play(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        play(intent);
    }

    private void play(Intent intent) {
        startForegroundService(new Intent(this, PlayerService.class).putExtras(intent));
    }
}

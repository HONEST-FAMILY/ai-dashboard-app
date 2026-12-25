package com.honestfamily.qamusic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

public class MusicService extends Service {
    private static final int RATE = 48000;
    private static final int[] TONES = {300, 520, 740};
    private static final String[] TITLES = {"첫째 노래 (Official Video)", "둘째 노래 [MV]", "셋째 노래"};
    private static final String[] SINGERS = {"가수 하나 - Topic", "가수 둘", "가수 셋"};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private MediaSession session;
    private AudioFocusRequest focus;
    private AudioTrack track;
    private String style = "resume";
    private int song;
    private int slow;
    private boolean playing;
    private boolean held;
    private long from;
    private long at;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        session = new MediaSession(this, "qa");
        session.setCallback(new MediaSession.Callback() {
            @Override
            public void onSkipToNext() {
                say("pressed next");
                if (!style.equals("deaf")) change((song + 1) % TITLES.length);
            }

            @Override
            public void onSkipToPrevious() {
                say("pressed previous at " + position());
                if (position() > 3000) {
                    seek(0);
                    say("restarted");
                } else {
                    change((song + TITLES.length - 1) % TITLES.length);
                }
            }

            @Override
            public void onPlay() {
                say("pressed play");
                if (!playing) play();
            }

            @Override
            public void onPause() {
                say("pressed pause");
                held = held && style.equals("stubborn");
                pause();
            }

            @Override
            public void onStop() {
                say("pressed stop");
                held = held && style.equals("stubborn");
                pause();
            }

            @Override
            public void onSeekTo(long to) {
                say("seek " + to);
                seek(to);
            }

            @Override
            public void onPlayFromSearch(String query, Bundle extras) {
                say("search " + query);
                change(2);
                play();
            }
        }, handler);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(change -> {
                    say("focus " + change);
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        held = playing && change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && !style.equals("stay");
                        pause();
                    }
                    if (change == AudioManager.AUDIOFOCUS_GAIN && held) handler.postDelayed(() -> {
                        if (held) sound();
                    }, 300);
                }, handler).build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("music", "music", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "music").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("시험 뮤직")
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
        if (intent != null) {
            style = intent.hasExtra("style") ? intent.getStringExtra("style") : style;
            slow = intent.getIntExtra("slow", 0);
            song = intent.getIntExtra("song", 0);
            at = intent.getIntExtra("position", 0);
        }
        held = false;
        playing = false;
        quiet();
        session.setActive(true);
        publish();
        say("style " + style + " song " + song);
        if (intent == null || !intent.getBooleanExtra("silent", false)) play();
        return START_NOT_STICKY;
    }

    private void change(int next) {
        Runnable swap = () -> {
            song = next;
            at = 0;
            from = SystemClock.elapsedRealtime();
            publish();
            say("song " + song);
            if (playing) sound();
            else if (style.equals("grab")) play();
        };
        if (slow == 0) {
            swap.run();
            return;
        }
        state(PlaybackState.STATE_BUFFERING);
        handler.postDelayed(swap, slow);
    }

    private void play() {
        int got = getSystemService(AudioManager.class).requestAudioFocus(focus);
        say("asked " + got);
        if (got == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) sound();
    }

    private void sound() {
        quiet();
        held = false;
        short[] wave = new short[RATE];
        for (int i = 0; i < RATE; i++) wave[i] = (short) (Math.sin(2 * Math.PI * TONES[song] * i / RATE) * 7000);
        track = new AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(RATE * 2).build();
        track.write(wave, 0, RATE);
        track.setLoopPoints(0, RATE, -1);
        track.play();
        from = SystemClock.elapsedRealtime();
        playing = true;
        state(PlaybackState.STATE_PLAYING);
        say("sounding " + song);
    }

    private void pause() {
        boolean was = playing;
        at = position();
        quiet();
        playing = false;
        state(PlaybackState.STATE_PAUSED);
        if (was) say("quiet");
    }

    private void quiet() {
        if (track != null) track.release();
        track = null;
    }

    private void seek(long to) {
        at = to;
        from = SystemClock.elapsedRealtime();
        state(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED);
    }

    private long position() {
        return playing ? at + SystemClock.elapsedRealtime() - from : at;
    }

    private void publish() {
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, TITLES[song])
                .putString(MediaMetadata.METADATA_KEY_ARTIST, SINGERS[song]).putLong(MediaMetadata.METADATA_KEY_DURATION, 180000).build());
        state(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED);
    }

    private void state(int state) {
        session.setPlaybackState(new PlaybackState.Builder().setState(state, position(), state == PlaybackState.STATE_PLAYING ? 1 : 0)
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_FROM_SEARCH | PlaybackState.ACTION_PLAY_PAUSE).build());
    }

    private static void say(String what) {
        Log.i("QaMusic", what + " @" + SystemClock.elapsedRealtime());
    }

    @Override
    public void onDestroy() {
        quiet();
        getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        session.release();
        super.onDestroy();
    }
}

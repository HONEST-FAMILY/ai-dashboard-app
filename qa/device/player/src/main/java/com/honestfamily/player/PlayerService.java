package com.honestfamily.player;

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
import android.os.IBinder;
import android.util.Log;

public class PlayerService extends Service {
    private static final int RATE = 48000;
    private AudioTrack track;
    private MediaSession session;
    private AudioFocusRequest focus;
    private Whisper whisper;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        NotificationManager notices = getSystemService(NotificationManager.class);
        notices.createNotificationChannel(new NotificationChannel("play", "play", NotificationManager.IMPORTANCE_LOW));
        if (session == null) session = new MediaSession(this, "player");
        startForeground(1, new Notification.Builder(this, "play")
                .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("영상").setContentText("재생 중")
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
        if (intent != null && intent.getBooleanExtra("stop", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && intent.hasExtra("mute")) {
            AudioManager audio = getSystemService(AudioManager.class);
            audio.setMicrophoneMute(intent.getBooleanExtra("mute", false));
            Log.i("QaPlayer", "mic mute " + audio.isMicrophoneMute());
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && intent.getIntExtra("door", 0) > 0) {
            int door = intent.getIntExtra("door", 0);
            if (whisper == null) {
                whisper = new Whisper(getSystemService(AudioManager.class), door);
                whisper.start();
            }
            return START_NOT_STICKY;
        }
        if (intent != null && intent.getIntExtra("listen", 0) > 0) {
            int hz = intent.getIntExtra("listen", 0);
            new Thread(() -> listen(hz)).start();
            return START_NOT_STICKY;
        }
        if (track == null) play(intent == null ? 300 : intent.getIntExtra("hz", 300), intent != null && intent.getBooleanExtra("stubborn", false), intent == null ? 6000 : intent.getIntExtra("loud", 6000));
        return START_NOT_STICKY;
    }

    private void play(int hz, boolean stubborn, int loud) {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
        AudioManager audio = getSystemService(AudioManager.class);
        if (!stubborn) focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(change -> {
                    Log.i("QaPlayer", "focus " + change);
                    if (track == null) return;
                    if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) track.pause();
                    if (change == AudioManager.AUDIOFOCUS_GAIN) track.play();
                }).build();
        Log.i("QaPlayer", stubborn ? "stubborn" : "asked " + audio.requestAudioFocus(focus));
        short[] wave = new short[RATE];
        for (int i = 0; i < RATE; i++) wave[i] = (short) (Math.sin(2 * Math.PI * hz * i / RATE) * loud);
        track = new AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(RATE * 2).build();
        track.write(wave, 0, RATE);
        track.setLoopPoints(0, RATE, -1);
        track.play();
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "영상").build());
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1).build());
        session.setActive(true);
    }

    private void listen(int hz) {
        int rate = 16000;
        int size = android.media.AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4;
        android.media.AudioRecord record = new android.media.AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
        record.startRecording();
        short[] part = new short[1600];
        for (int k = 0; k < 40; k++) {
            int got = record.read(part, 0, part.length);
            double re = 0, im = 0, sum = 0;
            for (int i = 0; i < got; i++) {
                re += part[i] * Math.cos(2 * Math.PI * hz * i / rate);
                im += part[i] * Math.sin(2 * Math.PI * hz * i / rate);
                sum += part[i] * (double) part[i];
            }
            if (k % 5 == 0) Log.i("QaPlayer", "mic level " + Math.round(Math.sqrt(sum / Math.max(1, got))) + " at " + hz + " Hz " + Math.round(2 * Math.hypot(re, im) / Math.max(1, got)));
        }
        record.release();
    }

    @Override
    public void onDestroy() {
        if (track != null) track.release();
        track = null;
        if (focus != null) getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        if (session != null) session.release();
        super.onDestroy();
    }
}

package com.honestfamily.player;

import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;

class Whisper extends Thread {
    private final AudioManager audio;
    private final int door;
    private AudioTrack hum;

    Whisper(AudioManager audio, int door) {
        super("whisper");
        this.audio = audio;
        this.door = door;
    }

    @Override
    public void run() {
        try (ServerSocket server = new ServerSocket(door, 4, InetAddress.getByName("127.0.0.1"))) {
            Log.i("QaPlayer", "door open");
            while (true) {
                try (Socket one = server.accept()) {
                    String line = new BufferedReader(new InputStreamReader(one.getInputStream())).readLine();
                    String said = line == null ? "nothing" : obey(line.trim());
                    one.getOutputStream().write((said + "\n").getBytes());
                } catch (Exception e) {
                    Log.w("QaPlayer", "whisper", e);
                }
            }
        } catch (Exception e) {
            Log.w("QaPlayer", "door", e);
        }
    }

    private String obey(String line) throws Exception {
        if (line.equals("list")) {
            StringBuilder all = new StringBuilder("outs");
            for (AudioDeviceInfo one : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) all.append(' ').append(about(one));
            all.append(" ins");
            for (AudioDeviceInfo one : audio.getDevices(AudioManager.GET_DEVICES_INPUTS)) all.append(' ').append(about(one));
            all.append(" talk");
            for (AudioDeviceInfo one : audio.getAvailableCommunicationDevices()) all.append(' ').append(about(one));
            return all.toString();
        }
        if (line.startsWith("hum ")) {
            if (hum != null) hum.release();
            hum = null;
            int loud = Integer.parseInt(line.substring(4));
            if (loud == 0) return "hum off";
            short[] noise = new short[48000];
            Random dice = new Random(1);
            for (int i = 0; i < noise.length; i++) noise[i] = (short) (dice.nextGaussian() * loud);
            hum = track(48000, noise);
            if (hum == null) return "no buds";
            hum.setLoopPoints(0, noise.length, -1);
            hum.play();
            return "hum on";
        }
        byte[] raw = Files.readAllBytes(Paths.get(line));
        ByteBuffer from = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int rate = from.getInt(24);
        short[] sound = new short[(raw.length - 44) / 2];
        from.position(44);
        from.asShortBuffer().get(sound);
        AudioTrack track = track(rate, sound);
        if (track == null) return "no buds";
        track.play();
        int ms = (int) (sound.length * 1000L / rate);
        new Thread(() -> {
            try {
                Thread.sleep(ms + 400);
            } catch (InterruptedException e) {
                return;
            }
            track.release();
        }).start();
        return "playing " + ms;
    }

    private static String about(AudioDeviceInfo one) {
        return one.getType() + ":" + one.getProductName() + ":" + one.getAddress();
    }

    private AudioTrack track(int rate, short[] sound) {
        AudioDeviceInfo buds = null;
        for (AudioDeviceInfo one : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (one.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) buds = one;
        }
        if (buds == null) return null;
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(sound.length * 2).build();
        track.write(sound, 0, sound.length);
        track.setPreferredDevice(buds);
        return track;
    }
}

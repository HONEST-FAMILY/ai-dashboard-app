package com.honestfamily.player;

import android.os.IBinder;

public class Plug {
    private static final int[] LE = {0x20000000, 0xA0000000};
    private static final int[] SCO = {0x20, 0x80000008};

    public static void main(String[] args) throws Exception {
        boolean on = args[0].equals("on");
        String address = "00:11:22:33:44:55";
        Class<?> kind = Class.forName("android.media.AudioDeviceAttributes");
        Object binder = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "audio");
        Object service = Class.forName("android.media.IAudioService$Stub").getMethod("asInterface", IBinder.class).invoke(null, binder);
        for (int type : args[1].equals("sco") ? SCO : LE) {
            Object device = kind.getDeclaredConstructor(int.class, String.class, String.class).newInstance(type, address, args[2]);
            service.getClass().getMethod("setTestDeviceConnectionState", kind, boolean.class).invoke(service, device, on);
            System.out.println("plug " + (on ? "on " : "off ") + device);
        }
    }
}

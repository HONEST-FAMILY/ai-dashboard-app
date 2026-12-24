package com.honestfamily.player;

import android.os.IBinder;

import java.lang.reflect.Method;

public class Plug {
    private static final int[] LE = {0x20000000, 0xA0000000};
    private static final int[] SCO = {0x20, 0x80000008};
    private static final int FOR_MEDIA = 1;
    private static final int FORCE_NONE = 0;

    public static void main(String[] args) throws Exception {
        boolean on = args[0].equals("on");
        String address = "00:11:22:33:44:55";
        Class<?> kind = Class.forName("android.media.AudioDeviceAttributes");
        Object binder = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "audio");
        Object service = Class.forName("android.media.IAudioService$Stub").getMethod("asInterface", IBinder.class).invoke(null, binder);
        for (int type : args[1].equals("sco") ? SCO : LE) {
            Object device = kind.getDeclaredConstructor(int.class, String.class, String.class).newInstance(type, address, args[2]);
            if (args.length > 3) {
                for (Method one : Class.forName("android.media.AudioSystem").getDeclaredMethods()) {
                    if (!one.getName().equals("setDeviceConnectionState") || one.getParameterTypes()[0] != kind) continue;
                    Object[] with = new Object[one.getParameterTypes().length];
                    with[0] = device;
                    with[1] = on ? 1 : 0;
                    for (int i = 2; i < with.length; i++) with[i] = one.getParameterTypes()[i] == boolean.class ? (Object) false : (Object) 0;
                    one.setAccessible(true);
                    System.out.println("policy " + one.invoke(null, with));
                }
                service.getClass().getMethod("setTestDeviceConnectionState", kind, boolean.class).invoke(service, device, on);
            } else {
                service.getClass().getMethod("setWiredDeviceConnectionState", kind, int.class, String.class).invoke(service, device, on ? 1 : 0, "qa");
            }
            System.out.println("plug " + (on ? "on " : "off ") + device);
        }
        if (on) Class.forName("android.media.AudioSystem").getMethod("setForceUse", int.class, int.class).invoke(null, FOR_MEDIA, FORCE_NONE);
    }
}

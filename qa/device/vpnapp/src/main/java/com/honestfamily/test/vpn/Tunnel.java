package com.honestfamily.test.vpn;

import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.util.Log;

public class Tunnel extends VpnService {
    private ParcelFileDescriptor line;

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        boolean loose = intent != null && intent.getBooleanExtra("loose", false);
        Builder builder = new Builder().setSession("test").addAddress("10.111.0.2", 32).addRoute("0.0.0.0", 0);
        if (loose) builder.allowBypass();
        line = builder.establish();
        Log.i("TestVpn", "loose " + loose + " line " + line);
        return START_NOT_STICKY;
    }
}

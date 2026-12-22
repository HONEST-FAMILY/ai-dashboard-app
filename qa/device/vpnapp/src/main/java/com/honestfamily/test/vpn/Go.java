package com.honestfamily.test.vpn;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.util.Log;

public class Go extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Log.i("TestVpn", "allowed " + (VpnService.prepare(this) == null));
        startService(new Intent(this, Tunnel.class).putExtra("loose", getIntent().getBooleanExtra("loose", false)));
        finish();
    }
}

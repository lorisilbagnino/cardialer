package com.syu.ms;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import app.ToolkitService;

/** Imposta un valore e lo invia ai callback registrati. */
public class SetValue extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent.hasExtra("scenario")) {
            ToolkitService.SCENARIO = intent.getStringExtra("scenario");
            return;
        }
        int m = intent.getIntExtra("m", 2), c = intent.getIntExtra("c", 9);
        String key = m + ":" + c;
        if (intent.hasExtra("v")) ToolkitService.INTS.put(key, new int[]{intent.getIntExtra("v", 0)});
        if (intent.hasExtra("s")) ToolkitService.STRINGS.put(key, new String[]{intent.getStringExtra("s")});
        ToolkitService.push(m, c);
    }
}

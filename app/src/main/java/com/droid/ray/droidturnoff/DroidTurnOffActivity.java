package com.droid.ray.droidturnoff;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class DroidTurnOffActivity extends Activity {
    private static final String PREFS = "screen_timeout_recovery";
    private static final String ORIGINAL_TIMEOUT = "original_timeout";
    private static final int TEMPORARY_TIMEOUT = 1000;
    private boolean receiverRegistered;
    private boolean timeoutStarted;
    private final BroadcastReceiver screenOffReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            restoreTimeout(context);
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.O) {
            DroidCommon.turnOffScreen(getBaseContext());
            finish();
            return;
        }

        restoreTimeout(this);
        if (!Settings.System.canWrite(this)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.timeout_permission_title)
                    .setMessage(R.string.timeout_permission_message)
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                    .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                        finish();
                    })
                    .setOnCancelListener(dialog -> finish())
                    .show();
            return;
        }

        try {
            int previous = Settings.System.getInt(getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT);
            SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (!prefs.edit().putInt(ORIGINAL_TIMEOUT, previous).commit()) {
                throw new IllegalStateException("Could not save screen timeout");
            }
            IntentFilter screenEvents = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            screenEvents.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(screenOffReceiver, screenEvents);
            receiverRegistered = true;
            View blackScreen = new View(this);
            blackScreen.setBackgroundColor(Color.BLACK);
            setContentView(blackScreen);
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
            getWindow().setAttributes(attributes);
            if (!Settings.System.putInt(getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT, TEMPORARY_TIMEOUT)) {
                throw new IllegalStateException("Could not set screen timeout");
            }
            timeoutStarted = true;
        } catch (Exception e) {
            Log.e(DroidCommon.TAG, "Could not turn off screen using timeout", e);
            Toast.makeText(this, R.string.timeout_error, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (timeoutStarted) {
            restoreTimeout(this);
            finish();
        }
    }

    static void restoreTimeout(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.contains(ORIGINAL_TIMEOUT) || !Settings.System.canWrite(context)) {
            return;
        }
        try {
            int current = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT);
            if (current != TEMPORARY_TIMEOUT || Settings.System.putInt(context.getContentResolver(),
                    Settings.System.SCREEN_OFF_TIMEOUT, prefs.getInt(ORIGINAL_TIMEOUT, current))) {
                prefs.edit().remove(ORIGINAL_TIMEOUT).commit();
            }
        } catch (Exception e) {
            Log.e(DroidCommon.TAG, "Could not restore screen timeout", e);
        }
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(screenOffReceiver);
            restoreTimeout(this);
        }
        super.onDestroy();
    }
}

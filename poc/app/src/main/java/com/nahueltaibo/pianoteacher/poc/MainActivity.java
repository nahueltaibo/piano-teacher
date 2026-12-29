package com.nahueltaibo.pianoteacher.poc;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

public final class MainActivity extends Activity implements App.Host {
    private App app;
    private MicInput mic;
    private MidiInput midi;
    private PocView view;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        app = new App(this);
        app.deviceInfo = Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        mic = new MicInput(this, app);
        midi = new MidiInput(this, app);
        view = new PocView(this, app);
        setContentView(view);
        if (!allowed()) askForMic();
    }

    @Override protected void onStart() {
        super.onStart();
        midi.start();
        if (allowed()) mic.start();
    }

    @Override protected void onStop() {
        mic.stop();
        midi.stop();
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private boolean allowed() { return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    @Override public void askForMic() {
        if (allowed()) mic.start(); else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }

    @Override public void connectPiano() { midi.retry(); }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (allowed()) mic.start();
        else app.micStatus = "Microphone not allowed. Turn it on in the phone's app settings.";
    }

    @Override public void expect(int[] notes) { mic.expect(notes); }

    @Override public void share(String text) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text + "\nMic: " + app.micStatus);
        startActivity(Intent.createChooser(i, "Share results"));
    }

    @Override public void onBackPressed() { if (!app.back()) super.onBackPressed(); }
}

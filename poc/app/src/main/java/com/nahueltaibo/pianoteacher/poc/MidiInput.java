package com.nahueltaibo.pianoteacher.poc;

import android.content.Context;
import android.media.midi.MidiDevice;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.media.midi.MidiOutputPort;
import android.media.midi.MidiReceiver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/** Connects to a piano plugged in by USB, including one plugged in later. */
final class MidiInput {
    private static final long FALLBACK_MS = 1500;
    private final App app;
    private final MidiManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MidiDevice device;
    private boolean opening;
    private final UsbPiano usb;
    private final Runnable fallback = new Runnable() { public void run() { if (device == null && !opening) usb.start(); } };

    private final MidiManager.DeviceCallback changes = new MidiManager.DeviceCallback() {
        @Override public void onDeviceAdded(MidiDeviceInfo info) { connect(info); }
        @Override public void onDeviceRemoved(MidiDeviceInfo info) {
            if (device != null && device.getInfo().getId() == info.getId()) {
                close();
                app.cableStatus = "Piano unplugged";
                handler.postDelayed(fallback, FALLBACK_MS);
            }
        }
    };

    MidiInput(Context context, App app) {
        this.app = app;
        manager = (MidiManager) context.getSystemService(Context.MIDI_SERVICE);
        usb = new UsbPiano(context, app);
        app.cableStatus = UsbPiano.IDLE;
    }

    void start() {
        if (manager == null) { usb.start(); return; }
        manager.registerDeviceCallback(changes, handler);
        for (MidiDeviceInfo i : manager.getDevices()) connect(i);
        // Android's MIDI service goes first; read the USB port directly only if it finds nothing.
        handler.postDelayed(fallback, FALLBACK_MS);
    }

    void retry() { usb.retry(); }

    void stop() {
        handler.removeCallbacks(fallback);
        usb.stop();
        if (manager == null) return;
        manager.unregisterDeviceCallback(changes);
        close();
        app.cableStatus = UsbPiano.IDLE;
    }

    private void close() {
        app.cableOn = false;
        if (device != null) try { device.close(); } catch (java.io.IOException ignored) { }
        device = null;
    }

    private void connect(final MidiDeviceInfo info) {
        if (device != null || opening || info.getType() != MidiDeviceInfo.TYPE_USB || info.getOutputPortCount() == 0) return;
        usb.stop();
        opening = true;
        manager.openDevice(info, new MidiManager.OnDeviceOpenedListener() {
            @Override public void onDeviceOpened(MidiDevice d) {
                opening = false;
                if (d == null) { app.cableStatus = "Found a USB piano but couldn't open it"; return; }
                device = d;
                Bundle p = info.getProperties();
                String name = p.getString(MidiDeviceInfo.PROPERTY_NAME);
                for (int port = 0; port < info.getOutputPortCount(); port++) {
                    MidiOutputPort out = d.openOutputPort(port);
                    if (out != null) { listen(out); app.cableOn = true; }
                }
                app.cableStatus = app.cableOn ? "Piano connected: " + (name == null ? "MIDI device" : name) : "The USB piano is busy in another app";
            }
        }, handler);
    }

    private void listen(MidiOutputPort out) {
        final MidiParser parser = new MidiParser(new MidiParser.Listener() {
            public void onKey(int midi) {
                double now = System.nanoTime() / 1e9;
                app.heard(new int[]{midi}, true, now, now);
            }
        });
        out.connect(new MidiReceiver() {
            @Override public void onSend(byte[] msg, int offset, int count, long timestamp) { parser.feed(msg, offset, count); }
        });
    }
}

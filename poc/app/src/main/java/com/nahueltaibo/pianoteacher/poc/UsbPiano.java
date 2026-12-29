package com.nahueltaibo.pianoteacher.poc;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.hardware.usb.UsbRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.nio.ByteBuffer;

/** Reads a USB piano without Android's MIDI service, which some systems leave out. */
final class UsbPiano {
    private static final String TAG = "PianoUsb", PERMISSION = "com.nahueltaibo.pianoteacher.poc.USB_PERMISSION";
    static final String IDLE = "No piano on USB";

    private final Context context;
    private final App app;
    private final UsbManager usb;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean started;
    private Reader reader;
    private final PlugState plug = new PlugState();
    private final Runnable open = new Runnable() { public void run() {
        double wait = plug.delay(now());
        if (started && wait == 0) connect(); else if (wait > 0) schedule();
    } };

    private final BroadcastReceiver events = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!started) return;
            UsbDevice d = i.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (PERMISSION.equals(i.getAction())) {
                d = find();
                if (d != null && usb.hasPermission(d)) schedule();
                else if (d != null) fail("Piano found, but USB access was refused");
            } else if (d == null || midi(d) == null) {
                return;
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(i.getAction())) {
                plug.attached(now());
                app.cableRetry = false;
                app.cableStatus = "Piano found. Connecting…";
                schedule();
            } else {
                gone();
            }
        }
    };

    UsbPiano(Context context, App app) {
        this.context = context;
        this.app = app;
        boolean host = context.getPackageManager().hasSystemFeature("android.hardware.usb.host");
        usb = host ? (UsbManager) context.getSystemService(Context.USB_SERVICE) : null;
    }

    void start() {
        if (started) return;
        if (usb == null) { app.cableStatus = "This device can't read a USB piano"; return; }
        started = true;
        IntentFilter f = new IntentFilter(PERMISSION);
        f.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        f.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        register(f);
        app.cableStatus = IDLE;
        if (find() != null) plug.attached(now());
        schedule();
    }

    void stop() {
        if (!started) return;
        started = false;
        context.unregisterReceiver(events);
        handler.removeCallbacks(open);
        close();
        plug.detached();
        app.cableRetry = false;
        app.cableStatus = IDLE;
    }

    void retry() { app.cableRetry = false; schedule(); }

    private static double now() { return SystemClock.elapsedRealtime() / 1000.0; }

    /** Opening a piano that is still being plugged in, or still being closed, upsets some USB drivers. */
    private void schedule() {
        handler.removeCallbacks(open);
        double wait = plug.delay(now());
        if (started && wait >= 0) handler.postDelayed(open, (long) Math.ceil(wait * 1000));
    }

    private void gone() {
        close();
        plug.detached();
        app.cableRetry = false;
        app.cableStatus = "Piano unplugged. Plug it in to reconnect";
        Log.i(TAG, "unplugged");
    }

    /** Opens the piano if there is one, asking for access when needed. */
    private void connect() {
        if (reader != null) return;
        app.cableRetry = false;
        UsbDevice d = find();
        if (d == null) { app.cableStatus = IDLE; return; }
        if (usb.hasPermission(d)) { open(d); return; }
        app.cableStatus = "Piano found. Tap OK to let the app use it";
        // Android fills in the answer, so the intent has to be mutable.
        int flags = Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0;
        Intent answer = new Intent(PERMISSION).setPackage(context.getPackageName());
        usb.requestPermission(d, PendingIntent.getBroadcast(context, 0, answer, flags));
        Log.i(TAG, "asked for access to " + name(d));
    }

    private void open(UsbDevice d) {
        UsbInterface face = midi(d);
        UsbDeviceConnection c = face == null ? null : usb.openDevice(d);
        if (c == null) { fail("Found a USB piano but couldn't open it"); return; }
        // Forced, because the kernel's own audio driver usually holds the piano.
        if (!c.claimInterface(face, true)) { c.close(); fail("The USB piano is busy in another app"); return; }
        UsbRequest r = new UsbRequest();
        if (!r.initialize(c, input(face))) { c.releaseInterface(face); c.close(); fail("Couldn't read from the USB piano"); return; }
        reader = new Reader(c, face, r);
        plug.opened();
        app.cableRetry = false;
        app.cableStatus = "Piano connected: " + name(d);
        app.cableOn = true;
        reader.start();
        Log.i(TAG, "reading " + name(d));
    }

    private void close() {
        app.cableOn = false;
        Reader r = reader;
        reader = null;
        if (r == null) return;
        plug.closing();
        r.end();
    }

    private void fail(String why) {
        app.cableRetry = true;
        app.cableStatus = why;
        Log.w(TAG, why);
    }

    private UsbDevice find() {
        for (UsbDevice d : usb.getDeviceList().values()) if (midi(d) != null) return d;
        return null;
    }

    private static UsbInterface midi(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface f = d.getInterface(i);
            if (f.getInterfaceClass() == UsbConstants.USB_CLASS_AUDIO && f.getInterfaceSubclass() == 3 && input(f) != null) return f;
        }
        return null;
    }

    private static UsbEndpoint input(UsbInterface f) {
        for (int i = 0; i < f.getEndpointCount(); i++) {
            UsbEndpoint e = f.getEndpoint(i);
            boolean stream = e.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK || e.getType() == UsbConstants.USB_ENDPOINT_XFER_INT;
            if (stream && e.getDirection() == UsbConstants.USB_DIR_IN) return e;
        }
        return null;
    }

    private static String name(UsbDevice d) { return d.getProductName() == null ? "USB piano" : d.getProductName().trim(); }

    private void register(IntentFilter f) {
        if (Build.VERSION.SDK_INT < 33) { context.registerReceiver(events, f); return; }
        // Reflection, because build-apk.sh compiles against Android 6, which lacks this overload.
        try {
            Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class)
                .invoke(context, events, f, 4 /* RECEIVER_NOT_EXPORTED */);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private final class Reader extends Thread {
        private final UsbDeviceConnection connection;
        private final UsbInterface face;
        private final UsbRequest request;
        private volatile boolean running = true;

        Reader(UsbDeviceConnection connection, UsbInterface face, UsbRequest request) {
            super("usb-piano");
            this.connection = connection; this.face = face; this.request = request;
            setPriority(MAX_PRIORITY);
        }

        /** Returns at once. Cancels repeatedly, as one cancel can land just before the next read is queued. */
        void end() {
            running = false;
            new Thread("usb-piano-end") {
                @Override public void run() {
                    for (int i = 0; i < 40 && Reader.this.isAlive(); i++) {
                        request.cancel();
                        SystemClock.sleep(50);
                    }
                    if (Reader.this.isAlive()) Log.e(TAG, "the USB read didn't stop");
                }
            }.start();
        }

        @Override public void run() {
            UsbMidiParser parser = new UsbMidiParser(new UsbMidiParser.Listener() {
                public void onKey(int midi, int velocity) {
                    double now = System.nanoTime() / 1e9;
                    app.heard(new int[]{midi}, true, now, now);
                    Log.i(TAG, "on " + midi + " " + Notes.name(midi) + " velocity " + velocity);
                }
                public void onRelease(int midi) { Log.i(TAG, "off " + midi + " " + Notes.name(midi)); }
            });
            int size = request.getEndpoint().getMaxPacketSize();
            ByteBuffer in = ByteBuffer.allocateDirect(size);
            byte[] b = new byte[size];
            try {
                while (running) {
                    in.clear();
                    if (!request.queue(in, size) || connection.requestWait() != request) break;
                    int n = in.position();
                    in.flip();
                    in.get(b, 0, n);
                    if (running) parser.feed(b, n);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "read failed", e);
            } finally {
                request.close();
                connection.releaseInterface(face);
                connection.close();
            }
            handler.post(new Runnable() { public void run() { ended(Reader.this); } });
        }
    }

    private void ended(Reader r) {
        plug.closed();
        Log.i(TAG, "closed");
        if (reader != r) { schedule(); return; }
        reader = null;
        app.cableOn = false;
        if (find() != null) fail("Lost the connection to the piano"); else gone();
    }
}

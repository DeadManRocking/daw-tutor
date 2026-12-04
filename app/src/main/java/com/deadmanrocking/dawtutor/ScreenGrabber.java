package com.deadmanrocking.dawtutor;

import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.DisplayMetrics;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * Keeps one VirtualDisplay alive for the whole session (Android 14+ allows only one per
 * consent) and hands out the latest frame as a JPEG on demand.
 */
final class ScreenGrabber {

    interface StopListener { void onScreenShareStopped(); }

    private static final int TARGET_WIDTH = 720;

    private final MediaProjection projection;
    private final HandlerThread thread = new HandlerThread("screen-grab");
    private final Object lock = new Object();
    private ImageReader reader;
    private VirtualDisplay display;
    private Image latest;
    private byte[] lastJpeg;
    private volatile boolean active;
    private int width, height;

    ScreenGrabber(MediaProjection projection) { this.projection = projection; }

    boolean isActive() { return active; }

    void start(DisplayMetrics real, StopListener stopListener) {
        thread.start();
        Handler h = new Handler(thread.getLooper());

        // Must be registered before createVirtualDisplay on Android 14+.
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {
                active = false;
                release();
                stopListener.onScreenShareStopped();
            }
        }, h);

        int w = Math.min(TARGET_WIDTH, real.widthPixels);
        float scale = w / (float) real.widthPixels;
        width = w;
        height = Math.round(real.heightPixels * scale);
        int dpi = Math.max(120, Math.round(real.densityDpi * scale));

        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(r -> {
            Image img = null;
            try { img = r.acquireLatestImage(); } catch (Throwable ignored) { }
            if (img == null) return;
            synchronized (lock) {
                if (latest != null) latest.close();
                latest = img;
            }
        }, h);

        display = projection.createVirtualDisplay("dawtutor-screen", width, height, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, h);
        active = true;
    }

    /** Latest screen as JPEG, or null if screen sharing is unavailable. */
    byte[] grabJpeg() {
        if (!active) return null;
        synchronized (lock) {
            if (latest == null) return lastJpeg;
            try {
                Image.Plane p = latest.getPlanes()[0];
                ByteBuffer buf = p.getBuffer();
                int pixelStride = p.getPixelStride();
                int rowStride = p.getRowStride();
                int w = latest.getWidth();
                int h = latest.getHeight();
                int padded = rowStride / pixelStride;
                Bitmap bmp = Bitmap.createBitmap(padded, h, Bitmap.Config.ARGB_8888);
                buf.rewind();
                bmp.copyPixelsFromBuffer(buf);
                Bitmap cropped = padded == w ? bmp : Bitmap.createBitmap(bmp, 0, 0, w, h);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                cropped.compress(Bitmap.CompressFormat.JPEG, 72, out);
                if (cropped != bmp) cropped.recycle();
                bmp.recycle();
                lastJpeg = out.toByteArray();
                // Free the frame; a static screen may not deliver a new one soon, so we
                // keep lastJpeg as the fallback.
                latest.close();
                latest = null;
            } catch (Throwable t) {
                return lastJpeg;
            }
            return lastJpeg;
        }
    }

    void release() {
        active = false;
        synchronized (lock) {
            if (latest != null) { latest.close(); latest = null; }
        }
        try { if (display != null) display.release(); } catch (Throwable ignored) { }
        try { if (reader != null) reader.close(); } catch (Throwable ignored) { }
        display = null;
        reader = null;
    }

    void stop() {
        release();
        try { projection.stop(); } catch (Throwable ignored) { }
        thread.quitSafely();
    }
}

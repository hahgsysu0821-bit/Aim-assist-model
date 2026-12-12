package com.cao.quets;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.Display;
import java.util.ArrayList;
import java.util.List;

public class CaoQuetAccessibilityService extends AccessibilityService {
    public static CaoQuetAccessibilityService instance;
    private Handler handler = new Handler(Looper.getMainLooper());
    private PersonChecker personChecker;
    private Bitmap prevSmall;
    private boolean scanning = false;
    private Runnable scanRunnable;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        personChecker = new PersonChecker(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
        stopScan();
    }

    @Override
    public void onDestroy() {
        instance = null;
        stopScan();
        super.onDestroy();
    }

    public static boolean isEnabled() {
        return instance != null;
    }

    public void startScan() {
        if (scanning) return;
        scanning = true;
        scanRunnable = new Runnable() {
            @Override
            public void run() {
                if (!scanning) return;
                takeShot();
                handler.postDelayed(this, 250);
            }
        };
        handler.post(scanRunnable);
    }

    public void stopScan() {
        scanning = false;
        if (scanRunnable != null) handler.removeCallbacks(scanRunnable);
    }

    private void takeShot() {
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult result) {
                    try {
                        Bitmap bmp = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
                        if (bmp != null) {
                            Bitmap copy = bmp.copy(Bitmap.Config.ARGB_8888, false);
                            bmp.recycle();
                            result.getHardwareBuffer().close();
                            onFrame(copy);
                        }
                    } catch (Exception e) {
                    }
                }
                @Override
                public void onFailure(int errorCode) {
                }
            });
        } catch (Exception e) {
        }
    }

    private void onFrame(Bitmap frame) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(frame, 96, 54, true);
            if (prevSmall == null) {
                prevSmall = small;
                frame.recycle();
                return;
            }
            int w = 96;
            int h = 54;
            int minX = w;
            int minY = h;
            int maxX = -1;
            int maxY = -1;
            int changed = 0;
            int[] cur = new int[w * h];
            int[] prev = new int[w * h];
            small.getPixels(cur, 0, w, 0, 0, w, h);
            prevSmall.getPixels(prev, 0, w, 0, 0, w, h);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    int c1 = cur[i];
                    int c2 = prev[i];
                    int dr = Math.abs(((c1 >> 16) & 255) - ((c2 >> 16) & 255));
                    int dg = Math.abs(((c1 >> 8) & 255) - ((c2 >> 8) & 255));
                    int db = Math.abs((c1 & 255) - (c2 & 255));
                    if (dr + dg + db > 90) {
                        changed++;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            prevSmall.recycle();
            prevSmall = small;
            if (changed < 40 || maxX < 0) {
                frame.recycle();
                return;
            }
            float scaleX = (float) frame.getWidth() / w;
            float scaleY = (float) frame.getHeight() / h;
            int cropX = Math.max(0, (int) (minX * scaleX) - 40);
            int cropY = Math.max(0, (int) (minY * scaleY) - 40);
            int cropW = Math.min(frame.getWidth() - cropX, (int) ((maxX - minX + 1) * scaleX) + 80);
            int cropH = Math.min(frame.getHeight() - cropY, (int) ((maxY - minY + 1) * scaleY) + 80);
            if (cropW <= 0 || cropH <= 0) {
                frame.recycle();
                return;
            }
            Bitmap crop = Bitmap.createBitmap(frame, cropX, cropY, cropW, cropH);
            boolean isPerson = personChecker.isPerson(crop);
            crop.recycle();
            if (isPerson) {
                int tapX = cropX + cropW / 2;
                int tapY = cropY + cropH / 2;
                tap(tapX, tapY);
            }
            frame.recycle();
        } catch (Exception e) {
        }
    }

    public void tap(int x, int y) {
        try {
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 80));
            dispatchGesture(builder.build(), null, null);
        } catch (Exception e) {
        }
    }
}

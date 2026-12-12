package com.cao.quets;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.Display;

public class CaoQuetAccessibilityService extends AccessibilityService {
    public static CaoQuetAccessibilityService instance;
    private static final int SCAN_INTERVAL = 8;
    private static final int TAP_COOLDOWN = 35;
    private static final int GESTURE_DURATION = 5;
    private static final int MIN_CHANGED = 3;
    private static final int COLOR_DIFF = 40;
    private static final int CAMERA_CELLS = 20;
    private static final int CAMERA_IGNORE_MS = 120;
    private static final int SW = 96;
    private static final int SH = 54;
    private static final int COLS = 12;
    private static final int ROWS = 7;
    private static final int CELLS = 84;

    private Handler handler = new Handler(Looper.getMainLooper());
    private PersonChecker personChecker;
    private boolean scanning = false;
    private boolean isTakingShot = false;
    private boolean fastMode = true;
    private int lastTapX = -1;
    private int lastTapY = -1;
    private long lastTapTime = 0;
    private int prevFrameW = -1;
    private int prevFrameH = -1;
    private long ignoreUntil = 0;
    private Bitmap smallBmp;
    private Canvas smallCanvas;
    private int[] curBuf = new int[SW * SH];
    private int[] prevBuf = new int[SW * SH];
    private boolean hasPrev = false;
    private int[] cellCount = new int[CELLS];
    private long lastProcMs = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        personChecker = new PersonChecker(this);
        smallBmp = Bitmap.createBitmap(SW, SH, Bitmap.Config.ARGB_8888);
        smallCanvas = new Canvas(smallBmp);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ignoreUntil = System.currentTimeMillis() + 300;
            hasPrev = false;
        }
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

    public void setFastMode(boolean fast) {
        fastMode = fast;
    }

    public void startScan() {
        if (scanning) return;
        scanning = true;
        hasPrev = false;
        prevFrameW = -1;
        prevFrameH = -1;
        lastTapX = -1;
        lastTapY = -1;
        scheduleNext();
    }

    private void scheduleNext() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!scanning) return;
                if (!isTakingShot) takeShot();
                else scheduleNext();
            }
        }, SCAN_INTERVAL);
    }

    public void stopScan() {
        scanning = false;
        handler.removeCallbacksAndMessages(null);
    }

    private void takeShot() {
        try {
            isTakingShot = true;
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult result) {
                    isTakingShot = false;
                    try {
                        Bitmap bmp = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
                        if (bmp != null) {
                            onFrame(bmp);
                            bmp.recycle();
                        }
                        result.getHardwareBuffer().close();
                    } catch (Exception e) {
                    }
                    if (scanning) scheduleNext();
                }
                @Override
                public void onFailure(int errorCode) {
                    isTakingShot = false;
                    if (scanning) scheduleNext();
                }
            });
        } catch (Exception e) {
            isTakingShot = false;
            if (scanning) scheduleNext();
        }
    }

    private void onFrame(Bitmap frame) {
        long t0 = System.nanoTime();
        try {
            if (System.currentTimeMillis() < ignoreUntil) return;
            if (prevFrameW != -1 && (frame.getWidth() != prevFrameW || frame.getHeight() != prevFrameH)) {
                prevFrameW = frame.getWidth();
                prevFrameH = frame.getHeight();
                hasPrev = false;
                ignoreUntil = System.currentTimeMillis() + 300;
                return;
            }
            prevFrameW = frame.getWidth();
            prevFrameH = frame.getHeight();
            smallCanvas.drawBitmap(frame, null, new android.graphics.Rect(0, 0, SW, SH), null);
            smallBmp.getPixels(curBuf, 0, SW, 0, 0, SW, SH);
            if (!hasPrev) {
                int[] tmp = prevBuf;
                prevBuf = curBuf;
                curBuf = tmp;
                hasPrev = true;
                return;
            }
            for (int i = 0; i < CELLS; i++) cellCount[i] = 0;
            int changedTotal = 0;
            int step = lastProcMs > 8 ? 3 : 2;
            for (int y = 0; y < SH; y += step) {
                int rowBase = y * SW;
                int cellRow = y * ROWS / SH;
                for (int x = 0; x < SW; x += step) {
                    int idx = rowBase + x;
                    int c1 = curBuf[idx];
                    int c2 = prevBuf[idx];
                    int dg = ((c1 >> 8) & 255) - ((c2 >> 8) & 255);
                    if (dg < 0) dg = -dg;
                    if (dg <= COLOR_DIFF) continue;
                    changedTotal++;
                    int cell = cellRow * COLS + (x * COLS / SW);
                    cellCount[cell]++;
                    if (changedTotal > 600) break;
                }
                if (changedTotal > 600) break;
            }
            int[] tmp = prevBuf;
            prevBuf = curBuf;
            curBuf = tmp;
            if (changedTotal < MIN_CHANGED) return;
            if (changedTotal > 600) {
                ignoreUntil = System.currentTimeMillis() + CAMERA_IGNORE_MS;
                return;
            }
            int bestCell = -1;
            int bestCount = 0;
            int activeCells = 0;
            for (int i = 0; i < CELLS; i++) {
                int c = cellCount[i];
                if (c >= 2) activeCells++;
                if (c > bestCount) {
                    bestCount = c;
                    bestCell = i;
                }
            }
            if (bestCell < 0 || bestCount < MIN_CHANGED) return;
            if (activeCells >= CAMERA_CELLS) {
                ignoreUntil = System.currentTimeMillis() + CAMERA_IGNORE_MS;
                return;
            }
            int cellCol = bestCell % COLS;
            int cellRow = bestCell / COLS;
            int tapX = (cellCol * SW / COLS + (cellCol + 1) * SW / COLS) / 2;
            int tapY = (cellRow * SH / ROWS + (cellRow + 1) * SH / ROWS) / 2;
            tapX = tapX * prevFrameW / SW;
            tapY = tapY * prevFrameH / SH;
            long now = System.currentTimeMillis();
            if (Math.abs(tapX - lastTapX) < 20 && Math.abs(tapY - lastTapY) < 20 && now - lastTapTime < TAP_COOLDOWN) return;
            if (!fastMode) {
                int cropX = Math.max(0, tapX - 60);
                int cropY = Math.max(0, tapY - 60);
                int cropW = Math.min(prevFrameW - cropX, 120);
                int cropH = Math.min(prevFrameH - cropY, 120);
                if (cropW <= 0 || cropH <= 0) return;
                Bitmap crop = Bitmap.createBitmap(frame, cropX, cropY, cropW, cropH);
                boolean ok = personChecker.isPerson(crop);
                crop.recycle();
                if (!ok) return;
            }
            lastTapX = tapX;
            lastTapY = tapY;
            lastTapTime = now;
            tap(tapX, tapY);
        } catch (Exception e) {
        } finally {
            lastProcMs = (System.nanoTime() - t0) / 1000000;
        }
    }

    public void tap(int x, int y) {
        try {
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, GESTURE_DURATION));
            dispatchGesture(builder.build(), null, null);
        } catch (Exception e) {
        }
    }
}

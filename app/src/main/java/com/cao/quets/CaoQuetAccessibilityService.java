package com.cao.quets;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.Display;

public class CaoQuetAccessibilityService extends AccessibilityService {
    public static CaoQuetAccessibilityService instance;
    private static final int SCAN_INTERVAL = 8;
    private static final int TAP_COOLDOWN = 30;
    private static final int GESTURE_DURATION = 5;
    private static final int MIN_ORANGE = 3;
    private static final int MIN_CHANGED = 2;
    private static final int COLOR_DIFF = 15;
    private static final int SW = 160;
    private static final int SH = 90;
    private static final int COLS = 10;
    private static final int ROWS = 5;
    private static final int CELLS = 50;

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
    private int[] curBuf = new int[SW * SH];
    private int[] prevBuf = new int[SW * SH];
    private boolean hasPrev = false;
    private int[] orangeCount = new int[CELLS];
    private int[] motionCount = new int[CELLS];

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
                            int realW = bmp.getWidth();
                            int realH = bmp.getHeight();
                            Bitmap small = Bitmap.createScaledBitmap(bmp, SW, SH, false);
                            bmp.recycle();
                            onFrame(small, realW, realH);
                            small.recycle();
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

    private void onFrame(Bitmap small, int realW, int realH) {
        try {
            if (prevFrameW != -1 && (realW != prevFrameW || realH != prevFrameH)) {
                hasPrev = false;
            }
            prevFrameW = realW;
            prevFrameH = realH;
            small.getPixels(curBuf, 0, SW, 0, 0, SW, SH);
            if (!hasPrev) {
                System.arraycopy(curBuf, 0, prevBuf, 0, SW * SH);
                hasPrev = true;
                return;
            }
            for (int i = 0; i < CELLS; i++) {
                orangeCount[i] = 0;
                motionCount[i] = 0;
            }
            int orangeTotal = 0;
            int motionTotal = 0;
            int yStart = SH * 20 / 100;
            int yEnd = SH * 78 / 100;
            int xStart = SW * 12 / 100;
            int xEnd = SW * 88 / 100;
            for (int y = yStart; y < yEnd; y += 2) {
                int rowBase = y * SW;
                int cellRow = y * ROWS / SH;
                for (int x = xStart; x < xEnd; x += 2) {
                    int idx = rowBase + x;
                    int c1 = curBuf[idx];
                    int r = (c1 >> 16) & 255;
                    int g = (c1 >> 8) & 255;
                    int b = c1 & 255;
                    int cell = cellRow * COLS + (x * COLS / SW);
                    if (r > 170 && g >= 60 && g <= 180 && b < 110 && (r - g) > 50 && (r - b) > 80) {
                        orangeCount[cell]++;
                        orangeTotal++;
                    }
                    int c2 = prevBuf[idx];
                    int dr = ((c1 >> 16) & 255) - ((c2 >> 16) & 255);
                    if (dr < 0) dr = -dr;
                    int dg = ((c1 >> 8) & 255) - ((c2 >> 8) & 255);
                    if (dg < 0) dg = -dg;
                    if (dr + dg > COLOR_DIFF) {
                        motionCount[cell]++;
                        motionTotal++;
                    }
                }
            }
            System.arraycopy(curBuf, 0, prevBuf, 0, SW * SH);
            int bestCell = -1;
            int bestCount = 0;
            boolean useOrange = orangeTotal >= MIN_ORANGE;
            if (useOrange) {
                for (int i = 0; i < CELLS; i++) {
                    if (orangeCount[i] > bestCount) {
                        bestCount = orangeCount[i];
                        bestCell = i;
                    }
                }
                if (bestCount < MIN_ORANGE) return;
            } else {
                if (motionTotal < MIN_CHANGED) return;
                for (int i = 0; i < CELLS; i++) {
                    if (motionCount[i] > bestCount) {
                        bestCount = motionCount[i];
                        bestCell = i;
                    }
                }
                if (bestCell < 0 || bestCount < MIN_CHANGED) return;
            }
            int cellCol = bestCell % COLS;
            int cellRow = bestCell / COLS;
            int tapX = (cellCol * SW / COLS + (cellCol + 1) * SW / COLS) / 2;
            int tapY = (cellRow * SH / ROWS + (cellRow + 1) * SH / ROWS) / 2;
            tapX = tapX * prevFrameW / SW;
            tapY = tapY * prevFrameH / SH;
            long now = System.currentTimeMillis();
            if (Math.abs(tapX - lastTapX) < 30 && Math.abs(tapY - lastTapY) < 30 && now - lastTapTime < TAP_COOLDOWN) return;
            lastTapX = tapX;
            lastTapY = tapY;
            lastTapTime = now;
            tap(tapX, tapY);
        } catch (Exception e) {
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

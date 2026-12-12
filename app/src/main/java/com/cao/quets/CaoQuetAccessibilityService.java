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
    private static final int MIN_CHANGED = 2;
    private static final int COLOR_DIFF = 15;
    private static final int SW = 160;
    private static final int SH = 90;
    private static final int COLS = 10;
    private static final int ROWS = 5;
    private static final int CELLS = 50;
    public static volatile int debugChanged = 0;
    public static volatile int debugBest = 0;
    public static volatile int debugActive = 0;
    public static volatile String debugReason = "cho";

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
    private int[] cellCount = new int[CELLS];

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
        debugReason = "bat dau";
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
                            if (realW <= 0 || realH <= 0) {
                                debugReason = "anh rong";
                            } else {
                                Bitmap small = Bitmap.createScaledBitmap(bmp, SW, SH, false);
                                bmp.recycle();
                                onFrame(small, realW, realH);
                                small.recycle();
                            }
                        } else {
                            debugReason = "bmp null";
                        }
                        result.getHardwareBuffer().close();
                    } catch (Exception e) {
                        debugReason = "loi shot:" + e.getMessage();
                    }
                    if (scanning) scheduleNext();
                }
                @Override
                public void onFailure(int errorCode) {
                    isTakingShot = false;
                    debugReason = "shot fail:" + errorCode;
                    if (scanning) scheduleNext();
                }
            });
        } catch (Exception e) {
            isTakingShot = false;
            debugReason = "loi take:" + e.getMessage();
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
                debugReason = "frame dau";
                return;
            }
            for (int i = 0; i < CELLS; i++) cellCount[i] = 0;
            int changedTotal = 0;
            for (int y = 0; y < SH; y += 2) {
                int rowBase = y * SW;
                int cellRow = y * ROWS / SH;
                for (int x = 0; x < SW; x += 2) {
                    int idx = rowBase + x;
                    int c1 = curBuf[idx];
                    int c2 = prevBuf[idx];
                    int dr = ((c1 >> 16) & 255) - ((c2 >> 16) & 255);
                    if (dr < 0) dr = -dr;
                    int dg = ((c1 >> 8) & 255) - ((c2 >> 8) & 255);
                    if (dg < 0) dg = -dg;
                    if (dr + dg <= COLOR_DIFF) continue;
                    changedTotal++;
                    int cell = cellRow * COLS + (x * COLS / SW);
                    cellCount[cell]++;
                }
            }
            System.arraycopy(curBuf, 0, prevBuf, 0, SW * SH);
            debugChanged = changedTotal;
            if (changedTotal < MIN_CHANGED) {
                debugReason = "doi it:" + changedTotal;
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
            debugBest = bestCount;
            debugActive = activeCells;
            if (bestCell < 0 || bestCount < MIN_CHANGED) {
                debugReason = "ko co o tot";
                return;
            }
            int cellCol = bestCell % COLS;
            int cellRow = bestCell / COLS;
            int tapX = (cellCol * SW / COLS + (cellCol + 1) * SW / COLS) / 2;
            int tapY = (cellRow * SH / ROWS + (cellRow + 1) * SH / ROWS) / 2;
            tapX = tapX * prevFrameW / SW;
            tapY = tapY * prevFrameH / SH;
            long now = System.currentTimeMillis();
            if (Math.abs(tapX - lastTapX) < 30 && Math.abs(tapY - lastTapY) < 30 && now - lastTapTime < TAP_COOLDOWN) {
                debugReason = "trung cooldown";
                return;
            }
            if (!fastMode) {
                int sx = tapX * SW / prevFrameW;
                int sy = tapY * SH / prevFrameH;
                int cropX = Math.max(0, sx - 40);
                int cropY = Math.max(0, sy - 40);
                int cropW = Math.min(SW - cropX, 80);
                int cropH = Math.min(SH - cropY, 80);
                if (cropW <= 0 || cropH <= 0) return;
                Bitmap crop = Bitmap.createBitmap(small, cropX, cropY, cropW, cropH);
                boolean ok = personChecker.isPerson(crop);
                crop.recycle();
                if (!ok) {
                    debugReason = "model chan";
                    return;
                }
            }
            lastTapX = tapX;
            lastTapY = tapY;
            lastTapTime = now;
            debugReason = "AN " + tapX + "," + tapY + " doi:" + changedTotal;
            tap(tapX, tapY);
        } catch (Exception e) {
            debugReason = "loi frame:" + e.getMessage();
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
            debugReason = "loi tap:" + e.getMessage();
        }
    }
}

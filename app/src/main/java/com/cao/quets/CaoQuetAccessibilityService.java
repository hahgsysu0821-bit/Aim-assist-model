package com.cao.quets;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Point;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public class CaoQuetAccessibilityService extends AccessibilityService {
    public static CaoQuetAccessibilityService instance;
    private static final int SCAN_INTERVAL = 16;
    private static final int TAP_COOLDOWN = 50;
    private static final int GESTURE_DURATION = 12;
    private static final int MIN_ORANGE = 3;
    private static final int MIN_CHANGED = 2;
    private static final int COLOR_DIFF = 15;
    private static final int SW = 160;
    private static final int SH = 90;
    private static final int COLS = 10;
    private static final int ROWS = 5;
    private static final int CELLS = 50;

    private Handler bgHandler;
    private HandlerThread bgThread;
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
    private int[] orangeSumX = new int[CELLS];
    private int[] orangeSumY = new int[CELLS];
    private int[] motionSumX = new int[CELLS];
    private int[] motionSumY = new int[CELLS];
    private int prevCentX = -1;
    private int prevCentY = -1;
    private long prevCentTime = 0;
    private int prevVelX = 0;
    private int prevVelY = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        bgThread = new HandlerThread("caoquet-bg");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());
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
        if (bgThread != null) bgThread.quitSafely();
        super.onDestroy();
    }

    public static boolean isEnabled() {
        return instance != null;
    }

    public void setFastMode(boolean fast) {
        fastMode = fast;
    }

    public void onCaptureFrame(Bitmap small, int dispW, int dispH) {
        if (!scanning) { small.recycle(); return; }
        final Bitmap f = small;
        final int w = dispW;
        final int h = dispH;
        bgHandler.post(new Runnable() {
            @Override public void run() {
                try { onFrame(f, w, h); } finally { f.recycle(); }
            }
        });
    }

    public void startScan() {
        if (scanning) return;
        scanning = true;
        hasPrev = false;
        prevFrameW = -1;
        prevFrameH = -1;
        lastTapX = -1;
        lastTapY = -1;
        prevCentX = -1;
        prevCentY = -1;
        prevVelX = 0;
        prevVelY = 0;
        if (CaptureService.instance == null) takeShot();
    }

    public void stopScan() {
        scanning = false;
        if (bgHandler != null) bgHandler.removeCallbacksAndMessages(null);
    }

    private void scheduleNext() {
        if (!scanning) return;
        if (CaptureService.instance != null) return;
        bgHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!scanning) return;
                if (!isTakingShot) takeShot();
            }
        }, SCAN_INTERVAL);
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
                            int shotW = bmp.getWidth();
                            int shotH = bmp.getHeight();
                            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
                            Display disp = wm.getDefaultDisplay();
                            Point p = new Point();
                            disp.getRealSize(p);
                            int dispW = p.x;
                            int dispH = p.y;
                            int rot = disp.getRotation();
                            Bitmap src = bmp;
                            Bitmap toRecycle = null;
                            boolean shotLand = shotW > shotH;
                            boolean dispLand = dispW > dispH;
                            if (shotLand != dispLand) {
                                Matrix m = new Matrix();
                                if (rot == Display.ROTATION_90) m.postRotate(90);
                                else if (rot == Display.ROTATION_270) m.postRotate(270);
                                else m.postRotate(90);
                                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, shotW, shotH, m, false);
                                src = rotated;
                                toRecycle = rotated;
                            }
                            Bitmap small = Bitmap.createScaledBitmap(src, SW, SH, false);
                            if (toRecycle != null) toRecycle.recycle();
                            bmp.recycle();
                            final Bitmap fSmall = small;
                            final int fW = dispW;
                            final int fH = dispH;
                            bgHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        onFrame(fSmall, fW, fH);
                                    } finally {
                                        fSmall.recycle();
                                    }
                                }
                            });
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
                if (orangeTotal == 0 && motionTotal == 0) { try { FloatService.setStatus("Dang quet... 0 cam, 0 dong"); } catch (Exception e) {} }
            int[] tmp = prevBuf;
                prevBuf = curBuf;
                curBuf = tmp;
                hasPrev = true;
                return;
            }
            for (int i = 0; i < CELLS; i++) {
                orangeCount[i] = 0;
                motionCount[i] = 0;
                orangeSumX[i] = 0;
                orangeSumY[i] = 0;
                motionSumX[i] = 0;
                motionSumY[i] = 0;
            }
            int orangeTotal = 0;
            int motionTotal = 0;
            int yStart = SH * 10 / 100;
            int yEnd = SH * 90 / 100;
            int xStart = SW * 5 / 100;
            int xEnd = SW * 95 / 100;
            for (int y = yStart; y < yEnd; y += 2) {
                int rowBase = y * SW;
                int cellRow = y * ROWS / SH;
                for (int x = xStart; x < xEnd; x += 2) {
                    if (x > SW * 65 / 100 && y > SH * 70 / 100) continue;
                    if (x > SW * 78 / 100 && y < SH * 40 / 100) continue;
                    int idx = rowBase + x;
                    int c1 = curBuf[idx];
                    int r = (c1 >> 16) & 255;
                    int g = (c1 >> 8) & 255;
                    int b = c1 & 255;
                    int cell = cellRow * COLS + (x * COLS / SW);
                    if (r > 170 && g >= 70 && g <= 150 && b < 110 && (r - g) > 50 && (r - b) > 80) {
                        if (!(r > 230 && g > 180)) {
                            orangeCount[cell]++;
                            orangeSumX[cell] += x;
                            orangeSumY[cell] += y;
                            orangeTotal++;
                        }
                    }
                    int c2 = prevBuf[idx];
                    int dr = ((c1 >> 16) & 255) - ((c2 >> 16) & 255);
                    if (dr < 0) dr = -dr;
                    int dg = ((c1 >> 8) & 255) - ((c2 >> 8) & 255);
                    if (dg < 0) dg = -dg;
                    if (dr + dg > COLOR_DIFF) {
                        motionCount[cell]++;
                        motionSumX[cell] += x;
                        motionSumY[cell] += y;
                        motionTotal++;
                    }
                }
            }
            if (orangeTotal == 0 && motionTotal == 0) { try { FloatService.setStatus("Dang quet... 0 cam, 0 dong"); } catch (Exception e) {} }
            int[] tmp = prevBuf;
            prevBuf = curBuf;
            curBuf = tmp;
            int bestCell = -1;
            int bestCount = 0;
            int tapSmallX = -1;
            int tapSmallY = -1;
            boolean useOrange = orangeTotal >= MIN_ORANGE;
            if (useOrange) {
                for (int i = 0; i < CELLS; i++) {
                    if (orangeCount[i] > bestCount) {
                        bestCount = orangeCount[i];
                        bestCell = i;
                    }
                }
                if (bestCount < MIN_ORANGE) return;
                tapSmallX = orangeSumX[bestCell] / bestCount;
                tapSmallY = orangeSumY[bestCell] / bestCount;
            } else {
                if (motionTotal < MIN_CHANGED) return;
                for (int i = 0; i < CELLS; i++) {
                    if (motionCount[i] > bestCount) {
                        bestCount = motionCount[i];
                        bestCell = i;
                    }
                }
                if (bestCell < 0 || bestCount < MIN_CHANGED) return;
                tapSmallX = motionSumX[bestCell] / bestCount;
                tapSmallY = motionSumY[bestCell] / bestCount;
            }
            int tapX = tapSmallX * prevFrameW / SW;
            int tapY = tapSmallY * prevFrameH / SH;
            long now = System.currentTimeMillis();
            if (prevCentX >= 0 && prevCentTime > 0) {
                long dt = now - prevCentTime;
                if (dt > 10 && dt < 300) {
                    int vx = (int) ((tapX - prevCentX) * 1000L / dt);
                    int vy = (int) ((tapY - prevCentY) * 1000L / dt);
                    if (Math.abs(vx) < 800 && Math.abs(vy) < 800) {
                        if ((vx * prevVelX >= 0 && vy * prevVelY >= 0) || prevVelX == 0) {
                            int px = (int) (vx * 0.08f);
                            int py = (int) (vy * 0.08f);
                            if (px > 40) px = 40;
                            if (px < -40) px = -40;
                            if (py > 40) py = 40;
                            if (py < -40) py = -40;
                            tapX += px;
                            tapY += py;
                        }
                        prevVelX = vx;
                        prevVelY = vy;
                    }
                }
            }
            prevCentX = tapX;
            prevCentY = tapY;
            prevCentTime = now;
            if (tapX < 0) tapX = 0;
            if (tapY < 0) tapY = 0;
            if (tapX >= prevFrameW) tapX = prevFrameW - 1;
            if (tapY >= prevFrameH) tapY = prevFrameH - 1;
            if (Math.abs(tapX - lastTapX) < 20 && Math.abs(tapY - lastTapY) < 20 && now - lastTapTime < TAP_COOLDOWN) return;
            try { FloatService.setStatus("Thay cam: " + orangeTotal + " diem, an " + tapX + "," + tapY); } catch (Exception e) {}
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

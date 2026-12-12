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
    private Handler handler = new Handler(Looper.getMainLooper());
    private PersonChecker personChecker;
    private Bitmap prevSmall;
    private boolean scanning = false;
    private Runnable scanRunnable;
    private int lastTapX = -1;
    private int lastTapY = -1;
    private long lastTapTime = 0;
    private int prevCenterX = -1;
    private int prevCenterY = -1;
    private int prevVelX = 0;
    private int prevVelY = 0;
    private boolean fastMode = true;
    private int prevFrameW = -1;
    private int prevFrameH = -1;
    private long ignoreUntil = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        personChecker = new PersonChecker(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            ignoreUntil = System.currentTimeMillis() + 600;
            prevSmall = null;
            prevCenterX = -1;
            prevCenterY = -1;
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
        prevSmall = null;
        prevCenterX = -1;
        prevCenterY = -1;
        prevFrameW = -1;
        prevFrameH = -1;
        scanRunnable = new Runnable() {
            @Override
            public void run() {
                if (!scanning) return;
                takeShot();
                handler.postDelayed(this, 60);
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
            if (System.currentTimeMillis() < ignoreUntil) {
                frame.recycle();
                return;
            }
            if (prevFrameW != -1 && (frame.getWidth() != prevFrameW || frame.getHeight() != prevFrameH)) {
                prevFrameW = frame.getWidth();
                prevFrameH = frame.getHeight();
                if (prevSmall != null) {
                    prevSmall.recycle();
                    prevSmall = null;
                }
                prevCenterX = -1;
                prevCenterY = -1;
                ignoreUntil = System.currentTimeMillis() + 600;
                frame.recycle();
                return;
            }
            prevFrameW = frame.getWidth();
            prevFrameH = frame.getHeight();
            Bitmap small = Bitmap.createScaledBitmap(frame, 160, 90, false);
            if (prevSmall == null) {
                prevSmall = small;
                frame.recycle();
                return;
            }
            int w = 160;
            int h = 90;
            int minX = w;
            int minY = h;
            int maxX = -1;
            int maxY = -1;
            int changed = 0;
            int[] cur = new int[w * h];
            int[] prev = new int[w * h];
            small.getPixels(cur, 0, w, 0, 0, w, h);
            prevSmall.getPixels(prev, 0, w, 0, 0, w, h);
            int cols = 8;
            int rows = 4;
            int[][] cellChanged = new int[rows][cols];
            int[][] cellTotal = new int[rows][cols];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    int c1 = cur[i];
                    int c2 = prev[i];
                    int dr = Math.abs(((c1 >> 16) & 255) - ((c2 >> 16) & 255));
                    int dg = Math.abs(((c1 >> 8) & 255) - ((c2 >> 8) & 255));
                    int db = Math.abs((c1 & 255) - (c2 & 255));
                    int cy = Math.min(rows - 1, y * rows / h);
                    int cx = Math.min(cols - 1, x * cols / w);
                    cellTotal[cy][cx]++;
                    if (dr + dg + db > 70) {
                        changed++;
                        cellChanged[cy][cx]++;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            prevSmall.recycle();
            prevSmall = small;
            if (changed < 12 || maxX < 0) {
                frame.recycle();
                return;
            }
            int total = w * h;
            if (changed > total * 0.45) {
                prevCenterX = -1;
                prevCenterY = -1;
                ignoreUntil = System.currentTimeMillis() + 500;
                frame.recycle();
                return;
            }
            int activeCells = 0;
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    if (cellTotal[r][c] > 0 && cellChanged[r][c] * 100 / cellTotal[r][c] > 25) {
                        activeCells++;
                    }
                }
            }
            if (activeCells >= 7) {
                prevCenterX = -1;
                prevCenterY = -1;
                ignoreUntil = System.currentTimeMillis() + 300;
                frame.recycle();
                return;
            }
            int boxW = maxX - minX + 1;
            int boxH = maxY - minY + 1;
            if (boxW > w * 0.8 && boxH > h * 0.8) {
                prevCenterX = -1;
                prevCenterY = -1;
                ignoreUntil = System.currentTimeMillis() + 500;
                frame.recycle();
                return;
            }
            float scaleX = (float) frame.getWidth() / w;
            float scaleY = (float) frame.getHeight() / h;
            int cropX = Math.max(0, (int) (minX * scaleX) - 20);
            int cropY = Math.max(0, (int) (minY * scaleY) - 20);
            int cropW = Math.min(frame.getWidth() - cropX, (int) ((maxX - minX + 1) * scaleX) + 40);
            int cropH = Math.min(frame.getHeight() - cropY, (int) ((maxY - minY + 1) * scaleY) + 40);
            if (cropW <= 0 || cropH <= 0) {
                frame.recycle();
                return;
            }
            if (cropW > frame.getWidth() * 0.7 && cropH > frame.getHeight() * 0.7) {
                frame.recycle();
                return;
            }
            int centerX = cropX + cropW / 2;
            int centerY = cropY + cropH / 2;
            int velX = 0;
            int velY = 0;
            if (prevCenterX != -1) {
                velX = centerX - prevCenterX;
                velY = centerY - prevCenterY;
                velX = (velX + prevVelX) / 2;
                velY = (velY + prevVelY) / 2;
            }
            prevCenterX = centerX;
            prevCenterY = centerY;
            prevVelX = velX;
            prevVelY = velY;
            int predictX = centerX + (int) (velX * 1.8f);
            int predictY = centerY + (int) (velY * 1.8f);
            predictX = Math.max(0, Math.min(frame.getWidth() - 1, predictX));
            predictY = Math.max(0, Math.min(frame.getHeight() - 1, predictY));
            long now = System.currentTimeMillis();
            if (Math.abs(predictX - lastTapX) < 30 && Math.abs(predictY - lastTapY) < 30 && now - lastTapTime < 200) {
                frame.recycle();
                return;
            }
            boolean shouldTap = false;
            if (fastMode) {
                if (cropW < 80 && cropH < 80) {
                    shouldTap = true;
                } else {
                    Bitmap crop = Bitmap.createBitmap(frame, cropX, cropY, cropW, cropH);
                    shouldTap = personChecker.isPersonFast(crop);
                    crop.recycle();
                }
            } else {
                Bitmap crop = Bitmap.createBitmap(frame, cropX, cropY, cropW, cropH);
                shouldTap = personChecker.isPerson(crop);
                crop.recycle();
            }
            frame.recycle();
            if (shouldTap) {
                lastTapX = predictX;
                lastTapY = predictY;
                lastTapTime = now;
                tap(predictX, predictY);
            }
        } catch (Exception e) {
        }
    }

    public void tap(int x, int y) {
        try {
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription.Builder builder = new GestureDescription.Builder();
            builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 30));
            dispatchGesture(builder.build(), null, null);
        } catch (Exception e) {
        }
    }
}

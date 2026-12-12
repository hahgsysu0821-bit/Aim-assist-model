package com.cao.quets;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.nio.ByteBuffer;

public class CaptureService extends Service {
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread thread;
    private Handler handler;
    private Detector detector = new Detector();
    private PersonChecker personChecker;
    private boolean enabled = false;
    private long lastProcess = 0;
    private long lastTap = 0;
    private long lastNoTarget = 0;
    private int realW;
    private int realH;
    private int smallW = 270;
    private int smallH = 480;
    private BroadcastReceiver receiver;

    @Override
    public void onCreate() {
        super.onCreate();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        realW = dm.widthPixels;
        realH = dm.heightPixels;
        float ratio = (float) realH / (float) realW;
        smallH = (int) (smallW * ratio);
        if (smallH <= 0) {
            smallH = 480;
        }
        thread = new HandlerThread("CaptureThread");
        thread.start();
        handler = new Handler(thread.getLooper());
        personChecker = new PersonChecker(this);
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if ("com.cao.quets.TOGGLE".equals(intent.getAction())) {
                    enabled = intent.getBooleanExtra("enabled", false);
                }
                if ("com.cao.quets.MODE".equals(intent.getAction())) {
                    detector.setOnlyPerson(intent.getBooleanExtra("onlyPerson", true));
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction("com.cao.quets.TOGGLE");
        filter.addAction("com.cao.quets.MODE");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String channelId = "cao_quet_capture";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(channelId, "Cao Quet Capture", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(channel);
            Notification noti = new Notification.Builder(this, channelId).setContentTitle("Cao Quet").setContentText("Dang quay man hinh de quet").setSmallIcon(android.R.drawable.ic_dialog_info).build();
            startForeground(1, noti);
        }
        if (intent != null && intent.hasExtra("resultCode")) {
            int resultCode = intent.getIntExtra("resultCode", 0);
            Intent data = intent.getParcelableExtra("data");
            MediaProjectionManager pm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = pm.getMediaProjection(resultCode, data);
            imageReader = ImageReader.newInstance(smallW, smallH, android.graphics.PixelFormat.RGBA_8888, 2);
            imageReader.setOnImageAvailableListener(reader -> {
                long now = System.currentTimeMillis();
                if (!enabled) {
                    return;
                }
                if (now - lastProcess < 100) {
                    return;
                }
                lastProcess = now;
                Image image = null;
                try {
                    image = reader.acquireLatestImage();
                    if (image == null) {
                        return;
                    }
                    Image.Plane[] planes = image.getPlanes();
                    ByteBuffer buffer = planes[0].getBuffer();
                    int pixelStride = planes[0].getPixelStride();
                    int rowStride = planes[0].getRowStride();
                    int rowPadding = rowStride - pixelStride * smallW;
                    int bmpW = smallW + rowPadding / pixelStride;
                    Bitmap bmp = Bitmap.createBitmap(bmpW, smallH, Bitmap.Config.ARGB_8888);
                    bmp.copyPixelsFromBuffer(buffer);
                    Bitmap cropped = Bitmap.createBitmap(bmp, 0, 0, smallW, smallH);
                    bmp.recycle();
                    int[] target = detector.detect(cropped);
                    if (target != null) {
                        int cropSize = 120;
                        int left = Math.max(0, target[0] - cropSize / 2);
                        int top = Math.max(0, target[1] - cropSize / 2);
                        int right = Math.min(smallW, left + cropSize);
                        int bottom = Math.min(smallH, top + cropSize);
                        Bitmap crop = Bitmap.createBitmap(cropped, left, top, right - left, bottom - top);
                        boolean ok = personChecker.isPerson(crop);
                        crop.recycle();
                        cropped.recycle();
                        if (!ok) {
                            return;
                        }
                        if (now - lastTap < 700) {
                            return;
                        }
                        lastTap = now;
                        lastNoTarget = now;
                        int realX = target[0] * realW / smallW;
                        int realY = target[1] * realH / smallH;
                        Intent tap = new Intent("com.cao.quets.TAP");
                        tap.putExtra("x", realX);
                        tap.putExtra("y", realY);
                        sendBroadcast(tap);
                    } else {
                        cropped.recycle();
                        if (now - lastNoTarget > 1200) {
                            lastNoTarget = now;
                            Intent swipe = new Intent("com.cao.quets.SWIPE");
                            sendBroadcast(swipe);
                        }
                    }
                } catch (Exception e) {
                } finally {
                    if (image != null) {
                        image.close();
                    }
                }
            }, handler);
            virtualDisplay = projection.createVirtualDisplay("CaoQuet", smallW, smallH, 1, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, null);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(receiver);
        } catch (Exception e) {
        }
        if (virtualDisplay != null) {
            virtualDisplay.release();
        }
        if (projection != null) {
            projection.stop();
        }
        if (thread != null) {
            thread.quitSafely();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

package com.cao.quets;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.graphics.PixelFormat;
import android.graphics.Point;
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
import android.view.Display;
import android.view.WindowManager;
import androidx.core.app.NotificationCompat;
import java.nio.ByteBuffer;

public class CaptureService extends Service {
    public static CaptureService instance;
    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread bgThread;
    private Handler bgHandler;
    private boolean running = false;
    private long lastTime = 0;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        try {
            String channelId = "caoquet_capture";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(channelId, "CaoQuet Quay", NotificationManager.IMPORTANCE_LOW);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.createNotificationChannel(channel);
            }
            Notification notification = new NotificationCompat.Builder(this, channelId)
                    .setContentTitle("CaoQuet dang quay man hinh")
                    .setContentText("De quet game")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
            startForeground(2, notification);
        } catch (Exception e) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;
        int code = intent.getIntExtra("code", -1);
        Intent data = intent.getParcelableExtra("data");
        if (code == -1 || data == null) {
            if (MainActivity.captureResultCode != -1 && MainActivity.captureData != null) {
                code = MainActivity.captureResultCode;
                data = MainActivity.captureData;
            } else {
                return START_STICKY;
            }
        }
        startCapture(code, data);
        return START_STICKY;
    }

    private void startCapture(int code, Intent data) {
        if (running) return;
        try {
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mgr.getMediaProjection(code, data);
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            Display disp = wm.getDefaultDisplay();
            Point p = new Point();
            disp.getRealSize(p);
            int dispW = p.x;
            int dispH = p.y;
            int vw = dispW > dispH ? 480 : 270;
            int vh = dispW > dispH ? 270 : 480;
            bgThread = new HandlerThread("capture-bg");
            bgThread.start();
            bgHandler = new Handler(bgThread.getLooper());
            imageReader = ImageReader.newInstance(vw, vh, PixelFormat.RGBA_8888, 2);
            imageReader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader reader) {
                    Image img = null;
                    try {
                        img = reader.acquireLatestImage();
                        if (img == null) return;
                        long now = System.currentTimeMillis();
                        if (now - lastTime < 16) return;
                        lastTime = now;
                        Image.Plane[] planes = img.getPlanes();
                        ByteBuffer buf = planes[0].getBuffer();
                        int pixelStride = planes[0].getPixelStride();
                        int rowStride = planes[0].getRowStride();
                        int rowPadding = rowStride - pixelStride * vw;
                        Bitmap bmp = Bitmap.createBitmap(vw + rowPadding / pixelStride, vh, Bitmap.Config.ARGB_8888);
                        bmp.copyPixelsFromBuffer(buf);
                        Bitmap small = Bitmap.createScaledBitmap(bmp, 160, 90, false);
                        bmp.recycle();
                        if (vw != 160 || vh != 90) {
                            Bitmap crop = Bitmap.createBitmap(small, 0, 0, 160, 90);
                            small.recycle();
                            small = crop;
                        }
                        if (CaoQuetAccessibilityService.instance != null) {
                            CaoQuetAccessibilityService.instance.onCaptureFrame(small, dispW, dispH);
                        } else {
                            small.recycle();
                        }
                    } catch (Exception e) {
                    } finally {
                        if (img != null) img.close();
                    }
                }
            }, bgHandler);
            virtualDisplay = projection.createVirtualDisplay("caoquet", vw, vh, 160, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, imageReader.getSurface(), null, null);
            running = true;
        } catch (Exception e) {
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (virtualDisplay != null) virtualDisplay.release();
            if (imageReader != null) imageReader.close();
            if (projection != null) projection.stop();
            if (bgThread != null) bgThread.quitSafely();
        } catch (Exception e) {
        }
        instance = null;
        super.onDestroy();
    }
}

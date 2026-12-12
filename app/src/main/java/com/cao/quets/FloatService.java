package com.cao.quets;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.app.NotificationCompat;

public class FloatService extends Service {
    private WindowManager windowManager;
    private View floatView;
    private WindowManager.LayoutParams params;
    private boolean isRunning = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            String channelId = "caoquet_float";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(channelId, "CaoQuet Menu", NotificationManager.IMPORTANCE_LOW);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.createNotificationChannel(channel);
            }
            Notification notification = new NotificationCompat.Builder(this, channelId)
                    .setContentTitle("CaoQuet dang chay")
                    .setContentText("Menu noi dang hien")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .build();
            startForeground(1, notification);
        } catch (Exception e) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (floatView == null) {
            showFloatMenu();
        }
        return START_STICKY;
    }

    private void showFloatMenu() {
        try {
            windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (windowManager == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
                stopSelf();
                return;
            }
            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setBackgroundColor(0xCC222222);
            layout.setPadding(20, 20, 20, 20);

            TextView title = new TextView(this);
            title.setText("CAOQUET");
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(16);
            title.setGravity(Gravity.CENTER);
            layout.addView(title);

            TextView status = new TextView(this);
            status.setText("Dang tat");
            status.setTextColor(0xFFFFFFFF);
            status.setGravity(Gravity.CENTER);
            layout.addView(status);

            Button btnToggle = new Button(this);
            btnToggle.setText("Bat");
            btnToggle.setOnClickListener(v -> {
                if (!isRunning) {
                    isRunning = true;
                    btnToggle.setText("Tat");
                    status.setText("Dang quet");
                } else {
                    isRunning = false;
                    btnToggle.setText("Bat");
                    status.setText("Dang tat");
                }
            });
            layout.addView(btnToggle);

            Button btnClose = new Button(this);
            btnClose.setText("Dong");
            btnClose.setOnClickListener(v -> {
                removeFloatMenu();
                stopSelf();
            });
            layout.addView(btnClose);

            int type;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            } else {
                type = WindowManager.LayoutParams.TYPE_PHONE;
            }
            params = new WindowManager.LayoutParams(
                    420,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 100;
            params.y = 200;

            layout.setOnTouchListener(new View.OnTouchListener() {
                private int lastX;
                private int lastY;
                private int downX;
                private int downY;
                private long downTime;

                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            downX = (int) event.getRawX();
                            downY = (int) event.getRawY();
                            lastX = downX;
                            lastY = downY;
                            downTime = System.currentTimeMillis();
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            int dx = (int) event.getRawX() - lastX;
                            int dy = (int) event.getRawY() - lastY;
                            params.x += dx;
                            params.y += dy;
                            lastX = (int) event.getRawX();
                            lastY = (int) event.getRawY();
                            try {
                                windowManager.updateViewLayout(floatView, params);
                            } catch (Exception e) {
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            long upTime = System.currentTimeMillis();
                            int moveX = Math.abs((int) event.getRawX() - downX);
                            int moveY = Math.abs((int) event.getRawY() - downY);
                            if (moveX < 10 && moveY < 10 && (upTime - downTime) < 300) {
                                return false;
                            }
                            return true;
                    }
                    return false;
                }
            });

            floatView = layout;
            windowManager.addView(floatView, params);
        } catch (Exception e) {
            stopSelf();
        }
    }

    private void removeFloatMenu() {
        try {
            if (floatView != null && windowManager != null) {
                windowManager.removeView(floatView);
                floatView = null;
            }
        } catch (Exception e) {
        }
    }

    @Override
    public void onDestroy() {
        removeFloatMenu();
        super.onDestroy();
    }
}

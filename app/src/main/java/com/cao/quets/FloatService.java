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

public class FloatService extends Service {
    private WindowManager wm;
    private View floatView;
    private WindowManager.LayoutParams params;
    private boolean scanning = false;
    private boolean onlyPerson = true;
    private TextView txtStatus;
    private Button btnPower;
    private Button btnMode;

    @Override
    public void onCreate() {
        super.onCreate();
        String channelId = "cao_quet_float";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(channelId, "Cao Quet", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(channel);
            Notification noti = new Notification.Builder(this, channelId).setContentTitle("Cao Quet").setContentText("Menu noi dang chay").setSmallIcon(android.R.drawable.ic_dialog_info).build();
            startForeground(2, noti);
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xCC000000);
        layout.setPadding(16, 16, 16, 16);
        txtStatus = new TextView(this);
        txtStatus.setText("TAT - Che do: NGUOI");
        txtStatus.setTextColor(0xFFFFFFFF);
        btnPower = new Button(this);
        btnPower.setText("BAT QUET");
        btnMode = new Button(this);
        btnMode.setText("Doi che do: NGUOI / TAT CA");
        layout.addView(txtStatus);
        layout.addView(btnPower);
        layout.addView(btnMode);
        floatView = layout;
        params = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 100;
        params.y = 300;
        wm.addView(floatView, params);
        btnPower.setOnClickListener(v -> {
            scanning = !scanning;
            if (scanning) {
                btnPower.setText("TAT QUET");
                txtStatus.setText("BAT - Che do: " + (onlyPerson ? "NGUOI" : "TAT CA"));
            } else {
                btnPower.setText("BAT QUET");
                txtStatus.setText("TAT - Che do: " + (onlyPerson ? "NGUOI" : "TAT CA"));
            }
            Intent it = new Intent("com.cao.quets.TOGGLE");
            it.putExtra("enabled", scanning);
            sendBroadcast(it);
        });
        btnMode.setOnClickListener(v -> {
            onlyPerson = !onlyPerson;
            txtStatus.setText((scanning ? "BAT" : "TAT") + " - Che do: " + (onlyPerson ? "NGUOI" : "TAT CA"));
            Intent it = new Intent("com.cao.quets.MODE");
            it.putExtra("onlyPerson", onlyPerson);
            sendBroadcast(it);
        });
        floatView.setOnTouchListener(new View.OnTouchListener() {
            private int initX;
            private int initY;
            private float initTouchX;
            private float initTouchY;
            private boolean moved = false;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    initX = params.x;
                    initY = params.y;
                    initTouchX = event.getRawX();
                    initTouchY = event.getRawY();
                    moved = false;
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    int dx = (int) (event.getRawX() - initTouchX);
                    int dy = (int) (event.getRawY() - initTouchY);
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        moved = true;
                    }
                    params.x = initX + dx;
                    params.y = initY + dy;
                    wm.updateViewLayout(floatView, params);
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    return moved;
                }
                return false;
            }
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (floatView != null) {
            wm.removeView(floatView);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

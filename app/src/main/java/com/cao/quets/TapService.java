package com.cao.quets;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public class TapService extends AccessibilityService {
    private BroadcastReceiver receiver;
    private int screenW;
    private int screenH;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if ("com.cao.quets.TAP".equals(action)) {
                    int x = intent.getIntExtra("x", -1);
                    int y = intent.getIntExtra("y", -1);
                    if (x >= 0 && y >= 0) {
                        doTap(x, y);
                    }
                } else if ("com.cao.quets.SWIPE".equals(action)) {
                    doSwipe();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction("com.cao.quets.TAP");
        filter.addAction("com.cao.quets.SWIPE");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
    }

    private void doTap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 60));
        dispatchGesture(builder.build(), null, null);
    }

    private void doSwipe() {
        Path path = new Path();
        path.moveTo((int) (screenW * 0.7f), (int) (screenH * 0.5f));
        path.lineTo((int) (screenW * 0.3f), (int) (screenH * 0.5f));
        GestureDescription.Builder builder = new GestureDescription.Builder();
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0, 220));
        dispatchGesture(builder.build(), null, null);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(receiver);
        } catch (Exception e) {
        }
    }
}

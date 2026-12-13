package com.cao.quets;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_OVERLAY = 1001;
    private static final int REQ_CAPTURE = 1002;
    public static int captureResultCode = -1;
    public static Intent captureData = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);
        Button btnCapture = new Button(this);
        btnCapture.setText("1. Cap quyen quay man hinh");
        btnCapture.setOnClickListener(v -> {
            MediaProjectionManager mgr = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE);
        });
        layout.addView(btnCapture);
        Button btnShow = new Button(this);
        btnShow.setText("2. Hien menu noi");
        btnShow.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                startActivityForResult(intent, REQ_OVERLAY);
                Toast.makeText(this, "Cap quyen hien thi tren ung dung khac roi an lai", Toast.LENGTH_LONG).show();
                return;
            }
            startFloatService();
        });
        Button btnHide = new Button(this);
        btnHide.setText("An menu noi");
        btnHide.setOnClickListener(v -> {
            stopService(new Intent(this, FloatService.class));
            stopService(new Intent(this, CaptureService.class));
        });
        layout.addView(btnShow);
        layout.addView(btnHide);
        setContentView(layout);
    }

    private void startFloatService() {
        try {
            Intent intent = new Intent(this, FloatService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
            if (captureResultCode != -1 && captureData != null) {
                Intent cap = new Intent(this, CaptureService.class);
                cap.putExtra("code", captureResultCode);
                cap.putExtra("data", captureData);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(cap);
                } else {
                    startService(cap);
                }
            } else {
                Toast.makeText(this, "Chua cap quyen quay man hinh, bam nut 1 truoc", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Khong mo duoc menu: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                captureResultCode = resultCode;
                captureData = data;
                Toast.makeText(this, "Da cap quyen quay man hinh, bam nut 2", Toast.LENGTH_LONG).show();
                startFloatService();
            } else {
                Toast.makeText(this, "Chua cap quyen quay man hinh, game se khong quet duoc", Toast.LENGTH_LONG).show();
            }
        }
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                startFloatService();
            } else {
                Toast.makeText(this, "Chua cap quyen overlay", Toast.LENGTH_SHORT).show();
            }
        }
    }
}

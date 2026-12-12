package com.cao.quets;

import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_OVERLAY = 1002;
    private MediaProjectionManager projectionManager;
    private LinearLayout layout;
    private Button btnOverlay;
    private Button btnAccess;
    private Button btnCapture;
    private Button btnFloat;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);
        btnOverlay = new Button(this);
        btnOverlay.setText("1. Cap quyen hien thi tren ung dung khac");
        btnAccess = new Button(this);
        btnAccess.setText("2. Bat Ho tro tiep can - Cao Quet");
        btnCapture = new Button(this);
        btnCapture.setText("3. Cap quyen quay man hinh");
        btnFloat = new Button(this);
        btnFloat.setText("4. Hien menu noi");
        layout.addView(btnOverlay);
        layout.addView(btnAccess);
        layout.addView(btnCapture);
        layout.addView(btnFloat);
        setContentView(layout);
        projectionManager = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        btnOverlay.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                Intent it = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
                startActivityForResult(it, REQ_OVERLAY);
            } else {
                Toast.makeText(this, "Da cap quyen overlay", Toast.LENGTH_SHORT).show();
            }
        });
        btnAccess.setOnClickListener(v -> {
            Intent it = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(it);
        });
        btnCapture.setOnClickListener(v -> {
            Intent it = projectionManager.createScreenCaptureIntent();
            startActivityForResult(it, REQ_CAPTURE);
        });
        btnFloat.setOnClickListener(v -> {
            Intent it = new Intent(this, FloatService.class);
            startForegroundService(it);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null) {
            Intent it = new Intent(this, CaptureService.class);
            it.putExtra("resultCode", resultCode);
            it.putExtra("data", data);
            startForegroundService(it);
            Intent fit = new Intent(this, FloatService.class);
            startForegroundService(fit);
            Toast.makeText(this, "Da bat quay man hinh", Toast.LENGTH_SHORT).show();
        }
        if (requestCode == REQ_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Da cap quyen overlay", Toast.LENGTH_SHORT).show();
            }
        }
    }
}

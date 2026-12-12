package com.cao.quets;

import android.content.Intent;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);
        Button btnShow = new Button(this);
        btnShow.setText("Hien menu noi");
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
        btnHide.setOnClickListener(v -> stopService(new Intent(this, FloatService.class)));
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
        } catch (Exception e) {
            Toast.makeText(this, "Khong mo duoc menu: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                startFloatService();
            } else {
                Toast.makeText(this, "Chua cap quyen overlay", Toast.LENGTH_SHORT).show();
            }
        }
    }
}

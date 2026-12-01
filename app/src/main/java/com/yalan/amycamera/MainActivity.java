package com.yalan.amycamera;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {

    private static final int CAMERA_REQ_CODE = 2026;
    private TextView statusLabel;
    private Button openSettingsButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER);
        container.setBackgroundColor(Color.parseColor("#0F1115"));
        container.setPadding(48, 48, 48, 48);

        statusLabel = new TextView(this);
        statusLabel.setText("جاري التحقق من إذن الكاميرا...");
        statusLabel.setTextColor(Color.WHITE);
        statusLabel.setTextSize(18f);
        statusLabel.setGravity(Gravity.CENTER);

        openSettingsButton = new Button(this);
        openSettingsButton.setText("فتح إعدادات التطبيق");
        openSettingsButton.setAllCaps(false);
        openSettingsButton.setOnClickListener(v -> openAppSettings());

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnParams.topMargin = 32;

        container.addView(statusLabel);
        container.addView(openSettingsButton, btnParams);
        setContentView(container);

        checkAndRequestCameraPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionStatus();
    }

    private void checkAndRequestCameraPermission() {
        if (hasCameraPermission()) {
            showCameraAllowed();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_REQ_CODE);
        }
    }

    private void refreshPermissionStatus() {
        if (hasCameraPermission()) {
            showCameraAllowed();
        } else {
            showCameraDenied();
        }
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void showCameraAllowed() {
        statusLabel.setText("تم منح إذن الكاميرا بنجاح\nجاهزون لخطوة المعاينة الحية");
    }

    private void showCameraDenied() {
        statusLabel.setText("لم يتم منح إذن الكاميرا\nفعّلي الإذن من إعدادات التطبيق");
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_REQ_CODE) {
            refreshPermissionStatus();
        }
    }
}

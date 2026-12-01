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

    private static final int REQ_CAMERA = 1001;
    private TextView infoView;
    private Button settingsBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(Color.parseColor("#101216"));
        layout.setPadding(48, 48, 48, 48);

        infoView = new TextView(this);
        infoView.setText("Amy Camera - جاهز لفحص الكاميرا");
        infoView.setTextColor(Color.WHITE);
        infoView.setTextSize(18f);
        infoView.setGravity(Gravity.CENTER);

        settingsBtn = new Button(this);
        settingsBtn.setText("فتح إعدادات التطبيق");
        settingsBtn.setAllCaps(false);
        settingsBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            Uri uri = Uri.fromParts("package", getPackageName(), null);
            intent.setData(uri);
            startActivity(intent);
        });

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnParams.topMargin = 32;

        layout.addView(infoView);
        layout.addView(settingsBtn, btnParams);
        setContentView(layout);

        verifyCameraPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showReadyState();
        }
    }

    private void verifyCameraPermission() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showReadyState();
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }
    }

    private void showReadyState() {
        infoView.setText("تم تفعيل إذن الكاميرا بنجاح\nجاهزون للخطوة التالية: المعاينة الحية");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAMERA) {
            if (grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showReadyState();
            } else {
                infoView.setText("لم يتم منح إذن الكاميرا\nفعّلي الإذن من إعدادات التطبيق");
            }
        }
    }
}

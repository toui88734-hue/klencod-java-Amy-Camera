package com.yalan.amycamera;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int CAMERA_REQ_CODE = 2026;

    private FrameLayout rootLayout;
    private TextureView textureView;
    private TextView statusBadge;
    private Button shutterButton;
    private Button switchCameraButton;

    private CameraManager cameraManager;
    private String[] cameraIdsList = new String[0];
    private int currentCameraIndex = 0;
    private String cameraId;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private CaptureRequest.Builder previewRequestBuilder;
    private ImageReader imageReader;
    private Size previewSize;

    private HandlerThread backgroundThread;
    private Handler backgroundHandler;
    private boolean isCapturing = false;

    private float currentZoom = 1.0f;
    private float minZoom = 0.5f;
    private float maxZoom = 120.0f;
    private TextView zoomBadge;
    private LinearLayout quickZoomBar;
    private SeekBar digitalZoomSeekBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.parseColor("#0B0D10"));

        textureView = new TextureView(this);
        textureView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        statusBadge = new TextView(this);
        statusBadge.setText("جاري تجهيز الكاميرا...");
        statusBadge.setTextColor(Color.WHITE);
        statusBadge.setTextSize(13f);
        statusBadge.setBackgroundColor(Color.parseColor("#99000000"));
        statusBadge.setPadding(24, 12, 24, 12);

        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.gravity = Gravity.TOP | Gravity.START;
        badgeParams.topMargin = 64;
        badgeParams.leftMargin = 24;

        switchCameraButton = new Button(this);
        switchCameraButton.setText("تبديل الكاميرا");
        switchCameraButton.setTextColor(Color.WHITE);
        switchCameraButton.setTextSize(12f);
        switchCameraButton.setAllCaps(false);
        switchCameraButton.setBackgroundColor(Color.parseColor("#991A1F26"));
        switchCameraButton.setPadding(24, 12, 24, 12);

        FrameLayout.LayoutParams switchParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        switchParams.gravity = Gravity.TOP | Gravity.END;
        switchParams.topMargin = 64;
        switchParams.rightMargin = 24;
        switchCameraButton.setOnClickListener(v -> switchCamera());

        shutterButton = new Button(this);
        shutterButton.setText("التقاط");
        shutterButton.setTextColor(Color.BLACK);
        shutterButton.setTextSize(14f);
        shutterButton.setAllCaps(false);

        GradientDrawable circleBg = new GradientDrawable();
        circleBg.setShape(GradientDrawable.OVAL);
        circleBg.setColor(Color.WHITE);
        circleBg.setStroke(8, Color.parseColor("#66FFFFFF"));
        shutterButton.setBackground(circleBg);

        int btnSize = 210;
        FrameLayout.LayoutParams shutterParams = new FrameLayout.LayoutParams(btnSize, btnSize);
        shutterParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        shutterParams.bottomMargin = 90;
        shutterButton.setOnClickListener(v -> takePicture());

        zoomBadge = new TextView(this);
        zoomBadge.setText("1.0x");
        zoomBadge.setTextColor(Color.parseColor("#FFD60A"));
        zoomBadge.setTextSize(14f);
        zoomBadge.setBackgroundColor(Color.parseColor("#99000000"));
        zoomBadge.setPadding(22, 10, 22, 10);

        FrameLayout.LayoutParams zoomBadgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        zoomBadgeParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        zoomBadgeParams.bottomMargin = 390;

        quickZoomBar = new LinearLayout(this);
        quickZoomBar.setOrientation(LinearLayout.HORIZONTAL);
        quickZoomBar.setGravity(Gravity.CENTER);
        quickZoomBar.setBackgroundColor(Color.parseColor("#88000000"));
        quickZoomBar.setPadding(12, 8, 12, 8);

        FrameLayout.LayoutParams quickZoomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        quickZoomParams.gravity = Gravity.BOTTOM;
        quickZoomParams.bottomMargin = 315;

        float[] opticalZooms = {0.5f, 1.0f, 3.0f, 6.0f, 10.0f};
        for (float z : opticalZooms) {
            Button zBtn = new Button(this);
            String label = (z == (int) z) ? ((int) z) + "x" : z + "x";
            zBtn.setText(label);
            zBtn.setTextColor(Color.WHITE);
            zBtn.setTextSize(11f);
            zBtn.setAllCaps(false);
            zBtn.setBackgroundColor(Color.parseColor("#661E242B"));
            zBtn.setPadding(14, 6, 14, 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(8, 0, 8, 0);
            zBtn.setLayoutParams(lp);
            zBtn.setOnClickListener(v -> applyZoom(z));
            quickZoomBar.addView(zBtn);
        }

        digitalZoomSeekBar = new SeekBar(this);
        digitalZoomSeekBar.setMax(109);
        digitalZoomSeekBar.setProgress(0);

        FrameLayout.LayoutParams seekParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        seekParams.gravity = Gravity.BOTTOM;
        seekParams.bottomMargin = 255;
        seekParams.leftMargin = 40;
        seekParams.rightMargin = 40;

        digitalZoomSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    applyZoom(11.0f + progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        rootLayout.addView(textureView);
        rootLayout.addView(statusBadge, badgeParams);
        rootLayout.addView(switchCameraButton, switchParams);
        rootLayout.addView(shutterButton, shutterParams);
        rootLayout.addView(zoomBadge, zoomBadgeParams);
        rootLayout.addView(quickZoomBar, quickZoomParams);
        rootLayout.addView(digitalZoomSeekBar, seekParams);

        setContentView(rootLayout);

        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        checkPermissionAndStart();
    }
        private void applyZoom(float zoomValue) {
        currentZoom = Math.max(minZoom, Math.min(maxZoom, zoomValue));
        String text = (currentZoom == (int) currentZoom)
                ? ((int) currentZoom) + "x"
                : String.format(Locale.US, "%.1fx", currentZoom);
        if (zoomBadge != null) {
            zoomBadge.setText(text);
        }

        if (cameraDevice == null || captureSession == null || previewRequestBuilder == null || cameraId == null) {
            return;
        }

        try {
            CameraCharacteristics chars = cameraManager.getCameraCharacteristics(cameraId);
            Rect activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (activeArray == null) {
                return;
            }

            float effectiveZoom = Math.max(1.0f, currentZoom);
            int cropWidth = (int) (activeArray.width() / effectiveZoom);
            int cropHeight = (int) (activeArray.height() / effectiveZoom);
            int cropX = (activeArray.width() - cropWidth) / 2;
            int cropY = (activeArray.height() - cropHeight) / 2;
            Rect cropRect = new Rect(cropX, cropY, cropX + cropWidth, cropY + cropHeight);

            previewRequestBuilder.set(CaptureRequest.SCALER_CROP_REGION, cropRect);
            captureSession.setRepeatingRequest(previewRequestBuilder.build(), null, backgroundHandler);
        } catch (CameraAccessException ignored) {
        }
    }

    private void checkPermissionAndStart() {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startBackgroundThread();
            if (textureView.isAvailable()) {
                setupAndOpenCamera(textureView.getWidth(), textureView.getHeight());
            } else {
                textureView.setSurfaceTextureListener(surfaceTextureListener);
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_REQ_CODE);
        }
    }

    private final TextureView.SurfaceTextureListener surfaceTextureListener = new TextureView.SurfaceTextureListener() {
        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
            setupAndOpenCamera(width, height);
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
            closeCamera();
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture surface) {
        }
    };

    private void switchCamera() {
        if (cameraIdsList == null || cameraIdsList.length <= 1) {
            statusBadge.setText("لا توجد كاميرا إضافية للتبديل");
            return;
        }
        closeCamera();
        currentCameraIndex = (currentCameraIndex + 1) % cameraIdsList.length;
        setupAndOpenCamera(textureView.getWidth(), textureView.getHeight());
    }

    private void setupAndOpenCamera(int width, int height) {
        try {
            cameraIdsList = cameraManager.getCameraIdList();
            if (cameraIdsList.length == 0) {
                statusBadge.setText("لم يتم العثور على كاميرا");
                return;
            }

            if (currentCameraIndex < 0 || currentCameraIndex >= cameraIdsList.length) {
                currentCameraIndex = findInitialBackCameraIndex(cameraIdsList);
            }
            cameraId = cameraIdsList[currentCameraIndex];

            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);

            Size[] previewSizes = (map != null) ? map.getOutputSizes(SurfaceTexture.class) : null;
            previewSize = chooseBestSize(previewSizes, width, height);

            Size[] jpegSizes = (map != null) ? map.getOutputSizes(ImageFormat.JPEG) : null;
            Size captureSize = chooseLargestSize(jpegSizes);

            if (imageReader != null) {
                imageReader.close();
            }
            imageReader = ImageReader.newInstance(
                    captureSize.getWidth(),
                    captureSize.getHeight(),
                    ImageFormat.JPEG,
                    2
            );
            imageReader.setOnImageAvailableListener(onImageAvailableListener, backgroundHandler);

            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                return;
            }

            cameraManager.openCamera(cameraId, stateCallback, backgroundHandler);
        } catch (CameraAccessException e) {
            statusBadge.setText("تعذر الوصول إلى الكاميرا");
        }
    }

    private int findInitialBackCameraIndex(String[] ids) {
        for (int i = 0; i < ids.length; i++) {
            try {
                CameraCharacteristics chars = cameraManager.getCameraCharacteristics(ids[i]);
                Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    return i;
                }
            } catch (CameraAccessException ignored) {
            }
        }
        return 0;
    }

    private Size chooseBestSize(Size[] choices, int width, int height) {
        if (choices == null || choices.length == 0) {
            return new Size(1280, 720);
        }
        int targetArea = Math.max(width, 1) * Math.max(height, 1);
        Size best = choices[0];
        long bestDiff = Long.MAX_VALUE;

        for (Size option : choices) {
            long area = (long) option.getWidth() * option.getHeight();
            long diff = Math.abs(area - targetArea);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = option;
            }
        }
        return best;
    }

    private Size chooseLargestSize(Size[] choices) {
        if (choices == null || choices.length == 0) {
            return new Size(1920, 1080);
        }
        Size largest = choices[0];
        long maxArea = (long) largest.getWidth() * largest.getHeight();
        for (Size option : choices) {
            long area = (long) option.getWidth() * option.getHeight();
            if (area > maxArea) {
                maxArea = area;
                largest = option;
            }
        }
        return largest;
    }
        private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(CameraDevice camera) {
            cameraDevice = camera;
            createCameraPreviewSession();
        }

        @Override
        public void onDisconnected(CameraDevice camera) {
            camera.close();
            cameraDevice = null;
            runOnUiThread(() -> statusBadge.setText("تم فصل الكاميرا"));
        }

        @Override
        public void onError(CameraDevice camera, int error) {
            camera.close();
            cameraDevice = null;
            runOnUiThread(() -> statusBadge.setText("خطأ في تشغيل الكاميرا: " + error));
        }
    };

    private void createCameraPreviewSession() {
        try {
            if (cameraDevice == null || !textureView.isAvailable() || imageReader == null) {
                return;
            }

            SurfaceTexture texture = textureView.getSurfaceTexture();
            if (texture == null) {
                return;
            }

            if (previewSize != null) {
                texture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            }

            Surface previewSurface = new Surface(texture);
            Surface captureSurface = imageReader.getSurface();

            previewRequestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewRequestBuilder.addTarget(previewSurface);

            cameraDevice.createCaptureSession(
                    Arrays.asList(previewSurface, captureSurface),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession session) {
                            if (cameraDevice == null) {
                                return;
                            }
                            captureSession = session;
                            try {
                                previewRequestBuilder.set(
                                        CaptureRequest.CONTROL_AF_MODE,
                                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                );
                                CaptureRequest previewRequest = previewRequestBuilder.build();
                                captureSession.setRepeatingRequest(previewRequest, null, backgroundHandler);
                                runOnUiThread(() -> statusBadge.setText("الكاميرا #" + cameraId + " نشطة"));
                            } catch (CameraAccessException e) {
                                runOnUiThread(() -> statusBadge.setText("فشل بدء بث المعاينة"));
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession session) {
                            runOnUiThread(() -> statusBadge.setText("فشل إعداد جلسة الكاميرا"));
                        }
                    },
                    backgroundHandler
            );
        } catch (CameraAccessException e) {
            runOnUiThread(() -> statusBadge.setText("خطأ في إنشاء جلسة الكاميرا"));
        }
    }

    private void takePicture() {
        if (cameraDevice == null || captureSession == null || imageReader == null || isCapturing) {
            return;
        }
        isCapturing = true;
        runOnUiThread(() -> statusBadge.setText("جاري التقاط الصورة..."));

        try {
            CaptureRequest.Builder captureBuilder =
                    cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            captureBuilder.addTarget(imageReader.getSurface());
            captureBuilder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            );

            int rotation = getWindowManager().getDefaultDisplay().getRotation();
            captureBuilder.set(CaptureRequest.JPEG_ORIENTATION, getJpegOrientation(rotation));

            captureSession.stopRepeating();
            captureSession.capture(captureBuilder.build(), new CameraCaptureSession.CaptureCallback() {
                @Override
                public void onCaptureCompleted(CameraCaptureSession session,
                                               CaptureRequest request,
                                               TotalCaptureResult result) {
                    unlockFocusAndResumePreview();
                }
            }, backgroundHandler);
        } catch (CameraAccessException e) {
            isCapturing = false;
            runOnUiThread(() -> statusBadge.setText("تعذر التقاط الصورة"));
        }
    }

    private void unlockFocusAndResumePreview() {
        try {
            if (captureSession != null && previewRequestBuilder != null) {
                captureSession.setRepeatingRequest(previewRequestBuilder.build(), null, backgroundHandler);
            }
        } catch (CameraAccessException ignored) {
        } finally {
            isCapturing = false;
        }
    }

    private int getJpegOrientation(int rotation) {
        switch (rotation) {
            case Surface.ROTATION_0:
                return 90;
            case Surface.ROTATION_90:
                return 0;
            case Surface.ROTATION_180:
                return 270;
            case Surface.ROTATION_270:
                return 180;
            default:
                return 90;
        }
    }

    private final ImageReader.OnImageAvailableListener onImageAvailableListener = reader -> {
        Image image = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null) {
                return;
            }
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);

            boolean saved = saveJpegToGallery(bytes);
            runOnUiThread(() -> {
                if (saved) {
                    statusBadge.setText("تم حفظ الصورة في الاستوديو");
                } else {
                    statusBadge.setText("تعذر حفظ الصورة");
                }
            });
        } finally {
            if (image != null) {
                image.close();
            }
        }
    };

    private boolean saveJpegToGallery(byte[] jpegData) {
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "AmyCamera_" + timeStamp + ".jpg";

        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AmyCamera");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
        }

        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            return false;
        }

        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                return false;
            }
            out.write(jpegData);
            out.flush();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, values, null, null);
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void startBackgroundThread() {
        if (backgroundThread == null) {
            backgroundThread = new HandlerThread("CameraBackground");
            backgroundThread.start();
            backgroundHandler = new Handler(backgroundThread.getLooper());
        }
    }

    private void stopBackgroundThread() {
        if (backgroundThread != null) {
            backgroundThread.quitSafely();
            try {
                backgroundThread.join();
                backgroundThread = null;
                backgroundHandler = null;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void closeCamera() {
        if (captureSession != null) {
            captureSession.close();
            captureSession = null;
        }
        if (cameraDevice != null) {
            cameraDevice.close();
            cameraDevice = null;
        }
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkPermissionAndStart();
    }

    @Override
    protected void onPause() {
        closeCamera();
        stopBackgroundThread();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_REQ_CODE) {
            if (grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                checkPermissionAndStart();
            } else {
                statusBadge.setText("إذن الكاميرا مطلوب لتشغيل الكاميرا");
            }
        }
    }
}

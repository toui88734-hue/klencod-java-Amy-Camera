package com.yalan.amycamera;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageFormat;
import android.graphics.Paint;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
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

    private String selectedFilter = "NORMAL";
    private LinearLayout filterBar;

    private GradientDrawable makePillBg(String hexColor, float radiusPx) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(radiusPx);
        bg.setColor(Color.parseColor(hexColor));
        return bg;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.parseColor("#080A0D"));
        rootLayout.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        textureView = new TextureView(this);
        textureView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        statusBadge = new TextView(this);
        statusBadge.setText("Ready");
        statusBadge.setTextColor(Color.WHITE);
        statusBadge.setTextSize(12f);
        statusBadge.setBackground(makePillBg("#AA0E131A", 28f));
        statusBadge.setPadding(24, 12, 24, 12);

        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.gravity = Gravity.TOP | Gravity.START;
        badgeParams.topMargin = 64;
        badgeParams.leftMargin = 24;

        switchCameraButton = new Button(this);
        switchCameraButton.setText("Flip");
        switchCameraButton.setTextColor(Color.WHITE);
        switchCameraButton.setTextSize(12f);
        switchCameraButton.setAllCaps(false);
        switchCameraButton.setBackground(makePillBg("#BB1C222B", 28f));
        switchCameraButton.setPadding(26, 10, 26, 10);

        FrameLayout.LayoutParams switchParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        switchParams.gravity = Gravity.TOP | Gravity.END;
        switchParams.topMargin = 60;
        switchParams.rightMargin = 24;
        switchCameraButton.setOnClickListener(v -> switchCamera());

        zoomBadge = new TextView(this);
        zoomBadge.setText("1.0x");
        zoomBadge.setTextColor(Color.parseColor("#FFD60A"));
        zoomBadge.setTextSize(13f);
        zoomBadge.setBackground(makePillBg("#CC0E131A", 24f));
        zoomBadge.setPadding(24, 8, 24, 8);

        FrameLayout.LayoutParams zoomBadgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        zoomBadgeParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        zoomBadgeParams.bottomMargin = 435;

        quickZoomBar = new LinearLayout(this);
        quickZoomBar.setOrientation(LinearLayout.HORIZONTAL);
        quickZoomBar.setGravity(Gravity.CENTER);
        quickZoomBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        quickZoomBar.setBackground(makePillBg("#990E131A", 32f));
        quickZoomBar.setPadding(10, 8, 10, 8);

        FrameLayout.LayoutParams quickZoomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        quickZoomParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        quickZoomParams.bottomMargin = 365;

        float[] opticalZooms = {0.5f, 1.0f, 3.0f, 6.0f, 10.0f};
        for (float z : opticalZooms) {
            Button zBtn = new Button(this);
            String label = (z == (int) z) ? ((int) z) + "x" : z + "x";
            zBtn.setText(label);
            zBtn.setTextColor(Color.WHITE);
            zBtn.setTextSize(11f);
            zBtn.setAllCaps(false);
            zBtn.setMinWidth(0);
            zBtn.setMinimumWidth(0);
            zBtn.setBackground(makePillBg("#66232A34", 22f));
            zBtn.setPadding(18, 6, 18, 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(6, 0, 6, 0);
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
        seekParams.bottomMargin = 310;
        seekParams.leftMargin = 48;
        seekParams.rightMargin = 48;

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

        filterBar = new LinearLayout(this);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setGravity(Gravity.CENTER);
        filterBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        filterBar.setBackground(makePillBg("#990E131A", 28f));
        filterBar.setPadding(10, 6, 10, 6);

        FrameLayout.LayoutParams filterBarParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        filterBarParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        filterBarParams.bottomMargin = 245;

        String[][] filters = {
                {"NORMAL", "Raw"},
                {"BW", "B&W"},
                {"WARM", "Warm"},
                {"CONTRAST", "Pop"}
        };
        for (String[] f : filters) {
            String key = f[0];
            String title = f[1];
            Button fBtn = new Button(this);
            fBtn.setText(title);
            fBtn.setTextColor(key.equals(selectedFilter) ? Color.parseColor("#FFD60A") : Color.WHITE);
            fBtn.setTextSize(11f);
            fBtn.setAllCaps(false);
            fBtn.setMinWidth(0);
            fBtn.setMinimumWidth(0);
            fBtn.setBackground(makePillBg("#66232A34", 20f));
            fBtn.setPadding(16, 6, 16, 6);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            flp.setMargins(6, 0, 6, 0);
            fBtn.setLayoutParams(flp);
            fBtn.setOnClickListener(v -> {
                selectedFilter = key;
                updateFilterButtonsUi();
                statusBadge.setText("Filter: " + title);
            });
            filterBar.addView(fBtn);
        }

        shutterButton = new Button(this);
        shutterButton.setText("");
        shutterButton.setAllCaps(false);

        GradientDrawable circleBg = new GradientDrawable();
        circleBg.setShape(GradientDrawable.OVAL);
        circleBg.setColor(Color.WHITE);
        circleBg.setStroke(10, Color.parseColor("#88FFFFFF"));
        shutterButton.setBackground(circleBg);

        int btnSize = 185;
        FrameLayout.LayoutParams shutterParams = new FrameLayout.LayoutParams(btnSize, btnSize);
        shutterParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        shutterParams.bottomMargin = 45;
        shutterButton.setOnClickListener(v -> takePicture());

        rootLayout.addView(textureView);
        rootLayout.addView(statusBadge, badgeParams);
        rootLayout.addView(switchCameraButton, switchParams);
        rootLayout.addView(zoomBadge, zoomBadgeParams);
        rootLayout.addView(quickZoomBar, quickZoomParams);
        rootLayout.addView(digitalZoomSeekBar, seekParams);
        rootLayout.addView(filterBar, filterBarParams);
        rootLayout.addView(shutterButton, shutterParams);

        setContentView(rootLayout);

        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        checkPermissionAndStart();
    }    private void updateFilterButtonsUi() {
        if (filterBar == null) {
            return;
        }
        String[] keys = {"NORMAL", "BW", "WARM", "CONTRAST"};
        for (int i = 0; i < filterBar.getChildCount() && i < keys.length; i++) {
            View child = filterBar.getChildAt(i);
            if (child instanceof Button) {
                Button btn = (Button) child;
                boolean active = keys[i].equals(selectedFilter);
                btn.setTextColor(active ? Color.parseColor("#FFD60A") : Color.WHITE);
            }
        }
    }

    private byte[] processImageFilter(byte[] jpegBytes) {
        if ("NORMAL".equals(selectedFilter)) {
            return jpegBytes;
        }
        Bitmap src = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length);
        if (src == null) {
            return jpegBytes;
        }
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix cm = new ColorMatrix();

        if ("BW".equals(selectedFilter)) {
            cm.setSaturation(0f);
        } else if ("WARM".equals(selectedFilter)) {
            cm.set(new float[]{
                    1.15f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
            });
        } else if ("CONTRAST".equals(selectedFilter)) {
            float contrast = 1.25f;
            float translate = (-0.5f * contrast + 0.5f) * 255f;
            cm.set(new float[]{
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
            });
        }

        paint.setColorFilter(new ColorMatrixColorFilter(cm));
        canvas.drawBitmap(src, 0f, 0f, paint);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, 95, baos);
        src.recycle();
        out.recycle();
        return baos.toByteArray();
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
            statusBadge.setText("No extra camera");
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
                statusBadge.setText("No camera found");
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
            statusBadge.setText("Camera access error");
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
            runOnUiThread(() -> statusBadge.setText("Camera disconnected"));
        }

        @Override
        public void onError(CameraDevice camera, int error) {
            camera.close();
            cameraDevice = null;
            runOnUiThread(() -> statusBadge.setText("Camera error: " + error));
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
                                runOnUiThread(() -> statusBadge.setText("Cam #" + cameraId));
                            } catch (CameraAccessException e) {
                                runOnUiThread(() -> statusBadge.setText("Preview failed"));
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession session) {
                            runOnUiThread(() -> statusBadge.setText("Session failed"));
                        }
                    },
                    backgroundHandler
            );
        } catch (CameraAccessException e) {
            runOnUiThread(() -> statusBadge.setText("Session error"));
        }
    }

    private void takePicture() {
        if (cameraDevice == null || captureSession == null || imageReader == null || isCapturing) {
            return;
        }
        isCapturing = true;
        runOnUiThread(() -> statusBadge.setText("Capturing..."));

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
            runOnUiThread(() -> statusBadge.setText("Capture failed"));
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

            byte[] processedBytes = processImageFilter(bytes);
            boolean saved = saveJpegToGallery(processedBytes);
            runOnUiThread(() -> {
                if (saved) {
                    statusBadge.setText("Saved (" + selectedFilter + ")");
                } else {
                    statusBadge.setText("Save failed");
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
                statusBadge.setText("Camera permission required");
            }
        }
    }
}

    
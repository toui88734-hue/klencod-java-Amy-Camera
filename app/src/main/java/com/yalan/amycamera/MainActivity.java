package com.yalan.amycamera;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Range;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int CAMERA_REQ_CODE = 101;
    private static final int WHITE = Color.WHITE;
    private static final int BLACK = Color.BLACK;
    private static final int ORANGE = Color.rgb(255, 145, 45);
    private static final int PANEL = 0xD916171B;

    private CameraManager cameraManager;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private CaptureRequest.Builder previewRequestBuilder;
    private ImageReader imageReader;
    private HandlerThread backgroundThread;
    private Handler backgroundHandler;
    private TextureView textureView;
    private Surface previewSurface;

    private FrameLayout root;
    private TextView statusBadge;
    private TextView zoomBadge;
    private TextView flashButton;
    private TextView lastThumbView;
    private LinearLayout quickZoomBar;

    private String cameraId;
    private Size previewSize;
    private Rect sensorRect;
    private Range<Float> zoomRatioRange;
    private Uri lastSavedUri;

    private int currentFacing = CameraCharacteristics.LENS_FACING_BACK;
    private int sensorOrientation = 90;
    private float currentZoom = 1.0f;
    private float minZoom = 1.0f;
    private float maxZoom = 8.0f;
    private float pinchStartDistance = 0f;
    private float pinchStartZoom = 1f;
    private boolean hasFlash;
    private boolean flashEnabled;
    private boolean isCapturing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        buildInterface();
    }

    private void buildInterface() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BLACK);
        setContentView(root);

        textureView = new TextureView(this);
        root.addView(textureView, new FrameLayout.LayoutParams(-1, -1));
        textureView.setSurfaceTextureListener(surfaceTextureListener);
        textureView.setOnTouchListener((view, event) -> handlePinch(event));

        View topShade = new View(this);
        topShade.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xD9000000, 0x00000000}));
        root.addView(topShade, new FrameLayout.LayoutParams(-1, dp(150), Gravity.TOP));

        View bottomShade = new View(this);
        bottomShade.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF5000000, 0x00000000}));
        root.addView(bottomShade, new FrameLayout.LayoutParams(-1, dp(310), Gravity.BOTTOM));

        buildTopControls();
        buildZoomControls();
        buildBottomControls();
    }

    private void buildTopControls() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(12), dp(18), 0);
        top.setOrientation(LinearLayout.HORIZONTAL);

        statusBadge = makeText("AMY CAMERA  •  READY", 11, WHITE, true);
        statusBadge.setPadding(dp(13), dp(9), dp(13), dp(9));
        statusBadge.setBackground(round(PANEL, 40, 0x33FFFFFF, 1));
        top.addView(statusBadge, new LinearLayout.LayoutParams(0, -2, 1f));

        flashButton = makeText("⚡ OFF", 12, WHITE, true);
        flashButton.setGravity(Gravity.CENTER);
        flashButton.setPadding(dp(13), dp(10), dp(13), dp(10));
        flashButton.setBackground(round(PANEL, 40, 0x33FFFFFF, 1));
        flashButton.setOnClickListener(v -> toggleFlash());
        LinearLayout.LayoutParams flashParams = new LinearLayout.LayoutParams(-2, -2);
        flashParams.leftMargin = dp(8);
        top.addView(flashButton, flashParams);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                -1, dp(72), Gravity.TOP);
        root.addView(top, params);
    }

    private void buildZoomControls() {
        LinearLayout zoomContainer = new LinearLayout(this);
        zoomContainer.setOrientation(LinearLayout.VERTICAL);
        zoomContainer.setGravity(Gravity.CENTER);
        zoomContainer.setPadding(dp(14), dp(8), dp(14), dp(8));
        zoomContainer.setBackground(round(0xA918191D, 32, 0x44FFFFFF, 1));

        zoomBadge = makeText("1.0x", 12, WHITE, true);
        zoomBadge.setGravity(Gravity.CENTER);
        zoomContainer.addView(zoomBadge, new LinearLayout.LayoutParams(-1, dp(22)));

        quickZoomBar = new LinearLayout(this);
        quickZoomBar.setGravity(Gravity.CENTER);
        quickZoomBar.setOrientation(LinearLayout.HORIZONTAL);
        zoomContainer.addView(quickZoomBar, new LinearLayout.LayoutParams(-1, dp(38)));
        refreshZoomButtons();

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                -2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = dp(226);
        root.addView(zoomContainer, params);
    }

    private void buildBottomControls() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(28));
        panel.setBackground(round(0xD916171B, 30, 0x22FFFFFF, 1));

        TextView mode = makeText("PHOTO     ·     AUTO", 11, 0xFFE7E7E7, true);
        mode.setGravity(Gravity.CENTER);
        panel.addView(mode, new LinearLayout.LayoutParams(-1, dp(25)));

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(-1, dp(94));
        controlsParams.topMargin = dp(7);
        panel.addView(controls, controlsParams);

        FrameLayout recentSlot = new FrameLayout(this);
        lastThumbView = makeText("▧", 25, WHITE, false);
        lastThumbView.setGravity(Gravity.CENTER);
        lastThumbView.setBackground(round(0x553B3B40, 60, 0x66FFFFFF, 1));
        FrameLayout.LayoutParams recentParams = new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER);
        recentSlot.addView(lastThumbView, recentParams);
        lastThumbView.setOnClickListener(v -> openLastPhoto());
        controls.addView(recentSlot, new LinearLayout.LayoutParams(0, -1, 1f));

        FrameLayout shutterSlot = new FrameLayout(this);
        View shutterOuter = new View(this);
        shutterOuter.setBackground(round(0x22FFFFFF, 100, WHITE, 4));
        FrameLayout.LayoutParams outerParams = new FrameLayout.LayoutParams(dp(78), dp(78), Gravity.CENTER);
        shutterSlot.addView(shutterOuter, outerParams);
        View shutterInner = new View(this);
        shutterInner.setBackground(round(WHITE, 100, WHITE, 1));
        FrameLayout.LayoutParams innerParams = new FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER);
        shutterSlot.addView(shutterInner, innerParams);
        shutterSlot.setOnClickListener(v -> takePicture());
        controls.addView(shutterSlot, new LinearLayout.LayoutParams(0, -1, 1f));

        FrameLayout switchSlot = new FrameLayout(this);
        TextView switchIcon = makeText("↻", 31, WHITE, false);
        switchIcon.setGravity(Gravity.CENTER);
        switchIcon.setBackground(round(0x553B3B40, 60, 0x66FFFFFF, 1));
        FrameLayout.LayoutParams switchParams = new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER);
        switchSlot.addView(switchIcon, switchParams);
        switchSlot.setOnClickListener(v -> switchCamera());
        controls.addView(switchSlot, new LinearLayout.LayoutParams(0, -1, 1f));

        TextView footer = makeText("AMY  /  CAMERA STUDIO", 9, 0x99FFFFFF, true);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, dp(18));
        footerParams.topMargin = dp(8);
        panel.addView(footer, footerParams);

        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                -1, -2, Gravity.BOTTOM);
        panelParams.setMargins(dp(12), 0, dp(12), dp(8));
        root.addView(panel, panelParams);
    }

    private TextView makeText(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setIncludeFontPadding(false);
        return view;
    }

    private GradientDrawable round(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (strokeWidth > 0) drawable.setStroke(dp(strokeWidth), strokeColor);
        return drawable;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void refreshZoomButtons() {
        if (quickZoomBar == null) return;
        quickZoomBar.removeAllViews();
        float[] options = {0.6f, 1f, 2f, 3f, 6f};
        for (float value : options) {
            if (value < minZoom - 0.02f || value > maxZoom + 0.02f) continue;
            final float zoom = value;
            TextView button = makeText(formatZoom(value), 12,
                    Math.abs(currentZoom - value) < 0.06f ? ORANGE : WHITE, true);
            button.setGravity(Gravity.CENTER);
            button.setTag(zoom);
            button.setOnClickListener(v -> applyZoom(zoom));
            quickZoomBar.addView(button, new LinearLayout.LayoutParams(dp(45), -1));
        }
    }

    private String formatZoom(float value) {
        return (value == (int) value ? ((int) value) : String.format(Locale.US, "%.1f", value)) + "x";
    }

    private boolean handlePinch(android.view.MotionEvent event) {
        switch (event.getActionMasked()) {
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() >= 2) {
                    pinchStartDistance = fingerDistance(event);
                    pinchStartZoom = currentZoom;
                    return true;
                }
                break;
            case android.view.MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() >= 2 && pinchStartDistance > 0f) {
                    float distance = fingerDistance(event);
                    applyZoom(pinchStartZoom * distance / pinchStartDistance);
                    return true;
                }
                break;
            case android.view.MotionEvent.ACTION_POINTER_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                pinchStartDistance = 0f;
                return true;
        }
        return event.getPointerCount() > 1;
    }

    private float fingerDistance(android.view.MotionEvent event) {
        float x = event.getX(0) - event.getX(1);
        float y = event.getY(0) - event.getY(1);
        return (float) Math.sqrt(x * x + y * y);
    }

    private void toggleFlash() {
        if (!hasFlash) {
            setStatus("FLASH NOT AVAILABLE");
            return;
        }
        flashEnabled = !flashEnabled;
        flashButton.setText(flashEnabled ? "⚡ ON" : "⚡ OFF");
        flashButton.setTextColor(flashEnabled ? ORANGE : WHITE);
    }

    private void setStatus(String message) {
        if (statusBadge != null) statusBadge.setText(message);
            }

    private void checkPermissionAndStart() {
        ArrayList<String> required = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            required.add(Manifest.permission.CAMERA);
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            required.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        }
        if (!required.isEmpty()) {
            requestPermissions(required.toArray(new String[0]), CAMERA_REQ_CODE);
        } else {
            startCameraWhenReady();
        }
    }

    private void startCameraWhenReady() {
        startBackgroundThread();
        if (textureView != null && textureView.isAvailable()) {
            openCamera(textureView.getWidth(), textureView.getHeight());
        } else if (textureView != null) {
            textureView.setSurfaceTextureListener(surfaceTextureListener);
        }
    }

    private final TextureView.SurfaceTextureListener surfaceTextureListener =
            new TextureView.SurfaceTextureListener() {
        @Override
        public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
            openCamera(width, height);
        }

        @Override
        public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            configureTransform(width, height);
        }

        @Override
        public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
            closeCamera();
            return true;
        }

        @Override
        public void onSurfaceTextureUpdated(SurfaceTexture surface) { }
    };

    private void openCamera(int width, int height) {
        if (cameraDevice != null || backgroundHandler == null) return;
        try {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            cameraId = findCameraId(currentFacing);
            if (cameraId == null) {
                setStatus("NO CAMERA FOUND");
                return;
            }

            CameraCharacteristics chars = cameraManager.getCameraCharacteristics(cameraId);
            Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
            if (facing != null) currentFacing = facing;
            Integer orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION);
            if (orientation != null) sensorOrientation = orientation;
            Boolean flash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            hasFlash = flash != null && flash;
            if (!hasFlash) flashEnabled = false;
            updateZoomLimits(chars);

            sensorRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            android.hardware.camera2.params.StreamConfigurationMap map =
                    chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                setStatus("STREAM NOT SUPPORTED");
                return;
            }
            Size[] previewSizes = map.getOutputSizes(SurfaceTexture.class);
            previewSize = chooseBestSize(previewSizes, width, height);
            Size[] jpegSizes = map.getOutputSizes(android.graphics.ImageFormat.JPEG);
            Size captureSize = chooseLargestSize(jpegSizes);

            if (imageReader != null) imageReader.close();
            imageReader = ImageReader.newInstance(
                    captureSize.getWidth(), captureSize.getHeight(),
                    android.graphics.ImageFormat.JPEG, 2);
            imageReader.setOnImageAvailableListener(onImageAvailableListener, backgroundHandler);

            configureTransform(width, height);
            cameraManager.openCamera(cameraId, stateCallback, backgroundHandler);
            runOnUiThread(() -> {
                if (flashButton != null) {
                    flashButton.setVisibility(hasFlash ? View.VISIBLE : View.INVISIBLE);
                }
                refreshZoomButtons();
            });
        } catch (CameraAccessException | SecurityException | IllegalArgumentException e) {
            setStatus("CAMERA OPEN ERROR");
        }
    }

    private String findCameraId(int facing) throws CameraAccessException {
        String fallback = null;
        for (String id : cameraManager.getCameraIdList()) {
            CameraCharacteristics chars = cameraManager.getCameraCharacteristics(id);
            Integer lensFacing = chars.get(CameraCharacteristics.LENS_FACING);
            if (fallback == null) fallback = id;
            if (lensFacing != null && lensFacing == facing) return id;
        }
        return fallback;
    }

    private void updateZoomLimits(CameraCharacteristics chars) {
        zoomRatioRange = null;
        minZoom = 1f;
        maxZoom = 1f;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            zoomRatioRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
        }
        if (zoomRatioRange != null) {
            minZoom = zoomRatioRange.getLower();
            maxZoom = zoomRatioRange.getUpper();
        } else {
            Float digitalZoom = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            maxZoom = digitalZoom == null ? 1f : Math.max(1f, digitalZoom);
        }
        currentZoom = Math.max(minZoom, Math.min(maxZoom, currentZoom));
    }

    private Size chooseBestSize(Size[] choices, int width, int height) {
        if (choices == null || choices.length == 0) return new Size(1280, 720);
        double targetRatio = (double) Math.max(width, height) / Math.max(1, Math.min(width, height));
        Size best = choices[0];
        double bestDifference = Double.MAX_VALUE;
        long targetArea = (long) Math.max(width, 1) * Math.max(height, 1);
        for (Size option : choices) {
            double ratio = (double) Math.max(option.getWidth(), option.getHeight())
                    / Math.max(1, Math.min(option.getWidth(), option.getHeight()));
            double difference = Math.abs(ratio - targetRatio);
            long area = (long) option.getWidth() * option.getHeight();
            if (difference < bestDifference
                    || (Math.abs(difference - bestDifference) < 0.01 && area >= targetArea)) {
                bestDifference = difference;
                best = option;
            }
        }
        return best;
    }

    private Size chooseLargestSize(Size[] choices) {
        if (choices == null || choices.length == 0) return new Size(1920, 1080);
        Size largest = choices[0];
        long largestArea = (long) largest.getWidth() * largest.getHeight();
        for (Size size : choices) {
            long area = (long) size.getWidth() * size.getHeight();
            if (area > largestArea) {
                largest = size;
                largestArea = area;
            }
        }
        return largest;
    }

    private void configureTransform(int viewWidth, int viewHeight) {
        if (textureView == null || previewSize == null || viewWidth == 0 || viewHeight == 0) return;
        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        Matrix matrix = new Matrix();
        RectF viewRect = new RectF(0, 0, viewWidth, viewHeight);
        RectF bufferRect = new RectF(0, 0, previewSize.getHeight(), previewSize.getWidth());
        float centerX = viewRect.centerX();
        float centerY = viewRect.centerY();
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
        float scale = Math.max((float) viewHeight / previewSize.getHeight(),
                (float) viewWidth / previewSize.getWidth());
        matrix.postScale(scale, scale, centerX, centerY);
        matrix.postRotate(90f * (rotation - 2), centerX, centerY);
        textureView.setTransform(matrix);
    }

    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(CameraDevice camera) {
            cameraDevice = camera;
            createPreviewSession();
        }

        @Override
        public void onDisconnected(CameraDevice camera) {
            camera.close();
            if (cameraDevice == camera) cameraDevice = null;
            runOnUiThread(() -> setStatus("CAMERA DISCONNECTED"));
        }

        @Override
        public void onError(CameraDevice camera, int error) {
            camera.close();
            if (cameraDevice == camera) cameraDevice = null;
            runOnUiThread(() -> setStatus("CAMERA ERROR " + error));
        }
    };

    private void createPreviewSession() {
        try {
            if (cameraDevice == null || !textureView.isAvailable() || imageReader == null) return;
            SurfaceTexture texture = textureView.getSurfaceTexture();
            if (texture == null) return;
            if (previewSize != null) {
                texture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            }
            previewSurface = new Surface(texture);
            previewRequestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewRequestBuilder.addTarget(previewSurface);
            previewRequestBuilder.set(CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            previewRequestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON);

            cameraDevice.createCaptureSession(
                    Arrays.asList(previewSurface, imageReader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession session) {
                    if (cameraDevice == null) {
                        session.close();
                        return;
                    }
                    captureSession = session;
                    runOnUiThread(() -> {
                        try {
                            refreshZoomButtons();
                            applyZoom(currentZoom);
                            setStatus("AMY CAMERA  •  READY");
                        } catch (Exception e) {
                            setStatus("PREVIEW ERROR");
                        }
                    });
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession session) {
                    runOnUiThread(() -> setStatus("SESSION FAILED"));
                }
            }, backgroundHandler);
        } catch (CameraAccessException | IllegalStateException e) {
            runOnUiThread(() -> setStatus("PREVIEW ERROR"));
        }
    }

    private void applyZoom(float zoomValue) {
        currentZoom = Math.max(minZoom, Math.min(maxZoom, zoomValue));
        if (zoomBadge != null) zoomBadge.setText(formatZoom(currentZoom));
        if (quickZoomBar != null) {
            for (int i = 0; i < quickZoomBar.getChildCount(); i++) {
                View child = quickZoomBar.getChildAt(i);
                if (child instanceof TextView && child.getTag() instanceof Float) {
                    float value = (Float) child.getTag();
                    ((TextView) child).setTextColor(
                            Math.abs(currentZoom - value) < 0.06f ? ORANGE : WHITE);
                }
            }
        }
        if (cameraDevice == null || captureSession == null || previewRequestBuilder == null) return;

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && zoomRatioRange != null) {
                previewRequestBuilder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoom);
            } else if (sensorRect != null) {
                float effectiveZoom = Math.max(1f, currentZoom);
                int cropWidth = (int) (sensorRect.width() / effectiveZoom);
                int cropHeight = (int) (sensorRect.height() / effectiveZoom);
                int left = sensorRect.left + (sensorRect.width() - cropWidth) / 2;
                int top = sensorRect.top + (sensorRect.height() - cropHeight) / 2;
                previewRequestBuilder.set(CaptureRequest.SCALER_CROP_REGION,
                        new Rect(left, top, left + cropWidth, top + cropHeight));
            }
            captureSession.setRepeatingRequest(previewRequestBuilder.build(), null, backgroundHandler);
        } catch (CameraAccessException | IllegalStateException ignored) { }
    }

    private void switchCamera() {
        currentFacing = currentFacing == CameraCharacteristics.LENS_FACING_BACK
                ? CameraCharacteristics.LENS_FACING_FRONT
                : CameraCharacteristics.LENS_FACING_BACK;
        closeCamera();
        currentZoom = 1f;
        flashEnabled = false;
        if (flashButton != null) {
            flashButton.setText("⚡ OFF");
            flashButton.setTextColor(WHITE);
        }
        if (textureView != null && textureView.isAvailable()) {
            openCamera(textureView.getWidth(), textureView.getHeight());
        }
    }

    private void takePicture() {
        if (cameraDevice == null || captureSession == null || imageReader == null || isCapturing) return;
        isCapturing = true;
        setStatus("CAPTURING PHOTO...");
        try {
            CaptureRequest.Builder captureBuilder =
                    cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            captureBuilder.addTarget(imageReader.getSurface());
            captureBuilder.set(CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            captureBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                    flashEnabled && hasFlash
                            ? CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                            : CaptureRequest.CONTROL_AE_MODE_ON);
            captureBuilder.set(CaptureRequest.JPEG_ORIENTATION, getJpegOrientation());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && zoomRatioRange != null) {
                captureBuilder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoom);
            } else if (previewRequestBuilder != null) {
                Rect crop = previewRequestBuilder.get(CaptureRequest.SCALER_CROP_REGION);
                if (crop != null) captureBuilder.set(CaptureRequest.SCALER_CROP_REGION, crop);
            }
            captureSession.capture(captureBuilder.build(), new CameraCaptureSession.CaptureCallback() {
                @Override
                public void onCaptureCompleted(CameraCaptureSession session,
                                               CaptureRequest request,
                                               TotalCaptureResult result) {
                    runOnUiThread(() -> setStatus("SAVING PHOTO..."));
                }

                @Override
                public void onCaptureFailed(CameraCaptureSession session,
                                            CaptureRequest request,
                                            android.hardware.camera2.CaptureFailure failure) {
                    isCapturing = false;
                    runOnUiThread(() -> setStatus("CAPTURE FAILED"));
                }
            }, backgroundHandler);
        } catch (CameraAccessException | IllegalStateException e) {
            isCapturing = false;
            setStatus("CAPTURE ERROR");
        }
    }

    private int getJpegOrientation() {
        int rotation = getWindowManager().getDefaultDisplay().getRotation();
        int degrees;
        switch (rotation) {
            case Surface.ROTATION_90: degrees = 90; break;
            case Surface.ROTATION_180: degrees = 180; break;
            case Surface.ROTATION_270: degrees = 270; break;
            default: degrees = 0; break;
        }
        if (currentFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            return (sensorOrientation - degrees + 360) % 360;
        }
        return (sensorOrientation + degrees) % 360;
    }

    private final ImageReader.OnImageAvailableListener onImageAvailableListener = reader -> {
        Image image = null;
        try {
            image = reader.acquireNextImage();
            if (image == null) return;
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            byte[] output = processImageFilter(bytes);
            boolean saved = saveJpegToGallery(output);
            isCapturing = false;
            runOnUiThread(() -> {
                if (saved) {
                    setStatus("PHOTO SAVED  ✓");
                    if (lastThumbView != null) {
                        lastThumbView.setText("✓");
                        lastThumbView.setTextColor(ORANGE);
                    }
                } else {
                    setStatus("SAVE FAILED");
                }
            });
        } catch (Exception e) {
            isCapturing = false;
            runOnUiThread(() -> setStatus("IMAGE ERROR"));
        } finally {
            if (image != null) image.close();
        }
    };

    // نقطة ربط للفلاتر: استبدلها بدالة الفلتر التي تستعملها في مشروعك.
    private byte[] processImageFilter(byte[] jpegBytes) {
        return jpegBytes;
    }

    private boolean saveJpegToGallery(byte[] jpegData) {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "AmyCamera_" + stamp + ".jpg";
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/AmyCamera");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
        } else {
            File folder = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "AmyCamera");
            if (!folder.exists() && !folder.mkdirs()) return false;
            values.put(MediaStore.Images.Media.DATA, new File(folder, fileName).getAbsolutePath());
        }

        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return false;
        try (OutputStream output = getContentResolver().openOutputStream(uri)) {
            if (output == null) throw new IllegalStateException("Cannot open image output");
            output.write(jpegData);
            output.flush();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
            }
            lastSavedUri = uri;
            return true;
        } catch (Exception e) {
            getContentResolver().delete(uri, null, null);
            return false;
        }
    }

    private void openLastPhoto() {
        if (lastSavedUri == null) {
            Toast.makeText(this, "ماكو صورة محفوظة بهالجلسة بعد", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(lastSavedUri, "image/jpeg");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح الصورة", Toast.LENGTH_SHORT).show();
        }
    }

    private void startBackgroundThread() {
        if (backgroundThread != null) return;
        backgroundThread = new HandlerThread("AmyCameraBackground");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());
    }

    private void stopBackgroundThread() {
        if (backgroundThread == null) return;
        backgroundThread.quitSafely();
        try {
            backgroundThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        backgroundThread = null;
        backgroundHandler = null;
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
        if (previewSurface != null) {
            previewSurface.release();
            previewSurface = null;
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
        if (requestCode != CAMERA_REQ_CODE) return;
        boolean granted = grantResults.length > 0;
        for (int result : grantResults) granted &= result == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            startCameraWhenReady();
        } else {
            setStatus("CAMERA PERMISSION REQUIRED");
            Toast.makeText(this, "يجب السماح للكاميرا حتى يعمل التطبيق", Toast.LENGTH_LONG).show();
        }
    }
}

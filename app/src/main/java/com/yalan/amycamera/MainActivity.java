package com.yalan.amycamera;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.DashPathEffect;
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
    private static final String ORANGE = "#FF7A00";
    private static final String DARK_BG = "#050507";
    private static final String CARD_BG = "#141418";

    private FrameLayout rootLayout;
    private TextureView textureView;
    private GuideOverlayView guideOverlay;
    private TextView statusBadge;
    private Button gridToggleButton;
    private Button evButton;
    private Button filtersToggleButton;
    private Button shutterButton;
    private Button switchCameraButton;
    private TextView lastThumbView;
    private Uri lastSavedUri;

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
    private float minZoom = 0.6f;
    private float maxZoom = 120.0f;
    private TextView zoomBadge;
    private LinearLayout quickZoomBar;
    private SeekBar digitalZoomSeekBar;

    private int evIndex = 0;
    private final int[] evSteps = {0, 1, 2, -1, -2};
    private boolean showGrid = true;
    private boolean showFiltersDrawer = false;
    private String currentMode = "PHOTO";
    private String selectedFilter = "ORIGINAL";
    private LinearLayout filterDrawerContainer;
    private LinearLayout filterCardsRow;
    private LinearLayout modeBar;
        private GradientDrawable makePillBg(String fillHex, String strokeHex, int strokeWidthPx, float radiusPx) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(radiusPx);
        bg.setColor(Color.parseColor(fillHex));
        if (strokeHex != null && strokeWidthPx > 0) {
            bg.setStroke(strokeWidthPx, Color.parseColor(strokeHex));
        }
        return bg;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.parseColor(DARK_BG));
        rootLayout.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        textureView = new TextureView(this);
        textureView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        guideOverlay = new GuideOverlayView(this);
        guideOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        statusBadge = new TextView(this);
        statusBadge.setText("Cam #0");
        statusBadge.setTextColor(Color.WHITE);
        statusBadge.setTextSize(11f);
        statusBadge.setBackground(makePillBg("#B3121216", null, 0, 28f));
        statusBadge.setPadding(22, 10, 22, 10);

        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.gravity = Gravity.TOP | Gravity.START;
        badgeParams.topMargin = 56;
        badgeParams.leftMargin = 20;

        LinearLayout topRightBar = new LinearLayout(this);
        topRightBar.setOrientation(LinearLayout.HORIZONTAL);
        topRightBar.setGravity(Gravity.CENTER_VERTICAL);
        topRightBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        topRightBar.setBackground(makePillBg("#CC121216", "#26FFFFFF", 2, 32f));
        topRightBar.setPadding(14, 6, 14, 6);

        FrameLayout.LayoutParams topRightParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        topRightParams.gravity = Gravity.TOP | Gravity.END;
        topRightParams.topMargin = 54;
        topRightParams.rightMargin = 20;

        evButton = new Button(this);
        evButton.setText("EV 0.0");
        evButton.setTextColor(Color.WHITE);
        evButton.setTextSize(11f);
        evButton.setAllCaps(false);
        evButton.setMinWidth(0);
        evButton.setMinimumWidth(0);
        evButton.setBackgroundColor(Color.TRANSPARENT);
        evButton.setPadding(12, 4, 12, 4);
        evButton.setOnClickListener(v -> cycleExposure());

        gridToggleButton = new Button(this);
        gridToggleButton.setText("Grid");
        gridToggleButton.setTextColor(Color.parseColor(ORANGE));
        gridToggleButton.setTextSize(11f);
        gridToggleButton.setAllCaps(false);
        gridToggleButton.setMinWidth(0);
        gridToggleButton.setMinimumWidth(0);
        gridToggleButton.setBackgroundColor(Color.TRANSPARENT);
        gridToggleButton.setPadding(12, 4, 12, 4);
        gridToggleButton.setOnClickListener(v -> {
            showGrid = !showGrid;
            gridToggleButton.setTextColor(Color.parseColor(showGrid ? ORANGE : "#9EA3AE"));
            guideOverlay.invalidate();
        });

        filtersToggleButton = new Button(this);
        filtersToggleButton.setText("فلاتر");
        filtersToggleButton.setTextColor(Color.WHITE);
        filtersToggleButton.setTextSize(11f);
        filtersToggleButton.setAllCaps(false);
        filtersToggleButton.setMinWidth(0);
        filtersToggleButton.setMinimumWidth(0);
        filtersToggleButton.setBackgroundColor(Color.TRANSPARENT);
        filtersToggleButton.setPadding(12, 4, 12, 4);
        filtersToggleButton.setOnClickListener(v -> toggleFiltersDrawer());

        topRightBar.addView(evButton);
        topRightBar.addView(gridToggleButton);
        topRightBar.addView(filtersToggleButton);

        zoomBadge = new TextView(this);
        zoomBadge.setText("1.0x");
        zoomBadge.setTextColor(Color.parseColor(ORANGE));
        zoomBadge.setTextSize(12f);
        zoomBadge.setBackground(makePillBg("#CC121216", null, 0, 22f));
        zoomBadge.setPadding(20, 6, 20, 6);

        FrameLayout.LayoutParams zoomBadgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        zoomBadgeParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        zoomBadgeParams.bottomMargin = 455;

        quickZoomBar = new LinearLayout(this);
        quickZoomBar.setOrientation(LinearLayout.HORIZONTAL);
        quickZoomBar.setGravity(Gravity.CENTER);
        quickZoomBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        quickZoomBar.setBackground(makePillBg("#B3121216", null, 0, 30f));
        quickZoomBar.setPadding(10, 6, 10, 6);

        FrameLayout.LayoutParams quickZoomParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        quickZoomParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        quickZoomParams.bottomMargin = 390;

        float[] opticalZooms = {0.6f, 1.0f, 2.0f, 3.0f, 6.0f};
        for (float z : opticalZooms) {
            Button zBtn = new Button(this);
            String label = (z == (int) z) ? ((int) z) + "x" : z + "x";
            zBtn.setText(label);
            zBtn.setTextColor(z == 1.0f ? Color.parseColor(ORANGE) : Color.WHITE);
            zBtn.setTextSize(11f);
            zBtn.setAllCaps(false);
            zBtn.setMinWidth(0);
            zBtn.setMinimumWidth(0);
            zBtn.setBackground(makePillBg("#801D1E24", null, 0, 20f));
            zBtn.setPadding(16, 6, 16, 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(5, 0, 5, 0);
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
        seekParams.bottomMargin = 338;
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
                filterDrawerContainer = new LinearLayout(this);
        filterDrawerContainer.setOrientation(LinearLayout.VERTICAL);
        filterDrawerContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        filterDrawerContainer.setBackground(makePillBg("#E6101014", "#26FFFFFF", 2, 36f));
        filterDrawerContainer.setPadding(16, 14, 16, 16);
        filterDrawerContainer.setVisibility(View.GONE);

        FrameLayout.LayoutParams drawerParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        drawerParams.gravity = Gravity.BOTTOM;
        drawerParams.bottomMargin = 165;
        drawerParams.leftMargin = 16;
        drawerParams.rightMargin = 16;

        TextView drawerTitle = new TextView(this);
        drawerTitle.setText("فلاتر");
        drawerTitle.setTextColor(Color.WHITE);
        drawerTitle.setTextSize(12f);
        drawerTitle.setGravity(Gravity.CENTER);
        drawerTitle.setPadding(0, 0, 0, 10);

        filterCardsRow = new LinearLayout(this);
        filterCardsRow.setOrientation(LinearLayout.HORIZONTAL);
        filterCardsRow.setGravity(Gravity.CENTER);
        filterCardsRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        String[][] filterItems = {
                {"ORIGINAL", "الأصلي", "#18191E"},
                {"SPRING_BLOOM", "زهرة الربيع", "#1D2430"},
                {"NEON_800T", "نيون", "#1A1216"},
                {"WARM_FILM", "دافئ", "#261C14"},
                {"BW_MONO", "أبيض وأسود", "#1B1B1F"}
        };

        for (String[] item : filterItems) {
            String key = item[0];
            String label = item[1];
            String swatchHex = item[2];

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardLp.setMargins(8, 0, 8, 0);
            card.setLayoutParams(cardLp);

            TextView box = new TextView(this);
            box.setText(key.equals("SPRING_BLOOM") ? "Portra" : (key.equals("NEON_800T") ? "800T" : ""));
            box.setTextColor(Color.parseColor("#FFB703"));
            box.setTextSize(9f);
            box.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            box.setPadding(6, 6, 6, 8);
            int boxSize = 110;
            box.setLayoutParams(new LinearLayout.LayoutParams(boxSize, boxSize));
            boolean isActive = key.equals(selectedFilter);
            box.setBackground(makePillBg(swatchHex, isActive ? ORANGE : "#33FFFFFF", isActive ? 4 : 2, 24f));

            TextView title = new TextView(this);
            title.setText(label);
            title.setTextColor(isActive ? Color.parseColor(ORANGE) : Color.WHITE);
            title.setTextSize(10f);
            title.setPadding(0, 6, 0, 0);

            card.addView(box);
            card.addView(title);
            card.setOnClickListener(v -> selectFilter(key, label));
            filterCardsRow.addView(card);
        }

        filterDrawerContainer.addView(drawerTitle);
        filterDrawerContainer.addView(filterCardsRow);

        shutterButton = new Button(this);
        shutterButton.setText("");
        shutterButton.setAllCaps(false);

        GradientDrawable shutterBg = new GradientDrawable();
        shutterBg.setShape(GradientDrawable.OVAL);
        shutterBg.setColor(Color.parseColor(ORANGE));
        shutterBg.setStroke(8, Color.parseColor("#55FF7A00"));
        shutterButton.setBackground(shutterBg);

        int shutterSize = 165;
        FrameLayout.LayoutParams shutterParams = new FrameLayout.LayoutParams(shutterSize, shutterSize);
        shutterParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        shutterParams.bottomMargin = 140;
        shutterButton.setOnClickListener(v -> takePicture());

        switchCameraButton = new Button(this);
        switchCameraButton.setText("↻");
        switchCameraButton.setTextColor(Color.WHITE);
        switchCameraButton.setTextSize(18f);
        switchCameraButton.setAllCaps(false);
        switchCameraButton.setBackground(makePillBg("#B31A1B20", null, 0, 60f));

        int sideBtnSize = 105;
        FrameLayout.LayoutParams switchParams = new FrameLayout.LayoutParams(sideBtnSize, sideBtnSize);
        switchParams.gravity = Gravity.BOTTOM | Gravity.START;
        switchParams.bottomMargin = 170;
        switchParams.leftMargin = 64;
        switchCameraButton.setOnClickListener(v -> switchCamera());

        lastThumbView = new TextView(this);
        lastThumbView.setText("IMG");
        lastThumbView.setTextColor(Color.WHITE);
        lastThumbView.setTextSize(10f);
        lastThumbView.setGravity(Gravity.CENTER);
        lastThumbView.setBackground(makePillBg("#CC1A1B20", "#44FFFFFF", 2, 22f));

        FrameLayout.LayoutParams thumbParams = new FrameLayout.LayoutParams(sideBtnSize, sideBtnSize);
        thumbParams.gravity = Gravity.BOTTOM | Gravity.END;
        thumbParams.bottomMargin = 170;
        thumbParams.rightMargin = 64;
        lastThumbView.setOnClickListener(v -> openLastPhotoOrGallery());

        modeBar = new LinearLayout(this);
        modeBar.setOrientation(LinearLayout.HORIZONTAL);
        modeBar.setGravity(Gravity.CENTER);
        modeBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        modeBar.setBackgroundColor(Color.parseColor("#CC08090C"));
        modeBar.setPadding(12, 14, 12, 24);

        FrameLayout.LayoutParams modeBarParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        modeBarParams.gravity = Gravity.BOTTOM;

        String[][] modes = {
                {"PRO", "الوضع"},
                {"VIDEO", "الفيديو"},
                {"PHOTO", "صورة"},
                {"PORTRAIT", "صورة شخصية"}
        };
        for (String[] m : modes) {
            String mKey = m[0];
            String mLabel = m[1];
            Button mBtn = new Button(this);
            mBtn.setText(mLabel);
            boolean active = mKey.equals(currentMode);
            mBtn.setTextColor(active ? Color.parseColor(ORANGE) : Color.WHITE);
            mBtn.setTextSize(12f);
            mBtn.setAllCaps(false);
            mBtn.setMinWidth(0);
            mBtn.setMinimumWidth(0);
            mBtn.setBackground(active ? makePillBg("#33FF7A00", null, 0, 26f) : null);
            if (!active) {
                mBtn.setBackgroundColor(Color.TRANSPARENT);
            }
            mBtn.setPadding(18, 6, 18, 6);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            mlp.setMargins(6, 0, 6, 0);
            mBtn.setLayoutParams(mlp);
            mBtn.setOnClickListener(v -> selectMode(mKey, mLabel));
            modeBar.addView(mBtn);
        }

        rootLayout.addView(textureView);
        rootLayout.addView(guideOverlay);
        rootLayout.addView(statusBadge, badgeParams);
        rootLayout.addView(topRightBar, topRightParams);
        rootLayout.addView(zoomBadge, zoomBadgeParams);
        rootLayout.addView(quickZoomBar, quickZoomParams);
        rootLayout.addView(digitalZoomSeekBar, seekParams);
        rootLayout.addView(filterDrawerContainer, drawerParams);
        rootLayout.addView(shutterButton, shutterParams);
        rootLayout.addView(switchCameraButton, switchParams);
        rootLayout.addView(lastThumbView, thumbParams);
        rootLayout.addView(modeBar, modeBarParams);

        setContentView(rootLayout);

        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        checkPermissionAndStart();
    }    private void toggleFiltersDrawer() {
        showFiltersDrawer = !showFiltersDrawer;
        if (filterDrawerContainer != null) {
            filterDrawerContainer.setVisibility(showFiltersDrawer ? View.VISIBLE : View.GONE);
        }
        if (filtersToggleButton != null) {
            filtersToggleButton.setTextColor(Color.parseColor(showFiltersDrawer ? ORANGE : "#FFFFFF"));
        }
    }

    private void selectFilter(String key, String label) {
        selectedFilter = key;
        String[] keys = {"ORIGINAL", "SPRING_BLOOM", "NEON_800T", "WARM_FILM", "BW_MONO"};
        String[] swatches = {"#18191E", "#1D2430", "#1A1216", "#261C14", "#1B1B1F"};
        if (filterCardsRow != null) {
            for (int i = 0; i < filterCardsRow.getChildCount() && i < keys.length; i++) {
                View child = filterCardsRow.getChildAt(i);
                if (child instanceof LinearLayout) {
                    LinearLayout card = (LinearLayout) child;
                    boolean active = keys[i].equals(selectedFilter);
                    if (card.getChildCount() >= 2) {
                        View box = card.getChildAt(0);
                        View title = card.getChildAt(1);
                        box.setBackground(makePillBg(
                                swatches[i],
                                active ? ORANGE : "#33FFFFFF",
                                active ? 4 : 2,
                                24f
                        ));
                        if (title instanceof TextView) {
                            ((TextView) title).setTextColor(Color.parseColor(active ? ORANGE : "#FFFFFF"));
                        }
                    }
                }
            }
        }
        statusBadge.setText("فلتر: " + label);
    }

    private void selectMode(String modeKey, String modeLabel) {
        currentMode = modeKey;
        String[] modeKeys = {"PRO", "VIDEO", "PHOTO", "PORTRAIT"};
        if (modeBar != null) {
            for (int i = 0; i < modeBar.getChildCount() && i < modeKeys.length; i++) {
                View v = modeBar.getChildAt(i);
                if (v instanceof Button) {
                    Button b = (Button) v;
                    boolean active = modeKeys[i].equals(currentMode);
                    b.setTextColor(Color.parseColor(active ? ORANGE : "#FFFFFF"));
                    if (active) {
                        b.setBackground(makePillBg("#33FF7A00", null, 0, 26f));
                    } else {
                        b.setBackgroundColor(Color.TRANSPARENT);
                    }
                }
            }
        }
        statusBadge.setText(modeLabel);
    }

    private void cycleExposure() {
        evIndex = (evIndex + 1) % evSteps.length;
        int step = evSteps[evIndex];
        float evVal = step * 0.5f;
        if (evButton != null) {
            String sign = evVal > 0 ? "+" : "";
            evButton.setText(String.format(Locale.US, "EV %s%.1f", sign, evVal));
            evButton.setTextColor(Color.parseColor(step == 0 ? "#FFFFFF" : ORANGE));
        }

        if (cameraDevice == null || captureSession == null || previewRequestBuilder == null || cameraId == null) {
            return;
        }
        try {
            CameraCharacteristics chars = cameraManager.getCameraCharacteristics(cameraId);
            android.util.Range<Integer> range = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            if (range != null) {
                int clamped = Math.max(range.getLower(), Math.min(range.getUpper(), step));
                previewRequestBuilder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, clamped);
                captureSession.setRepeatingRequest(previewRequestBuilder.build(), null, backgroundHandler);
            }
        } catch (CameraAccessException ignored) {
        }
    }

    private byte[] processImageFilter(byte[] jpegBytes) {
        if ("ORIGINAL".equals(selectedFilter)) {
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

        if ("BW_MONO".equals(selectedFilter)) {
            cm.setSaturation(0f);
        } else if ("SPRING_BLOOM".equals(selectedFilter)) {
            ColorMatrix sat = new ColorMatrix();
            sat.setSaturation(1.12f);
            ColorMatrix warm = new ColorMatrix(new float[]{
                    1.08f, 0f, 0f, 0f, 10f,
                    0f, 1.04f, 0f, 0f, 6f,
                    0f, 0f, 0.96f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
            });
            sat.postConcat(warm);
            cm = sat;
        } else if ("NEON_800T".equals(selectedFilter)) {
            cm.set(new float[]{
                    1.22f, 0f, 0.08f, 0f, -8f,
                    0f, 1.05f, 0.06f, 0f, -4f,
                    0.06f, 0f, 1.28f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
            });
        } else if ("WARM_FILM".equals(selectedFilter)) {
            cm.set(new float[]{
                    1.16f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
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

    private void openLastPhotoOrGallery() {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        if (lastSavedUri != null) {
            intent.setDataAndType(lastSavedUri, "image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            intent.setType("image/*");
            intent.setAction(Intent.ACTION_PICK);
        }
        try {
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private static class GuideOverlayView extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GuideOverlayView(Context context) {
            super(context);
            linePaint.setColor(Color.parseColor("#55FFFFFF"));
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(2f);
            linePaint.setPathEffect(new DashPathEffect(new float[]{12f, 8f}, 0f));

            crossPaint.setColor(Color.parseColor("#AAFFFFFF"));
            crossPaint.setStrokeWidth(3f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float arm = 26f;

            canvas.drawLine(cx - arm, cy, cx + arm, cy, crossPaint);
            canvas.drawLine(cx, cy - arm, cx, cy + arm, crossPaint);

            if (!((MainActivity) getContext()).showGrid) {
                return;
            }
            float w3 = w / 3f;
            float h3 = h / 3f;
            canvas.drawLine(w3, 0, w3, h, linePaint);
            canvas.drawLine(w3 * 2, 0, w3 * 2, h, linePaint);
            canvas.drawLine(0, h3, w, h3, linePaint);
            canvas.drawLine(0, h3 * 2, w, h3 * 2, linePaint);
        }
    }
        private void applyZoom(float zoomValue) {
        currentZoom = Math.max(minZoom, Math.min(maxZoom, zoomValue));
        String text = (currentZoom == (int) currentZoom)
                ? ((int) currentZoom) + "x"
                : String.format(Locale.US, "%.1fx", currentZoom);
        if (zoomBadge != null) {
            zoomBadge.setText(text);
        }

        if (quickZoomBar != null) {
            float[] opticalZooms = {0.6f, 1.0f, 2.0f, 3.0f, 6.0f};
            for (int i = 0; i < quickZoomBar.getChildCount() && i < opticalZooms.length; i++) {
                View child = quickZoomBar.getChildAt(i);
                if (child instanceof Button) {
                    boolean active = Math.abs(opticalZooms[i] - currentZoom) < 0.05f;
                    ((Button) child).setTextColor(Color.parseColor(active ? ORANGE : "#FFFFFF"));
                }
            }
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
            statusBadge.setText("No extra cam");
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
                statusBadge.setText("No camera");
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
            statusBadge.setText("Camera error");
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
            runOnUiThread(() -> statusBadge.setText("Disconnected"));
        }

        @Override
        public void onError(CameraDevice camera, int error) {
            camera.close();
            cameraDevice = null;
            runOnUiThread(() -> statusBadge.setText("Error " + error));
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
                    statusBadge.setText("تم الحفظ");
                    if (lastThumbView != null) {
                        lastThumbView.setText("✓");
                        lastThumbView.setTextColor(Color.parseColor(ORANGE));
                    }
                } else {
                    statusBadge.setText("تعذر الحفظ");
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
            lastSavedUri = uri;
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
                statusBadge.setText("إذن الكاميرا مطلوب");
            }
        }
    }
}

    
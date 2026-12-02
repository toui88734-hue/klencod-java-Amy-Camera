// MainActivity.kt
package com.example.cameraapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // الصلاحية ممنوحة، قم بتشغيل الكاميرا
        } else {
            Toast.makeText(this, "صلاحية الكاميرا مطلوبة", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            // التحقق من الصلاحية عند بدء التشغيل
            LaunchedEffect(Unit) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
            // هنا سنستدعي واجهة الكاميرا (الجزء الثالث)
            CameraScreen()
        }
    }
}// CameraController.kt
package com.example.cameraapp

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun CameraPreview(
    previewView: PreviewView,
    imageCapture: ImageCapture
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            
            // إعداد المعاينة
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            
            // اختيار الكاميرا الخلفية
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                // ربط الكاميرا بدورة حياة التطبيق
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner, cameraSelector, preview, imageCapture
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }
}

// دالة التقاط الصورة
fun capturePhoto(context: Context, imageCapture: ImageCapture) {
    val name = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US)
        .format(System.currentTimeMillis())
    val file = File(context.externalMediaDirs.firstOrNull(), "$name.jpg")
    
    val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
    
    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onError(exc: ImageCaptureException) {
                // يمكنك إضافة إشعار خطأ هنا
            }
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                // تم حفظ الصورة بنجاح
            }
        }
    )
}// CameraScreen.kt
package com.example.cameraapp

import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        
        // 1. معاينة الكاميرا (الخلفية)
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )
        
        // تشغيل منطق الكاميرا (من الجزء الثاني)
        CameraPreview(previewView, imageCapture)

        // 2. الطبقة العلوية (أزرار الفلاش والوضع)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.FlashOn, contentDescription = "Flash", tint = Color.Yellow)
            Text("PHOTO", color = Color.Yellow, fontSize = 12.sp)
            Icon(Icons.Default.CameraAlt, contentDescription = "Live", tint = Color.White)
        }

        // 3. الطبقة السفلية (التحكم)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // شريط الزوم
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                listOf(".5", "1x", "2", "3").forEach { zoom ->
                    Text(
                        text = zoom,
                        color = if (zoom == "1x") Color.Black else Color.White,
                        modifier = Modifier
                            .background(
                                if (zoom == "1x") Color.Yellow else Color.Transparent,
                                CircleShape
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // أزرار الأوضاع
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.padding(bottom = 20.dp)
            ) {
                listOf("CINEMATIC", "VIDEO", "PHOTO", "PORTRAIT", "PANO").forEach { mode ->
                    Text(
                        text = mode,
                        color = if (mode == "PHOTO") Color.Yellow else Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }
            }

            // زر الغالق وزر تبديل الكاميرا
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.size(50.dp))
                
                // زر الغالق (Shutter)
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(8.dp)
                        .background(Color.White, CircleShape)
                        .clickable {
                            // تنفيذ التقاط الصورة (من الجزء الثاني)
                            capturePhoto(context, imageCapture)
                        }
                )
                
                Icon(
                    Icons.Default.Sync,
                    contentDescription = "Switch Camera",
                    tint = Color.White,
                    modifier = Modifier.size(50.dp)
                )
            }
        }
    }
}
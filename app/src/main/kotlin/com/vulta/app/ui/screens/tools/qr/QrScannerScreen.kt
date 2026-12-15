package com.vulta.app.ui.screens.tools.qr

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.vulta.app.R
import com.vulta.app.core.util.Logx
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.theme.VultaSpacing
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * اسکنر QR (`docs/08` §۷٫۱۲) — CameraX + ZXing، بدون سرویس ابری.
 *
 * چرا دستی و نه ML Kit؟ هیچ فریمی از دوربین از دستگاه بیرون نمی‌رود (اصل «بدون
 * سرویس آنلاین» در PRD). ZXing کاملاً محلی است.
 *
 * نکات پیاده‌سازی:
 *  • **throttle:** حداکثر هر ۲۵۰ms یک فریم تحلیل می‌شود؛ وگرنه CPU داغ می‌شود و
 *    باتری می‌سوزد بدون اینکه سریع‌تر اسکن شود.
 *  • **YUV→Luminance دستی:** کانال Y استخراج می‌شود و `pixelStride` (۱ یا ۲)
 *    مدیریت می‌شود؛ خروجی یک آرایه‌ی فشرده با گام عرض است.
 *  • پس از اولین نتیجه، تحلیل متوقف می‌شود تا دوبار ذخیره نکنیم.
 *  • اجازه‌ی دوربین در لحظه‌ی ورود گرفته می‌شود و رد شدن، پیام روشن دارد.
 */
@Composable
fun QrScannerScreen(
    onBack: () -> Unit,
    onDecoded: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = com.vulta.app.ui.theme.VultaTheme.colors

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var denied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        denied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraPreview(onDecoded = onDecoded)
            ScannerOverlay()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(VultaSpacing.xxl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.NoPhotography,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(VultaSpacing.m))
                Text(
                    text = if (denied) {
                        stringResource(R.string.qr_permission_denied)
                    } else {
                        stringResource(R.string.qr_permission_needed)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(VultaSpacing.l))
                PrimaryButton(
                    text = stringResource(R.string.qr_grant),
                    onClick = { launcher.launch(Manifest.permission.CAMERA) }
                )
            }
        }

        // نوار بالا: بازگشت + چراغ
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VultaSpacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(
                icon = Icons.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                onClick = onBack,
                tint = Color.White
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.qr_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(48.dp))
        }
    }
}

/** پیش‌نمایش دوربین + تحلیل فریم. */
@Composable
private fun CameraPreview(onDecoded: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    // پرچم thread-safe: تحلیلگر روی ترد دیگری است، State کافی نیست
    val delivered = remember { AtomicBoolean(false) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(previewView) {
        // executor باید با همان اثر ساخته و بسته شود، وگرنه در ورود دوم
        // یک executor بسته‌شده استفاده می‌شود
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            val provider = runCatching { future.get() }.getOrNull() ?: return@Runnable

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analysis.setAnalyzer(
                analysisExecutor,
                QrAnalyzer(onResult = { text ->
                    // فقط یک‌بار تحویل بده
                    if (delivered.compareAndSet(false, true)) {
                        mainHandler.post { onDecoded(text) }
                    }
                })
            )

            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }.onFailure { error ->
                Logx.e("qr_camera", error::class.simpleName ?: "unknown")
            }
        }

        future.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { future.get().unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // کنترل چراغ، پایین‌چپ
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(VultaSpacing.l)
        ) {
            RoundIconButton(
                icon = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                contentDescription = stringResource(R.string.qr_torch),
                onClick = {
                    val control = camera?.cameraControl
                    torchOn = !torchOn
                    control?.enableTorch(torchOn)
                },
                tint = if (torchOn) Color(0xFFFFC145) else Color.White
            )
        }
    }
}

/** کادر هدف + راهنما. */
@Composable
private fun ScannerOverlay() {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.minDimension * 0.68f
            val left = (size.width - side) / 2f
            val top = (size.height - side) / 2f
            val length = side / 5f
            val stroke = 4.dp.toPx()
            val color = Color.White

            // چهار گوشه
            fun corner(startX: Float, startY: Float, dx: Float, dy: Float) {
                drawLine(
                    color = color,
                    start = Offset(startX, startY),
                    end = Offset(startX + dx, startY),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(startX, startY),
                    end = Offset(startX, startY + dy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }

            corner(left, top, length, length)
            corner(left + side, top, -length, length)
            corner(left, top + side, length, -length)
            corner(left + side, top + side, -length, -length)

            drawRect(
                color = color.copy(alpha = 0.15f),
                topLeft = Offset(left, top),
                size = Size(side, side),
                style = Stroke(width = stroke * 0.5f)
            )
        }

        Text(
            text = stringResource(R.string.qr_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp)
                .padding(horizontal = VultaSpacing.xxl)
        )

        Text(
            text = stringResource(R.string.qr_privacy),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = VultaSpacing.xxl)
                .padding(horizontal = VultaSpacing.xl)
        )
    }
}

/**
 * تحلیلگر فریم QR.
 *
 * استخراج روشنایی: کانال Y از `YUV_420_888`؛ اگر `pixelStride` دو باشد نویسه‌ها
 * با گام می‌خوانیم. خروجی **فشرده** است (گام = عرض) تا `PlanarYUVLuminanceSource`
 * بدون کراپ درست کار کند.
 */
private class QrAnalyzer(
    private val onResult: (String) -> Unit,
    private val throttleMs: Long = 250L
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    private var lastAttemptAt = 0L
    private var stopped = false

    override fun analyze(image: ImageProxy) {
        try {
            if (stopped) return
            val now = System.currentTimeMillis()
            if (now - lastAttemptAt < throttleMs) return
            lastAttemptAt = now

            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0) return

            val luminance = extractLuminance(image, width, height)
            val source = PlanarYUVLuminanceSource(
                luminance,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))

            val result = runCatching { reader.decodeWithState(bitmap) }.getOrNull()
            if (result != null) {
                val text = result.text
                if (!text.isNullOrBlank()) {
                    stopped = true
                    onResult(text)
                }
            } else {
                reader.reset()
            }
        } catch (error: Throwable) {
            Logx.e("qr_decode", error::class.simpleName ?: "unknown")
        } finally {
            image.close()
        }
    }

    private fun extractLuminance(image: ImageProxy, width: Int, height: Int): ByteArray {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        val out = ByteArray(width * height)
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        var index = 0
        for (row in 0 until height) {
            val rowStart = row * rowStride
            if (pixelStride == 1) {
                System.arraycopy(bytes, rowStart, out, index, width)
                index += width
            } else {
                var column = 0
                var source = rowStart
                while (column < width && source < bytes.size) {
                    out[index++] = bytes[source]
                    source += pixelStride
                    column++
                }
            }
        }
        return out
    }
}

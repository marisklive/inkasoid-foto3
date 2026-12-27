package com.example.inkasoidocr

import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class CameraScannerActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var targetBox: View
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var isTorchOn = false

    @Volatile private var liveRadio = ""
    @Volatile private var liveMeter = ""
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = FrameLayout(this)
        previewView = PreviewView(this)

        statusText = TextView(this).apply {
            text = "Meklē kodus...\nRadio: --- | Skaitītājs: ---"
            textSize = 15f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xCC111111.toInt())
            setPadding(24, 24, 24, 24)
        }
        val statusParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        )

        val torchBtn = Button(this).apply {
            text = "🔦 ZIBSPULDZE"
            textSize = 14f
            setPadding(20, 16, 20, 16)
            setBackgroundColor(0xCC222222.toInt())
            setTextColor(Color.WHITE)
        }
        val torchParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        ).apply {
            setMargins(24, 150, 24, 24)
        }

        targetBox = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(6, Color.GREEN)
                cornerRadius = 12f
            }
        }
        val boxParams = FrameLayout.LayoutParams(780, 170, Gravity.CENTER)

        val hintLabel = TextView(this).apply {
            text = "Ievieto 8 rādījuma ciparus zaļajā rāmītī"
            textSize = 14f
            setTextColor(Color.GREEN)
            setBackgroundColor(0x99000000.toInt())
            setPadding(16, 8, 16, 8)
        }
        val hintParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            topMargin = 135
        }

        val captureBtn = Button(this).apply {
            text = "NOLASĪT RĀDĪJUMU UN AIZPILDĪT"
            textSize = 17f
            setPadding(32, 36, 32, 36)
        }
        val captureParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )

        layout.addView(previewView)
        layout.addView(statusText, statusParams)
        layout.addView(torchBtn, torchParams)
        layout.addView(targetBox, boxParams)
        layout.addView(hintLabel, hintParams)
        layout.addView(captureBtn, captureParams)
        setContentView(layout)

        startCamera()

        previewView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
            }
            true
        }

        torchBtn.setOnClickListener {
            val cam = camera ?: return@setOnClickListener
            if (cam.cameraInfo.hasFlashUnit()) {
                isTorchOn = !isTorchOn
                cam.cameraControl.enableTorch(isTorchOn)
                torchBtn.text = if (isTorchOn) "🔦 ZIBSPULDZE: ON" else "🔦 ZIBSPULDZE"
            }
        }

        captureBtn.setOnClickListener {
            captureBtn.isEnabled = false
            captureBtn.text = "APSTRĀDĀ RULLĪŠUS..."
            captureAndReadRollers()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        analyzeLiveFrame(imageProxy)
                    }
                }

            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture,
                imageAnalyzer
            )

            val maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
            if (maxZoom >= 2.0f) {
                camera?.cameraControl?.setZoomRatio(2.0f)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyzeLiveFrame(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        val scanner = BarcodeScanning.getClient()

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                var updated = false
                for (barcode in barcodes) {
                    val digits = barcode.rawValue?.filter { it.isDigit() } ?: continue
                    if (digits.length == 7 && liveRadio != digits) {
                        liveRadio = digits
                        updated = true
                    } else if (digits.length == 8 && !digits.startsWith("00") && liveMeter != digits) {
                        liveMeter = digits
                        updated = true
                    }
                }
                if (updated) {
                    runOnUiThread {
                        val rText = if (liveRadio.isNotEmpty()) "✅ $liveRadio" else "---"
                        val mText = if (liveMeter.isNotEmpty()) "✅ $liveMeter" else "---"
                        statusText.text = "Kodi noķerti!\nRadio: $rText | Skaitītājs: $mText"
                        if (liveRadio.isNotEmpty() && liveMeter.isNotEmpty()) {
                            statusText.setBackgroundColor(0xCC1B5E20.toInt())
                        }
                    }
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun captureAndReadRollers() {
        val capture = imageCapture ?: return
        capture.takePicture(ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageCapturedCallback() {
            @OptIn(ExperimentalGetImage::class)
            override fun onCaptureSuccess(imageProxy: ImageProxy) {
                val bitmap = imageProxyToBitmap(imageProxy)
                imageProxy.close()

                if (bitmap == null) {
                    finish()
                    return
                }

                val croppedRollers = cropAndEnhanceRollers(bitmap)
                val rollerImage = InputImage.fromBitmap(croppedRollers, 0)
                val fullImage = InputImage.fromBitmap(bitmap, 0)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

                recognizer.process(rollerImage).addOnSuccessListener { rollerText ->
                    var foundIndication = extract8DigitIndication(rollerText.text)

                    recognizer.process(fullImage).addOnSuccessListener { fullText ->
                        for (block in fullText.textBlocks) {
                            for (line in block.lines) {
                                val norm = normalizeOcrDigits(line.text)
                                if (norm.length == 8) {
                                    if (!norm.startsWith("00") && liveMeter.isEmpty()) {
                                        liveMeter = norm
                                    } else if (norm.startsWith("00") && foundIndication.isEmpty()) {
                                        foundIndication = DataHolder.formatIndication(norm)
                                    }
                                } else if (norm.length == 7 && liveRadio.isEmpty()) {
                                    liveRadio = norm
                                }
                            }
                        }

                        DataHolder.radioNumber = liveRadio
                        DataHolder.meterNumber = liveMeter
                        DataHolder.meterIndication = foundIndication
                        DataHolder.shouldFill = true

                        Toast.makeText(
                            this,
                            "R: $liveRadio | S: $liveMeter | M3: $foundIndication",
                            Toast.LENGTH_LONG
                        ).show()

                        finish()
                    }
                }
            }
        })
    }

    private fun extract8DigitIndication(rawText: String): String {
        val normalized = normalizeOcrDigits(rawText)
        if (normalized.length >= 8) {
            return DataHolder.formatIndication(normalized.substring(0, 8))
        }
        return ""
    }

    private fun normalizeOcrDigits(input: String): String {
        return input
            .replace("O", "0", ignoreCase = true)
            .replace("o", "0")
            .replace("D", "0")
            .replace("Q", "0")
            .replace("I", "1")
            .replace("l", "1")
            .replace("|", "1")
            .replace("Z", "2")
            .replace("S", "5")
            .replace("B", "8")
            .filter { it.isDigit() }
    }

    private fun cropAndEnhanceRollers(source: Bitmap): Bitmap {
        val cropW = (source.width * 0.72).toInt()
        val cropH = (source.height * 0.16).toInt()
        val startX = (source.width - cropW) / 2
        val startY = (source.height - cropH) / 2

        val cropped = Bitmap.createBitmap(source, startX, startY, cropW, cropH)
        val enhanced = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(enhanced)
        val paint = Paint()

        val contrast = 2.2f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix(floatArrayOf(
            0.33f * contrast, 0.59f * contrast, 0.08f * contrast, 0f, translate,
            0.33f * contrast, 0.59f * contrast, 0.08f * contrast, 0f, translate,
            0.33f * contrast, 0.59f * contrast, 0.08f * contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        return enhanced
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val yBuffer = imageProxy.planes.get(0).buffer
        val uBuffer = imageProxy.planes.get(1).buffer
        val vBuffer = imageProxy.planes.get(2).buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 95, out)
        val bytes = out.toByteArray()
        val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

        val matrix = Matrix()
        matrix.postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
        return Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        analysisExecutor.shutdown()
    }
}

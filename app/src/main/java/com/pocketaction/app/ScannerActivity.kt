package com.pocketaction.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class ScannerActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val finished = AtomicBoolean(false)
    private val resourceLock = Any()
    private var activeRecognitionTasks = 0
    private var recognizersClosed = false
    private var qrScanner: BarcodeScanner? = null
    private var textRecognizer: TextRecognizer? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var mode: String = MODE_QR

    @ExperimentalGetImage
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_QR
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Camera permission is required to scan", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        buildScannerUi()
        startCamera()
    }

    private fun buildScannerUi() {
        window.statusBarColor = Color.BLACK
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(24))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xD9101A4A.toInt())
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0x667FAEFF)
            }
        }
        val title = TextView(this).apply {
            text = if (mode == MODE_QR) "Scan QR Code" else "Camera Text Scan"
            textSize = 20f
            setTextColor(Color.WHITE)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        header.addView(title)
        status = TextView(this).apply {
            text = if (mode == MODE_QR) "Place a QR code inside the camera view." else "Point the camera at clear, readable text."
            textSize = 13f
            setTextColor(0xFFE6EEFF.toInt())
            setPadding(0, dp(6), 0, 0)
            contentDescription = text
            accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        header.addView(status)
        overlay.addView(header, LinearLayout.LayoutParams(-1, -2))
        val close = TextView(this).apply {
            text = "Close Scanner"
            textSize = 15f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(13), dp(24), dp(13))
            minimumHeight = dp(48)
            minimumWidth = dp(48)
            contentDescription = "Close scanner and return"
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF0878F9.toInt(), 0xFF0758D6.toInt())
            ).apply { cornerRadius = dp(16).toFloat() }
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }
        val bottom = FrameLayout(this).apply {
            addView(close, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        overlay.addView(bottom, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    @ExperimentalGetImage
    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (finished.get() || isFinishing || isDestroyed) return@addListener
            try {
                val provider = providerFuture.get()
                if (finished.get() || isFinishing || isDestroyed) return@addListener

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyzeFrame(proxy) }

                if (finished.get() || isFinishing || isDestroyed) {
                    analysis.clearAnalyzer()
                    return@addListener
                }
                cameraProvider = provider
                imageAnalysis = analysis
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (error: Exception) {
                if (!finished.get() && !isFinishing && !isDestroyed) {
                    status.text = "Camera unavailable. Check permission and try again."
                    status.setTextColor(0xFFFFD6D6.toInt())
                }
                android.util.Log.e("PocketScanner", "Camera start failed", error)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @ExperimentalGetImage
    private fun analyzeFrame(proxy: androidx.camera.core.ImageProxy) {
        if (finished.get() || !busy.compareAndSet(false, true)) {
            closeFrame(proxy)
            return
        }

        var taskCounted = false
        try {
            val mediaImage = proxy.image
            if (mediaImage == null) {
                completeFrame(proxy)
                return
            }
            val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
            if (mode == MODE_QR) {
                val task = synchronized(resourceLock) {
                    if (finished.get() || recognizersClosed) {
                        null
                    } else {
                        val scanner = qrScanner ?: BarcodeScanning.getClient().also { qrScanner = it }
                        activeRecognitionTasks++
                        taskCounted = true
                        scanner.process(image)
                    }
                }
                if (task == null) {
                    completeFrame(proxy)
                    return
                }
                task.addOnSuccessListener { codes ->
                    val value = codes.firstNotNullOfOrNull { it.rawValue }
                    if (!value.isNullOrBlank()) finishWithResult(value)
                }.addOnFailureListener {
                    android.util.Log.w("PocketScanner", "QR analysis failed", it)
                }.addOnCompleteListener {
                    completeRecognition(proxy)
                }
            } else {
                val task = synchronized(resourceLock) {
                    if (finished.get() || recognizersClosed) {
                        null
                    } else {
                        val recognizer = textRecognizer
                            ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also { textRecognizer = it }
                        activeRecognitionTasks++
                        taskCounted = true
                        recognizer.process(image)
                    }
                }
                if (task == null) {
                    completeFrame(proxy)
                    return
                }
                task.addOnSuccessListener { result ->
                    if (result.text.isNotBlank() && result.text.length >= 4) finishWithResult(result.text)
                }.addOnFailureListener {
                    android.util.Log.w("PocketScanner", "Text analysis failed", it)
                }.addOnCompleteListener {
                    completeRecognition(proxy)
                }
            }
        } catch (error: Exception) {
            android.util.Log.w("PocketScanner", "Frame analysis setup failed", error)
            if (taskCounted) {
                synchronized(resourceLock) {
                    activeRecognitionTasks--
                    closeRecognizersIfIdleLocked()
                }
            }
            completeFrame(proxy)
        }
    }

    private fun completeRecognition(proxy: androidx.camera.core.ImageProxy) {
        synchronized(resourceLock) {
            activeRecognitionTasks--
            closeRecognizersIfIdleLocked()
        }
        completeFrame(proxy)
    }

    private fun completeFrame(proxy: androidx.camera.core.ImageProxy) {
        try {
            proxy.close()
        } catch (error: Exception) {
            android.util.Log.w("PocketScanner", "Unable to close camera frame", error)
        } finally {
            busy.set(false)
        }
    }

    private fun closeFrame(proxy: androidx.camera.core.ImageProxy) {
        try {
            proxy.close()
        } catch (error: Exception) {
            android.util.Log.w("PocketScanner", "Unable to close camera frame", error)
        }
    }

    private fun finishWithResult(value: String) {
        if (!finished.compareAndSet(false, true)) return
        runOnUiThread {
            if (!isDestroyed) {
                setResult(RESULT_OK, intent.putExtra(EXTRA_RESULT, value))
                finish()
            }
        }
    }

    private fun closeRecognizersIfIdleLocked() {
        if (!finished.get() || activeRecognitionTasks != 0 || recognizersClosed) return
        recognizersClosed = true
        qrScanner?.close()
        qrScanner = null
        textRecognizer?.close()
        textRecognizer = null
    }

    override fun onDestroy() {
        finished.set(true)
        imageAnalysis?.clearAnalyzer()
        cameraProvider?.unbindAll()
        synchronized(resourceLock) {
            closeRecognizersIfIdleLocked()
        }
        executor.shutdown()
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_MODE = "scanner_mode"
        const val EXTRA_RESULT = "scanner_result"
        const val MODE_QR = "qr"
        const val MODE_TEXT = "text"
    }
}

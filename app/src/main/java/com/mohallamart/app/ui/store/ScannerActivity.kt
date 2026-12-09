package com.mohallamart.app.ui.store

import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Camera
import android.view.View
import android.view.MotionEvent
import android.util.Size
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import com.mohallamart.app.util.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.mohallamart.app.databinding.ActivityScannerBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** ML Kit barcode scanner. Result: EXTRA_CODE me barcode. */
class ScannerActivity : BaseActivity() {

    companion object {
        const val EXTRA_CODE = "code"
        private val CODE_RE = Regex("^[0-9A-Za-z\\-]{4,32}$")
    }

    private lateinit var b: ActivityScannerBinding
    private lateinit var executor: ExecutorService
    private val scanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(
                Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_ITF
            ).build()
        )
    }
    @Volatile private var done = false
    private var camera: Camera? = null
    private var torchOn = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCamera()
        else MaterialAlertDialogBuilder(this)
            .setTitle(tr("Camera permission needed", "कैमरे की अनुमति चाहिए"))
            .setMessage(tr("Allow the camera to scan barcodes. You can also type the code by hand.", "बारकोड स्कैन करने के लिए कैमरे की अनुमति दें। चाहें तो कोड हाथ से भी लिख सकते हैं।"))
            .setPositiveButton(tr("Type the code", "कोड लिखें")) { _, _ -> askManual() }
            .setNegativeButton(tr("Back", "वापस")) { _, _ -> finish() }
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityScannerBinding.inflate(layoutInflater)
        setContentView(b.root)
        executor = Executors.newSingleThreadExecutor()
        b.btnManual.setOnClickListener { askManual() }
        b.btnScanClose.setOnClickListener { finish() }
        b.btnTorch.setOnClickListener {
            torchOn = !torchOn
            camera?.cameraControl?.enableTorch(torchOn)
            b.btnTorch.alpha = if (torchOn) 1f else 0.6f
        }
        // screen par tap = us jagah focus
        b.previewView.setOnTouchListener { v, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                val p = b.previewView.meteringPointFactory.createPoint(e.x, e.y)
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(p).build())
                v.performClick()
            }
            true
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(b.previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(1280, 720))        // chhote barcode ke liye zyada resolution
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                b.btnTorch.visibility = if (camera?.cameraInfo?.hasFlashUnit() == true) View.VISIBLE else View.GONE
            } catch (e: Exception) {
                toast(tr("Couldn't start the camera. Type the code by hand.", "कैमरा शुरू नहीं हो पाया। कोड हाथ से लिखें।"))
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null || done) { proxy.close(); return }
        val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        scanner.process(img)
            .addOnSuccessListener { codes ->
                val v = codes.firstOrNull { it.rawValue?.trim()?.let { s -> CODE_RE.matches(s) } == true }?.rawValue?.trim()
                if (v != null && !done) { done = true; finishWith(v) }
            }
            .addOnCompleteListener { proxy.close() }
    }

    @Suppress("DEPRECATION")
    private fun buzz() {
        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
            else vib.vibrate(70)
        } catch (e: Exception) { }
    }

    private fun finishWith(code: String) {
        runOnUiThread {
            buzz()
            setResult(RESULT_OK, Intent().putExtra(EXTRA_CODE, code))
            finish()
        }
    }

    private fun askManual() {
        val et = EditText(this).apply { inputType = InputType.TYPE_CLASS_TEXT; hint = tr("Barcode number", "बारकोड नंबर"); maxLines = 1 }
        val box = FrameLayout(this).apply { setPadding(56, 24, 56, 0); addView(et) }
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Type the barcode", "बारकोड हाथ से लिखें"))
            .setView(box)
            .setPositiveButton(tr("Next", "आगे")) { _, _ ->
                val c = et.text.toString().trim()
                if (CODE_RE.matches(c)) { done = true; finishWith(c) } else toast(tr("Barcode must be 4–32 letters/digits", "बारकोड 4–32 अक्षर/अंकों का होना चाहिए"))
            }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
        scanner.close()
    }
}

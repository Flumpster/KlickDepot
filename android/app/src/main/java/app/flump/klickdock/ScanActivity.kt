package app.flump.klickdock

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * The camera screen used by the password vault. It reads either an authenticator QR code ("qr") or the number and expiry date
 * printed on a bank card ("card"). Everything is worked out on the phone. No picture is saved or sent anywhere.
 * Answers with the text it found, or nothing if the person backed out.
 */
class ScanActivity : ComponentActivity() {
    private val pool = Executors.newSingleThreadExecutor()
    private var camera: Camera? = null
    private var barcode: BarcodeScanner? = null
    private var text: TextRecognizer? = null
    @Volatile private var finished = false
    private lateinit var kind: String

    // card reading: the same number has to be read twice in a row before it is trusted
    private var lastNum = ""
    private var seen = 0
    private var expiry = ""
    private var firstSeenAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = intent.getStringExtra("kind") ?: "qr"
        if (kind == "card") window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dark = intent.getBooleanExtra("dark", true)
        val accent = intent.getIntExtra("accent", 0xFFFFB224.toInt())

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        val pv = PreviewView(this)
        pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        root.addView(pv, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(Frame(this, kind == "card", accent), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val d = resources.displayMetrics.density
        val hint = TextView(this)
        hint.text = if (kind == "card") "Hold the front of the card inside the frame" else "Point the camera at the QR code"
        hint.setTextColor(Color.WHITE); hint.textSize = 16f; hint.gravity = Gravity.CENTER
        hint.setPadding((24 * d).toInt(), (14 * d).toInt(), (24 * d).toInt(), (14 * d).toInt())
        root.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).also { it.topMargin = (72 * d).toInt() })

        val sub = TextView(this)
        sub.text = if (kind == "card") "Read on this phone only. Nothing is saved or sent." else "Read on this phone only."
        sub.setTextColor(0xCCFFFFFF.toInt()); sub.textSize = 13f; sub.gravity = Gravity.CENTER
        root.addView(sub, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).also { it.bottomMargin = (110 * d).toInt() })

        val close = pillButton("Cancel", accent, false) { done(null) }
        root.addView(close, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (46 * d).toInt(), Gravity.BOTTOM or Gravity.START).also { it.leftMargin = (24 * d).toInt(); it.bottomMargin = (40 * d).toInt() })
        val torch = pillButton("Light", accent, true) { v ->
            val c = camera ?: return@pillButton
            val on = c.cameraInfo.torchState.value != 1
            c.cameraControl.enableTorch(on)
            (v as TextView).text = if (on) "Light on" else "Light"
        }
        root.addView(torch, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (46 * d).toInt(), Gravity.BOTTOM or Gravity.END).also { it.rightMargin = (24 * d).toInt(); it.bottomMargin = (40 * d).toInt() })
        setContentView(root)

        if (kind == "card") text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        else barcode = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())

        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            try {
                val provider = fut.get()
                val prev = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                val an = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                an.setAnalyzer(pool) { p -> analyse(p) }
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, prev, an)
            } catch (e: Exception) { done(null) }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun analyse(p: ImageProxy) {
        val media = p.image
        if (finished || media == null) { p.close(); return }
        val img = InputImage.fromMediaImage(media, p.imageInfo.rotationDegrees)
        if (kind == "card") {
            text!!.process(img)
                .addOnSuccessListener { r -> if (!finished) onCardText(r.text) }
                .addOnCompleteListener { p.close() }
        } else {
            barcode!!.process(img)
                .addOnSuccessListener { list ->
                    val v = list.firstOrNull { !it.rawValue.isNullOrEmpty() }?.rawValue
                    if (v != null && !finished) done(JSONObject().put("text", v).toString())
                }
                .addOnCompleteListener { p.close() }
        }
    }

    private fun luhn(n: String): Boolean {
        var sum = 0; var alt = false
        for (i in n.length - 1 downTo 0) {
            var d = n[i] - '0'
            if (alt) { d *= 2; if (d > 9) d -= 9 }
            sum += d; alt = !alt
        }
        return sum % 10 == 0
    }

    private fun onCardText(raw: String) {
        var num = ""
        for (m in Regex("(?:\\d[ \\-]?){13,19}").findAll(raw)) {
            val digits = m.value.filter { it.isDigit() }
            if (digits.length in 13..19 && luhn(digits)) { num = digits; break }
        }
        // an expiry such as 08/27 or 08/2027, not part of the number itself
        val rest = if (num.isEmpty()) raw else raw.replace(Regex("(?:\\d[ \\-]?){13,19}"), " ")
        val ex = Regex("(?<!\\d)(0[1-9]|1[0-2])\\s?[/\\-]\\s?(\\d{4}|\\d{2})(?!\\d)").find(rest)
        if (ex != null) expiry = ex.groupValues[1] + "/" + ex.groupValues[2]
        if (num.isEmpty()) return
        if (num == lastNum) seen++ else { lastNum = num; seen = 1; firstSeenAt = System.currentTimeMillis() }
        // trusted after two matching reads, and a short wait for the expiry date if it wasn't seen yet
        if (seen >= 2 && (expiry.isNotEmpty() || System.currentTimeMillis() - firstSeenAt > 2500)) {
            val o = JSONObject().put("number", num)
            if (expiry.isNotEmpty()) {
                val p = expiry.split("/")
                o.put("month", p[0].toInt().toString())
                o.put("year", if (p[1].length == 2) "20" + p[1] else p[1])
            }
            done(o.toString())
        }
    }

    private fun done(json: String?) {
        if (finished) return
        finished = true
        runOnUiThread {
            if (json == null) setResult(RESULT_CANCELED) else setResult(RESULT_OK, Intent().putExtra("json", json))
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { barcode?.close() } catch (e: Exception) { }
        try { text?.close() } catch (e: Exception) { }
        pool.shutdown()
    }

    private fun pillButton(label: String, accent: Int, filled: Boolean, click: (View) -> Unit): TextView {
        val d = resources.displayMetrics.density
        val t = TextView(this)
        t.text = label; t.textSize = 15f; t.typeface = Typeface.DEFAULT_BOLD; t.gravity = Gravity.CENTER
        t.setPadding((22 * d).toInt(), 0, (22 * d).toInt(), 0)
        t.setTextColor(if (filled) 0xFF140E00.toInt() else Color.WHITE)
        val bg = android.graphics.drawable.GradientDrawable()
        bg.cornerRadius = 40 * d
        if (filled) bg.setColor(accent) else { bg.setColor(0x66000000); bg.setStroke((1 * d).toInt().coerceAtLeast(1), 0x88FFFFFF.toInt()) }
        t.background = bg
        t.setOnClickListener { click(it) }
        return t
    }

    /** The dimmed surround with a clear window in the middle, and corner marks. */
    private class Frame(ctx: Context, val card: Boolean, val accent: Int) : View(ctx) {
        private val dim = Paint().apply { color = 0x99000000.toInt() }
        private val clear = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
        private val line = Paint().apply { color = accent; style = Paint.Style.STROKE; strokeWidth = 5f * resources.displayMetrics.density; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
        init { setLayerType(LAYER_TYPE_SOFTWARE, null) }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val d = resources.displayMetrics.density
            val fw = if (card) minOf(w * 0.88f, 520 * d) else minOf(w, h) * 0.66f
            val fh = if (card) fw / 1.586f else fw
            val r = RectF((w - fw) / 2, (h - fh) / 2 - 20 * d, (w + fw) / 2, (h + fh) / 2 - 20 * d)
            c.drawRect(0f, 0f, w, h, dim)
            c.drawRoundRect(r, 18 * d, 18 * d, clear)
            val a = 28 * d
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = if (sx < 0) r.left else r.right; val y = if (sy < 0) r.top else r.bottom
                c.drawLine(x, y + sy * (-a), x, y, line)
                c.drawLine(x, y, x + sx * (-a), y, line)
            }
        }
    }
}

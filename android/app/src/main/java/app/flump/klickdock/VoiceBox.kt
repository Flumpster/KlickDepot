package app.flump.klickdock

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** KlickDock's own voice search box: a rounded card with a microphone whose rings follow how loud you speak. */
class VoiceBox(private val act: Activity, private val light: Boolean, private val accent: Int, private val onText: (String) -> Unit) {
    private fun dp(v: Int): Int = (v * act.resources.displayMetrics.density).toInt()
    private var dialog: Dialog? = null
    private var rec: SpeechRecognizer? = null
    private lateinit var status: TextView
    private lateinit var words: TextView
    private lateinit var mic: MicView
    private var finished = false

    private val card = if (light) 0xFFFFFFFF.toInt() else 0xFF171A21.toInt()
    private val line = if (light) 0xFFD8D2C4.toInt() else 0xFF2A2F3A.toInt()
    private val ink = if (light) 0xFF181A20.toInt() else 0xFFEEF1F6.toInt()
    private val muted = if (light) 0xFF5F6676.toInt() else 0xFF98A1B3.toInt()

    /** The rings: three bold circles around the disc that spread out and brighten with the voice level, then fade back. */
    private inner class MicView(ctx: Context) : View(ctx) {
        var target = 0f
        private var lvl = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glyph = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tick = object : Runnable {
            override fun run() {
                lvl += (target - lvl) * (if (target > lvl) 0.35f else 0.06f)
                target *= 0.97f
                invalidate()
                if (isAttachedToWindow) postOnAnimation(this)
            }
        }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); postOnAnimation(tick) }
        override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }
        override fun onDraw(c: Canvas) {
            val cx = width / 2f; val cy = height / 2f
            val r = dp(38).toFloat()
            p.style = Paint.Style.STROKE; p.shader = null
            // three bold rings that thicken, brighten and reach further the louder you speak (they stay inside the box's height)
            for (i in 0..2) {
                val spread = r * (1.1f + (0.2f + 0.2f * i) * lvl * 1.8f)
                p.strokeWidth = dp(1) + dp(3) * lvl
                p.color = accent; p.alpha = (255 * minOf(1f, 0.25f + 0.75f * lvl) * (1f - i * 0.25f)).toInt().coerceIn(0, 255)
                c.drawCircle(cx, cy, spread, p)
            }
            val hsv = FloatArray(3); Color.colorToHSV(accent, hsv); hsv[0] = (hsv[0] - 18f + 360f) % 360f
            p.style = Paint.Style.FILL; p.alpha = 255
            p.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, accent, Color.HSVToColor(hsv), Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r * (1f + 0.04f * lvl), p)
            p.shader = null
            glyph.color = 0xFF1B1204.toInt(); glyph.style = Paint.Style.FILL
            val s = dp(34) / 24f
            c.save(); c.translate(cx - 12f * s, cy - 12f * s); c.scale(s, s)
            c.drawRoundRect(RectF(9f, 2f, 15f, 14f), 3f, 3f, glyph)
            glyph.style = Paint.Style.STROKE; glyph.strokeWidth = 2f; glyph.strokeCap = Paint.Cap.ROUND
            c.drawArc(RectF(5f, 6f, 19f, 18f), 0f, 180f, false, glyph)
            val st = Path(); st.moveTo(12f, 18f); st.lineTo(12f, 22f); st.moveTo(8f, 22f); st.lineTo(16f, 22f)
            c.drawPath(st, glyph)
            c.restore()
        }
    }

    private fun label(t: String, sp: Float, color: Int, bold: Boolean = false): TextView {
        val v = TextView(act); v.text = t; v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); v.setTextColor(color); v.gravity = Gravity.CENTER
        if (bold) v.typeface = Typeface.DEFAULT_BOLD
        return v
    }

    /** Returns false when this phone has no speech recogniser, so the caller can use the system box instead. */
    fun show(): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(act)) return false
        val d = Dialog(act)
        dialog = d
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val root = FrameLayout(act)
        root.setOnClickListener { close() }
        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(24), dp(20), dp(18))
        col.background = GradientDrawable().also { it.setColor(card); it.cornerRadius = dp(28).toFloat(); it.setStroke(dp(1), line) }
        col.elevation = dp(16).toFloat()
        col.isClickable = true
        status = label("LISTENING", 12f, accent, true); status.letterSpacing = 0.09f
        mic = MicView(act)
        words = label("Search or type an address", 19f, muted)
        words.minHeight = dp(54)
        val lang = label(Locale.getDefault().displayName.replaceFirstChar { it.uppercase() }, 12f, muted)
        val cancel = label("Cancel", 15f, ink, true)
        cancel.background = GradientDrawable().also { it.setColor(Color.TRANSPARENT); it.cornerRadius = dp(14).toFloat(); it.setStroke(dp(1), line) }
        cancel.setOnClickListener { close() }
        col.addView(status, LinearLayout.LayoutParams(-1, -2))
        col.addView(mic, LinearLayout.LayoutParams(-1, dp(170)))
        col.addView(words, LinearLayout.LayoutParams(-1, -2))
        col.addView(lang, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(6); it.bottomMargin = dp(14) })
        col.addView(cancel, LinearLayout.LayoutParams(-1, dp(42)))
        val w = minOf(act.resources.displayMetrics.widthPixels - dp(48), dp(400))
        root.addView(col, FrameLayout.LayoutParams(w, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = dp(70) })
        d.setContentView(root)
        d.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.setDimAmount(if (light) 0.35f else 0.55f)
        }
        d.setOnCancelListener { close() }
        d.show()

        val r = SpeechRecognizer.createSpeechRecognizer(act)
        rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { mic.target = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { mic.target = 0f }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                val pr = partialResults ?: return
                // The recogniser splits a running sentence in two: the words it is sure of, and the ones it is still working out.
                // Showing only the first part is what left "what is the" on screen, so both are joined.
                val sure = pr.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                val raw = pr.get("android.speech.extra.UNSTABLE_TEXT")
                val rest = (if (raw is java.util.ArrayList<*>) raw.firstOrNull()?.toString() else raw?.toString()) ?: ""
                val t = (sure.trim() + " " + rest.trim()).trim()
                if (t.isNotEmpty()) { words.text = t; words.setTextColor(ink) }
            }
            override fun onResults(results: Bundle?) {
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrEmpty()) { fail("Didn’t catch that"); return }
                finished = true
                status.text = "OPENING…"
                words.text = t; words.setTextColor(ink)
                close()
                onText(t)
            }
            override fun onError(error: Int) {
                if (finished) return
                fail(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "Didn’t catch that" else "Voice search isn’t available right now")
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        // wait longer through a pause before deciding the sentence is finished (the default is well under a second)
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.packageName)
        r.startListening(i)
        return true
    }

    private fun fail(msg: String) {
        if (finished) return
        status.text = "NOTHING HEARD"
        words.text = msg; words.setTextColor(muted)
        mic.target = 0f
        mic.postDelayed({ close() }, 1400)
    }

    fun close() {
        finished = true
        try { rec?.cancel(); rec?.destroy() } catch (e: Exception) { }
        rec = null
        try { dialog?.dismiss() } catch (e: Exception) { }
        dialog = null
    }
}

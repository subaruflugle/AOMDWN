package com.aomdwn.browser

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Every dialog in the app: one floating card with the same colours, corners, hairline border and
 * soft shadow as the overflow menu, no dim behind it, and the same entrance (96% -> 100% while it
 * fades in). The overflow menu itself is built here too, so the two can never drift apart.
 */
object Dlg {

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()

    fun alpha(color: Int, a: Float): Int =
        Color.argb((a * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    fun cardBg(c: Context): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(c, 20).toFloat()
        setColor(if (Pal.night(c)) Color.parseColor("#1E1E21") else Color.WHITE)
        setStroke(dp(c, 1), Pal.line(c))
    }

    fun ripple(c: Context, radius: Int = 14): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(alpha(Pal.accent(c), 0.16f)), null,
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, radius).toFloat()
            setColor(Color.WHITE)
        })

    fun animOn(c: Context): Boolean = try {
        Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    } catch (e: Exception) {
        true
    }

    /** The card fades and grows in; rows can come in one after another. */
    fun enter(c: Context, card: View, rows: List<View> = emptyList(), fromTop: Boolean = false) {
        if (!animOn(c)) return
        card.alpha = 0f
        card.scaleX = 0.96f
        card.scaleY = 0.96f
        card.translationY = dp(c, if (fromTop) -10 else 12).toFloat()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(200).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        rows.forEachIndexed { i, r ->
            r.alpha = 0f
            r.translationY = dp(c, 8).toFloat()
            r.animate().alpha(1f).translationY(0f).setStartDelay(40L + i * 25L).setDuration(140).start()
        }
    }

    fun exit(c: Context, card: View, then: () -> Unit) {
        if (!animOn(c)) {
            then(); return
        }
        card.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f)
            .setDuration(120).withEndAction { then() }.start()
    }

    private fun titleView(c: Context, text: String): TextView = TextView(c).apply {
        this.text = text
        setTextColor(Pal.text(c))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTypeface(null, Typeface.BOLD)
        setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 2))
    }

    private fun messageView(c: Context, text: String): TextView = TextView(c).apply {
        this.text = text
        setTextColor(Pal.muted(c))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setLineSpacing(dp(c, 4).toFloat(), 1f)
        setPadding(dp(c, 18), dp(c, 6), dp(c, 18), dp(c, 10))
    }

    fun divider(c: Context): View = View(c).apply { setBackgroundColor(Pal.line(c)) }

    private fun dividerView(c: Context): View {
        val d = divider(c)
        d.layoutParams = LinearLayout.LayoutParams(-1, dp(c, 1)).also {
            it.marginStart = dp(c, 18); it.marginEnd = dp(c, 18)
        }
        return d
    }

    fun row(c: Context, text: String, accent: Boolean = false, bold: Boolean = false,
            onClick: (() -> Unit)? = null): TextView = TextView(c).apply {
        this.text = text
        setTextColor(if (accent) Pal.accent(c) else Pal.text(c))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13))
        background = ripple(c)
        isClickable = onClick != null
        if (onClick != null) setOnClickListener { onClick() }
    }

    // ------------------------------------------------------------------ the card itself

    class Card(val dialog: Dialog, val card: LinearLayout, val body: LinearLayout, val ctx: Context,
               val rows: MutableList<View>)

    private fun shell(c: Context, widthDp: Int): Card {
        val d = Dialog(c)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(c)
        root.isClickable = true
        root.setOnClickListener { close(d) }
        val card = LinearLayout(c)
        card.orientation = LinearLayout.VERTICAL
        card.background = cardBg(c)
        card.elevation = dp(c, 14).toFloat()
        card.clipToOutline = false
        card.isClickable = true
        card.setOnClickListener { }
        val body = LinearLayout(c)
        body.orientation = LinearLayout.VERTICAL
        card.addView(body, LinearLayout.LayoutParams(-1, -2))
        val lp = FrameLayout.LayoutParams(dp(c, widthDp), -2, Gravity.CENTER)
        root.addView(card, lp)
        d.setContentView(root)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0f)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.CENTER)
        }
        d.setCanceledOnTouchOutside(true)
        return Card(d, card, body, c, ArrayList())
    }

    private fun close(d: Dialog) = d.dismiss()

    private fun finish(card: Card) {
        card.dialog.show()
        enter(card.ctx, card.card, card.rows)
    }

    /** Two text buttons at the bottom end of the card. */
    private fun buttons(card: Card, ok: String?, cancel: String?, onOk: (() -> Unit)?) {
        val c = card.ctx
        val row = LinearLayout(c)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        row.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 10))
        fun btn(label: String, accent: Boolean, act: () -> Unit): TextView =
            TextView(c).apply {
                text = label
                setTextColor(if (accent) Pal.accent(c) else Pal.muted(c))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9))
                background = ripple(c, 12)
                setOnClickListener { act() }
            }
        if (cancel != null) row.addView(btn(cancel, false) { card.dialog.dismiss() })
        if (ok != null) row.addView(btn(ok, true) { card.dialog.dismiss(); onOk?.invoke() })
        card.card.addView(row)
        card.rows.add(row)
    }

    // ------------------------------------------------------------------ the four shapes used in the app

    fun message(c: Context, title: String?, text: String, ok: String, cancel: String?, onOk: () -> Unit): Dialog {
        val card = shell(c, 300)
        if (title != null) card.body.addView(titleView(c, title))
        card.body.addView(messageView(c, text))
        buttons(card, ok, cancel, onOk)
        finish(card)
        return card.dialog
    }

    fun list(c: Context, title: String?, items: List<String>,
             negative: Pair<String, () -> Unit>? = null, onPick: (Int) -> Unit): Dialog {
        val card = shell(c, 300)
        if (title != null) card.body.addView(titleView(c, title))
        items.forEachIndexed { i, label ->
            if (i > 0) card.body.addView(dividerView(c))
            val r = row(c, label) { onPick(i) }
            card.body.addView(r)
            card.rows.add(r)
        }
        if (negative != null) {
            card.body.addView(dividerView(c))
            val r = row(c, negative.first, accent = false) { negative.second() }
            card.body.addView(r)
            card.rows.add(r)
        }
        finish(card)
        return card.dialog
    }

    fun custom(c: Context, title: String?, content: View, ok: String?, onOk: (() -> Unit)?,
               cancel: String?, extra: View? = null): Dialog {
        val card = shell(c, 320)
        if (title != null) card.body.addView(titleView(c, title))
        val holder = FrameLayout(c)
        holder.setPadding(dp(c, 18), dp(c, 4), dp(c, 18), dp(c, 4))
        holder.addView(content, FrameLayout.LayoutParams(-1, -2))
        card.body.addView(holder)
        if (extra != null) card.body.addView(extra)
        buttons(card, ok, cancel, onOk)
        finish(card)
        return card.dialog
    }

    /** A text field in the card's own language: surface fill, hairline border, LTR text. */
    fun field(c: Context, value: String): EditText = EditText(c).apply {
        setText(value)
        textDirection = View.TEXT_DIRECTION_LTR
        setTextColor(Pal.text(c))
        setHintTextColor(Pal.muted(c))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(Typeface.MONOSPACE)
        setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, 12).toFloat()
            setColor(if (Pal.night(c)) Color.parseColor("#171718") else Color.parseColor("#F1F1F1"))
            setStroke(dp(c, 1), Pal.line(c))
        }
    }

    // ------------------------------------------------------------------ the overflow menu

    /** The overflow menu as an overlay on the window: no dim, one card, the same entrance. */
    fun menuOverlay(c: Context, root: ViewGroup, anchor: View, items: List<Pair<String, () -> Unit>>,
                    widthDp: Int = 272): View {
        val overlay = FrameLayout(c)
        overlay.isClickable = true
        overlay.setOnClickListener { root.removeView(overlay) }

        val card = LinearLayout(c)
        card.orientation = LinearLayout.VERTICAL
        card.background = cardBg(c)
        card.elevation = dp(c, 16).toFloat()
        card.clipToOutline = false
        card.isClickable = true
        card.setOnClickListener { }
        card.setPadding(0, dp(c, 6), 0, dp(c, 6))
        val rows = ArrayList<View>()
        items.forEachIndexed { i, pair ->
            if (i > 0) {
                val dv = View(c)
                dv.setBackgroundColor(Pal.line(c))
                card.addView(dv, LinearLayout.LayoutParams(-1, dp(c, 1)).also {
                    it.marginStart = dp(c, 14); it.marginEnd = dp(c, 14)
                })
            }
            val r = TextView(c)
            r.text = pair.first
            r.setTextColor(Pal.text(c))
            r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            r.setPadding(dp(c, 16), dp(c, 11), dp(c, 16), dp(c, 11))
            r.background = ripple(c, 12)
            r.isClickable = true
            r.setOnClickListener { root.removeView(overlay); pair.second() }
            card.addView(r)
            rows.add(r)
        }

        val a = IntArray(2); val r0 = IntArray(2)
        anchor.getLocationOnScreen(a)
        root.getLocationOnScreen(r0)
        val anchorTop = a[1] - r0[1]
        val lp = FrameLayout.LayoutParams(dp(c, widthDp), -2)
        lp.gravity = Gravity.END
        lp.marginEnd = dp(c, 8)
        // Opens downward under the toolbar button, upward when the button is in the bottom bar.
        if (anchorTop > root.height / 2) {
            lp.gravity = lp.gravity or Gravity.BOTTOM
            lp.bottomMargin = (root.height - anchorTop + dp(c, 6)).coerceAtLeast(dp(c, 8))
        } else {
            lp.gravity = lp.gravity or Gravity.TOP
            lp.topMargin = (anchorTop + anchor.height + dp(c, 6)).coerceAtLeast(dp(c, 8))
        }
        overlay.addView(card, lp)
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        enter(c, card, rows, fromTop = true)
        return overlay
    }
}

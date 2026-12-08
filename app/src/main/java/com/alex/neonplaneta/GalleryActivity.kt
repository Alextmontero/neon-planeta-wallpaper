package com.alex.neonplaneta

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Launcher screen: the collection of wallpapers. Tap a card for its settings, "Aplicar" to set it. */
class GalleryActivity : Activity() {

    private val applyButtons = ArrayList<Triple<WallpaperStyle, TextView, TextView>>()
    private val mont by lazy { Typeface.Builder(assets, "fonts/Montserrat.ttf").setFontVariationSettings("'wght' 700").build() }
    private val montMid by lazy { Typeface.Builder(assets, "fonts/Montserrat.ttf").setFontVariationSettings("'wght' 500").build() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(40), dp(20), dp(40))
        }
        col.addView(TextView(this).apply {
            text = "Mis Fondos"
            textSize = 32f
            typeface = mont
            setTextColor(Color.WHITE)
            setShadowLayer(dp(10).toFloat(), 0f, 0f, CYAN)
        })
        col.addView(TextView(this).apply {
            text = countText()
            textSize = 14f
            setTextColor(DIM)
            setPadding(0, dp(4), 0, dp(20))
        })

        // two cards per row; the last slot is the "coming soon" placeholder
        val cards: List<View> = Catalog.ALL.map { card(it) } + placeholder()
        for (i in cards.indices step 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(cards[i], LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            if (i + 1 < cards.size) {
                row.addView(cards[i + 1], LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
            } else {
                row.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f).apply { marginStart = dp(8) })
            }
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(22) })
        }

        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(col) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun countText(): String {
        val n = Catalog.ALL.size
        return (if (n == 1) "1 fondo" else "$n fondos") + " · toca uno para personalizarlo"
    }

    private fun refresh() {
        for ((style, button, badge) in applyButtons) {
            val on = Catalog.isActive(this, style)
            badge.visibility = if (on) View.VISIBLE else View.GONE
            button.text = if (on) "En uso" else "Aplicar"
            button.setTextColor(if (on) style.accent else Color.WHITE)
            button.background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(if (on) Color.TRANSPARENT else 0xFF281650.toInt())
                setStroke(dp(2), if (on) 0xFF3A3060.toInt() else style.accent)
            }
        }
    }

    // ================================================================= cards

    private fun card(s: WallpaperStyle): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val frame = AspectFrame(this, 772f / 360f).apply {
            background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Color.BLACK); setStroke(dp(2), s.accent) }
            setPadding(dp(2), dp(2), dp(2), dp(2))
            setOnClickListener { openSettings(s) }
        }
        val img = ImageView(this).apply {
            setImageResource(s.preview)
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(16).toFloat())
                }
            }
            clipToOutline = true
        }
        frame.addView(img)
        val badge = TextView(this).apply {
            text = "ACTIVO"
            textSize = 11f
            typeface = mont
            letterSpacing = 0.1f
            setTextColor(Color.BLACK)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(s.accent) }
        }
        frame.addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START).apply { setMargins(dp(10), dp(10), 0, 0) })
        box.addView(frame)

        box.addView(TextView(this).apply {
            text = s.name
            textSize = 17f
            typeface = montMid
            setTextColor(Color.WHITE)
            setPadding(dp(2), dp(10), 0, 0)
            setOnClickListener { openSettings(s) }
        })
        box.addView(TextView(this).apply {
            text = s.tagline
            textSize = 12f
            setTextColor(DIM)
            setPadding(dp(2), dp(2), 0, dp(10))
        })

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val apply = pill("Aplicar") { if (!Catalog.isActive(this, s)) Catalog.apply(this, s) }
        val gear = pill("Ajustes") { openSettings(s) }.apply {
            setTextColor(LIGHT)
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0xFF6E5AAA.toInt()) }
        }
        buttons.addView(apply, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(5) })
        buttons.addView(gear, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(5) })
        box.addView(buttons)

        applyButtons.add(Triple(s, apply, badge))
        return box
    }

    private fun placeholder(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val frame = AspectFrame(this, 772f / 360f).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xFF0B0718.toInt())
                setStroke(dp(2), 0xFF3A3060.toInt(), dp(10).toFloat(), dp(8).toFloat())
            }
        }
        frame.addView(TextView(this).apply {
            text = "+"
            textSize = 46f
            typeface = mont
            gravity = Gravity.CENTER
            setTextColor(0xFF4A3F7A.toInt())
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        box.addView(frame)
        box.addView(TextView(this).apply {
            text = "Próximamente"
            textSize = 17f
            typeface = montMid
            setTextColor(0xFF7A7396.toInt())
            setPadding(dp(2), dp(10), 0, 0)
        })
        box.addView(TextView(this).apply {
            text = "Los nuevos estilos aparecerán aquí"
            textSize = 12f
            setTextColor(0xFF5E5878.toInt())
            setPadding(dp(2), dp(2), 0, 0)
        })
        return box
    }

    private fun openSettings(s: WallpaperStyle) {
        startActivity(Intent(this, s.settings).putExtra(SetupActivity.EXTRA_FROM_GALLERY, true))
    }

    private fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 14f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.WHITE)
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    /** FrameLayout whose height follows its width (phone-shaped previews). */
    private class AspectFrame(ctx: Activity, private val ratio: Float) : FrameLayout(ctx) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec((w * ratio).toInt(), MeasureSpec.EXACTLY))
        }
    }

    companion object {
        private const val BG = 0xFF05030C.toInt()
        private const val CYAN = 0xFF7DF9FF.toInt()
        private const val DIM = 0xFF96A0C8.toInt()
        private const val LIGHT = 0xFFD2D2EB.toInt()
    }
}

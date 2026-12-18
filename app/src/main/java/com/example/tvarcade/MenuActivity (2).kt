package com.example.tvarcade

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MenuActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF3A1C71.toInt(), 0xFF0E1830.toInt(), 0xFF05070D.toInt())
            )
        }
        root.addView(TextView(this).apply {
            text = "TV ARCADE"
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFF00E676.toInt())
            setPadding(0, 0, 0, dp(24))
        })
        val space = button("🚀  Космос", 0xFF00B8D4.toInt(), MainActivity::class.java)
        root.addView(space, params())
        root.addView(button("🌊  Глубина", 0xFF2979FF.toInt(), SeaActivity::class.java), params())
        root.addView(button("💠  Неон-арена", 0xFFE040FB.toInt(), ArenaActivity::class.java), params())
        setContentView(root)
        space.requestFocus()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params() = LinearLayout.LayoutParams(dp(360), dp(80)).apply {
        setMargins(0, dp(10), 0, dp(10))
    }

    private fun shape(color: Int, border: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(20).toFloat()
        setStroke(dp(3), border)
    }

    private fun button(title: String, color: Int, target: Class<out Activity>) = Button(this).apply {
        text = title
        textSize = 26f
        isAllCaps = false
        setTextColor(Color.WHITE)
        isFocusable = true
        stateListAnimator = null
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(color, Color.WHITE))
            addState(intArrayOf(), shape(0xFF1B2A48.toInt(), color))
        }
        setOnClickListener { startActivity(Intent(this@MenuActivity, target)) }
    }
}

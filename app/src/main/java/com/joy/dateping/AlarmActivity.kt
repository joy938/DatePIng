package com.joy.dateping

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class AlarmActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )

        val eventId = intent.getLongExtra(AlarmScheduler.EXTRA_EVENT_ID, -1L)
        val isDayBefore = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, false)
        val title = intent.getStringExtra(AlarmRingingService.EXTRA_TITLE) ?: "DatePing রিমাইন্ডার"
        val body = intent.getStringExtra(AlarmRingingService.EXTRA_BODY) ?: ""

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(dp(24), dp(40), dp(24), dp(40))
        }

        val badge = TextView(this).apply {
            text = "⏰ DatePing অ্যালার্ম"
            textSize = 14f
            setTextColor(Color.parseColor("#FBBF24"))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(16))
        }
        val titleTv = TextView(this).apply {
            text = title
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F8FAFC"))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(10))
        }
        val bodyTv = TextView(this).apply {
            text = body
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(36))
        }

        val btnDismiss = Button(this).apply {
            text = "অ্যালার্ম বন্ধ করুন"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.parseColor("#FFFFFF"))
            setTypeface(typeface, Typeface.BOLD)
            background = roundBg("#EF4444", 18)
            setPadding(dp(28), dp(14), dp(28), dp(14))
            setOnClickListener {
                startService(Intent(this@AlarmActivity, AlarmRingingService::class.java).apply {
                    action = AlarmRingingService.ACTION_DISMISS
                })
                finish()
            }
        }

        val btnSnooze = Button(this).apply {
            text = "+১ ঘণ্টা পর মনে করান"
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.parseColor("#E2E8F0"))
            background = roundBg("#1E293B", 16)
            setPadding(dp(22), dp(12), dp(22), dp(12))
            setOnClickListener {
                startService(Intent(this@AlarmActivity, AlarmRingingService::class.java).apply {
                    action = AlarmRingingService.ACTION_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_EVENT_ID, eventId)
                    putExtra(AlarmScheduler.EXTRA_IS_DAY_BEFORE, isDayBefore)
                })
                finish()
            }
        }

        root.addView(badge)
        root.addView(titleTv)
        root.addView(bodyTv)
        root.addView(btnDismiss, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        root.addView(btnSnooze, LinearLayout.LayoutParams(-1, -2))

        setContentView(root)
    }

    private fun roundBg(hex: String, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
}

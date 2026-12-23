package com.khader.climber

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private fun round(a: String, b: String) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.parseColor(a), Color.parseColor(b))).apply { cornerRadius = 48f }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 64, 48, 64) }
        fun add(v: android.view.View) = box.addView(v, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 14, 0, 14) })
        fun label(t: String, s: Float) = TextView(this).apply {
            text = t; textSize = s; gravity = Gravity.CENTER; setTextColor(Color.WHITE) }
        val bar = SeekBar(this).apply { max = 100; progress = 30 }
        val pranks = Switch(this).apply { text = "مقالب الأيقونات (إطلاق ونار)"; isChecked = true; setTextColor(Color.WHITE) }
        fun button(t: String, a: String, b: String, f: () -> Unit) = add(Button(this).apply {
            text = t; textSize = 18f; setTextColor(Color.WHITE); background = round(a, b); setOnClickListener { f() } })

        add(label("🤖 المتسلق", 30f))
        add(label("حجم الشخصية", 16f)); add(bar); add(pranks)
        button("تشغيل", "#14A096", "#5BC85A") {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                startForegroundService(Intent(this, ClimbService::class.java)
                    .putExtra("size", 60 + bar.progress).putExtra("pranks", pranks.isChecked))
            }
        }
        button("إيقاف", "#B8405A", "#E0705A") { stopService(Intent(this, ClimbService::class.java)) }
        add(label("اسحب الروبوت وأفلته فوق أيقونة مزعجة ليهاجمها\nنقرة: تلويح • نقرتان: قفز • مطولة: إطلالة", 14f))
        add(label("👨‍💻 المطور\nkhader abo salha\nmankhader@gmail.com", 16f).apply {
            background = round("#1E3A50", "#144650"); setPadding(32, 32, 32, 32) })
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0E1A24")); addView(box) })
    }
}

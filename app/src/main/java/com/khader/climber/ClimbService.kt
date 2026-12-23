package com.khader.climber

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.PointF
import android.hardware.*
import android.os.*
import android.view.*
import kotlin.math.*
import kotlin.random.Random

class ClimbService : Service(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val wm by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }
    private val sensors by lazy { getSystemService(SENSOR_SERVICE) as SensorManager }
    private val power by lazy { getSystemService(POWER_SERVICE) as PowerManager }
    private var view: PuppetView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private var size = 0
    private var x = 0f
    private var y = 300f
    private var dir = -1f
    private var tilt = 0f
    private var spin = 0f
    private var timer = 6f       // زمن السلوك الحالي
    private var rest = 0f
    private var fear = 0f
    private var held = false
    private var falling = false
    private var vy = 0f
    private var jump = -1f       // 0..1 أثناء القفز
    private var fromX = 0f
    private var fromY = 0f
    private var pranks = true
    private var mission = 0      // 1 طيران، 2 هجوم، 3 رقصة
    private var mt = 0f
    private var goal = PointF()
    private var icon = PointF()
    private var fx: FxView? = null

    // أماكن تقريبية للأيقونات: شبكة 4×5
    private fun prank(v: PuppetView) {
        val c = PointF(W * (Random.nextInt(4) + .5f) / 4, H * (.12f + .15f * Random.nextInt(5)))
        aim(v, c)
    }
    private fun aim(v: PuppetView, c: PointF) {
        cancel()
        icon = c
        v.faceRight = c.x > W / 2
        goal = PointF((if (v.faceRight) c.x - size * 1.6f else c.x + size * .6f).coerceIn(0f, max(0f, (W - size).toFloat())),
            (c.y - size * .46f).coerceIn(0f, floor))
        fromX = x; fromY = y; mt = 0f; mission = 1; jump = -1f; v.pose = Pose.AIR
    }
    private fun overlay(f: FxView) {
        val o = WindowManager.LayoutParams(W, H, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        o.gravity = Gravity.TOP or Gravity.LEFT
        o.alpha = 0.8f // حتى تمر اللمسات
        wm.addView(f, o); fx = f
    }
    private fun cancel() {
        mission = 0
        fx?.let { wm.removeView(it) }; fx = null
    }
    private fun runMission(v: PuppetView, dt: Float) {
        mt += dt
        if (mission == 1) {
            val t = min(1f, mt / .9f)
            x = fromX + (goal.x - fromX) * t
            y = max(0f, fromY + (goal.y - fromY) * t - sin(t * PI.toFloat()) * size)
            if (t >= 1) {
                mission = 2; mt = 0f; v.pose = Pose.SHOOT
                val muzzle = PointF(x + size * (if (v.faceRight) .95f else .05f), y + size * .45f)
                overlay(FxView(this, muzzle, icon, Random.nextBoolean(), size * .6f))
            }
        } else if (mission == 2 && mt > 1.4f) { mission = 3; mt = 0f; v.pose = Pose.DANCE }
        else if (mission == 3 && mt > 1.8f) {
            cancel(); v.faceRight = x > (W - size) / 2; leap(v, v.faceRight); timer = 6f
        }
    }
    private val W get() = resources.displayMetrics.widthPixels
    private val H get() = resources.displayMetrics.heightPixels
    private val floor get() = (H - size - size / 2).toFloat()

    private val tick = object : Runnable {
        override fun run() {
            val v = view ?: return
            if (!power.isInteractive) { handler.postDelayed(this, 1000); return }
            update(v, 0.033f)
            lp.x = x.toInt(); lp.y = y.toInt()
            wm.updateViewLayout(v, lp)
            v.invalidate()
            handler.postDelayed(this, 33)
        }
    }

    private fun update(v: PuppetView, dt: Float) {
        v.clock += dt
        v.wave = max(0f, v.wave - dt)
        fear = max(0f, fear - dt)
        v.scared = fear > 0 || falling
        // زنبرك التأرجح حسب ميلان الهاتف
        spin += (-tilt * 2.5f - v.swing) * 0.08f - spin * 0.1f
        v.swing = (v.swing + spin).coerceIn(-22f, 22f)
        if (held) return
        if (mission > 0) { runMission(v, dt); return }
        if (falling) {
            vy += H * 1.6f * dt; y += vy * dt
            if (y >= floor) { y = floor; falling = false; v.pose = Pose.SIDE; dir = -1f; rest = 1.2f; snapSide(v) }
            return
        }
        if (jump >= 0) {
            jump += dt * 1.6f
            val t = min(1f, jump)
            val target = if (v.faceRight) (W - size).toFloat() else 0f
            x = fromX + (target - fromX) * t
            y = max(0f, fromY - sin(t * PI.toFloat()) * size)
            if (t >= 1) { jump = -1f; v.pose = Pose.SIDE }
            return
        }
        if (fear > 0) return // يتشبث مكانه
        timer -= dt
        if (rest > 0) rest -= dt
        when (v.pose) {
            Pose.SIDE -> {
                snapSide(v)
                if (tilt > 4 && v.faceRight) leap(v, false) else if (tilt < -4 && !v.faceRight) leap(v, true)
                else if (rest <= 0) {
                    v.phase += dt * 6
                    y += dir * abs(cos(v.phase)) * size * 0.9f * dt // يصعد مع كل سحبة
                    if (y <= 0) { y = 0f; v.pose = Pose.TOP; dir = if (v.faceRight) -1f else 1f; timer = 8f }
                    if (y >= floor) { dir = -1f; if (Random.nextBoolean()) startPeek(v) }
                    if (timer <= 0) idle(v)
                }
            }
            Pose.TOP -> {
                y = 0f
                if (abs(tilt) > 3) dir = if (tilt > 0) -1f else 1f
                if (rest <= 0) {
                    v.phase += dt * 5
                    x += dir * abs(sin(v.phase)) * size * 0.8f * dt
                }
                if (x <= 0 || x >= W - size) {
                    v.faceRight = x > 0; v.pose = Pose.SIDE; dir = 1f; timer = 7f
                } else if (timer <= 0) { if (Random.nextInt(4) == 0) drop(v) else idle(v) }
            }
            Pose.PEEK -> {
                y = (H - size - size / 3).toFloat()
                v.peek = min(1f, min(v.peek + dt * 2.5f, max(0f, timer * 2.5f)))
                if (timer <= 0) { v.pose = Pose.SIDE; y = floor; dir = -1f; timer = 9f; snapSide(v) }
            }
            else -> v.pose = Pose.SIDE
        }
    }

    private fun idle(v: PuppetView) {
        rest = 2f; timer = 5f + Random.nextFloat() * 6
        if (pranks && Random.nextInt(2) == 0) { prank(v); return }
        if (Random.nextBoolean()) v.wave = 1.8f else if (v.pose == Pose.SIDE) dir = -dir
    }
    private fun snapSide(v: PuppetView) { x = if (v.faceRight) (W - size).toFloat() else 0f }
    private fun leap(v: PuppetView, toRight: Boolean) {
        cancel(); v.faceRight = toRight; v.pose = Pose.AIR; jump = 0f; fromX = x; fromY = y
    }
    private fun drop(v: PuppetView) { cancel(); falling = true; vy = 0f; jump = -1f; v.pose = Pose.AIR }
    private fun startPeek(v: PuppetView) {
        cancel(); v.pose = Pose.PEEK; v.peek = 0f; timer = 4f
        x = x.coerceIn(size * 0.2f, max(size * 0.2f, W - size * 1.2f))
    }

    // نقرة: تلويح، نقرتان: قفز، ضغطة مطولة: إطلالة، سحب: نقل
    private fun touch(v: PuppetView) {
        var dx = 0f; var dy = 0f
        val g = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { v.wave = 2f; rest = 2f; return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { if (jump < 0) leap(v, !v.faceRight); return true }
            override fun onLongPress(e: MotionEvent) { if (!held) { jump = -1f; falling = false; startPeek(v) } }
            override fun onScroll(a: MotionEvent?, b: MotionEvent, sx: Float, sy: Float): Boolean {
                if (!held) { cancel(); held = true; dx = b.rawX - x; dy = b.rawY - y; v.pose = Pose.AIR; jump = -1f; falling = false }
                return true
            }
        })
        v.setOnTouchListener { _, e ->
            g.onTouchEvent(e)
            if (held) {
                x = (e.rawX - dx).coerceIn(0f, max(0f, (W - size).toFloat()))
                y = (e.rawY - dy).coerceIn(0f, floor)
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    held = false
                    if (y < size * 0.6f) { v.pose = Pose.TOP; y = 0f; timer = 8f }
                    else if (pranks && x > size * .4f && x < W - size * 1.4f) {
                        // أفلته قرب أيقونة مزعجة فيهاجمها
                        aim(v, PointF(x + size * .5f, y + size * 1.2f))
                    } else { v.faceRight = x > (W - size) / 2; v.pose = Pose.SIDE; snapSide(v); timer = 7f }
                }
            }
            true
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("c", "المتسلق", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, ClimbService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "c").setSmallIcon(R.drawable.ic_bot)
            .setContentTitle("المتسلق شغال")
            .addAction(Notification.Action.Builder(null, "إيقاف", stop).build()).build())
        remove()
        pranks = i?.getBooleanExtra("pranks", true) ?: true
        size = ((i?.getIntExtra("size", 90) ?: 90) * resources.displayMetrics.density).toInt()
        val v = PuppetView(this)
        lp = WindowManager.LayoutParams(size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT }
        y = H * 0.5f
        snapSide(v)
        touch(v)
        wm.addView(v, lp)
        view = v
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onSensorChanged(e: SensorEvent) {
        val (ax, ay, az) = e.values
        tilt += (ax - tilt) * 0.15f
        val shake = abs(sqrt(ax * ax + ay * ay + az * az) - SensorManager.GRAVITY_EARTH)
        val v = view ?: return
        if (held || falling) return
        if (shake > 14) drop(v) else if (shake > 5) { fear = 1.2f; spin += if (ax > 0) 3f else -3f }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    private fun remove() {
        handler.removeCallbacks(tick)
        cancel()
        sensors.unregisterListener(this)
        view?.let { wm.removeView(it) }
        view = null
        held = false; falling = false; jump = -1f
    }

    override fun onDestroy() { remove(); super.onDestroy() }
}

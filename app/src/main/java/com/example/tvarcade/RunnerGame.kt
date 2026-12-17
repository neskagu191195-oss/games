package com.example.tvarcade

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.*
import kotlin.random.Random

/* БЕГУН: бесконечный забег по трём путям. Координаты 1920x1080. */
class RunnerGame(private val sound: (Int) -> Unit) {
    companion object {
        const val JUMP = 0; const val COIN = 1; const val POWER = 2; const val HIT = 3
        private const val LOW = 0; private const val HIGH = 1; private const val TRAIN = 2
        private const val MONEY = 3; private const val MAGNET = 4; private const val SHIELD = 5
    }

    private class Item(var lane: Float, var z: Float, val type: Int, val len: Float = 0f, val color: Int = 0) {
        var done = false
    }

    var score = 0; private set
    var over = false; private set
    var coins = 0; private set

    private val items = ArrayList<Item>()
    private var dist = 0f
    private var speed = 16f
    private var nextRow = 30f
    private var safe = 1
    private val busy = FloatArray(3)
    private var lane = 1
    private var px = 1f
    private var jy = 0f
    private var vy = 0f
    private var roll = 0f
    private var magnet = 0f
    private var shield = false
    private var invuln = 0f
    private var flash = 0f
    private var time = 0f

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val path = Path()
    private fun c(v: Long) = v.toInt()
    private val skies = arrayOf(
        sky(c(0xFF3A1C71), c(0xFFFFAF7B)),
        sky(c(0xFF1E90FF), c(0xFFBDF4FF)),
        sky(c(0xFF050A30), c(0xFF7B2FF7))
    )
    private val trainColors = intArrayOf(c(0xFFFF3D71), c(0xFF00B8D4), c(0xFF7C4DFF), c(0xFFFF9100))
    private val houseColors = intArrayOf(
        c(0xFFFF6F91), c(0xFFFFC75F), c(0xFF4DD0E1), c(0xFF9575CD), c(0xFF81C784)
    )

    private fun sky(a: Int, b: Int) = LinearGradient(0f, 0f, 0f, 420f, a, b, Shader.TileMode.CLAMP)

    fun reset(difficulty: Int) {
        items.clear()
        score = 0; coins = 0; over = false
        dist = 0f; speed = 14f + difficulty * 4f; nextRow = 35f; safe = 1
        busy.fill(0f)
        lane = 1; px = 1f; jy = 0f; vy = 0f; roll = 0f
        magnet = 0f; shield = false; invuln = 0f; flash = 0f
    }

    fun left() { if (lane > 0) lane-- }
    fun right() { if (lane < 2) lane++ }
    fun jump() {
        if (jy <= 0f) { vy = 1500f; roll = 0f; sound(JUMP) }
    }
    fun duck() {
        if (jy > 0f) vy = -2200f
        roll = 0.65f
    }

    // ---------------------------------------------------------------- логика
    private fun spawnRow() {
        val gap = max(11f, speed * 0.75f)
        val z = nextRow - dist
        val options = (0..2).filter { abs(it - safe) <= 1 && busy[it] <= nextRow - gap }
        safe = options.random()
        for (l in 0..2) {
            if (l == safe || busy[l] > nextRow) continue
            when (Random.nextInt(5)) {
                0 -> items.add(Item(l.toFloat(), z, LOW))
                1 -> items.add(Item(l.toFloat(), z, HIGH))
                2, 3 -> {
                    val len = 8f + Random.nextInt(3) * 5f
                    items.add(Item(l.toFloat(), z, TRAIN, len, trainColors.random()))
                    busy[l] = nextRow + len
                }
            }
        }
        val bonus = Random.nextInt(18)
        if (bonus < 2) items.add(Item(safe.toFloat(), z, if (bonus == 0) MAGNET else SHIELD))
        else for (i in 0 until 5) items.add(Item(safe.toFloat(), z + i * 1.6f, MONEY))
        nextRow += gap
    }

    fun update(dt: Float) {
        if (over) return
        time += dt
        speed = min(34f, speed + dt * 0.25f)
        dist += speed * dt
        while (nextRow - dist < 75f) spawnRow()

        px += (lane - px) * min(1f, dt * 16f)
        if (jy > 0f || vy > 0f) {
            jy += vy * dt
            vy -= 4200f * dt
            if (jy <= 0f) { jy = 0f; vy = 0f }
        }
        if (roll > 0f) roll -= dt
        if (magnet > 0f) magnet -= dt
        if (invuln > 0f) invuln -= dt
        if (flash > 0f) flash -= dt

        for (it in items) {
            it.z -= speed * dt
            if (it.done) continue
            val same = abs(px - it.lane) < 0.5f
            if (it.type >= MONEY) {
                if (it.type == MONEY && magnet > 0f && it.z < 9f && it.z > -1f) {
                    it.lane += (px - it.lane) * min(1f, dt * 12f)
                }
                if (same && abs(it.z) < 0.8f && (jy < 170f || magnet > 0f)) {
                    it.done = true
                    when (it.type) {
                        MONEY -> { coins++; sound(COIN) }
                        MAGNET -> { magnet = 10f; sound(POWER) }
                        else -> { shield = true; sound(POWER) }
                    }
                }
            } else if (same && invuln <= 0f && it.z <= 0.4f && it.z + it.len >= -0.4f) {
                val hit = when (it.type) {
                    LOW -> jy < 90f
                    HIGH -> roll <= 0f || jy > 40f
                    else -> true
                }
                if (hit) {
                    sound(HIT)
                    flash = 0.4f
                    if (shield) { shield = false; invuln = 1.5f; it.done = true }
                    else over = true
                }
            }
        }
        items.removeAll { it.z + it.len < -5f || (it.done && it.type >= MONEY) }
        score = dist.toInt() + coins * 10
    }

    // ---------------------------------------------------------------- рисование
    private fun persp(z: Float) = 8f / (8f + max(z, -4f))
    private fun sx(l: Float, s: Float) = 960f + (l - 1f) * 360f * s
    private fun sy(h: Float, s: Float) = 400f + (560f - h) * s

    private fun Canvas.quad(color: Int, x1: Float, y1: Float, x2: Float, y2: Float,
                            x3: Float, y3: Float, x4: Float, y4: Float) {
        path.rewind()
        path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.lineTo(x4, y4)
        path.close()
        p.color = color
        drawPath(path, p)
    }

    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
        p.color = color
        drawRoundRect(x, y, x + w, y + h, r, r, p)
    }

    private fun Canvas.disc(x: Float, y: Float, r: Float, color: Int) {
        p.color = color
        drawCircle(x, y, r, p)
    }

    private fun Canvas.label(s: String, x: Float, y: Float, size: Float, color: Int) {
        text.textSize = size; text.color = color
        drawText(s, x, y, text)
    }

    private fun scenery(cv: Canvas) {
        p.shader = skies[(dist / 600f).toInt() % skies.size]
        cv.drawRect(0f, 0f, 1920f, 420f, p)
        p.shader = null
        cv.disc(960f, 330f, 150f, c(0x55FFF3B0))
        cv.disc(960f, 330f, 100f, c(0xFFFFE082))
        for (i in 0 until 24) {
            val h = 60f + (i * 53 % 130)
            cv.box(i * 82f - 10f, 410f - h, 70f, h, 6f, c(0x99281E5A))
        }
        cv.box(0f, 400f, 1920f, 680f, 0f, c(0xFF3FA66B))
        // насыпь и рельсы
        val far = persp(70f); val near = persp(-4f)
        cv.quad(c(0xFF5D5470), sx(-0.6f, far), sy(0f, far), sx(2.6f, far), sy(0f, far),
            sx(2.6f, near), sy(0f, near), sx(-0.6f, near), sy(0f, near))
        var z = 60f - dist % 2f
        while (z > -3f) {
            val s = persp(z)
            for (l in 0..2) cv.box(sx(l - 0.4f, s), sy(0f, s), 288f * s, 22f * s, 0f, c(0xFF8D6E63))
            z -= 2f
        }
        for (l in 0..2) for (side in intArrayOf(-1, 1)) {
            val x = l + side * 0.27f
            cv.quad(c(0xFFCFD8DC), sx(x - 0.02f, far), sy(0f, far), sx(x + 0.02f, far), sy(0f, far),
                sx(x + 0.02f, near), sy(0f, near), sx(x - 0.02f, near), sy(0f, near))
        }
        // дома по бокам
        val first = (dist / 6f).toInt()
        for (k in 11 downTo 0) {
            val bz = k * 6f - dist % 6f
            val s = persp(bz)
            for (side in 0..1) {
                val n = (first + k) * 2 + side
                val h = 320f + (n * 97 % 260)
                val x = sx(if (side == 0) -1.7f else 3.7f, s)
                cv.box(x - 230f * s, sy(h, s), 460f * s, h * s, 20f * s, houseColors[n % houseColors.size])
                for (row in 0 until 3) for (col in 0 until 3) {
                    cv.box(x + (col * 130f - 170f) * s, sy(h - 50f - row * 100f, s),
                        80f * s, 55f * s, 8f * s, c(0xCCFFF9C4))
                }
            }
        }
    }

    private fun drawItem(cv: Canvas, it: Item) {
        if (it.z > 70f || it.z + it.len < -3f) return
        val s = persp(it.z)
        val x = sx(it.lane, s)
        val g = sy(0f, s)
        when (it.type) {
            LOW -> {
                cv.box(x - 140f * s, g - 110f * s, 24f * s, 110f * s, 6f * s, c(0xFF37474F))
                cv.box(x + 116f * s, g - 110f * s, 24f * s, 110f * s, 6f * s, c(0xFF37474F))
                cv.box(x - 150f * s, g - 115f * s, 300f * s, 65f * s, 14f * s, c(0xFFFF5252))
                for (i in 0..2) cv.box(x + (-120f + i * 95f) * s, g - 115f * s, 45f * s, 65f * s, 0f, -1)
            }
            HIGH -> {
                cv.box(x - 150f * s, g - 310f * s, 22f * s, 310f * s, 6f * s, c(0xFF455A64))
                cv.box(x + 128f * s, g - 310f * s, 22f * s, 310f * s, 6f * s, c(0xFF455A64))
                cv.box(x - 160f * s, g - 310f * s, 320f * s, 160f * s, 20f * s, c(0xFFFFD600))
                cv.label("▼", x, g - 200f * s, 100f * s, c(0xFF212121))
            }
            TRAIN -> {
                val b = persp(it.z + it.len)
                val bx = sx(it.lane, b)
                // боковая стенка, видимая из центра, и крыша
                for (side in intArrayOf(-1, 1)) {
                    if ((side < 0 && it.lane < 1.5f) || (side > 0 && it.lane > 0.5f)) continue
                    val e = side * 150f
                    cv.quad(Color.rgb(Color.red(it.color) / 2, Color.green(it.color) / 2, Color.blue(it.color) / 2),
                        x + e * s, g, x + e * s, sy(380f, s), bx + e * b, sy(380f, b), bx + e * b, sy(0f, b))
                }
                cv.quad(c(0xFFECEFF1), x - 150f * s, sy(380f, s), x + 150f * s, sy(380f, s),
                    bx + 150f * b, sy(380f, b), bx - 150f * b, sy(380f, b))
                cv.box(x - 150f * s, g - 385f * s, 300f * s, 370f * s, 45f * s, it.color)
                cv.box(x - 115f * s, g - 340f * s, 230f * s, 140f * s, 25f * s, c(0xFF263859))
                cv.box(x - 150f * s, g - 165f * s, 300f * s, 30f * s, 0f, -1)
                cv.disc(x - 90f * s, g - 80f * s, 28f * s, c(0xFFFFF59D))
                cv.disc(x + 90f * s, g - 80f * s, 28f * s, c(0xFFFFF59D))
            }
            MONEY -> {
                val w = max(0.15f, abs(cos(time * 5f + it.z * 0.3f)))
                p.color = c(0xFFFFB300)
                cv.drawOval(x - 45f * s * w, g - 125f * s, x + 45f * s * w, g - 35f * s, p)
                p.color = c(0xFFFFEE58)
                cv.drawOval(x - 28f * s * w, g - 108f * s, x + 28f * s * w, g - 52f * s, p)
            }
            else -> {
                val col = if (it.type == MAGNET) c(0xFFE040FB) else c(0xFF00E5FF)
                cv.disc(x, g - 100f * s, 85f * s, col and c(0x55FFFFFF))
                cv.disc(x, g - 100f * s, 58f * s, col)
                cv.label(if (it.type == MAGNET) "М" else "Щ", x, g - 76f * s, 68f * s, -1)
            }
        }
    }

    private fun hero(cv: Canvas) {
        val x = sx(px, 1f)
        val y = 960f - jy
        p.color = c(0x66000000)
        cv.drawOval(x - 90f, 945f, x + 90f, 975f, p)
        if (invuln > 0f && (invuln * 12f).toInt() % 2 == 0) return
        if (roll > 0f) {
            cv.disc(x, y - 65f, 68f, c(0xFFFF4081))
            val a = time * 18f
            cv.disc(x + cos(a) * 36f, y - 65f + sin(a) * 36f, 26f, c(0xFF5D4037))
            cv.disc(x - cos(a) * 40f, y - 65f - sin(a) * 40f, 20f, c(0xFF2962FF))
        } else {
            val swing = if (jy > 0f) 0.6f else sin(time * 16f)
            cv.box(x - 48f, y - 90f, 36f, 90f - max(0f, swing) * 35f, 16f, c(0xFF2962FF))
            cv.box(x + 12f, y - 90f, 36f, 90f - max(0f, -swing) * 35f, 16f, c(0xFF2962FF))
            cv.box(x - 92f, y - 190f - swing * 18f, 34f, 100f, 17f, c(0xFFFFCC80))
            cv.box(x + 58f, y - 190f + swing * 18f, 34f, 100f, 17f, c(0xFFFFCC80))
            cv.box(x - 62f, y - 205f, 124f, 130f, 40f, c(0xFFFF4081))
            cv.box(x - 40f, y - 185f, 80f, 90f, 22f, c(0xFF00E676))
            cv.disc(x, y - 245f, 48f, c(0xFF5D4037))
            cv.box(x - 52f, y - 300f, 104f, 48f, 24f, c(0xFFFFEA00))
        }
        if (shield) {
            cv.disc(x, y - 140f, 180f, c(0x3300E5FF))
        }
    }

    fun draw(cv: Canvas) {
        p.shader = null
        text.textAlign = Paint.Align.CENTER
        scenery(cv)
        // дальние ряды рисуются первыми, герой между дальними и ближними
        for (i in items.indices.reversed()) if (items[i].z > 0f) drawItem(cv, items[i])
        for (i in items.indices.reversed()) if (items[i].z <= 0f && items[i].type == TRAIN) drawItem(cv, items[i])
        hero(cv)
        for (i in items.indices.reversed()) if (items[i].z <= 0f && items[i].type != TRAIN) drawItem(cv, items[i])

        cv.box(50f, 35f, 330f, 110f, 30f, c(0xAA101828))
        cv.label("СЧЁТ $score", 215f, 108f, 50f, -1)
        cv.box(1540f, 35f, 330f, 110f, 30f, c(0xAA101828))
        cv.label("● $coins", 1705f, 110f, 56f, c(0xFFFFEA00))
        if (magnet > 0f) cv.label("Магнит ${magnet.toInt() + 1}", 215f, 200f, 40f, c(0xFFE040FB))
        if (shield) cv.label("Щит", 215f, 250f, 40f, c(0xFF00E5FF))
        if (dist < 60f) cv.label("← → путь    ↑ прыжок    ↓ кувырок", 960f, 200f, 46f, -1)
        if (flash > 0f) cv.box(0f, 0f, 1920f, 1080f, 0f, Color.argb((flash * 300f).toInt(), 255, 80, 80))
    }
}

class RunnerActivity : Activity() {
    private var tone: ToneGenerator? = null
    private lateinit var view: RunnerView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        run {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 60) } catch (e: RuntimeException) { null }
        view = RunnerView()
        setContentView(view)
        view.isFocusable = true
        view.requestFocus()
    }

    private fun beep(e: Int) {
        val type = when (e) {
            RunnerGame.COIN -> ToneGenerator.TONE_PROP_BEEP
            RunnerGame.POWER -> ToneGenerator.TONE_PROP_ACK
            RunnerGame.HIT -> ToneGenerator.TONE_PROP_NACK
            else -> return
        }
        tone?.startTone(type, 90)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_BUTTON_A
        val back = code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_B
        val dpad = code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        if (!ok && !back && !dpad) return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
        val g = view.game
        when {
            g.over -> if (ok) g.reset(0) else if (back) finish()
            view.paused -> if (ok) view.paused = false else if (back) finish()
            back -> view.paused = true
            code == KeyEvent.KEYCODE_DPAD_LEFT -> g.left()
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> g.right()
            code == KeyEvent.KEYCODE_DPAD_DOWN -> g.duck()
            else -> g.jump()
        }
        return true
    }

    override fun onPause() {
        view.paused = true
        super.onPause()
    }

    override fun onDestroy() {
        tone?.release()
        super.onDestroy()
    }

    private inner class RunnerView : View(this@RunnerActivity) {
        val game = RunnerGame { beep(it) }.apply { reset(0) }
        var paused = false
        private var last = 0L
        private var best = 0
        private val prefs = getSharedPreferences("tvarcade", Context.MODE_PRIVATE)
        private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        init { best = prefs.getInt("rec_runner", 0) }

        override fun onDraw(canvas: Canvas) {
            val now = System.nanoTime()
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            if (!paused) game.update(dt)
            if (game.over && game.score > best) {
                best = game.score
                prefs.edit().putInt("rec_runner", best).apply()
            }
            canvas.drawColor(Color.BLACK)
            val k = minOf(width / 1920f, height / 1080f)
            canvas.translate((width - 1920f * k) / 2f, (height - 1080f * k) / 2f)
            canvas.scale(k, k)
            canvas.clipRect(0f, 0f, 1920f, 1080f)
            game.draw(canvas)
            if (game.over || paused) {
                canvas.drawColor(0xAA000000.toInt())
                tp.color = -1
                tp.textSize = 100f
                canvas.drawText(if (game.over) "ИГРА ОКОНЧЕНА" else "ПАУЗА", 960f, 450f, tp)
                tp.textSize = 50f
                canvas.drawText("Счёт: ${game.score}    Рекорд: ${maxOf(best, game.score)}", 960f, 570f, tp)
                tp.color = 0xFFFFEA00.toInt()
                canvas.drawText(if (game.over) "OK — заново    Назад — выход" else "OK — продолжить    Назад — выход", 960f, 690f, tp)
            }
            postInvalidateOnAnimation()
        }
    }
}

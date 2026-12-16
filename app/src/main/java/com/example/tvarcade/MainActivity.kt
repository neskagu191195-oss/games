package com.example.tvarcade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * TV ARCADE: нативная версия (без WebView).
 *
 * Вся графика рисуется в виртуальных координатах 1920x1080 и масштабируется под экран,
 * поэтому на 1080p и 4K всё выглядит одинаково и помещается целиком.
 *
 * Внутреннее разрешение отрисовки задают RENDER_W / RENDER_H. Сейчас 1920x1080:
 * телевизор сам растягивает картинку на 4K аппаратно, это не нагружает процессор.
 * Если приставка мощная и нужна более чёткая картинка, поставьте 2560 x 1440 или 3840 x 2160.
 */

private const val VW = 1920f
private const val VH = 1080f
private const val RENDER_W = 1920
private const val RENDER_H = 1080

// ---------------------------------------------------------------- клавиши
private const val K_UP = 1
private const val K_DOWN = 2
private const val K_LEFT = 3
private const val K_RIGHT = 4
private const val K_OK = 5
private const val K_BACK = 6
private const val K_PAUSE = 7

// ---------------------------------------------------------------- звуки
private const val S_NAV = 0
private const val S_SELECT = 1
private const val S_BOUNCE = 2
private const val S_BRICK = 3
private const val S_SCORE = 4
private const val S_SHOOT = 5
private const val S_BOOM = 6
private const val S_OVER = 7
private const val S_POWER = 8
private const val S_DROP = 9
private const val S_LINE = 10
private const val S_HIT = 11
private const val S_COUNT = 12

// ---------------------------------------------------------------- состояния
private const val ST_MENU = 0
private const val ST_PLAY = 1
private const val ST_PAUSE = 2
private const val ST_OVER = 3
private const val ST_EXIT = 4

// ---------------------------------------------------------------- цвета
private val C_BG = 0xFF070B14.toInt()
private val C_PANEL = 0xFF111A2B.toInt()
private val C_PANEL_HI = 0xFF1B2A48.toInt()
private val C_TEXT = 0xFFFFFFFF.toInt()
private val C_MUTED = 0xFF8FA0BC.toInt()
private val C_ACCENT = 0xFF00E676.toInt()
private val C_CYAN = 0xFF00E5FF.toInt()
private val C_RED = 0xFFFF5252.toInt()
private val C_AMBER = 0xFFFFB300.toInt()
private val C_PINK = 0xFFFF4081.toInt()
private val C_PURPLE = 0xFFB388FF.toInt()
private val C_YELLOW = 0xFFFFEA00.toInt()
private val C_PILL = 0xCC101828.toInt()
private val C_DIM = 0xCC03050A.toInt()

private val ICON_ROWS = intArrayOf(C_RED, C_AMBER, C_ACCENT)
private val BRICK_COLORS = intArrayOf(C_RED, C_AMBER, C_YELLOW, C_ACCENT, C_CYAN, C_PURPLE)
private val ENEMY_COLORS = intArrayOf(C_RED, C_AMBER, C_YELLOW, C_ACCENT, C_CYAN, C_PURPLE)
private val TET_COLORS = intArrayOf(
    0, 0xFF00E5FF.toInt(), 0xFFFFEA00.toInt(), 0xFFD500F9.toInt(), 0xFF00E676.toInt(),
    0xFFFF1744.toInt(), 0xFF2979FF.toInt(), 0xFFFF9100.toInt()
)
private val ICON_TET = intArrayOf(
    -1, -1, 3, 0, -1, 3, 1, -1, 3, 0, 0, 3,
    -2, 0, 7, -2, 1, 7, -1, 1, 7, 0, 1, 7,
    1, 0, 4, 1, 1, 4, 1, 2, 4
)

// ---------------------------------------------------------------- раскладка меню
private const val CARD_W = 400f
private const val CARD_H = 560f
private const val CARD_Y = 225f
private const val BTN_W = 380f
private const val BTN_H = 88f
private const val BTN_Y = 880f
private const val BTN_X0 = 560f

// ---------------------------------------------------------------- рисование
private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
private val starP = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val pathA = Path()
private val pathB = Path()

private fun alphaOf(color: Int, a: Float): Int {
    val na = ((color ushr 24) * a).toInt().coerceIn(0, 255)
    return (na shl 24) or (color and 0x00FFFFFF)
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun lerpColor(a: Int, b: Int, t: Float): Int {
    val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
    val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
    val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    return Color.argb(255, r, g, bl)
}

private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, color: Int) {
    fillP.shader = null
    fillP.color = color
    drawRect(x, y, x + w, y + h, fillP)
}

private fun Canvas.rbox(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
    fillP.shader = null
    fillP.color = color
    drawRoundRect(x, y, x + w, y + h, r, r, fillP)
}

private fun Canvas.rline(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int, sw: Float) {
    lineP.shader = null
    lineP.strokeCap = Paint.Cap.BUTT
    lineP.color = color
    lineP.strokeWidth = sw
    drawRoundRect(x, y, x + w, y + h, r, r, lineP)
}

private fun Canvas.disc(x: Float, y: Float, r: Float, color: Int) {
    fillP.shader = null
    fillP.color = color
    drawCircle(x, y, r, fillP)
}

private fun Canvas.ring(x: Float, y: Float, r: Float, color: Int, sw: Float) {
    lineP.shader = null
    lineP.strokeCap = Paint.Cap.BUTT
    lineP.color = color
    lineP.strokeWidth = sw
    drawCircle(x, y, r, lineP)
}

private fun Canvas.pline(p: Path, color: Int, sw: Float) {
    lineP.shader = null
    lineP.strokeCap = Paint.Cap.ROUND
    lineP.strokeJoin = Paint.Join.ROUND
    lineP.color = color
    lineP.strokeWidth = sw
    drawPath(p, lineP)
}

private fun Canvas.pfill(p: Path, color: Int) {
    fillP.shader = null
    fillP.color = color
    drawPath(p, fillP)
}

private fun Canvas.label(
    s: String, x: Float, y: Float, size: Float, color: Int,
    align: Paint.Align = Paint.Align.CENTER
) {
    textP.textSize = size
    textP.color = color
    textP.textAlign = align
    drawText(s, x, y, textP)
}

private fun Canvas.heart(cx: Float, cy: Float, r: Float, color: Int) {
    disc(cx - r * 0.5f, cy - r * 0.15f, r * 0.55f, color)
    disc(cx + r * 0.5f, cy - r * 0.15f, r * 0.55f, color)
    pathA.rewind()
    pathA.moveTo(cx - r * 1.02f, cy + r * 0.05f)
    pathA.lineTo(cx + r * 1.02f, cy + r * 0.05f)
    pathA.lineTo(cx, cy + r * 1.05f)
    pathA.close()
    pfill(pathA, color)
}

private fun Canvas.pill(x: Float, y: Float, w: Float, lab: String, value: String) {
    rbox(x, y, w, 96f, 24f, C_PILL)
    rline(x, y, w, 96f, 24f, 0x22FFFFFF.toInt(), 2f)
    label(lab, x + 24f, y + 34f, 22f, C_MUTED, Paint.Align.LEFT)
    label(value, x + 24f, y + 80f, 50f, C_TEXT, Paint.Align.LEFT)
}

private fun Canvas.keyHint(cx: Float, y: Float, cap: String, text: String) {
    textP.textSize = 30f
    val capW = textP.measureText(cap) + 40f
    val textW = textP.measureText(text)
    val total = capW + 18f + textW
    val x0 = cx - total / 2f
    rbox(x0, y - 38f, capW, 52f, 14f, 0xFF1E2A44.toInt())
    label(cap, x0 + capW / 2f, y, 30f, C_TEXT)
    label(text, x0 + capW + 18f, y, 30f, C_MUTED, Paint.Align.LEFT)
}

private fun Canvas.tetCell(x: Float, y: Float, s: Float, color: Int, a: Float = 1f) {
    rbox(x + 1.5f, y + 1.5f, s - 3f, s - 3f, s * 0.18f, alphaOf(color, a))
    rbox(x + 4f, y + 4f, s - 8f, (s - 8f) * 0.38f, s * 0.1f, alphaOf(0xFFFFFFFF.toInt(), 0.28f * a))
}

private fun Canvas.icon(idx: Int, cx: Float, cy: Float, accent: Int) {
    when (idx) {
        0 -> {
            for (r in 0 until 3) {
                for (c in 0 until 4) {
                    rbox(cx - 90f + c * 47f, cy - 75f + r * 26f, 40f, 18f, 5f, ICON_ROWS[r])
                }
            }
            disc(cx + 20f, cy + 25f, 13f, 0xFFFFFFFF.toInt())
            rbox(cx - 60f, cy + 65f, 120f, 18f, 9f, accent)
        }
        1 -> {
            pathB.rewind()
            pathB.moveTo(cx - 85f, cy + 45f)
            pathB.lineTo(cx - 35f, cy + 45f)
            pathB.lineTo(cx - 35f, cy - 15f)
            pathB.lineTo(cx + 35f, cy - 15f)
            pathB.lineTo(cx + 35f, cy + 45f)
            pline(pathB, 0xFF00994D.toInt(), 38f)
            pline(pathB, accent, 24f)
            disc(cx + 35f, cy + 45f, 26f, accent)
            disc(cx + 27f, cy + 52f, 6f, 0xFFFFFFFF.toInt())
            disc(cx + 43f, cy + 52f, 6f, 0xFFFFFFFF.toInt())
            disc(cx + 85f, cy - 30f, 14f, C_RED)
        }
        2 -> {
            val s = 38f
            var i = 0
            while (i < ICON_TET.size) {
                tetCell(cx + ICON_TET[i] * s - s / 2f, cy + 8f + ICON_TET[i + 1] * s - s / 2f, s, TET_COLORS[ICON_TET[i + 2]])
                i += 3
            }
        }
        else -> {
            for (i in 0 until 3) rbox(cx - 100f + i * 70f, cy - 80f, 60f, 36f, 12f, ENEMY_COLORS[i])
            rbox(cx - 3f, cy - 25f, 6f, 28f, 3f, C_CYAN)
            pathB.rewind()
            pathB.moveTo(cx, cy + 15f)
            pathB.lineTo(cx + 42f, cy + 88f)
            pathB.lineTo(cx, cy + 70f)
            pathB.lineTo(cx - 42f, cy + 88f)
            pathB.close()
            pfill(pathB, accent)
        }
    }
}

// ---------------------------------------------------------------- вспомогательные классы

class Input {
    @Volatile private var mask = 0
    private val events = ConcurrentLinkedQueue<Int>()
    val taps = ConcurrentLinkedQueue<FloatArray>()

    fun down(k: Int, repeat: Boolean) {
        synchronized(this) { mask = mask or (1 shl k) }
        events.add(if (repeat) k + 16 else k)
    }

    fun up(k: Int) {
        synchronized(this) { mask = mask and (1 shl k).inv() }
    }

    fun held(k: Int): Boolean = (mask and (1 shl k)) != 0

    fun poll(): Int = events.poll() ?: 0

    fun clear() {
        synchronized(this) { mask = 0 }
        events.clear()
        taps.clear()
    }
}

class Records(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("tvarcade", Context.MODE_PRIVATE)
    private val cache = HashMap<String, Int>()

    fun get(id: String): Int = cache.getOrPut(id) { prefs.getInt("rec_$id", 0) }

    fun submit(id: String, s: Int): Boolean {
        if (s > get(id)) {
            cache[id] = s
            prefs.edit().putInt("rec_$id", s).apply()
            return true
        }
        return false
    }
}

class Starfield(
    private val layers: Int,
    perLayer: Int,
    minSpeed: Float,
    maxSpeed: Float
) {
    private val pts = Array(layers) { FloatArray(perLayer * 2) }
    private val speed = FloatArray(layers) {
        lerp(minSpeed, maxSpeed, if (layers > 1) it / (layers - 1f) else 1f)
    }

    init {
        for (l in 0 until layers) {
            val a = pts[l]
            var i = 0
            while (i < a.size) {
                a[i] = Random.nextFloat() * VW
                a[i + 1] = Random.nextFloat() * VH
                i += 2
            }
        }
    }

    fun update(dt: Float) {
        for (l in 0 until layers) {
            val a = pts[l]
            val sp = speed[l] * dt
            var i = 0
            while (i < a.size) {
                a[i + 1] += sp
                if (a[i + 1] > VH) {
                    a[i + 1] -= VH
                    a[i] = Random.nextFloat() * VW
                }
                i += 2
            }
        }
    }

    fun draw(c: Canvas) {
        for (l in 0 until layers) {
            starP.strokeWidth = 2f + l * 1.5f
            starP.color = alphaOf(0xFFFFFFFF.toInt(), 0.3f + 0.2f * l)
            c.drawPoints(pts[l], starP)
        }
    }
}

class Particles {
    private val cap = 360
    private val x = FloatArray(cap)
    private val y = FloatArray(cap)
    private val vx = FloatArray(cap)
    private val vy = FloatArray(cap)
    private val life = FloatArray(cap)
    private val decay = FloatArray(cap)
    private val sz = FloatArray(cap)
    private val col = IntArray(cap)
    private var n = 0

    fun clear() { n = 0 }

    fun burst(px: Float, py: Float, color: Int, count: Int, speed: Float, size: Float = 1f) {
        for (i in 0 until count) {
            if (n >= cap) return
            val a = Random.nextFloat() * 6.2831855f
            val s = (0.25f + 0.75f * Random.nextFloat()) * speed
            x[n] = px
            y[n] = py
            vx[n] = cos(a) * s
            vy[n] = sin(a) * s
            life[n] = 1f
            decay[n] = 1.1f + Random.nextFloat() * 1.4f
            sz[n] = (3f + Random.nextFloat() * 5f) * size
            col[n] = color
            n++
        }
    }

    fun update(dt: Float) {
        val drag = max(0f, 1f - 2.2f * dt)
        var i = n - 1
        while (i >= 0) {
            life[i] -= decay[i] * dt
            if (life[i] <= 0f) {
                n--
                x[i] = x[n]; y[i] = y[n]; vx[i] = vx[n]; vy[i] = vy[n]
                life[i] = life[n]; decay[i] = decay[n]; sz[i] = sz[n]; col[i] = col[n]
            } else {
                x[i] += vx[i] * dt
                y[i] += vy[i] * dt
                vx[i] *= drag
                vy[i] *= drag
            }
            i--
        }
    }

    fun draw(c: Canvas) {
        fillP.shader = null
        for (i in 0 until n) {
            fillP.color = alphaOf(col[i], life[i])
            c.drawCircle(x[i], y[i], sz[i] * (0.4f + 0.6f * life[i]), fillP)
        }
    }
}

// ---------------------------------------------------------------- звук (синтез WAV + SoundPool)

class Note(val f: Float, val d: Float, val wave: Int, val vol: Float, val f2: Float = f)

private fun synth(notes: List<Note>): ByteArray {
    val rate = 22050
    var total = 0
    for (n in notes) total += (n.d * rate).toInt()
    val pcm = ShortArray(total)
    var pos = 0
    var phase = 0.0
    for (n in notes) {
        val len = (n.d * rate).toInt()
        for (i in 0 until len) {
            val t = i.toFloat() / len
            val f = n.f + (n.f2 - n.f) * t
            phase += f.toDouble() / rate
            val p = (phase % 1.0).toFloat()
            val s = when (n.wave) {
                0 -> sin(2.0 * PI * p).toFloat()
                1 -> if (p < 0.5f) 1f else -1f
                2 -> 2f * p - 1f
                3 -> 4f * abs(p - 0.5f) - 1f
                else -> Random.nextFloat() * 2f - 1f
            }
            val attack = min(1f, i / (rate * 0.004f))
            val env = (1f - t).pow(2) * attack
            pcm[pos++] = (s * env * n.vol * 30000f).toInt().toShort()
        }
    }
    val bb = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    bb.put("RIFF".toByteArray())
    bb.putInt(36 + pcm.size * 2)
    bb.put("WAVE".toByteArray())
    bb.put("fmt ".toByteArray())
    bb.putInt(16)
    bb.putShort(1.toShort())
    bb.putShort(1.toShort())
    bb.putInt(rate)
    bb.putInt(rate * 2)
    bb.putShort(2.toShort())
    bb.putShort(16.toShort())
    bb.put("data".toByteArray())
    bb.putInt(pcm.size * 2)
    for (s in pcm) bb.putShort(s)
    return bb.array()
}

class Sfx(ctx: Context) {
    var enabled = true
    private val pool: SoundPool
    private val ids = IntArray(S_COUNT)

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        val defs = arrayOf(
            listOf(Note(520f, 0.04f, 0, 0.35f)),                                           // NAV
            listOf(Note(523f, 0.07f, 3, 0.5f), Note(784f, 0.12f, 3, 0.5f)),                // SELECT
            listOf(Note(330f, 0.06f, 3, 0.55f)),                                           // BOUNCE
            listOf(Note(760f, 0.08f, 3, 0.5f, 520f)),                                      // BRICK
            listOf(Note(660f, 0.07f, 0, 0.5f), Note(990f, 0.13f, 0, 0.5f)),                // SCORE
            listOf(Note(900f, 0.07f, 1, 0.16f, 420f)),                                     // SHOOT
            listOf(Note(170f, 0.3f, 4, 0.6f)),                                             // BOOM
            listOf(Note(300f, 0.18f, 2, 0.4f, 200f), Note(220f, 0.18f, 2, 0.4f, 150f), Note(150f, 0.4f, 2, 0.4f, 70f)), // OVER
            listOf(Note(500f, 0.06f, 0, 0.5f), Note(750f, 0.06f, 0, 0.5f), Note(1100f, 0.12f, 0, 0.5f)), // POWER
            listOf(Note(180f, 0.09f, 3, 0.7f, 90f)),                                       // DROP
            listOf(Note(440f, 0.07f, 0, 0.5f), Note(660f, 0.07f, 0, 0.5f), Note(880f, 0.07f, 0, 0.5f), Note(1320f, 0.16f, 0, 0.5f)), // LINE
            listOf(Note(220f, 0.1f, 2, 0.45f, 90f))                                        // HIT
        )
        for (i in 0 until S_COUNT) {
            try {
                val f = File(ctx.cacheDir, "sfx_$i.wav")
                f.writeBytes(synth(defs[i]))
                ids[i] = pool.load(f.absolutePath, 1)
            } catch (e: Exception) {
                ids[i] = 0
            }
        }
    }

    fun play(i: Int, vol: Float = 1f, rate: Float = 1f) {
        if (!enabled || ids[i] == 0) return
        pool.play(ids[i], vol, vol, 1, 0, rate)
    }

    fun release() {
        pool.release()
    }
}

// ---------------------------------------------------------------- базовый класс игры

abstract class Game(protected val app: App) {
    abstract val id: String
    abstract val title: String
    abstract val tag1: String
    abstract val tag2: String
    abstract val hint: String
    abstract val accent: Int

    var score = 0
    var over = false
    var lives = -1

    private var shownScore = -1
    private var scoreStr = "0"
    private var shownBest = -1
    private var bestStr = "0"

    protected val input: Input get() = app.input
    protected val sfx: Sfx get() = app.sfx
    protected val fx: Particles get() = app.fx

    abstract fun reset()
    abstract fun update(dt: Float)
    abstract fun draw(c: Canvas)
    open fun onPress(k: Int) {}

    protected fun add(p: Int) { score += p }

    protected fun shake(t: Float) { if (t > app.shake) app.shake = t }

    protected fun scoreText(): String {
        if (shownScore != score) {
            shownScore = score
            scoreStr = score.toString()
        }
        return scoreStr
    }

    protected fun bestText(): String {
        val best = max(app.records.get(id), score)
        if (best != shownBest) {
            shownBest = best
            bestStr = best.toString()
        }
        return bestStr
    }

    protected fun hud(c: Canvas, info: String) {
        c.pill(60f, 34f, 270f, "СЧЁТ", scoreText())
        c.pill(350f, 34f, 270f, "РЕКОРД", bestText())
        if (lives >= 0) {
            val w = 70f + max(lives, 3) * 46f
            c.rbox(640f, 34f, w, 96f, 24f, C_PILL)
            c.rline(640f, 34f, w, 96f, 24f, 0x22FFFFFF.toInt(), 2f)
            for (i in 0 until lives) c.heart(640f + 46f + i * 46f, 80f, 15f, C_RED)
        }
        c.label(info, 1860f, 98f, 40f, C_MUTED, Paint.Align.RIGHT)
        if (hint.isNotEmpty()) c.label(hint, 960f, 1046f, 28f, alphaOf(C_MUTED, 0.9f))
    }
}

// ================================================================ ИГРА 1: АРКАНОИД

class ArkanoidGame(app: App) : Game(app) {
    override val id = "arkanoid"
    override val title = "Арканоид"
    override val tag1 = "Разбивайте блоки"
    override val tag2 = "неоновым мячом"
    override val hint = "Влево / вправо — платформа        OK — запустить мяч        Назад — пауза"
    override val accent = C_CYAN

    private val cols = 12
    private val rows = 6
    private val bw = 135f
    private val bh = 40f
    private val gap = 10f
    private val bx0 = 90f
    private val by0 = 215f
    private val padY = 950f
    private val padH = 26f
    private val ballR = 14f
    private val wallL = 60f
    private val wallR = 1860f
    private val wallT = 150f

    private val hp = IntArray(cols * rows)
    private var left = 0
    private var level = 1
    private var info = "Уровень 1"
    private var padX = 960f
    private var padVx = 0f
    private var padW = 240f
    private var bx = 0f
    private var by = 0f
    private var vx = 0f
    private var vy = 0f
    private var speed = 640f
    private var stuck = true
    private val trail = FloatArray(32)
    private var trailN = 0
    private val bg = LinearGradient(0f, 0f, 0f, VH, 0xFF0E1A33.toInt(), 0xFF05070D.toInt(), Shader.TileMode.CLAMP)

    override fun reset() {
        score = 0
        over = false
        lives = 3
        level = 1
        info = "Уровень 1"
        padW = 240f
        padX = 960f
        padVx = 0f
        buildLevel()
        resetBall()
    }

    private fun buildLevel() {
        left = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                var h = 1
                when (level % 4) {
                    1 -> if (r >= 5) h = 0
                    2 -> if (r == 0) h = 2
                    3 -> {
                        if (r in 1..4 && (r + c) % 2 == 0) h = 0
                        if (r == 0) h = 2
                    }
                    else -> {
                        if (c < r || c > cols - 1 - r) h = 0
                        if (r == 0) h = 2
                    }
                }
                if (level >= 5 && h > 0 && r < 2) h = 2
                hp[r * cols + c] = h
                if (h > 0) left++
            }
        }
    }

    private fun resetBall() {
        stuck = true
        trailN = 0
        speed = min(1000f, 640f + (level - 1) * 45f)
        vx = 0f
        vy = 0f
        bx = padX
        by = padY - ballR - 2f
    }

    override fun onPress(k: Int) {
        if ((k == K_OK || k == K_UP) && stuck) {
            stuck = false
            val a = (Random.nextFloat() - 0.5f) * 0.6f
            vx = sin(a) * speed
            vy = -cos(a) * speed
            sfx.play(S_SELECT, 0.6f)
        }
    }

    private fun pushTrail() {
        if (trailN < 16) trailN++
        for (i in trailN - 1 downTo 1) {
            trail[i * 2] = trail[(i - 1) * 2]
            trail[i * 2 + 1] = trail[(i - 1) * 2 + 1]
        }
        trail[0] = bx
        trail[1] = by
    }

    private fun normalizeBall() {
        val m = sqrt(vx * vx + vy * vy)
        if (m < 1f) {
            vx = 0f
            vy = -speed
            return
        }
        vx = vx / m * speed
        vy = vy / m * speed
        val minVy = speed * 0.28f
        if (abs(vy) < minVy) {
            vy = if (vy < 0f) -minVy else minVy
            val rest = sqrt(speed * speed - vy * vy)
            vx = if (vx < 0f) -rest else rest
        }
    }

    private fun hitBrick(i: Int, x0: Float, y0: Float, row: Int) {
        hp[i]--
        val col = BRICK_COLORS[row]
        if (hp[i] <= 0) {
            left--
            add((rows - row) * 10)
            fx.burst(x0 + bw / 2f, y0 + bh / 2f, col, 14, 340f)
            sfx.play(S_BRICK, 0.8f, 0.9f + Random.nextFloat() * 0.4f)
            shake(0.05f)
        } else {
            fx.burst(x0 + bw / 2f, y0 + bh / 2f, 0xFFFFFFFF.toInt(), 5, 200f, 0.7f)
            sfx.play(S_HIT, 0.5f, 1.4f)
        }
    }

    private fun step(dt: Float) {
        bx += vx * dt
        by += vy * dt
        if (bx - ballR < wallL) {
            bx = wallL + ballR
            vx = abs(vx)
            sfx.play(S_BOUNCE, 0.5f)
        } else if (bx + ballR > wallR) {
            bx = wallR - ballR
            vx = -abs(vx)
            sfx.play(S_BOUNCE, 0.5f)
        }
        if (by - ballR < wallT) {
            by = wallT + ballR
            vy = abs(vy)
            sfx.play(S_BOUNCE, 0.5f)
        }
        // платформа
        if (vy > 0f && by + ballR >= padY && by - ballR <= padY + padH &&
            bx >= padX - padW / 2f - ballR * 0.6f && bx <= padX + padW / 2f + ballR * 0.6f &&
            by <= padY + padH * 0.6f
        ) {
            val off = ((bx - padX) / (padW / 2f)).coerceIn(-1f, 1f)
            val ang = off * 1.1f
            vx = sin(ang) * speed
            vy = -cos(ang) * speed
            by = padY - ballR
            sfx.play(S_BOUNCE, 0.8f, 1.2f)
            fx.burst(bx, padY, C_CYAN, 6, 170f, 0.6f)
        }
        // кирпичи
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i = r * cols + c
                if (hp[i] <= 0) continue
                val x0 = bx0 + c * (bw + gap)
                val y0 = by0 + r * (bh + gap)
                val nx = bx.coerceIn(x0, x0 + bw)
                val ny = by.coerceIn(y0, y0 + bh)
                val dx = bx - nx
                val dy = by - ny
                val d2 = dx * dx + dy * dy
                if (d2 < ballR * ballR) {
                    if (d2 > 0.0001f) {
                        val d = sqrt(d2)
                        val nxn = dx / d
                        val nyn = dy / d
                        val dot = vx * nxn + vy * nyn
                        if (dot < 0f) {
                            vx -= 2f * dot * nxn
                            vy -= 2f * dot * nyn
                        }
                        bx += nxn * (ballR - d)
                        by += nyn * (ballR - d)
                    } else {
                        val ovL = bx - x0
                        val ovR = x0 + bw - bx
                        val ovT = by - y0
                        val ovB = y0 + bh - by
                        val m = min(min(ovL, ovR), min(ovT, ovB))
                        if (m == ovL || m == ovR) vx = -vx else vy = -vy
                    }
                    hitBrick(i, x0, y0, r)
                    normalizeBall()
                    return
                }
            }
        }
    }

    override fun update(dt: Float) {
        val l = input.held(K_LEFT)
        val r = input.held(K_RIGHT)
        val target = if (l && !r) -1500f else if (r && !l) 1500f else 0f
        padVx += (target - padVx) * min(1f, dt * 15f)
        padX += padVx * dt
        val minX = wallL + 6f + padW / 2f
        val maxX = wallR - 6f - padW / 2f
        if (padX < minX) { padX = minX; padVx = 0f }
        if (padX > maxX) { padX = maxX; padVx = 0f }

        if (stuck) {
            bx = padX
            by = padY - ballR - 2f
        } else {
            pushTrail()
            val steps = 3
            for (s in 0 until steps) step(dt / steps)
            if (left <= 0) {
                level++
                info = "Уровень $level"
                add(500)
                sfx.play(S_SCORE)
                buildLevel()
                resetBall()
                return
            }
            if (by - ballR > 1070f) {
                lives--
                shake(0.25f)
                sfx.play(S_BOOM, 0.6f)
                fx.burst(bx, 1040f, C_CYAN, 24, 400f)
                if (lives <= 0) over = true else resetBall()
            }
        }
    }

    override fun draw(c: Canvas) {
        fillP.shader = bg
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null
        c.rline(wallL - 3f, wallT - 3f, wallR - wallL + 6f, 1000f, 14f, alphaOf(C_CYAN, 0.35f), 6f)

        // кирпичи
        for (r in 0 until rows) {
            for (cc in 0 until cols) {
                val h = hp[r * cols + cc]
                if (h <= 0) continue
                val x0 = bx0 + cc * (bw + gap)
                val y0 = by0 + r * (bh + gap)
                val col = BRICK_COLORS[r]
                c.rbox(x0, y0, bw, bh, 8f, col)
                c.rbox(x0 + 4f, y0 + 4f, bw - 8f, bh * 0.35f, 5f, alphaOf(0xFFFFFFFF.toInt(), 0.3f))
                if (h > 1) c.rline(x0 + 2f, y0 + 2f, bw - 4f, bh - 4f, 7f, alphaOf(0xFFFFFFFF.toInt(), 0.85f), 4f)
            }
        }

        // платформа
        c.rbox(padX - padW / 2f - 8f, padY - 8f, padW + 16f, padH + 16f, 20f, alphaOf(C_ACCENT, 0.18f))
        c.rbox(padX - padW / 2f, padY, padW, padH, 13f, C_ACCENT)
        c.rbox(padX - padW / 2f + 8f, padY + 4f, padW - 16f, 7f, 4f, alphaOf(0xFFFFFFFF.toInt(), 0.45f))

        // мяч и шлейф
        for (i in 0 until trailN) {
            val k = 1f - i / 16f
            c.disc(trail[i * 2], trail[i * 2 + 1], ballR * 0.8f * k, alphaOf(C_CYAN, 0.3f * k))
        }
        c.disc(bx, by, ballR * 2.1f, alphaOf(C_CYAN, 0.2f))
        c.disc(bx, by, ballR, 0xFFFFFFFF.toInt())

        if (stuck) {
            val a = 0.6f + 0.4f * sin(app.time * 5f)
            c.label("Нажмите OK, чтобы запустить мяч", 960f, 840f, 42f, alphaOf(C_TEXT, a))
        }
        hud(c, info)
    }
}

// ================================================================ ИГРА 2: ЗМЕЙКА

class SnakeGame(app: App) : Game(app) {
    override val id = "snake"
    override val title = "Змейка"
    override val tag1 = "Плавная змейка,"
    override val tag2 = "собирайте кристаллы"
    override val hint = "Стрелки — направление        Золотой кристалл даёт 50 очков        Назад — пауза"
    override val accent = C_ACCENT

    private val gCols = 44
    private val gRows = 21
    private val cell = 40f
    private val ox = 80f
    private val oy = 150f
    private val maxLen = gCols * gRows
    private val cx = IntArray(maxLen)
    private val cy = IntArray(maxLen)
    private val px = IntArray(maxLen)
    private val py = IntArray(maxLen)
    private var len = 3
    private var dir = 1
    private val dq = IntArray(2)
    private var qLen = 0
    private var timer = 0f
    private var interval = 0.125f
    private var foodX = 0
    private var foodY = 0
    private var bonusX = -1
    private var bonusY = -1
    private var bonusT = 0f
    private var eaten = 0
    private val dxs = intArrayOf(0, 1, 0, -1)
    private val dys = intArrayOf(-1, 0, 1, 0)
    private val grid = FloatArray((gCols + 1 + gRows + 1) * 4)
    private val bg = LinearGradient(0f, 0f, 0f, VH, 0xFF0B1424.toInt(), 0xFF05080F.toInt(), Shader.TileMode.CLAMP)

    init {
        var k = 0
        for (i in 0..gCols) {
            val x = ox + i * cell
            grid[k++] = x; grid[k++] = oy; grid[k++] = x; grid[k++] = oy + gRows * cell
        }
        for (j in 0..gRows) {
            val y = oy + j * cell
            grid[k++] = ox; grid[k++] = y; grid[k++] = ox + gCols * cell; grid[k++] = y
        }
    }

    override fun reset() {
        score = 0
        over = false
        lives = -1
        len = 3
        val sx = gCols / 2
        val sy = gRows / 2
        for (i in 0 until 3) {
            cx[i] = sx - i; cy[i] = sy
            px[i] = cx[i]; py[i] = cy[i]
        }
        dir = 1
        qLen = 0
        timer = 0f
        interval = 0.125f
        eaten = 0
        bonusX = -1
        placeFood()
    }

    private fun isBody(x: Int, y: Int): Boolean {
        for (i in 0 until len) if (cx[i] == x && cy[i] == y) return true
        return false
    }

    private fun placeFood() {
        for (t in 0 until 120) {
            val x = Random.nextInt(gCols)
            val y = Random.nextInt(gRows)
            if (!isBody(x, y) && !(x == bonusX && y == bonusY)) {
                foodX = x; foodY = y
                return
            }
        }
        for (y in 0 until gRows) for (x in 0 until gCols) {
            if (!isBody(x, y)) { foodX = x; foodY = y; return }
        }
    }

    private fun spawnBonus() {
        for (t in 0 until 120) {
            val x = Random.nextInt(gCols)
            val y = Random.nextInt(gRows)
            if (!isBody(x, y) && !(x == foodX && y == foodY)) {
                bonusX = x; bonusY = y; bonusT = 7f
                return
            }
        }
    }

    override fun onPress(k: Int) {
        val d = when (k) {
            K_UP -> 0
            K_RIGHT -> 1
            K_DOWN -> 2
            K_LEFT -> 3
            else -> -1
        }
        if (d < 0) return
        val last = if (qLen > 0) dq[qLen - 1] else dir
        if (d != last && d != (last + 2) % 4 && qLen < 2) {
            dq[qLen++] = d
        }
    }

    private fun die() {
        over = true
        shake(0.35f)
        fx.burst(ox + cx[0] * cell + cell / 2f, oy + cy[0] * cell + cell / 2f, C_ACCENT, 40, 520f)
    }

    private fun stepOnce() {
        if (qLen > 0) {
            dir = dq[0]
            dq[0] = dq[1]
            qLen--
        }
        var nx = cx[0] + dxs[dir]
        var ny = cy[0] + dys[dir]
        if (nx < 0) nx = gCols - 1 else if (nx >= gCols) nx = 0
        if (ny < 0) ny = gRows - 1 else if (ny >= gRows) ny = 0

        val eat = nx == foodX && ny == foodY
        val bonusHit = bonusX >= 0 && nx == bonusX && ny == bonusY
        val checkLen = if (eat || bonusHit) len else len - 1
        for (i in 0 until checkLen) {
            if (cx[i] == nx && cy[i] == ny) {
                die()
                return
            }
        }
        System.arraycopy(cx, 0, px, 0, len)
        System.arraycopy(cy, 0, py, 0, len)
        val tailX = cx[len - 1]
        val tailY = cy[len - 1]
        System.arraycopy(cx, 0, cx, 1, len - 1)
        System.arraycopy(cy, 0, cy, 1, len - 1)
        cx[0] = nx
        cy[0] = ny
        if ((eat || bonusHit) && len < maxLen) {
            px[len] = tailX; py[len] = tailY
            cx[len] = tailX; cy[len] = tailY
            len++
        }
        if (eat) {
            add(10)
            eaten++
            interval = max(0.055f, 0.125f - eaten * 0.0016f)
            sfx.play(S_SCORE, 0.7f)
            fx.burst(ox + nx * cell + cell / 2f, oy + ny * cell + cell / 2f, C_RED, 16, 320f)
            placeFood()
            if (eaten % 5 == 0 && bonusX < 0) spawnBonus()
        }
        if (bonusHit) {
            add(50)
            bonusX = -1
            sfx.play(S_POWER, 0.8f)
            fx.burst(ox + nx * cell + cell / 2f, oy + ny * cell + cell / 2f, C_AMBER, 28, 420f)
        }
    }

    override fun update(dt: Float) {
        if (over) return
        if (bonusX >= 0) {
            bonusT -= dt
            if (bonusT <= 0f) bonusX = -1
        }
        timer += dt
        while (timer >= interval && !over) {
            timer -= interval
            stepOnce()
        }
    }

    override fun draw(c: Canvas) {
        fillP.shader = bg
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null

        c.rbox(ox - 12f, oy - 12f, gCols * cell + 24f, gRows * cell + 24f, 26f, 0xFF0A1220.toInt())
        lineP.shader = null
        lineP.strokeCap = Paint.Cap.BUTT
        lineP.color = 0x0DFFFFFF
        lineP.strokeWidth = 1f
        c.drawLines(grid, lineP)
        c.rline(ox - 12f, oy - 12f, gCols * cell + 24f, gRows * cell + 24f, 26f, alphaOf(C_ACCENT, 0.4f), 4f)

        // кристалл
        val pulse = 1f + 0.12f * sin(app.time * 7f)
        val fxp = ox + foodX * cell + cell / 2f
        val fyp = oy + foodY * cell + cell / 2f
        c.disc(fxp, fyp, cell * 0.85f * pulse, alphaOf(C_RED, 0.22f))
        c.disc(fxp, fyp, cell * 0.36f * pulse, C_RED)
        c.disc(fxp - cell * 0.1f, fyp - cell * 0.1f, cell * 0.1f, alphaOf(0xFFFFFFFF.toInt(), 0.7f))

        // золотой бонус
        if (bonusX >= 0) {
            val bxp = ox + bonusX * cell + cell / 2f
            val byp = oy + bonusY * cell + cell / 2f
            val bp = 1f + 0.18f * sin(app.time * 10f)
            c.disc(bxp, byp, cell * 1.0f * bp, alphaOf(C_AMBER, 0.25f))
            c.disc(bxp, byp, cell * 0.42f * bp, C_AMBER)
            c.disc(bxp - cell * 0.1f, byp - cell * 0.1f, cell * 0.12f, alphaOf(0xFFFFFFFF.toInt(), 0.8f))
            c.ring(bxp, byp, cell * 0.7f, alphaOf(C_AMBER, min(1f, bonusT / 2f)), 3f)
        }

        // змейка
        val t = (timer / interval).coerceIn(0f, 1f)
        pathA.rewind()
        var prevX = 0f
        var prevY = 0f
        var headX = 0f
        var headY = 0f
        for (i in 0 until len) {
            var ix = cx[i].toFloat()
            var iy = cy[i].toFloat()
            val ddx = ix - px[i]
            val ddy = iy - py[i]
            if (abs(ddx) <= 1f && abs(ddy) <= 1f) {
                ix = px[i] + ddx * t
                iy = py[i] + ddy * t
            }
            val sx = ox + ix * cell + cell / 2f
            val sy = oy + iy * cell + cell / 2f
            val wrapped = i > 0 && (abs(sx - prevX) > cell * 1.5f || abs(sy - prevY) > cell * 1.5f)
            if (i == 0) {
                pathA.moveTo(sx, sy)
                headX = sx
                headY = sy
            } else if (wrapped) {
                pathA.moveTo(sx, sy)
            } else {
                pathA.lineTo(sx, sy)
            }
            prevX = sx
            prevY = sy
        }
        c.pline(pathA, 0xFF008F46.toInt(), cell * 0.86f)
        c.pline(pathA, 0xFF00D26A.toInt(), cell * 0.62f)
        c.pline(pathA, alphaOf(0xFFFFFFFF.toInt(), 0.14f), cell * 0.2f)

        // голова
        c.disc(headX, headY, cell * 0.52f, C_ACCENT)
        val dX = dxs[dir].toFloat()
        val dY = dys[dir].toFloat()
        val perpX = -dY
        val perpY = dX
        for (s in -1..1 step 2) {
            val ex = headX + dX * cell * 0.14f + perpX * cell * 0.2f * s
            val ey = headY + dY * cell * 0.14f + perpY * cell * 0.2f * s
            c.disc(ex, ey, 7f, 0xFFFFFFFF.toInt())
            c.disc(ex + dX * 2.5f, ey + dY * 2.5f, 3.6f, 0xFF05080D.toInt())
        }
        hud(c, "Длина $len")
    }
}

// ================================================================ ИГРА 3: ТЕТРИС

private val PATS = arrayOf(
    "0000111100000000", // I
    "1111",             // O
    "010111000",        // T
    "011110000",        // S
    "110011000",        // Z
    "100111000",        // J
    "001111000"         // L
)
private val SIZES = intArrayOf(4, 2, 3, 3, 3, 3, 3)

class TetrisGame(app: App) : Game(app) {
    override val id = "tetris"
    override val title = "Тетрис"
    override val tag1 = "Классика: тень,"
    override val tag2 = "следующие фигуры"
    override val hint = ""
    override val accent = C_PURPLE

    private val bw = 10
    private val bhh = 20
    private val cs = 46f
    private val boardX = 730f
    private val boardY = 80f

    private val board = IntArray(bw * bhh)
    private val rowFlag = BooleanArray(bhh)
    private val bag = IntArray(7)
    private var bagI = 7
    private val queue = IntArray(3)
    private var type = 0
    private var rot = 0
    private var px = 0
    private var py = 0
    private var fallT = 0f
    private var lockT = 0f
    private var lockResets = 0
    private var dasDir = 0
    private var dasT = 0f
    private var arrT = 0f
    private var lines = 0
    private var level = 1
    private var clearing = false
    private var clearT = 0f
    private var clearN = 0
    private val kicks = intArrayOf(0, -1, 1, -2, 2)
    private val pts = intArrayOf(0, 100, 300, 500, 800)
    private val help = arrayOf("Вверх — поворот", "OK — сбросить вниз", "Вниз — ускорить", "Назад — пауза")
    private val grid = FloatArray((bw + 1 + bhh + 1) * 4)
    private val bg = LinearGradient(0f, 0f, 0f, VH, 0xFF120B24.toInt(), 0xFF05070D.toInt(), Shader.TileMode.CLAMP)

    private val rots: Array<Array<IntArray>> = Array(7) { p ->
        val n = SIZES[p]
        var g = Array(n) { r -> IntArray(n) { c -> if (PATS[p][r * n + c] == '1') 1 else 0 } }
        Array(4) {
            val cells = IntArray(8)
            var k = 0
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (g[r][c] == 1 && k < 8) {
                        cells[k++] = c
                        cells[k++] = r
                    }
                }
            }
            val old = g
            g = Array(n) { r -> IntArray(n) { c -> old[n - 1 - c][r] } }
            cells
        }
    }

    init {
        var k = 0
        for (i in 0..bw) {
            val x = boardX + i * cs
            grid[k++] = x; grid[k++] = boardY; grid[k++] = x; grid[k++] = boardY + bhh * cs
        }
        for (j in 0..bhh) {
            val y = boardY + j * cs
            grid[k++] = boardX; grid[k++] = y; grid[k++] = boardX + bw * cs; grid[k++] = y
        }
    }

    private fun nextFromBag(): Int {
        if (bagI >= 7) {
            for (i in 0 until 7) bag[i] = i
            for (i in 6 downTo 1) {
                val j = Random.nextInt(i + 1)
                val t = bag[i]; bag[i] = bag[j]; bag[j] = t
            }
            bagI = 0
        }
        return bag[bagI++]
    }

    override fun reset() {
        score = 0
        over = false
        lives = -1
        for (i in board.indices) board[i] = 0
        lines = 0
        level = 1
        clearing = false
        bagI = 7
        for (i in 0 until 3) queue[i] = nextFromBag()
        dasDir = 0
        dasT = 0f
        arrT = 0f
        spawnPiece()
    }

    private fun fits(t: Int, r: Int, x: Int, y: Int): Boolean {
        val cells = rots[t][r]
        for (i in 0 until 4) {
            val xx = x + cells[i * 2]
            val yy = y + cells[i * 2 + 1]
            if (xx < 0 || xx >= bw || yy >= bhh) return false
            if (yy >= 0 && board[yy * bw + xx] != 0) return false
        }
        return true
    }

    private fun spawnPiece() {
        type = queue[0]
        queue[0] = queue[1]
        queue[1] = queue[2]
        queue[2] = nextFromBag()
        rot = 0
        px = (bw - SIZES[type]) / 2
        py = if (type == 0) -1 else 0
        fallT = 0f
        lockT = 0f
        lockResets = 0
        if (!fits(type, rot, px, py)) over = true
    }

    private fun touched() {
        if (!fits(type, rot, px, py + 1) && lockResets < 15) {
            lockT = 0f
            lockResets++
        }
    }

    private fun tryMove(d: Int) {
        if (fits(type, rot, px + d, py)) {
            px += d
            touched()
        }
    }

    override fun onPress(k: Int) {
        if (clearing || over) return
        if (k == K_UP) {
            val nr = (rot + 1) and 3
            for (kk in kicks) {
                if (fits(type, nr, px + kk, py)) {
                    rot = nr
                    px += kk
                    touched()
                    sfx.play(S_NAV, 0.7f, 1.3f)
                    return
                }
            }
            if (fits(type, nr, px, py - 1)) {
                rot = nr
                py--
                touched()
                sfx.play(S_NAV, 0.7f, 1.3f)
            }
        } else if (k == K_OK) {
            while (fits(type, rot, px, py + 1)) {
                py++
                add(2)
            }
            shake(0.07f)
            lockPiece()
        }
    }

    private fun interval(): Float = max(0.05f, 0.8f * 0.86f.pow(level - 1))

    private fun lockPiece() {
        val cells = rots[type][rot]
        for (i in 0 until 4) {
            val x = px + cells[i * 2]
            val y = py + cells[i * 2 + 1]
            if (y in 0 until bhh && x in 0 until bw) board[y * bw + x] = type + 1
        }
        sfx.play(S_DROP, 0.7f)
        var n = 0
        for (r in 0 until bhh) {
            var full = true
            for (c in 0 until bw) {
                if (board[r * bw + c] == 0) { full = false; break }
            }
            rowFlag[r] = full
            if (full) n++
        }
        if (n > 0) {
            clearing = true
            clearT = 0.28f
            clearN = n
            sfx.play(S_LINE, 0.8f)
            shake(0.12f)
            for (r in 0 until bhh) {
                if (rowFlag[r]) {
                    for (c in 0 until bw step 2) {
                        fx.burst(boardX + c * cs + cs, boardY + r * cs + cs / 2f, TET_COLORS[board[r * bw + c]], 4, 360f)
                    }
                }
            }
        } else {
            spawnPiece()
        }
    }

    private fun finishClear() {
        var dst = bhh - 1
        for (src in bhh - 1 downTo 0) {
            if (rowFlag[src]) continue
            if (dst != src) {
                for (c in 0 until bw) board[dst * bw + c] = board[src * bw + c]
            }
            dst--
        }
        while (dst >= 0) {
            for (c in 0 until bw) board[dst * bw + c] = 0
            dst--
        }
        lines += clearN
        level = lines / 10 + 1
        add(pts[min(clearN, 4)] * level)
        clearing = false
        for (r in 0 until bhh) rowFlag[r] = false
        spawnPiece()
    }

    override fun update(dt: Float) {
        if (over) return
        if (clearing) {
            clearT -= dt
            if (clearT <= 0f) finishClear()
            return
        }
        val l = input.held(K_LEFT)
        val r = input.held(K_RIGHT)
        val d = if (l && !r) -1 else if (r && !l) 1 else 0
        if (d == 0) {
            dasDir = 0
            dasT = 0f
        } else if (d != dasDir) {
            dasDir = d
            dasT = 0f
            arrT = 0f
            tryMove(d)
        } else {
            dasT += dt
            if (dasT >= 0.17f) {
                arrT += dt
                while (arrT >= 0.05f) {
                    arrT -= 0.05f
                    tryMove(d)
                }
            }
        }
        val soft = input.held(K_DOWN)
        var gi = interval()
        if (soft && gi > 0.04f) gi = 0.04f
        fallT += dt
        while (fallT >= gi) {
            fallT -= gi
            if (fits(type, rot, px, py + 1)) {
                py++
                if (soft) add(1)
            } else {
                fallT = 0f
                break
            }
        }
        if (!fits(type, rot, px, py + 1)) {
            lockT += dt
            if (lockT >= 0.45f) lockPiece()
        } else {
            lockT = 0f
        }
    }

    private fun bigPill(c: Canvas, x: Float, y: Float, lab: String, value: String) {
        c.rbox(x, y, 420f, 130f, 28f, C_PILL)
        c.rline(x, y, 420f, 130f, 28f, 0x22FFFFFF.toInt(), 2f)
        c.label(lab, x + 28f, y + 42f, 26f, C_MUTED, Paint.Align.LEFT)
        c.label(value, x + 28f, y + 108f, 64f, C_TEXT, Paint.Align.LEFT)
    }

    private fun drawPreview(c: Canvas, t: Int, cxp: Float, cyp: Float) {
        val cells = rots[t][0]
        var minX = 99; var maxX = -99; var minY = 99; var maxY = -99
        for (i in 0 until 4) {
            minX = min(minX, cells[i * 2]); maxX = max(maxX, cells[i * 2])
            minY = min(minY, cells[i * 2 + 1]); maxY = max(maxY, cells[i * 2 + 1])
        }
        val s = 34f
        val w = (maxX - minX + 1) * s
        val h = (maxY - minY + 1) * s
        for (i in 0 until 4) {
            c.tetCell(cxp - w / 2f + (cells[i * 2] - minX) * s, cyp - h / 2f + (cells[i * 2 + 1] - minY) * s, s, TET_COLORS[t + 1])
        }
    }

    override fun draw(c: Canvas) {
        fillP.shader = bg
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null

        // левая панель
        bigPill(c, 140f, 100f, "СЧЁТ", scoreText())
        bigPill(c, 140f, 250f, "РЕКОРД", bestText())
        bigPill(c, 140f, 400f, "УРОВЕНЬ", level.toString())
        bigPill(c, 140f, 550f, "ЛИНИИ", lines.toString())

        // правая панель
        c.rbox(1360f, 100f, 420f, 520f, 28f, C_PILL)
        c.rline(1360f, 100f, 420f, 520f, 28f, 0x22FFFFFF.toInt(), 2f)
        c.label("ДАЛЕЕ", 1390f, 142f, 26f, C_MUTED, Paint.Align.LEFT)
        for (i in 0 until 3) drawPreview(c, queue[i], 1570f, 245f + i * 150f)
        c.rbox(1360f, 650f, 420f, 330f, 28f, C_PILL)
        c.rline(1360f, 650f, 420f, 330f, 28f, 0x22FFFFFF.toInt(), 2f)
        c.label("УПРАВЛЕНИЕ", 1390f, 700f, 26f, C_MUTED, Paint.Align.LEFT)
        for (i in help.indices) c.label(help[i], 1390f, 770f + i * 58f, 34f, C_TEXT, Paint.Align.LEFT)

        // стакан
        c.rbox(boardX - 16f, boardY - 16f, bw * cs + 32f, bhh * cs + 32f, 22f, 0xFF0A1020.toInt())
        lineP.shader = null
        lineP.strokeCap = Paint.Cap.BUTT
        lineP.color = 0x10FFFFFF
        lineP.strokeWidth = 1f
        c.drawLines(grid, lineP)
        c.rline(boardX - 16f, boardY - 16f, bw * cs + 32f, bhh * cs + 32f, 22f, alphaOf(C_PURPLE, 0.55f), 4f)

        for (r in 0 until bhh) {
            for (cc in 0 until bw) {
                val v = board[r * bw + cc]
                if (v != 0) c.tetCell(boardX + cc * cs, boardY + r * cs, cs, TET_COLORS[v])
            }
        }

        if (clearing) {
            val a = (clearT / 0.28f).coerceIn(0f, 1f)
            for (r in 0 until bhh) {
                if (rowFlag[r]) c.rbox(boardX, boardY + r * cs, bw * cs, cs, 6f, alphaOf(0xFFFFFFFF.toInt(), 0.35f + 0.6f * a))
            }
        } else if (!over) {
            val cells = rots[type][rot]
            var gy = py
            while (fits(type, rot, px, gy + 1)) gy++
            val col = TET_COLORS[type + 1]
            for (i in 0 until 4) {
                val gx = px + cells[i * 2]
                val gyy = gy + cells[i * 2 + 1]
                if (gyy >= 0) c.rline(boardX + gx * cs + 3f, boardY + gyy * cs + 3f, cs - 6f, cs - 6f, 8f, alphaOf(col, 0.55f), 3f)
            }
            for (i in 0 until 4) {
                val x = px + cells[i * 2]
                val y = py + cells[i * 2 + 1]
                if (y >= 0) c.tetCell(boardX + x * cs, boardY + y * cs, cs, col)
            }
        }
    }
}

// ================================================================ ИГРА 4: КОСМОС

class ShooterGame(app: App) : Game(app) {
    override val id = "shooter"
    override val title = "Космос"
    override val tag1 = "Волны пришельцев,"
    override val tag2 = "улучшения оружия"
    override val hint = "Стрелки — полёт корабля        Огонь ведётся автоматически        Назад — пауза"
    override val accent = C_PINK

    private val ecols = 10
    private val maxRows = 6
    private val spX = 130f
    private val spY = 78f
    private val baseX = 375f
    private val baseY = 190f
    private val eHp = IntArray(ecols * maxRows)
    private val eFlash = FloatArray(ecols * maxRows)
    private var rowsN = 4
    private var wave = 1
    private var alive = 0
    private var total = 1
    private var offX = 0f
    private var offY = -260f
    private var dirF = 1f
    private var shootT = 1f

    private var sx = 960f
    private var sy = 900f
    private var svx = 0f
    private var svy = 0f
    private var weapon = 1
    private var fireT = 0f
    private var invuln = 0f
    private var shield = 0f
    private var info = "Волна 1    Оружие 1"

    private val pbx = FloatArray(48)
    private val pby = FloatArray(48)
    private val pbvx = FloatArray(48)
    private var pbN = 0
    private val ebx = FloatArray(48)
    private val eby = FloatArray(48)
    private var ebN = 0
    private val pux = FloatArray(8)
    private val puy = FloatArray(8)
    private val put = IntArray(8)
    private var puN = 0

    private val stars = Starfield(3, 40, 40f, 220f)
    private val bg = LinearGradient(0f, 0f, 0f, VH, 0xFF0A0A22.toInt(), 0xFF04050C.toInt(), Shader.TileMode.CLAMP)

    private fun refreshInfo() { info = "Волна $wave    Оружие $weapon" }

    override fun reset() {
        score = 0
        over = false
        lives = 3
        wave = 1
        weapon = 1
        sx = 960f; sy = 900f; svx = 0f; svy = 0f
        fireT = 0f; invuln = 0f; shield = 0f
        pbN = 0; ebN = 0; puN = 0
        spawnWave()
        refreshInfo()
    }

    private fun spawnWave() {
        rowsN = min(maxRows, 3 + (wave + 1) / 2)
        alive = 0
        for (i in eHp.indices) eHp[i] = 0
        for (r in 0 until rowsN) {
            for (c in 0 until ecols) {
                eHp[r * ecols + c] = 1 + (if (r == 0) 1 else 0) + wave / 4
                eFlash[r * ecols + c] = 0f
                alive++
            }
        }
        total = alive
        offX = 0f
        offY = -260f
        dirF = 1f
        shootT = 1.2f
        ebN = 0
    }

    private fun fire() {
        sfx.play(S_SHOOT, 0.35f, 0.9f + Random.nextFloat() * 0.2f)
        when (weapon) {
            1 -> addBullet(sx, sy - 46f, 0f)
            2 -> { addBullet(sx - 16f, sy - 40f, 0f); addBullet(sx + 16f, sy - 40f, 0f) }
            else -> { addBullet(sx, sy - 48f, 0f); addBullet(sx - 24f, sy - 38f, -170f); addBullet(sx + 24f, sy - 38f, 170f) }
        }
    }

    private fun addBullet(x: Float, y: Float, vxx: Float) {
        if (pbN >= 48) return
        pbx[pbN] = x; pby[pbN] = y; pbvx[pbN] = vxx
        pbN++
    }

    private fun spawnPower(x: Float, y: Float) {
        if (puN >= 8) return
        var t = Random.nextInt(3)
        if (t == 0 && weapon >= 3) t = 1
        if (t == 2 && lives >= 5) t = 1
        pux[puN] = x; puy[puN] = y; put[puN] = t
        puN++
    }

    private fun killEnemy(i: Int) {
        val c = i % ecols
        val r = i / ecols
        val ex = baseX + c * spX + offX
        val ey = baseY + r * spY + offY
        alive--
        add(20 + 10 * (rowsN - r))
        fx.burst(ex, ey, ENEMY_COLORS[r], 22, 400f)
        sfx.play(S_BOOM, 0.45f, 1.1f)
        shake(0.05f)
        if (Random.nextFloat() < 0.10f) spawnPower(ex, ey)
    }

    private fun hitPlayer() {
        lives--
        weapon = max(1, weapon - 1)
        refreshInfo()
        invuln = 2.2f
        shake(0.3f)
        fx.burst(sx, sy, C_PINK, 30, 450f)
        sfx.play(S_BOOM, 0.8f)
        if (lives <= 0) over = true
    }

    override fun update(dt: Float) {
        stars.update(dt)
        if (over) return
        if (invuln > 0f) invuln -= dt
        if (shield > 0f) shield -= dt

        // управление
        val tvx = (if (input.held(K_RIGHT)) 820f else 0f) - (if (input.held(K_LEFT)) 820f else 0f)
        val tvy = (if (input.held(K_DOWN)) 820f else 0f) - (if (input.held(K_UP)) 820f else 0f)
        val k = min(1f, dt * 12f)
        svx += (tvx - svx) * k
        svy += (tvy - svy) * k
        sx += svx * dt
        sy += svy * dt
        if (sx < 90f) { sx = 90f; svx = 0f }
        if (sx > 1830f) { sx = 1830f; svx = 0f }
        if (sy < 640f) { sy = 640f; svy = 0f }
        if (sy > 990f) { sy = 990f; svy = 0f }

        fireT -= dt
        if (fireT <= 0f) {
            fire()
            fireT = 0.17f
        }

        // пули игрока
        var i = 0
        while (i < pbN) {
            pby[i] -= 1250f * dt
            pbx[i] += pbvx[i] * dt
            if (pby[i] < -40f || pbx[i] < -40f || pbx[i] > VW + 40f) {
                pbN--
                pbx[i] = pbx[pbN]; pby[i] = pby[pbN]; pbvx[i] = pbvx[pbN]
            } else i++
        }

        // построение
        if (offY < 0f) {
            offY = min(0f, offY + 320f * dt)
        } else {
            var minC = ecols
            var maxC = -1
            for (idx in eHp.indices) {
                if (eHp[idx] > 0) {
                    val c = idx % ecols
                    if (c < minC) minC = c
                    if (c > maxC) maxC = c
                }
            }
            if (maxC >= 0) {
                val frac = 1f - alive.toFloat() / total
                val sp = (80f + wave * 14f) * (1f + 1.3f * frac)
                offX += dirF * sp * dt
                val leftE = baseX + minC * spX + offX - 38f
                val rightE = baseX + maxC * spX + offX + 38f
                if (dirF > 0f && rightE > 1860f) { dirF = -1f; offY += 34f }
                else if (dirF < 0f && leftE < 60f) { dirF = 1f; offY += 34f }
            }
            // выстрелы врагов
            shootT -= dt
            if (shootT <= 0f && alive > 0) {
                shootT = max(0.4f, 1.4f - wave * 0.07f) * (0.6f + 0.8f * Random.nextFloat())
                for (t in 0 until 10) {
                    val c = Random.nextInt(ecols)
                    var r = rowsN - 1
                    while (r >= 0 && eHp[r * ecols + c] <= 0) r--
                    if (r >= 0 && ebN < 48) {
                        ebx[ebN] = baseX + c * spX + offX
                        eby[ebN] = baseY + r * spY + offY + 24f
                        ebN++
                        break
                    }
                }
            }
        }

        // попадания по врагам
        i = 0
        while (i < pbN) {
            var hit = false
            for (idx in eHp.indices) {
                if (eHp[idx] <= 0) continue
                val c = idx % ecols
                val r = idx / ecols
                val ex = baseX + c * spX + offX
                val ey = baseY + r * spY + offY
                if (abs(pbx[i] - ex) < 40f && abs(pby[i] - ey) < 36f) {
                    eHp[idx]--
                    eFlash[idx] = 0.1f
                    if (eHp[idx] <= 0) killEnemy(idx) else sfx.play(S_HIT, 0.3f, 1.5f)
                    hit = true
                    break
                }
            }
            if (hit) {
                pbN--
                pbx[i] = pbx[pbN]; pby[i] = pby[pbN]; pbvx[i] = pbvx[pbN]
            } else i++
        }
        for (idx in eFlash.indices) if (eFlash[idx] > 0f) eFlash[idx] -= dt

        // пули врагов
        i = 0
        while (i < ebN) {
            eby[i] += (430f + wave * 18f) * dt
            var remove = eby[i] > VH + 30f
            if (!remove && abs(ebx[i] - sx) < 32f && abs(eby[i] - sy) < 40f) {
                if (shield > 0f) {
                    fx.burst(ebx[i], eby[i], C_CYAN, 8, 250f, 0.7f)
                    remove = true
                } else if (invuln <= 0f) {
                    hitPlayer()
                    remove = true
                }
            }
            if (remove) {
                ebN--
                ebx[i] = ebx[ebN]; eby[i] = eby[ebN]
            } else i++
        }

        // бонусы
        i = 0
        while (i < puN) {
            puy[i] += 210f * dt
            var remove = puy[i] > VH + 40f
            if (!remove && abs(pux[i] - sx) < 54f && abs(puy[i] - sy) < 58f) {
                when (put[i]) {
                    0 -> { weapon = min(3, weapon + 1); refreshInfo() }
                    1 -> shield = 7f
                    else -> lives = min(5, lives + 1)
                }
                sfx.play(S_POWER, 0.8f)
                add(50)
                fx.burst(pux[i], puy[i], C_ACCENT, 18, 320f)
                remove = true
            }
            if (remove) {
                puN--
                pux[i] = pux[puN]; puy[i] = puy[puN]; put[i] = put[puN]
            } else i++
        }

        // вторжение
        if (offY >= 0f) {
            for (idx in eHp.indices) {
                if (eHp[idx] > 0) {
                    val r = idx / ecols
                    if (baseY + r * spY + offY + 26f >= sy - 44f) {
                        over = true
                        shake(0.4f)
                        return
                    }
                }
            }
        }

        // новая волна
        if (alive <= 0) {
            wave++
            add(100 * (wave - 1))
            sfx.play(S_SCORE)
            refreshInfo()
            spawnWave()
        }
    }

    override fun draw(c: Canvas) {
        fillP.shader = bg
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null
        stars.draw(c)

        // враги
        for (idx in eHp.indices) {
            if (eHp[idx] <= 0) continue
            val col = idx % ecols
            val r = idx / ecols
            val ex = baseX + col * spX + offX
            val ey = baseY + r * spY + offY + sin(app.time * 3f + col * 0.7f) * 5f
            val base = if (eFlash[idx] > 0f) 0xFFFFFFFF.toInt() else ENEMY_COLORS[r]
            c.rbox(ex - 50f, ey - 8f, 22f, 26f, 8f, alphaOf(base, 0.8f))
            c.rbox(ex + 28f, ey - 8f, 22f, 26f, 8f, alphaOf(base, 0.8f))
            c.rbox(ex - 35f, ey - 22f, 70f, 44f, 16f, base)
            c.rbox(ex - 27f, ey - 18f, 54f, 10f, 5f, alphaOf(0xFFFFFFFF.toInt(), 0.3f))
            c.disc(ex - 13f, ey + 2f, 7f, 0xFFFFFFFF.toInt())
            c.disc(ex + 13f, ey + 2f, 7f, 0xFFFFFFFF.toInt())
            c.disc(ex - 13f, ey + 4f, 3.5f, 0xFF05080D.toInt())
            c.disc(ex + 13f, ey + 4f, 3.5f, 0xFF05080D.toInt())
            if (eHp[idx] > 1) c.rline(ex - 35f, ey - 22f, 70f, 44f, 16f, alphaOf(0xFFFFFFFF.toInt(), 0.8f), 3f)
        }

        // бонусы
        for (i in 0 until puN) {
            val col = when (put[i]) { 0 -> C_AMBER; 1 -> C_CYAN; else -> C_ACCENT }
            val s = when (put[i]) { 0 -> "W"; 1 -> "S"; else -> "+" }
            c.disc(pux[i], puy[i], 36f, alphaOf(col, 0.22f))
            c.disc(pux[i], puy[i], 24f, col)
            c.label(s, pux[i], puy[i] + 10f, 30f, 0xFF05080D.toInt())
        }

        // пули
        for (i in 0 until pbN) {
            c.rbox(pbx[i] - 12f, pby[i] - 22f, 24f, 50f, 12f, alphaOf(C_CYAN, 0.2f))
            c.rbox(pbx[i] - 4f, pby[i] - 16f, 8f, 32f, 4f, C_CYAN)
        }
        for (i in 0 until ebN) {
            c.disc(ebx[i], eby[i], 17f, alphaOf(C_RED, 0.25f))
            c.disc(ebx[i], eby[i], 9f, C_RED)
            c.disc(ebx[i], eby[i], 4f, 0xFFFFFFFF.toInt())
        }

        // корабль
        if (!over && !(invuln > 0f && ((invuln * 12f).toInt() and 1) == 0)) {
            val fl = 20f + Random.nextFloat() * 18f
            pathA.rewind()
            pathA.moveTo(sx - 12f, sy + 26f)
            pathA.lineTo(sx + 12f, sy + 26f)
            pathA.lineTo(sx, sy + 26f + fl)
            pathA.close()
            c.pfill(pathA, C_AMBER)
            pathA.rewind()
            pathA.moveTo(sx, sy - 46f)
            pathA.lineTo(sx + 42f, sy + 36f)
            pathA.lineTo(sx + 14f, sy + 22f)
            pathA.lineTo(sx, sy + 30f)
            pathA.lineTo(sx - 14f, sy + 22f)
            pathA.lineTo(sx - 42f, sy + 36f)
            pathA.close()
            c.pfill(pathA, C_PINK)
            c.disc(sx, sy - 6f, 11f, C_CYAN)
            c.disc(sx - 3f, sy - 9f, 4f, alphaOf(0xFFFFFFFF.toInt(), 0.8f))
            if (shield > 0f) {
                val a = if (shield < 2f) 0.4f + 0.4f * sin(app.time * 18f) else 0.9f
                c.ring(sx, sy, 66f, alphaOf(C_CYAN, a), 5f)
                c.disc(sx, sy, 66f, alphaOf(C_CYAN, 0.1f))
            }
        }
        hud(c, info)
    }
}

// ================================================================ ПРИЛОЖЕНИЕ: меню, состояния, модальные окна

class App(ctx: Context, private val exitApp: () -> Unit) {
    val input = Input()
    val sfx = Sfx(ctx)
    val fx = Particles()
    val records = Records(ctx)
    var shake = 0f
    var time = 0f
    @Volatile var wantPause = false

    private val games: Array<Game> = arrayOf(ArkanoidGame(this), SnakeGame(this), TetrisGame(this), ShooterGame(this))
    private var cur: Game? = null
    private var state = ST_MENU
    private var row = 0
    private var col = 0
    private var modalIdx = 0
    private var newRecord = false
    private val cardAnim = FloatArray(4)
    private val btnAnim = FloatArray(2)
    private val stars = Starfield(2, 50, 10f, 28f)

    private val itemsPause = arrayOf("Продолжить", "Начать заново", "В главное меню")
    private val itemsOver = arrayOf("Играть ещё раз", "В главное меню")
    private val itemsExit = arrayOf("Остаться", "Закрыть приложение")

    private val bgShader = LinearGradient(0f, 0f, 0f, VH, 0xFF0E1830.toInt(), 0xFF05070D.toInt(), Shader.TileMode.CLAMP)
    private val glowGreen = RadialGradient(0f, 0f, 700f, alphaOf(C_ACCENT, 0.2f), alphaOf(C_ACCENT, 0f), Shader.TileMode.CLAMP)
    private val glowBlue = RadialGradient(0f, 0f, 760f, alphaOf(C_CYAN, 0.16f), alphaOf(C_CYAN, 0f), Shader.TileMode.CLAMP)

    fun requestPause() { wantPause = true }

    fun release() { sfx.release() }

    private fun modalItems(): Array<String> = when (state) {
        ST_PAUSE -> itemsPause
        ST_OVER -> itemsOver
        else -> itemsExit
    }

    private fun modalBtnY(i: Int, n: Int): Float {
        val boxH = 290f + n * 120f
        return (VH - boxH) / 2f + 270f + i * 120f
    }

    // ---------------------------------------------------------------- логика
    fun update(dt: Float) {
        time += dt
        if (wantPause) {
            wantPause = false
            if (state == ST_PLAY) openPause()
        }
        while (true) {
            val ev = input.poll()
            if (ev == 0) break
            onKey(ev and 15, ev >= 16)
        }
        while (true) {
            val t = input.taps.poll() ?: break
            onTap(t[0], t[1])
        }
        stars.update(dt)
        val k = min(1f, dt * 14f)
        for (i in 0 until 4) {
            val tgt = if (state == ST_MENU && row == 0 && col == i) 1f else 0f
            cardAnim[i] += (tgt - cardAnim[i]) * k
        }
        for (i in 0 until 2) {
            val tgt = if (state == ST_MENU && row == 1 && col == i) 1f else 0f
            btnAnim[i] += (tgt - btnAnim[i]) * k
        }
        if (shake > 0f) shake = max(0f, shake - dt)
        val g = cur
        if (state == ST_PLAY && g != null) {
            g.update(dt)
            fx.update(dt)
            if (g.over) finishGame(g)
        } else if (state == ST_OVER) {
            fx.update(dt)
        }
    }

    private fun onKey(k: Int, rep: Boolean) {
        when (state) {
            ST_MENU -> menuKey(k, rep)
            ST_PLAY -> {
                if (!rep) {
                    if (k == K_BACK || k == K_PAUSE) openPause() else cur?.onPress(k)
                }
            }
            else -> modalKey(k, rep)
        }
    }

    private fun menuKey(k: Int, rep: Boolean) {
        val n = if (row == 0) 4 else 2
        when (k) {
            K_LEFT -> { col = (col + n - 1) % n; sfx.play(S_NAV, 0.6f) }
            K_RIGHT -> { col = (col + 1) % n; sfx.play(S_NAV, 0.6f) }
            K_DOWN -> if (row == 0) { row = 1; col = if (col < 2) 0 else 1; sfx.play(S_NAV, 0.6f) }
            K_UP -> if (row == 1) { row = 0; col = if (col == 0) 1 else 2; sfx.play(S_NAV, 0.6f) }
            K_OK -> if (!rep) activateMenu()
            K_BACK -> if (!rep) openExit()
        }
    }

    private fun modalKey(k: Int, rep: Boolean) {
        val n = modalItems().size
        when (k) {
            K_UP -> { modalIdx = (modalIdx + n - 1) % n; sfx.play(S_NAV, 0.6f) }
            K_DOWN -> { modalIdx = (modalIdx + 1) % n; sfx.play(S_NAV, 0.6f) }
            K_OK -> if (!rep) modalAct(modalIdx)
            K_BACK, K_PAUSE -> if (!rep) {
                when (state) {
                    ST_PAUSE -> resume()
                    ST_EXIT -> { state = ST_MENU }
                    else -> toMenu()
                }
            }
        }
    }

    private fun onTap(x: Float, y: Float) {
        when (state) {
            ST_MENU -> {
                for (i in 0 until 4) {
                    val cl = 100f + i * (CARD_W + 40f)
                    if (x in cl..(cl + CARD_W) && y in CARD_Y..(CARD_Y + CARD_H)) {
                        row = 0; col = i
                        activateMenu()
                        return
                    }
                }
                for (i in 0 until 2) {
                    val bl = BTN_X0 + i * (BTN_W + 40f)
                    if (x in bl..(bl + BTN_W) && y in BTN_Y..(BTN_Y + BTN_H)) {
                        row = 1; col = i
                        activateMenu()
                        return
                    }
                }
            }
            ST_PLAY -> {}
            else -> {
                val n = modalItems().size
                for (i in 0 until n) {
                    val by = modalBtnY(i, n)
                    if (x in 660f..1260f && y in by..(by + 100f)) {
                        modalIdx = i
                        modalAct(i)
                        return
                    }
                }
            }
        }
    }

    private fun activateMenu() {
        if (row == 0) {
            sfx.play(S_SELECT)
            startGame(games[col])
        } else if (col == 0) {
            sfx.enabled = !sfx.enabled
            sfx.play(S_SELECT)
        } else {
            openExit()
        }
    }

    private fun openExit() {
        state = ST_EXIT
        modalIdx = 0
        sfx.play(S_NAV, 0.6f)
    }

    private fun openPause() {
        if (state != ST_PLAY) return
        state = ST_PAUSE
        modalIdx = 0
        sfx.play(S_NAV, 0.6f)
    }

    private fun resume() {
        state = ST_PLAY
        sfx.play(S_SELECT, 0.6f)
    }

    private fun startGame(g: Game) {
        cur = g
        g.score = 0
        g.over = false
        g.reset()
        fx.clear()
        shake = 0f
        state = ST_PLAY
    }

    private fun toMenu() {
        state = ST_MENU
        cur = null
        fx.clear()
        shake = 0f
        sfx.play(S_NAV, 0.6f)
    }

    private fun finishGame(g: Game) {
        newRecord = records.submit(g.id, g.score)
        state = ST_OVER
        modalIdx = 0
        shake = max(shake, 0.4f)
        sfx.play(S_OVER)
    }

    private fun modalAct(i: Int) {
        sfx.play(S_SELECT, 0.7f)
        when (state) {
            ST_PAUSE -> when (i) {
                0 -> resume()
                1 -> startGame(cur!!)
                else -> toMenu()
            }
            ST_OVER -> if (i == 0) startGame(cur!!) else toMenu()
            ST_EXIT -> if (i == 0) { state = ST_MENU } else exitApp()
        }
    }

    // ---------------------------------------------------------------- рисование
    fun draw(c: Canvas) {
        val w = if (c.width > 0) c.width.toFloat() else RENDER_W.toFloat()
        val h = if (c.height > 0) c.height.toFloat() else RENDER_H.toFloat()
        c.drawColor(C_BG)
        c.scale(w / VW, h / VH)
        val g = cur
        if (state == ST_MENU || g == null) {
            drawMenu(c)
        } else {
            c.save()
            if (shake > 0f) {
                val a = min(shake, 0.3f) * 40f
                c.translate((Random.nextFloat() - 0.5f) * a, (Random.nextFloat() - 0.5f) * a)
            }
            g.draw(c)
            fx.draw(c)
            c.restore()
            if (state != ST_PLAY) drawModal(c, g)
        }
        if (state == ST_MENU) {
            // модальное окно выхода рисуем поверх меню
        }
        if (state == ST_EXIT && (g == null)) drawModal(c, null)
    }

    private fun drawMenu(c: Canvas) {
        fillP.shader = bgShader
        c.drawRect(0f, 0f, VW, VH, fillP)

        c.save()
        c.translate(420f + sin(time * 0.25f) * 120f, 300f + cos(time * 0.2f) * 60f)
        fillP.shader = glowGreen
        c.drawCircle(0f, 0f, 700f, fillP)
        c.restore()
        c.save()
        c.translate(1500f + cos(time * 0.22f) * 120f, 820f + sin(time * 0.18f) * 70f)
        fillP.shader = glowBlue
        c.drawCircle(0f, 0f, 760f, fillP)
        c.restore()
        fillP.shader = null
        stars.draw(c)

        // заголовок
        textP.textSize = 92f
        val w1 = textP.measureText("TV ")
        c.label("TV ", 100f, 150f, 92f, C_TEXT, Paint.Align.LEFT)
        c.label("ARCADE", 100f + w1, 150f, 92f, C_ACCENT, Paint.Align.LEFT)
        c.label("Выберите игру", 1820f, 146f, 38f, C_MUTED, Paint.Align.RIGHT)

        for (i in 0 until 4) drawCard(c, i)

        // кнопки
        for (i in 0 until 2) {
            val a = btnAnim[i]
            val bx = BTN_X0 + i * (BTN_W + 40f)
            val isExit = i == 1
            val hi = if (isExit) C_RED else C_ACCENT
            c.save()
            c.translate(bx + BTN_W / 2f, BTN_Y + BTN_H / 2f)
            val s = 1f + 0.05f * a
            c.scale(s, s)
            c.rbox(-BTN_W / 2f, -BTN_H / 2f, BTN_W, BTN_H, 28f, lerpColor(C_PANEL, C_PANEL_HI, a))
            c.rline(-BTN_W / 2f, -BTN_H / 2f, BTN_W, BTN_H, 28f, alphaOf(hi, 0.2f + 0.8f * a), 3f + 2f * a)
            val text = if (i == 0) (if (sfx.enabled) "Звук: ВКЛ" else "Звук: ВЫКЛ") else "Выход"
            c.label(text, 0f, 14f, 42f, C_TEXT)
            c.restore()
        }

        // подсказки
        c.keyHint(520f, 1030f, "Стрелки", "выбор")
        c.keyHint(960f, 1030f, "OK", "запуск")
        c.keyHint(1380f, 1030f, "Назад", "выход")

        if (state == ST_EXIT) drawModal(c, null)
    }

    private fun drawCard(c: Canvas, i: Int) {
        val g = games[i]
        val a = cardAnim[i]
        val accent = g.accent
        val cxp = 100f + i * (CARD_W + 40f) + CARD_W / 2f
        val cyp = CARD_Y + CARD_H / 2f - 16f * a
        val hw = CARD_W / 2f
        val hh = CARD_H / 2f
        c.save()
        c.translate(cxp, cyp)
        val s = 1f + 0.07f * a
        c.scale(s, s)
        if (a > 0.02f) c.rbox(-hw + 8f, -hh + 24f, CARD_W - 16f, CARD_H, 40f, alphaOf(0xFF000000.toInt(), 0.5f * a))
        c.rbox(-hw, -hh, CARD_W, CARD_H, 36f, lerpColor(C_PANEL, C_PANEL_HI, a))
        if (a > 0.02f) c.rline(-hw - 7f, -hh - 7f, CARD_W + 14f, CARD_H + 14f, 43f, alphaOf(accent, 0.2f * a), 14f)
        c.rline(-hw, -hh, CARD_W, CARD_H, 36f, alphaOf(accent, 0.2f + 0.8f * a), 3f + 3f * a)
        c.icon(i, 0f, -120f, accent)
        c.label(g.title, 0f, 85f, 58f, C_TEXT)
        c.label(g.tag1, 0f, 140f, 29f, C_MUTED)
        c.label(g.tag2, 0f, 180f, 29f, C_MUTED)
        c.rbox(-hw + 36f, hh - 112f, CARD_W - 72f, 70f, 35f, alphaOf(accent, 0.14f))
        c.rline(-hw + 36f, hh - 112f, CARD_W - 72f, 70f, 35f, alphaOf(accent, 0.45f), 2f)
        c.label("Рекорд: " + records.get(g.id), 0f, hh - 63f, 36f, accent)
        c.restore()
    }

    private fun drawModal(c: Canvas, g: Game?) {
        c.box(0f, 0f, VW, VH, C_DIM)
        val items = modalItems()
        val n = items.size
        val boxW = 760f
        val boxH = 290f + n * 120f
        val bx = (VW - boxW) / 2f
        val by = (VH - boxH) / 2f
        c.rbox(bx, by, boxW, boxH, 40f, C_PANEL)
        c.rline(bx, by, boxW, boxH, 40f, 0xFF2A3A57.toInt(), 3f)

        val title: String
        val titleColor: Int
        val sub: String
        when (state) {
            ST_PAUSE -> { title = "ПАУЗА"; titleColor = C_AMBER; sub = g?.title ?: "" }
            ST_OVER -> { title = "ИГРА ОКОНЧЕНА"; titleColor = C_RED; sub = "Результат: " + (g?.score ?: 0) }
            else -> { title = "ВЫХОД"; titleColor = C_TEXT; sub = "Закрыть игровой центр?" }
        }
        c.label(title, VW / 2f, by + 105f, 76f, titleColor)
        c.label(sub, VW / 2f, by + 168f, 42f, C_MUTED)
        if (state == ST_OVER && newRecord) {
            val p = 1f + 0.05f * sin(time * 8f)
            c.save()
            c.translate(VW / 2f, by + 220f)
            c.scale(p, p)
            c.rbox(-190f, -25f, 380f, 50f, 25f, C_AMBER)
            c.label("НОВЫЙ РЕКОРД!", 0f, 11f, 32f, 0xFF1A1200.toInt())
            c.restore()
        }
        for (i in 0 until n) {
            val y = modalBtnY(i, n)
            val focused = i == modalIdx
            val hi = if (state == ST_EXIT && i == 1) C_RED else C_ACCENT
            c.rbox(660f, y, 600f, 100f, 30f, if (focused) C_PANEL_HI else 0xFF16203A.toInt())
            c.rline(660f, y, 600f, 100f, 30f, if (focused) hi else 0x22FFFFFF, if (focused) 5f else 2f)
            c.label(items[i], VW / 2f, y + 65f, 44f, if (focused) C_TEXT else C_MUTED)
        }
    }
}

// ================================================================ вид с игровым потоком

class GameView(ctx: Context, private val app: App) : SurfaceView(ctx), SurfaceHolder.Callback, Runnable {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var useHw = Build.VERSION.SDK_INT >= 26
    private var hwFails = 0

    init {
        holder.addCallback(this)
        holder.setFixedSize(RENDER_W, RENDER_H)
    }

    // всегда 16:9, по центру экрана
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val pw = MeasureSpec.getSize(widthMeasureSpec)
        val ph = MeasureSpec.getSize(heightMeasureSpec)
        var tw = pw
        var th = pw * 9 / 16
        if (th > ph) {
            th = ph
            tw = ph * 16 / 9
        }
        setMeasuredDimension(tw, th)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && width > 0 && height > 0) {
            app.input.taps.add(floatArrayOf(e.x / width * VW, e.y / height * VH))
        }
        return true
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        running = true
        val t = Thread(this, "game-loop")
        thread = t
        t.start()
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(h: SurfaceHolder) {
        running = false
        try { thread?.join(800) } catch (e: InterruptedException) {}
        thread = null
    }

    @SuppressLint("NewApi")
    override fun run() {
        var last = System.nanoTime()
        while (running) {
            val now = System.nanoTime()
            var dt = (now - last) / 1_000_000_000f
            last = now
            if (dt > 0.05f) dt = 0.05f
            app.update(dt)

            var c: Canvas? = null
            try {
                c = if (useHw) holder.lockHardwareCanvas() else holder.lockCanvas()
            } catch (e: Exception) {
                if (useHw && ++hwFails > 5) useHw = false
            }
            if (c != null) {
                try {
                    app.draw(c)
                } finally {
                    try { holder.unlockCanvasAndPost(c) } catch (e: Exception) {}
                }
            } else {
                try { Thread.sleep(10) } catch (e: InterruptedException) {}
            }
        }
    }
}

// ================================================================ Activity

private fun mapKey(code: Int): Int = when (code) {
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> K_UP
    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> K_DOWN
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> K_LEFT
    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> K_RIGHT
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> K_OK
    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> K_BACK
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_P -> K_PAUSE
    else -> 0
}

class MainActivity : Activity() {

    private lateinit var app: App

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        app = App(this) { runOnUiThread { finishAndRemoveTask() } }
        val view = GameView(this, app)
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(
            view,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        setContentView(root)
        hideSystemUi()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val k = mapKey(event.keyCode)
        if (k != 0) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> app.input.down(k, event.repeatCount > 0)
                KeyEvent.ACTION_UP -> app.input.up(k)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi() else app.input.clear()
    }

    override fun onPause() {
        app.requestPause()
        app.input.clear()
        super.onPause()
    }

    override fun onDestroy() {
        app.release()
        super.onDestroy()
    }
}

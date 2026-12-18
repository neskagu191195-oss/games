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
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Общий каркас для новых шутеров (Глубина, Неон-арена).
 * Использует Input / Records / Particles / Sfx / Starfield из MainActivity.kt.
 * Игра сама рисует поле в координатах 1920x1080, меню/пауза/конец игры — общие.
 */

internal const val GW = 1920f
internal const val GH = 1080f
internal const val PIF = 3.1415927f
internal const val TAU = 6.2831855f

internal object Key {
    const val UP = 1
    const val DOWN = 2
    const val LEFT = 3
    const val RIGHT = 4
    const val OK = 5
    const val BACK = 6
    const val PAUSE = 7
}

// индексы звуков из Sfx (MainActivity.kt)
internal object Snd {
    const val NAV = 0
    const val SELECT = 1
    const val SHOOT = 2
    const val BOOM = 3
    const val OVER = 4
    const val POWER = 5
    const val HIT = 6
    const val SCORE = 7
    const val BOMB = 8
    const val LASER = 9
    const val MISSILE = 10
    const val ALERT = 11
}

internal object Pal {
    val BG = 0xFF070B14.toInt()
    val PANEL = 0xFF111A2B.toInt()
    val PANEL_HI = 0xFF1B2A48.toInt()
    val TEXT = 0xFFFFFFFF.toInt()
    val MUTED = 0xFF8FA0BC.toInt()
    val ACCENT = 0xFF00E676.toInt()
    val CYAN = 0xFF00E5FF.toInt()
    val RED = 0xFFFF5252.toInt()
    val AMBER = 0xFFFFB300.toInt()
    val PINK = 0xFFFF4081.toInt()
    val PURPLE = 0xFFB388FF.toInt()
    val YELLOW = 0xFFFFEA00.toInt()
    val PILL = 0xCC101828.toInt()
    val DIM = 0xCC03050A.toInt()
    val DARK = 0xFF05080D.toInt()
}

internal val DIFF_NAMES = arrayOf("Лёгкая", "Средняя", "Сложная")
internal val DIFF_COLORS = intArrayOf(Pal.ACCENT, Pal.AMBER, Pal.RED)

// ---------------------------------------------------------------- рисование
internal val gFill = Paint(Paint.ANTI_ALIAS_FLAG)
internal val gStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeJoin = Paint.Join.ROUND
    strokeCap = Paint.Cap.ROUND
}
internal val gTextP = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
internal val gPath = Path()
internal val gRect = RectF()

internal fun rnd(a: Float, b: Float): Float = a + Random.nextFloat() * (b - a)

internal fun gAlpha(color: Int, a: Float): Int {
    val na = ((color ushr 24) * a).toInt().coerceIn(0, 255)
    return (na shl 24) or (color and 0x00FFFFFF)
}

internal fun gMix(a: Int, b: Int, t: Float): Int {
    val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
    val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
    val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    return Color.argb(255, r, g, bl)
}

internal fun near(ax: Float, ay: Float, bx: Float, by: Float, r: Float): Boolean {
    val dx = ax - bx
    val dy = ay - by
    return dx * dx + dy * dy < r * r
}

internal fun Canvas.gBox(x: Float, y: Float, w: Float, h: Float, color: Int) {
    gFill.shader = null
    gFill.color = color
    drawRect(x, y, x + w, y + h, gFill)
}

internal fun Canvas.gRBox(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
    gFill.shader = null
    gFill.color = color
    drawRoundRect(x, y, x + w, y + h, r, r, gFill)
}

internal fun Canvas.gRLine(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int, sw: Float) {
    gStroke.shader = null
    gStroke.color = color
    gStroke.strokeWidth = sw
    drawRoundRect(x, y, x + w, y + h, r, r, gStroke)
}

internal fun Canvas.gDisc(x: Float, y: Float, r: Float, color: Int) {
    gFill.shader = null
    gFill.color = color
    drawCircle(x, y, r, gFill)
}

internal fun Canvas.gRing(x: Float, y: Float, r: Float, color: Int, sw: Float) {
    gStroke.shader = null
    gStroke.color = color
    gStroke.strokeWidth = sw
    drawCircle(x, y, r, gStroke)
}

internal fun Canvas.gOval(cx: Float, cy: Float, rx: Float, ry: Float, color: Int) {
    gFill.shader = null
    gFill.color = color
    gRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
    drawOval(gRect, gFill)
}

internal fun Canvas.gLn(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, sw: Float) {
    gStroke.shader = null
    gStroke.color = color
    gStroke.strokeWidth = sw
    drawLine(x1, y1, x2, y2, gStroke)
}

internal fun Canvas.gTri(
    x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, color: Int
) {
    gPath.rewind()
    gPath.moveTo(x1, y1)
    gPath.lineTo(x2, y2)
    gPath.lineTo(x3, y3)
    gPath.close()
    gFill.shader = null
    gFill.color = color
    drawPath(gPath, gFill)
}

// мягкое свечение: три слоя
internal fun Canvas.gGlow(x: Float, y: Float, r: Float, color: Int, a: Float) {
    gDisc(x, y, r * 2.0f, gAlpha(color, a * 0.18f))
    gDisc(x, y, r * 1.45f, gAlpha(color, a * 0.35f))
    gDisc(x, y, r, gAlpha(color, a))
}

// неоновый контур для текущего gPath
internal fun Canvas.gNeon(color: Int, fillA: Float, w: Float) {
    gFill.shader = null
    gFill.color = gAlpha(color, fillA)
    drawPath(gPath, gFill)
    gStroke.shader = null
    gStroke.color = gAlpha(color, 0.28f)
    gStroke.strokeWidth = w * 2.6f
    drawPath(gPath, gStroke)
    gStroke.color = color
    gStroke.strokeWidth = w
    drawPath(gPath, gStroke)
}

// правильный многоугольник с центром в (0,0)
internal fun Canvas.gPoly(n: Int, r: Float, rot: Float, color: Int, fillA: Float, w: Float) {
    gPath.rewind()
    for (i in 0 until n) {
        val a = rot + i * TAU / n
        val px = cos(a) * r
        val py = sin(a) * r
        if (i == 0) gPath.moveTo(px, py) else gPath.lineTo(px, py)
    }
    gPath.close()
    gNeon(color, fillA, w)
}

internal fun Canvas.gLabel(
    s: String, x: Float, y: Float, size: Float, color: Int,
    align: Paint.Align = Paint.Align.CENTER
) {
    gTextP.textSize = size
    gTextP.color = color
    gTextP.textAlign = align
    drawText(s, x, y, gTextP)
}

internal fun Canvas.gHeart(cx: Float, cy: Float, r: Float, color: Int) {
    gDisc(cx - r * 0.5f, cy - r * 0.15f, r * 0.55f, color)
    gDisc(cx + r * 0.5f, cy - r * 0.15f, r * 0.55f, color)
    gTri(cx - r * 1.02f, cy + r * 0.05f, cx + r * 1.02f, cy + r * 0.05f, cx, cy + r * 1.05f, color)
}

internal fun Canvas.gPill(x: Float, y: Float, w: Float, lab: String, value: String) {
    gRBox(x, y, w, 96f, 24f, Pal.PILL)
    gRLine(x, y, w, 96f, 24f, 0x22FFFFFF, 2f)
    gLabel(lab, x + 24f, y + 34f, 22f, Pal.MUTED, Paint.Align.LEFT)
    gLabel(value, x + 24f, y + 80f, 50f, Pal.TEXT, Paint.Align.LEFT)
}

// ---------------------------------------------------------------- база игры

class Legend(val color: Int, val sym: String, val name: String, val desc: String)

private class Pop(val x: Float, var y: Float, val text: String, val color: Int) { var t = 0f }
private class Rng(val x: Float, val y: Float, val maxR: Float, val color: Int, val speed: Float) { var t = 0f }
private class TBar(val label: String, val t: Float, val mx: Float, val color: Int)

abstract class MiniGame {
    lateinit var sh: Shell
    var diff = 1
    var score = 0
    var level = 1
    var lives = 3
    var bombs = 0
    var over = false
    var progress = 0f
    var combo = 0
    var x2T = 0f
    protected var comboT = 0f

    private var nextLife = 3000
    private var bnT = 0f
    private var bnMax = 1f
    private var bnTitle = ""
    private var bnSub = ""
    private var bnCol = Pal.TEXT
    private val pops = ArrayList<Pop>()
    private val rings = ArrayList<Rng>()
    private val bars = ArrayList<TBar>()

    abstract val id: String
    abstract val legend: Array<Legend>
    abstract fun reset()
    abstract fun update(dt: Float)
    abstract fun draw(c: Canvas)
    open fun onPress(k: Int) {}

    protected fun resetCommon() {
        combo = 0
        comboT = 0f
        x2T = 0f
        progress = 0f
        bnT = 0f
        nextLife = LIFE_STEP[diff.coerceIn(0, 2)]
        pops.clear()
        rings.clear()
        bars.clear()
    }

    protected fun mult(): Int = 1 + min(combo / 4, 4)

    protected fun addScore(base: Int): Int {
        val g = base * mult() * (if (x2T > 0f) 2 else 1)
        score += g
        while (score >= nextLife) {
            nextLife += LIFE_STEP[diff.coerceIn(0, 2)]
            if (lives < 7) {
                lives++
                popup(GW / 2f, 230f, "+1 ЖИЗНЬ", Pal.ACCENT)
                sh.sfx.play(Snd.POWER)
            }
        }
        return g
    }

    protected fun registerKill(x: Float, y: Float, base: Int, color: Int): Int {
        combo++
        comboT = 2.5f
        val g = addScore(base)
        popup(x, y - 20f, "+$g", color)
        return g
    }

    protected fun banner(title: String, sub: String, color: Int = Pal.TEXT, dur: Float = 2.4f) {
        bnTitle = title
        bnSub = sub
        bnCol = color
        bnT = dur
        bnMax = dur
    }

    protected fun popup(x: Float, y: Float, text: String, color: Int) {
        if (pops.size < 24) pops.add(Pop(x, y, text, color))
    }

    protected fun addRing(x: Float, y: Float, maxR: Float, color: Int, speed: Float = 2.2f) {
        if (rings.size < 16) rings.add(Rng(x, y, maxR, color, speed))
    }

    protected fun timerBar(label: String, t: Float, mx: Float, color: Int) {
        if (t > 0f) bars.add(TBar(label, t, mx, color))
    }

    protected fun tickCommon(dt: Float) {
        if (bnT > 0f) bnT -= dt
        if (comboT > 0f) {
            comboT -= dt
            if (comboT <= 0f) combo = 0
        }
        if (x2T > 0f) x2T -= dt
        var i = pops.size - 1
        while (i >= 0) {
            val p = pops[i]
            p.t += dt
            p.y -= 70f * dt
            if (p.t > 0.9f) pops.removeAt(i)
            i--
        }
        i = rings.size - 1
        while (i >= 0) {
            val r = rings[i]
            r.t += dt * r.speed
            if (r.t >= 1f) rings.removeAt(i)
            i--
        }
    }

    // кольца, всплывающий текст и интерфейс — вызывать последним в draw()
    protected fun drawCommon(c: Canvas) {
        for (r in rings) {
            val k = r.t
            c.gRing(r.x, r.y, r.maxR * k, gAlpha(r.color, 0.9f * (1f - k)), 10f * (1f - k) + 2f)
        }
        for (p in pops) {
            c.gLabel(p.text, p.x, p.y, 34f, gAlpha(p.color, 1f - p.t / 0.9f))
        }

        // верхняя панель
        c.gPill(30f, 24f, 320f, "СЧЁТ", score.toString())
        c.gPill(370f, 24f, 250f, "УРОВЕНЬ", level.toString())
        for (i in 0 until lives) c.gHeart(1860f - i * 58f, 56f, 20f, Pal.RED)
        for (i in 0 until bombs) {
            c.gDisc(1862f - i * 50f, 112f, 17f, Pal.YELLOW)
            c.gLabel("Б", 1862f - i * 50f, 120f, 22f, Pal.DARK)
        }
        if (combo >= 4) {
            c.gLabel("КОМБО x" + mult(), 650f, 76f, 40f, Pal.AMBER, Paint.Align.LEFT)
        }
        if (x2T > 0f) {
            c.gLabel("ОЧКИ x2", 650f, 116f, 28f, 0xFFFF9100.toInt(), Paint.Align.LEFT)
        }

        // таймеры бонусов
        for (i in 0 until bars.size) {
            val b = bars[i]
            val y = 1000f - i * 54f
            c.gRBox(30f, y, 360f, 42f, 14f, Pal.PILL)
            c.gRBox(34f, y + 4f, 352f * (b.t / b.mx).coerceIn(0f, 1f), 34f, 11f, gAlpha(b.color, 0.55f))
            c.gLabel(b.label, 50f, y + 30f, 24f, Pal.TEXT, Paint.Align.LEFT)
        }
        bars.clear()

        // прогресс уровня
        c.gBox(0f, GH - 12f, GW, 12f, 0x66000000)
        c.gBox(0f, GH - 12f, GW * progress.coerceIn(0f, 1f), 12f, Pal.ACCENT)

        // баннер
        if (bnT > 0f) {
            val a = min(1f, min(bnT, bnMax - bnT) * 3f).coerceIn(0f, 1f)
            c.gLabel(bnTitle, GW / 2f, 430f, 100f, gAlpha(bnCol, a))
            c.gLabel(bnSub, GW / 2f, 500f, 44f, gAlpha(Pal.MUTED, a))
        }
    }

    companion object {
        private val LIFE_STEP = intArrayOf(3000, 5000, 8000)
    }
}

// ---------------------------------------------------------------- оболочка: меню, пауза, конец игры

private const val ST_MENU = 0
private const val ST_PLAY = 1
private const val ST_PAUSE = 2
private const val ST_OVER = 3

class Shell(
    val context: Context,
    val game: MiniGame,
    private val title: String,
    private val subtitle: String,
    private val accent: Int,
    private val tips: Array<String>,
    private val leave: () -> Unit
) {
    val input = Input()
    val sfx = Sfx(context)
    val fx = Particles()
    val records = Records(context)
    var shake = 0f
    var time = 0f
    @Volatile var wantPause = false

    private var diff = records.getInt("diff_" + game.id, 1).coerceIn(0, 2)
    private var state = ST_MENU
    private var menuIdx = 0
    private var modalIdx = 0
    private var newRecord = false
    private val btnAnim = FloatArray(4)
    private val stars = Starfield(2, 50, 10f, 28f)

    private val itemsPause = arrayOf("Продолжить", "Начать заново", "В главное меню")
    private val itemsOver = arrayOf("Играть ещё раз", "В главное меню")

    private val bgShader = LinearGradient(0f, 0f, 0f, GH, 0xFF0E1830.toInt(), 0xFF05070D.toInt(), Shader.TileMode.CLAMP)
    private val glowA = RadialGradient(0f, 0f, 700f, gAlpha(accent, 0.2f), gAlpha(accent, 0f), Shader.TileMode.CLAMP)
    private val glowB = RadialGradient(0f, 0f, 760f, gAlpha(Pal.PINK, 0.16f), gAlpha(Pal.PINK, 0f), Shader.TileMode.CLAMP)

    private val menuBtnX = 100f
    private val menuBtnY = 475f
    private val menuBtnW = 560f
    private val menuBtnH = 96f
    private val menuBtnStep = 112f

    init {
        game.sh = this
        game.diff = diff
    }

    fun requestPause() { wantPause = true }
    fun release() { sfx.release() }
    fun addShake(t: Float) { if (t > shake) shake = t }

    private fun recId(): String = game.id + "_" + diff

    private fun modalItems(): Array<String> = if (state == ST_PAUSE) itemsPause else itemsOver

    private fun modalBtnY(i: Int, n: Int): Float {
        val boxH = 290f + n * 120f
        return (GH - boxH) / 2f + 270f + i * 120f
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
            val tgt = if (state == ST_MENU && menuIdx == i) 1f else 0f
            btnAnim[i] += (tgt - btnAnim[i]) * k
        }
        if (shake > 0f) shake = max(0f, shake - dt)
        if (state == ST_PLAY) {
            game.update(dt)
            fx.update(dt)
            if (game.over) finishGame()
        } else if (state == ST_OVER) {
            fx.update(dt)
        }
    }

    private fun onKey(k: Int, rep: Boolean) {
        when (state) {
            ST_MENU -> menuKey(k, rep)
            ST_PLAY -> {
                if (!rep) {
                    if (k == Key.BACK || k == Key.PAUSE) openPause() else game.onPress(k)
                }
            }
            else -> modalKey(k, rep)
        }
    }

    private fun menuKey(k: Int, rep: Boolean) {
        when (k) {
            Key.UP -> { menuIdx = (menuIdx + 3) % 4; sfx.play(Snd.NAV, 0.6f) }
            Key.DOWN -> { menuIdx = (menuIdx + 1) % 4; sfx.play(Snd.NAV, 0.6f) }
            Key.LEFT -> if (menuIdx == 1 && !rep) changeDiff(-1)
            Key.RIGHT -> if (menuIdx == 1 && !rep) changeDiff(1)
            Key.OK -> if (!rep) activateMenu()
            Key.BACK -> if (!rep) leave()
        }
    }

    private fun modalKey(k: Int, rep: Boolean) {
        val n = modalItems().size
        when (k) {
            Key.UP -> { modalIdx = (modalIdx + n - 1) % n; sfx.play(Snd.NAV, 0.6f) }
            Key.DOWN -> { modalIdx = (modalIdx + 1) % n; sfx.play(Snd.NAV, 0.6f) }
            Key.OK -> if (!rep) modalAct(modalIdx)
            Key.BACK, Key.PAUSE -> if (!rep) {
                if (state == ST_PAUSE) resume() else toMenu()
            }
        }
    }

    private fun onTap(x: Float, y: Float) {
        when (state) {
            ST_MENU -> {
                for (i in 0 until 4) {
                    val by = menuBtnY + i * menuBtnStep
                    if (x in menuBtnX..(menuBtnX + menuBtnW) && y in by..(by + menuBtnH)) {
                        menuIdx = i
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

    private fun changeDiff(d: Int) {
        diff = (diff + d + 3) % 3
        game.diff = diff
        records.putInt("diff_" + game.id, diff)
        sfx.play(Snd.NAV, 0.7f)
    }

    private fun activateMenu() {
        when (menuIdx) {
            0 -> startGame()
            1 -> changeDiff(1)
            2 -> { sfx.enabled = !sfx.enabled; sfx.play(Snd.SELECT, 0.7f) }
            else -> leave()
        }
    }

    private fun openPause() {
        state = ST_PAUSE
        modalIdx = 0
        input.clear()
        sfx.play(Snd.NAV, 0.6f)
    }

    private fun resume() {
        state = ST_PLAY
        input.clear()
        sfx.play(Snd.SELECT, 0.6f)
    }

    private fun startGame() {
        game.diff = diff
        fx.clear()
        game.reset()
        if (Economy.owned(context, "extra_life")) game.lives = (game.lives + 1).coerceAtMost(7)
        if (Economy.owned(context, "extra_bomb")) game.bombs = (game.bombs + 1).coerceAtMost(9)
        input.clear()
        shake = 0f
        state = ST_PLAY
        sfx.play(Snd.SELECT)
    }

    private fun toMenu() {
        state = ST_MENU
        menuIdx = 0
        input.clear()
        sfx.play(Snd.NAV, 0.6f)
    }

    private fun finishGame() {
        state = ST_OVER
        modalIdx = 0
        newRecord = records.submit(recId(), game.score)
        Economy.awardRun(context, game.score)
        input.clear()
        sfx.play(Snd.OVER)
    }

    private fun modalAct(i: Int) {
        if (state == ST_PAUSE) {
            when (i) {
                0 -> resume()
                1 -> startGame()
                else -> toMenu()
            }
        } else {
            if (i == 0) startGame() else toMenu()
        }
    }

    // ---------------------------------------------------------------- отрисовка
    fun draw(c: Canvas) {
        val w = if (c.width > 0) c.width.toFloat() else 1920f
        val h = if (c.height > 0) c.height.toFloat() else 1080f
        c.drawColor(Pal.BG)
        c.scale(w / GW, h / GH)
        if (state == ST_MENU) {
            drawMenu(c)
        } else {
            c.save()
            if (shake > 0f) {
                val a = min(shake, 0.3f) * 40f
                c.translate((Random.nextFloat() - 0.5f) * a, (Random.nextFloat() - 0.5f) * a)
            }
            game.draw(c)
            fx.draw(c)
            c.restore()
            if (state != ST_PLAY) drawModal(c)
        }
    }

    private fun drawMenu(c: Canvas) {
        gFill.shader = bgShader
        c.drawRect(0f, 0f, GW, GH, gFill)

        c.save()
        c.translate(420f + sin(time * 0.25f) * 120f, 300f + cos(time * 0.2f) * 60f)
        gFill.shader = glowA
        c.drawCircle(0f, 0f, 700f, gFill)
        c.restore()
        c.save()
        c.translate(1500f + cos(time * 0.22f) * 120f, 820f + sin(time * 0.18f) * 70f)
        gFill.shader = glowB
        c.drawCircle(0f, 0f, 760f, gFill)
        c.restore()
        gFill.shader = null
        stars.draw(c)

        c.gLabel("TV ARCADE", 100f, 130f, 48f, Pal.ACCENT, Paint.Align.LEFT)
        gTextP.textSize = 140f
        val tw = gTextP.measureText(title)
        val ts = if (tw > 680f) 140f * 680f / tw else 140f
        c.gLabel(title, 100f, 270f, ts, Pal.TEXT, Paint.Align.LEFT)
        c.gLabel(subtitle, 104f, 330f, 40f, Pal.MUTED, Paint.Align.LEFT)

        c.gRBox(100f, 365f, 560f, 90f, 30f, gAlpha(Pal.PINK, 0.14f))
        c.gRLine(100f, 365f, 560f, 90f, 30f, gAlpha(Pal.PINK, 0.45f), 2f)
        c.gLabel("Рекорд (" + DIFF_NAMES[diff] + "): " + records.get(recId()), 380f, 424f, 38f, Pal.PINK)

        for (i in 0 until 4) {
            val a = btnAnim[i]
            val by = menuBtnY + i * menuBtnStep
            val hi = when (i) { 1 -> DIFF_COLORS[diff]; 3 -> Pal.RED; else -> accent }
            c.save()
            c.translate(menuBtnX + menuBtnW / 2f, by + menuBtnH / 2f)
            val s = 1f + 0.05f * a
            c.scale(s, s)
            c.gRBox(-menuBtnW / 2f, -menuBtnH / 2f, menuBtnW, menuBtnH, 30f, gMix(Pal.PANEL, Pal.PANEL_HI, a))
            c.gRLine(-menuBtnW / 2f, -menuBtnH / 2f, menuBtnW, menuBtnH, 30f, gAlpha(hi, 0.2f + 0.8f * a), 3f + 2f * a)
            val text = when (i) {
                0 -> "Играть"
                1 -> "Сложность: " + DIFF_NAMES[diff]
                2 -> if (sfx.enabled) "Звук: ВКЛ" else "Звук: ВЫКЛ"
                else -> "Назад"
            }
            c.gLabel(text, 0f, 15f, if (i == 1) 40f else 46f, Pal.TEXT)
            c.restore()
        }
        for (i in tips.indices) {
            c.gLabel(tips[i], 100f, 960f + i * 48f, 30f, if (i == 0) Pal.AMBER else Pal.YELLOW, Paint.Align.LEFT)
        }

        // справочник
        c.gRBox(800f, 90f, 1020f, 900f, 36f, Pal.PILL)
        c.gRLine(800f, 90f, 1020f, 900f, 36f, 0x22FFFFFF, 2f)
        c.gLabel("Враги и бонусы", 840f, 160f, 44f, Pal.TEXT, Paint.Align.LEFT)
        val lg = game.legend
        for (i in lg.indices) {
            val col = i / 6
            val row = i % 6
            val x0 = 850f + col * 490f
            val y = 255f + row * 125f
            val l = lg[i]
            c.gDisc(x0 + 30f, y, 36f, gAlpha(l.color, 0.22f))
            c.gDisc(x0 + 30f, y, 24f, l.color)
            c.gLabel(l.sym, x0 + 30f, y + if (l.sym.length > 1) 8f else 10f, if (l.sym.length > 1) 22f else 30f, Pal.DARK)
            c.gLabel(l.name, x0 + 90f, y - 2f, 32f, Pal.TEXT, Paint.Align.LEFT)
            c.gLabel(l.desc, x0 + 90f, y + 34f, 24f, Pal.MUTED, Paint.Align.LEFT)
        }
        c.gLabel("Каждый 5-й уровень — босс!", 840f, 950f, 28f, Pal.MUTED, Paint.Align.LEFT)
    }

    private fun drawModal(c: Canvas) {
        c.gBox(0f, 0f, GW, GH, Pal.DIM)
        val items = modalItems()
        val n = items.size
        val boxW = 760f
        val boxH = 290f + n * 120f
        val bx = (GW - boxW) / 2f
        val by = (GH - boxH) / 2f
        c.gRBox(bx, by, boxW, boxH, 40f, Pal.PANEL)
        c.gRLine(bx, by, boxW, boxH, 40f, 0xFF2A3A57.toInt(), 3f)

        val titleText: String
        val titleColor: Int
        val sub: String
        if (state == ST_PAUSE) {
            titleText = "ПАУЗА"; titleColor = Pal.AMBER
            sub = "Уровень " + game.level + "   " + DIFF_NAMES[diff]
        } else {
            titleText = "ИГРА ОКОНЧЕНА"; titleColor = Pal.RED
            sub = "Результат: " + game.score + "   Уровень " + game.level
        }
        c.gLabel(titleText, GW / 2f, by + 105f, 76f, titleColor)
        c.gLabel(sub, GW / 2f, by + 168f, 42f, Pal.MUTED)
        if (state == ST_OVER && newRecord) {
            val p = 1f + 0.05f * sin(time * 8f)
            c.save()
            c.translate(GW / 2f, by + 220f)
            c.scale(p, p)
            c.gRBox(-190f, -25f, 380f, 50f, 25f, Pal.AMBER)
            c.gLabel("НОВЫЙ РЕКОРД!", 0f, 11f, 32f, 0xFF1A1200.toInt())
            c.restore()
        }
        for (i in 0 until n) {
            val y = modalBtnY(i, n)
            val focused = i == modalIdx
            c.gRBox(660f, y, 600f, 100f, 30f, if (focused) Pal.PANEL_HI else 0xFF16203A.toInt())
            c.gRLine(660f, y, 600f, 100f, 30f, if (focused) accent else 0x22FFFFFF, if (focused) 5f else 2f)
            c.gLabel(items[i], GW / 2f, y + 65f, 44f, if (focused) Pal.TEXT else Pal.MUTED)
        }
    }
}

// ---------------------------------------------------------------- вид с игровым потоком

class ShellView(ctx: Context, private val shell: Shell) : SurfaceView(ctx), SurfaceHolder.Callback, Runnable {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var useHw = Build.VERSION.SDK_INT >= 26
    private var hwFails = 0

    init {
        holder.addCallback(this)
        holder.setFixedSize(1920, 1080)
    }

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
            shell.input.taps.add(floatArrayOf(e.x / width * GW, e.y / height * GH))
        }
        return true
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        running = true
        val t = Thread(this, "shell-loop")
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
            shell.update(dt)

            var c: Canvas? = null
            try {
                c = if (useHw) holder.lockHardwareCanvas() else holder.lockCanvas()
            } catch (e: Exception) {
                if (useHw && ++hwFails > 5) useHw = false
            }
            if (c != null) {
                try {
                    shell.draw(c)
                } finally {
                    try { holder.unlockCanvasAndPost(c) } catch (e: Exception) {}
                }
            } else {
                try { Thread.sleep(10) } catch (e: InterruptedException) {}
            }
        }
    }
}

// ---------------------------------------------------------------- базовая Activity

private fun shellKey(code: Int): Int = when (code) {
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> Key.UP
    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> Key.DOWN
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> Key.LEFT
    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> Key.RIGHT
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE -> Key.OK
    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> Key.BACK
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_P -> Key.PAUSE
    else -> 0
}

abstract class ShellActivity : Activity() {

    private lateinit var shell: Shell

    protected abstract fun createShell(): Shell

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        shell = createShell()
        val view = ShellView(this, shell)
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
        val k = shellKey(event.keyCode)
        if (k != 0) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> shell.input.down(k, event.repeatCount > 0)
                KeyEvent.ACTION_UP -> shell.input.up(k)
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
        if (hasFocus) hideSystemUi() else shell.input.clear()
    }

    override fun onPause() {
        shell.requestPause()
        shell.input.clear()
        super.onPause()
    }

    override fun onDestroy() {
        shell.release()
        super.onDestroy()
    }
}

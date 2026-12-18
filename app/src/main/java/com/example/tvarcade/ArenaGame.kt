package com.example.tvarcade

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * НЕОН-АРЕНА — шутер с видом сверху.
 * Стрелки — движение, прицел и огонь автоматические, OK — взрывная волна.
 * Волны врагов с нарастающей сложностью, каждый 5-й уровень — босс.
 */

private const val AX0 = 70f
private const val AX1 = 1850f
private const val AY0 = 170f
private const val AY1 = 1030f
private const val RAD = 57.29578f

private class AEn(var type: Int, var x: Float, var y: Float) {
    var hp = 1
    var maxHp = 1
    var r = 24f
    var spd = 100f
    var t = 0f
    var flash = 0f
    var sp = 0.8f
    var state = 0
    var timer = 0f
    var fire = 0f
    var dx = 0f
    var dy = 0f
    var ang = 0f
    var dead = false
}

private class ABu(var x: Float, var y: Float, var vx: Float, var vy: Float) { var life = 0.9f }
private class AEb(var x: Float, var y: Float, var vx: Float, var vy: Float, var col: Int)
private class APu(var type: Int, var x: Float, var y: Float) { var t = 0f }
private class ABoss(val kind: Int, var hp: Int) {
    var maxHp = hp
    var x = 960f
    var y = 380f
    var t = 0f
    var flash = 0f
    var a1 = 3f
    var a2 = 4f
    var a3 = 6f
    var spin = 0f
    var fade = 0f
    var state = 0
    var timer = 0f
    var dx = 0f
    var dy = 0f
}

private val ARN_LIVES = intArrayOf(6, 4, 3)
private val ARN_BOMBS = intArrayOf(3, 2, 1)
private val ARN_SPD = floatArrayOf(0.85f, 1f, 1.15f)
private val ARN_FIRE = floatArrayOf(1.7f, 1.2f, 0.9f)
private val ARN_BS = floatArrayOf(0.75f, 1f, 1.15f)
private val ARN_CNT = floatArrayOf(0.8f, 1f, 1.25f)
private val ARN_BHP = floatArrayOf(0.7f, 1f, 1.3f)
private val ARN_EHP = floatArrayOf(0.7f, 1f, 1.3f)
private val ARN_DROP = floatArrayOf(1.6f, 1.1f, 0.8f)
private val ARN_SPAWN = floatArrayOf(1.3f, 1f, 0.8f)
private val ARN_COST = intArrayOf(1, 2, 2, 3, 2, 1)
private val ARN_PTS = intArrayOf(100, 200, 200, 350, 250, 50)
private val ARN_COL = intArrayOf(
    0xFFFF5252.toInt(), 0xFFFFB300.toInt(), 0xFFFFEA00.toInt(),
    0xFFB388FF.toInt(), 0xFF00E676.toInt(), 0xFFE040FB.toInt()
)
private val ARN_THEME = intArrayOf(0xFF00E5FF.toInt(), 0xFFFF4081.toInt(), 0xFF00E676.toInt(), 0xFFFF9100.toInt())
private val ARN_PU_COL = intArrayOf(Pal.AMBER, Pal.CYAN, Pal.ACCENT, Pal.YELLOW, Pal.PINK, 0xFFFF9100.toInt())
private val ARN_PU_NAME = arrayOf("ОРУЖИЕ +", "ЩИТ", "ЖИЗНЬ +1", "НОВА +1", "СКОРОСТРЕЛЬНОСТЬ", "ОЧКИ x2")
private val ARN_PU_SYM = arrayOf("О", "Щ", "+", "Н", ">>", "x2")
private val ARN_BOSS_NAME = arrayOf("СПИРАЛЬ", "ТИТАН", "ХАОС")
private val ARN_BOSS_COL = intArrayOf(0xFFFF4081.toInt(), 0xFFFF9100.toInt(), 0xFFE040FB.toInt())

class ArenaGame : MiniGame() {

    override val id = "arena"

    override val legend = arrayOf(
        Legend(0xFFFF5252.toInt(), "Г", "Гончие", "Бегут прямо на вас"),
        Legend(0xFFFFB300.toInt(), "С", "Стрелки", "Держат дистанцию"),
        Legend(0xFFFFEA00.toInt(), "Р", "Рывок", "Целятся и таранят"),
        Legend(0xFFB388FF.toInt(), "Д", "Делители", "Распадаются на трое"),
        Legend(0xFF00E676.toInt(), "П", "Подрывники", "Взрываются рядом"),
        Legend(Pal.RED, "Б", "Боссы", "Каждый 5-й уровень"),
        Legend(Pal.AMBER, "О", "Оружие", "Улучшается до 4 ур."),
        Legend(Pal.CYAN, "Щ", "Щит", "Защита на 8 секунд"),
        Legend(Pal.ACCENT, "+", "Жизнь", "Ещё одна жизнь"),
        Legend(Pal.YELLOW, "Н", "Нова", "OK — волна взрыва"),
        Legend(Pal.PINK, ">>", "Скорострельность", "Быстрый огонь 10 сек"),
        Legend(0xFFFF9100.toInt(), "x2", "Очки x2", "Двойные очки 12 сек")
    )

    private var t = 0f
    private var px = 960f
    private var py = 600f
    private var pvx = 0f
    private var pvy = 0f
    private var face = 0f
    private var aim = 0f
    private var hasTarget = false
    private var wl = 1
    private var shield = 0f
    private var rapid = 0f
    private var inv = 0f
    private var fireT = 0f

    private var budget = 0
    private var total = 1
    private var spawnT = 0f
    private var isBoss = false
    private var bossT = 0f
    private var bossSpawned = false
    private var levelDone = false
    private var clearT = 0f
    private var boss: ABoss? = null
    private var purge = false

    private val en = ArrayList<AEn>()
    private val pend = ArrayList<AEn>()
    private val bl = ArrayList<ABu>()
    private val eb = ArrayList<AEb>()
    private val pu = ArrayList<APu>()
    private val motes = FloatArray(60 * 3)

    init {
        for (i in 0 until 60) {
            motes[i * 3] = rnd(AX0, AX1)
            motes[i * 3 + 1] = rnd(AY0, AY1)
            motes[i * 3 + 2] = rnd(0f, TAU)
        }
    }

    // ---------------------------------------------------------------- старт
    override fun reset() {
        score = 0
        level = 1
        lives = ARN_LIVES[diff] + if (Economy.owned(sh.context, "arena_life")) 1 else 0
        bombs = ARN_BOMBS[diff] + if (Economy.owned(sh.context, "arena_bomb")) 1 else 0
        over = false
        resetCommon()
        px = 960f; py = 640f; pvx = 0f; pvy = 0f
        face = -PIF / 2f; aim = face
        wl = if (Economy.owned(sh.context, "arena_weapon")) 2 else 1
        shield = if (Economy.owned(sh.context, "arena_shield")) 10f else 0f
        rapid = if (Economy.owned(sh.context, "arena_rapid")) 12f else 0f
        inv = 2f; fireT = 0f
        en.clear(); pend.clear(); bl.clear(); eb.clear(); pu.clear()
        boss = null
        startLevel(1)
    }

    private fun startLevel(n: Int) {
        level = n
        isBoss = n % 5 == 0
        levelDone = false
        clearT = 0f
        bossT = 0f
        bossSpawned = false
        budget = if (isBoss) 0 else ((10 + n * 4) * ARN_CNT[diff]).toInt()
        total = max(1, budget)
        spawnT = 1.5f
        progress = 0f
        if (isBoss) {
            banner("ВНИМАНИЕ!", "Приближается босс", Pal.RED)
            sh.sfx.play(Snd.ALERT)
        } else {
            banner("УРОВЕНЬ $n", "Волна врагов", Pal.TEXT)
        }
    }

    private fun completeLevel() {
        if (levelDone) return
        levelDone = true
        clearT = 2.8f
        score += level * 250
        banner("УРОВЕНЬ ПРОЙДЕН", "Бонус +" + (level * 250), Pal.ACCENT)
        eb.clear()
        spawnPickup(960f, 600f, -1)
        sh.sfx.play(Snd.SCORE)
    }

    // ---------------------------------------------------------------- обновление
    override fun update(dt: Float) {
        t += dt
        tickCommon(dt)
        inv = max(0f, inv - dt)
        shield = max(0f, shield - dt)
        rapid = max(0f, rapid - dt)
        movePlayer(dt)
        shoot(dt)
        updateLevel(dt)
        updateEnemies(dt)
        updateBoss(dt)
        en.addAll(pend)
        pend.clear()
        updateShots(dt)
        updatePickups(dt)
        en.addAll(pend)
        pend.clear()
        en.removeAll { it.dead }
        if (purge) {
            eb.removeAll { near(it.x, it.y, px, py, 260f) }
            purge = false
        }
    }

    private fun movePlayer(dt: Float) {
        val inp = sh.input
        var ix = (if (inp.held(Key.RIGHT)) 1f else 0f) - (if (inp.held(Key.LEFT)) 1f else 0f)
        var iy = (if (inp.held(Key.DOWN)) 1f else 0f) - (if (inp.held(Key.UP)) 1f else 0f)
        if (ix != 0f && iy != 0f) {
            ix *= 0.7071f
            iy *= 0.7071f
        }
        val k = min(1f, dt * 10f)
        pvx += (ix * 540f - pvx) * k
        pvy += (iy * 540f - pvy) * k
        px = (px + pvx * dt).coerceIn(AX0 + 30f, AX1 - 30f)
        py = (py + pvy * dt).coerceIn(AY0 + 30f, AY1 - 30f)

        // автоприцел
        hasTarget = false
        var best = 1e12f
        for (e in en) {
            if (e.dead || e.sp > 0f) continue
            val dx = e.x - px
            val dy = e.y - py
            val d = dx * dx + dy * dy
            if (d < best) { best = d; aim = atan2(dy, dx); hasTarget = true }
        }
        val b = boss
        if (b != null && b.fade > 0.5f) {
            val dx = b.x - px
            val dy = b.y - py
            val d = dx * dx + dy * dy - 90000f
            if (d < best) { aim = atan2(dy, dx); hasTarget = true }
        }
        if (!hasTarget && (abs(pvx) + abs(pvy)) > 80f) aim = atan2(pvy, pvx)
        val diffA = atan2(sin(aim - face), cos(aim - face))
        face += diffA * min(1f, dt * 14f)

        if ((abs(pvx) + abs(pvy)) > 60f && Random.nextFloat() < dt * 40f) {
            sh.fx.burst(px - cos(face) * 22f, py - sin(face) * 22f, Pal.CYAN, 1, 80f, 0.6f)
        }
    }

    private fun bullet(ang: Float, off: Float) {
        if (bl.size >= 160) return
        val ox = -sin(aim) * off
        val oy = cos(aim) * off
        bl.add(ABu(px + cos(aim) * 26f + ox, py + sin(aim) * 26f + oy, cos(ang) * 1500f, sin(ang) * 1500f))
    }

    private fun shoot(dt: Float) {
        fireT -= dt
        if (fireT > 0f || !hasTarget) return
        fireT = if (rapid > 0f) 0.09f else 0.17f
        when (wl) {
            1 -> bullet(aim, 0f)
            2 -> { bullet(aim, -13f); bullet(aim, 13f) }
            3 -> { bullet(aim, 0f); bullet(aim - 0.16f, 0f); bullet(aim + 0.16f, 0f) }
            else -> {
                bullet(aim, 0f)
                bullet(aim - 0.14f, 0f); bullet(aim + 0.14f, 0f)
                bullet(aim - 0.28f, 0f); bullet(aim + 0.28f, 0f)
            }
        }
        sh.sfx.play(Snd.SHOOT, 0.14f)
    }

    private fun aliveCount(): Int {
        var n = 0
        for (e in en) if (!e.dead) n++
        return n + pend.size
    }

    private fun updateLevel(dt: Float) {
        if (clearT > 0f) {
            clearT -= dt
            progress = 1f
            if (clearT <= 0f) startLevel(level + 1)
            return
        }
        if (!isBoss) {
            spawnT -= dt
            val alive = aliveCount()
            if (budget > 0 && spawnT <= 0f) {
                if (alive < 12 + level / 2) {
                    spawnOne()
                    spawnT = max(0.3f, 0.95f - level * 0.03f) * ARN_SPAWN[diff]
                } else {
                    spawnT = 0.3f
                }
            }
            progress = (1f - (budget + alive * 1.5f) / total).coerceIn(0f, 1f)
            if (budget <= 0 && alive == 0) completeLevel()
        } else {
            bossT += dt
            if (!bossSpawned && bossT > 2.5f) spawnBoss()
            val b = boss
            if (b != null) progress = b.hp / b.maxHp.toFloat()
        }
    }

    private fun spawnOne() {
        val pool = ArrayList<Int>()
        pool.add(0); pool.add(0); pool.add(0)
        if (level >= 2 && budget >= 2) { pool.add(1); pool.add(1) }
        if (level >= 3 && budget >= 2) { pool.add(2); pool.add(2) }
        if (level >= 4 && budget >= 2) pool.add(4)
        if (level >= 6 && budget >= 3) pool.add(3)
        val type = pool[Random.nextInt(pool.size)]
        budget -= ARN_COST[type]
        var x = rnd(AX0 + 60f, AX1 - 60f)
        var y = rnd(AY0 + 60f, AY1 - 60f)
        var tries = 0
        while (tries < 12 && near(x, y, px, py, 480f)) {
            x = rnd(AX0 + 60f, AX1 - 60f)
            y = rnd(AY0 + 60f, AY1 - 60f)
            tries++
        }
        make(type, x, y, 0.8f)
    }

    private fun make(type: Int, x: Float, y: Float, sp: Float) {
        val e = AEn(type, x, y)
        e.sp = sp
        val sm = ARN_SPD[diff]
        when (type) {
            0 -> { e.hp = 2; e.r = 24f; e.spd = min(330f, 170f + level * 6f) * sm }
            1 -> { e.hp = 3; e.r = 28f; e.spd = 150f * sm; e.fire = rnd(1f, 2f); e.timer = rnd(1f, 3f) }
            2 -> { e.hp = 2; e.r = 26f; e.spd = 120f * sm; e.timer = rnd(0.8f, 1.6f) }
            3 -> { e.hp = 6; e.r = 44f; e.spd = 105f * sm }
            4 -> { e.hp = 3; e.r = 30f; e.spd = 160f * sm }
            else -> { e.hp = 1; e.r = 16f; e.spd = 250f * sm }
        }
        if (type != 5) e.hp = max(1, (e.hp * ARN_EHP[diff] + 0.5f).toInt())
        e.maxHp = e.hp
        e.t = rnd(0f, 5f)
        pend.add(e)
    }

    private fun shootAt(x: Float, y: Float, speed: Float, col: Int) {
        if (eb.size >= 180) return
        val a = atan2(py - y, px - x)
        eb.add(AEb(x, y, cos(a) * speed, sin(a) * speed, col))
    }

    private fun updateEnemies(dt: Float) {
        val bs = ARN_BS[diff]
        for (e in en) {
            if (e.dead) continue
            if (e.sp > 0f) { e.sp -= dt; continue }
            e.t += dt
            if (e.flash > 0f) e.flash -= dt
            val dx = px - e.x
            val dy = py - e.y
            val dist = max(1f, sqrt(dx * dx + dy * dy))
            val ux = dx / dist
            val uy = dy / dist
            when (e.type) {
                0, 3, 5 -> {
                    e.x += ux * e.spd * dt
                    e.y += uy * e.spd * dt
                }
                1 -> {
                    val sgn = if (dist > 580f) 1f else if (dist < 440f) -1f else 0f
                    e.x += ux * e.spd * sgn * dt
                    e.y += uy * e.spd * sgn * dt
                    val side = if (e.state == 0) 1f else -1f
                    e.x += -uy * e.spd * 0.55f * side * dt
                    e.y += ux * e.spd * 0.55f * side * dt
                    e.timer -= dt
                    if (e.timer <= 0f) { e.state = 1 - e.state; e.timer = rnd(2f, 4f) }
                    e.fire -= dt
                    if (e.fire <= 0f) {
                        e.fire = rnd(1.8f, 2.6f) * ARN_FIRE[diff]
                        shootAt(e.x, e.y, 400f * bs, Pal.AMBER)
                    }
                }
                2 -> {
                    when (e.state) {
                        0 -> {
                            e.x += ux * e.spd * dt
                            e.y += uy * e.spd * dt
                            e.timer -= dt
                            if (e.timer <= 0f) { e.state = 1; e.timer = 0.65f; e.ang = atan2(dy, dx) }
                        }
                        1 -> {
                            e.timer -= dt
                            if (e.timer > 0.25f) e.ang = atan2(dy, dx)
                            if (e.timer <= 0f) {
                                e.state = 2
                                e.timer = 0.6f
                                e.dx = cos(e.ang) * 950f * ARN_SPD[diff]
                                e.dy = sin(e.ang) * 950f * ARN_SPD[diff]
                            }
                        }
                        else -> {
                            e.x += e.dx * dt
                            e.y += e.dy * dt
                            e.timer -= dt
                            if (e.timer <= 0f) { e.state = 0; e.timer = rnd(1.2f, 2f) }
                        }
                    }
                }
                else -> {
                    if (e.state == 0) {
                        e.x += ux * e.spd * dt
                        e.y += uy * e.spd * dt
                        if (dist < 210f) { e.state = 1; e.timer = 0.9f }
                    } else {
                        e.x += ux * e.spd * 0.3f * dt
                        e.y += uy * e.spd * 0.3f * dt
                        e.timer -= dt
                        if (e.timer <= 0f) explodeBomber(e)
                    }
                }
            }
            if (e.dead) continue
            e.x = e.x.coerceIn(AX0 + e.r, AX1 - e.r)
            e.y = e.y.coerceIn(AY0 + e.r, AY1 - e.r)
            if (inv <= 0f && near(e.x, e.y, px, py, e.r + 20f)) {
                hitPlayer()
                if (e.type == 0 || e.type == 5 || e.type == 4) kill(e)
            }
        }
    }

    private fun explodeBomber(e: AEn) {
        e.dead = true
        sh.fx.burst(e.x, e.y, Pal.ACCENT, 26, 480f, 1.3f)
        addRing(e.x, e.y, 190f, Pal.ACCENT, 2.6f)
        sh.sfx.play(Snd.BOOM, 0.5f)
        sh.addShake(0.2f)
        if (near(px, py, e.x, e.y, 190f)) hitPlayer()
        for (o in en) {
            if (!o.dead && o !== e && o.sp <= 0f && near(o.x, o.y, e.x, e.y, 190f + o.r)) hurt(o, 3)
        }
    }

    private fun hurt(e: AEn, dmg: Int) {
        if (e.dead) return
        e.hp -= dmg
        e.flash = 0.1f
        if (e.hp <= 0) kill(e) else sh.sfx.play(Snd.HIT, 0.25f)
    }

    private fun kill(e: AEn) {
        if (e.dead) return
        e.dead = true
        val col = ARN_COL[e.type]
        registerKill(e.x, e.y, ARN_PTS[e.type], col)
        sh.fx.burst(e.x, e.y, col, 12 + e.type * 3, 380f, 1f)
        sh.sfx.play(Snd.BOOM, 0.35f)
        if (e.type == 3) {
            addRing(e.x, e.y, 150f, col)
            for (k in 0 until 3) {
                val a = k * TAU / 3f + rnd(0f, 1f)
                make(5, e.x + cos(a) * 34f, e.y + sin(a) * 34f, 0f)
            }
        }
        if (Random.nextFloat() < (0.08f + e.type * 0.015f) * ARN_DROP[diff] && e.type != 5) {
            spawnPickup(e.x, e.y, -1)
        }
    }

    // ---------------------------------------------------------------- босс
    private fun spawnBoss() {
        bossSpawned = true
        val kind = (level / 5 - 1) % 3
        val hp = ((90 + level * 14) * ARN_BHP[diff]).toInt()
        val b = ABoss(kind, hp)
        b.x = 960f
        b.y = 320f
        boss = b
        sh.sfx.play(Snd.ALERT)
    }

    private fun bossRing(b: ABoss, n: Int, speed: Float, rot: Float, col: Int) {
        for (k in 0 until n) {
            if (eb.size >= 180) return
            val a = rot + k * TAU / n
            eb.add(AEb(b.x, b.y, cos(a) * speed, sin(a) * speed, col))
        }
    }

    private fun updateBoss(dt: Float) {
        val b = boss ?: return
        b.t += dt
        if (b.flash > 0f) b.flash -= dt
        if (b.fade < 1f && b.state == 0) b.fade = min(1f, b.fade + dt * 1.5f)
        val bs = ARN_BS[diff]
        val fm = ARN_FIRE[diff]
        val dx = px - b.x
        val dy = py - b.y
        val dist = max(1f, sqrt(dx * dx + dy * dy))
        if (b.t < 2f) {
            b.fade = min(1f, b.t / 1.5f)
            return
        }
        when (b.kind) {
            0 -> {
                val tx = 960f + cos(b.t * 0.35f) * 520f
                val ty = 560f + sin(b.t * 0.5f) * 240f
                b.x += (tx - b.x) * min(1f, dt * 1.2f)
                b.y += (ty - b.y) * min(1f, dt * 1.2f)
                b.spin += dt * 1.6f
                b.a1 -= dt
                if (b.a1 <= 0f) {
                    b.a1 = 0.12f * fm
                    for (arm in 0 until 3) {
                        if (eb.size < 180) {
                            val a = b.spin * 2f + arm * TAU / 3f
                            eb.add(AEb(b.x, b.y, cos(a) * 330f * bs, sin(a) * 330f * bs, Pal.PINK))
                        }
                    }
                }
                b.a3 -= dt
                if (b.a3 <= 0f) {
                    b.a3 = 9f * fm
                    for (k in 0 until 4) make(0, b.x + cos(k * 1.57f) * 80f, b.y + sin(k * 1.57f) * 80f, 0.5f)
                }
            }
            1 -> {
                if (b.state == 0) {
                    b.x += dx / dist * 85f * dt * ARN_SPD[diff]
                    b.y += dy / dist * 85f * dt * ARN_SPD[diff]
                    b.a1 -= dt
                    if (b.a1 <= 0f) {
                        b.a1 = 3f * fm
                        bossRing(b, 18, 300f * bs, rnd(0f, 1f), Pal.AMBER)
                        addRing(b.x, b.y, 260f, Pal.AMBER)
                        sh.sfx.play(Snd.MISSILE, 0.5f)
                    }
                    b.a2 -= dt
                    if (b.a2 <= 0f) { b.a2 = 6f * fm; b.state = 1; b.timer = 0.9f }
                } else if (b.state == 1) {
                    b.timer -= dt
                    if (b.timer > 0.25f) { b.dx = dx / dist; b.dy = dy / dist }
                    if (b.timer <= 0f) { b.state = 2; b.timer = 0.7f }
                } else {
                    b.x += b.dx * 760f * dt
                    b.y += b.dy * 760f * dt
                    b.timer -= dt
                    if (b.timer <= 0f) b.state = 0
                }
            }
            else -> {
                b.a1 -= dt
                if (b.a1 <= 0f && b.state == 0) {
                    b.a1 = 2.2f * fm
                    val base = atan2(dy, dx)
                    for (k in -1..1) {
                        if (eb.size < 180) {
                            val a = base + k * 0.14f
                            eb.add(AEb(b.x, b.y, cos(a) * 480f * bs, sin(a) * 480f * bs, Pal.PURPLE))
                        }
                    }
                }
                b.a2 -= dt
                if (b.a2 <= 0f && b.state == 0) {
                    b.a2 = 3.6f * fm
                    bossRing(b, 20, 270f * bs, rnd(0f, 1f), Pal.PINK)
                    sh.sfx.play(Snd.MISSILE, 0.5f)
                }
                b.a3 -= dt
                if (b.a3 <= 0f && b.state == 0) { b.state = 1; b.a3 = 5f * fm }
                if (b.state == 1) {
                    b.fade -= dt * 2.5f
                    if (b.fade <= 0f) {
                        b.fade = 0f
                        b.x = rnd(AX0 + 150f, AX1 - 150f)
                        b.y = rnd(AY0 + 150f, AY1 - 150f)
                        if (near(b.x, b.y, px, py, 300f)) { b.x = 960f; b.y = 360f }
                        b.state = 0
                        addRing(b.x, b.y, 200f, Pal.PURPLE)
                    }
                }
            }
        }
        b.x = b.x.coerceIn(AX0 + 70f, AX1 - 70f)
        b.y = b.y.coerceIn(AY0 + 70f, AY1 - 70f)
        if (b.fade > 0.6f && inv <= 0f && near(b.x, b.y, px, py, 70f + 24f)) hitPlayer()
    }

    private fun hurtBoss(dmg: Int) {
        val b = boss ?: return
        if (b.fade < 0.6f) return
        b.hp -= dmg
        b.flash = 0.08f
        if (b.hp <= 0) killBoss() else sh.sfx.play(Snd.HIT, 0.2f)
    }

    private fun killBoss() {
        val b = boss ?: return
        boss = null
        registerKill(b.x, b.y, 5000 + level * 200, Pal.AMBER)
        for (k in 0 until 6) {
            sh.fx.burst(b.x + rnd(-70f, 70f), b.y + rnd(-70f, 70f), ARN_BOSS_COL[b.kind], 30, 520f, 1.6f)
        }
        addRing(b.x, b.y, 800f, Pal.AMBER, 1.2f)
        sh.addShake(0.9f)
        sh.sfx.play(Snd.BOMB)
        for (e in en) e.dead = true
        pend.clear()
        eb.clear()
        spawnPickup(b.x - 70f, b.y, 0)
        spawnPickup(b.x + 70f, b.y, 2)
        spawnPickup(b.x, b.y + 70f, 3)
        completeLevel()
    }

    // ---------------------------------------------------------------- пули, бонусы, игрок
    private fun updateShots(dt: Float) {
        var i = bl.size - 1
        while (i >= 0) {
            val b = bl[i]
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.life -= dt
            var rm = b.life <= 0f || b.x < AX0 - 10f || b.x > AX1 + 10f || b.y < AY0 - 10f || b.y > AY1 + 10f
            if (!rm) {
                for (e in en) {
                    if (!e.dead && e.sp <= 0f && near(b.x, b.y, e.x, e.y, e.r + 8f)) {
                        hurt(e, 1)
                        sh.fx.burst(b.x, b.y, ARN_COL[e.type], 3, 160f, 0.6f)
                        rm = true
                        break
                    }
                }
            }
            val bs = boss
            if (!rm && bs != null && bs.fade > 0.6f && near(b.x, b.y, bs.x, bs.y, 78f)) {
                hurtBoss(1)
                sh.fx.burst(b.x, b.y, ARN_BOSS_COL[bs.kind], 3, 160f, 0.6f)
                rm = true
            }
            if (rm) bl.removeAt(i)
            i--
        }
        i = eb.size - 1
        while (i >= 0) {
            val b = eb[i]
            b.x += b.vx * dt
            b.y += b.vy * dt
            var rm = b.x < AX0 - 20f || b.x > AX1 + 20f || b.y < AY0 - 20f || b.y > AY1 + 20f
            if (!rm && inv <= 0f && near(b.x, b.y, px, py, 26f)) {
                hitPlayer()
                rm = true
            }
            if (rm) eb.removeAt(i)
            i--
        }
    }

    private fun spawnPickup(x: Float, y: Float, type: Int) {
        var ty = type
        if (ty < 0) {
            val r = Random.nextInt(100)
            ty = when {
                r < 26 -> 0
                r < 46 -> 1
                r < 54 -> 2
                r < 70 -> 3
                r < 86 -> 4
                else -> 5
            }
        }
        pu.add(APu(ty, x.coerceIn(AX0 + 40f, AX1 - 40f), y.coerceIn(AY0 + 40f, AY1 - 40f)))
    }

    private fun updatePickups(dt: Float) {
        var i = pu.size - 1
        while (i >= 0) {
            val p = pu[i]
            p.t += dt
            var rm = p.t > 10f
            if (!rm && near(p.x, p.y, px, py, 70f)) {
                applyPickup(p)
                rm = true
            }
            if (rm) pu.removeAt(i)
            i--
        }
    }

    private fun applyPickup(p: APu) {
        when (p.type) {
            0 -> { if (wl < 4) wl++ else addScore(500) }
            1 -> shield = 8f
            2 -> { if (lives < 7) lives++ else addScore(500) }
            3 -> { if (bombs < 5) bombs++ else addScore(300) }
            4 -> rapid = 10f
            else -> x2T = 12f
        }
        popup(p.x, p.y - 30f, ARN_PU_NAME[p.type], ARN_PU_COL[p.type])
        sh.fx.burst(p.x, p.y, ARN_PU_COL[p.type], 14, 300f, 1f)
        sh.sfx.play(Snd.POWER)
    }

    private fun hitPlayer() {
        if (inv > 0f || over) return
        if (shield > 0f) {
            shield = 0f
            inv = 1f
            addRing(px, py, 200f, Pal.CYAN)
            sh.sfx.play(Snd.HIT)
            return
        }
        lives--
        combo = 0
        inv = 2.4f
        wl = max(1, wl - 1)
        sh.fx.burst(px, py, Pal.AMBER, 24, 420f, 1.3f)
        sh.addShake(0.35f)
        sh.sfx.play(Snd.BOOM)
        addRing(px, py, 260f, Pal.RED)
        purge = true
        if (lives <= 0) {
            over = true
            sh.fx.burst(px, py, Pal.CYAN, 40, 600f, 1.6f)
        }
    }

    override fun onPress(k: Int) {
        if (k == Key.OK && bombs > 0 && !over) {
            bombs--
            sh.sfx.play(Snd.BOMB)
            sh.addShake(0.5f)
            addRing(px, py, 560f, Pal.YELLOW, 1.6f)
            for (e in en) {
                if (!e.dead && e.sp <= 0f && near(e.x, e.y, px, py, 560f + e.r)) hurt(e, 6)
            }
            val b = boss
            if (b != null && near(b.x, b.y, px, py, 640f)) hurtBoss(25)
            eb.removeAll { near(it.x, it.y, px, py, 600f) }
            inv = max(inv, 0.8f)
        }
    }

    // ---------------------------------------------------------------- рисование
    override fun draw(c: Canvas) {
        val th = ((level - 1) / 5) % 4
        val col = ARN_THEME[th]
        c.gBox(0f, 0f, GW, GH, 0xFF05060F.toInt())

        // сетка
        val pa = 0.09f + 0.05f * sin(t * 2f)
        var x = AX0
        while (x <= AX1) {
            c.gLn(x, AY0, x, AY1, gAlpha(col, pa), 2f)
            x += 90f
        }
        var y = AY0
        while (y <= AY1) {
            c.gLn(AX0, y, AX1, y, gAlpha(col, pa), 2f)
            y += 90f
        }
        c.gGlow(px, py, 120f, col, 0.07f)
        // пылинки
        for (i in 0 until 60) {
            val a = motes[i * 3 + 2] + t * 0.3f
            val mx = motes[i * 3] + sin(a) * 30f
            val my = motes[i * 3 + 1] + cos(a * 0.8f) * 30f
            c.gDisc(mx, my, 2.5f, gAlpha(col, 0.25f))
        }
        c.gRLine(AX0, AY0, AX1 - AX0, AY1 - AY0, 16f, gAlpha(col, 0.22f), 16f)
        c.gRLine(AX0, AY0, AX1 - AX0, AY1 - AY0, 16f, col, 4f)

        for (p in pu) drawPickup(c, p)
        for (e in en) if (!e.dead) drawEnemy(c, e)
        val b = boss
        if (b != null) drawBoss(c, b)
        for (s in bl) {
            c.gLn(s.x, s.y, s.x - s.vx * 0.022f, s.y - s.vy * 0.022f, Pal.CYAN, 7f)
            c.gGlow(s.x, s.y, 6f, Pal.CYAN, 0.5f)
            c.gDisc(s.x, s.y, 3.5f, 0xFFFFFFFF.toInt())
        }
        for (s in eb) {
            c.gGlow(s.x, s.y, 8f, s.col, 0.6f)
            c.gDisc(s.x, s.y, 5f, 0xFFFFFFFF.toInt())
        }
        drawPlayer(c)

        if (b != null && b.t > 1.5f) {
            val bw = 800f
            val bx = (GW - bw) / 2f
            c.gRBox(bx, 132f, bw, 26f, 13f, Pal.PILL)
            c.gRBox(bx + 3f, 135f, (bw - 6f) * (b.hp / b.maxHp.toFloat()).coerceIn(0f, 1f), 20f, 10f, Pal.RED)
            c.gLabel(ARN_BOSS_NAME[b.kind], GW / 2f, 120f, 26f, Pal.TEXT)
        }

        if (wl > 1) c.gLabel("Оружие ур. $wl", 650f, 150f, 24f, Pal.AMBER, Paint.Align.LEFT)
        timerBar("Щит", shield, 8f, Pal.CYAN)
        timerBar("Скорострельность", rapid, 10f, Pal.PINK)
        drawCommon(c)
    }

    private fun drawPickup(c: Canvas, p: APu) {
        if (p.t > 7f && (p.t * 8f).toInt() % 2 == 0) return
        val col = ARN_PU_COL[p.type]
        val bob = sin(p.t * 4f) * 4f
        c.gGlow(p.x, p.y + bob, 32f, col, 0.35f)
        c.gDisc(p.x, p.y + bob, 25f, col)
        val s = ARN_PU_SYM[p.type]
        if (s.length > 1) c.gLabel(s, p.x, p.y + bob + 8f, 22f, Pal.DARK) else c.gLabel(s, p.x, p.y + bob + 10f, 30f, Pal.DARK)
    }

    private fun drawPlayer(c: Canvas) {
        if (lives <= 0) return
        if (inv > 0f && ((t * 14f).toInt() % 2 == 0)) return
        c.save()
        c.translate(px, py)
        c.rotate(face * RAD)
        gPath.rewind()
        gPath.moveTo(32f, 0f)
        gPath.lineTo(-22f, -22f)
        gPath.lineTo(-9f, 0f)
        gPath.lineTo(-22f, 22f)
        gPath.close()
        c.gNeon(Pal.CYAN, 0.28f, 4f)
        c.gDisc(-2f, 0f, 5f, 0xFFFFFFFF.toInt())
        c.restore()
        if (shield > 0f) {
            val a = if (shield < 2f && (t * 10f).toInt() % 2 == 0) 0.3f else 1f
            c.gDisc(px, py, 50f, gAlpha(Pal.CYAN, 0.12f * a))
            c.gRing(px, py, 50f, gAlpha(Pal.CYAN, 0.9f * a), 4f)
        }
    }

    private fun drawEnemy(c: Canvas, e: AEn) {
        val col = ARN_COL[e.type]
        if (e.sp > 0f) {
            val k = (e.sp / 0.8f).coerceIn(0f, 1f)
            c.gRing(e.x, e.y, e.r * (1f + k * 1.8f), gAlpha(col, 0.9f - 0.5f * k), 3f)
            c.gDisc(e.x, e.y, 4f, col)
            return
        }
        val fl = if (e.flash > 0f) 0xFFFFFFFF.toInt() else col
        c.save()
        c.translate(e.x, e.y)
        when (e.type) {
            0 -> {
                c.rotate(e.t * 120f)
                c.gPoly(4, e.r * 1.3f, 0f, fl, 0.25f, 4f)
            }
            1 -> {
                c.rotate(atan2(py - e.y, px - e.x) * RAD)
                c.gPoly(3, e.r * 1.2f, 0f, fl, 0.25f, 4f)
                c.gDisc(0f, 0f, 5f, fl)
            }
            2 -> {
                if (e.state == 1) {
                    c.save()
                    c.rotate(e.ang * RAD)
                    c.gLn(0f, 0f, 1400f, 0f, gAlpha(Pal.RED, if ((e.t * 16f).toInt() % 2 == 0) 0.55f else 0.2f), 3f)
                    c.restore()
                }
                c.rotate((if (e.state == 0) atan2(py - e.y, px - e.x) else e.ang) * RAD)
                c.scale(1.5f, 0.85f)
                c.gPoly(3, e.r, 0f, fl, 0.25f, 4f)
            }
            3 -> {
                c.rotate(e.t * 40f)
                c.gPoly(6, e.r, 0f, fl, 0.2f, 5f)
                c.gPoly(6, e.r * 0.55f, PIF / 6f, fl, 0.35f, 3f)
            }
            4 -> {
                val pulse = 1f + 0.12f * sin(e.t * (if (e.state == 1) 24f else 6f))
                val warn = if (e.state == 1 && (e.t * 14f).toInt() % 2 == 0) Pal.RED else fl
                c.gPoly(8, e.r * pulse, 0f, warn, 0.25f, 4f)
                c.gDisc(0f, 0f, 6f, warn)
                if (e.state == 1) c.gRing(0f, 0f, 190f, gAlpha(Pal.RED, 0.35f), 3f)
            }
            else -> {
                c.rotate(e.t * 200f)
                c.gPoly(4, e.r * 1.3f, 0f, fl, 0.3f, 3f)
            }
        }
        c.restore()
        if (e.maxHp >= 4) {
            val w = 80f
            c.gRBox(e.x - w / 2f, e.y - e.r - 24f, w, 8f, 4f, 0x88000000.toInt())
            c.gRBox(e.x - w / 2f, e.y - e.r - 24f, w * (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f), 8f, 4f, Pal.ACCENT)
        }
    }

    private fun drawBoss(c: Canvas, b: ABoss) {
        val base = ARN_BOSS_COL[b.kind]
        val col = if (b.flash > 0f) 0xFFFFFFFF.toInt() else gAlpha(base, b.fade.coerceIn(0f, 1f))
        c.save()
        c.translate(b.x, b.y)
        c.gGlow(0f, 0f, 70f, base, 0.18f * b.fade)
        when (b.kind) {
            0 -> {
                c.rotate(b.spin * 40f)
                c.gPoly(8, 78f, 0f, col, 0.2f, 6f)
                c.gPoly(3, 44f, 0f, col, 0.35f, 4f)
                for (k in 0 until 3) {
                    val a = k * TAU / 3f
                    c.gLn(cos(a) * 60f, sin(a) * 60f, cos(a) * 110f, sin(a) * 110f, col, 7f)
                    c.gDisc(cos(a) * 110f, sin(a) * 110f, 9f, col)
                }
            }
            1 -> {
                c.rotate(b.t * 20f)
                c.gPoly(6, 86f, 0f, col, 0.2f, 7f)
                for (k in 0 until 6) {
                    val a = k * TAU / 6f + PIF / 6f
                    c.gTri(cos(a - 0.2f) * 86f, sin(a - 0.2f) * 86f, cos(a + 0.2f) * 86f, sin(a + 0.2f) * 86f, cos(a) * 120f, sin(a) * 120f, col)
                }
                c.gPoly(6, 40f, 0f, col, 0.4f, 4f)
            }
            else -> {
                c.rotate(b.t * 70f)
                c.gPoly(4, 84f, 0f, col, 0.2f, 6f)
                c.gPoly(4, 54f, PIF / 4f, col, 0.3f, 4f)
            }
        }
        c.restore()
        c.gGlow(b.x, b.y, 14f, Pal.RED, 0.8f * b.fade)
        c.gDisc(b.x, b.y, 7f, gAlpha(0xFFFFFFFF.toInt(), b.fade.coerceIn(0f, 1f)))
        if (b.kind == 1 && b.state == 1) {
            c.gRing(b.x, b.y, 110f, gAlpha(Pal.RED, if ((b.t * 14f).toInt() % 2 == 0) 0.7f else 0.25f), 5f)
        }
    }
}

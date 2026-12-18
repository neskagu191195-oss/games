package com.example.tvarcade

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * ГЛУБИНА — подводный шутер с боковой прокруткой.
 * Стрелки — плавание, огонь автоматический, OK — глубинная бомба.
 * 4 зоны (риф, глубина, бездна, вулкан), каждый 5-й уровень — босс.
 */

private class SEn(var type: Int, var x: Float, var y: Float) {
    var vx = 0f
    var hp = 1
    var maxHp = 1
    var r = 30f
    var t = 0f
    var fire = 0f
    var flash = 0f
    var y0 = y
    var state = 0
    var col = 0
    var amp = 0f
    var dead = false
}

private class SBu(var x: Float, var y: Float, var vx: Float, var vy: Float, var dmg: Int)
private class SEb(var x: Float, var y: Float, var vx: Float, var vy: Float, var col: Int)
private class SPu(var type: Int, var x: Float, var y: Float) { var t = 0f }
private class SBoss(val kind: Int, var hp: Int) {
    var maxHp = hp
    var x = 2250f
    var y = 540f
    var t = 0f
    var flash = 0f
    var a1 = 3.5f
    var a2 = 2f
    var a3 = 8f
    var a4 = 0f
}

private val SEA_LIVES = intArrayOf(6, 4, 3)
private val SEA_BOMBS = intArrayOf(3, 2, 1)
private val SEA_SPD = floatArrayOf(0.8f, 1f, 1.2f)
private val SEA_FIRE = floatArrayOf(1.8f, 1.2f, 0.9f)
private val SEA_BS = floatArrayOf(0.75f, 1f, 1.15f)
private val SEA_CNT = floatArrayOf(0.8f, 1f, 1.25f)
private val SEA_BHP = floatArrayOf(0.7f, 1f, 1.3f)
private val SEA_EHP = floatArrayOf(0.7f, 1f, 1.3f)
private val SEA_DROP = floatArrayOf(1.6f, 1.1f, 0.8f)
private val SEA_SPAWN = floatArrayOf(1.3f, 1f, 0.8f)
private val SEA_PTS = intArrayOf(100, 150, 250, 400, 600)

private val SEA_TOP = intArrayOf(0xFF1AA7C9.toInt(), 0xFF0B4F8F.toInt(), 0xFF24165E.toInt(), 0xFF6A1E12.toInt())
private val SEA_BOT = intArrayOf(0xFF063A66.toInt(), 0xFF050E2B.toInt(), 0xFF03040C.toInt(), 0xFF140404.toInt())
private val SEA_FLOOR = intArrayOf(0xFF0B3050.toInt(), 0xFF071A38.toInt(), 0xFF0A0820.toInt(), 0xFF2A0A06.toInt())
private val SEA_NAMES = arrayOf("Лазурный риф", "Глубина", "Бездна", "Вулканическое дно")
private val SEA_FISH = intArrayOf(
    0xFFFF7043.toInt(), 0xFFFFCA28.toInt(), 0xFF66BB6A.toInt(), 0xFFEC407A.toInt(), 0xFF26C6DA.toInt()
)
private val SEA_ECOL = intArrayOf(
    0xFFFF7043.toInt(), 0xFF78909C.toInt(), 0xFFE040FB.toInt(), 0xFFD32F2F.toInt(), 0xFF90A4AE.toInt()
)
private val SEA_PU_COL = intArrayOf(Pal.AMBER, Pal.CYAN, Pal.ACCENT, Pal.YELLOW, Pal.PINK, 0xFFFF9100.toInt())
private val SEA_PU_NAME = arrayOf("ОРУЖИЕ +", "ЩИТ", "ЖИЗНЬ +1", "БОМБА +1", "СКОРОСТРЕЛЬНОСТЬ", "ОЧКИ x2")
private val SEA_PU_SYM = arrayOf("О", "Щ", "+", "Г", ">>", "x2")
private val SEA_BOSS_NAME = arrayOf("МЕГА-АКУЛА", "КРАКЕН", "ЛЕВИАФАН")
private val SEA_BOSS_COL = intArrayOf(0xFF546E7A.toInt(), 0xFF7B1FA2.toInt(), 0xFF2E7D32.toInt())

class SeaGame : MiniGame() {

    override val id = "sea"

    override val legend = arrayOf(
        Legend(0xFFFF7043.toInt(), "Ф", "Рыбки", "Плывут косяками"),
        Legend(0xFF78909C.toInt(), "М", "Мины", "Взрываются цепочкой"),
        Legend(0xFFE040FB.toInt(), "Я", "Медузы", "Стреляют искрами"),
        Legend(0xFFD32F2F.toInt(), "П", "Подлодки", "Бьют торпедами"),
        Legend(0xFF90A4AE.toInt(), "А", "Акулы-роботы", "Идут на таран"),
        Legend(Pal.RED, "Б", "Боссы", "Каждый 5-й уровень"),
        Legend(Pal.AMBER, "О", "Оружие", "Улучшается до 4 ур."),
        Legend(Pal.CYAN, "Щ", "Щит", "Защита на 8 секунд"),
        Legend(Pal.ACCENT, "+", "Жизнь", "Ещё одна жизнь"),
        Legend(Pal.YELLOW, "Г", "Глубинная бомба", "OK — волна взрыва"),
        Legend(Pal.PINK, ">>", "Скорострельность", "Быстрый огонь 10 сек"),
        Legend(0xFFFF9100.toInt(), "x2", "Очки x2", "Двойные очки 12 сек")
    )

    private val bg = Array(4) {
        LinearGradient(0f, 0f, 0f, GH, SEA_TOP[it], SEA_BOT[it], Shader.TileMode.CLAMP)
    }

    private var t = 0f
    private var px = 260f
    private var py = 540f
    private var pvx = 0f
    private var pvy = 0f
    private var wl = 1
    private var shield = 0f
    private var rapid = 0f
    private var inv = 0f
    private var fireT = 0f

    private var toSpawn = 0
    private var total = 1
    private var spawnT = 0f
    private var isBoss = false
    private var bossT = 0f
    private var bossSpawned = false
    private var levelDone = false
    private var clearT = 0f
    private var boss: SBoss? = null
    private var purge = false

    private val en = ArrayList<SEn>()
    private val bl = ArrayList<SBu>()
    private val eb = ArrayList<SEb>()
    private val pu = ArrayList<SPu>()
    private val bub = FloatArray(40 * 3)

    init {
        for (i in 0 until 40) {
            bub[i * 3] = rnd(0f, GW)
            bub[i * 3 + 1] = rnd(0f, GH)
            bub[i * 3 + 2] = rnd(30f, 120f)
        }
    }

    // ---------------------------------------------------------------- старт
    override fun reset() {
        score = 0
        level = 1
        lives = SEA_LIVES[diff] + if (Economy.owned(sh.context, "sea_life")) 1 else 0
        bombs = SEA_BOMBS[diff] + if (Economy.owned(sh.context, "sea_bomb")) 1 else 0
        over = false
        resetCommon()
        px = 260f; py = 540f; pvx = 0f; pvy = 0f
        wl = if (Economy.owned(sh.context, "sea_weapon")) 2 else 1
        shield = if (Economy.owned(sh.context, "sea_shield")) 10f else 0f
        rapid = if (Economy.owned(sh.context, "sea_rapid")) 12f else 0f
        inv = 2f; fireT = 0f
        en.clear(); bl.clear(); eb.clear(); pu.clear()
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
        toSpawn = if (isBoss) 0 else ((12 + n * 3) * SEA_CNT[diff]).toInt()
        total = max(1, toSpawn)
        spawnT = 1.8f
        progress = 0f
        val th = ((n - 1) / 5) % 4
        if (isBoss) {
            banner("ВНИМАНИЕ!", "Приближается босс", Pal.RED)
            sh.sfx.play(Snd.ALERT)
        } else {
            banner("УРОВЕНЬ $n", SEA_NAMES[th], Pal.TEXT)
        }
    }

    private fun completeLevel() {
        if (levelDone) return
        levelDone = true
        clearT = 2.8f
        score += level * 250
        banner("УРОВЕНЬ ПРОЙДЕН", "Бонус +" + (level * 250), Pal.ACCENT)
        eb.clear()
        spawnPickup(1500f, 540f, -1)
        sh.sfx.play(Snd.SCORE)
    }

    // ---------------------------------------------------------------- обновление
    override fun update(dt: Float) {
        t += dt
        tickCommon(dt)
        inv = max(0f, inv - dt)
        shield = max(0f, shield - dt)
        rapid = max(0f, rapid - dt)
        for (i in 0 until 40) {
            bub[i * 3 + 1] -= bub[i * 3 + 2] * dt
            if (bub[i * 3 + 1] < -20f) {
                bub[i * 3 + 1] = GH + 20f
                bub[i * 3] = rnd(0f, GW)
            }
        }
        movePlayer(dt)
        shoot(dt)
        updateLevel(dt)
        updateEnemies(dt)
        updateBoss(dt)
        updateShots(dt)
        updatePickups(dt)
        en.removeAll { it.dead }
        if (purge) {
            eb.clear()
            purge = false
        }
    }

    private fun movePlayer(dt: Float) {
        val inp = sh.input
        val ix = (if (inp.held(Key.RIGHT)) 1f else 0f) - (if (inp.held(Key.LEFT)) 1f else 0f)
        val iy = (if (inp.held(Key.DOWN)) 1f else 0f) - (if (inp.held(Key.UP)) 1f else 0f)
        val k = min(1f, dt * 9f)
        pvx += (ix * 640f - pvx) * k
        pvy += (iy * 640f - pvy) * k
        px = (px + pvx * dt).coerceIn(90f, 1250f)
        py = (py + pvy * dt).coerceIn(170f, 1000f)
        if (Random.nextFloat() < dt * 16f) {
            sh.fx.burst(px - 78f, py + rnd(-8f, 8f), 0xAAB3E5FC.toInt(), 1, 50f, 0.6f)
        }
    }

    private fun bullet(x: Float, y: Float, ang: Float) {
        if (bl.size < 120) bl.add(SBu(x, y, cos(ang) * 1450f, sin(ang) * 1450f, 1))
    }

    private fun shoot(dt: Float) {
        fireT -= dt
        if (fireT > 0f) return
        fireT = if (rapid > 0f) 0.11f else 0.2f
        val x = px + 64f
        when (wl) {
            1 -> bullet(x, py, 0f)
            2 -> { bullet(x, py - 16f, 0f); bullet(x, py + 16f, 0f) }
            3 -> { bullet(x, py, 0f); bullet(x, py - 10f, -0.16f); bullet(x, py + 10f, 0.16f) }
            else -> {
                bullet(x, py, 0f)
                bullet(x, py - 12f, -0.14f); bullet(x, py + 12f, 0.14f)
                bullet(x - 10f, py - 18f, -0.3f); bullet(x - 10f, py + 18f, 0.3f)
            }
        }
        sh.sfx.play(Snd.SHOOT, 0.16f)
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
            if (toSpawn > 0 && spawnT <= 0f) {
                spawnEnemy()
                spawnT = max(0.45f, 1.3f - level * 0.04f) * SEA_SPAWN[diff] * rnd(0.7f, 1.3f)
            }
            var alive = 0
            for (e in en) if (!e.dead) alive++
            progress = 1f - (toSpawn + alive) / total.toFloat()
            if (toSpawn <= 0 && alive == 0) completeLevel()
        } else {
            bossT += dt
            if (!bossSpawned && bossT > 2.5f) spawnBoss()
            val b = boss
            if (b != null) progress = b.hp / b.maxHp.toFloat()
        }
    }

    private fun spawnEnemy() {
        val wF = 8
        val wM = if (level >= 2) 3 else 0
        val wJ = if (level >= 3) 3 else 0
        val wS = if (level >= 4) 3 else 0
        val wK = if (level >= 6) 2 else 0
        var r = Random.nextInt(wF + wM + wJ + wS + wK)
        val y = rnd(200f, 980f)
        if (r < wF) {
            if (toSpawn >= 5 && Random.nextFloat() < 0.3f) {
                for (k in 0 until 5) make(0, 2000f + abs(k - 2) * 60f, y + (k - 2) * 55f)
                toSpawn -= 4
            } else {
                make(0, 2000f, y)
            }
        } else {
            r -= wF
            if (r < wM) {
                make(1, 2000f, y)
            } else {
                r -= wM
                if (r < wJ) {
                    make(2, 2000f, y)
                } else {
                    r -= wJ
                    if (r < wS) make(3, 2000f, y) else make(4, 2000f, y)
                }
            }
        }
        toSpawn -= 1
    }

    private fun make(type: Int, x: Float, y: Float) {
        val e = SEn(type, x, y)
        val sp = SEA_SPD[diff] * (1f + min(level, 20) * 0.02f)
        e.col = Random.nextInt(SEA_FISH.size)
        e.t = rnd(0f, 6f)
        when (type) {
            0 -> { e.vx = -rnd(230f, 300f) * sp; e.hp = 1; e.r = 28f; e.amp = rnd(40f, 110f) }
            1 -> { e.vx = -rnd(110f, 160f) * sp; e.hp = 2; e.r = 34f }
            2 -> { e.vx = -rnd(80f, 120f) * sp; e.hp = 3; e.r = 42f; e.amp = 80f; e.fire = rnd(1.5f, 3f) }
            3 -> { e.vx = -240f * sp; e.hp = 3 + level / 4; e.r = 46f; e.fire = rnd(1f, 2f) }
            else -> { e.vx = -170f * sp; e.hp = 4 + level / 3; e.r = 52f }
        }
        if (type >= 2) e.hp = max(1, (e.hp * SEA_EHP[diff] + 0.5f).toInt())
        e.maxHp = e.hp
        en.add(e)
    }

    private fun shootAt(x: Float, y: Float, speed: Float, col: Int) {
        if (eb.size >= 150) return
        val a = atan2(py - y, px - x)
        eb.add(SEb(x, y, cos(a) * speed, sin(a) * speed, col))
    }

    private fun updateEnemies(dt: Float) {
        val bs = SEA_BS[diff]
        for (e in en) {
            if (e.dead) continue
            e.t += dt
            if (e.flash > 0f) e.flash -= dt
            when (e.type) {
                0 -> {
                    e.x += e.vx * dt
                    e.y = e.y0 + sin(e.t * 3f) * e.amp
                }
                1 -> {
                    e.x += e.vx * dt
                    e.y += sin(e.t * 2f) * 25f * dt
                }
                2 -> {
                    e.x += e.vx * dt
                    e.y = e.y0 + sin(e.t * 1.4f) * e.amp
                    e.fire -= dt
                    if (e.fire <= 0f && e.x < 1850f && e.x > 300f) {
                        e.fire = rnd(2.2f, 3.2f) * SEA_FIRE[diff]
                        shootAt(e.x, e.y, 330f * bs, 0xFFE040FB.toInt())
                    }
                }
                3 -> {
                    if (e.state == 0) {
                        e.x += e.vx * dt
                        if (e.x < 1580f) { e.state = 1; e.y0 = e.y; e.t = 0f }
                    } else if (e.state == 1) {
                        e.y = (e.y0 + sin(e.t * 1.5f) * 140f).coerceIn(170f, 1000f)
                        e.x += cos(e.t * 0.9f) * 30f * dt
                        if (e.t > 14f) e.state = 2
                    } else {
                        e.x -= 320f * dt
                    }
                    e.fire -= dt
                    if (e.fire <= 0f && e.x < 1850f && e.x > 300f) {
                        e.fire = rnd(1.4f, 2.2f) * SEA_FIRE[diff]
                        eb.add(SEb(e.x - 50f, e.y, -470f * bs, 0f, Pal.RED))
                        if (level >= 8) {
                            eb.add(SEb(e.x - 50f, e.y, -450f * bs, -90f, Pal.RED))
                            eb.add(SEb(e.x - 50f, e.y, -450f * bs, 90f, Pal.RED))
                        }
                    }
                }
                else -> {
                    when (e.state) {
                        0 -> {
                            e.x += e.vx * dt
                            e.y += (py - e.y) * min(1f, dt * 2.5f)
                            if (e.x < 1700f) { e.state = 1; e.fire = 0.9f }
                        }
                        1 -> {
                            e.fire -= dt
                            if (e.fire > 0.3f) e.y += (py - e.y) * min(1f, dt * 4f)
                            if (e.fire <= 0f) { e.state = 2; sh.sfx.play(Snd.MISSILE, 0.5f) }
                        }
                        else -> e.x -= 1050f * dt
                    }
                }
            }
            if (e.x < -160f) { e.dead = true; continue }
            if (inv <= 0f && near(e.x, e.y, px, py, e.r + 30f)) {
                if (e.type >= 3) hurt(e, 3) else kill(e)
                hitPlayer()
            }
        }
    }

    private fun hurt(e: SEn, dmg: Int) {
        if (e.dead) return
        e.hp -= dmg
        e.flash = 0.1f
        if (e.hp <= 0) kill(e) else sh.sfx.play(Snd.HIT, 0.3f)
    }

    private fun kill(e: SEn) {
        if (e.dead) return
        e.dead = true
        val col = if (e.type == 0) SEA_FISH[e.col] else SEA_ECOL[e.type]
        registerKill(e.x, e.y, SEA_PTS[e.type], col)
        sh.fx.burst(e.x, e.y, col, 12 + e.type * 4, 380f, 1f)
        sh.sfx.play(Snd.BOOM, 0.4f)
        if (e.type == 1) {
            addRing(e.x, e.y, 230f, Pal.AMBER)
            sh.addShake(0.15f)
            for (o in en) {
                if (!o.dead && near(o.x, o.y, e.x, e.y, 230f + o.r)) hurt(o, 3)
            }
            val b = boss
            if (b != null && near(b.x, b.y, e.x, e.y, 330f)) hurtBoss(4)
            if (near(px, py, e.x, e.y, 200f)) hitPlayer()
        }
        if (Random.nextFloat() < (0.09f + e.type * 0.02f) * SEA_DROP[diff]) spawnPickup(e.x, e.y, -1)
    }

    // ---------------------------------------------------------------- босс
    private fun spawnBoss() {
        bossSpawned = true
        val kind = (level / 5 - 1) % 3
        val hp = ((70 + level * 10) * SEA_BHP[diff]).toInt()
        boss = SBoss(kind, hp)
        sh.sfx.play(Snd.ALERT)
    }

    private fun updateBoss(dt: Float) {
        val b = boss ?: return
        b.t += dt
        if (b.flash > 0f) b.flash -= dt
        b.x += (1480f + sin(b.t * 0.45f) * 90f - b.x) * min(1f, dt * 1.2f)
        b.y += (560f + sin(b.t * 0.7f) * 300f - b.y) * min(1f, dt * 2f)
        if (b.x < 1800f) {
            val bs = SEA_BS[diff]
            val fm = SEA_FIRE[diff]
            b.a1 -= dt
            if (b.a1 <= 0f) {
                b.a1 = (2.4f - min(level, 30) * 0.02f) * fm
                val n = 5 + level / 5 + b.kind
                for (k in 0 until n) {
                    val ang = PIF + (k - (n - 1) / 2f) * 0.18f
                    if (eb.size < 150) eb.add(SEb(b.x - 130f, b.y, cos(ang) * 380f * bs, sin(ang) * 380f * bs, Pal.RED))
                }
                sh.sfx.play(Snd.MISSILE, 0.5f)
            }
            b.a2 -= dt
            if (b.a2 <= 0f) {
                b.a2 = 3.2f * fm
                val base = atan2(py - b.y, px - (b.x - 100f))
                for (k in -1..1) {
                    val ang = base + k * 0.12f
                    if (eb.size < 150) eb.add(SEb(b.x - 100f, b.y, cos(ang) * 520f * bs, sin(ang) * 520f * bs, Pal.AMBER))
                }
            }
            if (b.kind >= 1) {
                b.a4 -= dt
                if (b.a4 <= 0f) {
                    b.a4 = 0.2f * fm
                    val ang = PIF + sin(b.t * 2f) * 1.1f
                    if (eb.size < 150) eb.add(SEb(b.x - 120f, b.y, cos(ang) * 340f * bs, sin(ang) * 340f * bs, Pal.PINK))
                }
            }
            b.a3 -= dt
            if (b.a3 <= 0f) {
                b.a3 = 7f * fm
                for (k in 0 until 3) make(0, b.x - 100f, b.y + (k - 1) * 110f)
            }
        }
        if (inv <= 0f && near(b.x, b.y, px, py, 150f)) hitPlayer()
    }

    private fun hurtBoss(dmg: Int) {
        val b = boss ?: return
        b.hp -= dmg
        b.flash = 0.08f
        if (b.hp <= 0) killBoss() else sh.sfx.play(Snd.HIT, 0.25f)
    }

    private fun killBoss() {
        val b = boss ?: return
        boss = null
        registerKill(b.x, b.y, 5000 + level * 200, Pal.AMBER)
        for (k in 0 until 6) {
            sh.fx.burst(b.x + rnd(-140f, 140f), b.y + rnd(-90f, 90f), if (k % 2 == 0) Pal.AMBER else Pal.RED, 30, 520f, 1.6f)
        }
        addRing(b.x, b.y, 700f, Pal.AMBER, 1.2f)
        sh.addShake(0.9f)
        sh.sfx.play(Snd.BOMB)
        for (e in en) e.dead = true
        eb.clear()
        spawnPickup(b.x - 100f, b.y - 90f, 0)
        spawnPickup(b.x - 100f, b.y + 90f, 2)
        spawnPickup(b.x - 160f, b.y, 3)
        completeLevel()
    }

    // ---------------------------------------------------------------- пули, бонусы, игрок
    private fun updateShots(dt: Float) {
        var i = bl.size - 1
        while (i >= 0) {
            val b = bl[i]
            b.x += b.vx * dt
            b.y += b.vy * dt
            var rm = b.x > GW + 60f || b.y < 100f || b.y > GH + 40f
            if (!rm) {
                for (e in en) {
                    if (!e.dead && near(b.x, b.y, e.x, e.y, e.r + 12f)) {
                        hurt(e, b.dmg)
                        sh.fx.burst(b.x, b.y, 0xFF80DEEA.toInt(), 3, 160f, 0.6f)
                        rm = true
                        break
                    }
                }
            }
            val bs = boss
            if (!rm && bs != null && bs.x < 1900f && near(b.x, b.y, bs.x, bs.y, 125f)) {
                hurtBoss(b.dmg)
                sh.fx.burst(b.x, b.y, 0xFF80DEEA.toInt(), 3, 160f, 0.6f)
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
            var rm = b.x < -60f || b.x > GW + 60f || b.y < 90f || b.y > GH + 60f
            if (!rm && inv <= 0f && near(b.x, b.y, px, py, 34f)) {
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
        pu.add(SPu(ty, x, y))
    }

    private fun updatePickups(dt: Float) {
        var i = pu.size - 1
        while (i >= 0) {
            val p = pu[i]
            p.t += dt
            p.x -= 90f * dt
            p.y += sin(p.t * 3f + p.x * 0.01f) * 30f * dt
            var rm = p.x < -60f
            if (!rm && near(p.x, p.y, px, py, 80f)) {
                applyPickup(p)
                rm = true
            }
            if (rm) pu.removeAt(i)
            i--
        }
    }

    private fun applyPickup(p: SPu) {
        when (p.type) {
            0 -> { if (wl < 4) wl++ else addScore(500) }
            1 -> shield = 8f
            2 -> { if (lives < 7) lives++ else addScore(500) }
            3 -> { if (bombs < 5) bombs++ else addScore(300) }
            4 -> rapid = 10f
            else -> x2T = 12f
        }
        popup(p.x, p.y - 30f, SEA_PU_NAME[p.type], SEA_PU_COL[p.type])
        sh.fx.burst(p.x, p.y, SEA_PU_COL[p.type], 14, 300f, 1f)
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
        purge = true
        if (lives <= 0) {
            over = true
            sh.fx.burst(px, py, Pal.RED, 40, 600f, 1.6f)
        }
    }

    override fun onPress(k: Int) {
        if (k == Key.OK && bombs > 0 && !over) {
            bombs--
            sh.sfx.play(Snd.BOMB)
            sh.addShake(0.5f)
            addRing(px, py, 1700f, Pal.YELLOW, 1.1f)
            for (e in en) if (!e.dead) hurt(e, 8)
            if (boss != null) hurtBoss(25)
            eb.clear()
        }
    }

    // ---------------------------------------------------------------- рисование
    override fun draw(c: Canvas) {
        val th = ((level - 1) / 5) % 4
        gFill.shader = bg[th]
        c.drawRect(0f, 0f, GW, GH, gFill)
        gFill.shader = null

        if (th < 2) {
            for (k in 0 until 5) {
                val x0 = 200f + k * 420f + sin(t * 0.3f + k) * 60f
                gPath.rewind()
                gPath.moveTo(x0, 0f)
                gPath.lineTo(x0 + 120f, 0f)
                gPath.lineTo(x0 + 420f, GH)
                gPath.lineTo(x0 + 120f, GH)
                gPath.close()
                gFill.color = 0x0AFFFFFF
                c.drawPath(gPath, gFill)
            }
        }
        for (i in 0 until 40) {
            val r = 3f + bub[i * 3 + 2] * 0.05f
            c.gRing(bub[i * 3] + sin(t + i) * 12f, bub[i * 3 + 1], r, 0x55FFFFFF, 2f)
        }
        drawFloor(c, th)

        for (p in pu) drawPickup(c, p)
        for (e in en) if (!e.dead) drawEnemy(c, e)
        val b = boss
        if (b != null) drawBoss(c, b)
        for (s in bl) {
            c.gGlow(s.x, s.y, 8f, if (wl >= 4) Pal.AMBER else Pal.CYAN, 0.55f)
            c.gRBox(s.x - 18f, s.y - 4f, 36f, 8f, 4f, 0xFFE0F7FA.toInt())
        }
        for (s in eb) {
            c.gGlow(s.x, s.y, 9f, s.col, 0.6f)
            c.gDisc(s.x, s.y, 6f, 0xFFFFFFFF.toInt())
        }
        drawPlayer(c)

        if (b != null && b.x < 1900f) {
            val bw = 800f
            val bx = (GW - bw) / 2f
            c.gRBox(bx, 142f, bw, 26f, 13f, Pal.PILL)
            c.gRBox(bx + 3f, 145f, (bw - 6f) * (b.hp / b.maxHp.toFloat()).coerceIn(0f, 1f), 20f, 10f, Pal.RED)
            c.gLabel(SEA_BOSS_NAME[b.kind], GW / 2f, 196f, 28f, Pal.TEXT)
        }

        if (wl > 1) c.gLabel("Оружие ур. $wl", 650f, 1048f, 24f, Pal.AMBER, android.graphics.Paint.Align.LEFT)
        timerBar("Щит", shield, 8f, Pal.CYAN)
        timerBar("Скорострельность", rapid, 10f, Pal.PINK)
        drawCommon(c)
    }

    private fun drawFloor(c: Canvas, th: Int) {
        for (layer in 0 until 2) {
            val off = t * (if (layer == 0) 40f else 90f)
            gPath.rewind()
            gPath.moveTo(0f, GH)
            var x = 0f
            while (x <= GW + 60f) {
                val wx = x + off
                val h = (if (layer == 0) 130f else 70f) + sin(wx * 0.004f + layer * 2f) * 45f + sin(wx * 0.011f) * 22f
                gPath.lineTo(x, GH - h)
                x += 60f
            }
            gPath.lineTo(GW + 60f, GH)
            gPath.close()
            gFill.shader = null
            gFill.color = if (layer == 0) gMix(SEA_FLOOR[th], 0xFF000000.toInt(), 0.35f) else SEA_FLOOR[th]
            c.drawPath(gPath, gFill)
        }
        // водоросли на переднем плане
        for (k in 0 until 9) {
            val bx = ((k * 260f - t * 90f) % (GW + 200f) + GW + 200f) % (GW + 200f) - 100f
            val base = GH - 60f + sin((bx + t * 90f) * 0.004f + 2f) * 45f
            var lx = bx
            var ly = base
            for (s in 1..4) {
                val nx = bx + sin(t * 1.6f + k + s * 0.9f) * 14f * s
                val ny = base - s * 38f
                c.gLn(lx, ly, nx, ny, gAlpha(0xFF2E7D32.toInt(), 0.8f), 9f - s)
                lx = nx
                ly = ny
            }
        }
    }

    private fun drawPickup(c: Canvas, p: SPu) {
        val col = SEA_PU_COL[p.type]
        val bob = sin(p.t * 4f) * 4f
        c.gGlow(p.x, p.y + bob, 34f, col, 0.35f)
        c.gDisc(p.x, p.y + bob, 26f, col)
        val s = SEA_PU_SYM[p.type]
        if (s.length > 1) c.gLabel(s, p.x, p.y + bob + 8f, 22f, Pal.DARK) else c.gLabel(s, p.x, p.y + bob + 10f, 30f, Pal.DARK)
    }

    private fun drawPlayer(c: Canvas) {
        if (lives <= 0) return
        if (inv > 0f && ((t * 14f).toInt() % 2 == 0)) return
        c.save()
        c.translate(px, py)
        c.rotate(pvy * 0.012f)
        val pr = abs(sin(t * 40f)) * 22f
        c.gOval(-76f, 0f, 6f, 8f + pr, 0xFFB0BEC5.toInt())
        c.gGlow(-84f, 0f, 9f, Pal.CYAN, 0.6f)
        c.gOval(0f, 0f, 72f, 32f, 0xFFFFC107.toInt())
        c.gOval(6f, 12f, 58f, 16f, 0xFFFFA000.toInt())
        c.gRBox(-14f, -54f, 48f, 28f, 10f, 0xFFFFB300.toInt())
        c.gLn(14f, -54f, 14f, -70f, 0xFFCFD8DC.toInt(), 5f)
        c.gLn(14f, -70f, 32f, -70f, 0xFFCFD8DC.toInt(), 5f)
        for (k in 0 until 3) {
            c.gDisc(-30f + k * 28f, -2f, 10f, 0xFF006064.toInt())
            c.gDisc(-30f + k * 28f, -2f, 6.5f, 0xFF4DD0E1.toInt())
        }
        c.gRBox(58f, -5f, 30f, 10f, 4f, 0xFF78909C.toInt())
        c.restore()
        if (shield > 0f) {
            val a = if (shield < 2f && (t * 10f).toInt() % 2 == 0) 0.3f else 1f
            c.gDisc(px, py, 70f, gAlpha(Pal.CYAN, 0.12f * a))
            c.gRing(px, py, 70f, gAlpha(Pal.CYAN, 0.9f * a), 4f)
        }
    }

    private fun drawEnemy(c: Canvas, e: SEn) {
        val fl = e.flash > 0f
        val white = 0xFFFFFFFF.toInt()
        val dark = 0xFF000000.toInt()
        when (e.type) {
            0 -> {
                val col = if (fl) white else SEA_FISH[e.col]
                val w = sin(e.t * 14f) * 8f
                c.gTri(e.x + 26f, e.y, e.x + 56f, e.y - 18f + w, e.x + 56f, e.y + 18f + w, col)
                c.gTri(e.x - 4f, e.y - 18f, e.x + 16f, e.y - 18f, e.x + 12f, e.y - 34f, gMix(col, dark, 0.25f))
                c.gOval(e.x, e.y, 34f, 22f, col)
                c.gOval(e.x + 4f, e.y + 9f, 24f, 8f, gAlpha(white, 0.25f))
                c.gDisc(e.x - 18f, e.y - 5f, 7f, white)
                c.gDisc(e.x - 20f, e.y - 5f, 3.5f, 0xFF102027.toInt())
            }
            1 -> {
                c.save()
                c.translate(e.x, e.y)
                c.rotate(e.t * 20f)
                for (k in 0 until 8) {
                    val a = k * TAU / 8f
                    c.gLn(cos(a) * 20f, sin(a) * 20f, cos(a) * (e.r + 8f), sin(a) * (e.r + 8f), 0xFF546E7A.toInt(), 6f)
                    c.gDisc(cos(a) * (e.r + 8f), sin(a) * (e.r + 8f), 5f, if (fl) white else 0xFF90A4AE.toInt())
                }
                c.restore()
                c.gDisc(e.x, e.y, 26f, if (fl) white else 0xFF37474F.toInt())
                c.gDisc(e.x, e.y, 9f, if ((e.t * 4f).toInt() % 2 == 0) Pal.RED else 0xFF7F0000.toInt())
            }
            2 -> {
                val col = if (fl) white else 0xFFE040FB.toInt()
                c.gGlow(e.x, e.y - 4f, 40f, 0xFFE040FB.toInt(), 0.22f)
                for (k in -2..2) {
                    var lx = e.x + k * 15f
                    var ly = e.y + 8f
                    for (s in 1..4) {
                        val nx = e.x + k * 15f + sin(e.t * 5f + s * 1.3f + k) * 7f
                        val ny = e.y + 8f + s * 14f
                        c.gLn(lx, ly, nx, ny, gAlpha(col, 0.8f), 4f)
                        lx = nx
                        ly = ny
                    }
                }
                gRect.set(e.x - 44f, e.y - 44f + sin(e.t * 4f) * 4f, e.x + 44f, e.y + 24f)
                gFill.shader = null
                gFill.color = gAlpha(col, 0.85f)
                c.drawArc(gRect, 180f, 180f, true, gFill)
                c.gDisc(e.x - 14f, e.y - 14f, 6f, gAlpha(white, 0.5f))
                c.gDisc(e.x + 12f, e.y - 20f, 4f, gAlpha(white, 0.4f))
            }
            3 -> {
                val body = if (fl) white else 0xFFD32F2F.toInt()
                c.gOval(e.x + 56f, e.y, 8f, 8f + abs(sin(e.t * 30f)) * 16f, 0xFFB0BEC5.toInt())
                c.gOval(e.x, e.y, 62f, 28f, body)
                c.gOval(e.x - 4f, e.y + 10f, 50f, 14f, gMix(body, dark, 0.3f))
                c.gRBox(e.x - 14f, e.y - 48f, 42f, 26f, 9f, gMix(body, dark, 0.15f))
                for (k in 0 until 3) {
                    c.gDisc(e.x - 22f + k * 24f, e.y - 2f, 7f, 0xFFFFEB3B.toInt())
                }
                c.gRBox(e.x - 84f, e.y - 5f, 30f, 10f, 4f, 0xFF455A64.toInt())
            }
            else -> {
                val body = if (fl) white else 0xFF90A4AE.toInt()
                val telegraph = e.state == 1 && (e.t * 12f).toInt() % 2 == 0
                if (e.state == 1) c.gGlow(e.x - 40f, e.y, 50f, Pal.RED, if (telegraph) 0.5f else 0.2f)
                c.gTri(e.x + 54f, e.y, e.x + 100f, e.y - 32f, e.x + 100f, e.y + 32f, gMix(body, dark, 0.2f))
                c.gTri(e.x - 10f, e.y - 24f, e.x + 24f, e.y - 24f, e.x + 26f, e.y - 62f, gMix(body, dark, 0.25f))
                c.gOval(e.x, e.y, 76f, 30f, body)
                c.gOval(e.x - 8f, e.y + 11f, 58f, 12f, gAlpha(white, 0.3f))
                c.gDisc(e.x - 46f, e.y - 8f, 6f, if (telegraph) white else Pal.RED)
                for (k in 0 until 4) {
                    c.gTri(e.x - 74f + k * 11f, e.y + 6f, e.x - 63f + k * 11f, e.y + 6f, e.x - 68f + k * 11f, e.y + 17f, white)
                }
            }
        }
        if (e.maxHp >= 4) {
            val w = 70f
            c.gRBox(e.x - w / 2f, e.y - e.r - 26f, w, 8f, 4f, 0x88000000.toInt())
            c.gRBox(e.x - w / 2f, e.y - e.r - 26f, w * (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f), 8f, 4f, Pal.ACCENT)
        }
    }

    private fun drawBoss(c: Canvas, b: SBoss) {
        val white = 0xFFFFFFFF.toInt()
        val dark = 0xFF000000.toInt()
        val base = SEA_BOSS_COL[b.kind]
        val col = if (b.flash > 0f) white else base
        val x = b.x
        val y = b.y
        when (b.kind) {
            0 -> {
                c.gTri(x + 150f, y, x + 260f, y - 90f, x + 260f, y + 90f, gMix(col, dark, 0.2f))
                c.gTri(x - 60f, y - 100f, x + 80f, y - 100f, x + 60f, y - 220f, gMix(col, dark, 0.25f))
            }
            1 -> {
                for (k in 0 until 6) {
                    var lx = x + 90f
                    var ly = y - 90f + k * 36f
                    for (s in 1..6) {
                        val nx = x + 90f + s * 42f
                        val ny = y - 90f + k * 36f + sin(b.t * 3f + s * 0.8f + k) * 20f
                        c.gLn(lx, ly, nx, ny, gMix(col, dark, 0.15f), 20f - s * 2.5f)
                        lx = nx
                        ly = ny
                    }
                }
            }
            else -> {
                for (k in 0 until 7) {
                    c.gTri(x - 130f + k * 40f, y - 100f, x - 100f + k * 40f, y - 100f, x - 115f + k * 40f, y - 150f - (k % 2) * 25f, 0xFF76FF03.toInt())
                }
            }
        }
        c.gOval(x, y, 190f, 120f, col)
        c.gOval(x + 10f, y + 44f, 160f, 58f, gAlpha(white, 0.18f))
        // зубы
        for (k in 0 until 8) {
            c.gTri(x - 178f + k * 16f, y + 22f, x - 164f + k * 16f, y + 22f, x - 171f + k * 16f, y + 46f, white)
        }
        // глаза
        if (b.kind == 2) {
            for (k in 0 until 3) {
                c.gGlow(x - 100f + k * 36f, y - 40f - (k % 2) * 16f, 14f, Pal.RED, 0.7f)
                c.gDisc(x - 100f + k * 36f, y - 40f - (k % 2) * 16f, 6f, white)
            }
        } else {
            c.gGlow(x - 100f, y - 34f, 22f, Pal.RED, 0.7f)
            c.gDisc(x - 100f, y - 34f, 10f, white)
        }
    }
}

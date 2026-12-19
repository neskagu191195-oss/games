package com.example.tvarcade

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private data class TEnemy(var x: Float, var y: Float, var hp: Int, var speed: Float, var boss: Boolean = false, var fire: Float = 1.5f) { val maxHp = hp }
private data class TBullet(var x: Float, var y: Float, var vx: Float, var vy: Float, var friendly: Boolean)

class TankGame : MiniGame() {
    override val id = "tank"
    override val legend = arrayOf(
        Legend(0xFFFF5252.toInt(), "В", "Вражеские танки", "Охотятся за игроком"),
        Legend(0xFFFFB300.toInt(), "Б", "Босс", "Каждый пятый уровень"),
        Legend(Pal.CYAN, "У", "Улучшения", "Подбирай усиления"),
        Legend(Pal.ACCENT, "$", "Монеты", "Награда за победу")
    )
    private var px = 960f
    private var py = 850f
    private var aimX = 0f
    private var aimY = -1f
    private var fireT = 0f
    private var spawnT = 0f
    private var kills = 0
    private var target = 8
    private var boss: TEnemy? = null
    private val enemies = ArrayList<TEnemy>()
    private val bullets = ArrayList<TBullet>()
    private var upgradeT = 0f
    private var shield = 0f
    private var weapon = 1
    private var inv = 0f
    private var moveX = 0f
    private var moveY = 0f
    private var stageBanner = 0f
    private var coinsEarned = 0

    override fun reset() {
        resetCommon()
        score = 0; level = 1; lives = 4; bombs = 2; over = false
        px = 960f; py = 850f; kills = 0; target = 8
        enemies.clear(); bullets.clear(); boss = null
        spawnT = 1f; fireT = 0f; shield = 0f; inv = 2f; weapon = 1
        upgradeT = 0f; stageBanner = 3f; coinsEarned = 0
        moveX = 0f; moveY = 0f
    }

    override fun onPress(k: Int) {
        when (k) {
            Key.UP -> { moveY = -1f; aimX = 0f; aimY = -1f }
            Key.DOWN -> { moveY = 1f; aimX = 0f; aimY = 1f }
            Key.LEFT -> { moveX = -1f; aimX = -1f; aimY = 0f }
            Key.RIGHT -> { moveX = 1f; aimX = 1f; aimY = 0f }
            Key.OK -> if (bombs > 0) { bombs--; enemies.clear(); bullets.removeAll { !it.friendly }; addScore(250); sh.sfx.play(Snd.BOMB); banner("УДАРНАЯ ВОЛНА", "Все враги уничтожены", Pal.YELLOW) }
        }
    }

    override fun update(dt: Float) {
        tickCommon(dt)
        if (over) return
        if (inv > 0) inv -= dt
        if (shield > 0) shield -= dt
        if (stageBanner > 0) stageBanner -= dt
        px = (px + moveX * 440f * dt).coerceIn(55f, GW - 55f)
        py = (py + moveY * 390f * dt).coerceIn(420f, GH - 80f)
        moveX *= 0.84f; moveY *= 0.84f
        fireT -= dt
        if (fireT <= 0f) {
            val spread = if (weapon >= 2) 0.13f else 0f
            bullets.add(TBullet(px, py - 34f, 0f, -850f, true))
            if (weapon >= 2) {
                bullets.add(TBullet(px, py - 34f, -spread * 850f, -760f, true))
                bullets.add(TBullet(px, py - 34f, spread * 850f, -760f, true))
            }
            fireT = if (weapon >= 3) 0.22f else 0.42f
        }
        spawnT -= dt
        val bossLevel = level % 5 == 0
        if (spawnT <= 0f && !bossLevel && kills < target) {
            enemies.add(TEnemy(Random.nextFloat() * 1500f + 210f, -60f, 1 + level / 4, 90f + level * 8f))
            spawnT = max(0.45f, 1.45f - level * 0.055f)
        }
        if (bossLevel && boss == null && enemies.isEmpty()) {
            boss = TEnemy(GW / 2f, 145f, 24 + level * 4, 42f + level * 2f, true)
            stageBanner = 3f
            sh.sfx.play(Snd.ALERT)
        }
        val b = boss
        if (b != null) {
            b.x += kotlin.math.sin(System.nanoTime() / 1_000_000_000.0).toFloat() * b.speed * dt
            b.x = b.x.coerceIn(300f, GW - 300f)
            b.fire -= dt
            if (b.fire <= 0f) {
                bullets.add(TBullet(b.x, b.y + 65f, (px - b.x) * 0.22f, 420f, false))
                b.fire = 1.05f
            }
        }
        for (e in enemies) {
            val dx = px - e.x; val dy = py - e.y
            val d = max(1f, kotlin.math.sqrt(dx*dx + dy*dy))
            e.x += dx / d * e.speed * dt
            e.y += dy / d * e.speed * dt
        }
        for (i in bullets.indices.reversed()) {
            val q = bullets[i]
            q.x += q.vx * dt; q.y += q.vy * dt
            if (q.y < -100 || q.y > GH + 100 || q.x < -100 || q.x > GW + 100) { bullets.removeAt(i); continue }
            if (q.friendly) {
                val hit = enemies.firstOrNull { abs(it.x-q.x)<48 && abs(it.y-q.y)<48 }
                val bossHit = boss?.takeIf { abs(it.x-q.x)<125 && abs(it.y-q.y)<90 }
                if (hit != null) { hit.hp--; bullets.removeAt(i); if (hit.hp <= 0) { enemies.remove(hit); kills++; registerKill(hit.x,hit.y,100,Pal.RED) } }
                else if (bossHit != null) { bossHit.hp--; bullets.removeAt(i); if (bossHit.hp <= 0) { boss = null; kills = target; registerKill(bossHit.x,bossHit.y,2500,Pal.AMBER); Economy.unlock(sh.context, "tank_boss") } }
            } else if (abs(q.x-px)<35 && abs(q.y-py)<35) {
                bullets.removeAt(i)
                if (shield <= 0 && inv <= 0) { lives--; inv = 1.4f; sh.addShake(0.22f); if (lives <= 0) over = true }
            }
        }
        for (e in enemies.toList()) {
            if (abs(e.x-px)<65 && abs(e.y-py)<65 && shield <= 0 && inv <= 0) {
                enemies.remove(e); lives--; inv = 1.4f
                if (lives <= 0) over = true
            }
        }
        if (!bossLevel && kills >= target && enemies.isEmpty()) nextLevel()
        if (bossLevel && boss == null && kills >= target) nextLevel()
        upgradeT += dt
        if (upgradeT > 18f) { upgradeT = 0f; weapon = min(3, weapon + 1); banner("ОРУЖИЕ УЛУЧШЕНО", "Уровень оружия $weapon", Pal.CYAN); addScore(200) }
    }

    private fun nextLevel() {
        level++; kills = 0; target = 7 + level * 2; spawnT = 1.4f
        addScore(400 + level * 80); stageBanner = 3f
        if (level % 5 == 0) banner("БОСС ПРИБЛИЖАЕТСЯ", "Уровень $level", Pal.RED)
        else banner("УРОВЕНЬ $level", "Волна противников", Pal.ACCENT)
        Economy.progress(sh.context, 150, 30)
    }

    override fun draw(c: Canvas) {
        c.drawColor(0xFF101B2A.toInt())
        for (i in 0..12) c.gRBox(i*160f, 0f, 2f, GH, 0f, 0x182B4668)
        for (i in 0..7) c.gRBox(0f, i*150f, GW, 2f, 0f, 0x182B4668)
        c.gRBox(60f, 65f, 440f, 94f, 22f, 0xCC08111F.toInt())
        c.gLabel("TANK BATTLE", 88f, 126f, 34f, Pal.CYAN, Paint.Align.LEFT)
        c.gLabel("УРОВЕНЬ $level", 570f, 120f, 34f, Pal.TEXT, Paint.Align.LEFT)
        c.gLabel("ОЧКИ $score", 850f, 120f, 30f, Pal.AMBER, Paint.Align.LEFT)
        c.gLabel("ЖИЗНИ $lives   •   БОМБЫ $bombs", 1250f, 120f, 28f, Pal.TEXT, Paint.Align.LEFT)
        // player tank
        c.gRBox(px-42, py-34, 84f, 68f, 14f, if (inv > 0 && (inv*10).toInt()%2==0) Pal.MUTED else Pal.ACCENT)
        c.gRBox(px-10, py-55, 20f, 44f, 8f, Pal.TEXT)
        c.gRBox(px-34, py-44, 12f, 88f, 5f, 0xFF26374D.toInt())
        c.gRBox(px+22, py-44, 12f, 88f, 5f, 0xFF26374D.toInt())
        if (shield > 0) c.gRing(px,py,58f,Pal.CYAN,5f)
        enemies.forEach { e -> c.gRBox(e.x-34,e.y-28,68f,56f,10f,0xFFFF5252.toInt()); c.gRBox(e.x-8,e.y-42,16f,32f,5f,0xFFFFB300.toInt()) }
        boss?.let { e ->
            c.gRBox(e.x-150,e.y-72,300f,144f,24f,0xFF7A2438.toInt())
            c.gRBox(e.x-18,e.y-115,36f,100f,10f,Pal.AMBER)
            c.gRBox(560f,260f,800f,18f,8f,0xFF45202A.toInt())
            c.gRBox(560f,260f,800f*(e.hp.toFloat()/e.maxHp.coerceAtLeast(1)),18f,8f,Pal.RED)
            c.gLabel("БОСС • ${e.hp} HP",960f,240f,30f,Pal.TEXT)
        }
        bullets.forEach { q -> c.gDisc(q.x,q.y, if(q.friendly) 11f else 14f, if(q.friendly) Pal.CYAN else Pal.RED) }
        if (stageBanner > 0) c.gLabel(if(level%5==0) "БОСС-УРОВЕНЬ" else "НОВЫЙ УРОВЕНЬ",960f,340f,54f,Pal.AMBER)
        drawCommon(c)
    }
}

package com.example.tvarcade

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * TV Arcade 2.0 — native Android TV launcher shell.
 * Keeps the existing game Activities intact; this screen only replaces the old menu.
 * Built with platform Views to avoid adding a Compose dependency to the existing project.
 */
class MenuActivity : Activity() {
    private val bg = Color.rgb(7, 10, 19)
    private val panel = Color.rgb(17, 24, 40)
    private val panel2 = Color.rgb(24, 34, 56)
    private val muted = Color.rgb(151, 164, 190)
    private val green = Color.rgb(0, 230, 118)
    private val cyan = Color.rgb(0, 210, 240)
    private val purple = Color.rgb(165, 112, 255)
    private lateinit var pageTitle: TextView
    private lateinit var pageSubtitle: TextView
    private lateinit var content: LinearLayout
    private lateinit var sidebarItems: List<TextView>
    private var selectedSection = 0

    private data class Game(
        val title: String,
        val genre: String,
        val description: String,
        val accent: Int,
        val controls: String,
        val activity: Class<out Activity>
    )

    private val games by lazy {
        listOf(
            Game("TANK BATTLE", "TANK CAMPAIGN", "Танковая кампания: уровни, улучшения и боссы.", 0xFFFFB300.toInt(), "Стрелки — движение · OK — бомба", TankActivity::class.java),
            Game("КОСМОС", "SPACE SHOOTER", "Космическая битва за выживание.\nСобирай бонусы и побеждай боссов.", cyan,
                "Стрелки — движение · OK — бомба", MainActivity::class.java),
            Game("ГЛУБИНА", "UNDERWATER ACTION", "Опасные глубины, морские противники\nи мощные глубинные заряды.", 0xFF398BFF.toInt(),
                "Стрелки — плавание · OK — бомба", SeaActivity::class.java),
            Game("НЕОН-АРЕНА", "ARENA SHOOTER", "Динамичный бой на арене.\nВыживай среди волн противников.", purple,
                "Стрелки — движение · OK — импульс", ArenaActivity::class.java)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        setContentView(buildRoot())
        sidebarItems.firstOrNull()?.requestFocus()
    }

    private fun buildRoot(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(bg)
            isFocusable = true
        }
        val sidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(28), dp(18), dp(24))
            background = gradient(0xFF10182A.toInt(), 0xFF0B1120.toInt(), 0)
        }
        sidebar.layoutParams = LinearLayout.LayoutParams(dp(236), ViewGroup.LayoutParams.MATCH_PARENT)

        val brand = TextView(this).apply {
            text = "TV\nARCADE"
            textSize = 27f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            letterSpacing = 0.08f
            setLineSpacing(dp(-2).toFloat(), 1f)
            setPadding(dp(10), dp(6), 0, dp(8))
        }
        sidebar.addView(brand, LinearLayout.LayoutParams(-1, dp(92)))
        val tagline = label("YOUR TV. YOUR ARCADE.", 9f, muted, true).apply {
            setPadding(dp(10), 0, 0, dp(30))
        }
        sidebar.addView(tagline)

        val names = listOf("Главная", "Все игры", "Избранное", "Достижения", "Профиль", "Магазин", "Настройки")
        val icons = listOf("⌂", "▦", "☆", "♛", "◉", "🛒", "⚙")
        val navViews = names.mapIndexed { index, name ->
            val item = navItem(icons[index], name, index == 0)
            item.setOnClickListener { selectSection(index) }
            sidebar.addView(item, LinearLayout.LayoutParams(-1, dp(58)).apply { bottomMargin = dp(7) })
            item
        }
        sidebarItems = navViews
        val spacer = View(this)
        sidebar.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        sidebar.addView(label("TV ARCADE 2.0  •  BETA", 9f, 0xFF65738D.toInt(), true).apply {
            setPadding(dp(10), dp(10), 0, 0)
        })
        root.addView(sidebar)

        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(34), dp(24), dp(38), dp(24))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleStack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageTitle = label("Добро пожаловать", 25f, Color.WHITE, true)
        pageSubtitle = label("Выбери игру и начинай приключение", 12f, muted)
        titleStack.addView(pageTitle)
        titleStack.addView(pageSubtitle)
        top.addView(titleStack, LinearLayout.LayoutParams(0, -2, 1f))
        val status = pill("●  ЛОКАЛЬНЫЙ ПРОФИЛЬ", green)
        top.addView(status)
        main.addView(top, LinearLayout.LayoutParams(-1, dp(58)))

        val scroller = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setVerticalScrollBarEnabled(false)
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(24))
        }
        scroller.addView(content)
        main.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(main, LinearLayout.LayoutParams(0, -1, 1f))
        showHome()
        return root
    }

    private fun selectSection(index: Int) {
        selectedSection = index
        sidebarItems.forEachIndexed { i, v ->
            v.background = navBackground(i == index)
            v.setTextColor(if (i == index) Color.WHITE else muted)
        }
        when (index) {
            0 -> showHome()
            1 -> showLibrary()
            2 -> showInfo("Избранное", "Избранные игры", "Система избранного будет подключена вместе с каталогом игр на следующем этапе.")
            3 -> showAchievements()
            4 -> showProfile()
            5 -> showShop()
            6 -> showInfo("Настройки", "Настройки платформы", "Управление, звук, оформление и параметры отображения.")
        }
    }

    private fun showHome() {
        pageTitle.text = "Добро пожаловать"
        pageSubtitle.text = "Твоя игровая территория начинается здесь"
        content.removeAllViews()
        content.addView(heroCard())
        sectionHeading("ТВОИ ИГРЫ", "${games.size} ДОСТУПНО")
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        games.forEachIndexed { i, game ->
            row.addView(gameCard(game, i), LinearLayout.LayoutParams(0, dp(190), 1f).apply {
                if (i > 0) marginStart = dp(14)
            })
        }
        content.addView(row)
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = rounded(0xFF10192A.toInt(), 18)
        }
        footer.addView(label("ПОДСКАЗКА", 10f, green, true))
        footer.addView(label("  Используй стрелки для навигации и OK для выбора", 12f, muted))
        content.addView(footer, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(18) })
    }

    private fun showLibrary(favoritesOnly: Boolean = false) {
        pageTitle.text = if (favoritesOnly) "Избранное" else "Библиотека игр"
        pageSubtitle.text = if (favoritesOnly) "Твои любимые игры" else "Выбирай приключение по настроению"
        content.removeAllViews()
        sectionHeading(if (favoritesOnly) "ИЗБРАННЫЕ ИГРЫ" else "ВСЕ ИГРЫ", "NATIVE ARCADE")
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        games.forEachIndexed { i, game ->
            row.addView(gameCard(game, i), LinearLayout.LayoutParams(0, dp(210), 1f).apply {
                if (i > 0) marginStart = dp(14)
            })
        }
        content.addView(row)
        content.addView(label("Новые игры будут появляться здесь автоматически после добавления в каталог.", 12f, muted).apply {
            setPadding(dp(4), dp(20), 0, 0)
        })
    }

    private fun showInfo(title: String, heading: String, description: String) {
        pageTitle.text = title
        pageSubtitle.text = "TV ARCADE PLATFORM"
        content.removeAllViews()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(34), dp(28), dp(34), dp(28))
            background = rounded(panel, 24)
        }
        card.addView(label(heading, 23f, Color.WHITE, true))
        card.addView(label(description, 14f, muted).apply { setPadding(0, dp(12), 0, 0) })
        content.addView(card, LinearLayout.LayoutParams(-1, dp(210)))
    }

    private fun showProfile() {
        pageTitle.text = "Профиль игрока"
        pageSubtitle.text = "Общий прогресс во всех играх"
        content.removeAllViews()
        val xp = Economy.xp(this)
        val lv = Economy.level(this)
        sectionHeading("УРОВЕНЬ $lv", "${Economy.coins(this)} МОНЕТ")
        content.addView(infoCard("⭐  $xp XP", "Опыт начисляется за завершённые игровые сессии. Монеты можно тратить в магазине."))
        content.addView(infoCard("🎖  Прогресс", "TANK BATTLE — кампания с боссами и постоянными улучшениями."))
    }

    private fun showAchievements() {
        pageTitle.text = "Достижения"
        pageSubtitle.text = "Награды за игровые успехи"
        content.removeAllViews()
        val items = listOf(
            "score_1000" to "Первые успехи — набрать 1 000 очков за игру",
            "score_5000" to "Мастер аркады — набрать 5 000 очков за игру",
            "tank_boss" to "Охотник на боссов — победить босса в TANK BATTLE"
        )
        items.forEach { (id, desc) ->
            content.addView(infoCard(if (Economy.has(this,id)) "🏆  $desc" else "🔒  $desc",
                if (Economy.has(this,id)) "ДОСТИЖЕНИЕ ПОЛУЧЕНО" else "Ещё не получено"))
        }
    }

    private fun showShop() {
        pageTitle.text = "Магазин"
        pageSubtitle.text = "Особые постоянные улучшения для каждой игры. Купленные предметы действуют в каждом новом раунде."
        content.removeAllViews()
        sectionHeading("ТВОЙ БАЛАНС", "${Economy.coins(this)} МОНЕТ")

        data class Goods(val id: String, val name: String, val desc: String, val cost: Int)
        fun group(title: String, subtitle: String, goods: List<Goods>) {
            content.addView(label(title, 15f, cyan, true).apply { setPadding(0, dp(18), 0, dp(4)) })
            content.addView(label(subtitle, 11f, muted).apply { setPadding(0, 0, 0, dp(10)) })
            goods.forEach { item ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(18), dp(12), dp(18), dp(12)); background = rounded(panel, 16)
                }
                val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                col.addView(label(item.name, 16f, Color.WHITE, true))
                col.addView(label(item.desc, 11f, muted))
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                val owned = Economy.owned(this, item.id)
                val buy = actionButton(if (owned) "КУПЛЕНО ✓" else "${item.cost} ◈", if (owned) muted else green, !owned).apply {
                    isEnabled = !owned
                    setOnClickListener {
                        if (Economy.buy(this@MenuActivity, item.id, item.cost)) showShop()
                        else showInfo("Магазин", "Недостаточно монет", "Нужно ${item.cost} монет. Сыграй ещё несколько раундов.")
                    }
                }
                row.addView(buy, LinearLayout.LayoutParams(dp(142), dp(48)))
                content.addView(row, LinearLayout.LayoutParams(-1, dp(82)).apply { bottomMargin = dp(8) })
            }
        }
        group("🚀 КОСМОС", "Технологии звездолёта", listOf(
            Goods("space_life", "Аварийный модуль", "+1 жизнь в начале каждой игры", 180),
            Goods("space_bomb", "Тяжёлый боезапас", "+1 бомба в начале каждой игры", 220),
            Goods("space_shield", "Энергетический щит", "Щит на 8 секунд в начале раунда", 300),
            Goods("space_drone", "Боевой дрон", "Дрон прикрывает корабль первые 20 секунд", 420)
        ))
        group("🌊 ГЛУБИНА", "Снаряжение подводного аппарата", listOf(
            Goods("sea_life", "Запас кислорода", "+1 жизнь в начале каждой игры", 180),
            Goods("sea_bomb", "Глубинный заряд", "+1 бомба в начале каждой игры", 220),
            Goods("sea_shield", "Защитный купол", "Щит на 10 секунд в начале раунда", 300),
            Goods("sea_weapon", "Усиленная торпеда", "Оружие сразу второго уровня", 350),
            Goods("sea_rapid", "Турбозаряд", "Скорострельность на первые 12 секунд", 380)
        ))
        group("⚡ НЕОН-АРЕНА", "Боевые импланты арены", listOf(
            Goods("arena_life", "Резервный контур", "+1 жизнь в начале каждой игры", 180),
            Goods("arena_bomb", "Импульсный заряд", "+1 бомба в начале каждой игры", 220),
            Goods("arena_shield", "Неон-барьер", "Щит на 10 секунд в начале раунда", 300),
            Goods("arena_weapon", "Усилитель ядра", "Оружие сразу второго уровня", 350),
            Goods("arena_rapid", "Разгон реактора", "Скорострельность на первые 12 секунд", 380)
        ))
        group("🎁 ОБЩИЕ УЛУЧШЕНИЯ", "Работают во всех играх", listOf(
            Goods("coin_boost", "Монетный бонус", "+20% монет за игровые сессии", 250)
        ))
        content.addView(label("Все покупки сохраняются в локальном профиле и не сбрасываются после выхода из приложения.", 11f, muted).apply { setPadding(0, dp(12), 0, dp(20)) })
    }

    private fun infoCard(title: String, desc: String): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22),dp(18),dp(22),dp(18))
            background = rounded(panel,18)
        }
        card.addView(label(title,17f,Color.WHITE,true))
        card.addView(label(desc,12f,muted).apply { setPadding(0,dp(8),0,0) })
        return card.also { it.layoutParams = LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) } }
    }

    private fun heroCard(): View {
        val frame = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF142D4B.toInt(), 0xFF20234B.toInt(), 0xFF321B50.toInt())).apply { cornerRadius = dp(24).toFloat() }
            setPadding(dp(30), dp(22), dp(30), dp(22))
            minimumHeight = dp(238)
        }
        val copy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        copy.addView(pill("FEATURED GAME", 0xFFFFB300.toInt()))
        copy.addView(label("TANK BATTLE", 31f, Color.WHITE, true).apply { setPadding(0, dp(12), 0, dp(3)) })
        copy.addView(label("Танковая кампания · Уровни · Боссы · Улучшения", 13f, 0xFFD0D9EB.toInt()))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val play = actionButton("▶  ИГРАТЬ", green, true).apply { setOnClickListener { launch(TankActivity::class.java) } }
        actions.addView(play, LinearLayout.LayoutParams(dp(164), dp(48)).apply { topMargin = dp(18) })
        actions.addView(label("  СТРЕЛКИ  •  OK", 10f, 0xFFB7C7E2.toInt()).apply { setPadding(dp(12), dp(20), 0, 0) })
        copy.addView(actions)
        frame.addView(copy, FrameLayout.LayoutParams(dp(650), -1, Gravity.START or Gravity.CENTER_VERTICAL))
        val art = label("✦", 118f, 0x4435E9FF.toInt(), true).apply { gravity = Gravity.CENTER }
        frame.addView(art, FrameLayout.LayoutParams(dp(250), -1, Gravity.END or Gravity.CENTER_VERTICAL))
        return frame
    }

    private fun gameCard(game: Game, index: Int): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isClickable = true
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = cardBackground(game.accent)
            setOnClickListener { launch(game.activity) }
            setOnFocusChangeListener { v, focused -> v.scaleX = if (focused) 1.035f else 1f; v.scaleY = if (focused) 1.035f else 1f }
        }
        val art = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(withAlpha(game.accent, 105), 0xFF111A2B.toInt())).apply { cornerRadius = dp(13).toFloat() }
        }
        val symbol = when (index) { 0 -> "✦"; 1 -> "≈"; else -> "◇" }
        art.addView(label(symbol, 54f, game.accent, true).apply { gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-1, -1))
        card.addView(art, LinearLayout.LayoutParams(-1, 0, 1f))
        card.addView(label(game.title, 16f, Color.WHITE, true).apply { setPadding(0, dp(12), 0, dp(2)) })
        card.addView(label(game.genre, 9f, game.accent, true))
        card.addView(label("ОТКРЫТЬ  →", 9f, muted, true).apply { setPadding(0, dp(10), 0, 0) })
        return card
    }

    private fun sectionHeading(title: String, trailing: String) {
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(label(title, 11f, muted, true), LinearLayout.LayoutParams(0, dp(42), 1f))
        line.addView(label(trailing, 9f, green, true))
        content.addView(line, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })
    }

    private fun navItem(icon: String, title: String, active: Boolean): TextView = TextView(this).apply {
        text = "$icon    $title"
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(8), 0)
        isFocusable = true
        isClickable = true
        setTextColor(if (active) Color.WHITE else muted)
        background = navBackground(active)
        setOnFocusChangeListener { v, focused ->
            if (focused) {
                v.background = navBackground(true)
                setTextColor(Color.WHITE)
            } else if (selectedSection != sidebarItems.indexOf(v)) {
                v.background = navBackground(false)
                setTextColor(muted)
            }
        }
    }

    private fun navBackground(active: Boolean) = rounded(
        if (active) 0xFF1C3040.toInt() else Color.TRANSPARENT, 13,
        if (active) green else 0x00000000, if (active) dp(2) else 0
    )

    private fun cardBackground(accent: Int): StateListDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), rounded(0xFF24334D.toInt(), 18, accent, dp(3)))
        addState(intArrayOf(), rounded(panel, 18, 0xFF27334A.toInt(), dp(1)))
    }

    private fun actionButton(textValue: String, accent: Int, filled: Boolean): TextView = TextView(this).apply {
        text = textValue
        textSize = 12f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        isFocusable = true
        isClickable = true
        setTextColor(if (filled) Color.rgb(4, 20, 18) else Color.WHITE)
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), rounded(Color.WHITE, 14, accent, dp(3)))
            addState(intArrayOf(), rounded(if (filled) accent else panel2, 14, accent, dp(1)))
        }
    }

    private fun pill(textValue: String, color: Int): TextView = label(textValue, 9f, color, true).apply {
        setPadding(dp(11), dp(7), dp(11), dp(7))
        background = rounded(0x33202E48, 20, 0x334C668A, dp(1))
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        includeFontPadding = true
    }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int = 0, strokeWidth: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }

    private fun gradient(start: Int, end: Int, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)
    ).apply { cornerRadius = dp(radius).toFloat() }

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun launch(target: Class<out Activity>) {
        startActivity(Intent(this, target))
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (selectedSection != 0) {
                selectSection(0)
                sidebarItems.firstOrNull()?.requestFocus()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

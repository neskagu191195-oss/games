package com.example.tvarcade

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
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
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * КОСМОС: нативная версия (без WebView), только космический шутер.
 *
 * Вся графика рисуется в виртуальных координатах 1920x1080 и масштабируется под экран.
 * Внутреннее разрешение отрисовки задают RENDER_W / RENDER_H (сейчас 1920x1080,
 * телевизор сам растягивает картинку на 4K).
 *
 * Управление:  стрелки — полёт, огонь автоматический, OK — бомба, Назад — пауза.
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
private const val S_SHOOT = 2
private const val S_BOOM = 3
private const val S_OVER = 4
private const val S_POWER = 5
private const val S_HIT = 6
private const val S_SCORE = 7
private const val S_BOMB = 8
private const val S_LASER = 9
private const val S_MISSILE = 10
private const val S_ALERT = 11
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
private val C_DARK = 0xFF05080D.toInt()

private val ENEMY_COLORS = intArrayOf(C_RED, C_AMBER, C_YELLOW, C_ACCENT, C_CYAN, C_PURPLE)

// ---------------------------------------------------------------- оружие и бонусы
private const val W_BLASTER = 0
private const val W_SPREAD = 1
private const val W_LASER = 2
private const val W_MISSILE = 3
private const val P_SHIELD = 4
private const val P_LIFE = 5
private const val P_BOMB = 6
private const val P_RAPID = 7
private const val P_X2 = 8
private const val P_DRONE = 9
private const val P_MEGA = 10
private const val P_MAGNET = 11
private const val MAX_LIVES = 7

private val W_NAMES = arrayOf("Бластер", "Веер", "Лазер", "Ракеты")
private val W_COLORS = intArrayOf(C_CYAN, C_AMBER, C_PURPLE, C_RED)
private val FIRE_INT = floatArrayOf(0.17f, 0.27f, 0.13f, 0.45f)

private val P_NAMES = arrayOf(
    "Бластер", "Веер", "Лазер", "Ракеты", "Щит", "Жизнь", "Бомба",
    "Скорострельность", "Очки x2", "Дроны", "Мега-граната", "Магнит"
)
private val P_LET = arrayOf("Б", "В", "Л", "Р", "Щ", "+", "БМ", ">>", "x2", "Д", "М", "Мг")
private val P_DESC = arrayOf(
    "Классика, до 3 стволов",
    "Веер пуль, до 7 лучей",
    "Пробивает всех врагов",
    "Самонаведение и взрыв",
    "Защита на 8 секунд",
    "Ещё одна жизнь",
    "OK — очищает экран",
    "Быстрый огонь 10 сек",
    "Двойные очки 12 сек",
    "Два помощника 14 сек",
    "OK — огромный взрыв",
    "Притягивает бонусы"
)
private val P_COLORS = intArrayOf(
    C_CYAN, C_AMBER, C_PURPLE, C_RED,
    0xFF4FC3F7.toInt(), C_ACCENT, C_YELLOW, C_PINK, 0xFFFF9100.toInt(), 0xFF69F0AE.toInt(),
    0xFFFF6E40.toInt(), 0xFFE040FB.toInt()
)
private val P_WEIGHTS = intArrayOf(8, 8, 8, 8, 11, 6, 9, 9, 8, 9, 6, 10)
private const val P_WEIGHT_SUM = 100

// ---------------------------------------------------------------- сложность (0 лёгкая, 1 средняя, 2 сложная)
private val D_NAMES = arrayOf("Лёгкая", "Средняя", "Сложная")
private val D_BTN = arrayOf("Сложность: Лёгкая", "Сложность: Средняя", "Сложность: Сложная")
private val D_COLORS = intArrayOf(C_ACCENT, C_AMBER, C_RED)
private val D_LIVES = intArrayOf(6, 4, 3)
private val D_BOMBS = intArrayOf(2, 1, 1)
private val D_BSPEED = floatArrayOf(0.6f, 0.8f, 1f)
private val D_SHOOT = floatArrayOf(2.2f, 1.4f, 1f)
private val D_AIMED = floatArrayOf(0f, 0.15f, 0.3f)
private val D_FORM = floatArrayOf(0.55f, 0.8f, 1f)
private val D_DROP = floatArrayOf(1.8f, 1.2f, 1f)
private val D_DIVE_WAVE = intArrayOf(4, 3, 2)
private val D_DIVE_MUL = floatArrayOf(2.5f, 1.5f, 1f)
private val D_AST_WAVE = intArrayOf(3, 3, 2)
private val D_AST_MUL = floatArrayOf(2.2f, 1.5f, 1f)
private val D_AST_SPEED = floatArrayOf(0.7f, 0.85f, 1f)
private val D_BOSS_HP = floatArrayOf(0.6f, 0.85f, 1.1f)
private val D_BOSS_FIRE = floatArrayOf(1.8f, 1.3f, 1f)
private val D_BOSS_SPEED = floatArrayOf(0.75f, 1f, 1.25f)
private val D_INV = floatArrayOf(3.5f, 2.6f, 2f)
private val D_HIT = floatArrayOf(0.7f, 0.85f, 1f)
private val D_ROWS = intArrayOf(4, 5, 6)
private val D_HPDIV = intArrayOf(8, 4, 3)
private val D_DROPY = floatArrayOf(18f, 24f, 28f)
private val D_LIFESTEP = intArrayOf(1500, 2500, 4000)
private val D_LIFE_WAVE = intArrayOf(2, 3, 5)

private val SHAPE_NAMES = arrayOf("Строй", "Клин", "Шахматы", "Рамка", "Пирамида")
private val ENTRY_NAMES = arrayOf("Клещи", "Четыре угла", "Водопад", "Змейка", "Фонтан", "Встречные ряды")

// ---------------------------------------------------------------- улучшения (выбираются после боссов)
private const val PK_N = 11
private val PK_NAMES = arrayOf(
    "Усиленные пушки", "Форсаж", "Двигатели", "Охотник за удачей", "Броня", "Арсенал",
    "Стартовый щит", "Верные дроны", "Ударная волна", "Магнитное поле", "Вампиризм"
)
private val PK_GLYPH = arrayOf("УР", "ФО", "ДВ", "Уд", "+", "БМ", "Щ", "Д", "УВ", "Мг", "Вп")
private val PK_MAX = intArrayOf(3, 3, 3, 3, 3, 9, 3, 2, 2, 2, 2)
private val PK_DESC = arrayOf(
    arrayOf("Пули бьют сильнее:", "+25% урона за уровень"),
    arrayOf("Корабль стреляет чаще:", "пауза меньше на 10%"),
    arrayOf("Корабль быстрее летает:", "+12% за уровень"),
    arrayOf("Из врагов чаще", "выпадают бонусы"),
    arrayOf("+1 жизнь и дольше", "неуязвимость после удара"),
    arrayOf("+1 бомба и", "+1 мега-граната"),
    arrayOf("В начале каждого уровня", "включается щит"),
    arrayOf("Два дрона-помощника", "летят с тобой всегда"),
    arrayOf("При попадании взрыв", "сметает пули и врагов"),
    arrayOf("Бонусы сами", "тянутся к кораблю"),
    arrayOf("Сбитые враги копят заряд,", "полный даёт +1 жизнь")
)
private val PK_COLORS = intArrayOf(
    C_RED, C_PINK, C_CYAN, C_AMBER, C_ACCENT, C_YELLOW,
    0xFF4FC3F7.toInt(), 0xFF69F0AE.toInt(), C_PURPLE, 0xFFE040FB.toInt(), 0xFFFF6E40.toInt()
)
private val LV_STR = arrayOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9")
private val COMBO_STR = arrayOf("", "КОМБО x1", "КОМБО x2", "КОМБО x3", "КОМБО x4", "КОМБО x5")

// ---------------------------------------------------------------- рисование
private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
private val starP = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
private val pathA = Path()

// ---------------------------------------------------------------- спрайты (картинки из res/drawable-nodpi)

private object Sprites {
    lateinit var player: Bitmap
    // листы анимации боссов: индекс = индекс в BOSSES (0-9 большие боссы, 10-18 бывшие большие (теперь промежуточные), 19-27 прежние мини-боссы)
    private val BOSS_RES = intArrayOf(
        R.drawable.boss_octopus, R.drawable.boss_vacspider, R.drawable.boss_crab, R.drawable.boss_bubble,
        R.drawable.boss_eyebird, R.drawable.boss_mantis, R.drawable.boss_skelmouse, R.drawable.boss_umbrella,
        R.drawable.boss_firefly, R.drawable.boss_gorynych,
        R.drawable.boss_viper, R.drawable.boss_karatel, R.drawable.boss_sentinel, R.drawable.boss_inferno,
        R.drawable.boss_toxin, R.drawable.boss_queen, R.drawable.boss_titan, R.drawable.boss_palach,
        R.drawable.boss_overlord,
        R.drawable.mini_hawk, R.drawable.mini_stinger, R.drawable.mini_reaper, R.drawable.mini_needle,
        R.drawable.mini_lancer, R.drawable.mini_ghost, R.drawable.mini_phoenix, R.drawable.mini_bastion,
        R.drawable.mini_thunder
    )
    // колонок в листе (рядов всегда 2): у БАСТИОНА 4x2 = 8 кадров, у остальных 5x2 = 10 кадров
    private val BOSS_COLS = intArrayOf(
        5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
        5, 5, 5, 5, 5, 5, 5, 5, 5,
        5, 5, 5, 5, 5, 5, 5, 4, 5
    )
    private val bossCache = LinkedHashMap<Int, Array<Bitmap>>()
    lateinit var sets: Array<Array<Bitmap>> // наборы кораблей для рядов обычных волн
    lateinit var bg: Bitmap               // фон: туманность
    lateinit var ufo: Bitmap
    lateinit var enemies: Array<Bitmap>   // 0 красный (верхние ряды), 1 фиолетовый, 2 зелёный
    lateinit var expl: Array<Bitmap>      // 6 кадров взрыва
    lateinit var muzzle: Array<Bitmap>    // листы вспышек выстрела 4x2 кадра: синий, оранжевый, зелёный, фиолетовый, красный, янтарный
    lateinit var asteroids: Array<Bitmap> // 4 вида астероидов
    lateinit var pickups: Array<Bitmap>   // иконки бонусов, индекс = тип бонуса (P_* / W_*)
    private var loaded = false

    private fun bmp(ctx: Context, id: Int): Bitmap {
        val o = BitmapFactory.Options()
        o.inScaled = false
        return BitmapFactory.decodeResource(ctx.resources, id, o)
    }

    /**
     * Кадры анимации босса idx (лист режется на кадры). Листы тяжёлые, поэтому грузятся по требованию
     * и в памяти держатся не больше двух боссов (текущий и заранее загруженный следующий).
     */
    @Synchronized
    fun boss(ctx: Context, idx: Int): Array<Bitmap> {
        bossCache[idx]?.let { return it }
        val sheet = bmp(ctx, BOSS_RES[idx])
        val cols = BOSS_COLS[idx]
        val w = sheet.width / cols
        val h = sheet.height / 2
        val fr = Array(cols * 2) { Bitmap.createBitmap(sheet, (it % cols) * w, (it / cols) * h, w, h) }
        sheet.recycle()
        bossCache[idx] = fr
        while (bossCache.size > 2) {
            val iter = bossCache.keys.iterator()
            iter.next()
            iter.remove()
        }
        return fr
    }

    fun load(ctx: Context) {
        if (loaded) return
        player = bmp(ctx, R.drawable.spr_player)
        ufo = bmp(ctx, R.drawable.spr_ufo)
        enemies = arrayOf(
            bmp(ctx, R.drawable.spr_enemy_red),
            bmp(ctx, R.drawable.spr_enemy_purple),
            bmp(ctx, R.drawable.spr_enemy_green)
        )
        expl = arrayOf(
            bmp(ctx, R.drawable.expl_1), bmp(ctx, R.drawable.expl_2), bmp(ctx, R.drawable.expl_3),
            bmp(ctx, R.drawable.expl_4), bmp(ctx, R.drawable.expl_5), bmp(ctx, R.drawable.expl_6)
        )
        muzzle = arrayOf(
            bmp(ctx, R.drawable.mf_blue), bmp(ctx, R.drawable.mf_orange), bmp(ctx, R.drawable.mf_green),
            bmp(ctx, R.drawable.mf_purple), bmp(ctx, R.drawable.mf_red), bmp(ctx, R.drawable.mf_amber)
        )
        asteroids = arrayOf(
            bmp(ctx, R.drawable.ast_1), bmp(ctx, R.drawable.ast_2),
            bmp(ctx, R.drawable.ast_3), bmp(ctx, R.drawable.ast_4)
        )
        pickups = arrayOf(
            bmp(ctx, R.drawable.pk_00), bmp(ctx, R.drawable.pk_01), bmp(ctx, R.drawable.pk_02),
            bmp(ctx, R.drawable.pk_03), bmp(ctx, R.drawable.pk_04), bmp(ctx, R.drawable.pk_05),
            bmp(ctx, R.drawable.pk_06), bmp(ctx, R.drawable.pk_07), bmp(ctx, R.drawable.pk_08),
            bmp(ctx, R.drawable.pk_09), bmp(ctx, R.drawable.pk_10), bmp(ctx, R.drawable.pk_11)
        )
        val hawk = bmp(ctx, R.drawable.en_hawk)
        val reaper = bmp(ctx, R.drawable.en_reaper)
        val ghost = bmp(ctx, R.drawable.en_ghost)
        val thunder = bmp(ctx, R.drawable.en_thunder)
        val lord = bmp(ctx, R.drawable.en_lord)
        sets = arrayOf(
            enemies,
            arrayOf(lord, ghost, hawk),
            arrayOf(thunder, reaper, ghost)
        )
        val o = BitmapFactory.Options()
        o.inScaled = false
        o.inPreferredConfig = Bitmap.Config.RGB_565
        bg = BitmapFactory.decodeResource(ctx.resources, R.drawable.bg_nebula, o)
        loaded = true
    }
}

private val spriteP = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
private val dstR = RectF()

// ---- вспышки выстрелов боссов (листы mf_*.png, 4 x 2 кадра: 4 кадра огня + 4 кадра дыма)
// какой лист у какого босса, порядок как в BOSSES:
// ОСЬМИНОЖКА, ПАУЧОК ПЫЛЕСОСИК, КРАБ ЩИПАКА, БУЛЬ-БУЛЬ, ПЕРНАТЫЙ ГЛАЗАСТИК, БОГОМОЛ, МЫШКА СКЕЛЕТИК, ЗОНТИК, СВЕТЛЯЧОК, ЗМЕЙ ГОРЫНЫЧ,
// ГАДЮКА, БАГРЯНЕЦ, ЧАСОВОЙ, ПЛАМЕНЬ, ОТРАВА, ВЛАДЫЧИЦА, ГОЛИАФ, ЭКЗЕКУТОР, АДМИРАЛ,
// ЯСТРЕБ, ЖАЛО, ЖНЕЦ, ИГЛА, ЛАНСЕР, ПРИЗРАК, ФЕНИКС, БАСТИОН, ГРОМОВЕРЖЕЦ
private val MUZZLE_SHEET = intArrayOf(
    0, 1, 4, 0, 3, 3, 5, 0, 0, 2,
    2, 4, 0, 1, 2, 3, 5, 1, 4,
    4, 2, 5, 0, 4, 3, 1, 3, 0
)
// время старта каждого кадра (сек): огонь короткий, дым тянется дольше
private val MF_FRAME_T = floatArrayOf(0f, 0.04f, 0.08f, 0.12f, 0.17f, 0.27f, 0.39f, 0.52f)
private const val MF_DUR = 0.66f
private const val MF_CAP = 40
private const val MF_ANCHOR_X = 0.5f      // точка ствола в кадре (доли ширины / высоты кадра)
private const val MF_ANCHOR_Y = 0.212f
private const val MF_SCALE = 0.8f         // пикселей экрана на пиксель листа при size = 1 и боссе шириной 380
private val mfAddP = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
private val mfNormP = Paint(Paint.FILTER_BITMAP_FLAG)
private val mfSrcR = Rect()
private val mfDstR = RectF()
// мягкое свечение НЛО (центр 0,0, радиус 110)
private val ufoGlow = RadialGradient(
    0f, 0f, 110f,
    intArrayOf(0xB000E5FF.toInt(), 0x4400E5FF, 0x00000000),
    floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
)
// позиции сопел на картинке корабля игрока (доли ширины/высоты)
private val ENG_X = floatArrayOf(-0.057f, 0.06f, -0.245f, 0.245f)
private val ENG_Y = floatArrayOf(0.93f, 0.93f, 0.79f, 0.79f)
private val flashWhite = PorterDuffColorFilter(0xB0FFFFFF.toInt(), PorterDuff.Mode.SRC_ATOP)
private val flashRed = PorterDuffColorFilter(0x66FF1744.toInt(), PorterDuff.Mode.SRC_ATOP)

/** Рисует картинку по центру (cx, cy) в рамке w x h. Фильтр цвета — для вспышки при попадании. */
private fun Canvas.sprite(
    b: Bitmap, cx: Float, cy: Float, w: Float, h: Float,
    alpha: Float = 1f, filter: PorterDuffColorFilter? = null
) {
    dstR.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
    spriteP.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
    spriteP.colorFilter = filter
    drawBitmap(b, null, dstR, spriteP)
    spriteP.colorFilter = null
    spriteP.alpha = 255
}

/** Вписывает картинку в рамку maxW x maxH с сохранением пропорций. */
private fun Canvas.spriteFit(
    b: Bitmap, cx: Float, cy: Float, maxW: Float, maxH: Float,
    alpha: Float = 1f, filter: PorterDuffColorFilter? = null
) {
    val k = min(maxW / b.width, maxH / b.height)
    sprite(b, cx, cy, b.width * k, b.height * k, alpha, filter)
}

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
    rline(x, y, w, 96f, 24f, 0x22FFFFFF, 2f)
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

private fun Canvas.pickupIcon(t: Int, x: Float, y: Float, size: Float = 84f, time: Float = -1f) {
    if (time < 0f) {
        spriteFit(Sprites.pickups[t], x, y, size, size)
        return
    }
    // в игре бонус пульсирует, покачивается и светится цветом своего типа
    val pulse = 0.5f + 0.5f * sin(time * 5f)
    save()
    translate(x, y)
    fillP.shader = null
    fillP.color = alphaOf(P_COLORS[t], 0.10f + 0.10f * pulse)
    drawCircle(0f, 0f, size * (0.62f + 0.08f * pulse), fillP)
    rotate(sin(time * 3f) * 7f)
    val k = 1f + 0.07f * sin(time * 5f)
    spriteFit(Sprites.pickups[t], 0f, 0f, size * k, size * k)
    restore()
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

    fun getInt(key: String, def: Int): Int = prefs.getInt(key, def)

    fun putInt(key: String, v: Int) { prefs.edit().putInt(key, v).apply() }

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
    private val cap = 480
    private val x = FloatArray(cap)
    private val y = FloatArray(cap)
    private val vx = FloatArray(cap)
    private val vy = FloatArray(cap)
    private val life = FloatArray(cap)
    private val decay = FloatArray(cap)
    private val sz = FloatArray(cap)
    private val col = IntArray(cap)
    private var n = 0

    // ---- анимированные взрывы (6 кадров из explosion_frames)
    private val bCap = 48
    private val bx = FloatArray(bCap)
    private val by = FloatArray(bCap)
    private val bt = FloatArray(bCap)     // прогресс 0..1, отрицательный = ещё не начался
    private val bs = FloatArray(bCap)     // ширина в пикселях
    private val br = FloatArray(bCap)     // поворот в градусах
    private var bn = 0
    private val boomDur = 0.55f

    fun clear() { n = 0; bn = 0 }

    /** Взрыв-спрайт с центром в (px, py), шириной size; delay — задержка старта в секундах. */
    fun boom(px: Float, py: Float, size: Float, delay: Float = 0f) {
        if (bn >= bCap) return
        bx[bn] = px; by[bn] = py; bt[bn] = -delay / boomDur; bs[bn] = size
        br[bn] = (Random.nextFloat() - 0.5f) * 70f
        bn++
    }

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
        var k = bn - 1
        while (k >= 0) {
            bt[k] += dt / boomDur
            if (bt[k] >= 1f) {
                bn--
                bx[k] = bx[bn]; by[k] = by[bn]; bt[k] = bt[bn]; bs[k] = bs[bn]; br[k] = br[bn]
            }
            k--
        }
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
        val frames = Sprites.expl
        for (k in 0 until bn) {
            val t = bt[k]
            if (t < 0f) continue
            val fi = min(frames.size - 1, (t * frames.size).toInt())
            val f = frames[fi]
            val w = bs[k] * (0.8f + 0.3f * t)
            val h = w * f.height / f.width
            val a = if (t > 0.8f) (1f - t) / 0.2f else 1f
            c.save()
            c.rotate(br[k], bx[k], by[k])
            c.sprite(f, bx[k], by[k], w, h, a)
            c.restore()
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
        pool = SoundPool.Builder().setMaxStreams(10).setAudioAttributes(attrs).build()
        val defs = arrayOf(
            listOf(Note(520f, 0.04f, 0, 0.35f)),                                           // NAV
            listOf(Note(523f, 0.07f, 3, 0.5f), Note(784f, 0.12f, 3, 0.5f)),                // SELECT
            listOf(Note(900f, 0.07f, 1, 0.16f, 420f)),                                     // SHOOT
            listOf(Note(170f, 0.3f, 4, 0.6f)),                                             // BOOM
            listOf(Note(300f, 0.18f, 2, 0.4f, 200f), Note(220f, 0.18f, 2, 0.4f, 150f), Note(150f, 0.4f, 2, 0.4f, 70f)), // OVER
            listOf(Note(500f, 0.06f, 0, 0.5f), Note(750f, 0.06f, 0, 0.5f), Note(1100f, 0.12f, 0, 0.5f)), // POWER
            listOf(Note(220f, 0.1f, 2, 0.45f, 90f)),                                       // HIT
            listOf(Note(660f, 0.07f, 0, 0.5f), Note(990f, 0.13f, 0, 0.5f)),                // SCORE
            listOf(Note(420f, 0.5f, 2, 0.6f, 40f), Note(110f, 0.5f, 4, 0.7f)),             // BOMB
            listOf(Note(1400f, 0.06f, 2, 0.14f, 700f)),                                    // LASER
            listOf(Note(300f, 0.12f, 4, 0.25f)),                                           // MISSILE
            listOf(Note(440f, 0.14f, 1, 0.3f), Note(330f, 0.14f, 1, 0.3f), Note(440f, 0.14f, 1, 0.3f), Note(330f, 0.14f, 1, 0.3f)) // ALERT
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

// ================================================================ ИГРА: КОСМОС

private const val MAX_PB = 64
private const val MAX_EB = 300
private const val MAX_PU = 8
private const val MAX_DV = 8
private const val MAX_PT = 14
private const val MAX_RG = 10
private const val MAX_AS = 8

// ================================================================ БОССЫ (данные)

private const val PI_F = 3.1415927f

// виды атак
private const val A_FAN = 0       // веер пуль
private const val A_AIMED = 1     // прицельная очередь
private const val A_RING = 2      // кольцо с проходом
private const val A_WALL = 3      // стена шаров с проходом
private const val A_BEAM = 4      // лазерные лучи
private const val A_STREAMS = 5   // потоки пуль из стволов
private const val A_SPIRAL = 6    // вращающаяся спираль
private const val A_HOMING = 7    // самонаводящиеся шары
private const val A_BLINK = 8     // телепорт + кольцо
private const val A_TURRETS = 9   // перекрёстный огонь крыльев
private const val A_VACUUM = 10   // паук: засасывает корабль и пули, затем выплёвывает
private const val A_DARK = 11     // Буль-Буль: гасит свет, оставляя огонёк
private const val A_SLASH = 12    // богомол: диагональный рывок
private const val A_DIVE = 13     // мышка: пикирование и возврат
private const val A_PINCH = 14    // краб: клешни сужают безопасную зону
private const val A_HEADS = 15    // Горыныч: три головы с разными выстрелами

// сколько секунд босс «целится» (мигает/заряжается) перед атакой
private val A_TEL = floatArrayOf(0.7f, 0.65f, 1.0f, 1.15f, 1.2f, 0.8f, 0.9f, 0.75f, 1.0f, 0.6f, 1.25f, 0.9f, 0.85f, 0.75f, 1.0f, 0.8f)
private val A_NAME = arrayOf(
    "ВЕЕР", "ПРИЦЕЛ", "КОЛЬЦО", "СТЕНА: ИЩИ ПРОХОД", "ЛУЧИ",
    "ПУЛЕМЁТЫ", "СПИРАЛЬ", "РОЙ", "ТЕЛЕПОРТ", "ПЕРЕКРЁСТНЫЙ ОГОНЬ",
    "ВСАСЫВАНИЕ", "ТЬМА", "ДИАГОНАЛЬНЫЙ РАЗРЕЗ", "ПИКИРОВАНИЕ", "КЛЕШНИ", "ТРИ ГОЛОВЫ"
)

// виды пуль врагов
private const val EK_STD = 0      // обычная
private const val EK_HOMING = 1   // самонаводящийся шар
private const val EK_ORB = 2      // крупный шар (стена, снайперский выстрел)
private const val EK_BOSS = 3     // пуля босса
private val EK_R = floatArrayOf(1f, 1.2f, 1.6f, 1.25f)

private class BossDef(
    val name: String,
    val tag: String,
    val spr: Int,            // индекс листа анимации (= индекс в BOSSES)
    val w: Float,            // ширина на экране
    val hp0: Int,            // здоровье = hp0 + уровень * hpW
    val hpW: Int,
    val color: Int,          // фирменный цвет (пули, полоска здоровья)
    val hitX: Float,         // половина хитбокса, доля ширины
    val hitY: Float,         // половина хитбокса, доля высоты
    val coreX: Float,        // слабая точка: смещение от центра (доли ширины / высоты)
    val coreY: Float,
    val coreR: Float,        // радиус слабой точки, доля ширины
    val noseY: Float,        // откуда стреляет «носом», доля высоты
    val guns: FloatArray,    // стволы: пары (x, y) в долях ширины / высоты
    val spd: Float,          // скорость качания
    val amp: Float,          // амплитуда качания по X
    val atk: Array<IntArray>, // атаки по фазам
    val hitDY: Float = 0f    // сдвиг хитбокса вниз от центра картинки (вверху у кораблей пламя двигателей), доля высоты
)

// 0-9 — большие боссы (уровни 5, 10, 15...), 10-27 — промежуточные (мини) боссы (уровни 3, 8, 13...);
// спрайт босса i — лист BOSS_RES[i] в Sprites
private const val MINI0 = 10
private const val N_MINI = 18

private val BOSSES = arrayOf(
    // ---- большие боссы (3 фазы); порядок как на уровнях 5, 10, 15, ... (дальше по кругу)
    // 0. ОСЬМИНОЖКА (уровень 5) — первый босс, простые атаки
    BossDef(
        "ОСЬМИНОЖКА", "Небесная медуза", 0, 290.0f, 300, 30, 0xFF4FC3F7.toInt(),
        0.4f, 0.36f, 0.0f, -0.07f, 0.08f, 0.18f,
        floatArrayOf(-0.34f, -0.12f, 0.34f, -0.12f, -0.28f, 0.32f, 0.28f, 0.32f),
        0.6f, 560.0f,
        arrayOf(
            intArrayOf(A_AIMED, A_FAN),
            intArrayOf(A_STREAMS, A_AIMED, A_HOMING, A_FAN),
            intArrayOf(A_STREAMS, A_SPIRAL, A_FAN, A_AIMED, A_HOMING)
        ),
        -0.03f
    ),
    // 1. ПАУЧОК ПЫЛЕСОСИК (уровень 10) — спирали и потоки; слабая точка — чёрная дыра на спине
    BossDef(
        "ПАУЧОК ПЫЛЕСОСИК", "Космический чистильщик", 1, 290.0f, 320, 32, 0xFFFF7043.toInt(),
        0.42f, 0.38f, 0.0f, -0.12f, 0.09f, 0.15f,
        floatArrayOf(-0.36f, 0.3f, 0.36f, 0.3f, -0.06f, 0.08f, 0.06f, 0.08f),
        0.45f, 520.0f,
        arrayOf(
            intArrayOf(A_VACUUM, A_SPIRAL),
            intArrayOf(A_VACUUM, A_STREAMS, A_RING),
            intArrayOf(A_VACUUM, A_SPIRAL, A_WALL)
        ),
        0.0f
    ),
    // 2. КРАБ ЩИПАКА (уровень 15) — турели, лучи и стена
    BossDef(
        "КРАБ ЩИПАКА", "Клешни тьмы", 2, 290.0f, 330, 33, 0xFFFF3B30.toInt(),
        0.42f, 0.36f, 0.0f, 0.07f, 0.08f, 0.22f,
        floatArrayOf(-0.3f, 0.3f, 0.3f, 0.3f, -0.1f, 0.18f, 0.1f, 0.18f),
        0.7f, 580.0f,
        arrayOf(
            intArrayOf(A_PINCH, A_FAN),
            intArrayOf(A_PINCH, A_TURRETS, A_AIMED),
            intArrayOf(A_PINCH, A_WALL, A_TURRETS, A_RING)
        ),
        0.08f
    ),
    // 3. БУЛЬ-БУЛЬ (уровень 20) — быстрый, лучи и стены
    BossDef(
        "БУЛЬ-БУЛЬ", "Глубинный удильщик", 3, 270.0f, 340, 34, 0xFF448AFF.toInt(),
        0.36f, 0.4f, 0.0f, 0.14f, 0.08f, 0.28f,
        floatArrayOf(-0.34f, 0.05f, 0.34f, 0.05f, -0.08f, 0.28f, 0.08f, 0.28f),
        0.75f, 590.0f,
        arrayOf(
            intArrayOf(A_DARK, A_AIMED),
            intArrayOf(A_DARK, A_BEAM, A_FAN),
            intArrayOf(A_DARK, A_WALL, A_BEAM)
        ),
        0.04f
    ),
    // 4. ПЕРНАТЫЙ ГЛАЗАСТИК (уровень 25) — самонаведение и телепорт
    BossDef(
        "ПЕРНАТЫЙ ГЛАЗАСТИК", "Всевидящее око", 4, 290.0f, 350, 35, 0xFFB388FF.toInt(),
        0.4f, 0.34f, 0.0f, -0.1f, 0.09f, 0.28f,
        floatArrayOf(-0.38f, -0.05f, 0.38f, -0.05f, -0.1f, 0.3f, 0.1f, 0.3f),
        0.6f, 580.0f,
        arrayOf(
            intArrayOf(A_HOMING, A_FAN),
            intArrayOf(A_BLINK, A_HOMING, A_FAN),
            intArrayOf(A_BLINK, A_HOMING, A_RING, A_AIMED)
        ),
        0.04f
    ),
    // 5. БОГОМОЛ (уровень 30) — лучи-клинки, самонаведение, спираль
    BossDef(
        "БОГОМОЛ", "Пурпурный жнец", 5, 300.0f, 360, 36, 0xFFE040FB.toInt(),
        0.4f, 0.36f, 0.0f, -0.02f, 0.08f, 0.12f,
        floatArrayOf(-0.32f, 0.18f, 0.32f, 0.18f, -0.1f, 0.32f, 0.1f, 0.32f),
        0.7f, 570.0f,
        arrayOf(
            intArrayOf(A_SLASH, A_AIMED),
            intArrayOf(A_SLASH, A_TURRETS, A_HOMING),
            intArrayOf(A_SLASH, A_SPIRAL, A_RING, A_WALL)
        ),
        0.04f
    ),
    // 6. МЫШКА СКЕЛЕТИК (уровень 35) — рой, спирали и телепорт
    BossDef(
        "МЫШКА СКЕЛЕТИК", "Костяной летун", 6, 300.0f, 370, 37, 0xFFFFD54F.toInt(),
        0.44f, 0.3f, 0.0f, 0.18f, 0.08f, 0.3f,
        floatArrayOf(-0.4f, -0.1f, 0.4f, -0.1f, -0.1f, 0.26f, 0.1f, 0.26f),
        0.65f, 580.0f,
        arrayOf(
            intArrayOf(A_DIVE, A_RING),
            intArrayOf(A_DIVE, A_HOMING, A_STREAMS),
            intArrayOf(A_DIVE, A_SPIRAL, A_RING)
        ),
        0.1f
    ),
    // 7. ЗОНТИК (уровень 40) — тяжёлый: турели, потоки, лучи
    BossDef(
        "ЗОНТИК", "Щупальцевый страж", 7, 290.0f, 380, 38, 0xFF82B1FF.toInt(),
        0.38f, 0.38f, 0.0f, 0.05f, 0.08f, 0.28f,
        floatArrayOf(-0.38f, 0.0f, 0.38f, 0.0f, -0.14f, 0.3f, 0.14f, 0.3f),
        0.45f, 520.0f,
        arrayOf(
            intArrayOf(A_TURRETS, A_STREAMS),
            intArrayOf(A_STREAMS, A_TURRETS, A_RING),
            intArrayOf(A_STREAMS, A_BEAM, A_TURRETS, A_WALL, A_RING)
        ),
        0.04f
    ),
    // 8. СВЕТЛЯЧОК (уровень 45) — кольца, телепорт, лучи
    BossDef(
        "СВЕТЛЯЧОК", "Звёздный кракен", 8, 220.0f, 400, 40, 0xFF18FFFF.toInt(),
        0.36f, 0.36f, 0.0f, 0.1f, 0.09f, 0.3f,
        floatArrayOf(-0.42f, -0.05f, 0.42f, -0.05f, -0.12f, 0.38f, 0.12f, 0.38f),
        0.55f, 540.0f,
        arrayOf(
            intArrayOf(A_RING, A_FAN),
            intArrayOf(A_BLINK, A_RING, A_HOMING, A_AIMED),
            intArrayOf(A_BEAM, A_BLINK, A_SPIRAL, A_RING, A_WALL)
        ),
        0.05f
    ),
    // 9. ЗМЕЙ ГОРЫНЫЧ (уровень 50) — финальный босс, использует всё сразу
    BossDef(
        "ЗМЕЙ ГОРЫНЫЧ", "Властелин небес", 9, 320.0f, 420, 40, 0xFF69F0AE.toInt(),
        0.42f, 0.38f, 0.0f, 0.06f, 0.08f, 0.12f,
        floatArrayOf(-0.1f, -0.2f, 0.1f, -0.2f, -0.38f, -0.12f, 0.38f, -0.12f),
        0.5f, 560.0f,
        arrayOf(
            intArrayOf(A_HEADS, A_FAN, A_TURRETS),
            intArrayOf(A_HEADS, A_BEAM, A_RING, A_HOMING),
            intArrayOf(A_HEADS, A_WALL, A_SPIRAL, A_BLINK)
        ),
        0.02f
    ),
    // ---- бывшие большие боссы: теперь промежуточные (2 фазы), с новыми именами
    // 10. ГАДЮКА
    BossDef(
        "ГАДЮКА", "Зелёный перехватчик", 10, 260f, 150, 16, 0xFFA6FF3C.toInt(),
        0.4f, 0.36f, 0f, 0.02f, 0.07f, 0.4f,
        floatArrayOf(-0.23f, 0.19f, 0.23f, 0.19f, -0.08f, 0.35f, 0.08f, 0.35f),
        0.6f, 560.0f,
        arrayOf(intArrayOf(A_AIMED, A_FAN), intArrayOf(A_STREAMS, A_AIMED, A_HOMING, A_FAN)),
        0.12f
    ),
    // 11. БАГРЯНЕЦ
    BossDef(
        "БАГРЯНЕЦ", "Красный налётчик", 11, 260f, 150, 16, 0xFFFF3B30.toInt(),
        0.4f, 0.37f, 0f, 0.01f, 0.07f, 0.38f,
        floatArrayOf(-0.27f, 0.17f, 0.27f, 0.17f, -0.09f, 0.36f, 0.09f, 0.36f),
        0.75f, 590.0f,
        arrayOf(intArrayOf(A_TURRETS, A_FAN), intArrayOf(A_BEAM, A_TURRETS, A_AIMED)),
        0.1f
    ),
    // 12. ЧАСОВОЙ
    BossDef(
        "ЧАСОВОЙ", "Орбитальная платформа", 12, 260f, 150, 16, 0xFF4FC3F7.toInt(),
        0.45f, 0.38f, 0f, 0.1f, 0.085f, 0.1f,
        floatArrayOf(-0.28f, 0.1f, 0.28f, 0.1f, -0.2f, 0.27f, 0.2f, 0.27f),
        0.55f, 560.0f,
        arrayOf(intArrayOf(A_TURRETS, A_FAN), intArrayOf(A_TURRETS, A_RING, A_FAN)),
        0.07f
    ),
    // 13. ПЛАМЕНЬ
    BossDef(
        "ПЛАМЕНЬ", "Огненный змей", 13, 260f, 150, 16, 0xFFFF9100.toInt(),
        0.4f, 0.37f, 0f, 0.27f, 0.11f, 0.4f,
        floatArrayOf(-0.3f, 0.25f, 0.3f, 0.25f, -0.1f, 0.42f, 0.1f, 0.42f),
        0.8f, 600.0f,
        arrayOf(intArrayOf(A_FAN, A_AIMED), intArrayOf(A_BEAM, A_FAN, A_AIMED)),
        0.13f
    ),
    // 14. ОТРАВА
    BossDef(
        "ОТРАВА", "Ядовитый паук", 14, 260f, 150, 16, 0xFF76FF03.toInt(),
        0.42f, 0.36f, 0f, 0.18f, 0.09f, 0.32f,
        floatArrayOf(-0.3f, 0.12f, 0.3f, 0.12f, -0.14f, 0.42f, 0.14f, 0.42f),
        0.4f, 500.0f,
        arrayOf(intArrayOf(A_STREAMS, A_SPIRAL), intArrayOf(A_SPIRAL, A_STREAMS, A_RING)),
        0.12f
    ),
    // 15. ВЛАДЫЧИЦА
    BossDef(
        "ВЛАДЫЧИЦА", "Хозяйка роя", 15, 260f, 150, 16, 0xFFB388FF.toInt(),
        0.42f, 0.37f, 0f, 0.2f, 0.08f, 0.32f,
        floatArrayOf(-0.07f, 0.4f, 0.07f, 0.4f, -0.33f, 0.22f, 0.33f, 0.22f),
        0.6f, 580.0f,
        arrayOf(intArrayOf(A_HOMING, A_FAN), intArrayOf(A_BLINK, A_HOMING, A_FAN)),
        0.12f
    ),
    // 16. ГОЛИАФ
    BossDef(
        "ГОЛИАФ", "Тяжёлый носитель", 16, 260f, 150, 16, 0xFFFFC107.toInt(),
        0.44f, 0.38f, 0f, 0.0f, 0.1f, 0.38f,
        floatArrayOf(-0.27f, 0.24f, 0.27f, 0.24f, -0.1f, 0.4f, 0.1f, 0.4f),
        0.45f, 520.0f,
        arrayOf(intArrayOf(A_TURRETS, A_FAN), intArrayOf(A_STREAMS, A_TURRETS, A_AIMED)),
        0.08f
    ),
    // 17. ЭКЗЕКУТОР
    BossDef(
        "ЭКЗЕКУТОР", "Жгучий каратель", 17, 260f, 150, 16, 0xFFFF6D00.toInt(),
        0.42f, 0.37f, 0f, 0.12f, 0.1f, 0.35f,
        floatArrayOf(-0.3f, 0.2f, 0.3f, 0.2f, -0.12f, 0.38f, 0.12f, 0.38f),
        0.7f, 570.0f,
        arrayOf(intArrayOf(A_AIMED, A_FAN), intArrayOf(A_BEAM, A_TURRETS, A_HOMING)),
        0.1f
    ),
    // 18. АДМИРАЛ
    BossDef(
        "АДМИРАЛ", "Командир эскадры", 18, 260f, 150, 16, 0xFFFF5252.toInt(),
        0.45f, 0.37f, 0f, 0.12f, 0.085f, 0.42f,
        floatArrayOf(-0.28f, 0.22f, 0.28f, 0.22f, -0.4f, 0.05f, 0.4f, 0.05f),
        0.5f, 560.0f,
        arrayOf(intArrayOf(A_FAN, A_TURRETS), intArrayOf(A_BEAM, A_RING, A_HOMING)),
        0.12f
    ),
    // ---- прежние мини-боссы (2 фазы)
    // 19. ЯСТРЕБ
    BossDef(
        "ЯСТРЕБ", "Разведчик", 19, 160f, 130, 14, 0xFFFF5252.toInt(),
        0.42f, 0.36f, 0f, 0.12f, 0.13f, 0.44f,
        floatArrayOf(-0.27f, 0.22f, 0.27f, 0.22f),
        0.90f, 640f,
        arrayOf(intArrayOf(A_AIMED, A_FAN), intArrayOf(A_AIMED, A_TURRETS, A_FAN)),
        0.13f
    ),
    // 20. ЖАЛО
    BossDef(
        "ЖАЛО", "Ночной охотник", 20, 165f, 130, 14, 0xFF69F0AE.toInt(),
        0.42f, 0.36f, 0f, 0.12f, 0.13f, 0.44f,
        floatArrayOf(-0.30f, 0.22f, 0.30f, 0.22f),
        0.85f, 630f,
        arrayOf(intArrayOf(A_AIMED, A_STREAMS), intArrayOf(A_STREAMS, A_FAN, A_AIMED)),
        0.12f
    ),
    // 21. ЖНЕЦ
    BossDef(
        "ЖНЕЦ", "Охотник", 21, 160f, 130, 14, 0xFFFFB300.toInt(),
        0.42f, 0.36f, 0f, 0.08f, 0.13f, 0.46f,
        floatArrayOf(-0.30f, 0.30f, 0.30f, 0.30f, -0.12f, 0.45f, 0.12f, 0.45f),
        0.80f, 620f,
        arrayOf(intArrayOf(A_TURRETS, A_FAN), intArrayOf(A_STREAMS, A_TURRETS)),
        0.12f
    ),
    // 22. ИГЛА
    BossDef(
        "ИГЛА", "Перехватчик", 22, 160f, 130, 14, 0xFF40C4FF.toInt(),
        0.42f, 0.36f, 0f, 0.12f, 0.13f, 0.44f,
        floatArrayOf(-0.27f, 0.22f, 0.27f, 0.22f),
        0.95f, 650f,
        arrayOf(intArrayOf(A_AIMED, A_BEAM), intArrayOf(A_BEAM, A_AIMED, A_FAN)),
        0.12f
    ),
    // 23. ЛАНСЕР
    BossDef(
        "ЛАНСЕР", "Копьеносец", 23, 190f, 125, 14, 0xFFFF4081.toInt(),
        0.42f, 0.37f, 0f, 0.10f, 0.12f, 0.46f,
        floatArrayOf(-0.30f, 0.16f, 0.30f, 0.16f),
        0.85f, 630f,
        arrayOf(intArrayOf(A_FAN, A_AIMED), intArrayOf(A_TURRETS, A_FAN, A_BEAM)),
        0.11f
    ),
    // 24. ПРИЗРАК
    BossDef(
        "ПРИЗРАК", "Фантом", 24, 235f, 120, 13, 0xFFB388FF.toInt(),
        0.42f, 0.38f, 0f, 0f, 0.10f, 0.38f,
        floatArrayOf(-0.22f, 0.12f, 0.22f, 0.12f),
        0.70f, 600f,
        arrayOf(intArrayOf(A_RING, A_HOMING), intArrayOf(A_BLINK, A_HOMING, A_RING)),
        0.05f
    ),
    // 25. ФЕНИКС
    BossDef(
        "ФЕНИКС", "Огненный страж", 25, 235f, 135, 15, 0xFFFF9100.toInt(),
        0.42f, 0.37f, 0f, 0.02f, 0.10f, 0.30f,
        floatArrayOf(-0.25f, 0.25f, 0.25f, 0.25f),
        0.75f, 610f,
        arrayOf(intArrayOf(A_FAN, A_RING), intArrayOf(A_SPIRAL, A_RING, A_AIMED)),
        0.08f
    ),
    // 26. БАСТИОН
    BossDef(
        "БАСТИОН", "Штурмовая баржа", 26, 280f, 140, 15, 0xFFE040FB.toInt(),
        0.46f, 0.40f, 0f, 0.28f, 0.09f, 0.46f,
        floatArrayOf(-0.40f, 0.30f, 0.40f, 0.30f, -0.22f, 0.45f, 0.22f, 0.45f),
        0.55f, 560f,
        arrayOf(intArrayOf(A_TURRETS, A_STREAMS), intArrayOf(A_STREAMS, A_TURRETS, A_WALL)),
        0.06f
    ),
    // 27. ГРОМОВЕРЖЕЦ
    BossDef(
        "ГРОМОВЕРЖЕЦ", "Штурмовик", 27, 240f, 140, 15, 0xFF40C4FF.toInt(),
        0.42f, 0.37f, 0f, 0.10f, 0.09f, 0.38f,
        floatArrayOf(-0.30f, 0.22f, 0.30f, 0.22f),
        0.75f, 620f,
        arrayOf(intArrayOf(A_BEAM, A_FAN), intArrayOf(A_BEAM, A_WALL, A_AIMED)),
        0.10f
    )
)


// порядок больших боссов по уровням 5, 10, 15, ..., 50 (дальше по кругу)
private val BOSS_ORDER = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)

private val BOSS_GLOW = Array(BOSSES.size) {
    RadialGradient(
        0f, 0f, 440f,
        alphaOf(BOSSES[it].color, 0.30f), alphaOf(BOSSES[it].color, 0f), Shader.TileMode.CLAMP
    )
}

private val bgP = Paint(Paint.FILTER_BITMAP_FLAG)
private val menuBgP = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 150 }

class ShooterGame(private val app: App) {
    var id = "shooter0"
        private set
    var diff = 0
        private set
    var score = 0
    var over = false
    var lives = 3
    var wave = 1
        private set

    private var shownScore = -1
    private var scoreStr = "0"
    private var shownBest = -1
    private var bestStr = "0"

    private val input: Input get() = app.input
    private val sfx: Sfx get() = app.sfx
    private val fx: Particles get() = app.fx

    private fun shake(t: Float) { if (t > app.shake) app.shake = t }

    fun setDifficulty(d: Int) {
        diff = d.coerceIn(0, 2)
        id = "shooter" + diff
        shownBest = -1
    }

    private fun scoreText(): String {
        if (shownScore != score) {
            shownScore = score
            scoreStr = score.toString()
        }
        return scoreStr
    }

    private fun bestText(): String {
        val best = max(app.records.get(id), score)
        if (best != shownBest) {
            shownBest = best
            bestStr = best.toString()
        }
        return bestStr
    }

    // ---- строй пришельцев
    private val ecols = 10
    private val maxRows = 6
    private val spX = 130f
    private val spY = 74f
    private val baseX = 375f
    private val baseY = 200f
    private val eHp = IntArray(ecols * maxRows)
    private val eFlash = FloatArray(ecols * maxRows)
    private var rowsN = 4
    private var alive = 0
    private var total = 1
    private var offX = 0f
    private var offY = 0f
    private var dirF = 1f
    private var shootT = 1f
    private var diveT = 6f
    private var clearDelay = 0f

    // ---- вылет врагов в строй: волна влетает с разных сторон по кривым и занимает места
    private val eIn = BooleanArray(ecols * maxRows)      // true — ещё летит на своё место
    private val eT = FloatArray(ecols * maxRows)         // время полёта (< 0 — ждёт старта за экраном)
    private val eDur = FloatArray(ecols * maxRows)
    private val ePx = FloatArray(ecols * maxRows)        // текущая позиция в полёте
    private val ePy = FloatArray(ecols * maxRows)
    private val eAng = FloatArray(ecols * maxRows)       // наклон корабля по курсу
    private val eX0 = FloatArray(ecols * maxRows)        // опорные точки кривой Безье
    private val eY0 = FloatArray(ecols * maxRows)
    private val eX1 = FloatArray(ecols * maxRows)
    private val eY1 = FloatArray(ecols * maxRows)
    private val eX2 = FloatArray(ecols * maxRows)
    private val eY2 = FloatArray(ecols * maxRows)
    private var inFlight = 0
    private var entryPat = 0
    private var lastPat = -1
    private var entryShotT = 1.5f
    private val squadSlots = intArrayOf(
        4 * ecols + 1, 4 * ecols + 8, 4 * ecols + 3, 4 * ecols + 6,
        5 * ecols + 0, 5 * ecols + 9, 5 * ecols + 4, 5 * ecols + 5
    )

    // ---- улучшения
    private val perkLv = IntArray(PK_N)
    private var perkMode = false
    private var perkSel = 1
    private var perkT = 0f
    private var perkN = 0
    private val perkIds = IntArray(3)
    private val perkLvStr = Array(3) { "" }
    private var perkKills = 0
    private var shockPending = false

    // ---- пикирующие враги
    private val dvx = FloatArray(MAX_DV)
    private val dvy = FloatArray(MAX_DV)
    private val dvt = FloatArray(MAX_DV)
    private val dvHp = IntArray(MAX_DV)
    private val dvRow = IntArray(MAX_DV)
    private var dN = 0

    // ---- астероиды
    private val asx = FloatArray(MAX_AS)
    private val asy = FloatArray(MAX_AS)
    private val asvx = FloatArray(MAX_AS)
    private val asvy = FloatArray(MAX_AS)
    private val asr = FloatArray(MAX_AS)
    private val asHp = IntArray(MAX_AS)
    private val asVar = IntArray(MAX_AS)      // вид картинки 0..3
    private val asPh = FloatArray(MAX_AS)     // начальный угол поворота
    private var asN = 0
    private var asT = 6f

    // ---- золотое НЛО (награда)
    private var ufoOn = false
    private var ufoX = 0f
    private var ufoY = 215f
    private var ufoDir = 1f
    private var ufoHp = 1
    private var ufoT = 15f
    private var ufoPh = 0f

    // ---- босс
    private var bossOn = false
    // вспышки выстрелов у стволов: смещение от центра босса, поворот, размер, время
    private val mfDx = FloatArray(MF_CAP)
    private val mfDy = FloatArray(MF_CAP)
    private val mfRot = FloatArray(MF_CAP)
    private val mfSz = FloatArray(MF_CAP)
    private val mfT = FloatArray(MF_CAP)
    private var mfN = 0
    private var bossIn = false
    private var bossX = 960f
    private var bossY = -200f
    private var bossHp = 1
    private var bossMax = 1
    private var bossT = 0f
    private var bossFlash = 0f
    private var bEntryT = 0f
    private var bEntryDir = 1f
    private var bossTilt = 0f
    private var phaseStr = ""

    // ---- данные текущего босса / мини-босса
    private var bossType = 0
    private var bossMini = false
    private var bossPh = 0
    private var bossInv = 0f
    private var bossW = 360f
    private var bossH = 320f
    private var bossHW = 150f
    private var bossHH = 120f
    private var bossHDY = 0f                  // сдвиг центра хитбокса вниз от центра спрайта
    private var bossFrames: Array<Bitmap> = emptyArray() // кадры анимации текущего босса
    private var coreDX = 0f
    private var coreDY = 0f
    private var coreR = 30f
    private var bossHomeY = 360f
    private var specialPhase = 0f
    private var specialStartX = 0f
    private var specialStartY = 0f
    private var bAtk = -1
    private var bState = 0       // 0 пауза, 1 предупреждение, 2 атака
    private var bT = 0f
    private var bTel = 1f
    private var bDur = 1f
    private var bCool = 1.5f
    private var bShotT = 0f
    private var bStep = 0
    private var bAng = 0f
    private var bMoveT = 0f
    private var bMv = 1f
    private var bFade = 1f
    private var bTargetX = 960f
    private var atkIdx = 0
    private var escortT = 6f
    private var coreFx = 0f
    private var critT = 0f
    private var alertT = 0f
    private var bgY = 0f
    private var curSet = 0
    private val warnX = FloatArray(16)
    private var warnN = 0
    private var warnW = 70f
    private var warnMode = 0     // 0 опасные полосы, 1 безопасный проход
    private val curEn: Array<Bitmap> get() = Sprites.sets[curSet]

    // ---- игрок
    private var sx = 960f
    private var sy = 900f
    private var svx = 0f
    private var svy = 0f
    private var weapon = W_BLASTER
    private var wLevel = 1
    private var fireT = 0f
    private var invuln = 0f
    private var shield = 0f
    private var rapidT = 0f
    private var x2T = 0f
    private var droneT = 0f
    private var droneFireT = 0f
    private var bombs = 1
    private var bombT = 0f
    private var megas = 0
    private var magnetT = 0f
    private var megaFlash = 0f
    private var gActive = false
    private var gx = 0f
    private var gy = 0f
    private var gvy = 0f
    private var gT = 0f
    private var nextLife = 2500
    private var combo = 0
    private var comboT = 0f
    private val drX = FloatArray(2)
    private val drY = FloatArray(2)
    private var weaponStr = ""
    private var waveStr = ""
    private var timX = 60f

    // ---- надписи по центру
    private var bannerT = 0f
    private var bannerTitle = ""
    private var bannerSub = ""
    private var bannerCol = C_TEXT

    // ---- пули игрока
    private val pbx = FloatArray(MAX_PB)
    private val pby = FloatArray(MAX_PB)
    private val pbvx = FloatArray(MAX_PB)
    private val pbvy = FloatArray(MAX_PB)
    private val pbd = IntArray(MAX_PB)
    private val pbk = IntArray(MAX_PB)   // 0 обычная, 1 лазер (пробивает), 2 ракета
    private val pbl = IntArray(MAX_PB)   // последняя пробитая цель (для лазера)
    private val pbc = IntArray(MAX_PB)
    private var pbN = 0

    // ---- пули врагов
    private val ebx = FloatArray(MAX_EB)
    private val eby = FloatArray(MAX_EB)
    private val ebvx = FloatArray(MAX_EB)
    private val ebvy = FloatArray(MAX_EB)
    private val ebc = IntArray(MAX_EB)
    private val ebk = IntArray(MAX_EB)       // вид пули (EK_*)
    private val ebt = FloatArray(MAX_EB)     // время жизни (для самонаведения)
    private var ebN = 0

    // ---- бонусы
    private val pux = FloatArray(MAX_PU)
    private val puy = FloatArray(MAX_PU)
    private val put = IntArray(MAX_PU)
    private var puN = 0

    // ---- всплывающие надписи
    private val ptx = FloatArray(MAX_PT)
    private val pty = FloatArray(MAX_PT)
    private val ptl = FloatArray(MAX_PT)
    private val ptc = IntArray(MAX_PT)
    private val ptxt = Array(MAX_PT) { "" }
    private var ptN = 0

    // ---- волны взрывов
    private val rgx = FloatArray(MAX_RG)
    private val rgy = FloatArray(MAX_RG)
    private val rgt = FloatArray(MAX_RG)
    private val rgr = FloatArray(MAX_RG)
    private val rgs = FloatArray(MAX_RG)
    private val rgc = IntArray(MAX_RG)
    private var rgN = 0

    private val stars = Starfield(3, 40, 40f, 220f)
    private val themes = arrayOf(
        LinearGradient(0f, 0f, 0f, VH, 0xFF0A0A22.toInt(), 0xFF04050C.toInt(), Shader.TileMode.CLAMP),
        LinearGradient(0f, 0f, 0f, VH, 0xFF1D0A28.toInt(), 0xFF0C040F.toInt(), Shader.TileMode.CLAMP),
        LinearGradient(0f, 0f, 0f, VH, 0xFF08242A.toInt(), 0xFF030E10.toInt(), Shader.TileMode.CLAMP),
        LinearGradient(0f, 0f, 0f, VH, 0xFF2A1A08.toInt(), 0xFF100803.toInt(), Shader.TileMode.CLAMP),
        LinearGradient(0f, 0f, 0f, VH, 0xFF0A1C34.toInt(), 0xFF030610.toInt(), Shader.TileMode.CLAMP),
        LinearGradient(0f, 0f, 0f, VH, 0xFF2A0A14.toInt(), 0xFF10040A.toInt(), Shader.TileMode.CLAMP)
    )

    // ================================================================ служебное

    private fun enemyX(idx: Int): Float = if (eIn[idx]) ePx[idx] else baseX + (idx % ecols) * spX + offX
    private fun enemyY(idx: Int): Float = if (eIn[idx]) ePy[idx] else baseY + (idx / ecols) * spY + offY

    /** Враг жив и уже виден на экране (не ждёт вылета за краем). */
    private fun eLive(idx: Int): Boolean = eHp[idx] > 0 && !(eIn[idx] && eT[idx] < 0f)

    private fun mult(): Int = 1 + min(combo / 4, 4)

    private fun gain(p: Int): Int {
        val v = p * mult() * (if (x2T > 0f) 2 else 1)
        score += v
        return v
    }

    private fun refreshWeapon() { weaponStr = W_NAMES[weapon] + "  ур. " + wLevel }

    private fun banner(t: String, s: String, col: Int = C_TEXT) {
        bannerTitle = t
        bannerSub = s
        bannerCol = col
        bannerT = 2.4f
    }

    private fun popup(x: Float, y: Float, text: String, color: Int) {
        if (ptN >= MAX_PT) return
        ptx[ptN] = x; pty[ptN] = y; ptl[ptN] = 1f; ptc[ptN] = color; ptxt[ptN] = text
        ptN++
    }

    /** Вспышка выстрела в точке (x, y), ang — направление (рад, 0 — вправо, PI/2 — вниз), size — 1 = «носовая пушка». */
    private fun muzzle(x: Float, y: Float, ang: Float, size: Float, delay: Float = 0f) {
        if (!bossOn || mfN >= MF_CAP) return
        mfDx[mfN] = x - bossX
        mfDy[mfN] = y - bossY
        mfRot[mfN] = ang * 57.29578f - 90f
        mfSz[mfN] = size
        mfT[mfN] = -delay
        mfN++
    }

    /** Несколько вспышек по кругу (кольцо, телепорт): n штук от угла a0, на расстоянии r от точки (x, y). */
    private fun muzzleRadial(x: Float, y: Float, n: Int, a0: Float, r: Float, size: Float) {
        for (k in 0 until n) {
            val a = a0 + k * 2f * PI_F / n
            muzzle(x + cos(a) * r, y + sin(a) * r, a, size)
        }
    }

    private fun updateMuzzle(dt: Float) {
        var i = mfN - 1
        while (i >= 0) {
            mfT[i] += dt
            if (mfT[i] >= MF_DUR) {
                mfN--
                mfDx[i] = mfDx[mfN]; mfDy[i] = mfDy[mfN]; mfRot[i] = mfRot[mfN]
                mfSz[i] = mfSz[mfN]; mfT[i] = mfT[mfN]
            }
            i--
        }
    }

    private fun drawMuzzleFrame(c: Canvas, sheet: Bitmap, frame: Int, px: Float, py: Float, rot: Float, sc: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val cw = sheet.width / 4
        val ch = sheet.height / 2
        val sx0 = (frame % 4) * cw
        val sy0 = (frame / 4) * ch
        mfSrcR.set(sx0, sy0, sx0 + cw, sy0 + ch)
        val ax = cw * MF_ANCHOR_X
        val ay = ch * MF_ANCHOR_Y
        mfDstR.set(-ax * sc, -ay * sc, (cw - ax) * sc, (ch - ay) * sc)
        val p = if (frame < 4) mfAddP else mfNormP
        p.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        c.save()
        c.translate(px, py)
        c.rotate(rot)
        c.drawBitmap(sheet, mfSrcR, mfDstR, p)
        c.restore()
    }

    private fun drawMuzzle(c: Canvas) {
        if (mfN == 0) return
        val sheet = Sprites.muzzle[MUZZLE_SHEET[bossType]]
        val tilt = cos(bMoveT * BOSSES[bossType].spd) * 3f * 0.017453292f
        val ct = cos(tilt)
        val st = sin(tilt)
        val k = max(bossW, 230f) / 380f
        for (i in 0 until mfN) {
            val t = mfT[i]
            if (t < 0f) continue
            // номер кадра по таймингу и плавный переход к следующему
            var fi = 0
            while (fi < 7 && t >= MF_FRAME_T[fi + 1]) fi++
            val t1 = if (fi < 7) MF_FRAME_T[fi + 1] else MF_DUR
            val f = ((t - MF_FRAME_T[fi]) / (t1 - MF_FRAME_T[fi])).coerceIn(0f, 1f)
            val px = bossX + mfDx[i] * ct - mfDy[i] * st
            val py = bossY + mfDx[i] * st + mfDy[i] * ct
            val sc = MF_SCALE * mfSz[i] * k
            // последний кадр дыма плавно гаснет
            val fade = if (fi == 7) 1f - f else 1f
            drawMuzzleFrame(c, sheet, fi, px, py, mfRot[i], sc, (if (fi < 7) 1f - f * 0.6f else 1f) * fade * bFade)
            if (fi < 7) drawMuzzleFrame(c, sheet, fi + 1, px, py, mfRot[i], sc, f * 0.9f * bFade)
        }
    }

    private fun addRing(x: Float, y: Float, maxR: Float, color: Int, speed: Float = 2.2f) {
        if (rgN >= MAX_RG) return
        rgx[rgN] = x; rgy[rgN] = y; rgt[rgN] = 0f; rgr[rgN] = maxR; rgs[rgN] = speed; rgc[rgN] = color
        rgN++
    }

    // ================================================================ старт

    fun reset() {
        score = 0
        over = false
        lives = D_LIVES[diff] + if (Economy.owned(app.context, "space_life")) 1 else 0
        wave = 1
        weapon = W_BLASTER
        wLevel = 1
        bombs = D_BOMBS[diff] + if (Economy.owned(app.context, "space_bomb")) 1 else 0
        megas = if (diff == 0) 1 else 0
        magnetT = 0f
        megaFlash = 0f
        gActive = false
        nextLife = D_LIFESTEP[diff]
        combo = 0
        comboT = 0f
        sx = 960f; sy = 900f; svx = 0f; svy = 0f
        fireT = 0f; invuln = 0f
        shield = if (Economy.owned(app.context, "space_shield")) 8f else 0f
        rapidT = 0f; x2T = 0f
        droneT = if (Economy.owned(app.context, "space_drone")) 20f else 0f
        droneFireT = 0f; bombT = 0f
        pbN = 0; ebN = 0; puN = 0; ptN = 0; rgN = 0; dN = 0
        clearDelay = 0f
        bannerT = 0f
        perkLv.fill(0)
        perkMode = false
        perkKills = 0
        shockPending = false
        lastPat = -1
        drX[0] = sx; drX[1] = sx; drY[0] = sy; drY[1] = sy
        refreshWeapon()
        spawnWave()
    }

    private fun inShape(shape: Int, r: Int, c: Int): Boolean = when (shape) {
        1 -> c >= r && c <= ecols - 1 - r
        2 -> (r + c) % 2 == 0
        3 -> r == 0 || r == rowsN - 1 || c == 0 || c == ecols - 1
        4 -> c >= 4 - r && c <= 5 + r
        else -> true
    }

    private fun spawnWave() {
        for (i in eHp.indices) { eHp[i] = 0; eFlash[i] = 0f; eIn[i] = false }
        inFlight = 0
        entryShotT = 1.5f
        if (perkLv[6] > 0) shield = max(shield, 2.5f + 2f * perkLv[6])
        alive = 0
        total = 1
        ebN = 0
        dN = 0
        asN = 0
        asT = 6f
        ufoOn = false
        ufoT = 12f + Random.nextFloat() * 10f
        bossOn = false
        mfN = 0
        offX = 0f
        offY = 0f
        dirF = 1f
        shootT = 1.4f
        diveT = 6f
        waveStr = "Уровень $wave"
        curSet = if (wave <= 2) 0 else ((wave - 1) / 2) % 3
        alertT = 0f
        warnN = 0
        preloadNextBoss()
        if (wave % 5 == 0) {
            startBoss(false)
        } else if (wave % 5 == 3) {
            startBoss(true)
        } else {
            rowsN = min(D_ROWS[diff], 3 + (wave + 1) / 2)
            val shape = ((wave - 1) + (wave - 1) / 5) % SHAPE_NAMES.size
            for (r in 0 until rowsN) {
                for (c in 0 until ecols) {
                    if (!inShape(shape, r, c)) continue
                    eHp[r * ecols + c] = 1 + (if (r == 0 && diff > 0) 1 else 0) + wave / D_HPDIV[diff]
                    alive++
                }
            }
            total = max(1, alive)
            entryPat = (lastPat + 1 + Random.nextInt(ENTRY_NAMES.size - 1)) % ENTRY_NAMES.size
            lastPat = entryPat
            setupEntry(entryPat)
            banner(
                "УРОВЕНЬ $wave",
                if (wave <= 2) "Враги влетают в строй: сбивай на лету — очки x2"
                else SHAPE_NAMES[shape] + " · " + ENTRY_NAMES[entryPat],
                C_TEXT
            )
        }
    }

    // ================================================================ вылет врагов в строй

    private fun bez(a: Float, b: Float, c: Float, d: Float, v: Float): Float {
        val u = 1f - v
        return u * u * u * a + 3f * u * u * v * b + 3f * u * v * v * c + v * v * v * d
    }

    private fun bezD(a: Float, b: Float, c: Float, d: Float, v: Float): Float {
        val u = 1f - v
        return 3f * u * u * (b - a) + 6f * u * v * (c - b) + 3f * v * v * (d - c)
    }

    private fun setupEntry(pat: Int) {
        var k = 0
        for (idx in eHp.indices) {
            if (eHp[idx] <= 0) continue
            launchEnemy(idx, pat, k)
            k++
        }
    }

    /** Задаёт врагу траекторию от края экрана к его месту в строю. pat 6 — подкрепление в бою с боссом. */
    private fun launchEnemy(idx: Int, pat: Int, k: Int) {
        val r = idx / ecols
        val c = idx % ecols
        val tx = baseX + c * spX + offX
        val ty = baseY + r * spY + offY
        var p0x = 0f
        var p0y = 0f
        var p1x = 0f
        var p1y = 0f
        var p2x = tx
        var p2y = ty - 300f
        var delay = 0f
        var dur = 1.7f + Random.nextFloat() * 0.3f
        when (pat) {
            0 -> { // клещи: левая половина влетает слева, правая справа
                val side = if (c < 5) -1f else 1f
                val j = if (c < 5) c else ecols - 1 - c
                p0x = if (side < 0f) -140f else VW + 140f
                p0y = 110f + r * 60f
                p1x = p0x - side * 820f
                p1y = p0y + 470f
                p2x = tx + side * 110f
                p2y = ty - 330f
                delay = r * 0.26f + j * 0.11f
            }
            1 -> { // четыре угла: четыре потока одновременно
                val g = (r % 2) * 2 + (if (c < 5) 0 else 1)
                val dirx = if (g % 2 == 0) 1f else -1f
                val j = if (c < 5) c else c - 5
                p0x = if (dirx > 0f) -150f else VW + 150f
                if (g < 2) {
                    p0y = -150f
                    p1x = p0x + dirx * 1150f
                    p1y = 720f
                } else {
                    p0y = 560f
                    p1x = p0x + dirx * 900f
                    p1y = 60f
                }
                p2x = tx - dirx * 240f
                p2y = ty - 320f
                delay = (r / 2) * 0.55f + j * 0.09f
            }
            2 -> { // водопад: колонны спускаются сверху, виляя
                val up = if (c % 2 == 0) -1f else 1f
                p0x = tx + up * 360f
                p0y = -140f - r * 24f
                p1x = tx - up * 420f
                p1y = 300f + r * 30f
                p2x = tx + up * 170f
                p2y = ty - 300f
                delay = c * 0.12f + r * 0.1f
            }
            3 -> { // змейка: ряды по очереди с левого и правого края, дугой через верх экрана
                val side = if (r % 2 == 0) -1f else 1f
                p0x = if (side < 0f) -160f else VW + 160f
                p0y = 520f
                p1x = p0x - side * 900f
                p1y = -300f
                p2x = tx + side * 140f
                p2y = ty - 340f
                delay = k * 0.042f
                dur = 1.9f + Random.nextFloat() * 0.2f
            }
            4 -> { // фонтан: из одной точки сверху веером на стороны и обратно в строй
                val out = tx - 960f
                p0x = 960f + (c - 4.5f) * 40f
                p0y = -150f
                p1x = 960f + out * 2.4f
                p1y = 520f + r * 20f
                p2x = tx + (if (out < 0f) -260f else 260f)
                p2y = ty - 300f
                delay = k * 0.04f
            }
            5 -> { // встречные ряды: чётные слева, нечётные справа
                val dir = if (r % 2 == 0) 1f else -1f
                val j = if (dir > 0f) c else ecols - 1 - c
                p0x = if (dir > 0f) -140f else VW + 140f
                p0y = ty - 90f
                p1x = p0x + dir * 800f
                p1y = ty + 360f
                p2x = tx - dir * 120f
                p2y = ty - 310f
                delay = r * 0.34f + j * 0.075f
            }
            else -> { // подкрепление: пары слева и справа
                val side = if (k % 2 == 0) -1f else 1f
                p0x = if (side < 0f) -150f else VW + 150f
                p0y = 120f + (k / 2) * 46f
                p1x = p0x - side * 900f
                p1y = p0y + 560f
                p2x = tx + side * 100f
                p2y = ty - 260f
                delay = (k / 2) * 0.3f
                dur = 1.9f
            }
        }
        eX0[idx] = p0x; eY0[idx] = p0y
        eX1[idx] = p1x; eY1[idx] = p1y
        eX2[idx] = p2x; eY2[idx] = p2y
        eIn[idx] = true
        eT[idx] = -delay
        eDur[idx] = dur
        ePx[idx] = p0x
        ePy[idx] = p0y
        eAng[idx] = 0f
        inFlight++
    }

    private fun updateEntry(dt: Float) {
        if (inFlight <= 0) return
        var n = 0
        for (idx in eHp.indices) {
            if (!eIn[idx]) continue
            if (eHp[idx] <= 0) { eIn[idx] = false; continue }
            eT[idx] += dt
            if (eT[idx] < 0f) { n++; continue }
            val col = idx % ecols
            val r = idx / ecols
            val u = (eT[idx] / eDur[idx]).coerceIn(0f, 1f)
            val tx = baseX + col * spX + offX
            val ty = baseY + r * spY + offY
            if (u >= 1f) {
                eIn[idx] = false
                eFlash[idx] = 0.14f
                fx.burst(tx, ty, ENEMY_COLORS[r], 3, 90f, 0.6f)
                continue
            }
            val v = 1.5f * u - 0.5f * u * u
            val dx = bezD(eX0[idx], eX1[idx], eX2[idx], tx, v)
            val dy = bezD(eY0[idx], eY1[idx], eY2[idx], ty, v)
            val kEnd = ((u - 0.78f) / 0.22f).coerceIn(0f, 1f)
            val form = sin(app.time * 2f + col * 0.7f + r * 1.3f) * 7f + dirF * 6f
            ePx[idx] = bez(eX0[idx], eX1[idx], eX2[idx], tx, v)
            ePy[idx] = bez(eY0[idx], eY1[idx], eY2[idx], ty, v) + sin(app.time * 3f + col * 0.7f) * 5f * kEnd
            eAng[idx] = -atan2(dx, dy) * 57.29578f * (1f - kEnd) + form * kEnd
            if (Random.nextFloat() < 0.12f) fx.burst(ePx[idx], ePy[idx] - 30f, ENEMY_COLORS[r], 1, 45f, 0.5f)
            n++
        }
        inFlight = n
    }

    /** Пока враги ещё летят, они сами постреливают в игрока. */
    private fun entryFire(dt: Float) {
        if (inFlight <= 0 || wave < 2) return
        entryShotT -= dt
        if (entryShotT > 0f) return
        entryShotT = max(0.7f, 1.5f - wave * 0.04f) * (0.7f + 0.6f * Random.nextFloat()) * D_SHOOT[diff]
        for (t in 0 until 12) {
            val idx = Random.nextInt(eHp.size)
            if (!eIn[idx] || eHp[idx] <= 0 || eT[idx] < 0.15f) continue
            val x = ePx[idx]
            val y = ePy[idx]
            if (y < 40f || y > 640f || x < 40f || x > VW - 40f) continue
            val dx = sx - x
            val dy = sy - y
            val d = max(1f, sqrt(dx * dx + dy * dy))
            val sp = (380f + wave * 10f) * D_BSPEED[diff]
            addEnemyBullet(x, y + 20f, dx / d * sp, dy / d * sp, C_AMBER)
            return
        }
    }

    // ---- подкрепление в бою с боссом: истребители влетают с краёв, зависают рядом и пикируют

    private fun squadSize(): Int {
        val n = (if (bossMini) 2 + bossPh else 3 + bossPh) + (if (diff == 2) 1 else if (diff == 0) -1 else 0)
        return n.coerceIn(2, 7)
    }

    private fun spawnSquad(n: Int) {
        var k = 0
        for (s0 in squadSlots) {
            if (k >= n) break
            if (eHp[s0] > 0) continue
            eHp[s0] = 1 + wave / D_HPDIV[diff]
            alive++
            launchEnemy(s0, 6, k)
            k++
        }
        if (k > 0) {
            popup(960f, 250f, "ПОДКРЕПЛЕНИЕ!", C_AMBER)
            sfx.play(S_ALERT, 0.5f, 1.3f)
        }
    }

    private fun updateSquad(dt: Float) {
        updateEntry(dt)
        if (alive <= 0) return
        entryFire(dt)
        shootT -= dt
        if (shootT <= 0f) {
            shootT = max(0.9f, 2.0f - wave * 0.04f) * (0.7f + 0.6f * Random.nextFloat()) * D_SHOOT[diff]
            enemyShot()
        }
        diveT -= dt
        if (diveT <= 0f && inFlight == 0) {
            diveT = (3.2f + Random.nextFloat() * 1.8f) * D_DIVE_MUL[diff]
            startDiver()
        }
    }

    /** Босс повержен — оставшееся подкрепление взрывается вместе с ним. */
    private fun clearSquad() {
        for (idx in eHp.indices) {
            if (eHp[idx] > 0) {
                val ex = enemyX(idx)
                val ey = enemyY(idx)
                fx.burst(ex, ey, ENEMY_COLORS[idx / ecols], 10, 300f)
                fx.boom(ex, ey, 110f)
            }
            eHp[idx] = 0
            eIn[idx] = false
        }
        alive = 0
        inFlight = 0
    }

    // ================================================================ стрельба игрока

    private fun addBullet(x: Float, y: Float, vxx: Float, vyy: Float, dmg: Int, kind: Int, col: Int) {
        if (pbN >= MAX_PB) return
        pbx[pbN] = x; pby[pbN] = y; pbvx[pbN] = vxx; pbvy[pbN] = vyy
        var extra = 0
        if (perkLv[0] > 0) {
            val ex = 0.25f * perkLv[0] * dmg
            extra = ex.toInt()
            if (Random.nextFloat() < ex - extra) extra++
        }
        pbd[pbN] = dmg + extra; pbk[pbN] = kind; pbl[pbN] = -1; pbc[pbN] = col
        pbN++
    }

    private fun removeBullet(i: Int) {
        pbN--
        pbx[i] = pbx[pbN]; pby[i] = pby[pbN]; pbvx[i] = pbvx[pbN]; pbvy[i] = pbvy[pbN]
        pbd[i] = pbd[pbN]; pbk[i] = pbk[pbN]; pbl[i] = pbl[pbN]; pbc[i] = pbc[pbN]
    }

    private fun fire() {
        val lv = wLevel
        when (weapon) {
            W_BLASTER -> {
                sfx.play(S_SHOOT, 0.35f, 0.9f + Random.nextFloat() * 0.2f)
                when (lv) {
                    1 -> addBullet(sx, sy - 46f, 0f, -1250f, 1, 0, C_CYAN)
                    2 -> {
                        addBullet(sx - 16f, sy - 40f, 0f, -1250f, 1, 0, C_CYAN)
                        addBullet(sx + 16f, sy - 40f, 0f, -1250f, 1, 0, C_CYAN)
                    }
                    else -> {
                        addBullet(sx, sy - 48f, 0f, -1250f, 1, 0, C_CYAN)
                        addBullet(sx - 24f, sy - 38f, -170f, -1230f, 1, 0, C_CYAN)
                        addBullet(sx + 24f, sy - 38f, 170f, -1230f, 1, 0, C_CYAN)
                    }
                }
            }
            W_SPREAD -> {
                sfx.play(S_SHOOT, 0.4f, 0.7f)
                val n = 1 + lv * 2
                val half = (n - 1) / 2f
                for (k in 0 until n) {
                    val a = (k - half) * 0.16f
                    addBullet(sx, sy - 40f, sin(a) * 1150f, -cos(a) * 1150f, 1, 0, C_AMBER)
                }
            }
            W_LASER -> {
                sfx.play(S_LASER, 0.35f)
                val dmg = if (lv >= 3) 3 else 2
                when (lv) {
                    1 -> addBullet(sx, sy - 50f, 0f, -2200f, dmg, 1, C_PURPLE)
                    2 -> {
                        addBullet(sx - 14f, sy - 46f, 0f, -2200f, dmg, 1, C_PURPLE)
                        addBullet(sx + 14f, sy - 46f, 0f, -2200f, dmg, 1, C_PURPLE)
                    }
                    else -> {
                        addBullet(sx - 26f, sy - 40f, 0f, -2200f, dmg, 1, C_PURPLE)
                        addBullet(sx, sy - 52f, 0f, -2200f, dmg, 1, C_PURPLE)
                        addBullet(sx + 26f, sy - 40f, 0f, -2200f, dmg, 1, C_PURPLE)
                    }
                }
            }
            else -> {
                sfx.play(S_MISSILE, 0.5f)
                for (k in 0 until lv) {
                    val off = (k - (lv - 1) / 2f) * 34f
                    addBullet(sx + off, sy - 30f, off * 6f, -520f, 3, 2, C_RED)
                }
            }
        }
    }

    private fun useBomb() {
        if (bombs <= 0 || bombT > 0f || over) return
        bombs--
        bombT = 0.8f
        sfx.play(S_BOMB, 0.9f)
        shake(0.45f)
        for (i in 0 until ebN) fx.burst(ebx[i], eby[i], ebc[i], 3, 160f, 0.6f)
        ebN = 0
        for (idx in eHp.indices) if (eLive(idx)) hurtGrid(idx, 12)
        for (j in 0 until dN) if (dvHp[j] > 0) hurtDiver(j, 12)
        if (bossOn) hurtBoss(max(30, bossMax / 14), false, true)
        for (j in 0 until asN) hurtAst(j, 99)
        if (ufoOn) hurtUfo(99)
        addRing(sx, sy, 2200f, C_CYAN)
        invuln = max(invuln, 1f)
    }

    fun onPress(k: Int) {
        if (perkMode) {
            when (k) {
                K_LEFT -> { perkSel = (perkSel + perkN - 1) % perkN; sfx.play(S_NAV, 0.6f) }
                K_RIGHT -> { perkSel = (perkSel + 1) % perkN; sfx.play(S_NAV, 0.6f) }
                K_OK -> if (perkT > 0.7f) pickPerk()
            }
            return
        }
        if (k == K_OK) {
            if (megas > 0 && !gActive) launchMega() else useBomb()
        }
    }

    private fun launchMega() {
        if (over || gActive) return
        megas--
        gActive = true
        gx = sx
        gy = sy - 50f
        gvy = -950f
        gT = 0f
        sfx.play(S_MISSILE, 0.7f, 0.6f)
    }

    private fun updateGrenade(dt: Float) {
        if (!gActive) return
        gT += dt
        gy += gvy * dt
        if (Random.nextFloat() < 0.8f) fx.burst(gx, gy + 24f, C_AMBER, 2, 120f, 0.8f)
        var boom = gy <= 380f || gT > 1.2f
        if (!boom && bossOn && abs(gx - bossX) < bossHW + 10f && abs(gy - (bossY + bossHDY)) < bossHH + 10f) boom = true
        if (boom) {
            gActive = false
            megaBoom(gx, gy)
        }
    }

    private fun megaBoom(x: Float, y: Float) {
        megaFlash = 1f
        sfx.play(S_BOMB, 1f)
        sfx.play(S_BOOM, 0.8f, 0.7f)
        shake(0.7f)
        addRing(x, y, 2400f, C_AMBER, 1.6f)
        addRing(x, y, 1500f, C_RED, 2.2f)
        fx.boom(x, y, 700f)
        fx.boom(x - 260f, y + 80f, 420f, 0.08f)
        fx.boom(x + 260f, y - 60f, 420f, 0.14f)
        for (i in 0 until ebN) fx.burst(ebx[i], eby[i], ebc[i], 2, 140f, 0.6f)
        ebN = 0
        for (idx in eHp.indices) if (eLive(idx)) hurtGrid(idx, 99)
        for (j in 0 until dN) if (dvHp[j] > 0) hurtDiver(j, 99)
        for (j in 0 until asN) hurtAst(j, 99)
        if (ufoOn) hurtUfo(99)
        if (bossOn) hurtBoss(max(40, bossMax * 2 / 5), false, true)
        invuln = max(invuln, 2f)
    }

    // ================================================================ урон и убийства

    private fun registerKill(x: Float, y: Float, base: Int, col: Int, dropChance: Float) {
        combo++
        comboT = 2.4f
        val v = gain(base)
        popup(x, y - 20f, "+$v", col)
        if (combo % 4 == 0 && combo <= 16) popup(sx, sy - 100f, COMBO_STR[mult()], C_AMBER)
        fx.burst(x, y, col, 14, 360f)
        fx.boom(x, y, 150f)
        sfx.play(S_BOOM, 0.45f, 1.1f)
        shake(0.05f)
        if (dropChance > 0f && Random.nextFloat() < dropChance * D_DROP[diff] * (1f + 0.35f * perkLv[3])) spawnPower(x, y)
        if (perkLv[10] > 0) {
            perkKills++
            if (perkKills >= 80 - 20 * perkLv[10]) {
                perkKills = 0
                if (lives < MAX_LIVES) {
                    lives++
                    popup(sx, sy - 150f, "Вампиризм: +1 жизнь", PK_COLORS[10])
                    sfx.play(S_POWER, 0.8f)
                }
            }
        }
    }

    private fun killEnemy(idx: Int) {
        val r = idx / ecols
        alive--
        var base = if (bossOn) 40 + wave * 3 else 20 + 10 * (rowsN - r)
        if (eIn[idx]) base *= 2   // сбит на лету
        registerKill(enemyX(idx), enemyY(idx), base, ENEMY_COLORS[r], 0.11f)
    }

    private fun hurtGrid(idx: Int, dmg: Int) {
        if (eHp[idx] <= 0) return
        eHp[idx] -= dmg
        eFlash[idx] = 0.1f
        if (eHp[idx] <= 0) killEnemy(idx) else sfx.play(S_HIT, 0.3f, 1.5f)
    }

    private fun hurtDiver(j: Int, dmg: Int) {
        if (dvHp[j] <= 0) return
        dvHp[j] -= dmg
        if (dvHp[j] <= 0) registerKill(dvx[j], dvy[j], 60 + wave * 5, ENEMY_COLORS[dvRow[j]], 0.25f)
        else sfx.play(S_HIT, 0.3f, 1.5f)
    }

    private fun hurtBoss(dmg: Int, core: Boolean = false, force: Boolean = false) {
        if (!bossOn) return
        if (!force && (bossInv > 0f || !bossIn)) {
            if (Random.nextFloat() < 0.3f) {
                fx.burst(bossX + (Random.nextFloat() - 0.5f) * bossHW * 1.6f, bossY + (Random.nextFloat() - 0.5f) * bossHH, C_TEXT, 2, 160f, 0.6f)
            }
            return
        }
        bossHp -= if (core) dmg * 3 else dmg
        bossFlash = 0.08f
        if (core) coreFx = 0.14f
        if (bossHp <= 0) killBoss() else if (Random.nextFloat() < 0.25f) sfx.play(S_HIT, 0.3f, 1.2f)
    }

    private fun killBoss() {
        val d = BOSSES[bossType]
        bossOn = false
        mfN = 0
        warnN = 0
        clearSquad()
        registerKill(bossX, bossY, if (bossMini) 250 + wave * 50 else 500 + wave * 100, d.color, 0f)
        val n = if (bossMini) 4 else 8
        for (k in 0 until n) {
            val bxk = bossX + (Random.nextFloat() - 0.5f) * bossW * 0.8f
            val byk = bossY + (Random.nextFloat() - 0.5f) * bossH * 0.7f
            fx.burst(bxk, byk, if (k % 2 == 0) C_AMBER else d.color, 24, 480f, 1.3f)
            fx.boom(bxk, byk, (if (bossMini) 150f else 190f) + Random.nextFloat() * 110f, k * 0.1f)
        }
        fx.boom(bossX, bossY + 30f, if (bossMini) 380f else 560f, n * 0.1f)
        addRing(bossX, bossY, if (bossMini) 480f else 700f, d.color, 1.6f)
        val drops = if (bossMini) 2 else 3
        for (k in 0 until drops) spawnPower(bossX + (k - (drops - 1) / 2f) * 120f, bossY + 40f)
        ebN = 0
        shake(if (bossMini) 0.4f else 0.6f)
        if (!bossMini && megas < 2) {
            megas++
            popup(bossX, bossY - 80f, "+1 мега-граната", P_COLORS[P_MEGA])
        }
        popup(bossX, bossY - 130f, if (bossMini) "МИНИ-БОСС ПОВЕРЖЕН" else "БОСС ПОВЕРЖЕН", d.color)
        sfx.play(S_BOMB, 0.9f)
    }

    private fun explode(x: Float, y: Float, r: Float, dmg: Int) {
        fx.burst(x, y, C_AMBER, 10, 330f)
        fx.burst(x, y, C_RED, 6, 220f)
        fx.boom(x, y, max(110f, r * 1.7f))
        addRing(x, y, r, C_AMBER, 3.5f)
        sfx.play(S_BOOM, 0.4f, 1.4f)
        shake(0.04f)
        val rr = (r + 30f) * (r + 30f)
        for (idx in eHp.indices) {
            if (!eLive(idx)) continue
            val dx = enemyX(idx) - x
            val dy = enemyY(idx) - y
            if (dx * dx + dy * dy < rr) hurtGrid(idx, dmg)
        }
        for (j in 0 until dN) {
            if (dvHp[j] <= 0) continue
            val dx = dvx[j] - x
            val dy = dvy[j] - y
            if (dx * dx + dy * dy < rr) hurtDiver(j, dmg)
        }
        for (j in 0 until asN) {
            val dx = asx[j] - x
            val dy = asy[j] - y
            if (asHp[j] > 0 && dx * dx + dy * dy < (r + asr[j]) * (r + asr[j])) hurtAst(j, dmg)
        }
        if (ufoOn && abs(ufoX - x) < 58f + r && abs(ufoY - y) < 54f + r) hurtUfo(dmg)
        if (bossOn && abs(bossX - x) < bossHW + r * 0.5f && abs((bossY + bossHDY) - y) < bossHH + r * 0.5f) {
            val cdx = x - (bossX + coreDX)
            val cdy = y - (bossY + coreDY)
            val cr = coreR + r * 0.4f
            hurtBoss(dmg, cdx * cdx + cdy * cdy < cr * cr)
        }
    }

    private fun hitPlayer() {
        lives--
        if (diff > 0) wLevel = max(1, wLevel - 1)
        refreshWeapon()
        invuln = D_INV[diff] + 0.4f * perkLv[4]
        combo = 0
        comboT = 0f
        shake(0.3f)
        fx.burst(sx, sy, C_PINK, 20, 450f)
        fx.boom(sx, sy, 190f)
        addRing(sx, sy, 260f, C_PINK, 3f)
        sfx.play(S_BOOM, 0.8f)
        if (lives <= 0) over = true
        else if (perkLv[8] > 0) shockPending = true
    }

    // ================================================================ улучшения

    private fun perkDue(): Boolean = wave % 5 == 0 || wave % 5 == 3

    private fun perkAvail(i: Int): Boolean =
        perkLv[i] < PK_MAX[i] && (i != 5 || bombs < 3 || megas < 2)

    /** Открывает выбор из трёх случайных улучшений; false, если выбирать нечего. */
    private fun openPerks(): Boolean {
        val pool = IntArray(PK_N)
        var cnt = 0
        for (i in 0 until PK_N) if (perkAvail(i)) pool[cnt++] = i
        if (cnt == 0) return false
        for (i in cnt - 1 downTo 1) {
            val j = Random.nextInt(i + 1)
            val t = pool[i]; pool[i] = pool[j]; pool[j] = t
        }
        perkN = min(3, cnt)
        for (i in 0 until perkN) {
            val id = pool[i]
            perkIds[i] = id
            perkLvStr[i] = "Ур. " + (perkLv[id] + 1) + (if (PK_MAX[id] < 9) " из " + PK_MAX[id] else "")
        }
        perkSel = perkN / 2
        perkT = 0f
        perkMode = true
        sfx.play(S_POWER, 0.8f)
        return true
    }

    private fun pickPerk() {
        val id = perkIds[perkSel]
        perkLv[id]++
        when (id) {
            4 -> lives = min(MAX_LIVES, lives + 1)
            5 -> { bombs = min(3, bombs + 1); megas = min(2, megas + 1) }
            6 -> shield = max(shield, 2.5f + 2f * perkLv[6])
        }
        popup(sx, sy - 120f, PK_NAMES[id], PK_COLORS[id])
        sfx.play(S_POWER, 0.9f)
        fx.burst(sx, sy, PK_COLORS[id], 24, 420f)
        perkMode = false
        wave++
        spawnWave()
    }

    fun onTap(x: Float, y: Float) {
        if (!perkMode || perkT < 0.7f) return
        val cw = 500f
        val gap = 56f
        val x0 = (VW - (perkN * cw + (perkN - 1) * gap)) / 2f
        for (i in 0 until perkN) {
            val cx = x0 + i * (cw + gap)
            if (x in cx..(cx + cw) && y in 314f..854f) {
                if (perkSel == i) pickPerk() else { perkSel = i; sfx.play(S_NAV, 0.6f) }
                return
            }
        }
    }

    /** Улучшение «Ударная волна»: после попадания по кораблю — взрыв, сметающий пули и врагов вокруг. */
    private fun shockwave() {
        val r = 330f + 170f * perkLv[8]
        val dmg = 2 + 2 * perkLv[8]
        addRing(sx, sy, r, PK_COLORS[8], 2.4f)
        addRing(sx, sy, r * 0.6f, C_TEXT, 3.2f)
        fx.boom(sx, sy, 260f)
        for (i in 0 until ebN) fx.burst(ebx[i], eby[i], ebc[i], 2, 140f, 0.6f)
        ebN = 0
        val rr = r * r
        for (idx in eHp.indices) {
            if (!eLive(idx)) continue
            val dx = enemyX(idx) - sx
            val dy = enemyY(idx) - sy
            if (dx * dx + dy * dy < rr) hurtGrid(idx, dmg)
        }
        for (j in 0 until dN) {
            if (dvHp[j] <= 0) continue
            val dx = dvx[j] - sx
            val dy = dvy[j] - sy
            if (dx * dx + dy * dy < rr) hurtDiver(j, dmg)
        }
        for (j in 0 until asN) {
            val dx = asx[j] - sx
            val dy = asy[j] - sy
            if (asHp[j] > 0 && dx * dx + dy * dy < (r + asr[j]) * (r + asr[j])) hurtAst(j, dmg)
        }
    }

    private fun drawPerks(c: Canvas) {
        c.box(0f, 0f, VW, VH, alphaOf(0xFF02040A.toInt(), 0.84f))
        c.label("ВЫБЕРИ УЛУЧШЕНИЕ", 960f, 215f, 76f, C_TEXT)
        c.label("Влево / вправо — выбор,   OK — взять", 960f, 272f, 34f, if (perkT > 0.7f) C_MUTED else alphaOf(C_MUTED, 0.35f))
        val cw = 500f
        val ch = 520f
        val gap = 56f
        val x0 = (VW - (perkN * cw + (perkN - 1) * gap)) / 2f
        for (i in 0 until perkN) {
            val id = perkIds[i]
            val sel = i == perkSel
            val col = PK_COLORS[id]
            val x = x0 + i * (cw + gap)
            val y = 330f - (if (sel) 16f else 0f)
            val mx = x + cw / 2f
            c.rbox(x, y, cw, ch, 36f, if (sel) C_PANEL_HI else C_PANEL)
            c.rline(x, y, cw, ch, 36f, if (sel) col else 0x33FFFFFF, if (sel) 6f else 2f)
            val pulse = if (sel) 1f + 0.06f * sin(app.time * 6f) else 1f
            c.disc(mx, y + 120f, 78f * pulse, alphaOf(col, 0.22f))
            c.disc(mx, y + 120f, 58f, col)
            c.label(PK_GLYPH[id], mx, y + 139f, 50f, C_DARK)
            c.label(PK_NAMES[id], mx, y + 262f, 42f, C_TEXT)
            c.label(perkLvStr[i], mx, y + 314f, 30f, col)
            c.label(PK_DESC[id][0], mx, y + 392f, 30f, C_MUTED)
            c.label(PK_DESC[id][1], mx, y + 436f, 30f, C_MUTED)
        }
    }

    // ================================================================ бонусы

    private fun spawnPower(x: Float, y: Float) {
        if (puN >= MAX_PU) return
        var t = 0
        for (tries in 0 until 6) {
            var roll = Random.nextInt(P_WEIGHT_SUM)
            t = 0
            while (roll >= P_WEIGHTS[t]) { roll -= P_WEIGHTS[t]; t++ }
            if (t == P_LIFE && lives >= MAX_LIVES) continue
            if (t == P_BOMB && bombs >= 3) continue
            if (t == P_MEGA && megas >= 2) continue
            break
        }
        pux[puN] = x; puy[puN] = y; put[puN] = t
        puN++
    }

    private fun applyPower(t: Int, x: Float, y: Float) {
        sfx.play(S_POWER, 0.8f)
        gain(50)
        fx.burst(x, y, P_COLORS[t], 18, 320f)
        when (t) {
            W_BLASTER, W_SPREAD, W_LASER, W_MISSILE -> {
                if (weapon == t) {
                    if (wLevel < 3) {
                        wLevel++
                        popup(x, y - 30f, P_NAMES[t] + " ур. " + wLevel, P_COLORS[t])
                    } else {
                        score += 100
                        popup(x, y - 30f, "+100", P_COLORS[t])
                    }
                } else {
                    weapon = t
                    popup(x, y - 30f, P_NAMES[t], P_COLORS[t])
                }
                refreshWeapon()
            }
            P_SHIELD -> { shield = 8f; popup(x, y - 30f, P_NAMES[t], P_COLORS[t]) }
            P_LIFE -> { lives = min(MAX_LIVES, lives + 1); popup(x, y - 30f, "+1 жизнь", P_COLORS[t]) }
            P_BOMB -> { bombs = min(3, bombs + 1); popup(x, y - 30f, "+1 бомба", P_COLORS[t]) }
            P_RAPID -> { rapidT = 10f; popup(x, y - 30f, P_NAMES[t], P_COLORS[t]) }
            P_X2 -> { x2T = 12f; popup(x, y - 30f, P_NAMES[t], P_COLORS[t]) }
            P_MEGA -> { megas = min(2, megas + 1); popup(x, y - 30f, "+1 мега-граната", P_COLORS[t]) }
            P_MAGNET -> { magnetT = 12f; popup(x, y - 30f, P_NAMES[t], P_COLORS[t]) }
            else -> {
                if (droneT <= 0f) {
                    drX[0] = sx; drX[1] = sx; drY[0] = sy; drY[1] = sy
                }
                droneT = 14f
                popup(x, y - 30f, P_NAMES[t], P_COLORS[t])
            }
        }
    }

    // ================================================================ враги

    private fun addEnemyBullet(x: Float, y: Float, vxx: Float, vyy: Float, col: Int, kind: Int = EK_STD) {
        if (ebN >= MAX_EB) return
        ebx[ebN] = x; eby[ebN] = y; ebvx[ebN] = vxx; ebvy[ebN] = vyy; ebc[ebN] = col
        ebk[ebN] = kind; ebt[ebN] = 0f
        ebN++
    }

    private fun enemyShot() {
        for (t in 0 until 10) {
            val c = Random.nextInt(ecols)
            var r = maxRows - 1
            while (r >= 0 && (eHp[r * ecols + c] <= 0 || eIn[r * ecols + c])) r--
            if (r < 0) continue
            val idx = r * ecols + c
            val x = enemyX(idx)
            val y = enemyY(idx) + 24f
            if (wave >= 3 && Random.nextFloat() < D_AIMED[diff]) {
                val dx = sx - x
                val dy = sy - y
                val d = max(1f, sqrt(dx * dx + dy * dy))
                val sp = (420f + wave * 14f) * D_BSPEED[diff]
                addEnemyBullet(x, y, dx / d * sp, dy / d * sp, C_AMBER)
            } else {
                addEnemyBullet(x, y, 0f, (430f + wave * 18f) * D_BSPEED[diff], C_RED)
            }
            return
        }
    }

    private fun startDiver() {
        if (dN >= MAX_DV) return
        for (t in 0 until 24) {
            val idx = Random.nextInt(eHp.size)
            if (eHp[idx] <= 0 || eIn[idx]) continue
            dvx[dN] = enemyX(idx)
            dvy[dN] = enemyY(idx)
            dvt[dN] = Random.nextFloat() * 6.28f
            dvHp[dN] = eHp[idx]
            dvRow[dN] = idx / ecols
            dN++
            eHp[idx] = 0
            alive--
            return
        }
    }

    private fun removeDiver(j: Int) {
        dN--
        dvx[j] = dvx[dN]; dvy[j] = dvy[dN]; dvt[j] = dvt[dN]; dvHp[j] = dvHp[dN]; dvRow[j] = dvRow[dN]
    }

    private fun liveDivers(): Int {
        var n = 0
        for (j in 0 until dN) if (dvHp[j] > 0) n++
        return n
    }

    private fun updateGrid(dt: Float) {
        updateEntry(dt)
        if (inFlight > 0) {
            // строй ещё собирается: двигаются и стреляют только влетающие
            entryFire(dt)
            return
        }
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
            val sp = (80f + wave * 14f) * (1f + 1.3f * frac) * D_FORM[diff]
            offX += dirF * sp * dt
            val leftE = baseX + minC * spX + offX - 38f
            val rightE = baseX + maxC * spX + offX + 38f
            if (dirF > 0f && rightE > 1860f) { dirF = -1f; offY += D_DROPY[diff] }
            else if (dirF < 0f && leftE < 60f) { dirF = 1f; offY += D_DROPY[diff] }
        }
        shootT -= dt
        if (shootT <= 0f && alive > 0) {
            shootT = max(0.35f, 1.4f - wave * 0.06f) * (0.6f + 0.8f * Random.nextFloat()) * D_SHOOT[diff]
            enemyShot()
            if (diff == 2 && wave >= 6 && Random.nextFloat() < 0.3f) enemyShot()
        }
        if (wave >= D_DIVE_WAVE[diff] && alive > 3) {
            diveT -= dt
            if (diveT <= 0f) {
                diveT = max(1.6f, 6.5f - wave * 0.35f) * (0.7f + 0.6f * Random.nextFloat()) * D_DIVE_MUL[diff]
                startDiver()
                if (wave >= 7 && Random.nextFloat() < 0.45f) startDiver()
                if (wave >= 13 && Random.nextFloat() < 0.35f) startDiver()
            }
        }
    }

    private fun updateDivers(dt: Float) {
        var j = 0
        while (j < dN) {
            if (dvHp[j] <= 0) { removeDiver(j); continue }
            dvt[j] += dt
            if (Random.nextFloat() < 0.4f) fx.burst(dvx[j], dvy[j] - 34f, ENEMY_COLORS[dvRow[j]], 1, 50f, 0.6f)
            dvy[j] += (330f + wave * 14f) * D_AST_SPEED[diff] * dt
            val dxm = sx - dvx[j]
            dvx[j] += dxm.coerceIn(-1f, 1f) * 170f * dt + cos(dvt[j] * 3f) * 150f * dt
            if (abs(dvx[j] - sx) < 52f && abs(dvy[j] - sy) < 52f) {
                if (shield > 0f) {
                    hurtDiver(j, 99)
                } else if (invuln <= 0f) {
                    hitPlayer()
                    dvHp[j] = 0
                    fx.burst(dvx[j], dvy[j], ENEMY_COLORS[dvRow[j]], 12, 360f)
                    fx.boom(dvx[j], dvy[j], 140f)
                }
            }
            if (dvy[j] > VH + 70f) removeDiver(j) else j++
        }
    }

    // ================================================================ боссы

    private fun gunPx(d: BossDef, k: Int): Float = bossX + d.guns[k * 2] * bossW
    private fun gunPy(d: BossDef, k: Int): Float = bossY + d.guns[k * 2 + 1] * bossH
    private fun bossSp(): Float = (270f + min(wave, 40) * 4f) * D_BOSS_SPEED[diff] * (if (bossMini) 0.9f else 1f)

    /** Какой босс (индекс в BOSSES) выходит на уровне w: большой — на каждом 5-м, мини — на 3-м, 8-м, 13-м... */
    private fun bossIdxFor(w: Int, mini: Boolean): Int =
        if (mini) MINI0 + ((w - 3) / 5) % N_MINI else BOSS_ORDER[((w / 5) - 1) % BOSS_ORDER.size]

    /** За уровень до босса грузим его кадры в фоне, чтобы не было паузы при выходе. */
    private fun preloadNextBoss() {
        val n = wave + 1
        val k = when (n % 5) {
            0 -> bossIdxFor(n, false)
            3 -> bossIdxFor(n, true)
            else -> return
        }
        val ctx = app.context
        Thread { try { Sprites.boss(ctx, k) } catch (e: Throwable) { } }.start()
    }

    private fun startBoss(mini: Boolean) {
        val k = bossIdxFor(wave, mini)
        val d = BOSSES[k]
        bossType = k
        bossMini = mini
        bossMax = ((d.hp0 + min(wave, 60) * d.hpW) * D_BOSS_HP[diff]).toInt()
        bossHp = bossMax
        bossFrames = Sprites.boss(app.context, d.spr)
        val bmp = bossFrames[0]
        bossW = d.w
        bossH = d.w * bmp.height / bmp.width
        bossHW = bossW * d.hitX
        bossHH = bossH * d.hitY
        bossHDY = bossH * d.hitDY
        coreDX = d.coreX * bossW
        coreDY = d.coreY * bossH
        coreR = d.coreR * bossW
        bossHomeY = 185f + bossH * 0.5f
        bossOn = true
        mfN = 0
        bossIn = false
        bEntryT = 0f
        bEntryDir = if (Random.nextBoolean()) -1f else 1f
        bossX = 960f + bEntryDir * 1300f
        bossY = -bossH * 0.6f
        bossTilt = 0f
        phaseStr = "ФАЗА 1/" + d.atk.size
        bossT = 0f
        bMoveT = 0f
        bMv = 1f
        bossPh = 0
        bossInv = 0f
        bAtk = -1
        bState = 0
        bT = 0f
        bCool = 1.5f
        specialPhase = 0f
        specialStartX = bossX
        specialStartY = bossY
        bFade = 1f
        atkIdx = Random.nextInt(4)
        escortT = if (mini) 7f else 10f
        coreFx = 0f
        warnN = 0
        alertT = 2.4f
        rowsN = max(rowsN, 3)
        waveStr = "Уровень $wave · " + (if (mini) "МИНИ-БОСС" else "БОСС")
        banner(if (mini) "МИНИ-БОСС" else "ВНИМАНИЕ!", d.name + " — " + d.tag, if (mini) C_AMBER else C_RED)
        sfx.play(S_ALERT, 0.8f)
    }

    private fun inBoss(x: Float, y: Float): Boolean = abs(x - bossX) < bossHW && abs(y - (bossY + bossHDY)) < bossHH

    private fun inCore(x: Float, y: Float): Boolean {
        val dx = x - (bossX + coreDX)
        val dy = y - (bossY + coreDY)
        val r = coreR + 10f
        return dx * dx + dy * dy < r * r
    }

    private fun bossPhaseOf(d: BossDef): Int {
        val f = bossHp.toFloat() / bossMax
        return if (d.atk.size >= 3) {
            if (f > 0.66f) 0 else if (f > 0.33f) 1 else 2
        } else {
            if (f > 0.5f) 0 else 1
        }
    }

    private fun enterPhase(d: BossDef, ph: Int) {
        bossPh = ph
        bossInv = 1.3f
        bState = 0
        bAtk = -1
        bCool = 1.5f
        bFade = 1f
        warnN = 0
        for (i in 0 until ebN) fx.burst(ebx[i], eby[i], ebc[i], 2, 140f, 0.6f)
        ebN = 0
        addRing(bossX, bossY, 900f, d.color, 1.8f)
        addRing(bossX, bossY, 520f, C_TEXT, 2.6f)
        fx.burst(bossX, bossY, d.color, 30, 520f, 1.3f)
        fx.boom(bossX, bossY, 330f)
        shake(0.5f)
        sfx.play(S_BOMB, 0.7f, 1.3f)
        val last = ph >= d.atk.size - 1
        banner(d.name, if (last) "ЯРОСТЬ!" else "ФАЗА " + (ph + 1), if (last) C_RED else d.color)
        phaseStr = if (last) "ЯРОСТЬ" else "ФАЗА " + (ph + 1) + "/" + d.atk.size
        // смена фазы зовёт подкрепление
        if (alive <= 0 && dN <= 2) spawnSquad(squadSize())
    }

    private fun fan(x: Float, y: Float, n: Int, step: Float, sp: Float, off: Float, col: Int) {
        val half = (n - 1) / 2f
        for (k in 0 until n) {
            val a = (k - half) * step + off
            addEnemyBullet(x, y, sin(a) * sp, cos(a) * sp, col, EK_BOSS)
        }
    }

    // кольцо пуль с проходом в направлении gapAng (радианы, 0 — вправо, PI/2 — вниз)
    private fun ring(x: Float, y: Float, n: Int, sp: Float, a0: Float, gapAng: Float, col: Int) {
        val gapHalf = 1.3f * (2f * PI_F / n)
        for (k in 0 until n) {
            val a = a0 + k * 2f * PI_F / n
            var da = a - gapAng
            while (da > PI_F) da -= 2f * PI_F
            while (da < -PI_F) da += 2f * PI_F
            if (abs(da) < gapHalf) continue
            addEnemyBullet(x, y, cos(a) * sp, sin(a) * sp, col, EK_BOSS)
        }
    }

    private fun ringAtPlayerSide(x: Float, y: Float, n: Int, sp: Float, a0: Float, side: Float, col: Int) {
        val base = atan2(sy - y, sx - x)
        ring(x, y, n, sp, a0, base + side * (0.45f + Random.nextFloat() * 0.5f), col)
    }

    private fun laneBeams() {
        warnW = 76f
        warnMode = 0
        val x0 = sx.coerceIn(120f, 1800f)
        if (bossMini || bossPh < 2) {
            warnN = 2
            warnX[0] = x0
            warnX[1] = if (x0 < 960f) x0 + 520f else x0 - 520f
        } else {
            warnN = 3
            warnX[0] = x0
            warnX[1] = (x0 - 440f).coerceIn(80f, 1840f)
            warnX[2] = (x0 + 440f).coerceIn(80f, 1840f)
        }
    }

    private fun pickGap() {
        val half = if (diff == 0) 190f else 150f
        warnMode = 1
        warnN = 1
        warnW = half * 2f
        warnX[0] = (sx + (Random.nextFloat() - 0.5f) * 520f).coerceIn(half + 40f, VW - half - 40f)
    }

    private fun spawnWall(d: BossDef, gapX: Float) {
        val half = warnW * 0.5f
        val y = bossY + bossH * 0.30f
        val sp = bossSp()
        var x = 60f
        while (x <= VW - 60f) {
            if (abs(x - gapX) > half) addEnemyBullet(x, y, 0f, sp, d.color, EK_ORB)
            x += 120f
        }
        muzzle(bossX, bossY + d.noseY * bossH, PI_F * 0.5f, 1.7f)
        sfx.play(S_SHOOT, 0.4f, 0.5f)
        shake(0.08f)
    }

    private fun beginAttack(d: BossDef) {
        val list = d.atk[min(bossPh, d.atk.size - 1)]
        bAtk = list[atkIdx % list.size]
        atkIdx++
        bState = 1
        bT = 0f
        bTel = A_TEL[bAtk] * (if (diff == 0) 1.35f else if (diff == 1) 1.1f else 1f)
        warnN = 0
        warnMode = 0
        when (bAtk) {
            A_BEAM -> laneBeams()
            A_WALL -> pickGap()
            A_BLINK -> bTargetX = (sx + (Random.nextFloat() - 0.5f) * 400f).coerceIn(960f - d.amp, 960f + d.amp)
        }
        sfx.play(S_ALERT, 0.25f, 1.7f)
    }

    private fun wallsTwo(): Boolean = bossPh >= 2 || (bossMini && bossPh >= 1)

    private fun beginExec(d: BossDef) {
        bStep = 0
        bShotT = 0f
        bAng = Random.nextFloat() * 6.28f
        bDur = when (bAtk) {
            A_FAN -> (2 + bossPh) * 0.36f + 0.2f
            A_AIMED -> (3 + bossPh) * 0.17f + 0.3f
            A_RING -> 0.35f + (if (bossPh >= 1) 0.6f else 0f)
            A_WALL -> if (wallsTwo()) 1.5f else 0.7f
            A_BEAM -> if (bossPh >= 1) 1.15f else 0.95f
            A_STREAMS -> 2.0f
            A_SPIRAL -> 2.6f
            A_HOMING -> (3 + bossPh + (if (bossMini) 0 else 1)) * 0.3f + 0.4f
            A_BLINK -> 1.0f
            A_VACUUM -> 2.8f
            A_DARK -> 2.7f
            A_SLASH -> 1.35f
            A_DIVE -> 2.0f
            A_PINCH -> 2.4f
            A_HEADS -> 2.8f
            else -> 1.6f
        }
        when (bAtk) {
            A_BEAM -> { sfx.play(S_LASER, 0.8f, 0.6f); shake(0.15f) }
            A_BLINK -> {
                // исчезает на старом месте и появляется на новом
                fx.burst(bossX, bossY, d.color, 22, 420f, 1.1f)
                addRing(bossX, bossY, 260f, d.color, 3f)
                val r = ((bTargetX - 960f) / d.amp).coerceIn(-1f, 1f)
                bMoveT = asin(r) / d.spd
                bossX = bTargetX
                bFade = 0.15f
                fx.burst(bossX, bossY, d.color, 26, 480f, 1.2f)
                addRing(bossX, bossY, 320f, C_TEXT, 3f)
                sfx.play(S_POWER, 0.6f, 1.6f)
            }
        }
    }

    private fun finishAttack() {
        bState = 0
        bAtk = -1
        bT = 0f
        warnN = 0
        val base = if (bossMini) 1.2f else when (bossPh) { 0 -> 1.3f; 1 -> 1.05f; else -> 0.85f }
        bCool = base * D_BOSS_FIRE[diff]
    }

    private fun beamHurt(dt: Float) {
        if (shield > 0f) {
            shield = max(0f, shield - dt * 2.5f)
            if (Random.nextFloat() < 0.5f) fx.burst(sx, sy - 40f, C_CYAN, 2, 220f, 0.7f)
        } else if (invuln <= 0f) {
            hitPlayer()
        }
    }

    private fun runAttack(d: BossDef, dt: Float) {
        bT += dt
        bShotT -= dt
        val sp = bossSp()
        val col = d.color
        val nx = bossX
        val ny = bossY + d.noseY * bossH
        val cx = bossX + coreDX
        val cy = bossY + coreDY
        when (bAtk) {
            A_FAN -> if (bShotT <= 0f && bStep < 2 + bossPh) {
                val n = max(3, 5 + bossPh * 2 + (diff - 1) - (if (bossMini) 2 else 0))
                fan(nx, ny, n, 0.30f, sp, if (bStep % 2 == 0) 0f else 0.15f, col)
                muzzle(nx, ny, PI_F * 0.5f, 1.25f)
                sfx.play(S_SHOOT, 0.3f, 0.6f)
                bStep++
                bShotT = 0.36f
            }
            A_AIMED -> if (bShotT <= 0f && bStep < 3 + bossPh) {
                val dx = sx - nx
                val dy = sy - ny
                val dd = max(1f, sqrt(dx * dx + dy * dy))
                val v = sp * 1.45f
                addEnemyBullet(nx, ny, dx / dd * v, dy / dd * v, col, EK_ORB)
                muzzle(nx, ny, atan2(dy, dx), 0.85f)
                sfx.play(S_SHOOT, 0.35f, 0.8f)
                bStep++
                bShotT = 0.17f
            }
            A_RING -> {
                val rings = if (bossPh >= 1) 2 else 1
                if (bStep < rings && bT >= bStep * 0.6f) {
                    val n = 16 + bossPh * 2 - (if (bossMini) 2 else 0)
                    ringAtPlayerSide(cx, cy, n, sp * 0.9f, bAng + bStep * PI_F / n, if (bStep % 2 == 0) 1f else -1f, col)
                    addRing(cx, cy, 160f, col, 3.2f)
                    muzzleRadial(cx, cy, 6, bAng, coreR * 0.5f, 0.75f)
                    sfx.play(S_SHOOT, 0.4f, 0.55f)
                    bStep++
                }
            }
            A_WALL -> {
                if (bStep == 0) {
                    spawnWall(d, warnX[0])
                    bStep = 1
                    if (wallsTwo()) pickGap() else warnN = 0
                } else if (bStep == 1 && wallsTwo() && bT >= 1.0f) {
                    spawnWall(d, warnX[0])
                    bStep = 2
                    warnN = 0
                }
            }
            A_BEAM -> {
                if (bStep == 0) {
                    // старт луча: вспышки в точках, откуда бьют лучи
                    bStep = 1
                    val laneTop = bossY + bossH * 0.30f
                    for (k in 0 until warnN) muzzle(warnX[k], laneTop, PI_F * 0.5f, 1.15f)
                }
                if (bShotT <= 0f) {
                    bShotT = 0.3f
                    muzzle(nx, ny, PI_F * 0.5f, 1.3f)
                }
                if (bT > 0.08f) {
                    for (k in 0 until warnN) {
                        if (abs(sx - warnX[k]) < 38f + 18f) beamHurt(dt)
                        if (Random.nextFloat() < 0.5f) fx.burst(warnX[k], 240f + Random.nextFloat() * 800f, col, 1, 90f, 0.8f)
                    }
                }
                if (Random.nextFloat() < 0.15f) shake(0.04f)
            }
            A_STREAMS -> if (bShotT <= 0f) {
                bShotT = 0.14f
                val gc = d.guns.size / 2
                for (k in 0 until gc) {
                    if (gc <= 2 || (k / 2) % 2 == bStep % 2) {
                        addEnemyBullet(gunPx(d, k), gunPy(d, k) + 10f, (Random.nextFloat() - 0.5f) * 40f, sp * 1.8f, col, EK_STD)
                        if (bStep % 2 == 0) muzzle(gunPx(d, k), gunPy(d, k) + 10f, PI_F * 0.5f, 0.6f)
                    }
                }
                sfx.play(S_SHOOT, 0.15f, 0.9f)
                bStep++
            }
            A_SPIRAL -> if (bShotT <= 0f) {
                bShotT = 0.075f
                bStep++
                if (bStep % 9 != 0) {
                    val arms = if (bossPh >= 2 && !bossMini) 3 else 2
                    bAng += 0.33f
                    for (a in 0 until arms) {
                        val ang = bAng + a * 2f * PI_F / arms
                        addEnemyBullet(cx, cy, cos(ang) * sp * 0.85f, sin(ang) * sp * 0.85f, col, EK_BOSS)
                        if (bStep % 3 == 0) muzzle(cx + cos(ang) * coreR * 0.6f, cy + sin(ang) * coreR * 0.6f, ang, 0.6f)
                    }
                    if (bStep % 4 == 0) sfx.play(S_SHOOT, 0.15f, 0.7f)
                }
            }
            A_HOMING -> {
                val cnt = 3 + bossPh + (if (bossMini) 0 else 1)
                if (bShotT <= 0f && bStep < cnt) {
                    val gc = d.guns.size / 2
                    val k = if (gc >= 4) 2 + bStep % 2 else bStep % gc
                    val px = gunPx(d, k)
                    val py = gunPy(d, k)
                    val side = if (px < bossX) -1f else 1f
                    val s = D_BOSS_SPEED[diff]
                    addEnemyBullet(px, py, side * 150f * s, 190f * s, col, EK_HOMING)
                    fx.burst(px, py, col, 6, 200f, 0.8f)
                    muzzle(px, py, atan2(190f * s, side * 150f * s), 0.8f)
                    sfx.play(S_MISSILE, 0.25f, 1.4f)
                    bStep++
                    bShotT = 0.3f
                }
            }
            A_BLINK -> {
                if (bStep == 0 && bT >= 0.3f) {
                    ringAtPlayerSide(cx, cy, 16, sp * 0.9f, bAng, 1f, col)
                    addRing(cx, cy, 200f, col, 3f)
                    val dx = sx - nx
                    val dy = sy - ny
                    val dd = max(1f, sqrt(dx * dx + dy * dy))
                    addEnemyBullet(nx, ny, dx / dd * sp * 1.4f, dy / dd * sp * 1.4f, col, EK_ORB)
                    muzzleRadial(cx, cy, 6, bAng, coreR * 0.5f, 0.7f)
                    muzzle(nx, ny, atan2(dy, dx), 0.9f)
                    sfx.play(S_SHOOT, 0.4f, 0.6f)
                    bStep = 1
                }
            }
            A_VACUUM -> {
                // Чёрная дыра втягивает корабль и вражеские снаряды; затем выбрасывает накопленное обратно.
                val hx = bossX + coreDX
                val hy = bossY + coreDY
                if (bT < 1.75f) {
                    val dx = hx - sx; val dy = hy - sy
                    val dd = max(1f, sqrt(dx * dx + dy * dy))
                    sx = (sx + dx / dd * 230f * dt).coerceIn(40f, VW - 40f)
                    sy = (sy + dy / dd * 230f * dt).coerceIn(100f, VH - 90f)
                    for (i in 0 until ebN) {
                        val vx = hx - ebx[i]; val vy = hy - eby[i]
                        val len = max(1f, sqrt(vx * vx + vy * vy))
                        ebvx[i] += vx / len * 650f * dt
                        ebvy[i] += vy / len * 650f * dt
                    }
                } else if (bStep == 0) {
                    val n = min(ebN, 24)
                    for (i in 0 until n) {
                        val a = (i.toFloat() / max(1, n)) * 2f * PI_F
                        addEnemyBullet(hx, hy, cos(a) * sp * 1.35f, sin(a) * sp * 1.35f, col, EK_BOSS)
                    }
                    fan(hx, hy, 9 + bossPh * 2, 0.25f, sp * 1.1f, atan2(sy - hy, sx - hx), col)
                    bStep = 1
                    shake(0.25f)
                }
            }
            A_DARK -> {
                // Во тьме игроку остаётся ориентироваться по приманке-огоньку; выстрел идёт из неё.
                if (bShotT <= 0f) {
                    val lx = bossX + sin(bT * 2.2f) * 190f
                    val ly = bossY + bossH * 0.38f + cos(bT * 2.2f) * 35f
                    val a = atan2(sy - ly, sx - lx)
                    fan(lx, ly, 3 + bossPh, 0.16f, sp * 1.15f, a, col)
                    bShotT = 0.62f
                    bStep++
                }
            }
            A_SLASH -> {
                if (bStep == 0 && bT >= 0.12f) {
                    specialStartX = bossX; specialStartY = bossY
                    bTargetX = if (sx < bossX) 1f else -1f
                    bStep = 1
                    shake(0.18f)
                }
                if (bStep == 1) {
                    bossX += bTargetX * 1550f * dt
                    bossY += 920f * dt
                    if (bossX < 120f || bossX > VW - 120f || bT > 0.82f) {
                        bossX = bossX.coerceIn(120f, VW - 120f)
                        bStep = 2
                        fan(bossX, bossY, 7, 0.22f, sp, PI_F * 0.5f, col)
                    }
                    if (abs(sx - bossX) < 110f && abs(sy - bossY) < 115f) beamHurt(dt)
                }
            }
            A_DIVE -> {
                val p = (bT / bDur).coerceIn(0f, 1f)
                val waveY = if (p < 0.5f) p * 2f else (1f - p) * 2f
                bossY = bossHomeY + waveY * 560f
                bossX = 960f + sin(bT * 3f) * 260f
                if (bShotT <= 0f) {
                    fan(bossX, bossY + bossH * 0.25f, 5 + bossPh, 0.24f, sp * 0.9f, PI_F * 0.5f, col)
                    bShotT = 0.48f
                }
                if (abs(sx - bossX) < bossHW * 0.8f && abs(sy - bossY) < bossHH * 0.8f) beamHurt(dt)
            }
            A_PINCH -> {
                // Каждая следующая пара «клешней» оставляет всё более узкий коридор.
                if (bShotT <= 0f && bStep < 5) {
                    val gap = (760f - bStep * 115f).coerceAtLeast(300f)
                    val center = sx.coerceIn(100f + gap * 0.5f, VW - 100f - gap * 0.5f)
                    val left = center - gap * 0.5f; val right = center + gap * 0.5f
                    var x = 50f
                    while (x < left) { addEnemyBullet(x, bossY + bossH * 0.3f, 0f, sp * 1.2f, col, EK_ORB); x += 95f }
                    x = right
                    while (x < VW) { addEnemyBullet(x, bossY + bossH * 0.3f, 0f, sp * 1.2f, col, EK_ORB); x += 95f }
                    bStep++
                    bShotT = 0.42f
                }
            }
            A_HEADS -> {
                if (bShotT <= 0f) {
                    val head = bStep % 3
                    val px = gunPx(d, head)
                    val py = gunPy(d, head)
                    when (head) {
                        0 -> fan(px, py, 5 + bossPh, 0.18f, sp * 1.1f, PI_F * 0.5f, 0xFFFF7138.toInt())
                        1 -> fan(px, py, 5 + bossPh, 0.20f, sp * 0.85f, PI_F * 0.5f, 0xFF72D9FF.toInt())
                        else -> {
                            val a = atan2(sy - py, sx - px)
                            for (j in -1..1) addEnemyBullet(px, py, cos(a + j * 0.055f) * sp * 1.65f, sin(a + j * 0.055f) * sp * 1.65f, 0xFFB8FFF0.toInt(), EK_ORB)
                        }
                    }
                    muzzle(px, py, PI_F * 0.5f, 1.1f)
                    bStep++
                    bShotT = 0.48f
                }
            }
            else -> if (bShotT <= 0f) {
                // A_TURRETS: крылья поливают по игроку, нижние стволы бьют вниз
                bShotT = 0.2f
                val k = bStep % 2
                val px = gunPx(d, k)
                val py = gunPy(d, k)
                val ang = atan2(sy - py, sx - px) + (Random.nextFloat() - 0.5f) * 0.26f
                val v = sp * 0.95f
                addEnemyBullet(px, py, cos(ang) * v, sin(ang) * v, col, EK_STD)
                muzzle(px, py, ang, 0.7f)
                if (bStep % 3 == 2 && d.guns.size >= 8) {
                    for (j in 2..3) {
                        addEnemyBullet(gunPx(d, j), gunPy(d, j), 0f, sp * 1.2f, col, EK_BOSS)
                        muzzle(gunPx(d, j), gunPy(d, j), PI_F * 0.5f, 0.65f)
                    }
                }
                sfx.play(S_SHOOT, 0.2f, 0.9f)
                bStep++
            }
        }
        if (bT >= bDur) finishAttack()
    }

    private fun updateBoss(dt: Float) {
        val d = BOSSES[bossType]
        updateMuzzle(dt)
        if (!bossIn) {
            // эффектный вылет: босс влетает с края экрана по дуге и садится на своё место
            bEntryT += dt
            val u = (bEntryT / 2.7f).coerceIn(0f, 1f)
            val v = 1f - (1f - u) * (1f - u)
            val x0 = 960f + bEntryDir * 1300f
            val y0 = -bossH * 0.6f
            val x1 = 960f + bEntryDir * 500f
            val y1 = bossHomeY + 520f
            val x2 = 960f - bEntryDir * 620f
            val y2 = -160f
            bossX = bez(x0, x1, x2, 960f, v)
            bossY = bez(y0, y1, y2, bossHomeY, v)
            val dx = bezD(x0, x1, x2, 960f, v)
            val dy = bezD(y0, y1, y2, bossHomeY, v)
            bossTilt = dx / (abs(dx) + abs(dy) + 1f) * 22f
            if (Random.nextFloat() < 0.5f) fx.burst(bossX, bossY - bossH * 0.3f, d.color, 1, 90f, 0.9f)
            if (u >= 1f) {
                bossX = 960f
                bossY = bossHomeY
                bossIn = true
                bossT = 0f
                bossTilt = 0f
                shake(0.35f)
                addRing(bossX, bossY, 760f, d.color, 2f)
                fx.burst(bossX, bossY, d.color, 24, 420f, 1.2f)
                sfx.play(S_BOMB, 0.6f, 0.8f)
            }
            return
        }
        bossT += dt
        if (bossInv > 0f) bossInv -= dt
        if (coreFx > 0f) coreFx -= dt
        if (critT > 0f) critT -= dt

        val ph = bossPhaseOf(d)
        if (ph > bossPh) enterPhase(d, ph)

        // движение: во время тяжёлых атак босс почти замирает
        val mvT = when (bState) {
            0 -> 1f
            1 -> if (bAtk == A_BLINK) 0f else 0.35f
            else -> when (bAtk) {
                A_BEAM -> 0f
                A_WALL -> 0.15f
                A_STREAMS -> 0.5f
                A_SPIRAL -> 0.3f
                A_RING -> 0.2f
                A_BLINK -> 0f
                else -> 0.8f
            }
        }
        bMv += (mvT - bMv) * min(1f, dt * 5f)
        bMoveT += dt * bMv * (1f + bossPh * 0.12f)
        bossX = 960f + sin(bMoveT * d.spd) * d.amp
        bossY = bossHomeY + sin(bossT * 1.7f) * 16f
        if (bState == 2 && bAtk == A_DIVE) { /* координаты задаются в runAttack */ }
        if (bState == 2 && bAtk == A_SLASH && bStep == 1) { /* диагональный рывок задаётся в runAttack */ }

        // телепорт: прозрачность
        if (bAtk == A_BLINK) {
            if (bState == 1) bFade = 1f - 0.8f * (bT / bTel).coerceIn(0f, 1f)
            else bFade = min(1f, bFade + dt * 3f)
        } else bFade = 1f

        when (bState) {
            0 -> {
                bCool -= dt
                if (bCool <= 0f && bossInv <= 0f) beginAttack(d)
            }
            1 -> {
                bT += dt
                when (bAtk) {
                    A_BEAM -> if (bT < bTel * 0.6f) laneBeams()
                    A_STREAMS -> {
                        warnN = d.guns.size / 2
                        warnW = 20f
                        for (k in 0 until warnN) warnX[k] = gunPx(d, k)
                    }
                }
                if (bT >= bTel) {
                    bState = 2
                    bT = 0f
                    beginExec(d)
                }
            }
            else -> runAttack(d, dt)
        }

        // подкрепление: истребители влетают с краёв экрана, зависают рядом с боссом и пикируют
        escortT -= dt
        if (escortT <= 0f) {
            escortT = if (bossMini) (if (diff == 0) 13f else 10f) else (if (bossPh >= 2) 9f else 12f)
            val allow = if (bossMini) true else bossPh >= 1
            if (allow && alive <= 0 && dN <= 1 && bossInv <= 0f) spawnSquad(squadSize())
        }
    }

    private fun steerOrb(i: Int, dt: Float) {
        ebt[i] += dt
        if (Random.nextFloat() < 0.35f) fx.burst(ebx[i], eby[i], ebc[i], 1, 40f, 0.6f)
        if (ebt[i] > 2.4f) return
        val sp = sqrt(ebvx[i] * ebvx[i] + ebvy[i] * ebvy[i])
        val a = atan2(ebvy[i], ebvx[i])
        val t = atan2(sy - eby[i], sx - ebx[i])
        var da = t - a
        while (da > PI_F) da -= 2f * PI_F
        while (da < -PI_F) da += 2f * PI_F
        val turn = 1.7f * dt
        val na = a + da.coerceIn(-turn, turn)
        ebvx[i] = cos(na) * sp
        ebvy[i] = sin(na) * sp
    }

    // ================================================================ пули

    // ---- астероиды и золотое НЛО

    private fun hurtAst(j: Int, dmg: Int) {
        if (asHp[j] <= 0) return
        asHp[j] -= dmg
        if (asHp[j] <= 0) {
            fx.burst(asx[j], asy[j], 0xFF9AA5B8.toInt(), 12, 300f, 1.2f)
            fx.boom(asx[j], asy[j], asr[j] * 2.6f)
            sfx.play(S_BOOM, 0.35f, 1.3f)
            shake(0.04f)
            score += 15
            if (Random.nextFloat() < 0.12f) spawnPower(asx[j], asy[j])
        } else {
            fx.burst(asx[j], asy[j], 0xFFBFC8D8.toInt(), 3, 160f, 0.6f)
            sfx.play(S_HIT, 0.25f, 1.1f)
        }
    }

    private fun removeAst(j: Int) {
        asN--
        asx[j] = asx[asN]; asy[j] = asy[asN]; asvx[j] = asvx[asN]; asvy[j] = asvy[asN]
        asr[j] = asr[asN]; asHp[j] = asHp[asN]; asVar[j] = asVar[asN]; asPh[j] = asPh[asN]
    }

    private fun hurtUfo(dmg: Int) {
        if (!ufoOn) return
        ufoHp -= dmg
        if (ufoHp <= 0) {
            ufoOn = false
            ufoT = 18f + Random.nextFloat() * 12f
            registerKill(ufoX, ufoY, 200 + wave * 20, C_YELLOW, 0f)
            popup(ufoX, ufoY - 50f, "БОНУС!", C_YELLOW)
            spawnPower(ufoX - 50f, ufoY)
            spawnPower(ufoX + 50f, ufoY)
        } else {
            fx.burst(ufoX, ufoY, C_YELLOW, 4, 200f, 0.7f)
            sfx.play(S_HIT, 0.3f, 1.6f)
        }
    }

    private fun updateHazards(dt: Float) {
        updateGrenade(dt)
        val calm = !bossOn && wave >= 2 && inFlight <= 0 && clearDelay <= 0f
        if (calm) {
            if (wave >= D_AST_WAVE[diff]) asT -= dt
            if (asT <= 0f) {
                asT = max(3f, 8f - wave * 0.4f) * (0.7f + 0.6f * Random.nextFloat()) * D_AST_MUL[diff]
                if (asN < MAX_AS) {
                    val r = 30f + Random.nextFloat() * 25f
                    asx[asN] = 100f + Random.nextFloat() * (VW - 200f)
                    asy[asN] = -r
                    asvx[asN] = (Random.nextFloat() - 0.5f) * 120f
                    asvy[asN] = (190f + Random.nextFloat() * 120f) * D_AST_SPEED[diff]
                    asr[asN] = r
                    asVar[asN] = Random.nextInt(4)
                    asPh[asN] = Random.nextFloat() * 360f
                    asHp[asN] = 2 + (r / 25f).toInt()
                    asN++
                }
            }
            if (!ufoOn) {
                ufoT -= dt
                if (ufoT <= 0f) {
                    ufoOn = true
                    ufoDir = if (Random.nextBoolean()) 1f else -1f
                    ufoX = if (ufoDir > 0f) -80f else VW + 80f
                    ufoY = 215f
                    ufoHp = 4 + wave / 3
                    ufoPh = 0f
                    sfx.play(S_ALERT, 0.3f, 1.5f)
                }
            }
        }
        var j = 0
        while (j < asN) {
            asx[j] += asvx[j] * dt
            asy[j] += asvy[j] * dt
            var remove = asHp[j] <= 0 || asy[j] > VH + 80f || asx[j] < -100f || asx[j] > VW + 100f
            if (!remove) {
                val dx = asx[j] - sx
                val dy = asy[j] - sy
                val rr = asr[j] + 32f
                if (dx * dx + dy * dy < rr * rr) {
                    if (shield > 0f) {
                        hurtAst(j, 99)
                        remove = true
                    } else if (invuln <= 0f) {
                        hitPlayer()
                        hurtAst(j, 99)
                        remove = true
                    }
                }
            }
            if (remove) removeAst(j) else j++
        }
        if (ufoOn) {
            ufoPh += dt
            ufoX += ufoDir * 320f * dt
            ufoY = 215f + sin(ufoPh * 3f) * 18f
            if ((ufoDir > 0f && ufoX > VW + 100f) || (ufoDir < 0f && ufoX < -100f)) {
                ufoOn = false
                ufoT = 14f + Random.nextFloat() * 10f
            }
        }
    }

    private fun splashR(): Float = 100f + 20f * wLevel

    private fun steerMissile(i: Int, dt: Float) {
        val x = pbx[i]
        val y = pby[i]
        var best = 1e12f
        var tx = 0f
        var ty = 0f
        var found = false
        for (idx in eHp.indices) {
            if (!eLive(idx)) continue
            val ex = enemyX(idx)
            val ey = enemyY(idx)
            val d = (ex - x) * (ex - x) + (ey - y) * (ey - y)
            if (d < best) { best = d; tx = ex; ty = ey; found = true }
        }
        for (j in 0 until dN) {
            if (dvHp[j] <= 0) continue
            val d = (dvx[j] - x) * (dvx[j] - x) + (dvy[j] - y) * (dvy[j] - y)
            if (d < best) { best = d; tx = dvx[j]; ty = dvy[j]; found = true }
        }
        if (bossOn && bossY > -40f) {
            val d = (bossX - x) * (bossX - x) + (bossY - y) * (bossY - y)
            if (d < best) { best = d; tx = bossX; ty = bossY; found = true }
        }
        val sp0 = sqrt(pbvx[i] * pbvx[i] + pbvy[i] * pbvy[i])
        val sp = min(950f, sp0 + 800f * dt)
        if (found) {
            val dx = tx - x
            val dy = ty - y
            val d = max(1f, sqrt(dx * dx + dy * dy))
            val k = min(1f, dt * 4f)
            pbvx[i] += (dx / d * sp - pbvx[i]) * k
            pbvy[i] += (dy / d * sp - pbvy[i]) * k
        } else {
            pbvy[i] -= 800f * dt
            pbvx[i] *= max(0f, 1f - 2f * dt)
        }
        if (Random.nextFloat() < 0.6f) fx.burst(x - pbvx[i] * 0.02f, y - pbvy[i] * 0.02f, C_AMBER, 1, 40f, 0.5f)
    }

    // true, если пулю нужно удалить
    private fun bulletHit(i: Int): Boolean {
        val x = pbx[i]
        val y = pby[i]
        val k = pbk[i]
        val pierce = k == 1
        for (idx in eHp.indices) {
            if (!eLive(idx)) continue
            if (pierce && pbl[i] == idx) continue
            if (abs(x - enemyX(idx)) < 40f && abs(y - enemyY(idx)) < 36f) {
                if (k == 2) { explode(x, y, splashR(), pbd[i]); return true }
                hurtGrid(idx, pbd[i])
                if (pierce) pbl[i] = idx else return true
            }
        }
        for (j in 0 until dN) {
            if (dvHp[j] <= 0) continue
            if (pierce && pbl[i] == 100 + j) continue
            if (abs(x - dvx[j]) < 44f && abs(y - dvy[j]) < 42f) {
                if (k == 2) { explode(x, y, splashR(), pbd[i]); return true }
                hurtDiver(j, pbd[i])
                if (pierce) pbl[i] = 100 + j else return true
            }
        }
        for (j in 0 until asN) {
            if (asHp[j] <= 0) continue
            if (pierce && pbl[i] == 300 + j) continue
            val dx = x - asx[j]
            val dy = y - asy[j]
            if (dx * dx + dy * dy < (asr[j] + 8f) * (asr[j] + 8f)) {
                if (k == 2) { explode(x, y, splashR(), pbd[i]); return true }
                hurtAst(j, pbd[i])
                if (pierce) pbl[i] = 300 + j else return true
            }
        }
        if (ufoOn && !(pierce && pbl[i] == 400) && abs(x - ufoX) < 58f && abs(y - ufoY) < 54f) {
            if (k == 2) { explode(x, y, splashR(), pbd[i]); return true }
            hurtUfo(pbd[i])
            if (pierce) pbl[i] = 400 else return true
        }
        if (bossOn && !(pierce && pbl[i] == 200) && inBoss(x, y)) {
            if (k == 2) { explode(x, y, splashR(), pbd[i]); return true }
            val core = bossIn && bossInv <= 0f && inCore(x, y)
            hurtBoss(pbd[i], core)
            if (core && critT <= 0f) {
                popup(x, y - 30f, "x3", C_AMBER)
                critT = 0.45f
                fx.burst(x, y, C_AMBER, 6, 260f, 0.8f)
            }
            if (pierce) pbl[i] = 200 else return true
        }
        return false
    }

    // ================================================================ обновление

    fun update(dt: Float) {
        stars.update(dt)
        bgY = (bgY + 16f * dt) % 2160f
        if (over) return
        if (perkMode) { perkT += dt; return }

        if (invuln > 0f) invuln -= dt
        if (shield > 0f) shield -= dt
        if (rapidT > 0f) rapidT -= dt
        if (x2T > 0f) x2T -= dt
        if (magnetT > 0f) magnetT -= dt
        if (megaFlash > 0f) megaFlash -= dt * 1.4f
        if (bombT > 0f) bombT -= dt
        if (score >= nextLife) {
            nextLife += D_LIFESTEP[diff]
            if (lives < MAX_LIVES) {
                lives++
                popup(sx, sy - 120f, "+1 жизнь", C_RED)
                sfx.play(S_POWER, 0.8f)
            }
        }
        if (bannerT > 0f) bannerT -= dt
        if (bossFlash > 0f) bossFlash -= dt
        if (alertT > 0f) alertT -= dt
        if (comboT > 0f) {
            comboT -= dt
            if (comboT <= 0f) combo = 0
        }

        // управление
        val ms = 820f * (1f + 0.12f * perkLv[2])
        val tvx = (if (input.held(K_RIGHT)) ms else 0f) - (if (input.held(K_LEFT)) ms else 0f)
        val tvy = (if (input.held(K_DOWN)) ms else 0f) - (if (input.held(K_UP)) ms else 0f)
        val kk = min(1f, dt * 12f)
        svx += (tvx - svx) * kk
        svy += (tvy - svy) * kk
        sx += svx * dt
        sy += svy * dt
        if (sx < 90f) { sx = 90f; svx = 0f }
        if (sx > 1830f) { sx = 1830f; svx = 0f }
        if (sy < 680f) { sy = 680f; svy = 0f }
        if (sy > 990f) { sy = 990f; svy = 0f }
        // искры от двигателей
        if (Random.nextFloat() < 0.5f) fx.burst(sx + (Random.nextFloat() - 0.5f) * 24f, sy + 56f, 0xFF4FC3F7.toInt(), 1, 70f, 0.5f)

        fireT -= dt
        if (fireT <= 0f) {
            fire()
            fireT = FIRE_INT[weapon] * (if (rapidT > 0f) 0.55f else 1f) * (1f - 0.1f * perkLv[1])
        }

        // дроны (с улучшением «Верные дроны» летят всегда)
        if (perkLv[7] > 0 && droneT < 50f) {
            if (droneT <= 0f) { drX[0] = sx; drX[1] = sx; drY[0] = sy; drY[1] = sy }
            droneT = 99f
        }
        if (droneT > 0f) {
            droneT -= dt
            val k2 = min(1f, dt * 10f)
            for (d in 0 until 2) {
                val tx = sx + (if (d == 0) -85f else 85f)
                val ty = sy + 24f + sin(app.time * 3f + d * 3f) * 8f
                drX[d] += (tx - drX[d]) * k2
                drY[d] += (ty - drY[d]) * k2
            }
            droneFireT -= dt
            if (droneFireT <= 0f) {
                droneFireT = if (perkLv[7] >= 2) 0.2f else 0.28f
                for (d in 0 until 2) addBullet(drX[d], drY[d] - 20f, 0f, -1100f, 1, 0, 0xFF69F0AE.toInt())
            }
        }

        // враги
        if (bossOn) {
            updateBoss(dt)
            updateSquad(dt)
        } else updateGrid(dt)
        updateDivers(dt)
        updateHazards(dt)

        // пули игрока
        var i = 0
        while (i < pbN) {
            if (pbk[i] == 2) steerMissile(i, dt)
            pbx[i] += pbvx[i] * dt
            pby[i] += pbvy[i] * dt
            var remove = pby[i] < -60f || pby[i] > VH + 60f || pbx[i] < -60f || pbx[i] > VW + 60f
            if (!remove) remove = bulletHit(i)
            if (remove) removeBullet(i) else i++
        }
        for (idx in eFlash.indices) if (eFlash[idx] > 0f) eFlash[idx] -= dt

        // пули врагов
        i = 0
        while (i < ebN) {
            if (ebk[i] == EK_HOMING) steerOrb(i, dt)
            ebx[i] += ebvx[i] * dt
            eby[i] += ebvy[i] * dt
            var remove = eby[i] > VH + 30f || eby[i] < -60f || ebx[i] < -40f || ebx[i] > VW + 40f
            if (!remove && abs(ebx[i] - sx) < 30f * D_HIT[diff] && abs(eby[i] - sy) < 38f * D_HIT[diff]) {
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
                ebx[i] = ebx[ebN]; eby[i] = eby[ebN]; ebvx[i] = ebvx[ebN]; ebvy[i] = ebvy[ebN]; ebc[i] = ebc[ebN]
                ebk[i] = ebk[ebN]; ebt[i] = ebt[ebN]
            } else i++
        }
        if (over) return
        if (shockPending) {
            shockPending = false
            shockwave()
        }

        // бонусы
        i = 0
        while (i < puN) {
            val mdx = sx - pux[i]
            val mdy = sy - puy[i]
            if (magnetT > 0f) {
                val md = max(1f, sqrt(mdx * mdx + mdy * mdy))
                pux[i] += mdx / md * 520f * dt
                puy[i] += mdy / md * 520f * dt
            } else if (perkLv[9] > 0) {
                val mr = 200f + 130f * perkLv[9]
                if (mdx * mdx + mdy * mdy < mr * mr) {
                    val md = max(1f, sqrt(mdx * mdx + mdy * mdy))
                    pux[i] += mdx / md * 430f * dt
                    puy[i] += mdy / md * 430f * dt
                }
            }
            puy[i] += 210f * dt
            var remove = puy[i] > VH + 40f
            if (!remove && abs(pux[i] - sx) < 54f && abs(puy[i] - sy) < 58f) {
                applyPower(put[i], pux[i], puy[i])
                remove = true
            }
            if (remove) {
                puN--
                pux[i] = pux[puN]; puy[i] = puy[puN]; put[i] = put[puN]
            } else i++
        }

        // всплывающие надписи
        i = 0
        while (i < ptN) {
            ptl[i] -= dt * 1.1f
            pty[i] -= 60f * dt
            if (ptl[i] <= 0f) {
                ptN--
                ptx[i] = ptx[ptN]; pty[i] = pty[ptN]; ptl[i] = ptl[ptN]; ptc[i] = ptc[ptN]; ptxt[i] = ptxt[ptN]
            } else i++
        }

        // волны взрывов
        i = 0
        while (i < rgN) {
            rgt[i] += dt * rgs[i]
            if (rgt[i] >= 1f) {
                rgN--
                rgx[i] = rgx[rgN]; rgy[i] = rgy[rgN]; rgt[i] = rgt[rgN]; rgr[i] = rgr[rgN]
                rgs[i] = rgs[rgN]; rgc[i] = rgc[rgN]
            } else i++
        }

        // вторжение
        if (!bossOn && offY >= 0f) {
            for (idx in eHp.indices) {
                if (eHp[idx] > 0 && !eIn[idx] && enemyY(idx) + 26f >= 860f) {
                    over = true
                    shake(0.4f)
                    return
                }
            }
        }

        // смена уровня
        if (clearDelay > 0f) {
            clearDelay -= dt
            if (clearDelay <= 0f) {
                // после боссов и мини-боссов — выбор улучшения
                if (!(perkDue() && openPerks())) {
                    wave++
                    spawnWave()
                }
            }
        } else if (alive <= 0 && !bossOn && liveDivers() == 0) {
            clearDelay = 2.2f
            ebN = 0
            val bonus = 100 * wave
            score += bonus
            sfx.play(S_SCORE)
            var sub = "Бонус +$bonus"
            if (wave % 3 == 0 && bombs < 3) {
                bombs++
                sub += "   +1 бомба"
            }
            if (wave % 4 == 0 && megas < 2) {
                megas++
                sub += "   +1 мега-граната"
            }
            if (wave % D_LIFE_WAVE[diff] == 0 && lives < MAX_LIVES) {
                lives++
                sub += "   +1 жизнь"
            }
            banner("УРОВЕНЬ $wave ПРОЙДЕН", sub, C_ACCENT)
        }
    }

    // ================================================================ рисование

    private fun drawBossLanes(c: Canvas, d: BossDef) {
        val laneTop = bossY + bossH * 0.30f
        if (bState == 1 && warnN > 0) {
            val prog = (bT / bTel).coerceIn(0f, 1f)
            val blink = 0.5f + 0.5f * sin(app.time * 18f)
            when (bAtk) {
                A_BEAM, A_STREAMS -> for (k in 0 until warnN) {
                    val a = (0.08f + 0.14f * blink) * (0.4f + 0.6f * prog)
                    c.box(warnX[k] - warnW * 0.5f, laneTop, warnW, VH - laneTop, alphaOf(C_RED, a))
                    c.box(warnX[k] - 2f, laneTop, 4f, VH - laneTop, alphaOf(C_RED, a * 3f))
                }
                A_WALL -> {
                    val gl = warnX[0] - warnW * 0.5f
                    val gr = warnX[0] + warnW * 0.5f
                    val a = 0.05f + 0.07f * blink
                    c.box(0f, laneTop, gl, VH - laneTop, alphaOf(C_RED, a))
                    c.box(gr, laneTop, VW - gr, VH - laneTop, alphaOf(C_RED, a))
                    c.box(gl, laneTop, warnW, VH - laneTop, alphaOf(C_ACCENT, 0.10f + 0.08f * blink))
                    c.box(gl, laneTop, 3f, VH - laneTop, alphaOf(C_ACCENT, 0.5f))
                    c.box(gr - 3f, laneTop, 3f, VH - laneTop, alphaOf(C_ACCENT, 0.5f))
                }
            }
        }
        if (bState == 2) {
            when (bAtk) {
                A_BEAM -> {
                    val s = min(1f, min(bT / 0.12f, (bDur - bT) / 0.15f)).coerceIn(0f, 1f)
                    val fl = 0.9f + 0.1f * sin(app.time * 40f)
                    for (k in 0 until warnN) {
                        val x = warnX[k]
                        c.box(x - 38f * s * fl, laneTop, 76f * s * fl, VH - laneTop, alphaOf(d.color, 0.30f))
                        c.box(x - 21f * s, laneTop, 42f * s, VH - laneTop, alphaOf(d.color, 0.70f))
                        c.box(x - 8f * s, laneTop, 16f * s, VH - laneTop, 0xFFFFFFFF.toInt())
                    }
                }
                A_WALL -> if (warnN > 0) {
                    // предупреждение о второй стене: узкая полоса у босса
                    val gl = warnX[0] - warnW * 0.5f
                    val gr = warnX[0] + warnW * 0.5f
                    val blink = 0.5f + 0.5f * sin(app.time * 18f)
                    c.box(0f, laneTop - 10f, gl, 56f, alphaOf(C_RED, 0.16f + 0.14f * blink))
                    c.box(gr, laneTop - 10f, VW - gr, 56f, alphaOf(C_RED, 0.16f + 0.14f * blink))
                    c.box(gl, laneTop - 10f, warnW, 56f, alphaOf(C_ACCENT, 0.2f + 0.15f * blink))
                }
            }
        }
    }

    private fun drawBossTelegraph(c: Canvas, d: BossDef) {
        if (bState != 1) return
        val prog = (bT / bTel).coerceIn(0f, 1f)
        val cx = bossX + coreDX
        val cy = bossY + coreDY
        when (bAtk) {
            A_RING, A_SPIRAL, A_BLINK -> {
                val r = lerp(coreR * 3.4f, coreR * 0.7f, prog)
                c.ring(cx, cy, r, alphaOf(d.color, 0.85f), 4f)
                c.ring(cx, cy, r * 1.35f, alphaOf(d.color, 0.35f), 2f)
                c.disc(cx, cy, coreR * (0.5f + 0.9f * prog), alphaOf(d.color, 0.30f + 0.40f * prog))
            }
            // у стволов кружков больше нет: выстрел показывают спрайты вспышек (muzzle)
            else -> {}
        }
        // подпись атаки под боссом
        val a = 0.55f + 0.45f * sin(app.time * 16f)
        c.label("! " + A_NAME[bAtk] + " !", bossX, bossY + bossH * 0.5f + 54f, 38f, alphaOf(if (bAtk == A_WALL) C_ACCENT else C_RED, a))
    }

    private fun drawBoss(c: Canvas) {
        val d = BOSSES[bossType]
        val bmp = bossFrames[((app.time * 11f).toInt() and 0x7FFFFFFF) % bossFrames.size]
        val x = bossX
        val y = bossY
        val coreCol = if (bossPh == 0) C_CYAN else if (bossPh == 1) C_AMBER else C_RED

        // аура цвета босса
        c.save()
        c.translate(x, y)
        fillP.shader = BOSS_GLOW[bossType]
        fillP.alpha = (170f + 70f * sin(app.time * 2.5f)).toInt().coerceIn(0, 255)
        c.drawCircle(0f, 0f, 440f, fillP)
        fillP.shader = null
        fillP.alpha = 255
        c.restore()

        drawBossLanes(c, d)
        if (bAtk == A_DARK && bState == 2) {
            val pulse = 0.90f + 0.06f * sin(app.time * 3f)
            c.box(0f, 0f, VW, VH, alphaOf(0xFF020612.toInt(), pulse))
            val lx = bossX + sin(bT * 2.2f) * 190f
            val ly = bossY + bossH * 0.38f + cos(bT * 2.2f) * 35f
            c.disc(lx, ly, 105f, alphaOf(0xFF6FCBFF.toInt(), 0.18f))
            c.disc(lx, ly, 38f, 0xFFFFE7A0.toInt())
            c.disc(lx, ly, 13f, 0xFFFFFFFF.toInt())
        }
        if (bAtk == A_VACUUM && bState == 2) {
            val hx = x + coreDX; val hy = y + coreDY
            val r = 55f + 22f * sin(app.time * 12f)
            c.disc(hx, hy, r * 2.3f, alphaOf(0xFF000000.toInt(), 0.55f))
            c.ring(hx, hy, r * 1.7f, alphaOf(d.color, 0.9f), 5f)
            c.disc(hx, hy, r, 0xFF02020A.toInt())
        }
        if (bAtk == A_SLASH && bState == 1) {
            val dir = if (sx < bossX) 1f else -1f
            c.rline(min(bossX, bossX + dir * 760f), bossY, 760f, 540f, 0f, alphaOf(0xFFFF284D.toInt(), 0.85f), 8f)
        }

        // место, куда телепортируется босс
        if (bAtk == A_BLINK && bState == 1) {
            val prog = (bT / bTel).coerceIn(0f, 1f)
            c.sprite(bmp, bTargetX, bossHomeY, bossW, bossH, 0.28f * prog)
            c.ring(bTargetX, bossHomeY, bossW * 0.55f * (1.25f - 0.25f * prog), alphaOf(d.color, 0.7f), 4f)
        }

        val enraged = bossPh >= d.atk.size - 1 && bossPh > 0
        val tint = if (bossFlash > 0f) flashWhite
        else if (enraged && sin(app.time * 10f) > 0.85f) flashRed
        else null
        c.save()
        c.rotate(if (bossIn) cos(bMoveT * d.spd) * 3f else bossTilt, x, y)
        c.sprite(bmp, x, y, bossW, bossH, bFade, tint)
        c.restore()

        // вспышки выстрелов у стволов
        drawMuzzle(c)

        // слабая точка (урон x3)
        if (bFade > 0.5f) {
            val cx = x + coreDX
            val cy = y + coreDY
            val p = 0.85f + 0.15f * sin(app.time * 6f)
            c.disc(cx, cy, coreR * 1.1f * p, alphaOf(coreCol, 0.16f))
            c.ring(cx, cy, coreR * p, alphaOf(coreCol, 0.85f), 3f)
            val t = coreR * 0.5f
            c.box(cx - coreR * 1.35f, cy - 1.5f, t, 3f, alphaOf(coreCol, 0.9f))
            c.box(cx + coreR * 1.35f - t, cy - 1.5f, t, 3f, alphaOf(coreCol, 0.9f))
            c.box(cx - 1.5f, cy - coreR * 1.35f, 3f, t, alphaOf(coreCol, 0.9f))
            c.box(cx - 1.5f, cy + coreR * 1.35f - t, 3f, t, alphaOf(coreCol, 0.9f))
            if (coreFx > 0f) c.disc(cx, cy, coreR * 0.9f, alphaOf(0xFFFFFFFF.toInt(), min(1f, coreFx * 6f)))
        }

        drawBossTelegraph(c, d)

        // щит при появлении и смене фазы
        if (bossInv > 0f || !bossIn) {
            val a = 0.45f + 0.3f * sin(app.time * 14f)
            c.ring(x, y, max(bossW, bossH) * 0.6f, alphaOf(d.color, a), 6f)
            c.disc(x, y, max(bossW, bossH) * 0.6f, alphaOf(d.color, 0.08f))
        }
    }

    private fun drawTimer(c: Canvas, lab: String, t: Float, mx: Float, col: Int) {
        c.rbox(timX, 140f, 190f, 34f, 17f, C_PILL)
        c.rbox(timX, 140f, 190f * (t / mx).coerceIn(0.05f, 1f), 34f, 17f, alphaOf(col, 0.55f))
        c.label(lab, timX + 95f, 165f, 22f, C_TEXT)
        timX += 200f
    }

    private fun drawHud(c: Canvas) {
        c.pill(60f, 34f, 270f, "СЧЁТ", scoreText())
        c.pill(350f, 34f, 270f, "РЕКОРД", bestText())

        val w = 70f + max(lives, 3) * 46f
        c.rbox(640f, 34f, w, 96f, 24f, C_PILL)
        c.rline(640f, 34f, w, 96f, 24f, 0x22FFFFFF, 2f)
        for (i in 0 until lives) c.spriteFit(Sprites.pickups[P_LIFE], 640f + 46f + i * 46f, 80f, 44f, 44f)

        val bx = 640f + w + 20f
        c.rbox(bx, 34f, 340f, 96f, 24f, C_PILL)
        c.rline(bx, 34f, 340f, 96f, 24f, 0x22FFFFFF, 2f)
        c.label("БОМБЫ", bx + 24f, 68f, 22f, C_MUTED, Paint.Align.LEFT)
        c.label("МЕГА", bx + 214f, 68f, 22f, P_COLORS[P_MEGA], Paint.Align.LEFT)
        for (i in 0 until 3) {
            val cxb = bx + 40f + i * 46f
            if (i < bombs) {
                c.spriteFit(Sprites.pickups[P_BOMB], cxb, 100f, 42f, 42f)
            } else {
                c.spriteFit(Sprites.pickups[P_BOMB], cxb, 100f, 42f, 42f, 0.22f)
            }
        }
        for (i in 0 until 2) {
            val cxb = bx + 240f + i * 56f
            if (i < megas) {
                c.spriteFit(Sprites.pickups[P_MEGA], cxb, 100f, 50f, 50f)
            } else {
                c.spriteFit(Sprites.pickups[P_MEGA], cxb, 100f, 50f, 50f, 0.22f)
            }
        }

        c.label(waveStr, 1860f, 74f, 44f, C_TEXT, Paint.Align.RIGHT)
        c.label(weaponStr, 1860f, 116f, 32f, W_COLORS[weapon], Paint.Align.RIGHT)

        val m = mult()
        if (m > 1) {
            c.label(COMBO_STR[m], 1510f, 82f, 36f, C_AMBER)
            c.rbox(1420f, 98f, 180f * (comboT / 2.4f).coerceIn(0f, 1f), 8f, 4f, alphaOf(C_AMBER, 0.8f))
        }

        timX = 60f
        if (shield > 0f) drawTimer(c, "Щит", shield, 8f, P_COLORS[P_SHIELD])
        if (rapidT > 0f) drawTimer(c, "Скорость", rapidT, 10f, P_COLORS[P_RAPID])
        if (x2T > 0f) drawTimer(c, "Очки x2", x2T, 12f, P_COLORS[P_X2])
        if (droneT > 0f && perkLv[7] == 0) drawTimer(c, "Дроны", droneT, 14f, P_COLORS[P_DRONE])
        if (magnetT > 0f) drawTimer(c, "Магнит", magnetT, 12f, P_COLORS[P_MAGNET])

        if (bossOn) {
            val d = BOSSES[bossType]
            val bx0 = 1120f
            val bw = 740f
            c.rbox(bx0, 146f, bw, 20f, 10f, C_PILL)
            c.rbox(bx0, 146f, max(10f, bw * bossHp.toFloat() / bossMax), 20f, 10f, if (bossInv > 0f || !bossIn) 0xFFB0BEC5.toInt() else d.color)
            c.rline(bx0, 146f, bw, 20f, 10f, 0x22FFFFFF, 2f)
            if (d.atk.size >= 3) {
                c.box(bx0 + bw * 0.33f - 1f, 146f, 3f, 20f, 0x88000000.toInt())
                c.box(bx0 + bw * 0.66f - 1f, 146f, 3f, 20f, 0x88000000.toInt())
            } else {
                c.box(bx0 + bw * 0.5f - 1f, 146f, 3f, 20f, 0x88000000.toInt())
            }
            c.label(d.name, bx0 - 16f, 166f, 28f, d.color, Paint.Align.RIGHT)
            c.label(phaseStr, bx0 + bw, 198f, 22f, C_MUTED, Paint.Align.RIGHT)
        }

        // активные улучшения
        var pkx = 60f
        for (i in 0 until PK_N) {
            val lv = perkLv[i]
            if (lv <= 0) continue
            c.disc(pkx + 22f, 1040f, 24f, alphaOf(PK_COLORS[i], 0.6f))
            c.label(PK_GLYPH[i], pkx + 22f, 1047f, 20f, C_TEXT)
            if (lv > 1) c.label(LV_STR[min(lv, 9)], pkx + 44f, 1020f, 22f, C_AMBER)
            pkx += 60f
        }

    }

    // туманность: зеркальные плитки прокручиваются вниз без шва
    private fun drawBackdrop(c: Canvas) {
        val bmp = Sprites.bg
        for (t in 0 until 4) {
            val ty = bgY - 2160f + t * 1080f
            if (ty >= VH || ty + 1080f <= 0f) continue
            if (t % 2 == 0) {
                c.drawBitmap(bmp, 0f, ty, bgP)
            } else {
                c.save()
                c.translate(0f, ty + 1080f)
                c.scale(1f, -1f)
                c.drawBitmap(bmp, 0f, 0f, bgP)
                c.restore()
            }
        }
        // оттенок волны + затемнение для читаемости пуль
        fillP.shader = themes[(wave - 1) % themes.size]
        fillP.alpha = 115
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null
        fillP.alpha = 255
    }

    fun draw(c: Canvas) {
        drawBackdrop(c)
        stars.draw(c)
        if (!bossOn) c.box(0f, 860f, VW, 2f, alphaOf(C_RED, 0.15f))

        // враги строя
        for (idx in eHp.indices) {
            if (eHp[idx] <= 0) continue
            val fly = eIn[idx]
            if (fly && eT[idx] < 0f) continue
            val col = idx % ecols
            val r = idx / ecols
            val ex = enemyX(idx)
            val ey = enemyY(idx) + (if (fly) 0f else sin(app.time * 3f + col * 0.7f) * 5f)
            val spr = curEn[min(2, r * 3 / rowsN)]
            val tilt = if (fly) eAng[idx] else sin(app.time * 2f + col * 0.7f + r * 1.3f) * 7f + dirF * 6f
            val br = if (fly) 1.08f else 1f + 0.04f * sin(app.time * 4f + col)
            c.save()
            c.rotate(tilt, ex, ey)
            c.spriteFit(spr, ex, ey, 108f * br, 70f * br, 1f, if (eFlash[idx] > 0f) flashWhite else null)
            c.restore()
        }

        // пикирующие
        for (j in 0 until dN) {
            if (dvHp[j] <= 0) continue
            val col = ENEMY_COLORS[dvRow[j]]
            c.save()
            c.translate(dvx[j], dvy[j])
            val vxd = (sx - dvx[j]).coerceIn(-1f, 1f) * 170f + cos(dvt[j] * 3f) * 150f
            val vyd = 330f + wave * 14f
            c.rotate(-atan2(vxd, vyd) * 57.29578f)
            c.rbox(-6f, -70f, 12f, 40f, 6f, alphaOf(col, 0.35f))
            c.spriteFit(curEn[min(2, dvRow[j] * 3 / max(3, rowsN))], 0f, 0f, 124f, 88f)
            c.restore()
        }

        // астероиды
        for (j in 0 until asN) {
            if (asHp[j] <= 0) continue
            val r = asr[j]
            c.save()
            c.rotate(asPh[j] + app.time * (if (asVar[j] % 2 == 0) 22f else -17f), asx[j], asy[j])
            c.spriteFit(Sprites.asteroids[asVar[j]], asx[j], asy[j], r * 2.4f, r * 2.4f)
            c.restore()
        }

        // золотое НЛО
        if (ufoOn) {
            val pulse = 0.5f + 0.5f * sin(app.time * 5f)
            c.save()
            c.translate(ufoX, ufoY)
            fillP.shader = ufoGlow
            fillP.alpha = (150 + 100 * pulse).toInt()
            c.drawCircle(0f, 0f, 110f, fillP)
            fillP.shader = null
            fillP.alpha = 255
            c.rotate(app.time * 45f)
            c.spriteFit(Sprites.ufo, 0f, 0f, 116f, 116f)
            c.restore()
            c.disc(ufoX, ufoY, 22f * (0.9f + 0.2f * pulse), alphaOf(C_CYAN, 0.2f + 0.25f * pulse))
            c.disc(ufoX, ufoY, 8f, alphaOf(0xFFFFFFFF.toInt(), 0.35f + 0.35f * pulse))
        }

        if (bossOn) drawBoss(c)

        // бонусы
        for (i in 0 until puN) {
            c.pickupIcon(put[i], pux[i], puy[i] + sin(app.time * 5f + i) * 4f, 84f, app.time + i * 0.9f)
        }

        // пули игрока
        for (i in 0 until pbN) {
            when (pbk[i]) {
                1 -> {
                    c.rbox(pbx[i] - 8f, pby[i] - 44f, 16f, 90f, 8f, alphaOf(C_PURPLE, 0.3f))
                    c.rbox(pbx[i] - 3f, pby[i] - 38f, 6f, 76f, 3f, 0xFFFFFFFF.toInt())
                }
                2 -> {
                    c.save()
                    c.translate(pbx[i], pby[i])
                    c.rotate(atan2(pbvy[i], pbvx[i]) * 57.29578f + 90f)
                    c.rbox(-5f, 10f, 10f, 22f, 5f, alphaOf(C_AMBER, 0.8f))
                    c.rbox(-7f, -18f, 14f, 34f, 7f, 0xFFE0E6F0.toInt())
                    c.rbox(-7f, -18f, 14f, 10f, 5f, C_RED)
                    c.restore()
                }
                else -> {
                    c.rbox(pbx[i] - 12f, pby[i] - 22f, 24f, 50f, 12f, alphaOf(pbc[i], 0.2f))
                    c.rbox(pbx[i] - 4f, pby[i] - 16f, 8f, 32f, 4f, pbc[i])
                }
            }
        }

        // пули врагов
        for (i in 0 until ebN) {
            val k = ebk[i]
            val col = ebc[i]
            val bx = ebx[i]
            val by = eby[i]
            when (k) {
                EK_HOMING -> {
                    val pls = 0.85f + 0.15f * sin(app.time * 12f + i)
                    c.disc(bx, by, 26f * pls, alphaOf(col, 0.22f))
                    c.disc(bx, by, 14f * pls, col)
                    c.disc(bx - 3f, by - 3f, 5f, 0xFFFFFFFF.toInt())
                }
                EK_ORB -> {
                    c.disc(bx, by, 32f, alphaOf(col, 0.22f))
                    c.disc(bx, by, 19f, col)
                    c.ring(bx, by, 19f, alphaOf(0xFFFFFFFF.toInt(), 0.7f), 2.5f)
                    c.disc(bx, by, 7f, 0xFFFFFFFF.toInt())
                }
                else -> {
                    val big = EK_R[k]
                    c.disc(bx, by, 17f * big, alphaOf(col, 0.25f))
                    c.disc(bx, by, 9f * big, col)
                    c.disc(bx, by, 4f * big, 0xFFFFFFFF.toInt())
                }
            }
        }

        // дроны
        if (droneT > 0f && !over) {
            val dc = P_COLORS[P_DRONE]
            for (d in 0 until 2) {
                c.disc(drX[d], drY[d], 26f, alphaOf(dc, 0.22f))
                c.spriteFit(Sprites.player, drX[d], drY[d], 46f, 46f)
            }
        }

        // корабль
        if (!over && !(invuln > 0f && ((invuln * 12f).toInt() and 1) == 0)) {
            c.save()
            c.rotate((svx / 820f).coerceIn(-1f, 1f) * 14f, sx, sy)
            val pw = 140f
            val ph = pw * Sprites.player.height / Sprites.player.width
            val top = sy - 4f - ph * 0.5f
            // огонь двигателей: мерцающие вспышки под соплами
            val fl = 0.75f + Random.nextFloat() * 0.5f
            for (e in 0 until 4) {
                val ex = sx + ENG_X[e] * pw
                val ey = top + ENG_Y[e] * ph
                val len = (if (e < 2) 30f else 22f) * fl
                c.rbox(ex - 4f, ey, 8f, len, 4f, alphaOf(0xFF4FC3F7.toInt(), 0.55f))
                c.disc(ex, ey + 2f, 6f * fl, alphaOf(0xFFFFFFFF.toInt(), 0.8f))
            }
            c.sprite(Sprites.player, sx, sy - 4f, pw, ph)
            // цвет оружия подсвечивает кабину
            c.disc(sx, top + 0.24f * ph, 9f, alphaOf(W_COLORS[weapon], 0.55f))
            c.restore()
            if (shield > 0f) {
                val a = if (shield < 2f) 0.4f + 0.4f * sin(app.time * 18f) else 0.9f
                c.ring(sx, sy, 84f, alphaOf(C_CYAN, a), 5f)
                c.disc(sx, sy, 84f, alphaOf(C_CYAN, 0.1f))
            }
        }

        // волны взрывов
        for (i in 0 until rgN) {
            val t = rgt[i]
            val e = 1f - (1f - t) * (1f - t)
            c.ring(rgx[i], rgy[i], rgr[i] * e, alphaOf(rgc[i], 1f - t), 2f + 8f * (1f - t))
        }

        // всплывающие надписи
        for (i in 0 until ptN) {
            c.label(ptxt[i], ptx[i], pty[i], 34f, alphaOf(ptc[i], min(1f, ptl[i] * 2f)))
        }

        // граната в полёте
        if (gActive) {
            c.disc(gx, gy, 54f, alphaOf(C_AMBER, 0.2f))
            c.disc(gx, gy, 28f, P_COLORS[P_MEGA])
            c.disc(gx, gy, 14f, 0xFFFFFFFF.toInt())
            c.rbox(gx - 5f, gy + 24f, 10f, 40f, 5f, alphaOf(C_AMBER, 0.5f))
        }
        if (megaFlash > 0f) c.box(0f, 0f, VW, VH, alphaOf(0xFFFFE082.toInt(), min(1f, megaFlash) * 0.6f))

        // вспышка бомбы
        if (bombT > 0f) c.box(0f, 0f, VW, VH, alphaOf(0xFFFFFFFF.toInt(), (bombT / 0.8f) * 0.5f))

        // надпись уровня
        if (bannerT > 0f) {
            val a = min(min(1f, (2.4f - bannerT) * 4f), min(1f, bannerT * 2.5f))
            c.label(bannerTitle, 960f, 480f, 96f, alphaOf(bannerCol, a))
            c.label(bannerSub, 960f, 550f, 42f, alphaOf(C_MUTED, a))
        }

        // тревога: мигающая красная рамка при появлении босса
        if (alertT > 0f) {
            val a = (0.18f + 0.18f * sin(app.time * 9f)) * min(1f, alertT)
            c.box(0f, 0f, VW, 22f, alphaOf(C_RED, a))
            c.box(0f, VH - 22f, VW, 22f, alphaOf(C_RED, a))
            c.box(0f, 0f, 22f, VH, alphaOf(C_RED, a))
            c.box(VW - 22f, 0f, 22f, VH, alphaOf(C_RED, a))
        }

        drawHud(c)
        if (perkMode) drawPerks(c)
    }
}

// ================================================================ ПРИЛОЖЕНИЕ: меню, состояния, модальные окна

class App(ctx: Context, private val exitApp: () -> Unit) {
    val context: Context = ctx.applicationContext
    val input = Input()
    val sfx = Sfx(ctx)
    init { Sprites.load(ctx) }
    val fx = Particles()
    val records = Records(ctx)
    var shake = 0f
    var time = 0f
    @Volatile var wantPause = false

    private val game = ShooterGame(this)
    private var difficulty = records.getInt("difficulty", 0).coerceIn(0, 2)

    init { game.setDifficulty(difficulty) }
    private var state = ST_MENU
    private var menuIdx = 0
    private var modalIdx = 0
    private var newRecord = false
    private val btnAnim = FloatArray(4)
    private val stars = Starfield(2, 50, 10f, 28f)

    private val itemsPause = arrayOf("Продолжить", "Начать заново", "В главное меню")
    private val itemsOver = arrayOf("Играть ещё раз", "В главное меню")
    private val itemsExit = arrayOf("Остаться", "Закрыть приложение")

    private val bgShader = LinearGradient(0f, 0f, 0f, VH, 0xFF0E1830.toInt(), 0xFF05070D.toInt(), Shader.TileMode.CLAMP)
    private val glowPink = RadialGradient(0f, 0f, 700f, alphaOf(C_PINK, 0.18f), alphaOf(C_PINK, 0f), Shader.TileMode.CLAMP)
    private val glowBlue = RadialGradient(0f, 0f, 760f, alphaOf(C_CYAN, 0.16f), alphaOf(C_CYAN, 0f), Shader.TileMode.CLAMP)

    private val menuBtnX = 100f
    private val menuBtnY = 475f
    private val menuBtnW = 560f
    private val menuBtnH = 96f
    private val menuBtnStep = 112f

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
                    if (k == K_BACK || k == K_PAUSE) openPause() else game.onPress(k)
                }
            }
            else -> modalKey(k, rep)
        }
    }

    private fun menuKey(k: Int, rep: Boolean) {
        when (k) {
            K_UP -> { menuIdx = (menuIdx + 3) % 4; sfx.play(S_NAV, 0.6f) }
            K_DOWN -> { menuIdx = (menuIdx + 1) % 4; sfx.play(S_NAV, 0.6f) }
            K_LEFT -> if (menuIdx == 1 && !rep) changeDiff(-1)
            K_RIGHT -> if (menuIdx == 1 && !rep) changeDiff(1)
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
                    val by = menuBtnY + i * menuBtnStep
                    if (x in menuBtnX..(menuBtnX + menuBtnW) && y in by..(by + menuBtnH)) {
                        menuIdx = i
                        activateMenu()
                        return
                    }
                }
            }
            ST_PLAY -> game.onTap(x, y)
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
        difficulty = (difficulty + d + 3) % 3
        records.putInt("difficulty", difficulty)
        game.setDifficulty(difficulty)
        sfx.play(S_NAV, 0.7f)
    }

    private fun activateMenu() {
        when (menuIdx) {
            0 -> {
                sfx.play(S_SELECT)
                startGame()
            }
            1 -> changeDiff(1)
            2 -> {
                sfx.enabled = !sfx.enabled
                sfx.play(S_SELECT)
            }
            else -> openExit()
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

    private fun startGame() {
        game.score = 0
        game.over = false
        game.reset()
        fx.clear()
        shake = 0f
        state = ST_PLAY
    }

    private fun toMenu() {
        state = ST_MENU
        fx.clear()
        shake = 0f
        sfx.play(S_NAV, 0.6f)
    }

    private fun finishGame() {
        newRecord = records.submit(game.id, game.score)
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
                1 -> startGame()
                else -> toMenu()
            }
            ST_OVER -> if (i == 0) startGame() else toMenu()
            ST_EXIT -> if (i == 0) { state = ST_MENU } else exitApp()
        }
    }

    // ---------------------------------------------------------------- рисование
    fun draw(c: Canvas) {
        val w = if (c.width > 0) c.width.toFloat() else RENDER_W.toFloat()
        val h = if (c.height > 0) c.height.toFloat() else RENDER_H.toFloat()
        c.drawColor(C_BG)
        c.scale(w / VW, h / VH)
        if (state == ST_MENU || state == ST_EXIT) {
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
        fillP.shader = bgShader
        c.drawRect(0f, 0f, VW, VH, fillP)
        fillP.shader = null
        c.drawBitmap(Sprites.bg, 0f, 0f, menuBgP)

        c.save()
        c.translate(420f + sin(time * 0.25f) * 120f, 300f + cos(time * 0.2f) * 60f)
        fillP.shader = glowPink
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
        c.label("TV ARCADE", 100f, 130f, 48f, C_ACCENT, Paint.Align.LEFT)
        c.label("КОСМОС", 100f, 270f, 140f, C_TEXT, Paint.Align.LEFT)
        c.label("Космический шутер", 104f, 330f, 40f, C_MUTED, Paint.Align.LEFT)

        // рекорд
        c.rbox(100f, 365f, 560f, 90f, 30f, alphaOf(C_PINK, 0.14f))
        c.rline(100f, 365f, 560f, 90f, 30f, alphaOf(C_PINK, 0.45f), 2f)
        c.label("Рекорд (" + D_NAMES[difficulty] + "): " + records.get(game.id), 380f, 424f, 38f, C_PINK)

        // кнопки
        for (i in 0 until 4) {
            val a = btnAnim[i]
            val by = menuBtnY + i * menuBtnStep
            val hi = when (i) { 1 -> D_COLORS[difficulty]; 3 -> C_RED; else -> C_ACCENT }
            c.save()
            c.translate(menuBtnX + menuBtnW / 2f, by + menuBtnH / 2f)
            val s = 1f + 0.05f * a
            c.scale(s, s)
            c.rbox(-menuBtnW / 2f, -menuBtnH / 2f, menuBtnW, menuBtnH, 30f, lerpColor(C_PANEL, C_PANEL_HI, a))
            c.rline(-menuBtnW / 2f, -menuBtnH / 2f, menuBtnW, menuBtnH, 30f, alphaOf(hi, 0.2f + 0.8f * a), 3f + 2f * a)
            val text = when (i) {
                0 -> "Играть"
                1 -> D_BTN[difficulty]
                2 -> if (sfx.enabled) "Звук: ВКЛ" else "Звук: ВЫКЛ"
                else -> "Выход"
            }
            c.label(text, 0f, 15f, if (i == 1) 40f else 46f, C_TEXT)
            c.restore()
        }
        c.label("Босс — каждый 5-й уровень", 100f, 950f, 30f, C_RED, Paint.Align.LEFT)
        c.label("Мини-босс — 3, 8, 13-й уровни…", 100f, 990f, 30f, C_AMBER, Paint.Align.LEFT)
        c.label("Золотое НЛО — гарантированные бонусы", 100f, 1030f, 28f, C_YELLOW, Paint.Align.LEFT)

        // справочник оружия и бонусов
        c.rbox(800f, 90f, 1020f, 900f, 36f, C_PILL)
        c.rline(800f, 90f, 1020f, 900f, 36f, 0x22FFFFFF, 2f)
        c.label("Оружие и бонусы", 840f, 160f, 44f, C_TEXT, Paint.Align.LEFT)
        for (col in 0 until 2) {
            val x0 = 850f + col * 490f
            for (row in 0 until 6) {
                val t = col * 6 + row
                val y = 255f + row * 125f
                c.pickupIcon(t, x0 + 30f, y)
                c.label(P_NAMES[t], x0 + 90f, y - 2f, 34f, C_TEXT, Paint.Align.LEFT)
                c.label(P_DESC[t], x0 + 90f, y + 34f, 24f, C_MUTED, Paint.Align.LEFT)
            }
        }
        c.label("Такое же оружие улучшается до 3 уровня", 840f, 950f, 28f, C_MUTED, Paint.Align.LEFT)

        if (state == ST_EXIT) drawModal(c)
    }

    private fun drawModal(c: Canvas) {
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
            ST_PAUSE -> { title = "ПАУЗА"; titleColor = C_AMBER; sub = "Уровень " + game.wave + "   " + D_NAMES[difficulty] }
            ST_OVER -> {
                title = "ИГРА ОКОНЧЕНА"; titleColor = C_RED
                sub = "Результат: " + game.score + "   Уровень " + game.wave
            }
            else -> { title = "ВЫХОД"; titleColor = C_TEXT; sub = "Закрыть игру?" }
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

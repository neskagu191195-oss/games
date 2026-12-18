package com.example.tvarcade

class SeaActivity : ShellActivity() {
    override fun createShell() = Shell(
        this, SeaGame(),
        "ГЛУБИНА", "Подводный шутер", 0xFF2979FF.toInt(),
        arrayOf("Стрелки — плавание, огонь автоматический", "OK — глубинная бомба, Назад — пауза")
    ) { runOnUiThread { finish() } }
}

class ArenaActivity : ShellActivity() {
    override fun createShell() = Shell(
        this, ArenaGame(),
        "НЕОН-АРЕНА", "Шутер с видом сверху", 0xFFE040FB.toInt(),
        arrayOf("Стрелки — движение, прицел автоматический", "OK — взрывная волна, Назад — пауза")
    ) { runOnUiThread { finish() } }
}

class TankActivity : ShellActivity() {
    override fun createShell() = Shell(
        this, TankGame(),
        "TANK BATTLE", "Танковая кампания с боссами", 0xFFFFB300.toInt(),
        arrayOf("Стрелки — движение и направление огня", "Огонь автоматический · OK — бомба · Назад — пауза")
    ) { runOnUiThread { finish() } }
}

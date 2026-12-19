package com.example.tvarcade

import android.content.Context

object Economy {
    private const val PREF = "tvarcade"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    fun coins(c: Context) = prefs(c).getInt("wallet", 0)
    fun level(c: Context) = (prefs(c).getInt("xp", 0) / 500) + 1
    fun xp(c: Context) = prefs(c).getInt("xp", 0)
    fun progress(c: Context, xpAdd: Int, coinAdd: Int) {
        val p = prefs(c)
        p.edit().putInt("xp", xp(c) + xpAdd).putInt("wallet", coins(c) + coinAdd).apply()
    }
    fun awardRun(c: Context, score: Int) {
        val baseReward = (score / 100).coerceIn(5, 250)
        val reward = if (owned(c, "coin_boost")) (baseReward * 1.2f).toInt() else baseReward
        progress(c, maxOf(20, score / 2), reward)
        if (score >= 1000) unlock(c, "score_1000")
        if (score >= 5000) unlock(c, "score_5000")
    }
    fun unlock(c: Context, id: String) {
        prefs(c).edit().putBoolean("ach_$id", true).apply()
    }
    fun has(c: Context, id: String) = prefs(c).getBoolean("ach_$id", false)
    fun buy(c: Context, id: String, cost: Int): Boolean {
        val p = prefs(c)
        val wallet = coins(c)
        if (wallet < cost || p.getBoolean("owned_$id", false)) return false
        p.edit().putInt("wallet", wallet-cost).putBoolean("owned_$id", true).apply()
        return true
    }
    fun owned(c: Context, id: String) = prefs(c).getBoolean("owned_$id", false)
}

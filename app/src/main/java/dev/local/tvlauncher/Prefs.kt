package dev.local.tvlauncher

import android.content.Context

/** Pinned favorites and recently launched apps, stored as comma separated package names. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private fun read(key: String): List<String> =
        sp.getString(key, "")!!.split(",").filter { it.isNotEmpty() }

    private fun write(key: String, list: List<String>) =
        sp.edit().putString(key, list.joinToString(",")).apply()

    val hasPinned: Boolean get() = sp.contains("pinned")
    fun pinned(): List<String> = read("pinned")
    fun setPinned(list: List<String>) = write("pinned", list)
    fun recents(): List<String> = read("recents")
    fun setRecents(list: List<String>) = write("recents", list)
    fun addRecent(pkg: String) = write("recents", (listOf(pkg) + recents().filter { it != pkg }).take(8))
}

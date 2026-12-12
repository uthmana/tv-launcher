package dev.local.tvlauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class AppEntry(
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val icon: ImageBitmap,
    /** White, single-colour version of [icon] for the dock (see [whiteGlyph]). */
    val glyph: ImageBitmap,
)

private fun Drawable.render(w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    setBounds(0, 0, w, h)
    draw(Canvas(bmp))
    return bmp
}

/**
 * Turns a colour app icon into a white glyph, like a system icon. Icons drawn on their own background
 * (Chrome's white square, a red tile...) would become a solid white block if simply tinted, so the
 * background colour is sampled at the middle of each edge and only pixels that differ from it are kept.
 * Icons on a transparent background keep their own outline.
 */
private fun whiteGlyph(src: Bitmap): Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    fun at(x: Int, y: Int) = px[y * w + x]
    val inset = (w * 0.08f).toInt()
    val samples = listOf(at(w / 2, inset), at(w / 2, h - 1 - inset), at(inset, h / 2), at(w - 1 - inset, h / 2))
    val opaqueSamples = samples.filter { (it ushr 24) > 200 }
    val hasBackground = opaqueSamples.size >= 3
    val bgR = opaqueSamples.map { (it shr 16) and 0xFF }.average()
    val bgG = opaqueSamples.map { (it shr 8) and 0xFF }.average()
    val bgB = opaqueSamples.map { it and 0xFF }.average()
    for (i in px.indices) {
        val c = px[i]
        val a = c ushr 24
        val outA = if (!hasBackground) a else {
            val d = Math.abs(((c shr 16) and 0xFF) - bgR) + Math.abs(((c shr 8) and 0xFF) - bgG) + Math.abs((c and 0xFF) - bgB)
            val keep = ((d - 70) * 3).coerceIn(0.0, 255.0)
            (keep * a / 255).toInt()
        }
        px[i] = (outA shl 24) or 0xFFFFFF
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
}

object AppRepository {
    /** Launchable apps (Leanback first, then plain launcher), excluding this launcher. Slow: call off the main thread. */
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val seen = HashSet<String>()
        val out = ArrayList<AppEntry>()
        for (category in listOf("android.intent.category.LEANBACK_LAUNCHER", Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(query, 0)) {
                val ai = ri.activityInfo
                if (ai.packageName == ctx.packageName || !seen.add(ai.packageName)) continue
                val iconBmp = ri.loadIcon(pm).render(128, 128)
                out += AppEntry(
                    label = ri.loadLabel(pm).toString(),
                    packageName = ai.packageName,
                    component = ComponentName(ai.packageName, ai.name),
                    icon = iconBmp.asImageBitmap(),
                    glyph = whiteGlyph(iconBmp).asImageBitmap(),
                )
            }
        }
        return out.sortedBy { it.label.lowercase() }
    }

    /** Starts the app; returns false if it couldn't be started (e.g. disabled or uninstalled since the list loaded). */
    fun launch(ctx: Context, app: AppEntry): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }

    /** True if [pkg] is still installed (enabled or not). Used to prune saved favorites and recents. */
    fun isInstalled(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}

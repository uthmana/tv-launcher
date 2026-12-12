package dev.local.tvlauncher

import android.content.Context
import android.content.Intent

/** A TV input (HDMI port, AV, tuner) that the launcher can switch to. */
data class InputSource(val label: String, val action: String)

/**
 * Input switching for Toptech/MediaTek TVs. The vendor TV app (com.toptech.tvmenu) switches the picture
 * when its MainActivity is started with one of its source actions, e.g. com.toptech.tv.action.HDMI2;
 * other values it understands include HDMI1, HDMI3, AV1, AV2, TV, ATV, DTV, VGA, YPBPR and USB.
 */
object InputSources {
    private const val TV_APP = "com.toptech.tvmenu"
    private const val TV_ACTIVITY = "com.toptech.tvmenu.MainActivity"
    private const val INPUT_PICKER = "com.toptech.tv.action.INPUT_ACTIVITY"

    /** Sources shown in the dock. Add more here, e.g. InputSource("HDMI 1", "com.toptech.tv.action.HDMI1"). */
    val dock = listOf(InputSource("HDMI 2", "com.toptech.tv.action.HDMI2"))

    /** Dock app that the source tile replaces; kept out of the dock whenever source tiles are shown. */
    const val REPLACED_DOCK_PACKAGE = "com.apedroid.hwkeyboardhelperdemo"

    /** True when this device has the vendor TV app, so the source tiles can work. */
    fun isAvailable(ctx: Context): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(TV_APP, 0) }.isSuccess

    /** Switches input; falls back to the TV's own input picker. Returns false if neither could be opened. */
    fun switchTo(ctx: Context, source: InputSource): Boolean {
        val direct = Intent(source.action)
            .setClassName(TV_APP, TV_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(direct) }.isSuccess) return true
        return runCatching { ctx.startActivity(Intent(INPUT_PICKER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
}

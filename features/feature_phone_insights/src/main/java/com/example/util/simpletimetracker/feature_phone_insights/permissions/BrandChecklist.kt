package com.example.util.simpletimetracker.feature_phone_insights.permissions

data class BrandChecklist(
    val brandName: String,
    val steps: List<String>,
    /** Candidate (package, class) pairs for the autostart screen, tried in order. */
    val autostartTargets: List<Pair<String, String>>,
)

/** Per-brand steps that keep background tracking alive. Based on public dontkillmyapp.com advice. */
object BrandChecklists {

    private val xiaomi = BrandChecklist(
        "Xiaomi / Redmi / POCO",
        listOf(
            "Open Autostart and switch ON for this app.",
            "Open App info > Battery saver and choose No restrictions.",
            "Open the Recents screen, long-press this app card and tap the lock icon.",
        ),
        listOf("com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity"),
    )

    private val oppo = BrandChecklist(
        "Oppo / Realme / OnePlus",
        listOf(
            "Allow Auto launch / Startup for this app.",
            "Open App info > Battery usage and allow background activity.",
            "Open the Recents screen, pull down on this app card (or tap the lock) to lock it.",
        ),
        listOf(
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        ),
    )

    private val vivo = BrandChecklist(
        "Vivo / iQOO",
        listOf(
            "Allow Autostart for this app.",
            "Open Battery > Background power consumption and choose High background power / Allow.",
            "Open the Recents screen and lock this app card.",
        ),
        listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
        ),
    )

    private val samsung = BrandChecklist(
        "Samsung",
        listOf(
            "Open Battery > Background usage limits and remove this app from Sleeping / Deep sleeping apps.",
            "Open App info > Battery and choose Unrestricted.",
            "Open the Recents screen, tap the app icon on its card and choose Keep open.",
        ),
        emptyList(),
    )

    private val generic = BrandChecklist(
        "Your phone",
        listOf(
            "Open App info > Battery and choose Unrestricted (or No restrictions).",
            "If your phone has an Autostart or Auto-launch list, switch this app ON.",
            "Keep this app locked in the Recents screen if your phone offers that.",
        ),
        emptyList(),
    )

    fun forManufacturer(manufacturer: String): BrandChecklist {
        val m = manufacturer.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> xiaomi
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> oppo
            m.contains("vivo") || m.contains("iqoo") -> vivo
            m.contains("samsung") -> samsung
            else -> generic
        }
    }
}

package com.example.util.simpletimetracker.feature_phone_insights.domain

object CategoryMapper {

    // Values of android.content.pm.ApplicationInfo.CATEGORY_*
    const val SYSTEM_GAME = 0
    const val SYSTEM_AUDIO = 1
    const val SYSTEM_VIDEO = 2
    const val SYSTEM_IMAGE = 3
    const val SYSTEM_SOCIAL = 4
    const val SYSTEM_NEWS = 5
    const val SYSTEM_PRODUCTIVITY = 7

    private val packageHints: List<Pair<AppCategory, List<String>>> = listOf(
        AppCategory.COMMUNICATION to listOf(
            "whatsapp", "telegram", "messaging", "mms", "dialer", "contacts", "signal", "viber", "skype",
        ),
        AppCategory.SOCIAL to listOf(
            "instagram", "facebook", "twitter", "snapchat", "linkedin", "reddit", "pinterest", "threads",
            "sharechat", "tiktok",
        ),
        AppCategory.SHOPPING to listOf(
            "amazon", "flipkart", "myntra", "meesho", "ajio", "swiggy", "zomato", "bigbasket", "blinkit",
        ),
        AppCategory.LEARNING to listOf(
            "duolingo", "coursera", "udemy", "khanacademy", "byjus", "unacademy", "classroom",
        ),
        AppCategory.ENTERTAINMENT to listOf(
            "youtube", "netflix", "hotstar", "spotify", "primevideo", "jiocinema", "gaana",
        ),
        AppCategory.WORK to listOf(
            "gmail", "outlook", "slack", "teams", "docs", "sheets", "drive", "zoho", "notion", "calendar",
        ),
    )

    fun fromSystemCategory(systemCategory: Int): AppCategory? = when (systemCategory) {
        SYSTEM_GAME -> AppCategory.GAMES
        SYSTEM_AUDIO, SYSTEM_VIDEO, SYSTEM_IMAGE -> AppCategory.ENTERTAINMENT
        SYSTEM_SOCIAL -> AppCategory.SOCIAL
        SYSTEM_NEWS -> AppCategory.LEARNING
        SYSTEM_PRODUCTIVITY -> AppCategory.WORK
        else -> null
    }

    fun fromPackageName(packageName: String): AppCategory? {
        val name = packageName.lowercase()
        return packageHints.firstOrNull { (_, hints) -> hints.any { name.contains(it) } }?.first
    }

    /** Priority: user override, package-name hint for messaging, Android category, hint, Other. */
    fun map(packageName: String, systemCategory: Int, userOverride: AppCategory?): AppCategory {
        return userOverride
            ?: fromSystemCategory(systemCategory)
            ?: fromPackageName(packageName)
            ?: AppCategory.OTHER
    }
}

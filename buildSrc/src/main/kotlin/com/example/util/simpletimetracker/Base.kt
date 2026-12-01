package com.example.util.simpletimetracker

object Base {
    const val applicationId = "in.itechfixr.sutra"
    const val namespace = "com.example.util.simpletimetracker"

    // Raise by 2 to account for wear version code.
    const val versionCode = 159
    const val versionName = "1.4.2"
    const val minSDK = 24
    const val currentSDK = 36

    const val versionCodeWear = versionCode + 1
    const val versionNameWear = versionName + "w"
    const val minSDKWear = 26
    const val currentSDKWear = currentSDK
    const val targetSDKWear = 35

    // Raise after wear api changes.
    const val wearApiVersion = 9
}

-dontobfuscate

-ignorewarnings
-dontwarn
# Desugared java.time helpers are called from app code (TimeZone.toZoneId); keep them whole in the test apk.
-keep class j$.util.** { *; }

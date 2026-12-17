package io.github.anasdahrog0.onecleanpro

/**
 * The set used for the very first run, before he has picked anything:
 * the heavy, cache-hungry apps people usually mean, limited to what is installed.
 */
object DefaultApps {

    private val COMMON = listOf(
        "com.whatsapp",
        "com.facebook.katana",
        "com.instagram.android",
        "com.android.chrome",
        "org.telegram.messenger",
        "com.google.android.youtube",
        "com.facebook.orca",
        "com.twitter.android",
        "com.snapchat.android",
        "com.zhiliaoapp.musically",
        "com.google.android.apps.maps",
        "com.google.android.gm",
        "com.spotify.music",
        "com.linkedin.android",
        "com.google.android.apps.photos",
        "com.viber.voip"
    )

    fun pick(installed: Set<String>): Set<String> = COMMON.filter { installed.contains(it) }.toSet()
}

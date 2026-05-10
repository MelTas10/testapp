package com.couplecalc.secret.prefs

import android.content.Context

object Prefs {
    private const val NAME = "couple_calc_prefs"
    private const val K_PAIR_RAW = "pair_raw"
    private const val K_DISPLAY_NAME = "display_name"
    private const val K_PHOTO_URL = "photo_url"

    fun pairRaw(context: Context): String? =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(K_PAIR_RAW, null)

    fun setPairRaw(context: Context, value: String) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(K_PAIR_RAW, value)
            .apply()
    }

    fun displayName(context: Context): String? =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(K_DISPLAY_NAME, null)

    fun setDisplayName(context: Context, value: String) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(K_DISPLAY_NAME, value)
            .apply()
    }

    fun photoUrl(context: Context): String? =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(K_PHOTO_URL, null)

    fun setPhotoUrl(context: Context, value: String?) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString(K_PHOTO_URL, value)
            .apply()
    }
}

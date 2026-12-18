package com.fidelity.cards.utils

import android.content.Context

object AppPreferences {
    private const val PREFS = "fidelcard_app_prefs"

    private const val KEY_BACK_FULL_MODE       = "back_full_mode"
    private const val KEY_SEPARATE_GALLERY     = "separate_gallery"
    private const val KEY_SHOW_FAVORITES       = "show_favorites"
    private const val KEY_SHOW_PRESET_COMPANIES = "show_preset_companies"
    private const val KEY_MEDIA_PERM_ASKED     = "media_perm_asked"

    fun isBackFullMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BACK_FULL_MODE, false)
    fun setBackFullMode(context: Context, v: Boolean) =
        prefs(context).edit().putBoolean(KEY_BACK_FULL_MODE, v).apply()

    /**
     * Separate gallery ON  → show Camera/Gallery dialog (user chooses)
     * Separate gallery OFF → go directly to camera (camera app handles gallery internally)
     * Default: OFF (camera only, no dialog)
     */
    fun isSeparateGallery(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SEPARATE_GALLERY, false)
    fun setSeparateGallery(context: Context, v: Boolean) =
        prefs(context).edit().putBoolean(KEY_SEPARATE_GALLERY, v).apply()

    /** Persists the "show favorites only" toggle across app restarts */
    fun isShowFavorites(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_FAVORITES, false)
    fun setShowFavorites(context: Context, v: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_FAVORITES, v).apply()

    /**
     * Show preset companies ON  → show company list when pressing +
     * Show preset companies OFF → go directly to "New Card" flow
     * Default: ON
     */
    fun isShowPresetCompanies(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_PRESET_COMPANIES, true)
    fun setShowPresetCompanies(context: Context, v: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_PRESET_COMPANIES, v).apply()

    /** The gallery-thumbnail permission is requested only once, never nagging the user. */
    fun wasMediaPermissionAsked(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MEDIA_PERM_ASKED, false)
    fun setMediaPermissionAsked(context: Context, v: Boolean) =
        prefs(context).edit().putBoolean(KEY_MEDIA_PERM_ASKED, v).apply()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

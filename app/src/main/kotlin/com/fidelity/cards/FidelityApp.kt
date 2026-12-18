package com.fidelity.cards

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.fidelity.cards.utils.LocaleHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class FidelityApp : Application() {
    override fun attachBaseContext(base: Context) =
        super.attachBaseContext(LocaleHelper.wrap(base))

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        LocaleHelper.wrap(this)
    }
}

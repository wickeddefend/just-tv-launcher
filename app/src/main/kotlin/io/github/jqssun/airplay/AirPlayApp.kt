package io.github.jqssun.airplay

import android.app.Application
import com.gathin.tvhome.AirPlaySettingsPanel
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AirPlayApp : Application(), AirPlaySettingsPanel.Host {
    override fun bindAirPlaySettings(panel: AirPlaySettingsPanel): Runnable = AirPlaySettings(panel).bind()
}

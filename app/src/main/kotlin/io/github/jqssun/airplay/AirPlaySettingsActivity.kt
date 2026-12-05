package io.github.jqssun.airplay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.Surface
import io.github.jqssun.airplay.ui.SettingsScreen
import io.github.jqssun.airplay.ui.theme.AirPlayTheme
import io.github.jqssun.airplay.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

/** Settings are deliberately independent of the cast window and receiver lifecycle. */
@AndroidEntryPoint
class AirPlaySettingsActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AirPlayTheme { Surface { SettingsScreen(viewModel) } }
        }
    }
}

package io.github.jqssun.airplay

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.gathin.tvhome.AirPlaySettingsPanel
import io.github.jqssun.airplay.service.ReceiverName

/** Binds the launcher rows to the same typed settings used by the receiver. */
internal class AirPlaySettings(private val panel: AirPlaySettingsPanel) {
    private val activity = panel.activity()
    private val prefs = activity.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    fun bind(): Runnable {
        val (left, right) = panel.mainColumns()
        val connection = left.section(text(R.string.airplay_section_receiver))
        connection.field(R.string.setting_server_name, Prefs.SERVER_NAME, hint = {
            ReceiverName.resolve(activity, "")
        }, display = { ReceiverName.resolve(activity, it) })
        connection.toggle(R.string.setting_require_pin, Prefs.REQUIRE_PIN)
        var requested = false
        val network = connection.action(text(R.string.local_network_label)) {
            if (!requested || activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK)) {
                requested = true
                activity.requestPermissions(arrayOf(Manifest.permission.ACCESS_LOCAL_NETWORK), NETWORK_REQUEST)
            } else {
                openSystem(activity.appSettingsIntent())
            }
        }

        val playback = right.section(text(R.string.airplay_section_playback))
        lateinit var overlay: TextView
        fun refreshOverlay() {
            val needsOverlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                prefs[Prefs.LAUNCH_ON_CONNECT] && !Settings.canDrawOverlays(activity)
            overlay.visibility = if (needsOverlay) View.VISIBLE else View.GONE
        }
        playback.toggle(text(R.string.setting_launch_on_connect), prefs[Prefs.LAUNCH_ON_CONNECT]) {
            Prefs.LAUNCH_ON_CONNECT.write(prefs, it)
            refreshOverlay()
        }
        playback.toggle(R.string.setting_close_cast_window, Prefs.CLOSE_CAST_WINDOW)
        overlay = playback.action(text(R.string.setting_launch_on_connect_no_permission)) {
            openSystem(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", activity.packageName, null)))
        }

        panel.advanced(text(R.string.airplay_show_advanced), ::advanced)
        return Runnable {
            network.visibility = if (activity.hasLocalNetwork()) View.GONE else View.VISIBLE
            refreshOverlay()
        }
    }

    private fun advanced(content: AirPlaySettingsPanel) {
        content.section(text(R.string.section_connection)).apply {
            field(R.string.setting_server_port, Prefs.SERVER_PORT, numeric = true, hint = { "1–65535" })
            choose(R.string.setting_discovery, Prefs.USB_ONLY, listOf(
                false to text(R.string.chip_all_networks),
                true to text(R.string.chip_usb_only)
            ))
            toggle(R.string.setting_allow_new_conn, Prefs.ALLOW_NEW_CONN)
            toggle(R.string.setting_boot_auto_start, Prefs.BOOT_AUTO_START)
            toggle(R.string.setting_run_in_background, Prefs.RUN_IN_BACKGROUND)
        }

        content.section(text(R.string.section_display)).apply {
            choose(R.string.setting_resolution, Prefs.RESOLUTION, listOf(
                Prefs.AUTO to text(R.string.chip_auto),
                "1280x720" to "720p",
                "1920x1080" to "1080p",
                "3840x2160" to "4K",
                Prefs.PORTRAIT to text(R.string.chip_device_portrait),
                Prefs.LANDSCAPE to text(R.string.chip_device_landscape)
            ), customHint = text(R.string.setting_resolution_placeholder))
            choose(R.string.setting_max_fps, Prefs.MAX_FPS, listOf(24, 30, 60, 120).map {
                it to it.toString()
            }, customHint = text(R.string.setting_max_fps_placeholder), numeric = true)
            toggle(R.string.setting_overscanned, Prefs.OVERSCANNED)
            toggle(R.string.setting_keep_screen_on, Prefs.KEEP_SCREEN_ON)
            choose(R.string.setting_h265, Prefs.H265, triState())
        }

        content.section(text(R.string.section_decode)).apply {
            toggle(R.string.setting_sw_alac, Prefs.FORCE_SW_ALAC)
            toggle(R.string.setting_sw_aac, Prefs.FORCE_SW_AAC)
            toggle(R.string.setting_sync_client_volume, Prefs.SYNC_CLIENT_VOLUME)
            val offset = Prefs.RAOP_PLAYOUT_OFFSET_MS
            val label = text(R.string.setting_raop_playout_offset_ms)
            slider(label, offset.range.first, offset.range.last, 10, prefs[offset], { value ->
                activity.getString(R.string.airplay_row_value, label, activity.getString(R.string.airplay_signed_ms, value))
            }) { value -> offset.write(prefs, value) }
        }

        content.advanced(text(R.string.section_developer)) { developer ->
            developer.section(text(R.string.section_server)).apply {
                toggle(R.string.setting_auto_start, Prefs.AUTO_START)
                toggle(R.string.setting_advertise_video, Prefs.ADVERTISE_VIDEO)
                toggle(R.string.setting_advertise_mirroring, Prefs.ADVERTISE_MIRRORING)
                toggle(R.string.setting_advertise_audio, Prefs.ADVERTISE_AUDIO)
                toggle(R.string.setting_alac, Prefs.ALAC_ENABLED)
                toggle(R.string.setting_aac, Prefs.AAC_ENABLED)
            }
            developer.section(text(R.string.section_decode)).apply {
                toggle(R.string.setting_key_allow_frame_drop, Prefs.KEY_ALLOW_FRAME_DROP)
                toggle(R.string.setting_enforce_sdr, Prefs.ENFORCE_SDR)
                toggle(R.string.setting_realtime_decoder_priority, Prefs.KEY_PRIORITY)
                choose(R.string.setting_operating_rate, Prefs.OPERATING_RATE, triState())
                toggle(R.string.setting_low_latency, Prefs.LOW_LATENCY)
                toggle(R.string.setting_scheduled_output_buffer_release, Prefs.SCHEDULED_OUTPUT_BUFFER_RELEASE)
                field(R.string.setting_audio_delay, Prefs.AUDIO_LATENCY_MS, numeric = true,
                    hint = { text(R.string.airplay_delay_hint) },
                    display = { if (it < 0) text(R.string.chip_auto) else "$it ms" })
                toggle(R.string.setting_audio_auto_buffer, Prefs.AUDIO_AUTO_BUFFER)
                val names = activity.resources.getStringArray(R.array.audio_adaptive_step_names)
                choose(R.string.airplay_audio_adaptive_label, Prefs.AUDIO_ADAPTIVE_STEP,
                    Prefs.ADAPTIVE_PERCENTILES.mapIndexed { i, percentile ->
                        i to activity.getString(R.string.audio_adaptive_value, percentile, names[i])
                    })
                field(R.string.setting_audio_cushion_ms, Prefs.AUDIO_CUSHION_MS, numeric = true)
                field(R.string.setting_raop_correction_threshold_ms, Prefs.RAOP_CORRECTION_THRESHOLD_MS,
                    numeric = true, hint = { "1–250" }, display = { "$it ms" })
                field(R.string.setting_oboe_buffer_frames, Prefs.OBOE_BUFFER_FRAMES, numeric = true)
            }
            developer.section(text(R.string.airplay_section_diagnostics)).apply {
                toggle(R.string.setting_debug_overlay, Prefs.DEBUG_ENABLED)
                toggle(R.string.setting_benchmark_log, Prefs.BENCHMARK_LOG)
            }
        }
    }

    private fun text(id: Int) = activity.getString(id)

    private fun triState() = listOf(
        Prefs.AUTO to text(R.string.chip_auto), Prefs.ON to text(R.string.chip_on), Prefs.OFF to text(R.string.chip_off)
    )

    private fun AirPlaySettingsPanel.toggle(label: Int, pref: BoolPref) {
        toggle(text(label), prefs[pref]) { pref.write(prefs, it) }
    }

    private fun <T : Any> AirPlaySettingsPanel.field(
        label: Int, pref: Pref<T>, numeric: Boolean = false, hint: () -> String = { "" },
        display: (T) -> String = { it.toString() },
    ) {
        fun summary() = activity.getString(R.string.airplay_row_value, text(label), display(prefs[pref]))
        lateinit var row: TextView
        row = action(summary()) {
            edit(text(label), prefs[pref].toString(), hint(), numeric) { value ->
                val valid = pref.parse(value)?.let { prefs[pref] == it || pref.write(prefs, it) } ?: false
                if (valid) row.text = summary()
                valid
            }
        }
    }

    private fun <T : Any> AirPlaySettingsPanel.choose(
        label: Int, pref: Pref<T>, options: List<Pair<T, String>>,
        customHint: String? = null, numeric: Boolean = false,
    ) {
        fun summary(): String {
            val value = prefs[pref]
            val description = options.firstOrNull { it.first == value }?.second ?: value.toString()
            return activity.getString(R.string.airplay_row_value, text(label), description)
        }
        val labels = options.map { it.second } + listOfNotNull(customHint?.let { text(R.string.chip_custom) })
        lateinit var row: TextView
        row = action(summary()) {
            val current = options.indexOfFirst { it.first == prefs[pref] }
            choices(text(label), labels.toTypedArray(), if (current < 0 && customHint != null) options.size else current) { i ->
                if (i < options.size) {
                    val value = options[i].first
                    if (value != prefs[pref]) pref.write(prefs, value)
                    row.text = summary()
                } else if (customHint != null) {
                    edit(text(label), if (current < 0) prefs[pref].toString() else "", customHint, numeric) { raw ->
                        val valid = pref.parse(raw)?.let { prefs[pref] == it || pref.write(prefs, it) } ?: false
                        if (valid) row.text = summary()
                        valid
                    }
                }
            }
        }
    }

    private fun openSystem(intent: Intent) {
        for (candidate in listOf(intent, activity.appSettingsIntent())) {
            try {
                activity.startActivity(candidate)
                return
            } catch (_: ActivityNotFoundException) {
                // Older TV firmware may only expose the App info entry point.
            } catch (_: SecurityException) {
                // Some TV firmwares block direct navigation to a permission screen.
            }
        }
        Toast.makeText(activity, text(R.string.airplay_system_settings_unavailable), Toast.LENGTH_LONG).show()
    }

    private companion object { const val NETWORK_REQUEST = 707 }
}

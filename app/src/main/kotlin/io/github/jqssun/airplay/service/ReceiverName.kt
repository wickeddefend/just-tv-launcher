package io.github.jqssun.airplay.service

import android.content.Context
import android.os.Build
import android.provider.Settings

internal object ReceiverName {
    private const val DEVICE_NAME = "device_name"
    private const val LEGACY_DEFAULT = "CleanYourTV AirPlay"
    // RAOP prefixes its service name with an address and @; leave room in the 63-byte DNS label.
    private const val MAX_UTF8_BYTES = 48

    fun resolve(context: Context, configured: String): String {
        val explicit = configured.takeUnless { it.trim() == LEGACY_DEFAULT }
        val deviceName = runCatching {
            Settings.Global.getString(context.contentResolver, DEVICE_NAME)
        }.getOrNull()
        val manufacturer = Build.MANUFACTURER
            .takeUnless { it.isBlank() || it.equals("unknown", ignoreCase = true) }
        return sequenceOf(explicit, deviceName, manufacturer?.let { "$it TV" }, "Android TV")
            .mapNotNull { it?.let(::dnsName)?.takeIf(String::isNotEmpty) }
            .first()
    }

    private fun dnsName(value: String): String = buildString {
        val clean = value.filterNot { Character.isISOControl(it) }.trim()
        var bytes = 0
        var index = 0
        while (index < clean.length) {
            val part = String(Character.toChars(clean.codePointAt(index)))
            val count = part.toByteArray(Charsets.UTF_8).size
            if (bytes + count > MAX_UTF8_BYTES) break
            append(part)
            bytes += count
            index += part.length
        }
    }.trimEnd()
}

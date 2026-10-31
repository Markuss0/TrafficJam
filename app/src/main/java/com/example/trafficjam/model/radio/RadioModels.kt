package com.example.trafficjam.model.radio

/** Channel 9 is for emergencies only, as on CB radio. */
const val EMERGENCY_CHANNEL = "9"
/** Quick choices; any number 1-9999 or a name with 2-30 characters works too. */
val QUICK_CHANNELS = listOf("9", "19", "1", "40")
/** Same limit as the server. */
const val MAX_TRANSMISSION_MS = 20_000

/** The own channel (null = radio off) and how many other drivers nearby listen on it. */
data class RadioStatus(val channel: String?, val listeners: Int, val rangeKm: Int = DEFAULT_RANGE_KM)

/** `rangeKm` null keeps the current range on the server. */
data class RadioChannelRequest(val channel: String?, val rangeKm: Int? = null)

/** A message arrives only when the distance fits both the sender's and the listener's range. */
const val DEFAULT_RANGE_KM = 30
const val MAX_RANGE_KM = 50

data class RadioSendResult(val listeners: Int)

/** Text of an own radio message, transcribed on the phone, for the server's filter. */
data class RadioTranscriptRequest(val transcript: String)

/** A channel with listeners in range. */
data class ActiveRadioChannel(val channel: String, val listeners: Int)

data class ActiveRadioChannelsResponse(val channels: List<ActiveRadioChannel>)

/** A live radio message; it exists only in memory and is deleted after playing. */
data class RadioTransmission(
    val id: String,
    /** Free channel, or null for a jam group's own channel. */
    val channel: String?,
    val groupId: String?,
    val senderUserId: String,
    val senderName: String,
    val durationMs: Int,
    val audio: ByteArray
) {
    override fun equals(other: Any?): Boolean = other is RadioTransmission && other.id == id
    override fun hashCode(): Int = id.hashCode()
}

/** Same cleaning as the server: numbers without leading zeros, names lower case with single spaces. */
fun normalizeRadioChannel(input: String): String? {
    val text = input.replace(Regex("[\\p{Cc}\\p{Cf}]"), "").replace(Regex("\\s+"), " ").trim().lowercase()
    if (text.matches(Regex("\\d+"))) {
        val number = text.toIntOrNull() ?: return null
        return if (number in 1..9_999) number.toString() else null
    }
    return text.takeIf { it.codePointCount(0, it.length) in 2..30 }
}

/** Channel 19 is the classic trucker channel on CB radio. */
const val TRUCKER_CHANNEL = "19"

/** Name channel for truckers on the current road, e.g. "trucker a2"; just the word when the road is unknown. */
fun truckerChannelName(word: String, road: String?): String? =
    road?.takeIf { it.isNotBlank() }?.let { normalizeRadioChannel("$word $it") } ?: normalizeRadioChannel(word)

/** Standard CB frequencies (MHz) of channels 1 to 40, as on real CB radios (channels 23-25 are out of order). */
private val CB_FREQUENCIES_KHZ = intArrayOf(
    26_965, 26_975, 26_985, 27_005, 27_015, 27_025, 27_035, 27_055, 27_065, 27_075,
    27_085, 27_105, 27_115, 27_125, 27_135, 27_155, 27_165, 27_175, 27_185, 27_205,
    27_215, 27_225, 27_255, 27_235, 27_245, 27_265, 27_275, 27_285, 27_295, 27_305,
    27_315, 27_325, 27_335, 27_345, 27_355, 27_365, 27_375, 27_385, 27_395, 27_405
)

/** "27,185 MHz" for channels 1-40 (decimal sign of the app language), null for other channels. */
fun cbFrequency(channel: String, locale: java.util.Locale = java.util.Locale.getDefault()): String? {
    val number = channel.toIntOrNull() ?: return null
    val khz = CB_FREQUENCIES_KHZ.getOrNull(number - 1) ?: return null
    return String.format(locale, "%.3f MHz", khz / 1_000.0)
}

/** "Kanal 19 · 27,185 MHz" or "Kanal „trucker graz“" in the app language. */
fun radioChannelLabel(resources: android.content.res.Resources, channel: String): String {
    val label = resources.getString(
        if (channel.all(Char::isDigit)) com.example.trafficjam.R.string.radio_channel_number
        else com.example.trafficjam.R.string.radio_channel_name,
        channel
    )
    return cbFrequency(channel)?.let { "$label · $it" } ?: label
}

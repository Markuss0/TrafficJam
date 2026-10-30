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

/** "Kanal 19" or "Kanal „trucker graz“" in the app language. */
fun radioChannelLabel(resources: android.content.res.Resources, channel: String): String =
    resources.getString(
        if (channel.all(Char::isDigit)) com.example.trafficjam.R.string.radio_channel_number
        else com.example.trafficjam.R.string.radio_channel_name,
        channel
    )

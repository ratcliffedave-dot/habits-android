package habits.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** A problem report or idea the user sent from this phone. Kept on the phone only. */
@Serializable
data class SentReport(
    val id: String,
    val kind: String,
    val sentAt: Long,
    /** First words of the message, so the user can recognise it in the list. */
    val summary: String,
    /** The app version that fixed it, once the user has been told. */
    val fixedIn: String? = null,
)

object Reports {
    // No 0/O or 1/I/L, so a reference read out over the phone or typed into an email cannot be mistaken.
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private val ID = Regex("HAB-[A-Z0-9]{4}")
    private val json = Json { ignoreUnknownKeys = true }

    fun newId(random: Random = Random.Default, taken: Collection<String> = emptyList()): String {
        while (true) {
            val id = "HAB-" + (1..4).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
            if (id !in taken) return id
        }
    }

    fun isId(s: String) = ID.matches(s)

    fun summary(message: String): String {
        val one = message.trim().replace(Regex("\\s+"), " ")
        return if (one.length <= 60) one else one.take(57).trimEnd() + "..."
    }

    /**
     * Reads the list of fixed reports shipped with each version, one per line:
     * `HAB-7F3K 1.0.1`. Blank lines and lines starting with # are ignored, as is anything malformed.
     */
    fun parseFixed(lines: List<String>): Map<String, String> =
        lines.map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size == 2 && isId(parts[0])) parts[0] to parts[1] else null
            }.toMap()

    /** Reports from this phone that this version fixes and that the user has not yet been told about. */
    fun newlyFixed(sent: List<SentReport>, fixed: Map<String, String>): List<SentReport> =
        sent.filter { it.fixedIn == null && it.id in fixed }.map { it.copy(fixedIn = fixed.getValue(it.id)) }

    /** [sent] with [told] marked as fixed. */
    fun markTold(sent: List<SentReport>, told: List<SentReport>): List<SentReport> {
        val byId = told.associateBy { it.id }
        return sent.map { byId[it.id] ?: it }
    }

    fun encode(list: List<SentReport>): String = json.encodeToString(ListSerializer(SentReport.serializer()), list)

    fun decode(text: String?): List<SentReport> =
        if (text.isNullOrBlank()) emptyList()
        else try { json.decodeFromString(ListSerializer(SentReport.serializer()), text) } catch (e: Exception) { emptyList() }
}

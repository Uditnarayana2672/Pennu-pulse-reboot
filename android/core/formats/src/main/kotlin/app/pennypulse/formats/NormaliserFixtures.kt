package app.pennypulse.formats

import kotlinx.serialization.Serializable

/**
 * Normaliser fixture file v1 (P13 D5, docs/formats/normaliser-fixtures.md): handwritten messages and the candidates code must
 * find in them. One file per language under `core/formats/src/test/resources/normaliser/`. The same files feed the local-model
 * training repo later, so the format only grows (new optional fields), like every frozen format here.
 *
 * Amounts are minor units (paise) in the order their words appear; [computed] are the products and remainders code adds; [dates]
 * are ISO dates in order; [times] are "HH:mm"; [strong] lists the amounts with ₹, rs or rupees written next to them.
 */
@Serializable
data class NormaliserFixtureFile(val v: Int, val language: String, val cases: List<NormaliserCase>)

@Serializable
data class NormaliserCase(
    val text: String,
    val today: String,
    val amounts: List<Long> = emptyList(),
    val computed: List<Long> = emptyList(),
    val dates: List<String> = emptyList(),
    val times: List<String> = emptyList(),
    val strong: List<Long> = emptyList(),
    val note: String = "",
    val dateRanges: List<NormaliserDateRange>? = null,
)

@Serializable
data class NormaliserDateRange(val from: String? = null, val to: String? = null, val weekdays: List<String> = emptyList(), val period: String? = null)

object NormaliserFixtures {
    const val VERSION = 1

    fun parse(json: String): NormaliserFixtureFile = FormatJson.decodeFromString(NormaliserFixtureFile.serializer(), json)
}

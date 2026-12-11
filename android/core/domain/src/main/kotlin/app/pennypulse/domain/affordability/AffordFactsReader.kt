package app.pennypulse.domain.affordability

import app.pennypulse.domain.result.PennyResult

/** Port: reads everything the affordability engine needs in one consistent snapshot (N5). Implemented over Room in :core:data. */
fun interface AffordFactsReader {
    suspend fun read(): PennyResult<AffordFacts>
}

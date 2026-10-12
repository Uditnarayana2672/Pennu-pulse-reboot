package app.pennypulse.domain.accounts

import app.pennypulse.domain.category.NameNormalizer

object AccountRules {
    val offeredTypes: Set<String> = setOf("cash", "bank", "wallet")

    fun normalizedName(name: String): String {
        val normalized = NameNormalizer.normalize(name).replace(Regex("\\s+"), " ")
        require(normalized.isNotBlank()) { "Account name is required" }
        return normalized
    }

    fun validateType(type: String, existingType: String?) {
        require(type in offeredTypes || type == existingType) { "Choose cash, bank or wallet; legacy account types can only be preserved" }
    }

    fun requireUnreferenced(referenceCount: Int) {
        check(referenceCount == 0) { "$referenceCount transactions still point at this account (including deleted transactions). Archive it instead." }
    }
}

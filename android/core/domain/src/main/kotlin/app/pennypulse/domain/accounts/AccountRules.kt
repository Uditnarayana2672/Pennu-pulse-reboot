package app.pennypulse.domain.accounts

import app.pennypulse.domain.category.NameNormalizer

object AccountRules {
    val offeredTypes: Set<String> = setOf("cash", "bank", "wallet")

    fun normalizedName(name: String): String {
        val normalized = NameNormalizer.normalize(name).replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) throw AccountProblem.NAME_REQUIRED.input("Account name is required")
        return normalized
    }

    fun validateType(type: String, existingType: String?) {
        if (type !in offeredTypes && type != existingType) {
            throw AccountProblem.TYPE_NOT_OFFERED.input("Choose cash, bank or wallet; legacy account types can only be preserved")
        }
    }

    fun requireUnreferenced(referenceCount: Int) {
        if (referenceCount != 0) {
            throw AccountProblem.IN_USE.state(
                "$referenceCount transactions still point at this account (including deleted transactions). Archive it instead.",
                referenceCount.toString(),
            )
        }
    }
}

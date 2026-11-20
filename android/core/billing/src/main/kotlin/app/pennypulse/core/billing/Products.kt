package app.pennypulse.core.billing

/** The five Play products (S6-C13). The ids are fixed in the Play Console and can never change. */
enum class Product(val id: String, val isSubscription: Boolean) {
    PRO_MONTHLY("pro_monthly", true),
    PRO_YEARLY("pro_yearly", true),
    MAX_MONTHLY("max_monthly", true),
    MAX_YEARLY("max_yearly", true),

    /** The one-time local model pack, lifetime (PP-D53). A separate purchase from any plan (PP-D82). */
    SLM_PACK("slm_pack", false),
    ;

    companion object {
        fun byId(id: String): Product? = entries.firstOrNull { it.id == id }
    }
}

/** What Play says a product costs, shown as Play formats it. Prices are never written in the app (PP-D83). */
data class PlayPrice(val formatted: String, val micros: Long, val currencyCode: String)

data class Prices(val byProduct: Map<Product, PlayPrice> = emptyMap()) {
    operator fun get(product: Product): PlayPrice? = byProduct[product]
}

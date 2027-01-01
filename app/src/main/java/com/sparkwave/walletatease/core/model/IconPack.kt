package com.sparkwave.walletatease.core.model

import android.content.res.AssetManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class IconDef(
    val key: String,
    val label: String,
    val tags: List<String>,
    val paths: List<String>
)

@Serializable
internal data class Pack(
    val id: String,
    val icons: List<IconDef>
)

@Serializable
internal data class IconPacks(
    val version: Int,
    val packs: List<Pack>
) {
    private val packMap: Map<String, Pack> by lazy {
        packs.associateBy { it.id }
    }

    private val iconMap: Map<String, IconDef> by lazy {
        packs.flatMap { pack -> pack.icons.map { it.key to it } }.toMap()
    }

    val allKeys: Set<String> by lazy {
        iconMap.keys
    }

    fun pack(id: String): Pack? = packMap[id]

    fun icon(key: String): IconDef? = iconMap[key]

    companion object {
        fun parse(json: String): IconPacks {
            val jsonParser = Json { ignoreUnknownKeys = true }
            return jsonParser.decodeFromString(json)
        }
    }
}

/**
 * Holds the icon packs read from `assets/icon_packs.json`.
 * The app installs it in `WalletAtEaseApplication.onCreate`, and `WalletAtEaseTheme` installs it for Compose
 * Preview. Anything else that reaches the packs first (HiltTestApplication, JVM unit tests) reads
 * the same file from the classpath.
 */
internal object IconPackSource {
    const val ASSET_FILE = "icon_packs.json"

    @Volatile private var packs: IconPacks? = null

    val isInstalled: Boolean get() = packs != null

    fun install(assets: AssetManager) {
        if (packs != null) return
        synchronized(this) {
            if (packs == null) {
                packs = assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { IconPacks.parse(it.readText()) }
            }
        }
    }

    fun get(): IconPacks = packs ?: synchronized(this) {
        packs ?: loadFromClasspath().also { packs = it }
    }

    private fun loadFromClasspath(): IconPacks {
        val loader = IconPacks::class.java.classLoader
        val stream = listOf("assets/$ASSET_FILE", ASSET_FILE).firstNotNullOfOrNull { loader?.getResourceAsStream(it) }
            ?: throw IllegalStateException("$ASSET_FILE not loaded; call IconPackSource.install(assets) first")
        return stream.bufferedReader(Charsets.UTF_8).use { IconPacks.parse(it.readText()) }
    }
}

internal val iconPacks: IconPacks get() = IconPackSource.get()

/**
 * Returns the pack with the given ID, or null if not found.
 */
internal fun iconPack(id: String): Pack? = iconPacks.pack(id)

/**
 * All icon keys across all packs.
 */
internal val allIconKeys: Set<String> get() = iconPacks.allKeys

/**
 * Resolves a raw icon value to a pack key. Returns null if the value cannot be resolved.
 * Resolution order:
 * - If it's already a pack key, return it
 * - If it's a legacy financeIcons name, return the mapped pack key
 * - If it's a legacy emoji from oldIcons, return the mapped pack key
 * - Otherwise, return null
 */
internal fun resolveIconKey(raw: String?): String? {
    if (raw == null) return null

    // Already a pack key
    if (raw in allIconKeys) return raw

    // Legacy financeIcons name mapping
    val legacyMap = mapOf(
        "Food" to "utensils",
        "Groceries" to "shopping-cart",
        "Housing" to "house",
        "Mortgage" to "house-dollar",
        "Utilities" to "plug",
        "Shopping" to "shopping-bag",
        "Transportation" to "car",
        "Fuel" to "fuel",
        "Healthcare" to "heart-pulse",
        "Education" to "graduation-cap",
        "Entertainment" to "clapperboard",
        "Travel" to "plane",
        "Insurance" to "shield",
        "Savings" to "piggy-bank",
        "Gifts" to "gift",
        "Pets" to "paw-print",
        "Subscriptions" to "repeat"
    )

    legacyMap[raw]?.let { return it }

    // Legacy emoji mapping (from CategoryMark.oldIcons)
    val oldIcons = listOf(
        "🍽️",  // 0 -> Food
        "🛒",  // 1 -> Groceries
        "🏠",  // 2 -> Housing
        "🏠",  // 3 -> Housing (duplicate)
        "🔌",  // 4 -> Utilities
        "🛍️",  // 5 -> Shopping
        "🚗",  // 6 -> Transportation
        "⛽",  // 7 -> Fuel
        "💊",  // 8 -> Healthcare
        "📚",  // 9 -> Education
        "🎬",  // 10 -> Entertainment
        "✈️",  // 11 -> Travel
        "💳",  // 12 -> Savings
        "🏷️",  // 13 -> (Other)
        "🎁",  // 14 -> Gifts
        "🐾",  // 15 -> Pets
        "🌐"   // 16 -> Internet (Subscriptions)
    )

    val emojiIndex = oldIcons.indexOf(raw)
    if (emojiIndex >= 0) {
        val iconNames = listOf("Food", "Groceries", "Housing", "Housing", "Utilities", "Shopping",
            "Transportation", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Savings",
            "Other", "Gifts", "Pets", "Subscriptions")
        return legacyMap[iconNames[emojiIndex]]
    }

    // Also check if it's a catalog emoji
    val catalog = categoryCatalog
    val catalogName = catalog.builtIn.find { catalog.defaultEmoji(it) == raw }
    if (catalogName != null) {
        return catalog.iconKey(catalogName)?.let { resolveIconKey(it) }
    }

    return null
}

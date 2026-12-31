package com.sparkwave.walletatease.core.model

import android.content.res.AssetManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
internal data class IncomeType(
    val name: String,
    val key: String,
    val icon: String,
    val emoji: String
)

@Serializable
internal data class CatalogNode(
    val name: String,
    val key: String,
    val icon: String,
    val emoji: String,
    val notes: List<String> = emptyList(),
    val children: List<CatalogNode> = emptyList()
)

@Serializable
internal data class CategoryCatalog(
    val fallback: String,
    val categories: List<CatalogNode>,
    val income: List<IncomeType> = emptyList()
) {
    val topLevel: List<String> by lazy {
        categories.map { it.name }
    }

    val subcategories: List<String> by lazy {
        categories.flatMap { parent ->
            parent.children.map { child ->
                "${parent.name} › ${child.name}"
            }
        }
    }

    val builtIn: List<String> by lazy {
        topLevel + subcategories
    }

    private val emojiMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        categories.forEach { parent ->
            map[parent.name] = parent.emoji
            parent.children.forEach { child ->
                map["${parent.name} › ${child.name}"] = child.emoji
            }
        }
        map
    }

    private val iconKeyMap: Map<String, String> by lazy {
        val map = mutableMapOf<String, String>()
        categories.forEach { parent ->
            map[parent.name] = parent.icon
            parent.children.forEach { child ->
                map["${parent.name} › ${child.name}"] = child.icon
            }
        }
        map
    }

    fun defaultEmoji(name: String): String {
        return emojiMap[name] ?: categories.find { it.name == fallback }?.emoji ?: "🏷️"
    }

    fun iconKey(name: String): String? {
        return iconKeyMap[name]
    }

    /**
     * Returns the notes for a category. Falls back to parent's notes if the category has none.
     * For ANY category with the "Parent › Child" pattern (built-in or custom), falls back to
     * the parent's notes if the category itself has no notes.
     */
    fun notes(category: String): List<String> {
        // Try exact match first
        categories.forEach { parent ->
            if (parent.name == category) return parent.notes
            parent.children.forEach { child ->
                val fullName = "${parent.name} › ${child.name}"
                if (fullName == category) {
                    return child.notes.ifEmpty { parent.notes }
                }
            }
        }
        // For custom children "Parent › Child", fall back to parent's notes
        if (" › " in category) {
            val parentName = category.substringBefore(" › ")
            categories.forEach { parent ->
                if (parent.name == parentName) return parent.notes
            }
        }
        return emptyList()
    }

    /**
     * All income type names.
     */
    val incomeTypes: List<String> by lazy {
        income.map { it.name }
    }

    /**
     * Returns the icon key for an income type.
     */
    fun incomeIconKey(name: String): String? {
        return income.find { it.name == name }?.icon
    }

    /**
     * Returns the default icon key for any built-in category or income type name.
     */
    fun defaultIconKey(name: String): String? {
        return iconKey(name) ?: incomeIconKey(name)
    }

    companion object {
        fun parse(json: String): CategoryCatalog {
            val jsonParser = Json { ignoreUnknownKeys = true }
            return jsonParser.decodeFromString(json)
        }
    }
}

/**
 * Holds the built-in catalog read from `assets/catelog_categories_default.json`.
 * The app installs it in `WalletAtEaseApplication.onCreate`, and `WalletAtEaseTheme` installs it for Compose
 * Preview (Layoutlib serves assets but never runs the Application). Anything else that reaches the
 * catalog first (HiltTestApplication, JVM unit tests) reads the same file from the classpath.
 */
internal object CategoryCatalogSource {
    const val ASSET_FILE = "catelog_categories_default.json"

    @Volatile private var catalog: CategoryCatalog? = null

    val isInstalled: Boolean get() = catalog != null

    fun install(assets: AssetManager) {
        if (catalog != null) return
        synchronized(this) {
            if (catalog == null) {
                catalog = assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { CategoryCatalog.parse(it.readText()) }
            }
        }
    }

    fun get(): CategoryCatalog = catalog ?: synchronized(this) {
        catalog ?: loadFromClasspath().also { catalog = it }
    }

    // APK: assets are zip entries under "assets/". Unit tests: src/main/assets is a test resource dir.
    private fun loadFromClasspath(): CategoryCatalog {
        val loader = CategoryCatalog::class.java.classLoader
        val stream = listOf("assets/$ASSET_FILE", ASSET_FILE).firstNotNullOfOrNull { loader?.getResourceAsStream(it) }
            ?: throw IllegalStateException("$ASSET_FILE not loaded; call CategoryCatalogSource.install(assets) first")
        return stream.bufferedReader(Charsets.UTF_8).use { CategoryCatalog.parse(it.readText()) }
    }
}

internal val categoryCatalog: CategoryCatalog get() = CategoryCatalogSource.get()

internal val defaultCategories: List<String> get() = categoryCatalog.topLevel
internal fun defaultCategoryIcon(category: String): String = categoryCatalog.defaultEmoji(category)

internal fun categoryKey(name: String) = name.lowercase(Locale.ROOT)
internal fun isCategoryNameValid(name: String) = name.isNotBlank() && name.none { it.isISOControl() || it == '\u2028' || it == '\u2029' }
internal val recurringIncomeFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Yearly")
internal val recurringExpenseFrequencies = listOf("Daily", "Weekly", "Biweekly", "Monthly", "Quarterly", "Yearly")

internal val financeIcons = listOf("Food", "Groceries", "Housing", "Mortgage", "Utilities", "Shopping",
    "Transportation", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Insurance", "Savings",
    "Gifts", "Pets", "Subscriptions")

internal val categoryGlyphs: List<String> by lazy {
    // All emoji from built-in categories, plus all icon pack keys
    (categoryCatalog.builtIn.map { categoryCatalog.defaultEmoji(it) } +
     categoryCatalog.income.map { it.emoji } +
     listOf("⛽", "☕", "🎁", "🐾", "✈️", "📚", "💳") +
     financeIcons +
     allIconKeys).distinct()
}

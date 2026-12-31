package com.sparkwave.walletatease.core.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.*
import org.json.JSONObject
import com.sparkwave.walletatease.*
import com.sparkwave.walletatease.core.data.repository.attempt
import com.sparkwave.walletatease.feature.reminders.renameReminderCategory
import com.sparkwave.walletatease.feature.reminders.reassignReminderCategories

internal class LedgerDocuments @Inject constructor(
    @ApplicationContext private val context: Context,
    private val errorReporter: com.sparkwave.walletatease.core.domain.account.ErrorReporter,
    private val io: CoroutineDispatcher
) {
    suspend fun read(destination: String) = attempt(errorReporter) {
        withContext(io) {
            val json = requireNotNull(context.contentResolver.openInputStream(Uri.parse(destination)))
                .bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    buildString {
                        while (true) {
                            val size = reader.read(buffer)
                            if (size < 0) break
                            require(length + size < 20_000_000)
                            append(buffer, 0, size)
                        }
                    }
                }
            JSONObject(json).getJSONArray("entries")
            json
        }
    }

    suspend fun write(destination: String, backup: String?, entries: List<Entry>, currency: String) = attempt(errorReporter) {
        withContext(io) {
            requireNotNull(context.contentResolver.openOutputStream(Uri.parse(destination), "wt"))
                .bufferedWriter().use { writer ->
                    if (backup != null) writer.write(backup)
                    else {
                        writer.write("Date,Type,Category,Amount,Note,Currency,Description\n")
                        fun csv(v: String) = "\"" + v.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\""
                        entries.forEach { e -> writer.write(listOf(e.date, if(e.income) "Income" else "Expense", e.category, java.math.BigDecimal.valueOf(e.cents, 2).toPlainString(),e.note, currency, e.description).joinToString(",",transform=::csv)+"\n") }
                    }
                }
        }
    }

    suspend fun rename(old: String, name: String) = attempt(errorReporter) {
        withContext(io) { renameReminderCategory(context, old, name) }
    }

    suspend fun reassign(names: Set<String>, replacement: String) = attempt(errorReporter) {
        withContext(io) { reassignReminderCategories(context, names, replacement) }
    }
}

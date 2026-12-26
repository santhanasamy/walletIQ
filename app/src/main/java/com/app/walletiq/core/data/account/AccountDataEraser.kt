package com.app.walletiq.core.data.account

import com.app.walletiq.core.data.AccountBindingStore
import com.app.walletiq.core.data.PinStore
import com.app.walletiq.core.data.SettingsRepository
import com.app.walletiq.core.domain.repository.LedgerRepository
import com.app.walletiq.feature.reminders.ReminderRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AccountDataEraser @Inject constructor(
    private val ledger: LedgerRepository,
    private val settings: SettingsRepository,
    private val places: ReminderRepository,
    private val pins: PinStore,
    private val binding: AccountBindingStore,
    private val io: CoroutineDispatcher
) {
    suspend fun erase(): Result<Unit> {
        binding.markWipePending()

        ledger.eraseAll().onFailure { return Result.failure(it) }

        return withContext(io) {
            runCatching {
                settings.resetFinance()
                places.removeAll()
                pins.clear()
                binding.unbind()
                binding.clearWipePending()
            }
        }
    }

    fun pending(): Boolean = binding.wipePending()
}

package com.sparkwave.walletatease.core.domain.account

internal interface DataSafetyGate {
    suspend fun assess(): SafetyAssessment
}

internal sealed interface SafetyAssessment {
    data object NothingToLose : SafetyAssessment
    data object Safe : SafetyAssessment
    data class SyncRequired(val pending: Int) : SafetyAssessment
    data class BackupRequired(val reason: Reason) : SafetyAssessment {
        enum class Reason { SyncUnavailable, Offline, AccountUnavailable }
    }
}

package com.sparkwave.walletatease.core.domain.account

/**
 * Reports errors and exceptions to crash reporting services.
 */
internal interface ErrorReporter {
    /**
     * Records an exception for crash reporting.
     * @param exception The exception to record
     * @param tag Optional tag for categorization (e.g., "SignInViewModel")
     */
    fun recordException(exception: Throwable, tag: String? = null)
}

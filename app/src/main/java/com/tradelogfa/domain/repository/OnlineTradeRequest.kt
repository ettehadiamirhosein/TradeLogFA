package com.tradelogfa.domain.repository

enum class OnlineTradeProblem {
    OFFLINE,
    CONNECTION,
    SERVER,
    ACCESS,
    RATE_LIMITED,
    BACKEND_NOT_READY,
    REJECTED,
}

internal data class OnlineTradeFailure(
    val problem: OnlineTradeProblem,
    val outcomeUnknown: Boolean = false,
)

internal class OnlineTradeRequestException(
    val failure: OnlineTradeFailure,
    cause: Throwable? = null,
) : IllegalStateException("Online trade request did not complete.", cause)

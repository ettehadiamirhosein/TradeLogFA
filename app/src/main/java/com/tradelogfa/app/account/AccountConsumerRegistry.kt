package com.tradelogfa.app.account

import com.tradelogfa.domain.model.AuthUserId
import java.io.Closeable

class AccountConsumerRegistry {
    private val lock = Any()
    private val consumers = mutableMapOf<AuthUserId, MutableSet<Closeable>>()

    fun register(accountId: AuthUserId, closeAction: () -> Unit): Closeable {
        val consumer = Closeable(closeAction)
        synchronized(lock) {
            consumers.getOrPut(accountId, ::mutableSetOf).add(consumer)
        }
        return Closeable {
            val removed = synchronized(lock) {
                consumers[accountId]?.remove(consumer).also { removed ->
                    if (consumers[accountId].isNullOrEmpty()) consumers.remove(accountId)
                } == true
            }
            if (removed) consumer.close()
        }
    }

    fun closeConsumers(accountId: AuthUserId) {
        val accountConsumers = synchronized(lock) {
            consumers.remove(accountId)?.toList().orEmpty()
        }
        var firstFailure: Exception? = null
        val failedConsumers = mutableListOf<Closeable>()
        accountConsumers.forEach { consumer ->
            try {
                consumer.close()
            } catch (error: Exception) {
                failedConsumers += consumer
                if (firstFailure == null) firstFailure = error
            }
        }
        if (failedConsumers.isNotEmpty()) {
            synchronized(lock) {
                consumers.getOrPut(accountId, ::mutableSetOf).addAll(failedConsumers)
            }
        }
        firstFailure?.let { throw it }
    }

    fun closeAll() {
        val allConsumers = synchronized(lock) {
            consumers.values.flatten().also { consumers.clear() }
        }
        closeEveryConsumer(allConsumers)
    }

    private fun closeEveryConsumer(accountConsumers: List<Closeable>) {
        var firstFailure: Exception? = null
        accountConsumers.forEach { consumer ->
            try {
                consumer.close()
            } catch (error: Exception) {
                if (firstFailure == null) firstFailure = error
            }
        }
        firstFailure?.let { throw it }
    }
}

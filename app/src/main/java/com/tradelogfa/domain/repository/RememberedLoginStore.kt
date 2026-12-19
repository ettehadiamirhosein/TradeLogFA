package com.tradelogfa.domain.repository

class RememberedLogin(val email: String, val password: String)

interface RememberedLoginStore {
    suspend fun load(): RememberedLogin?
    suspend fun save(login: RememberedLogin)
    suspend fun clear()
}

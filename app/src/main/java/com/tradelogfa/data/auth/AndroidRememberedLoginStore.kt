package com.tradelogfa.data.auth

import android.content.Context
import com.tradelogfa.domain.repository.RememberedLogin
import com.tradelogfa.domain.repository.RememberedLoginStore
import org.json.JSONArray

internal class AndroidRememberedLoginStore(context: Context, projectUrl: String) : RememberedLoginStore {
    private val file = EncryptedAuthFile(context, "tradelogfa.login.v1.${supabaseProjectNamespace(projectUrl)}")

    override suspend fun load(): RememberedLogin? = file.read {
        val fields = JSONArray(it.decodeToString())
        RememberedLogin(fields.getString(0), fields.getString(1))
    }

    override suspend fun save(login: RememberedLogin) = file.write {
        JSONArray().put(login.email).put(login.password).toString().encodeToByteArray()
    }

    override suspend fun clear() = file.clear()
}

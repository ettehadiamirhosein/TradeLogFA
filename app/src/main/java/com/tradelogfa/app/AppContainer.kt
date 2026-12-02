package com.tradelogfa.app

import android.content.Context
import androidx.credentials.CredentialManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.tradelogfa.app.account.AccountTradeStoreFactory
import com.tradelogfa.app.account.AccountSessionSafetyLatch
import com.tradelogfa.app.account.LegacyTradeImporter
import com.tradelogfa.app.security.AppLockController
import com.tradelogfa.data.account.RoomAccountTradeStoreFactory
import com.tradelogfa.data.account.RoomLegacyTradeImporter
import com.tradelogfa.data.account.SharedPreferencesAccountVaultRegistry
import com.tradelogfa.data.auth.CredentialManagerStateClearer
import com.tradelogfa.data.auth.FirebaseAuthRepository
import com.tradelogfa.data.auth.GoogleCredentialAuthAdapter
import com.tradelogfa.data.local.TradeImageFiles
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.data.security.AndroidBiometricAuthenticator
import com.tradelogfa.data.security.LocalAppLockRepository
import com.tradelogfa.data.security.SharedPreferencesPinCredentialStore
import com.tradelogfa.domain.repository.AuthRepository
import com.tradelogfa.domain.repository.AppLockRepository
import com.tradelogfa.domain.repository.TradeRepository
import kotlinx.coroutines.CoroutineScope

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext

    private val database: TradeLogDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        TradeLogDatabase.getInstance(applicationContext)
    }

    private val accountVaultRegistry by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SharedPreferencesAccountVaultRegistry(applicationContext)
    }

    private val credentialManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CredentialManager.create(applicationContext)
    }

    val accountSessionSafetyLatch = AccountSessionSafetyLatch()

    val tradeRepository: TradeRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomTradeRepository(
            database.tradeDao(),
            TradeImageFiles.forDatabase(applicationContext, TradeLogDatabase.LEGACY_DATABASE_NAME),
        )
    }

    val accountTradeStoreFactory: AccountTradeStoreFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomAccountTradeStoreFactory(applicationContext, accountVaultRegistry)
    }

    val legacyTradeImporter: LegacyTradeImporter by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomLegacyTradeImporter(
            context = applicationContext,
            legacyDatabase = database,
            vaultRegistry = accountVaultRegistry,
        )
    }

    internal val isAccountAuthConfigured: Boolean
        get() = FirebaseApp.getApps(applicationContext).any { it.name == FirebaseApp.DEFAULT_APP_NAME }

    val authRepository: AuthRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        FirebaseAuthRepository(
            firebaseAuth = FirebaseAuth.getInstance(),
            credentialStateClearer = CredentialManagerStateClearer(credentialManager),
        )
    }

    val googleCredentialAuthAdapter: GoogleCredentialAuthAdapter by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED,
    ) {
        GoogleCredentialAuthAdapter(credentialManager, authRepository)
    }

    val appLockRepository: AppLockRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LocalAppLockRepository(SharedPreferencesPinCredentialStore(applicationContext))
    }

    val biometricAuthenticator: AndroidBiometricAuthenticator by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED,
    ) {
        AndroidBiometricAuthenticator(applicationContext)
    }

    fun createAppLockController(scope: CoroutineScope): AppLockController =
        AppLockController(appLockRepository, scope)
}

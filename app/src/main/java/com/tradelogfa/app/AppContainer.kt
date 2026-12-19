package com.tradelogfa.app

import android.content.Context
import androidx.credentials.CredentialManager
import com.tradelogfa.BuildConfig
import com.tradelogfa.app.account.AccountTradeStoreFactory
import com.tradelogfa.app.account.LegacyTradeImporter
import com.tradelogfa.app.security.AppLockController
import com.tradelogfa.data.account.RoomLegacyTradeImporter
import com.tradelogfa.data.account.RoomAccountTradeStoreFactory
import com.tradelogfa.data.account.SharedPreferencesAccountVaultRegistry
import com.tradelogfa.data.account.SupabaseAccountTradeStoreFactory
import com.tradelogfa.data.auth.CredentialManagerStateClearer
import com.tradelogfa.data.auth.GoogleCredentialAuthAdapter
import com.tradelogfa.data.auth.SupabaseAuthRepository
import com.tradelogfa.data.local.AndroidTradeImageStager
import com.tradelogfa.data.local.TradeImageFiles
import com.tradelogfa.data.local.TradeLogDatabase
import com.tradelogfa.data.remote.createConfiguredSupabaseClient
import com.tradelogfa.data.remote.createRecoverySupabaseClient
import com.tradelogfa.data.remote.observeInternetConnectivity
import com.tradelogfa.data.repository.RoomPsychologyJournalRepository
import com.tradelogfa.data.repository.RoomTradeRepository
import com.tradelogfa.data.security.AndroidBiometricAuthenticator
import com.tradelogfa.data.security.LocalAppLockRepository
import com.tradelogfa.data.security.SharedPreferencesPinCredentialStore
import com.tradelogfa.domain.repository.AuthRepository
import com.tradelogfa.domain.repository.AppLockRepository
import com.tradelogfa.domain.repository.PsychologyJournalRepository
import com.tradelogfa.domain.repository.TradeRepository
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val applicationContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    internal val supabaseClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        createConfiguredSupabaseClient(applicationContext)
    }

    private val recoverySupabaseClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        createRecoverySupabaseClient()
    }

    private val database: TradeLogDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        TradeLogDatabase.getInstance(applicationContext)
    }

    private val accountVaultRegistry by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SharedPreferencesAccountVaultRegistry(applicationContext, BuildConfig.SUPABASE_URL)
    }

    private val credentialManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CredentialManager.create(applicationContext)
    }

    internal val rememberedLoginStore = com.tradelogfa.data.auth.AndroidRememberedLoginStore(applicationContext, BuildConfig.SUPABASE_URL)

    val tradeRepository: TradeRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomTradeRepository(
            database.tradeDao(),
            TradeImageFiles.forDatabase(applicationContext, TradeLogDatabase.LEGACY_DATABASE_NAME),
        )
    }

    internal val psychologyRepository: PsychologyJournalRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomPsychologyJournalRepository(database)
    }

    val accountTradeStoreFactory: AccountTradeStoreFactory by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SupabaseAccountTradeStoreFactory(
            localStoreFactory = RoomAccountTradeStoreFactory(applicationContext, accountVaultRegistry),
            authClient = checkNotNull(supabaseClient),
            applicationScope = applicationScope,
            imageStager = AndroidTradeImageStager(applicationContext.cacheDir),
            connected = observeInternetConnectivity(applicationContext, applicationScope),
        )
    }

    val legacyTradeImporter: LegacyTradeImporter by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        RoomLegacyTradeImporter(
            context = applicationContext,
            legacyDatabase = database,
            vaultRegistry = accountVaultRegistry,
        )
    }

    internal val isAccountAuthConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotEmpty() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotEmpty()

    val authRepository: AuthRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SupabaseAuthRepository(
            auth = checkNotNull(supabaseClient).auth,
            recoveryAuth = { recoverySupabaseClient.auth },
            credentialStateClearer = CredentialManagerStateClearer(credentialManager),
            scope = applicationScope,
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

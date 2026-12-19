package com.tradelogfa.app.routing

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tradelogfa.R
import com.tradelogfa.app.AppContainer
import com.tradelogfa.app.account.AccountConsumerRegistry
import com.tradelogfa.app.account.AccountTradeSessionManager
import com.tradelogfa.app.account.AccountTradeSessionState
import com.tradelogfa.app.account.OnlineJournalController
import com.tradelogfa.app.auth.AuthRoute
import com.tradelogfa.app.security.AppLockRoute
import com.tradelogfa.app.security.CredentialWindowProtection
import com.tradelogfa.domain.model.AuthSession
import com.tradelogfa.domain.model.AuthUserId
import com.tradelogfa.domain.repository.PsychologyJournalRepository
import com.tradelogfa.domain.repository.TradeRepository
import com.tradelogfa.presentation.auth.AuthViewModel
import com.tradelogfa.presentation.auth.AuthViewModelFactory
import com.tradelogfa.presentation.calendar.AndroidJalaliDateConverter
import com.tradelogfa.presentation.calendar.CalendarScreen
import com.tradelogfa.presentation.calendar.CalendarViewModel
import com.tradelogfa.presentation.calendar.CalendarViewModelFactory
import com.tradelogfa.presentation.calendar.JalaliDateConverter
import com.tradelogfa.presentation.calendar.convertForDisplay
import com.tradelogfa.presentation.dashboard.DashboardScreen
import com.tradelogfa.presentation.dashboard.DashboardViewModel
import com.tradelogfa.presentation.dashboard.DashboardViewModelFactory
import com.tradelogfa.presentation.debug.DebugAccountConsentScreen
import com.tradelogfa.presentation.auth.AccountProfileSheet
import com.tradelogfa.app.account.OnlineJournalReadStatus
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.tradelogfa.presentation.debug.SecureRouteStatusScreen
import com.tradelogfa.presentation.journal.JournalEditorSession
import com.tradelogfa.presentation.journal.JournalImageLoader
import com.tradelogfa.presentation.journal.JournalScreen
import com.tradelogfa.presentation.journal.JournalViewModel
import com.tradelogfa.presentation.journal.JournalViewModelFactory
import com.tradelogfa.presentation.journal.OnlineJournalStatusPanel
import com.tradelogfa.presentation.journal.TradeEditorActions
import com.tradelogfa.presentation.journal.sampledBitmap
import com.tradelogfa.presentation.psychology.PsychologyEditorSession
import com.tradelogfa.presentation.security.AppLockViewModel
import com.tradelogfa.presentation.security.AppLockViewModelFactory
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun TradeLogRoot(
    activity: FragmentActivity,
    appContainer: AppContainer,
) {
    val accountsEnabled = activity.resources.getBoolean(R.bool.debug_account_mode_enabled)
    if (accountsEnabled) {
        CredentialWindowProtection(activity.window, required = true)
        if (appContainer.isAccountAuthConfigured) {
            AccountModeRuntime(activity, appContainer, onExitMode = null)
            return
        }
    }
    val canOpenAccountMode =
        activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
            accountsEnabled
    // Neither the request nor the confirmation survives Activity recreation.
    var entry by remember { mutableStateOf(JournalEntry.LOCAL) }
    fun handleEntryAction(action: JournalEntryAction) {
        entry = entry.after(action, canOpenAccountMode)
    }
    val returnToLocal = { handleEntryAction(JournalEntryAction.RETURN_TO_LOCAL) }

    when (entry) {
        JournalEntry.LOCAL -> LocalJournalHost(
            activity = activity,
            appContainer = appContainer,
            onOpenAccountMode = if (canOpenAccountMode) {
                { handleEntryAction(JournalEntryAction.REQUEST_ACCOUNT) }
            } else {
                null
            },
        )

        JournalEntry.ACCOUNT_CONSENT -> {
            BackHandler(onBack = returnToLocal)
            DebugAccountConsentScreen(
                onConfirm = { handleEntryAction(JournalEntryAction.CONFIRM_ACCOUNT) },
                onCancel = returnToLocal,
            )
        }

        JournalEntry.ACCOUNT -> DebugAccountModeHost(activity, appContainer, returnToLocal)
    }
}

@Composable
private fun LegacyJournalHost(
    appContainer: AppContainer,
    editorAccess: JournalEditorAccess,
    onChangeMode: (() -> Unit)? = null,
    onOpenSecurity: (() -> Unit)? = null,
) {
    val owner = remember { SimpleViewModelStoreOwner() }
    val repository = appContainer.tradeRepository
    DisposableEffect(owner) {
        onDispose(owner.viewModelStore::clear)
    }

    TradeJournalContent(
        owner = owner,
        tradeRepository = repository,
        psychologyRepository = appContainer.psychologyRepository,
        navigationStateKey = "legacy",
        accountConsumerContext = null,
        editorAccess = editorAccess,
        onOpenSecurity = onOpenSecurity,
        onOpenAccountMode = onChangeMode,
    )
}

@Composable
private fun LocalJournalHost(
    activity: FragmentActivity,
    appContainer: AppContainer,
    onOpenAccountMode: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val lockOwner = remember { SimpleViewModelStoreOwner() }
    val lockController = remember { appContainer.createAppLockController(scope) }
    val lockViewModel = remember(lockOwner, lockController) {
        ViewModelProvider(
            lockOwner,
            AppLockViewModelFactory(lockController),
        )[AppLockViewModel::class.java]
    }
    val lockState by lockController.state.collectAsStateWithLifecycle()
    var showLockSettings by rememberSaveable { mutableStateOf(false) }
    val localNavigationState = rememberSaveableStateHolder()
    val editorMemory = remember(activity) {
        ViewModelProvider(activity, LocalEditorMemory.factory)[LocalEditorMemory::class.java]
    }
    val picker = rememberJournalPhotoPicker(editorMemory.pendingPhoto)
    val editorAccess = remember(editorMemory, picker) {
        JournalEditorAccess(editorMemory.session, picker, editorMemory.psychology)
    }
    DisposableEffect(activity, editorMemory) {
        onDispose { if (!activity.isChangingConfigurations) editorMemory.clearDraft() }
    }

    DisposableEffect(lockOwner, lockController) {
        onDispose {
            lockOwner.viewModelStore.clear()
            lockController.close()
        }
    }
    ModeBackgroundLock(lockController)

    val access = resolveLocalJournalAccess(lockState)
    CredentialWindowProtection(activity.window, access.requiresSecureWindow(showLockSettings))

    when (access) {
        LocalJournalAccess.REQUIRES_UNLOCK -> AppLockRoute(
            activity = activity,
            viewModel = lockViewModel,
            biometricAuthenticator = appContainer.biometricAuthenticator,
            onCancel = activity::finish,
        )

        LocalJournalAccess.ALLOWED -> if (showLockSettings) {
            AppLockRoute(
                activity = activity,
                viewModel = lockViewModel,
                biometricAuthenticator = appContainer.biometricAuthenticator,
                onCancel = { showLockSettings = false },
            )
        } else {
            localNavigationState.SaveableStateProvider("local-journal") {
                LegacyJournalHost(
                    appContainer = appContainer,
                    editorAccess = editorAccess,
                    onChangeMode = onOpenAccountMode,
                    onOpenSecurity = { showLockSettings = true },
                )
            }
        }

        LocalJournalAccess.FAILED_CLOSED -> SecureRouteStatusScreen(
            title = stringResource(R.string.local_journal_locked_title),
            message = stringResource(R.string.local_journal_locked_message),
            loading = false,
        )
    }
}

@Composable
private fun DebugAccountModeHost(
    activity: FragmentActivity,
    appContainer: AppContainer,
    onExitMode: () -> Unit,
) {
    BackHandler(onBack = onExitMode)
    val isConfigured = remember(appContainer) { appContainer.isAccountAuthConfigured }
    if (!isConfigured) {
        SecureRouteStatusScreen(
            title = stringResource(R.string.debug_account_unconfigured_title),
            message = stringResource(R.string.debug_account_unconfigured_message),
            loading = false,
            primaryLabel = stringResource(R.string.debug_return_to_local),
            onPrimary = onExitMode,
        )
        return
    }
    AccountModeRuntime(activity, appContainer, onExitMode)
}

@Composable
private fun AccountModeRuntime(
    activity: FragmentActivity,
    appContainer: AppContainer,
    onExitMode: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val consumerRegistry = remember { AccountConsumerRegistry() }
    val authOwner = remember { SimpleViewModelStoreOwner() }
    val authViewModel = remember(authOwner) {
        ViewModelProvider(
            authOwner,
            AuthViewModelFactory(appContainer.authRepository, appContainer.rememberedLoginStore),
        )[AuthViewModel::class.java]
    }
    val sessionManager = remember {
        AccountTradeSessionManager(
            authRepository = appContainer.authRepository,
            storeFactory = appContainer.accountTradeStoreFactory,
            scope = scope,
            beforeStoreClose = consumerRegistry::closeConsumers,
        )
    }
    val authUiState by authViewModel.uiState.collectAsStateWithLifecycle()
    val accountSessionState by sessionManager.state.collectAsStateWithLifecycle()
    val activeJournal = accountSessionState as? AccountTradeSessionState.Active
    val accountJournalKey = activeJournal?.let { it.accountId to it.tradeRepository }
    val editorAccess = rememberOnlineJournalEditorAccess(accountJournalKey)
    val accountNavigationState = key(accountJournalKey) { rememberSaveableStateHolder() }
    var logoutPending by rememberSaveable { mutableStateOf(false) }
    var logoutRetryNonce by remember { mutableIntStateOf(0) }
    var logoutStarted by remember { mutableStateOf(false) }
    val navigationGenerationTracker = remember { AccountNavigationGeneration() }
    var accountNavigationGeneration by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                consumerRegistry.closeAll()
            } finally {
                sessionManager.close()
                authOwner.viewModelStore.clear()
            }
        }
    }

    LaunchedEffect(authUiState.session, logoutPending, logoutRetryNonce, authUiState.isSubmitting) {
        accountNavigationGeneration = navigationGenerationTracker.onSession(authUiState.session)
        when (authUiState.session) {
            AuthSession.Resolving -> Unit
            AuthSession.SignedOut -> {
                logoutPending = false
                logoutStarted = false
            }

            is AuthSession.SignedIn -> {
                if (logoutPending && !authUiState.isSubmitting && !logoutStarted) {
                    logoutStarted = true
                    sessionManager.suspendAccess()
                    authViewModel.signOut()
                }
            }
        }
    }

    val route = resolveSecureAccountRoute(
        authSession = authUiState.session,
        accountSessionState = accountSessionState,
        logoutPending = logoutPending,
    )

    if (
        logoutPending &&
        !authUiState.isSubmitting &&
        authUiState.error != null &&
        authUiState.session is AuthSession.SignedIn
    ) {
        SecureRouteStatusScreen(
            title = stringResource(R.string.debug_logout_failed_title),
            message = stringResource(R.string.debug_logout_failed_message),
            loading = false,
            primaryLabel = stringResource(R.string.debug_retry_logout),
            onPrimary = {
                logoutStarted = false
                logoutRetryNonce += 1
            },
            secondaryLabel = onExitMode?.let { stringResource(R.string.debug_change_mode) },
            onSecondary = onExitMode,
        )
        return
    }

    when (route) {
        SecureAccountRoute.Authentication -> AuthRoute(
            activity = activity,
            viewModel = authViewModel,
            googleCredentialAuthAdapter = appContainer.googleCredentialAuthAdapter,
            onReturnToLocal = onExitMode,
        )

        SecureAccountRoute.Loading -> SecureRouteStatusScreen(
            title = stringResource(R.string.debug_account_loading_title),
            message = stringResource(R.string.debug_account_loading_message),
            loading = true,
            secondaryLabel = onExitMode?.let { stringResource(R.string.debug_change_mode) },
            onSecondary = onExitMode,
        )

        is SecureAccountRoute.Journal -> {
            val activeSession = accountSessionState as? AccountTradeSessionState.Active
            if (activeSession == null || activeSession.accountId != route.accountId) {
                FailedClosedAccountScreen(
                    onExitMode = onExitMode,
                    onLogout = { logoutPending = true },
                )
            } else {
                accountNavigationState.SaveableStateProvider("active-journal") {
                    AccountJournalHost(
                        accountId = route.accountId,
                        accountEmail = (authUiState.session as? AuthSession.SignedIn)?.user?.email,
                        tradeRepository = activeSession.tradeRepository,
                        onlineJournal = activeSession.onlineJournal,
                        psychologyRepository = activeSession.psychologyRepository,
                        navigationGeneration = accountNavigationGeneration,
                        consumerRegistry = consumerRegistry,
                        editorAccess = editorAccess,
                        onLogout = { logoutPending = true },
                        onExitMode = onExitMode,
                    )
                }
            }
        }

        SecureAccountRoute.FailedClosed -> FailedClosedAccountScreen(
            onExitMode = onExitMode,
            onLogout = { logoutPending = true },
        )
    }
}

@Composable
private fun AccountJournalHost(
    accountId: AuthUserId,
    accountEmail: String?,
    tradeRepository: TradeRepository,
    onlineJournal: OnlineJournalController?,
    psychologyRepository: PsychologyJournalRepository,
    navigationGeneration: Int,
    consumerRegistry: AccountConsumerRegistry,
    editorAccess: JournalEditorAccess,
    onLogout: () -> Unit,
    onExitMode: (() -> Unit)?,
) {
    key(accountId.value) {
        var showProfile by rememberSaveable { mutableStateOf(false) }
        val onlineState = onlineJournal?.let { journal ->
            ReportOnlineJournalVisibility(journal)
            val state by journal.state.collectAsStateWithLifecycle()
            state
        }

        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        ) {
            if (showProfile) {
                AccountProfileSheet(
                    email = accountEmail,
                    onDismiss = { showProfile = false },
                    onLogout = { showProfile = false; onLogout() },
                    onChangeMode = onExitMode,
                ) {
                    if (onlineJournal != null && onlineState != null) {
                        OnlineJournalStatusPanel(onlineState, onRefresh = onlineJournal::refresh)
                    }
                }
            }
            if (onlineJournal != null && onlineState?.snapshot != null &&
                (onlineState.readStatus is OnlineJournalReadStatus.Failed || onlineState.writeOperation != null)
            ) {
                OnlineJournalStatusPanel(onlineState, onRefresh = onlineJournal::refresh)
            }
            Box(modifier = Modifier.weight(1f)) {
                if (onlineJournal != null && onlineState != null && onlineState.snapshot == null) {
                    TextButton(onClick = { showProfile = true }, modifier = Modifier.align(Alignment.TopEnd)) {
                        Text(stringResource(R.string.account_profile))
                    }
                    OnlineJournalStatusPanel(
                        onlineState, onRefresh = onlineJournal::refresh, modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    val owner = remember(accountId, tradeRepository) { SimpleViewModelStoreOwner() }
                    val registration = remember(accountId, owner) {
                        consumerRegistry.register(accountId, owner.viewModelStore::clear)
                    }
                    DisposableEffect(registration) {
                        onDispose(registration::close)
                    }
                    TradeJournalContent(
                        owner = owner,
                        tradeRepository = tradeRepository,
                        psychologyRepository = psychologyRepository,
                        onOpenProfile = { showProfile = true },
                        navigationStateKey = "${accountId.value}:$navigationGeneration",
                        accountConsumerContext = AccountConsumerContext(
                            accountId = accountId,
                            registry = consumerRegistry,
                        ),
                        editorAccess = editorAccess,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportOnlineJournalVisibility(journal: OnlineJournalController) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(journal, lifecycle) {
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = journal.setVisible(true)

            override fun onStop(owner: LifecycleOwner) = journal.setVisible(false)
        }
        lifecycle.addObserver(observer)
        journal.setVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            lifecycle.removeObserver(observer)
            journal.setVisible(false)
        }
    }
}

@Composable
private fun TradeJournalContent(
    owner: ViewModelStoreOwner,
    tradeRepository: TradeRepository,
    psychologyRepository: PsychologyJournalRepository,
    navigationStateKey: String,
    accountConsumerContext: AccountConsumerContext?,
    editorAccess: JournalEditorAccess,
    onOpenSecurity: (() -> Unit)? = null,
    onOpenAccountMode: (() -> Unit)? = null,
    onOpenProfile: (() -> Unit)? = null,
) {
    val jalaliDateConverter = remember { AndroidJalaliDateConverter() }
    val pageState = rememberSaveableStateHolder()
    var navigation by rememberSaveable(navigationStateKey, stateSaver = journalNavigationSaver) {
        mutableStateOf(JournalNavigation())
    }
    var savedMonth by rememberSaveable(navigationStateKey) { mutableStateOf(YearMonth.now()) }
    var savedDay by rememberSaveable(navigationStateKey) { mutableStateOf<LocalDate?>(null) }
    val psychologyDay = rememberSaveable(navigationStateKey, saver = psychologyDaySaver) {
        MutableStateFlow<LocalDate?>(null)
    }
    val calendarViewModel = remember(owner, tradeRepository) {
        ViewModelProvider(
            owner,
            CalendarViewModelFactory(tradeRepository, savedMonth, savedDay),
        )[CalendarViewModel::class.java]
    }
    val calendarState by calendarViewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(calendarState.selectedMonth, calendarState.selectedDate) {
        savedMonth = calendarState.selectedMonth
        savedDay = calendarState.selectedDate
    }
    val dashboardViewModel = remember(owner, tradeRepository) {
        ViewModelProvider(owner, DashboardViewModelFactory(tradeRepository))[DashboardViewModel::class.java]
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, dashboardViewModel) {
        val observer = object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                dashboardViewModel.refreshToday()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val journalDate = navigation.journalDate

    fun openDay(date: LocalDate, launchEditor: Boolean = false) {
        if (navigation.calendarOpen) calendarViewModel.showDate(date)
        navigation = navigation.openDay(date, launchEditor)
    }

    fun selectTab(tab: JournalTab) {
        navigation = navigation.selectTab(tab, today = LocalDate.now())
    }

    BackHandler(enabled = journalDate == null && navigation.calendarOpen) {
        navigation = navigation.back()
    }

    if (journalDate != null) {
        key(journalDate) {
            val previousDate = navigation.moveDay(-1)?.journalDate
            val nextDate = navigation.moveDay(1)?.journalDate
            JournalRoute(
                date = journalDate,
                tradeRepository = tradeRepository,
                jalaliDateConverter = jalaliDateConverter,
                startInEditor = navigation.launchEditor,
                onEditorLaunchHandled = { navigation = navigation.copy(launchEditor = false) },
                backLabel = stringResource(
                    if (navigation.calendarOpen) R.string.journal_back else R.string.nav_back_to_dashboard,
                ),
                onBack = { navigation = navigation.back() },
                onPreviousDay = previousDate?.let { date -> { openDay(date) } },
                onNextDay = nextDate?.let { date -> { openDay(date) } },
                onSelectTab = ::selectTab,
                accountConsumerContext = accountConsumerContext,
                editorAccess = editorAccess,
            )
        }
        return
    }

    if (navigation.tab == JournalTab.PSYCHOLOGY) {
        pageState.SaveableStateProvider("psychology") {
            PsychologyRoute(
                owner = owner,
                repository = psychologyRepository,
                editorSession = editorAccess.psychologySession,
                selectedDay = psychologyDay,
                jalaliDateConverter = jalaliDateConverter,
                onBack = { navigation = navigation.back() },
                onSelectTab = ::selectTab,
            )
        }
        return
    }

    JournalFrame(navigation.tab, onSelectTab = ::selectTab) {
        if (navigation.calendarOpen) {
            pageState.SaveableStateProvider("calendar") {
                CalendarScreen(
                    state = calendarState,
                    today = dashboardState.today,
                    jalaliDateConverter = jalaliDateConverter,
                    onPreviousMonth = calendarViewModel::previousMonth,
                    onNextMonth = calendarViewModel::nextMonth,
                    onSelectMonth = calendarViewModel::selectMonth,
                    onSelectDay = { openDay(it) },
                    onGoToToday = {
                        dashboardViewModel.refreshToday()
                        calendarViewModel.showDate(LocalDate.now())
                    },
                    onRetry = calendarViewModel::retry,
                )
            }
        } else {
            pageState.SaveableStateProvider("dashboard") {
                LaunchedEffect(dashboardViewModel) { dashboardViewModel.refreshToday() }
                DashboardScreen(
                    state = dashboardState,
                    jalaliDateConverter = jalaliDateConverter,
                    onOpenJournalDay = { openDay(it) },
                    onAddTradeToday = { openDay(LocalDate.now(), launchEditor = true) },
                    onSelectPeriod = dashboardViewModel::selectPeriod,
                    onSelectPeriodDate = dashboardViewModel::selectPeriodDate,
                    onStepPeriod = dashboardViewModel::stepPeriod,
                    onSelectDimension = dashboardViewModel::selectDimension,
                    onUpdateFilters = dashboardViewModel::updateFilters,
                    onResetFilters = dashboardViewModel::resetFilters,
                    onRetry = dashboardViewModel::retry,
                    onOpenSecurity = onOpenSecurity,
                    onOpenAccountMode = onOpenAccountMode,
                    onOpenProfile = onOpenProfile,
                )
            }
        }
    }
}

@Composable
private fun JournalRoute(
    date: LocalDate,
    tradeRepository: TradeRepository,
    jalaliDateConverter: JalaliDateConverter,
    startInEditor: Boolean,
    onEditorLaunchHandled: () -> Unit,
    backLabel: String,
    onBack: () -> Unit,
    onPreviousDay: (() -> Unit)?,
    onNextDay: (() -> Unit)?,
    onSelectTab: (JournalTab) -> Unit,
    accountConsumerContext: AccountConsumerContext?,
    editorAccess: JournalEditorAccess,
) {
    val owner = remember(date, tradeRepository) { SimpleViewModelStoreOwner() }
    val factory = remember(date, tradeRepository, editorAccess.session) {
        JournalViewModelFactory(tradeRepository, date, startInEditor, editorAccess.session)
    }
    val viewModel = remember(owner, factory) {
        ViewModelProvider(owner, factory)[JournalViewModel::class.java]
    }
    val accountRegistration = remember(owner, accountConsumerContext) {
        accountConsumerContext?.registry?.register(
            accountConsumerContext.accountId,
            owner.viewModelStore::clear,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val loadImage: JournalImageLoader = remember(tradeRepository) {
        { tradeId, imageId, maxEdge ->
            tradeRepository.readTradeImage(tradeId, imageId) { it.sampledBitmap(maxEdge) }
        }
    }
    val editorActions = remember(viewModel, editorAccess.launchPhotoPicker) {
        TradeEditorActions(
            updateDraft = viewModel::updateDraft,
            selectResult = viewModel::selectResultType,
            updateLevel = viewModel::updateLevelInput,
            stepLevel = viewModel::stepLevel,
            pickPhoto = editorAccess.launchPhotoPicker?.let { launch -> { viewModel.pickPhoto(launch) } },
            submit = viewModel::submitTrade,
            cancel = viewModel::cancelEditing,
            keepEditing = viewModel::keepEditing,
            discard = viewModel::discardChanges,
        )
    }
    val jalaliDate = remember(date, jalaliDateConverter) {
        jalaliDateConverter.convertForDisplay(date)
    }

    DisposableEffect(owner) {
        onDispose {
            if (accountRegistration == null) {
                owner.viewModelStore.clear()
            } else {
                accountRegistration.close()
            }
        }
    }
    LaunchedEffect(viewModel) {
        if (startInEditor) onEditorLaunchHandled()
    }

    fun navigateIfIdle(action: () -> Unit) {
        if (viewModel.uiState.value.canNavigate) action()
    }
    BackHandler { navigateIfIdle(onBack) }

    JournalFrame(
        selectedTab = JournalTab.JOURNAL,
        onSelectTab = { tab -> navigateIfIdle { onSelectTab(tab) } },
        navigationEnabled = state.canNavigate,
    ) {
        JournalScreen(
            state = state,
            jalaliDate = jalaliDate,
            backLabel = backLabel,
            onBack = { navigateIfIdle(onBack) },
            onPreviousDay = onPreviousDay?.let { action -> { navigateIfIdle(action) } },
            onNextDay = onNextDay?.let { action -> { navigateIfIdle(action) } },
            onStartCreating = viewModel::startCreating,
            onEditTrade = viewModel::startEditing,
            onRequestDelete = viewModel::requestDelete,
            onCancelDelete = viewModel::cancelDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onRetry = viewModel::retryLoading,
            onWriteSuccessShown = viewModel::acknowledgeWriteSuccess,
            editorActions = editorActions,
            loadImage = loadImage,
        )
    }
}

@Composable
private fun rememberOnlineJournalEditorAccess(scope: Any?): JournalEditorAccess {
    val session = remember(scope) { JournalEditorSession() }
    val pending = remember(session) { PendingJournalPhotoResult() }
    val psychology = remember(session) { PsychologyEditorSession() }
    val picker = key(session) { rememberJournalPhotoPicker(pending) }
    DisposableEffect(session, pending) {
        onDispose {
            pending.deliver = null
            session.replace(null)
            psychology.draft.value = null
        }
    }
    return remember(session, picker, psychology) { JournalEditorAccess(session, picker, psychology) }
}

private data class JournalEditorAccess(
    val session: JournalEditorSession,
    val launchPhotoPicker: LaunchJournalPhotoPicker?,
    val psychologySession: PsychologyEditorSession,
)

/** A local draft survives rotation in memory only; it is never serialized with saved UI state. */
private class LocalEditorMemory : ViewModel() {
    val session = JournalEditorSession()
    val pendingPhoto = PendingJournalPhotoResult()
    val psychology = PsychologyEditorSession()

    fun clearDraft() {
        session.replace(null)
        pendingPhoto.deliver = null
        psychology.draft.value = null
    }

    override fun onCleared() = clearDraft()

    companion object {
        val factory = viewModelFactory { initializer { LocalEditorMemory() } }
    }
}

@Composable
private fun ModeBackgroundLock(lockController: com.tradelogfa.app.security.AppLockController) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val policy = remember { BackgroundLockPolicy() }
    DisposableEffect(lifecycleOwner, lockController) {
        val observer = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                policy.onBackground(SystemClock.elapsedRealtime())
            }

            override fun onStart(owner: LifecycleOwner) {
                if (policy.shouldLockOnForeground(SystemClock.elapsedRealtime())) {
                    lockController.lock()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun FailedClosedAccountScreen(onExitMode: (() -> Unit)?, onLogout: (() -> Unit)? = null) {
    SecureRouteStatusScreen(
        title = stringResource(R.string.debug_account_failed_title),
        message = stringResource(R.string.debug_account_failed_message),
        loading = false,
        primaryLabel = onLogout?.let { stringResource(R.string.account_sign_out) },
        onPrimary = onLogout,
        secondaryLabel = onExitMode?.let { stringResource(R.string.debug_change_mode) },
        onSecondary = onExitMode,
    )
}

private class SimpleViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

private data class AccountConsumerContext(
    val accountId: AuthUserId,
    val registry: AccountConsumerRegistry,
)

private val psychologyDaySaver = Saver<MutableStateFlow<LocalDate?>, Long>(
    save = { it.value?.toEpochDay() },
    restore = { MutableStateFlow(LocalDate.ofEpochDay(it)) },
)

private val journalNavigationSaver = listSaver<JournalNavigation, Any>(
    save = {
        listOf(it.calendarOpen, it.journalDate?.toEpochDay() ?: Long.MIN_VALUE, it.launchEditor, it.psychologyOpen)
    },
    restore = {
        JournalNavigation(
            calendarOpen = it[0] as Boolean,
            journalDate = (it[1] as Long).takeUnless { day -> day == Long.MIN_VALUE }?.let(LocalDate::ofEpochDay),
            launchEditor = it[2] as Boolean,
            psychologyOpen = it.getOrNull(3) as? Boolean ?: false,
        )
    },
)

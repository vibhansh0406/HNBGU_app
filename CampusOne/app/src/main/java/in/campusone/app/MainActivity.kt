package `in`.campusone.app

import `in`.campusone.app.ui.motion.sharedAxisX
import androidx.compose.runtime.CompositionLocalProvider
import `in`.campusone.app.ui.components.C1CommandPalette
import `in`.campusone.app.ui.components.C1NavRail
import `in`.campusone.app.ui.components.LocalOpenCommandPalette
import `in`.campusone.app.ui.screens.LocalUnreadNotificationCount
import `in`.campusone.app.ui.components.c1GlobalShortcuts
import `in`.campusone.app.ui.components.rememberAppCommands
import `in`.campusone.app.ui.theme.C1WindowSize
import `in`.campusone.app.ui.theme.LocalWindowSize
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home

import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.animation.AnimatedContent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import `in`.campusone.app.data.config.ApkUpdateManager
import `in`.campusone.app.data.config.ApkUpdatePhase
import `in`.campusone.app.data.config.AppConfig
import `in`.campusone.app.data.config.AppConfigRepository
import `in`.campusone.app.data.config.UpdatePolicy
import `in`.campusone.app.data.local.CampusOneDatabase
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.SupabaseSession
import `in`.campusone.app.data.repository.CoreCampusRepository
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.data.sync.SyncStateStore
import `in`.campusone.app.ui.components.C1BottomBar
import `in`.campusone.app.ui.components.C1NavDestination
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.screens.AnnouncementBanner
import `in`.campusone.app.ui.screens.AppGate
import `in`.campusone.app.ui.screens.FeatureUnavailableScreen
import `in`.campusone.app.ui.screens.MaintenanceScreen
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.screens.BrandSplash
import `in`.campusone.app.ui.screens.BrandSignIn
import `in`.campusone.app.ui.screens.AttendanceHubScreen
import `in`.campusone.app.ui.screens.HomeScreen
import `in`.campusone.app.ui.screens.MoreHubScreen
import `in`.campusone.app.ui.navigation.BottomNavTab
import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.screens.NoticeBoardScreen
import `in`.campusone.app.ui.screens.OnboardingScreen
import `in`.campusone.app.ui.screens.TimetableScreen
import `in`.campusone.app.ui.theme.CampusOneTheme
import `in`.campusone.app.ui.screens.CampusTour
import `in`.campusone.app.ui.screens.tourStops
import `in`.campusone.app.ui.screens.mayStartTour
import `in`.campusone.app.ui.components.C1ErrorState
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import `in`.campusone.app.ui.viewmodel.SetupSaveState
import `in`.campusone.app.ui.motion.PredictiveBackNav
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import `in`.campusone.app.ui.viewmodel.CoreViewModel
import `in`.campusone.app.ui.viewmodel.NoticeNavigationError
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var authManager: AuthManager

    @Inject
    lateinit var supabaseSync: SupabaseSyncRepository

    @Inject
    lateinit var userPreferences: UserPreferencesRepository

    @Inject
    lateinit var appConfigRepository: AppConfigRepository

    @Inject
    lateinit var database: CampusOneDatabase

    @Inject
    lateinit var syncStateStore: SyncStateStore

    private val apkUpdateManager by lazy(LazyThreadSafetyMode.NONE) { ApkUpdateManager(applicationContext) }

    /** Notification target delivered while the app is running (warm start via onNewIntent). */
    private var pendingNotificationTarget by mutableStateOf<Pair<String, String>?>(null)

    /** True while a Google sign-in is in flight, so the button can be re-enabled on cancel/fail. */
    private var signInInFlight: Boolean by mutableStateOf(false)

    private val googleSignInLauncher: ActivityResultLauncher<Intent> =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            // Clear the in-flight flag on cancel/failure so the button re-enables.
            signInInFlight = false
            result.data?.let { data ->
                val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                if (task.isSuccessful) {
                    task.result?.let { account ->
                        val idToken = account.idToken
                        if (idToken != null) {
                            lifecycleScope.launch {
                                val result = authManager.signInWithGoogle(idToken)
                                if (result.isSuccess) {
                                    val session = result.getOrNull()
                                    session?.user?.id?.let { uid ->
                                        val profileResult = authManager.ensureUserProfile(
                                            uid = uid,
                                            email = account.email,
                                            name = account.displayName
                                            // Role is assigned server-side by campusone_bootstrap_profile()
                                            // (SECURITY DEFINER, reads the authenticated JWT email). The client
                                            // never decides ADMIN.
                                        )
                                        if (!profileResult.isSuccess) {
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                "Profile save failed: ${profileResult.exceptionOrNull()?.message ?: ""}",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                        // Register FCM token for push notifications
                                        FirebaseMessaging.getInstance().token.addOnSuccessListener { fcmToken ->
                                            lifecycleScope.launch {
                                                supabaseSync.registerDeviceToken(
                                                    uid = uid,
                                                    fcmToken = fcmToken,
                                                    devicePlatform = "android",
                                                    deviceName = android.os.Build.MODEL,
                                                    email = account.email ?: ""
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    android.widget.Toast.makeText(
                                        this@MainActivity,
                                        "Sign-in failed: ${result.exceptionOrNull()?.message ?: "unknown error"}",
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    }
                } else {
                    val err = task.exception
                    val code = (err as? com.google.android.gms.common.api.ApiException)?.statusCode ?: -1
                    android.widget.Toast.makeText(
                        this@MainActivity,
                        "Google sign-in failed: code $code ${err?.message ?: ""}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme updates system bar contrast after loading the device preference.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            )
        )
        authManager.initGoogleSignIn()

        // Re-register the current device on every restored/renewed Supabase session.
        // This repairs missed token registration after first launch or transient network failure.
        lifecycleScope.launch {
            authManager.session.collectLatest { session ->
                val uid = session?.user?.id ?: return@collectLatest
                runCatching {
                    // Wait until the Supabase session is usable before calling the
                    // JWT-protected registration endpoint.
                    authManager.ensureFreshToken()
                    val fcmToken = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.google.firebase.messaging.FirebaseMessaging.getInstance().token.await()
                    }
                    val registered = supabaseSync.registerDeviceToken(
                        uid = uid,
                        fcmToken = fcmToken,
                        devicePlatform = "android",
                        deviceName = android.os.Build.MODEL,
                        email = authManager.currentUserEmail() ?: ""
                    )
                    android.util.Log.i(
                        "CampusOneFCM",
                        "Device token registration result: $registered"
                    )
                }.onFailure { error ->
                    android.util.Log.e("CampusOneFCM", "Device token registration failed", error)
                }
            }
        }
        val onGoogleSignIn = {
            signInInFlight = true
            googleSignInLauncher.launch(authManager.getSignInIntent())
        }
        // Handle notification tap intent from onCreate (cold start)
        handlePackageInstallerIntent(intent)
        pendingNotificationTarget = handleNotificationIntent(intent)
        setContent {
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val ws = when {
                config.screenWidthDp < 600 -> `in`.campusone.app.ui.theme.C1WindowSize.COMPACT
                config.screenWidthDp < 840 -> `in`.campusone.app.ui.theme.C1WindowSize.MEDIUM
                config.screenWidthDp < 1200 -> `in`.campusone.app.ui.theme.C1WindowSize.LARGE
                else -> `in`.campusone.app.ui.theme.C1WindowSize.EXPANDED
            }
            val appConfig by appConfigRepository.config.collectAsStateWithLifecycle()
            val dismissedUpdate by appConfigRepository.dismissedUpdate.collectAsStateWithLifecycle()
            val updateDownloadState by apkUpdateManager.state.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { apkUpdateManager.resume() }
            LaunchedEffect(updateDownloadState.phase) {
                while (updateDownloadState.phase == ApkUpdatePhase.DOWNLOADING) {
                    delay(650)
                    apkUpdateManager.refreshProgress()
                }
            }
            // Debug builds carry versionCode 1; never gate them behind release updates.
            val currentVersionCode = if (BuildConfig.DEBUG) Int.MAX_VALUE else BuildConfig.VERSION_CODE
            val updateStatus = androidx.compose.runtime.remember(appConfig, currentVersionCode) {
                UpdatePolicy.status(currentVersionCode, appConfig)
            }
            val darkMode by userPreferences.darkMode.collectAsStateWithLifecycle(initialValue = false)
            CampusOneTheme(windowSize = ws, dark = darkMode) {
                AppGate(
                    status = updateStatus,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    dismissed = dismissedUpdate,
                    downloadState = updateDownloadState,
                    onStartUpdate = { apkUpdateManager.startDownload(updateStatus.url, updateStatus.versionCode) },
                    onInstallUpdate = { apkUpdateManager.install() },
                    onCancelDownload = { apkUpdateManager.cancelDownload() },
                    onOpenInBrowser = { openUpdateUrl(updateStatus.url) },
                    onDismissUpdate = { code -> appConfigRepository.dismissOptionalUpdate(code) },
                    onRetry = { lifecycleScope.launch { appConfigRepository.refresh(force = true) } }
                ) { CampusOneRoot(
                    onGoogleSignIn = onGoogleSignIn,
                    authSession = authManager.session,
                    onSignOut = {
                        lifecycleScope.launch {
                            // Deactivate the device token while the session is
                            // still valid, then wipe account-scoped local data.
                            val fcmToken = runCatching { FirebaseMessaging.getInstance().token.await() }
                                .getOrNull()
                            if (!fcmToken.isNullOrBlank()) {
                                runCatching { supabaseSync.deactivateDeviceToken(fcmToken) }
                            }
                            withContext(Dispatchers.IO) {
                                runCatching { database.clearAllTables() }
                                runCatching { userPreferences.clearUserScoped() }
                                runCatching { syncStateStore.clearAll() }
                            }
                            pendingNotificationTarget = null
                            androidx.core.app.NotificationManagerCompat.from(this@MainActivity).cancelAll()
                            authManager.signOut()
                        }
                    },
                    isSigningIn = signInInFlight,
                    pendingNotificationTarget = pendingNotificationTarget,
                    onNotificationConsumed = { pendingNotificationTarget = null },
                    appConfig = appConfig,
                    onRetryConfig = { lifecycleScope.launch { appConfigRepository.refresh(force = true) } }
                ) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { appConfigRepository.refresh() }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePackageInstallerIntent(intent)
        val target = handleNotificationIntent(intent)
        if (target != null) {
            pendingNotificationTarget = target
        }
    }

    /** Launch Android's confirmation UI when PackageInstaller requests user action. */
    private fun handlePackageInstallerIntent(intent: Intent?) {
        if (intent?.action != "in.campusone.app.UPDATE_INSTALL_STATUS") return

        val confirmationIntent: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
        }
        intent.action = null

        if (confirmationIntent != null) {
            runCatching { startActivity(confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { error ->
                    android.util.Log.e("CampusOneUpdater", "Could not open Android install confirmation", error)
                    android.widget.Toast.makeText(
                        this,
                        "Android could not open the installer. Please retry the update.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
        } else {
            val status = intent.getIntExtra(
                android.content.pm.PackageInstaller.EXTRA_STATUS,
                android.content.pm.PackageInstaller.STATUS_FAILURE
            )
            val statusMessage = intent.getStringExtra(
                android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE
            ).orEmpty()
            apkUpdateManager.handleInstallStatus(status, statusMessage)
            android.util.Log.i("CampusOneUpdater", "PackageInstaller status: $status $statusMessage")
        }
    }

    /** Fallback when the in-app download fails: open the official release page. */
    private fun openUpdateUrl(url: String) {
        if (!UpdatePolicy.isSafeUpdateUrl(url)) return
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addCategory(Intent.CATEGORY_BROWSABLE)
            )
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(this, getString(R.string.update_no_browser), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Extracts notification target from an intent. Returns a Pair of (targetType, targetId) or null. */
    private fun handleNotificationIntent(intent: Intent): Pair<String, String>? {
        if (intent.action == "in.campusone.app.NOTIFICATION_CLICK") {
            val targetType = intent.getStringExtra("target_type") ?: ""
            val targetId = intent.getStringExtra("target_id") ?: ""
            intent.action = null
            return targetType to targetId
        }
        return null
    }
}

@Composable
private fun AlertOptIn(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.tour_later))
            }
            Button(onClick = {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                onDismiss()
            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.tour_alerts))
            }
        }
    }
}

@Composable
fun CampusOneRoot(
    onGoogleSignIn: () -> Unit,
    authSession: StateFlow<SupabaseSession?>,
    onSignOut: () -> Unit,
    isSigningIn: Boolean,
    coreViewModel: CoreViewModel = hiltViewModel(),
    studyCampusViewModel: StudyAndCampusViewModel = hiltViewModel(),
    communityViewModel: CommunityViewModel = hiltViewModel(),
    pendingNotificationTarget: Pair<String, String>? = null,
    onNotificationConsumed: () -> Unit = {},
    appConfig: AppConfig = AppConfig(),
    onRetryConfig: () -> Unit = {}
) {
    val authSessionState by authSession.collectAsStateWithLifecycle()
    val coreState by coreViewModel.uiState.collectAsStateWithLifecycle()
    val studyCampusState by studyCampusViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val account = authSessionState?.user?.id
    val stateHolder = key(account) { rememberSaveableStateHolder() }
    var touring by rememberSaveable(account) { mutableStateOf(false) }
    var offerAlerts by rememberSaveable(account) { mutableStateOf(false) }
    val tourOwner by coreViewModel.tourOwner.collectAsStateWithLifecycle()
    val readyAccount by coreViewModel.profileReady.collectAsStateWithLifecycle()
    val failedAccount by coreViewModel.profileFailed.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable(account) { mutableStateOf(BottomNavTab.HOME) }
    var pendingMoreScreen by rememberSaveable(account) { mutableStateOf<MoreSubScreen?>(null) }
    var paletteOpen by rememberSaveable(account) { mutableStateOf(false) }
    var pendingDay by rememberSaveable(account) { mutableStateOf<Long?>(null) }
    var pendingAssignmentId by rememberSaveable(account) { mutableStateOf<String?>(null) }
    val noticesSyncError by coreViewModel.noticesSyncError.collectAsStateWithLifecycle()
    val focusedNoticeId by coreViewModel.focusedNoticeId.collectAsStateWithLifecycle()
    val noticeNavigationError by coreViewModel.noticeNavigationError.collectAsStateWithLifecycle()
    val noticeUnavailableMessage = stringResource(R.string.notice_no_longer_available)
    val noticeLoadFailedMessage = stringResource(R.string.notice_load_failed)
    val noticesRefreshing by coreViewModel.noticesRefreshing.collectAsStateWithLifecycle()
    val timetableRefreshing by coreViewModel.timetableRefreshing.collectAsStateWithLifecycle()
    val savedNoticeIds by coreViewModel.savedNoticeIds.collectAsStateWithLifecycle()
    val lastSyncedAtMillis by coreViewModel.lastSyncedAtMillis.collectAsStateWithLifecycle()
    val unreadNotifications by communityViewModel.unreadNotificationCount.collectAsStateWithLifecycle()


    LaunchedEffect(Unit) {
        coreViewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(noticeNavigationError) {
        when (noticeNavigationError) {
            NoticeNavigationError.NOT_FOUND -> {
                snackbarHostState.showSnackbar(noticeUnavailableMessage)
                coreViewModel.consumeNoticeNavigationError()
            }
            NoticeNavigationError.LOAD_FAILED -> {
                snackbarHostState.showSnackbar(noticeLoadFailedMessage)
                coreViewModel.consumeNoticeNavigationError()
            }
            null -> Unit
        }
    }
    LaunchedEffect(Unit) {
        studyCampusViewModel.statusMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (authSessionState == null) {
        val seen by coreViewModel.introSeen.collectAsStateWithLifecycle()
        if (seen == null) {
            BrandSplash()
            return
        }
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            BrandSignIn(
                onGoogleSignIn = onGoogleSignIn,
                isSigningIn = isSigningIn,
                seen = seen == true,
                onNightChange = coreViewModel::chooseNightMode,
                onIntroSeen = coreViewModel::markIntroSeen
            )
        }
        return
    }

    // A restored session is not a new student while Room reads the saved profile.
    if (failedAccount != null && failedAccount == account) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            C1ErrorState(title = stringResource(R.string.setup_restore), message = stringResource(R.string.setup_connection),
                retryLabel = stringResource(R.string.action_retry), onRetry = coreViewModel::retryProfile)
            TextButton(onClick = onSignOut) { Text(stringResource(R.string.setup_switch)) }
        }
        return
    }
    if (coreState.isLoading || account.isNullOrBlank() || readyAccount != account ||
        coreState.profile.uid != account || coreState.isOnboarded != coreState.profile.onboardingCompleted) {
        BrandSplash()
        return
    }
    if (!coreState.isOnboarded) {
        val saveState by coreViewModel.setupSaveState.collectAsStateWithLifecycle()
        val signedInEmail = authSessionState?.user?.email ?: coreState.profile.email
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                key(account) { OnboardingScreen(
                    initialName = coreState.profile.name,
                    initialEmail = signedInEmail,
                    googleEmailKnown = !authSessionState?.user?.email.isNullOrBlank(),
                    saving = saveState == SetupSaveState.SAVING,
                    saveFailed = saveState == SetupSaveState.FAILED,
                    isOwner = authSessionState?.user?.id == CoreCampusRepository.OWNER_UID ||
                        coreState.profile.uid == CoreCampusRepository.OWNER_UID,
                    onCompleteSetup = { name, email, collegeName, courseId, courseName, semester, section, role ->
                        coreViewModel.completeOnboarding(
                            name, email, collegeName, courseId, courseName, semester, section, role
                        )
                    }
                ) }
            }
        }
        return
    }

    val isStaff = coreState.profile.role == UserRole.ADMIN
    if (appConfig.maintenanceMode && !isStaff) {
        MaintenanceScreen(message = appConfig.maintenanceMessage, onRetry = onRetryConfig)
        return
    }

    // Consume push links only after onboarding and maintenance checks have passed.
    fun openNotification(rawType: String, id: String) {
        touring = false
        offerAlerts = false
        coreViewModel.consumeTour()
        val type = rawType.trim().uppercase()
        pendingAssignmentId = null
        pendingMoreScreen = null
        paletteOpen = false
        if (type == "NOTICE" || type == "ANNOUNCEMENT") {
            if (id.isNotBlank()) coreViewModel.openNoticeFromNotification(id)
            currentTab = BottomNavTab.NOTICES
            return
        }
        if (type == "TIMETABLE" || type == "CLASS") {
            currentTab = BottomNavTab.TIMETABLE
            return
        }
        val destination = when (type) {
            "ASSIGNMENT", "DEADLINE" -> {
                pendingAssignmentId = id.takeIf { it.isNotBlank() }
                MoreSubScreen.ASSIGNMENTS
            }
            "EXAM", "SYLLABUS" -> MoreSubScreen.EXAMS_SYLLABUS
            "STUDY_MATERIAL", "STUDY_RESOURCE", "NOTES" -> MoreSubScreen.NOTES_PYQ
            "EVENT", "CLUB" -> MoreSubScreen.EVENTS_CLUBS
            "LOST_FOUND" -> MoreSubScreen.LOST_FOUND
            "PROFILE" -> MoreSubScreen.PROFILE
            "ADMIN" -> if (isStaff || coreState.profile.isActiveModerator) MoreSubScreen.ADMIN_PANEL else MoreSubScreen.NOTIFICATIONS
            "ROLE_REQUEST" -> if (isStaff) MoreSubScreen.SUPER_ADMIN_ROLES else MoreSubScreen.NOTIFICATIONS
            "OWNER_SECURITY" -> MoreSubScreen.SUPER_ADMIN_SECURITY
            "ACADEMIC_REVIEW" -> if (isStaff || coreState.profile.isActiveModerator) MoreSubScreen.ACADEMIC_REVIEW_TASKS else MoreSubScreen.NOTIFICATIONS
            else -> MoreSubScreen.NOTIFICATIONS
        }
        when (destination) {
            MoreSubScreen.ASSIGNMENTS, MoreSubScreen.EXAMS_SYLLABUS, MoreSubScreen.NOTES_PYQ,
            MoreSubScreen.EVENTS_CLUBS, MoreSubScreen.LOST_FOUND -> studyCampusViewModel.refreshLinkedContent(type, id)
            else -> Unit
        }
        pendingMoreScreen = destination
        currentTab = BottomNavTab.MORE
    }
    LaunchedEffect(pendingNotificationTarget, coreState.profile.uid) {
        val target = pendingNotificationTarget ?: return@LaunchedEffect
        if (coreState.profile.uid.isBlank()) return@LaunchedEffect
        openNotification(target.first, target.second)
        onNotificationConsumed()
    }

    val stops = remember(appConfig.featureAttendance, appConfig.featureNotices, isStaff) {
        tourStops(appConfig.featureAttendance || isStaff, appConfig.featureNotices || isStaff)
    }
    fun beginTour() {
        pendingMoreScreen = null
        currentTab = BottomNavTab.HOME
        paletteOpen = false
        touring = true
    }
    fun endTour() {
        touring = false
        currentTab = BottomNavTab.HOME
    }
    LaunchedEffect(tourOwner, account, pendingNotificationTarget) {
        if (tourOwner != null) {
            if (mayStartTour(tourOwner, coreState.profile.uid, coreState.isOnboarded, pendingNotificationTarget != null)) {
                offerAlerts = true
                beginTour()
            }
            coreViewModel.consumeTour()
        }
    }
    LaunchedEffect(currentTab, stops, pendingMoreScreen, focusedNoticeId, paletteOpen) {
        if (currentTab !in stops || pendingMoreScreen != null || focusedNoticeId != null || paletteOpen) touring = false
    }

    // Edge-to-edge ignores adjustResize on Android 11+, so the keyboard must be handled explicitly.
    val imeInsets = WindowInsets.ime
    val imeDensity = androidx.compose.ui.platform.LocalDensity.current
    val imeVisible by remember { derivedStateOf { imeInsets.getBottom(imeDensity) > 0 } }

    val navDestinations = listOf(
        C1NavDestination(Icons.Default.Home, Icons.Outlined.Home, stringResource(R.string.nav_home), shortLabel = stringResource(R.string.river_day_today)),
        C1NavDestination(Icons.Default.CheckCircle, Icons.Outlined.CheckCircle, stringResource(R.string.nav_attendance), shortLabel = stringResource(R.string.river_attendance)),
        C1NavDestination(Icons.Default.CalendarMonth, Icons.Outlined.CalendarMonth, stringResource(R.string.nav_timetable), shortLabel = stringResource(R.string.river_plan)),
        C1NavDestination(Icons.Default.Campaign, Icons.Outlined.Campaign, stringResource(R.string.nav_notices), coreState.unreadNoticeCount, shortLabel = stringResource(R.string.river_notices)),
        C1NavDestination(
            Icons.Filled.GridView,
            Icons.Outlined.GridView,
            stringResource(R.string.nav_more),
            unreadNotifications,
            shortLabel = stringResource(R.string.nav_more_short)
        )
    )
    val railMode = LocalWindowSize.current != C1WindowSize.COMPACT
    CompositionLocalProvider(LocalOpenCommandPalette provides { paletteOpen = true },
        LocalUnreadNotificationCount provides unreadNotifications) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .c1GlobalShortcuts(
                    onPalette = { paletteOpen = true },
                    onTab = { BottomNavTab.fromIndex(it)?.let { tab -> currentTab = tab } }
                )
        ) {
            if (railMode) {
                C1NavRail(
                    destinations = navDestinations,
                    selectedIndex = currentTab.ordinal,
                    onSelect = { BottomNavTab.fromIndex(it)?.let { tab -> currentTab = tab } },
                    searchLabel = stringResource(R.string.cmd_open),
                    onSearch = { paletteOpen = true }
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { `in`.campusone.app.ui.components.CampusMessages(snackbarHostState) },
                bottomBar = {
                    if (!railMode && !imeVisible) {
                        C1BottomBar(
                            destinations = navDestinations,
                            selectedIndex = currentTab.ordinal,
                            onSelect = { BottomNavTab.fromIndex(it)?.let { tab -> currentTab = tab } }
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                if (appConfig.announcementEnabled && appConfig.announcementBanner.isNotBlank()) {
                    AnnouncementBanner(appConfig.announcementBanner)
                }
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize()
                    ) {
                    PredictiveBackNav(
                        enabled = currentTab != BottomNavTab.HOME,
                        onBack = { currentTab = BottomNavTab.HOME }
                    ) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = sharedAxisX<BottomNavTab>(LocalReducedMotion.current) { from, to ->
                                to.ordinal > from.ordinal
                            },
                            label = "bottomTabTransition"
                        ) { tab ->
                        stateHolder.SaveableStateProvider(tab.name) {
                            when (tab) {
                                BottomNavTab.HOME -> HomeScreen(
                                uiState = coreState,
                                campusEvents = studyCampusState.events,
                                assignments = studyCampusState.assignments.takeIf {
                                    studyCampusState.profile.uid == coreState.profile.uid &&
                                        studyCampusState.profile.sectionKey == coreState.profile.sectionKey &&
                                        studyCampusState.profile.collegeName == coreState.profile.collegeName
                                }.orEmpty(),
                                exams = studyCampusState.exams.takeIf {
                                    studyCampusState.profile.uid == coreState.profile.uid &&
                                        studyCampusState.profile.sectionKey == coreState.profile.sectionKey &&
                                        studyCampusState.profile.collegeName == coreState.profile.collegeName
                                }.orEmpty(),
                                onOpenAssignment = { id -> openNotification("ASSIGNMENT", id) },
                                dataRefreshError = noticesSyncError,
                                onOpenProfile = {
                                    pendingMoreScreen = MoreSubScreen.PROFILE
                                    currentTab = BottomNavTab.MORE
                                },
                                onOpenNotifications = {
                                    pendingMoreScreen = MoreSubScreen.NOTIFICATIONS
                                    currentTab = BottomNavTab.MORE
                                },
                                onOpenAttendance = { currentTab = BottomNavTab.ATTENDANCE },
                                onOpenTimetable = { currentTab = BottomNavTab.TIMETABLE },
                                onNightChange = coreViewModel::chooseNightMode,
                                onOpenDay = { epochDay ->
                                    pendingDay = epochDay
                                    currentTab = BottomNavTab.TIMETABLE
                                },
                                onOpenNotices = { currentTab = BottomNavTab.NOTICES },
                                onOpenNotice = { noticeId ->
                                    touring = false
                                    coreViewModel.openNoticeFromNotification(noticeId)
                                    currentTab = BottomNavTab.NOTICES
                                },
                                onOpenMore = { screen ->
                                    pendingMoreScreen = screen
                                    currentTab = BottomNavTab.MORE
                                },
                                onRetryRefresh = coreViewModel::refreshNotices,
                                unreadNotifications = unreadNotifications,
                                lastSyncedAtMillis = lastSyncedAtMillis,
                                onStartClassStatusSync = {
                                    if (appConfig.featureClassStatus) {
                                        coreViewModel.startClassStatusSync(coreState.profile.sectionKey)
                                    }
                                },
                                onStopClassStatusSync = coreViewModel::stopClassStatusSync
                            )
                                BottomNavTab.ATTENDANCE -> if (!appConfig.featureAttendance && !isStaff) {
                                    FeatureUnavailableScreen(stringResource(R.string.nav_attendance))
                                } else AttendanceHubScreen(
                                uiState = coreState,
                                onSetStatus = coreViewModel::setOccurrenceStatus,
                                onMarkMany = coreViewModel::markOccurrences,
                                onAddExtraClass = coreViewModel::addExtraClass,
                                onAddExtraClassForNewSubject = coreViewModel::addExtraClassForNewSubject,
                                onUpdateLog = coreViewModel::updateAttendanceLog,
                                onDeleteLog = coreViewModel::deleteAttendanceLog,
                                onTargetPctChange = coreViewModel::updateTargetPercentage,
                                onOpenNotifications = {
                                    pendingMoreScreen = MoreSubScreen.NOTIFICATIONS
                                    currentTab = BottomNavTab.MORE
                                },
                                onOpenProfile = {
                                    pendingMoreScreen = MoreSubScreen.PROFILE
                                    currentTab = BottomNavTab.MORE
                                }
                                )
                                BottomNavTab.TIMETABLE -> TimetableScreen(
                                requestedDay = pendingDay,
                                consumeDay = { pendingDay = null },
                                uiState = coreState,
                                onUpdateReminderMinutes = coreViewModel::updateReminderLeadMinutes,
                                onRefresh = coreViewModel::refreshTimetable,
                                isRefreshing = timetableRefreshing,
                                lastSyncedAtMillis = lastSyncedAtMillis,
                                onOpenNotifications = {
                                    pendingMoreScreen = MoreSubScreen.NOTIFICATIONS
                                    currentTab = BottomNavTab.MORE
                                },
                                onOpenProfile = {
                                    pendingMoreScreen = MoreSubScreen.PROFILE
                                    currentTab = BottomNavTab.MORE
                                },
                                onPublishClassStatus = coreViewModel::publishClassStatus,
                                onStartClassStatusSync = {
                                    if (appConfig.featureClassStatus) {
                                        coreViewModel.startClassStatusSync(coreState.profile.sectionKey)
                                    }
                                },
                                onStopClassStatusSync = coreViewModel::stopClassStatusSync
                                )
                                BottomNavTab.NOTICES -> if (!appConfig.featureNotices && !isStaff) {
                                    FeatureUnavailableScreen(stringResource(R.string.nav_notices))
                                } else NoticeBoardScreen(
                                uiState = coreState,
                                onMarkNoticeRead = { id -> touring = false; coreViewModel.markNoticeRead(id) },
                                onMarkAllRead = coreViewModel::markAllNoticesRead,
                                onPostNotice = coreViewModel::postNotice,
                                submission = coreViewModel.submission.collectAsStateWithLifecycle().value,
                                onResetSubmission = coreViewModel::resetSubmission,
                                onUploadNoticeAttachment = coreViewModel::uploadNoticeAttachment,
                                onDownloadNoticeAttachment = coreViewModel::downloadNoticeAttachment,
                                dataRefreshError = noticesSyncError,
                                onRetryRefresh = coreViewModel::refreshNotices,
                                isRefreshing = noticesRefreshing,
                                onRefresh = coreViewModel::refreshNotices,
                                focusNoticeId = focusedNoticeId,
                                onFocusConsumed = coreViewModel::clearFocusedNotice,
                                onMarkNoticeUnread = coreViewModel::markNoticeUnread,
                                savedNoticeIds = savedNoticeIds,
                                onToggleSavedNotice = coreViewModel::toggleSavedNotice,
                                lastSyncedAtMillis = lastSyncedAtMillis,
                                onOpenNotifications = {
                                    pendingMoreScreen = MoreSubScreen.NOTIFICATIONS
                                    currentTab = BottomNavTab.MORE
                                },
                                onOpenProfile = {
                                    pendingMoreScreen = MoreSubScreen.PROFILE
                                    currentTab = BottomNavTab.MORE
                                }
                                )
                                BottomNavTab.MORE -> MoreHubScreen(
                                uiState = studyCampusState,
                                viewModel = studyCampusViewModel,
                                onSignOut = {
                                    onSignOut()
                                    currentTab = BottomNavTab.HOME
                                },
                                onOpenTimetable = { currentTab = BottomNavTab.TIMETABLE },
                                onOpenAttendance = { currentTab = BottomNavTab.ATTENDANCE },
                                onOpenNotices = { currentTab = BottomNavTab.NOTICES },
                                onReplayTour = ::beginTour,
                                onOpenDestination = { touring = false },
                                deepLink = pendingMoreScreen,
                                onDeepLinkConsumed = { pendingMoreScreen = null },
                                communityViewModel = communityViewModel,
                                coreViewModel = coreViewModel,
                                onNotificationNavigate = ::openNotification,
                                focusAssignmentId = pendingAssignmentId,
                                onFocusAssignmentConsumed = { pendingAssignmentId = null }
                            )
                            }
                        }
                    }
                    }
                }
                if (!imeVisible && !paletteOpen && pendingNotificationTarget == null) {
                    if (touring) {
                        CampusTour(currentTab, stops, navDestinations, { currentTab = it }, ::endTour)
                    } else if (offerAlerts && currentTab == BottomNavTab.HOME) {
                        AlertOptIn { offerAlerts = false }
                    }
                }
            }
                }
        }
            }
        }
        androidx.activity.compose.BackHandler(enabled = touring && !paletteOpen && !imeVisible) {
            val previous = stops.indexOf(currentTab) - 1
            if (previous >= 0) currentTab = stops[previous] else endTour()
        }
        if (paletteOpen) {
            C1CommandPalette(
                commands = rememberAppCommands(
                    showShortcuts = railMode,
                    onTab = { BottomNavTab.fromIndex(it)?.let { tab -> currentTab = tab } },
                    onMore = {
                        pendingMoreScreen = it
                        currentTab = BottomNavTab.MORE
                    }
                ),
                placeholder = stringResource(R.string.cmd_placeholder),
                emptyText = stringResource(R.string.cmd_empty),
                onDismiss = { paletteOpen = false }
            )
        }
    }

}

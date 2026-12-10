package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.appwrite.AppwriteClient
import com.example.data.appwrite.AppwriteConfig
import com.example.data.appwrite.AuthRepository
import com.example.data.model.AppLanguage
import com.example.data.model.CallQualityMode
import com.example.data.model.PublicProfile
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.repository.CallAndNotificationRepository
import com.example.data.repository.FeedAndStoriesRepository
import com.example.data.repository.LocalAppPreferences
import com.example.data.repository.MessagingRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.ProfileAndSocialRepository
import com.example.localization.BivaLocalization
import com.example.media.MediaUploadHelper
import com.example.notifications.BivaNotificationHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.calls.ActiveCallScreen
import com.example.ui.calls.CallsScreen
import com.example.ui.chats.ChatDetailScreen
import com.example.ui.chats.ChatsListScreen
import com.example.ui.components.BivaMarkIcon
import com.example.ui.contacts.ContactsScreen
import com.example.ui.home.HomeScreen
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.BivaConnectTheme
import com.example.ui.theme.BivaDeepBlue
import com.example.ui.theme.CallDeclineRed
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.BivaMainViewModel
import com.example.webrtc.NetworkQualityMonitor
import kotlinx.coroutines.launch

private object BivaRoutes {
    const val HOME = "home"
    const val CHATS = "chats"
    const val CALLS = "calls"
    const val CONTACTS = "contacts"
    const val MY_PROFILE = "my_profile"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val USER_PROFILE = "user_profile/{userId}"
    const val CHAT_DETAIL = "chat_detail/{conversationId}"
    const val ACTIVE_CALL = "active_call/{callId}"

    fun userProfile(userId: String) = "user_profile/$userId"
    fun chatDetail(conversationId: String) = "chat_detail/$conversationId"
    fun activeCall(callId: String) = "active_call/$callId"
}

private data class BivaNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private val appwriteClient by lazy { AppwriteClient(applicationContext) }
    private val authRepository by lazy { AuthRepository(appwriteClient) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BivaNotificationHelper.ensureChannels(this)
        handleOAuthIntent(intent)

        setContent {
            val appContext = applicationContext
            val scope = rememberCoroutineScope()
            val preferencesRepo = remember { PreferencesRepository(appContext) }
            val prefs by preferencesRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = LocalAppPreferences()
            )

            val currentSession by authRepository.sessionFlow.collectAsStateWithLifecycle()

            BivaConnectTheme(themeMode = prefs.themeMode) {
                val session = currentSession
                if (session == null) {
                    AuthScreen(
                        authRepository = authRepository,
                        language = prefs.language,
                        onLanguageSelected = { lang ->
                            scope.launch { preferencesRepo.setLanguage(lang) }
                        },
                        onAuthSuccess = {}
                    )
                } else {
                    key(session.userId) {
                        val mainViewModel: BivaMainViewModel = viewModel(
                            key = session.userId,
                            factory = viewModelFactory {
                                initializer {
                                    BivaMainViewModel(
                                        currentUserId = session.userId,
                                        authRepository = authRepository,
                                        profileRepository = ProfileAndSocialRepository(appwriteClient),
                                        messagingRepository = MessagingRepository(appwriteClient),
                                        feedRepository = FeedAndStoriesRepository(appwriteClient),
                                        callRepository = CallAndNotificationRepository(appwriteClient),
                                        preferencesRepository = preferencesRepo,
                                        mediaUploadHelper = MediaUploadHelper(appContext, appwriteClient),
                                        networkMonitor = NetworkQualityMonitor(appContext),
                                        appContext = appContext
                                    )
                                }
                            }
                        )
                        AuthenticatedBivaShell(
                            viewModel = mainViewModel,
                            language = prefs.language,
                            themeMode = prefs.themeMode,
                            lowDataMode = prefs.lowDataMode
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == AppwriteConfig.callbackScheme) {
            lifecycleScope.launch {
                authRepository.handleOAuthCallback(data)
            }
        }
    }
}

@Composable
private fun AuthenticatedBivaShell(
    viewModel: BivaMainViewModel,
    language: AppLanguage,
    themeMode: ThemeMode,
    lowDataMode: Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val strings = BivaLocalization.forLanguage(language)
    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val myProfile = (myProfileState as? UiState.Success)?.data
    val callHistoryState by viewModel.callHistory.collectAsStateWithLifecycle()
    val networkHealth by viewModel.networkHealth.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationPrompted by rememberSaveable { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(viewModel.currentUserId) {
        if (!notificationPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPrompted = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topLevelRoutes = listOf(
        BivaNavItem(BivaRoutes.HOME, strings.homeTab, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        BivaNavItem(BivaRoutes.CHATS, strings.chatsTab, Icons.Filled.Chat, Icons.Outlined.Chat, "nav_chats"),
        BivaNavItem(BivaRoutes.CALLS, strings.callsTab, Icons.Filled.Call, Icons.Outlined.Call, "nav_calls"),
        BivaNavItem(BivaRoutes.CONTACTS, strings.contactsTab, Icons.Filled.Contacts, Icons.Outlined.Contacts, "nav_contacts"),
        BivaNavItem(BivaRoutes.MY_PROFILE, strings.profileTab, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
    )
    val showTopLevelNav = currentRoute in topLevelRoutes.map { it.route }

    val startDirectChat: (String) -> Unit = { targetUid ->
        scope.launch {
            viewModel.messagingRepository.getOrCreateDirectConversation(targetUid)
                .onSuccess { convId -> navController.navigate(BivaRoutes.chatDetail(convId)) }
                .onFailure { viewModel.emitMessage(it.localizedMessage ?: "Unable to start chat") }
        }
    }

    val launchCall: (List<String>, Boolean) -> Unit = { participantUids, isVideo ->
        scope.launch {
            val caller = myProfile ?: PublicProfile(
                userId = viewModel.currentUserId,
                displayName = "Biva User",
                bivaId = "user_${viewModel.currentUserId.take(6).lowercase()}"
            )
            val quality = if (lowDataMode) {
                if (isVideo) CallQualityMode.LOW_DATA else CallQualityMode.AUDIO_ONLY
            } else {
                networkHealth.recommendedQuality
            }
            viewModel.callRepository.createOutgoingCall(
                caller = caller,
                participantUids = participantUids,
                callType = if (isVideo) "video" else "voice",
                qualityMode = quality
            ).onSuccess { callId ->
                navController.navigate(BivaRoutes.activeCall(callId))
            }.onFailure {
                viewModel.emitMessage(it.localizedMessage ?: "Unable to initiate call")
            }
        }
    }

    val incomingCall = remember(callHistoryState, currentRoute) {
        val calls = (callHistoryState as? UiState.Success)?.data.orEmpty()
        calls.firstOrNull {
            it.status == "ringing" &&
                it.callerId != viewModel.currentUserId &&
                currentRoute != BivaRoutes.ACTIVE_CALL
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar {
                        topLevelRoutes.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        header = {
                            BivaMarkIcon(
                                size = 34.dp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    ) {
                        topLevelRoutes.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = BivaRoutes.HOME
                    ) {
                        composable(BivaRoutes.HOME) {
                            HomeScreen(
                                viewModel = viewModel,
                                language = language,
                                lowDataMode = lowDataMode,
                                onOpenSearch = { navController.navigate(BivaRoutes.CONTACTS) },
                                onOpenNotifications = { navController.navigate(BivaRoutes.NOTIFICATIONS) },
                                onOpenProfile = { uid ->
                                    if (uid == viewModel.currentUserId) {
                                        navController.navigate(BivaRoutes.MY_PROFILE)
                                    } else {
                                        navController.navigate(BivaRoutes.userProfile(uid))
                                    }
                                },
                                onStartChat = startDirectChat
                            )
                        }

                        composable(BivaRoutes.CHATS) {
                            ChatsListScreen(
                                viewModel = viewModel,
                                language = language,
                                onOpenChat = { convId -> navController.navigate(BivaRoutes.chatDetail(convId)) }
                            )
                        }

                        composable(BivaRoutes.CALLS) {
                            CallsScreen(
                                viewModel = viewModel,
                                language = language,
                                onOpenCallSession = { callId -> navController.navigate(BivaRoutes.activeCall(callId)) },
                                onStartNewCall = launchCall
                            )
                        }

                        composable(BivaRoutes.CONTACTS) {
                            ContactsScreen(
                                viewModel = viewModel,
                                language = language,
                                onOpenProfile = { uid ->
                                    if (uid == viewModel.currentUserId) {
                                        navController.navigate(BivaRoutes.MY_PROFILE)
                                    } else {
                                        navController.navigate(BivaRoutes.userProfile(uid))
                                    }
                                },
                                onStartChat = startDirectChat,
                                onStartCall = { uid, isVideo -> launchCall(listOf(uid), isVideo) }
                            )
                        }

                        composable(BivaRoutes.MY_PROFILE) {
                            ProfileScreen(
                                targetUserId = viewModel.currentUserId,
                                viewModel = viewModel,
                                language = language,
                                lowDataMode = lowDataMode,
                                showBack = false,
                                onOpenSettings = { navController.navigate(BivaRoutes.SETTINGS) },
                                onStartChat = startDirectChat,
                                onStartCall = { uid, isVideo -> launchCall(listOf(uid), isVideo) }
                            )
                        }

                        composable(
                            route = BivaRoutes.USER_PROFILE,
                            arguments = listOf(navArgument("userId") { type = NavType.StringType })
                        ) { entry ->
                            val targetUid = entry.arguments?.getString("userId") ?: viewModel.currentUserId
                            ProfileScreen(
                                targetUserId = targetUid,
                                viewModel = viewModel,
                                language = language,
                                lowDataMode = lowDataMode,
                                showBack = true,
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate(BivaRoutes.SETTINGS) },
                                onStartChat = startDirectChat,
                                onStartCall = { uid, isVideo -> launchCall(listOf(uid), isVideo) }
                            )
                        }

                        composable(
                            route = BivaRoutes.CHAT_DETAIL,
                            arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
                        ) { entry ->
                            val convId = entry.arguments?.getString("conversationId") ?: ""
                            ChatDetailScreen(
                                conversationId = convId,
                                viewModel = viewModel,
                                language = language,
                                lowDataMode = lowDataMode,
                                onBack = { navController.popBackStack() },
                                onStartCall = launchCall
                            )
                        }

                        composable(
                            route = BivaRoutes.ACTIVE_CALL,
                            arguments = listOf(navArgument("callId") { type = NavType.StringType })
                        ) { entry ->
                            val callId = entry.arguments?.getString("callId") ?: ""
                            ActiveCallScreen(
                                callId = callId,
                                viewModel = viewModel,
                                language = language,
                                lowDataMode = lowDataMode,
                                onCallEnded = { navController.popBackStack() }
                            )
                        }

                        composable(BivaRoutes.NOTIFICATIONS) {
                            NotificationsScreen(
                                viewModel = viewModel,
                                language = language,
                                onBack = { navController.popBackStack() },
                                onOpenChat = { convId -> navController.navigate(BivaRoutes.chatDetail(convId)) },
                                onOpenCall = { callId -> navController.navigate(BivaRoutes.activeCall(callId)) },
                                onOpenProfile = { uid -> navController.navigate(BivaRoutes.userProfile(uid)) }
                            )
                        }

                        composable(BivaRoutes.SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                language = language,
                                themeMode = themeMode,
                                lowDataMode = lowDataMode,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    // Global In-App Incoming Call Banner
                    if (incomingCall != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = BivaDeepBlue,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(12.dp)
                                .fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (incomingCall.callType == "video") "Incoming Video Call" else "Incoming Voice Call",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = "${incomingCall.callerName} (@${incomingCall.callerBivaId})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            viewModel.callRepository.updateCallSdpAndStatus(
                                                callId = incomingCall.id,
                                                status = "rejected"
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CallDeclineRed)
                                ) {
                                    Icon(Icons.Filled.CallEnd, contentDescription = strings.declineCall, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { navController.navigate(BivaRoutes.activeCall(incomingCall.id)) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen)
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = strings.acceptCall, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.acceptCall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

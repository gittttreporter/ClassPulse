package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.local.NetworkMonitor
import com.example.data.local.OfflineCacheDatabase
import com.example.data.local.PreferencesManager
import com.example.data.model.Assignment
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.ClassPulseRepository
import com.example.notifications.NotificationHelper
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.assignments.AssignmentsScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.RoleOnboardingScreen
import com.example.ui.calendar.CalendarScreen
import com.example.ui.components.DarkModeToggleButton
import com.example.ui.components.OfflineBanner
import com.example.ui.components.StatusPill
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.settings.SettingsBottomSheet
import com.example.ui.theme.ClassPulseTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.ClassPulseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_ASSIGNMENTS = "assignments"
const val ROUTE_CALENDAR = "calendar"
const val ROUTE_ANALYTICS = "analytics"

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch(Dispatchers.IO) {
            NotificationHelper.ensureChannels(applicationContext)
        }
        setContent {
            ClassPulseRoot()
        }
    }
}

@Composable
fun ClassPulseRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesManager(context.applicationContext) }
    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    ClassPulseTheme(themeMode = themeMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                isDark = isDark,
                onToggleDark = {
                    scope.launch {
                        prefs.setThemeMode(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                    }
                },
                onAuthSuccess = {}
            )
        } else {
            key(user.uid) {
                AuthenticatedApp(
                    firebaseUser = user,
                    themeMode = themeMode,
                    isDark = isDark
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    firebaseUser: FirebaseUser,
    themeMode: ThemeMode,
    isDark: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ClassPulseViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val dao = OfflineCacheDatabase.getInstance(app).offlineCacheDao()
                val repo = ClassPulseRepository(db = db, offlineDao = dao)
                val prefs = PreferencesManager(app)
                val netMonitor = NetworkMonitor(app)
                ClassPulseViewModel(
                    repository = repo,
                    preferencesManager = prefs,
                    networkMonitor = netMonitor,
                    appContext = app,
                    currentUserId = firebaseUser.uid
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    var askedNotifPerm by rememberSaveable { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    LaunchedEffect(Unit) {
        delay(350L)
        if (!askedNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            askedNotifPerm = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val performSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope
        )
    }

    when (val state = profileState) {
        UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to load profile",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = performSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
                RoleOnboardingScreen(
                    defaultDisplayName = firebaseUser.displayName ?: "",
                    email = firebaseUser.email ?: "",
                    isBusy = isBusy,
                    isDark = isDark,
                    onToggleDark = { viewModel.toggleDarkTheme(isDark) },
                    onConfirmRole = { role, name ->
                        viewModel.createProfile(role, name, firebaseUser.email ?: "")
                    },
                    onSignOut = performSignOut
                )
            } else {
                MainWorkspace(
                    profile = profile,
                    viewModel = viewModel,
                    themeMode = themeMode,
                    isDark = isDark,
                    isOnline = isOnline,
                    onSignOut = performSignOut
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainWorkspace(
    profile: UserProfile,
    viewModel: ClassPulseViewModel,
    themeMode: ThemeMode,
    isDark: Boolean,
    isOnline: Boolean,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val classroomsState by viewModel.classroomsState.collectAsStateWithLifecycle()
    val enrollmentsState by viewModel.enrollmentsState.collectAsStateWithLifecycle()
    val assignmentsState by viewModel.assignmentsState.collectAsStateWithLifecycle()
    val evaluationsState by viewModel.evaluationsState.collectAsStateWithLifecycle()
    val homeworkProgressState by viewModel.homeworkProgressState.collectAsStateWithLifecycle()
    val parentLinks by viewModel.parentLinksState.collectAsStateWithLifecycle()
    val analyticsSummary by viewModel.teacherAnalytics.collectAsStateWithLifecycle()
    val deadlineAlertsEnabled by viewModel.deadlineAlertsEnabled.collectAsStateWithLifecycle()
    val evaluationAlertsEnabled by viewModel.evaluationAlertsEnabled.collectAsStateWithLifecycle()

    val classrooms = (classroomsState as? UiState.Success)?.data.orEmpty()
    val enrollments = (enrollmentsState as? UiState.Success)?.data.orEmpty()
    val assignments = (assignmentsState as? UiState.Success)?.data.orEmpty()
    val evaluations = (evaluationsState as? UiState.Success)?.data.orEmpty()
    val homeworkProgress = (homeworkProgressState as? UiState.Success)?.data.orEmpty()

    var showSettings by remember { mutableStateOf(false) }
    var pendingSelectedAssignment by remember { mutableStateOf<Assignment?>(null) }

    LaunchedEffect(Unit) {
        viewModel.actionMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val role = profile.roleEnum()
    val navItems = remember(role) {
        buildList {
            add(NavDestinationItem(ROUTE_DASHBOARD, "Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard))
            add(NavDestinationItem(ROUTE_ASSIGNMENTS, "Tasks", Icons.AutoMirrored.Filled.Assignment, Icons.AutoMirrored.Outlined.Assignment))
            add(NavDestinationItem(ROUTE_CALENDAR, "Calendar", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth))
            if (role == UserRole.TEACHER) {
                add(NavDestinationItem(ROUTE_ANALYTICS, "Analytics", Icons.Filled.Analytics, Icons.Outlined.Analytics))
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "ClassPulse",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = role.label,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    },
                    actions = {
                        DarkModeToggleButton(
                            isDark = isDark,
                            onToggle = { viewModel.toggleDarkTheme(isDark) }
                        )
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings and account"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("nav_${item.route}")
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
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.route}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OfflineBanner(isOnline = isOnline)

                    Box(
                        modifier = Modifier
                            .widthIn(max = 780.dp)
                            .fillMaxSize()
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_DASHBOARD
                        ) {
                            composable(ROUTE_DASHBOARD) {
                                DashboardScreen(
                                    profile = profile,
                                    classrooms = classrooms,
                                    enrollments = enrollments,
                                    assignments = assignments,
                                    evaluations = evaluations,
                                    homeworkProgress = homeworkProgress,
                                    parentLinks = parentLinks,
                                    onNavigateToAssignments = { navigateTab(ROUTE_ASSIGNMENTS) },
                                    onNavigateToCalendar = { navigateTab(ROUTE_CALENDAR) },
                                    onNavigateToAnalytics = { navigateTab(ROUTE_ANALYTICS) },
                                    onCreateClassroom = { name, subject, section, cohortGroup ->
                                        viewModel.createClassroom(
                                            name = name,
                                            subject = subject,
                                            section = section,
                                            cohortGroup = cohortGroup,
                                            teacherName = profile.displayName
                                        )
                                    },
                                    onJoinClassroom = { code ->
                                        viewModel.joinClassroom(
                                            code = code,
                                            studentName = profile.displayName,
                                            studentCode = profile.studentCode,
                                            linkedParentIds = parentLinks.map { it.parentId }
                                        )
                                    },
                                    onLinkStudent = { code ->
                                        viewModel.linkStudent(code)
                                    },
                                    onOpenAssignment = { asg ->
                                        pendingSelectedAssignment = asg
                                        navigateTab(ROUTE_ASSIGNMENTS)
                                    },
                                    onCopiedCode = {
                                        scope.launch { snackbarHostState.showSnackbar("Code copied to clipboard") }
                                    }
                                )
                            }

                            composable(ROUTE_ASSIGNMENTS) {
                                AssignmentsScreen(
                                    profile = profile,
                                    classrooms = classrooms,
                                    assignments = assignments,
                                    homeworkProgress = homeworkProgress,
                                    initialSelectedAssignment = pendingSelectedAssignment,
                                    onClearInitialAssignment = { pendingSelectedAssignment = null },
                                    onCreateAssignment = { cls, title, desc, attachments, dueMillis ->
                                        viewModel.createAssignment(
                                            classroom = cls,
                                            teacherName = profile.displayName,
                                            title = title,
                                            description = desc,
                                            attachments = attachments,
                                            dueDateMillis = dueMillis
                                        )
                                    },
                                    onDeleteAssignment = { id -> viewModel.deleteAssignment(id) },
                                    onToggleHomeworkFinished = { asg, completed ->
                                        viewModel.toggleHomeworkFinished(
                                            assignment = asg,
                                            studentName = profile.displayName,
                                            studentCode = profile.studentCode,
                                            linkedParentIds = parentLinks.map { it.parentId },
                                            completed = completed
                                        )
                                    }
                                )
                            }

                            composable(ROUTE_CALENDAR) {
                                CalendarScreen(
                                    profile = profile,
                                    classrooms = classrooms,
                                    assignments = assignments,
                                    evaluations = evaluations,
                                    onCreateEvaluation = { cls, title, type, notes, sampleText, sampleAttachments, dateMillis, duration ->
                                        viewModel.createEvaluation(
                                            classroom = cls,
                                            teacherName = profile.displayName,
                                            title = title,
                                            type = type,
                                            notes = notes,
                                            examSampleText = sampleText,
                                            examSampleAttachments = sampleAttachments,
                                            scheduledDateMillis = dateMillis,
                                            durationMinutes = duration
                                        )
                                    },
                                    onDeleteEvaluation = { id -> viewModel.deleteEvaluation(id) }
                                )
                            }

                            composable(ROUTE_ANALYTICS) {
                                AnalyticsScreen(summary = analyticsSummary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsBottomSheet(
            profile = profile,
            themeMode = themeMode,
            deadlineAlertsEnabled = deadlineAlertsEnabled,
            evaluationAlertsEnabled = evaluationAlertsEnabled,
            onDismiss = { showSettings = false },
            onThemeModeSelected = { mode -> viewModel.setThemeMode(mode) },
            onDeadlineAlertsChanged = { enabled -> viewModel.setDeadlineAlertsEnabled(enabled) },
            onEvaluationAlertsChanged = { enabled -> viewModel.setEvaluationAlertsEnabled(enabled) },
            onTestNotification = {
                viewModel.sendTestDeadlineNotification()
                scope.launch { snackbarHostState.showSnackbar("Deadline alert sent") }
            },
            onCopiedCode = {
                scope.launch { snackbarHostState.showSnackbar("Link code copied to clipboard") }
            },
            onSwitchRole = { viewModel.resetProfileRole() },
            onSignOut = onSignOut
        )
    }
}

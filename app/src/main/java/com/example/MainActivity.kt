package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.Alarm
import com.example.data.AppPreferences
import com.example.data.Birthday
import com.example.data.ChecklistItem
import com.example.data.ChecklistPriority
import com.example.data.DateHelpers
import com.example.data.MyDaysRepository
import com.example.data.Reminder
import com.example.data.UiState
import com.example.notifications.AlarmScheduler
import com.example.notifications.NotificationChannels
import com.example.notifications.NotificationHelper
import com.example.ui.components.AccountSheet
import com.example.ui.components.AlarmEditorSheet
import com.example.ui.components.AnimatedSideDrawer
import com.example.ui.components.BirthdayEditorSheet
import com.example.ui.components.ChecklistEditorSheet
import com.example.ui.components.IntroSplashOverlay
import com.example.ui.components.ReminderEditorSheet
import com.example.ui.screens.AlarmsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BirthdaysScreen
import com.example.ui.screens.ChecklistScreen
import com.example.ui.screens.DailyScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.MyDaysViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val fabLabel: String
) {
    CHECKLIST(R.string.nav_checklist, Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle, "Task"),
    DAILY(R.string.nav_daily, Icons.Rounded.Repeat, Icons.Outlined.Repeat, "Daily"),
    TODAY(R.string.nav_today, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth, "Reminder"),
    BIRTHDAYS(R.string.nav_birthdays, Icons.Rounded.Cake, Icons.Outlined.Cake, "Birthday"),
    ALARMS(R.string.nav_alarms, Icons.Rounded.Alarm, Icons.Outlined.Alarm, "Alarm")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationChannels.ensureCreated(this)
        setContent {
            val context = LocalContext.current
            val prefs = remember(context) { AppPreferences(context) }
            val systemDark = isSystemInDarkTheme()
            var isDarkMode by remember {
                mutableStateOf(prefs.getDarkModeOverride(systemDark))
            }
            var defaultNotifyMinutes by remember {
                mutableIntStateOf(prefs.getDefaultNotifyMinutes())
            }
            var showIntro by rememberSaveable { mutableStateOf(true) }

            MyApplicationTheme(darkTheme = isDarkMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppContent(
                        isDarkMode = isDarkMode,
                        onToggleDarkMode = { enabled ->
                            isDarkMode = enabled
                            prefs.setDarkMode(enabled)
                        },
                        defaultNotifyMinutes = defaultNotifyMinutes,
                        onChangeDefaultNotifyMinutes = { minutes ->
                            defaultNotifyMinutes = minutes.coerceIn(0, 1440)
                            prefs.setDefaultNotifyMinutes(defaultNotifyMinutes)
                        }
                    )
                    if (showIntro) {
                        IntroSplashOverlay(onFinished = { showIntro = false })
                    }
                }
            }
        }
    }
}

@Composable
fun AppContent(
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    defaultNotifyMinutes: Int,
    onChangeDefaultNotifyMinutes: (Int) -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            MyDaysHome(
                currentUserId = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
                isDarkMode = isDarkMode,
                onToggleDarkMode = onToggleDarkMode,
                defaultNotifyMinutes = defaultNotifyMinutes,
                onChangeDefaultNotifyMinutes = onChangeDefaultNotifyMinutes
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyDaysHome(
    currentUserId: String,
    displayName: String,
    email: String,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    defaultNotifyMinutes: Int,
    onChangeDefaultNotifyMinutes: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MyDaysViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MyDaysViewModel(
                    repository = MyDaysRepository(db),
                    currentUserId = currentUserId,
                    alarmScheduler = AlarmScheduler(app),
                    displayName = displayName,
                    email = email
                )
            }
        }
    )

    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val checklistFilter by viewModel.checklistFilter.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val alarmsState by viewModel.alarmsState.collectAsStateWithLifecycle()
    val checklistState by viewModel.checklistState.collectAsStateWithLifecycle()
    val birthdaysState by viewModel.birthdaysState.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.CHECKLIST) }
    var drawerOpen by remember { mutableStateOf(false) }

    var editingReminder by remember { mutableStateOf<Reminder?>(null) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<Alarm?>(null) }
    var showAlarmSheet by remember { mutableStateOf(false) }
    var editingChecklist by remember { mutableStateOf<ChecklistItem?>(null) }
    var newChecklistDefaultDate by remember { mutableStateOf<String?>(null) }
    var newChecklistDefaultDaily by remember { mutableStateOf(false) }
    var showChecklistSheet by remember { mutableStateOf(false) }
    var editingBirthday by remember { mutableStateOf<Birthday?>(null) }
    var showBirthdaySheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(NotificationHelper.canScheduleExactAlarms(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = NotificationHelper.hasNotificationPermission(context)
                hasExactAlarmPermission = NotificationHelper.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notifications enabled" else "Allow notifications in settings to receive alerts"
            )
        }
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotifPermission = true
        }
    }

    val requestExactAlarms: () -> Unit = {
        NotificationHelper.openExactAlarmSettings(context)
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val todayIso = remember { DateHelpers.todayIso() }
    val badgeCounts = remember(checklistState, remindersState, birthdaysState, alarmsState, todayIso) {
        val allTasks = (checklistState as? UiState.Success)?.data.orEmpty()
        val reminders = (remindersState as? UiState.Success)?.data.orEmpty()
        val birthdays = (birthdaysState as? UiState.Success)?.data.orEmpty()
        val alarms = (alarmsState as? UiState.Success)?.data.orEmpty()
        mapOf(
            AppTab.CHECKLIST to allTasks.count { !it.dailyTask && !it.completed },
            AppTab.DAILY to allTasks.count { it.dailyTask && !it.effectiveCompleted(todayIso) && !it.pausedForDate(todayIso) },
            AppTab.TODAY to reminders.count { !it.completed && it.date == todayIso },
            AppTab.BIRTHDAYS to birthdays.size,
            AppTab.ALARMS to alarms.count { it.active }
        )
    }

    AnimatedSideDrawer(
        isOpen = drawerOpen,
        onOpen = { drawerOpen = true },
        onClose = { drawerOpen = false },
        currentTab = currentTab,
        onSelectTab = { currentTab = it },
        badgeCounts = badgeCounts,
        displayName = displayName,
        email = email,
        isDarkMode = isDarkMode,
        onToggleDarkMode = onToggleDarkMode,
        defaultNotifyMinutes = defaultNotifyMinutes,
        onOpenSettings = { showAccountSheet = true },
        onSignOut = {
            signOut(credentialManager = credentialManager, scope = scope)
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { drawerOpen = true },
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open navigation menu",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_app_icon_fg),
                                contentDescription = "My Days logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                            )
                            Text(
                                text = stringResource(currentTab.labelRes),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onToggleDarkMode(!isDarkMode) },
                            modifier = Modifier.testTag("topbar_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkMode) "Switch to light mode" else "Switch to dark mode",
                                tint = if (isDarkMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "Synced to Firebase cloud",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .size(19.dp)
                        )
                        IconButton(
                            onClick = { showAccountSheet = true },
                            modifier = Modifier.testTag("account_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = (displayName.ifBlank { email }).firstOrNull()?.uppercase() ?: "M",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        when (currentTab) {
                            AppTab.CHECKLIST -> {
                                editingChecklist = null
                                newChecklistDefaultDate = selectedDate
                                newChecklistDefaultDaily = false
                                showChecklistSheet = true
                            }
                            AppTab.DAILY -> {
                                editingChecklist = null
                                newChecklistDefaultDate = null
                                newChecklistDefaultDaily = true
                                showChecklistSheet = true
                            }
                            AppTab.TODAY -> {
                                editingReminder = null
                                showReminderSheet = true
                            }
                            AppTab.BIRTHDAYS -> {
                                editingBirthday = null
                                showBirthdaySheet = true
                            }
                            AppTab.ALARMS -> {
                                editingAlarm = null
                                showAlarmSheet = true
                            }
                        }
                    },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(currentTab.fabLabel) },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("primary_fab")
                )
            }
        ) { innerPadding ->
            Crossfade(
                targetState = currentTab,
                label = "tabCrossfade",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { tab ->
                when (tab) {
                    AppTab.CHECKLIST -> ChecklistScreen(
                        checklistState = checklistState,
                        selectedFilter = checklistFilter,
                        notificationPermissionMissing = !hasNotifPermission,
                        exactAlarmPermissionMissing = !hasExactAlarmPermission,
                        onRequestNotifications = requestNotifications,
                        onRequestExactAlarms = requestExactAlarms,
                        onSelectFilter = viewModel::setChecklistFilter,
                        onQuickAdd = { title, dueDate ->
                            viewModel.saveChecklistItem(
                                existingId = null,
                                title = title,
                                priority = ChecklistPriority.NORMAL,
                                dueDate = dueDate,
                                reminderTime = null,
                                notifyTenMinBefore = true,
                                notifyMinutesBefore = defaultNotifyMinutes,
                                dailyTask = false,
                                alarmEnabled = false
                            )
                        },
                        onAddForDay = { dueDate ->
                            editingChecklist = null
                            newChecklistDefaultDate = dueDate
                            newChecklistDefaultDaily = false
                            showChecklistSheet = true
                        },
                        onToggleItem = viewModel::toggleChecklistCompleted,
                        onEditItem = { item ->
                            editingChecklist = item
                            newChecklistDefaultDate = item.dueDate
                            newChecklistDefaultDaily = item.dailyTask
                            showChecklistSheet = true
                        },
                        onDeleteItem = viewModel::deleteChecklistItem
                    )

                    AppTab.DAILY -> DailyScreen(
                        checklistState = checklistState,
                        defaultNotifyMinutes = defaultNotifyMinutes,
                        notificationPermissionMissing = !hasNotifPermission,
                        exactAlarmPermissionMissing = !hasExactAlarmPermission,
                        onRequestNotifications = requestNotifications,
                        onRequestExactAlarms = requestExactAlarms,
                        onQuickAddDaily = { title, reminderTime ->
                            viewModel.saveChecklistItem(
                                existingId = null,
                                title = title,
                                priority = ChecklistPriority.NORMAL,
                                dueDate = null,
                                reminderTime = reminderTime,
                                notifyTenMinBefore = true,
                                notifyMinutesBefore = defaultNotifyMinutes,
                                dailyTask = true,
                                alarmEnabled = reminderTime != null
                            )
                        },
                        onToggleDoneToday = viewModel::toggleChecklistCompleted,
                        onTogglePauseToday = viewModel::toggleDailyPausedToday,
                        onEditItem = { item ->
                            editingChecklist = item
                            newChecklistDefaultDate = null
                            newChecklistDefaultDaily = true
                            showChecklistSheet = true
                        },
                        onDeleteItem = viewModel::deleteChecklistItem
                    )

                    AppTab.TODAY -> TodayScreen(
                        selectedDate = selectedDate,
                        remindersState = remindersState,
                        notificationPermissionMissing = !hasNotifPermission,
                        onRequestNotifications = requestNotifications,
                        onSelectDate = viewModel::selectDate,
                        onShiftWeek = viewModel::shiftWeek,
                        onToggleReminder = viewModel::toggleReminderCompleted,
                        onEditReminder = { reminder ->
                            editingReminder = reminder
                            showReminderSheet = true
                        },
                        onDeleteReminder = viewModel::deleteReminder
                    )

                    AppTab.BIRTHDAYS -> BirthdaysScreen(
                        birthdaysState = birthdaysState,
                        notificationPermissionMissing = !hasNotifPermission,
                        exactAlarmPermissionMissing = !hasExactAlarmPermission,
                        onRequestNotifications = requestNotifications,
                        onRequestExactAlarms = requestExactAlarms,
                        onEditBirthday = { birthday ->
                            editingBirthday = birthday
                            showBirthdaySheet = true
                        },
                        onDeleteBirthday = viewModel::deleteBirthday
                    )

                    AppTab.ALARMS -> AlarmsScreen(
                        alarmsState = alarmsState,
                        notificationPermissionMissing = !hasNotifPermission,
                        exactAlarmPermissionMissing = !hasExactAlarmPermission,
                        onRequestNotifications = requestNotifications,
                        onRequestExactAlarms = requestExactAlarms,
                        onToggleAlarm = viewModel::toggleAlarmActive,
                        onEditAlarm = { alarm ->
                            editingAlarm = alarm
                            showAlarmSheet = true
                        },
                        onDeleteAlarm = viewModel::deleteAlarm
                    )
                }
            }
        }
    }

    if (showReminderSheet) {
        ReminderEditorSheet(
            initial = editingReminder,
            defaultDate = selectedDate,
            defaultNotifyMinutes = defaultNotifyMinutes,
            onDismiss = { showReminderSheet = false },
            onSave = viewModel::saveReminder
        )
    }

    if (showAlarmSheet) {
        AlarmEditorSheet(
            initial = editingAlarm,
            defaultNotifyMinutes = defaultNotifyMinutes,
            onDismiss = { showAlarmSheet = false },
            onSave = viewModel::saveAlarm
        )
    }

    if (showChecklistSheet) {
        ChecklistEditorSheet(
            initial = editingChecklist,
            defaultDueDate = newChecklistDefaultDate,
            defaultDailyTask = newChecklistDefaultDaily,
            defaultNotifyMinutes = defaultNotifyMinutes,
            onDismiss = { showChecklistSheet = false },
            onSave = viewModel::saveChecklistItem
        )
    }

    if (showBirthdaySheet) {
        BirthdayEditorSheet(
            initial = editingBirthday,
            onDismiss = { showBirthdaySheet = false },
            onSave = viewModel::saveBirthday
        )
    }

    if (showAccountSheet) {
        AccountSheet(
            displayName = displayName,
            email = email,
            isDarkMode = isDarkMode,
            onToggleDarkMode = onToggleDarkMode,
            defaultNotifyMinutes = defaultNotifyMinutes,
            onChangeDefaultNotifyMinutes = onChangeDefaultNotifyMinutes,
            hasNotificationPermission = hasNotifPermission,
            hasExactAlarmPermission = hasExactAlarmPermission,
            onRequestNotifications = requestNotifications,
            onRequestExactAlarms = requestExactAlarms,
            onSendTestNotification = {
                NotificationHelper.sendGentleTest(context)
                scope.launch { snackbarHostState.showSnackbar("Gentle notification sent") }
            },
            onSignOut = {
                signOut(credentialManager = credentialManager, scope = scope)
            },
            onDismiss = { showAccountSheet = false }
        )
    }
}

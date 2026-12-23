package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.performSignOut
import com.example.data.ChildRecord
import com.example.data.ChildRepository
import com.example.data.FirestoreChildDataSource
import com.example.data.LocalChildDataSource
import com.example.data.LocalDatabase
import com.example.data.ThemeMode
import com.example.data.ThemePreferencesRepository
import com.example.ui.RosterViewModel
import com.example.ui.UiState
import com.example.ui.components.QuickActionFlyout
import com.example.ui.screens.ChildFormSheet
import com.example.ui.screens.ExcelScreen
import com.example.ui.screens.RosterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.BanSamTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    ROSTER(R.string.nav_roster, Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_roster"),
    STATS(R.string.nav_stats, Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_stats"),
    EXCEL(R.string.nav_excel, Icons.Rounded.TableChart, Icons.Outlined.TableChart, "nav_excel"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val themePrefs = remember(context) { ThemePreferencesRepository(context.applicationContext) }
            val themeMode by themePrefs.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.Transparent.toArgb())
                } else {
                    SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            val toggleTheme: () -> Unit = {
                val next = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                scope.launch { themePrefs.setThemeMode(next) }
            }

            val setThemeMode: (ThemeMode) -> Unit = { mode ->
                scope.launch { themePrefs.setThemeMode(mode) }
            }

            BanSamTheme(darkTheme = isDark) {
                AppRoot(
                    themeMode = themeMode,
                    isDark = isDark,
                    onToggleTheme = toggleTheme,
                    onSelectThemeMode = setThemeMode,
                )
            }
        }
    }
}

@Composable
private fun AppRoot(
    themeMode: ThemeMode,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Attempt silent Google sign-in if the user previously authorized an account;
    // otherwise stay seamlessly in Local No-Login Mode (Room SQLite).
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
            )
        }
    }

    val user = currentUser
    val sessionKey = user?.uid ?: "local_device_mode"

    key(sessionKey) {
        val viewModel: RosterViewModel = viewModel(
            key = sessionKey,
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val localDao = LocalDatabase.getInstance(app).childDao()
                    if (user != null) {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        RosterViewModel(
                            dataSource = FirestoreChildDataSource(ChildRepository(db), user.uid),
                            localDao = localDao,
                        )
                    } else {
                        RosterViewModel(
                            dataSource = LocalChildDataSource(localDao),
                            localDao = localDao,
                        )
                    }
                }
            },
        )
        MainAppShell(
            viewModel = viewModel,
            userEmail = user?.email,
            userDisplayName = user?.displayName,
            themeMode = themeMode,
            isDark = isDark,
            onToggleTheme = onToggleTheme,
            onSelectThemeMode = onSelectThemeMode,
            onGoogleSignInSuccess = { currentUser = Firebase.auth.currentUser },
            onSignOut = {
                performSignOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = { currentUser = null },
                )
            },
        )
    }
}

@Composable
private fun MainAppShell(
    viewModel: RosterViewModel,
    userEmail: String?,
    userDisplayName: String?,
    themeMode: ThemeMode,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onSignOut: () -> Unit,
) {
    val rosterState by viewModel.rosterState.collectAsStateWithLifecycle()
    val filteredRecords by viewModel.filteredRecords.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val localRecordCount by viewModel.localRecordCount.collectAsStateWithLifecycle()
    val parsedWorkbook by viewModel.parsedWorkbook.collectAsStateWithLifecycle()
    val mappingConfig by viewModel.mappingConfig.collectAsStateWithLifecycle()
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.ROSTER) }
    var quickSearchExpanded by remember { mutableStateOf(false) }
    var showFormSheet by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<ChildRecord?>(null) }
    var deletingRecord by remember { mutableStateOf<ChildRecord?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    LaunchedEffect(currentTab) {
        if (currentTab != AppTab.ROSTER) {
            quickSearchExpanded = false
        }
    }

    // Back handler collapses quick search first, otherwise returns secondary tabs to Roster tab
    if (quickSearchExpanded) {
        BackHandler { quickSearchExpanded = false }
    } else if (currentTab != AppTab.ROSTER) {
        BackHandler { currentTab = AppTab.ROSTER }
    }

    val allRecords = (rosterState as? UiState.Success)?.data.orEmpty()

    if (showFormSheet) {
        ChildFormSheet(
            initialRecord = editingRecord,
            isBusy = isBusy,
            onDismiss = {
                showFormSheet = false
                editingRecord = null
            },
            onSave = { existingId, record ->
                viewModel.saveChild(existingId, record) { success ->
                    if (success) {
                        showFormSheet = false
                        editingRecord = null
                    }
                }
            },
        )
    }

    deletingRecord?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingRecord = null },
            title = { Text("Xóa hồ sơ?") },
            text = { Text("Bạn có chắc muốn xóa hồ sơ \"${target.fullName}\"? Số thứ tự các em còn lại sẽ tự động cập nhật.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteChild(target)
                        deletingRecord = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.delete_child))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingRecord = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == AppTab.ROSTER) {
                    QuickActionFlyout(
                        query = filterState.query,
                        resultCount = filteredRecords.size,
                        hasQuery = filterState.query.isNotBlank(),
                        searchExpanded = quickSearchExpanded,
                        isDark = isDark,
                        onSearchExpandedChange = { quickSearchExpanded = it },
                        onQueryChange = viewModel::updateQuery,
                        onToggleTheme = onToggleTheme,
                        onAddClick = {
                            quickSearchExpanded = false
                            editingRecord = null
                            showFormSheet = true
                        },
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (currentTab) {
                            AppTab.ROSTER -> RosterScreen(
                                rosterState = rosterState,
                                filteredRecords = filteredRecords,
                                filterState = filterState,
                                isDark = isDark,
                                isBusy = isBusy,
                                isCloudMode = viewModel.isCloudMode,
                                onToggleTheme = onToggleTheme,
                                onQueryChange = viewModel::updateQuery,
                                onSelectLevel = viewModel::selectLevel,
                                onSelectVillage = viewModel::selectVillage,
                                onSelectSort = viewModel::selectSort,
                                onClearFilters = viewModel::clearFilters,
                                onAddClick = {
                                    editingRecord = null
                                    showFormSheet = true
                                },
                                onEditClick = { record ->
                                    editingRecord = record
                                    showFormSheet = true
                                },
                                onDeleteClick = { record ->
                                    deletingRecord = record
                                },
                                onLoadSampleClick = viewModel::loadSampleData,
                                onGoToExcelClick = { currentTab = AppTab.EXCEL },
                            )

                            AppTab.STATS -> StatsScreen(
                                records = allRecords,
                                onFilterByLevel = { level ->
                                    viewModel.selectLevel(level)
                                    viewModel.selectVillage(null)
                                    currentTab = AppTab.ROSTER
                                },
                                onFilterByVillage = { village ->
                                    viewModel.selectVillage(village)
                                    viewModel.selectLevel(null)
                                    currentTab = AppTab.ROSTER
                                },
                            )

                            AppTab.EXCEL -> ExcelScreen(
                                allRecords = allRecords,
                                filteredRecords = filteredRecords,
                                parsedWorkbook = parsedWorkbook,
                                mappingConfig = mappingConfig,
                                importPreview = importPreview,
                                isBusy = isBusy,
                                onSetParsedWorkbook = viewModel::setParsedWorkbook,
                                onUpdateMappingConfig = viewModel::updateMappingConfig,
                                onClearImport = viewModel::clearImportSession,
                                onConfirmImport = viewModel::confirmImport,
                                onLoadSampleData = viewModel::loadSampleData,
                                onMessage = viewModel::showMessage,
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                isCloudMode = viewModel.isCloudMode,
                                userEmail = userEmail,
                                userDisplayName = userDisplayName,
                                totalCount = allRecords.size,
                                localRecordCount = localRecordCount,
                                themeMode = themeMode,
                                isBusy = isBusy,
                                onSelectThemeMode = onSelectThemeMode,
                                onClearAllRecords = viewModel::clearAllRecords,
                                onSyncLocalToCloud = viewModel::syncLocalRecordsToCloud,
                                onGoogleSignInSuccess = onGoogleSignInSuccess,
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}

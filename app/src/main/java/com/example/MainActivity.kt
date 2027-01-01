package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.LocalPrefsState
import com.example.data.local.PinPreferences
import com.example.data.local.StreakReminderManager
import com.example.data.model.Memory
import com.example.data.remote.AlbumRepository
import com.example.data.remote.attemptAutoSignIn
import com.example.data.remote.signOutGoogle
import com.example.data.util.NetworkMonitor
import com.example.data.util.todayKey
import com.example.ui.components.AmbientBackground
import com.example.ui.components.LoadingMemories
import com.example.ui.dialogs.ChangePinDialog
import com.example.ui.dialogs.LightboxDialog
import com.example.ui.dialogs.ReminderSettingsDialog
import com.example.ui.dialogs.ShareAlbumDialog
import com.example.ui.dialogs.SlideshowDialog
import com.example.ui.dialogs.SpecialDatesDialog
import com.example.ui.dialogs.ThemePickerDialog
import com.example.ui.dialogs.UploadMemoryDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.theme.BgThemePreset
import com.example.ui.theme.InkMuted
import com.example.ui.theme.Ivory
import com.example.ui.theme.OurMemoriesTheme
import com.example.ui.theme.PaperLine
import com.example.ui.theme.RoseBrand
import com.example.ui.theme.RoseDeep
import com.example.ui.theme.RoseSoft
import com.example.ui.theme.findBgTheme
import com.example.ui.viewmodel.MemoriesViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppTab { GALLERY, QUIZ }

class MainActivity : FragmentActivity() {
    private val openUploadFromNotification = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        consumeUploadIntent(intent)
        setContent {
            OurMemoriesTheme {
                OurMemoriesRoot(
                    pendingOpenUpload = openUploadFromNotification.value,
                    onConsumePendingUpload = { openUploadFromNotification.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeUploadIntent(intent)
    }

    private fun consumeUploadIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(StreakReminderManager.EXTRA_OPEN_UPLOAD, false) == true) {
            openUploadFromNotification.value = true
            intent.removeExtra(StreakReminderManager.EXTRA_OPEN_UPLOAD)
        }
    }
}

@Composable
private fun OurMemoriesRoot(
    pendingOpenUpload: Boolean,
    onConsumePendingUpload: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val pinPrefs = remember(context) { PinPreferences(context) }
    val prefsState by pinPrefs.stateFlow.collectAsStateWithLifecycle(initialValue = LocalPrefsState())
    val bgTheme = remember(prefsState.bgThemeId) { findBgTheme(prefsState.bgThemeId) }

    // Self-heal daily reminder alarm schedule after updates or OS cleanup
    LaunchedEffect(
        prefsState.reminderEnabled,
        prefsState.reminderHour,
        prefsState.reminderMinute,
        prefsState.reminderSecondEnabled,
    ) {
        if (prefsState.reminderEnabled) {
            StreakReminderManager.syncSchedule(context, prefsState)
        }
    }

    val isOnline by NetworkMonitor.observeIsOnline(context).collectAsStateWithLifecycle(initialValue = true)

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isPinUnlocked by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Defer silent Credential Manager check until after first frame finishes syncing
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            withFrameNanos { }
            delay(350L)
            if (Firebase.auth.currentUser == null) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        currentUser = Firebase.auth.currentUser
                    },
                    onUnauthenticated = { },
                    scope = scope,
                )
            }
        }
    }

    val user = currentUser
    when {
        user == null -> {
            AuthScreen(
                bgTheme = bgTheme,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        }
        !isPinUnlocked -> {
            PinLockScreen(
                prefsState = prefsState,
                pinPrefs = pinPrefs,
                bgTheme = bgTheme,
                onUnlocked = { isPinUnlocked = true },
            )
        }
        else -> {
            val uid = user.uid
            key(uid) {
                AuthenticatedApp(
                    currentUserId = uid,
                    userEmail = user.email.orEmpty(),
                    prefsState = prefsState,
                    pinPrefs = pinPrefs,
                    bgTheme = bgTheme,
                    isOnline = isOnline,
                    pendingOpenUpload = pendingOpenUpload,
                    onConsumePendingUpload = onConsumePendingUpload,
                    onLockGallery = { isPinUnlocked = false },
                    onSignOut = {
                        signOutGoogle(credentialManager, scope) {
                            currentUser = null
                        }
                    },
                    onResetPinAndSignOut = {
                        scope.launch {
                            pinPrefs.resetPinAndRecovery()
                            isPinUnlocked = false
                            signOutGoogle(credentialManager, scope) {
                                currentUser = null
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    userEmail: String,
    prefsState: LocalPrefsState,
    pinPrefs: PinPreferences,
    bgTheme: BgThemePreset,
    isOnline: Boolean,
    pendingOpenUpload: Boolean,
    onConsumePendingUpload: () -> Unit,
    onLockGallery: () -> Unit,
    onSignOut: () -> Unit,
    onResetPinAndSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: MemoriesViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MemoriesViewModel(AlbumRepository(db), currentUserId)
            }
        },
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val savedBooksState by viewModel.savedBooksState.collectAsStateWithLifecycle()
    val albumState by viewModel.albumState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val specialDatesState by viewModel.specialDatesState.collectAsStateWithLifecycle()
    val quizScoresState by viewModel.quizScoresState.collectAsStateWithLifecycle()
    val streakState by viewModel.streakState.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val showOnboardingOverride by viewModel.showOnboardingOverride.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(AppTab.GALLERY) }
    var showUploadDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showSpecialDatesDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var activeLightboxMemoryId by remember { mutableStateOf<String?>(null) }
    var showSlideshow by remember { mutableStateOf(false) }
    var slideshowStartMemoryId by remember { mutableStateOf<String?>(null) }

    val savedBooks = (savedBooksState as? UiState.Success)?.data.orEmpty()
    val profile = (profileState as? UiState.Success)?.data
    val album = (albumState as? UiState.Success)?.data
    val memories = (memoriesState as? UiState.Success)?.data.orEmpty()
    val specialDates = (specialDatesState as? UiState.Success)?.data.orEmpty()
    val quizScores = (quizScoresState as? UiState.Success)?.data.orEmpty()
    val streak = (streakState as? UiState.Success)?.data

    // Restore cloud-synced background theme once per authenticated session
    var syncedThemeForUid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentUserId, profile?.bgThemeId) {
        val cloudThemeId = profile?.bgThemeId.orEmpty()
        if (profile != null && syncedThemeForUid != currentUserId) {
            syncedThemeForUid = currentUserId
            if (cloudThemeId.isNotBlank() && cloudThemeId != prefsState.bgThemeId) {
                pinPrefs.saveBgTheme(cloudThemeId)
            }
        }
    }

    // Keep lightweight offline streak context synced for personalized & smart daily reminders
    LaunchedEffect(album?.id, album?.partnerNickname, album?.ownerNickname, streak?.count, streak?.ownerLastDate, streak?.partnerLastDate) {
        val activeAlbum = album ?: return@LaunchedEffect
        val isOwner = activeAlbum.ownerUid == currentUserId
        val myLastUpload = if (isOwner) streak?.ownerLastDate.orEmpty() else streak?.partnerLastDate.orEmpty()
        val otherNickname = if (isOwner) activeAlbum.partnerNickname else activeAlbum.ownerNickname
        val streakCount = streak?.count ?: 0
        if (
            myLastUpload != prefsState.cachedLastUploadDate ||
            streakCount != prefsState.cachedStreakCount ||
            otherNickname != prefsState.cachedPartnerName
        ) {
            pinPrefs.syncStreakContext(
                lastUploadDate = myLastUpload,
                streakCount = streakCount,
                partnerName = otherNickname,
            )
        }
    }

    // Jump straight into Upload dialog when opened from reminder notification's "Unggah Sekarang" action
    LaunchedEffect(pendingOpenUpload, album?.id, showOnboardingOverride) {
        if (pendingOpenUpload && album != null && !showOnboardingOverride) {
            activeTab = AppTab.GALLERY
            showUploadDialog = true
            onConsumePendingUpload()
        }
    }

    val isLoadingInitial = profileState is UiState.Loading ||
        (!profile?.albumId.isNullOrBlank() && albumState is UiState.Loading)

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            isLoadingInitial -> {
                AmbientBackground(preset = bgTheme) {
                    LoadingMemories(message = "Memuat album kenangan...")
                }
            }
            album == null || showOnboardingOverride -> {
                OnboardingScreen(
                    bgTheme = bgTheme,
                    userEmail = userEmail,
                    savedBooks = savedBooks,
                    canGoBackToGallery = album != null,
                    isBusy = isBusy,
                    onBackToGallery = { viewModel.openOnboardingSwitcher(false) },
                    onSelectBook = { albumId -> viewModel.selectAlbum(albumId) },
                    onCreateAlbum = { title, date, ownerNick, partnerNick ->
                        viewModel.createAlbum(title, date, ownerNick, partnerNick)
                    },
                    onJoinAlbum = { code -> viewModel.joinAlbumByCode(code) },
                    onSignOut = onSignOut,
                    onResetPinAndSignOut = onResetPinAndSignOut,
                )
            }
            else -> {
                val isOwner = album.ownerUid == currentUserId
                val currentUserNickname = if (isOwner) album.ownerNickname else album.partnerNickname
                val availableYears = remember(album.anniversaryDate, memories) {
                    viewModel.computeAvailableYears(album, memories)
                }
                val filteredMemories = remember(memories, filterState) {
                    viewModel.filterMemories(memories, filterState)
                }
                val onThisDayMemories = remember(memories) {
                    viewModel.computeOnThisDayMemories(memories)
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 700.dp
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = RoseBrand,
                        selectedTextColor = RoseDeep,
                        indicatorColor = RoseSoft,
                        unselectedIconColor = InkMuted,
                        unselectedTextColor = InkMuted,
                    )
                    val railItemColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = RoseBrand,
                        selectedTextColor = RoseDeep,
                        indicatorColor = RoseSoft,
                        unselectedIconColor = InkMuted,
                        unselectedTextColor = InkMuted,
                    )

                    val tabContent: @Composable (Modifier, Boolean) -> Unit = { contentMod, applyBottomInset ->
                        Box(modifier = contentMod) {
                            when (activeTab) {
                                AppTab.GALLERY -> GalleryScreen(
                                    album = album,
                                    memories = memories,
                                    filteredMemories = filteredMemories,
                                    onThisDayMemories = onThisDayMemories,
                                    specialDates = specialDates,
                                    streakState = streak,
                                    filterState = filterState,
                                    availableYears = availableYears,
                                    bgTheme = bgTheme,
                                    isOnline = isOnline,
                                    onSearchQueryChange = viewModel::setSearchQuery,
                                    onYearChange = viewModel::setYearFilter,
                                    onMonthChange = viewModel::setMonthFilter,
                                    onToggleOnlyFavorites = viewModel::toggleOnlyFavorites,
                                    onResetFilters = viewModel::resetFilters,
                                    onLoadMore = viewModel::loadMoreMemories,
                                    onMemoryClick = { mem: Memory -> activeLightboxMemoryId = mem.id },
                                    onToggleFavorite = { mem: Memory -> viewModel.toggleFavorite(album.id, mem) },
                                    onOpenUpload = { showUploadDialog = true },
                                    onOpenThemePicker = { showThemeDialog = true },
                                    onOpenShareAlbum = { showShareDialog = true },
                                    onOpenChangePin = { showChangePinDialog = true },
                                    onOpenSpecialDates = { showSpecialDatesDialog = true },
                                    onOpenReminderSettings = { showReminderDialog = true },
                                    onLockGallery = onLockGallery,
                                    onOpenAlbumSwitcher = { viewModel.openOnboardingSwitcher(true) },
                                    onStartSlideshow = {
                                        slideshowStartMemoryId = null
                                        showSlideshow = true
                                    },
                                    animationsEnabled = activeTab == AppTab.GALLERY &&
                                        activeLightboxMemoryId == null &&
                                        !showSlideshow,
                                    reminderEnabled = prefsState.reminderEnabled,
                                    reminderTimeText = prefsState.formattedReminderTime,
                                    applyBottomInset = applyBottomInset,
                                )

                                AppTab.QUIZ -> QuizScreen(
                                    album = album,
                                    memories = memories,
                                    quizScores = quizScores,
                                    currentUserId = currentUserId,
                                    currentUserNickname = currentUserNickname,
                                    bgTheme = bgTheme,
                                    applyBottomInset = applyBottomInset,
                                    onSaveResult = { roundScore, roundBestStreak, onComplete ->
                                        viewModel.saveQuizResult(
                                            albumId = album.id,
                                            displayName = currentUserNickname,
                                            roundScore = roundScore,
                                            roundBestStreak = roundBestStreak,
                                            onComplete = onComplete,
                                        )
                                    },
                                    onGoToGallery = { activeTab = AppTab.GALLERY },
                                )
                            }
                        }
                    }

                    if (useRail) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail(
                                containerColor = Ivory.copy(alpha = 0.96f),
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .navigationBarsPadding(),
                            ) {
                                NavigationRailItem(
                                    selected = activeTab == AppTab.GALLERY,
                                    onClick = { activeTab = AppTab.GALLERY },
                                    icon = {
                                        Icon(
                                            imageVector = if (activeTab == AppTab.GALLERY) Icons.Rounded.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                                            contentDescription = "Galeri",
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Galeri",
                                            fontWeight = if (activeTab == AppTab.GALLERY) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = railItemColors,
                                    modifier = Modifier.testTag("tab_gallery"),
                                )
                                NavigationRailItem(
                                    selected = activeTab == AppTab.QUIZ,
                                    onClick = { activeTab = AppTab.QUIZ },
                                    icon = {
                                        Icon(
                                            imageVector = if (activeTab == AppTab.QUIZ) Icons.Rounded.Quiz else Icons.Outlined.Quiz,
                                            contentDescription = "Kuis Tebak Kenangan",
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Kuis",
                                            fontWeight = if (activeTab == AppTab.QUIZ) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = railItemColors,
                                    modifier = Modifier.testTag("tab_quiz"),
                                )
                            }
                            VerticalDivider(color = PaperLine)
                            tabContent(Modifier.weight(1f).fillMaxSize(), true)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            tabContent(Modifier.weight(1f).fillMaxSize(), false)
                            HorizontalDivider(color = PaperLine)
                            NavigationBar(
                                containerColor = Ivory.copy(alpha = 0.97f),
                                tonalElevation = 0.dp,
                            ) {
                                NavigationBarItem(
                                    selected = activeTab == AppTab.GALLERY,
                                    onClick = { activeTab = AppTab.GALLERY },
                                    icon = {
                                        Icon(
                                            imageVector = if (activeTab == AppTab.GALLERY) Icons.Rounded.PhotoLibrary else Icons.Outlined.PhotoLibrary,
                                            contentDescription = "Galeri",
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Galeri",
                                            fontWeight = if (activeTab == AppTab.GALLERY) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = navItemColors,
                                    modifier = Modifier.testTag("tab_gallery"),
                                )
                                NavigationBarItem(
                                    selected = activeTab == AppTab.QUIZ,
                                    onClick = { activeTab = AppTab.QUIZ },
                                    icon = {
                                        Icon(
                                            imageVector = if (activeTab == AppTab.QUIZ) Icons.Rounded.Quiz else Icons.Outlined.Quiz,
                                            contentDescription = "Kuis Tebak Kenangan",
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Kuis",
                                            fontWeight = if (activeTab == AppTab.QUIZ) FontWeight.Bold else FontWeight.Medium,
                                        )
                                    },
                                    colors = navItemColors,
                                    modifier = Modifier.testTag("tab_quiz"),
                                )
                            }
                        }
                    }
                }

                if (showUploadDialog) {
                    UploadMemoryDialog(
                        album = album,
                        availableYears = availableYears,
                        isOwner = isOwner,
                        onDismiss = { showUploadDialog = false },
                        onSaveOne = { title, caption, day, month, year, uploader, payload, onProgress ->
                            viewModel.uploadMemoryDirect(
                                context, album, title, caption, day, month, year, uploader, payload, onProgress
                            )
                        },
                        onBatchComplete = { okCount, failCount ->
                            showUploadDialog = false
                            if (okCount > 0) {
                                scope.launch {
                                    pinPrefs.syncStreakContext(
                                        lastUploadDate = todayKey(),
                                        streakCount = streak?.count ?: prefsState.cachedStreakCount,
                                        partnerName = if (isOwner) album.partnerNickname else album.ownerNickname,
                                    )
                                }
                            }
                            val msg = when {
                                failCount == 0 -> "$okCount kenangan berhasil disimpan!"
                                okCount > 0 -> "$okCount tersimpan, $failCount gagal."
                                else -> "Gagal mengunggah foto."
                            }
                            viewModel.showToast(msg)
                        },
                    )
                }

                val lightboxId = activeLightboxMemoryId
                if (lightboxId != null) {
                    val lightboxList = remember(filteredMemories, memories, lightboxId) {
                        if (filteredMemories.any { it.id == lightboxId }) filteredMemories else memories
                    }
                    LightboxDialog(
                        album = album,
                        memories = lightboxList,
                        initialMemoryId = lightboxId,
                        currentUserId = currentUserId,
                        currentUserNickname = currentUserNickname,
                        availableYears = availableYears,
                        onDismiss = { activeLightboxMemoryId = null },
                        onLoadOriginalPhoto = { memId -> viewModel.getOriginalPhoto(context, album.id, memId) },
                        onObserveComments = { memId -> viewModel.observeComments(album.id, memId) },
                        onToggleFavorite = { mem -> viewModel.toggleFavorite(album.id, mem) },
                        onToggleReaction = { mem, emoji -> viewModel.toggleReaction(album.id, mem, emoji) },
                        onAddComment = { memId, authorName, text, onDone ->
                            viewModel.addComment(album.id, memId, authorName, text, onDone)
                        },
                        onDeleteComment = { memId, commentId ->
                            viewModel.deleteComment(album.id, memId, commentId)
                        },
                        onUpdateMemory = { memId, title, caption, day, month, year, uploader, onDone ->
                            viewModel.updateMemory(album.id, memId, title, caption, day, month, year, uploader, onDone)
                        },
                        onDeleteMemory = { memId, onDone ->
                            viewModel.deleteMemory(context, album.id, memId, onDone)
                        },
                        onStartSlideshow = { startMemId ->
                            activeLightboxMemoryId = null
                            slideshowStartMemoryId = startMemId
                            showSlideshow = true
                        },
                        onFeedback = { msg -> viewModel.showToast(msg) },
                    )
                }

                if (showSlideshow) {
                    val slideshowList = remember(filteredMemories, memories, slideshowStartMemoryId) {
                        val startId = slideshowStartMemoryId
                        when {
                            startId != null && filteredMemories.any { it.id == startId } -> filteredMemories
                            filteredMemories.isNotEmpty() -> filteredMemories
                            else -> memories
                        }
                    }
                    SlideshowDialog(
                        memories = slideshowList,
                        initialMemoryId = slideshowStartMemoryId,
                        onDismiss = { showSlideshow = false },
                        onLoadOriginalPhoto = { memId -> viewModel.getOriginalPhoto(context, album.id, memId) },
                    )
                }

                if (showShareDialog) {
                    ShareAlbumDialog(
                        album = album,
                        savedBooks = savedBooks,
                        isOwner = isOwner,
                        userEmail = userEmail,
                        isBusy = isBusy,
                        onDismiss = { showShareDialog = false },
                        onRegenerateCode = { viewModel.regenerateInviteCode(album) },
                        onSelectBook = { viewModel.selectAlbum(it) },
                        onOpenCreateOrJoin = { viewModel.openOnboardingSwitcher(true) },
                        onSaveSettings = { title, date, ownerNick, partnerNick ->
                            viewModel.updateAlbumSettings(album, title, date, ownerNick, partnerNick) { ok ->
                                if (ok) showShareDialog = false
                            }
                        },
                        onCopyFeedback = { viewModel.showToast(it) },
                        onSignOut = {
                            showShareDialog = false
                            onSignOut()
                        },
                        onResetPinAndSignOut = {
                            showShareDialog = false
                            onResetPinAndSignOut()
                        },
                    )
                }

                if (showThemeDialog) {
                    ThemePickerDialog(
                        selectedThemeId = prefsState.bgThemeId,
                        onSelect = { themeId ->
                            scope.launch { pinPrefs.saveBgTheme(themeId) }
                            viewModel.saveUserBgTheme(themeId)
                        },
                        onDismiss = { showThemeDialog = false },
                    )
                }

                if (showChangePinDialog) {
                    ChangePinDialog(
                        prefsState = prefsState,
                        pinPrefs = pinPrefs,
                        onDismiss = { showChangePinDialog = false },
                        onSuccess = { msg -> viewModel.showToast(msg) },
                    )
                }

                if (showSpecialDatesDialog) {
                    SpecialDatesDialog(
                        specialDates = specialDates,
                        onDismiss = { showSpecialDatesDialog = false },
                        onAddDate = { title, day, month, year, emoji, repeatYearly, onDone ->
                            viewModel.addSpecialDate(album.id, title, day, month, year, emoji, repeatYearly, onDone)
                        },
                        onDeleteDate = { dateId ->
                            viewModel.deleteSpecialDate(album.id, dateId)
                        },
                    )
                }

                if (showReminderDialog) {
                    ReminderSettingsDialog(
                        prefsState = prefsState,
                        pinPrefs = pinPrefs,
                        onDismiss = { showReminderDialog = false },
                        onFeedback = { msg -> viewModel.showToast(msg) },
                    )
                }
            }
        }

        val showBottomTabs = !isLoadingInitial && album != null && !showOnboardingOverride
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(bottom = if (showBottomTabs) 86.dp else 16.dp),
        )
    }
}

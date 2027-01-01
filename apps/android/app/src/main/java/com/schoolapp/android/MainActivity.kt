package com.schoolapp.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.schoolapp.android.notifications.NotificationTopicManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.screens.AdminStudentExplorerScreen
import com.schoolapp.android.ui.screens.AppSplashScreen
import com.schoolapp.android.ui.screens.DoubtsScreen
import com.schoolapp.android.ui.screens.FormsScreen
import com.schoolapp.android.ui.screens.HomeScreen
import com.schoolapp.android.ui.screens.MyClassScreen
import com.schoolapp.android.ui.screens.StudentFirstTimeLoginScreen
import com.schoolapp.android.ui.screens.TeacherMarksAutomationScreen
import com.schoolapp.android.ui.theme.GenesisColors
import com.schoolapp.android.ui.theme.LocalSchoolBrand
import com.schoolapp.android.ui.theme.SchoolAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(
                android.graphics.Color.parseColor("#1E40AF")
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
        setContent {
            val activeSchool by DiscussionRepository.activeSchool.collectAsState()

            LaunchedEffect(activeSchool.primaryColorHex) {
                val parsedColor = runCatching {
                    android.graphics.Color.parseColor(activeSchool.primaryColorHex)
                }.getOrDefault(android.graphics.Color.parseColor("#1E40AF"))
                enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(parsedColor))
            }

            SchoolAppTheme(
                primaryColorHex = activeSchool.primaryColorHex,
                accentColorHex = activeSchool.accentColorHex,
                headerStartHex = activeSchool.uiConfig.headerStartColor.ifBlank { null },
                headerEndHex = activeSchool.uiConfig.headerEndColor.ifBlank { null }
            ) {
                val context = LocalContext.current
                val coroutineScope = rememberCoroutineScope()
                val isLoggedIn by DiscussionRepository.isStudentLoggedIn.collectAsState()
                var isAppLoading by remember { mutableStateOf(true) }

                LaunchedEffect(Unit) {
                    DiscussionRepository.initSession(context, coroutineScope)
                }

                // Strictly isolate FCM notice topic subscriptions to the logged-in user's active school
                LaunchedEffect(isLoggedIn, activeSchool.id) {
                    if (isLoggedIn && activeSchool.id.isNotBlank()) {
                        NotificationTopicManager.syncSchoolNoticeTopic(context, activeSchool.id)
                        DiscussionRepository.fetchNoticesFromBackend(coroutineScope)
                    } else {
                        NotificationTopicManager.unsubscribeAll(context)
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (isAppLoading) {
                        AppSplashScreen(
                            onLoadingComplete = { isAppLoading = false }
                        )
                    } else if (!isLoggedIn) {
                        StudentFirstTimeLoginScreen(
                            onLoginConfirmed = { fullName, className, section, parentPhone, parentEmail, address ->
                                DiscussionRepository.completeInitialStudentOnboarding(
                                    context = context,
                                    fullName = fullName,
                                    className = className,
                                    section = section,
                                    parentPhone = parentPhone,
                                    parentEmail = parentEmail,
                                    address = address,
                                    scope = coroutineScope
                                )
                            }
                        )
                    } else {
                        MainScreen(
                            onOpenChatGPT = { prompt, imageUri -> openChatGPT(prompt, imageUri) }
                        )
                    }

                    // Global Play Store install prompt when ChatGPT / Gemini / Claude is not installed
                    com.schoolapp.android.ui.screens.AiAppInstallPromptDialog()

                    // Global Draggable Floating Focus Timer Bubble (bottom-right, visible whenever moved out of full-screen Focus Mode)
                    com.schoolapp.android.ui.screens.FloatingFocusTimerOverlay()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.schoolapp.android.ui.screens.FocusTimerManager.onAppForegrounded(this)
        if (DiscussionRepository.isStudentLoggedIn.value) {
            DiscussionRepository.flushOfflineWriteQueue()
            DiscussionRepository.fetchNoticesFromBackend()
        }
        // Auto-launch pending AI photo + prompt immediately once user returns after installing from Play Store
        val pending = com.schoolapp.android.ui.screens.pendingAutoLaunchAfterInstall
        if (pending != null && com.schoolapp.android.ui.screens.isAiProviderInstalled(this, pending.provider)) {
            com.schoolapp.android.ui.screens.pendingAutoLaunchAfterInstall = null
            com.schoolapp.android.ui.screens.openChatGptWithImages(
                context = this,
                prompt = pending.prompt,
                imageUris = pending.imageUris,
                provider = pending.provider
            )
        }
    }

    override fun onPause() {
        super.onPause()
        com.schoolapp.android.ui.screens.FocusTimerManager.onAppBackgrounded(this)
    }

    override fun onStop() {
        super.onStop()
        com.schoolapp.android.ui.screens.FocusTimerManager.onAppBackgrounded(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (DiscussionRepository.isStudentLoggedIn.value) {
            DiscussionRepository.flushOfflineWriteQueue()
            DiscussionRepository.fetchNoticesFromBackend(forceRefresh = true)
        }
    }

    private fun openChatGPT(prompt: String? = null, imageUri: Uri? = null) {
        com.schoolapp.android.ui.screens.openChatGptWithImages(
            context = this,
            prompt = prompt,
            imageUris = listOfNotNull(imageUri)
        )
    }
}

@Composable
fun MainScreen(onOpenChatGPT: (String?, Uri?) -> Unit) {
    var selectedItem by remember { mutableIntStateOf(0) }
    var tabResetSignal by remember { mutableIntStateOf(0) }
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val isTeacherRole = currentRole == AppRole.TEACHER
    val isAdminRole = currentRole == AppRole.ADMIN

    val brand = LocalSchoolBrand.current
    val items = when {
        isAdminRole -> listOf("Home", "Students", "Forms")
        isTeacherRole -> listOf("Home", "My Class", "Marks", "Staff & HR")
        else -> listOf("Home", "My Class", "Doubts", "Forms")
    }
    val icons = when {
        isAdminRole -> listOf(Icons.Rounded.Home, Icons.Rounded.Groups, Icons.Rounded.GridView)
        isTeacherRole -> listOf(Icons.Rounded.Home, Icons.Rounded.School, Icons.Rounded.AutoAwesome, Icons.Rounded.Badge)
        else -> listOf(Icons.Rounded.Home, Icons.Rounded.School, Icons.Rounded.AutoAwesome, Icons.Rounded.GridView)
    }

    LaunchedEffect(currentRole) {
        if (selectedItem >= items.size) {
            selectedItem = 0
        }
    }

    // Pressing Back on My Class, Doubts, or Forms brings the user to Home instead of exiting the app
    BackHandler(enabled = selectedItem != 0) {
        selectedItem = 0
        tabResetSignal++
    }

    val isFocusFullScreen = com.schoolapp.android.ui.screens.FocusTimerManager.isActive &&
        com.schoolapp.android.ui.screens.FocusTimerManager.isFullScreenMode

    Scaffold(
        containerColor = if (isFocusFullScreen) Color.Transparent else brand.headerStart,
        bottomBar = {
            if (!isFocusFullScreen) {
                Column {
                    HorizontalDivider(color = GenesisColors.Border, thickness = 1.dp)
                    NavigationBar(
                        containerColor = GenesisColors.Surface,
                        tonalElevation = 0.dp
                    ) {
                        items.forEachIndexed { index, item ->
                            NavigationBarItem(
                                icon = { Icon(icons[index], contentDescription = item) },
                                label = {
                                    Text(
                                        text = item,
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedItem == index) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                selected = selectedItem == index,
                                onClick = {
                                    selectedItem = index
                                    tabResetSignal++
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = brand.primary,
                                    selectedTextColor = brand.primary,
                                    indicatorColor = brand.softTint,
                                    unselectedIconColor = GenesisColors.TextSecondary,
                                    unselectedTextColor = GenesisColors.TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isFocusFullScreen) Modifier else Modifier.padding(innerPadding))
                .background(if (isFocusFullScreen) Color.Black else GenesisColors.Background),
            contentAlignment = Alignment.Center
        ) {
            when (selectedItem) {
                0 -> HomeScreen(
                    onNavigateToTab = {
                        selectedItem = it.coerceIn(0, items.lastIndex)
                        tabResetSignal++
                    },
                    onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) },
                    resetSignal = tabResetSignal
                )
                1 -> if (isAdminRole) {
                    AdminStudentExplorerScreen(
                        onBack = {
                            selectedItem = 0
                            tabResetSignal++
                        },
                        showBackButton = false
                    )
                } else {
                    MyClassScreen(
                        onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) },
                        onNavigateHome = {
                            selectedItem = 0
                            tabResetSignal++
                        },
                        resetSignal = tabResetSignal
                    )
                }
                2 -> when {
                    isAdminRole -> FormsScreen(
                        onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) },
                        onNavigateHome = {
                            selectedItem = 0
                            tabResetSignal++
                        },
                        resetSignal = tabResetSignal
                    )
                    isTeacherRole -> TeacherMarksAutomationScreen(
                        onBack = {
                            selectedItem = 0
                            tabResetSignal++
                        },
                        showBackButton = false,
                        onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) }
                    )
                    else -> DoubtsScreen(
                        onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) },
                        onNavigateHome = {
                            selectedItem = 0
                            tabResetSignal++
                        }
                    )
                }
                3 -> FormsScreen(
                    onOpenChatGPT = { prompt, imageUri -> onOpenChatGPT(prompt, imageUri) },
                    onNavigateHome = {
                        selectedItem = 0
                        tabResetSignal++
                    },
                    resetSignal = tabResetSignal
                )
            }

            // Transparent floating bottom bar ONLY during Full-Screen Focus Mode
            if (isFocusFullScreen) {
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    items.forEachIndexed { index, item ->
                        NavigationBarItem(
                            icon = { Icon(icons[index], contentDescription = item) },
                            label = {
                                Text(
                                    text = item,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selectedItem == index) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            selected = selectedItem == index,
                            onClick = {
                                selectedItem = index
                                tabResetSignal++
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = Color.White.copy(alpha = 0.18f),
                                unselectedIconColor = Color.White.copy(alpha = 0.72f),
                                unselectedTextColor = Color.White.copy(alpha = 0.72f)
                            )
                        )
                    }
                }
            }
        }
    }
}

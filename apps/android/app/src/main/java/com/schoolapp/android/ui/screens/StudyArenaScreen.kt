package com.schoolapp.android.ui.screens

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.schoolapp.android.R
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.theme.GenesisColors
import kotlinx.coroutines.delay

// ============================================================================
// STUDY ARENA — GAMIFIED FOCUS TIMER & SAME-CLASS COMPETITIVE LEADERBOARDS
//  • 30 Min Slot = +5 Points | 1 Hour Slot = +10 Points
//  • Strict Foreground App Lock: timer ONLY runs while app is open; leaving
//    the app forfeits the session so students genuinely study.
//  • Optional Do Not Disturb (No Notifications) + Keep-Screen-On during study.
//  • Exam Rank Bonus: Top 10 in class earn 100, 90, 80, ..., 10 bonus points.
//  • Strictly Same-Class Leaderboards: Section-only OR All Sections of same Class
//    (zero inter-class comparisons).
// ============================================================================

// ============================================================================
// GLOBAL FOCUS TIMER MANAGER & DRAGGABLE FLOATING BUBBLE OVERLAY
//  • Persists active session across all screens inside Campusly
//  • Moving out of full-screen mode shows a draggable round bubble (bottom-right)
//  • Tapping the bubble shows 2 options: Pause/Resume Timer & End Session
//  • Leaving the app automatically pauses; returning to the app auto-resumes
// ============================================================================

object FocusTimerManager {
    var isActive by mutableStateOf(false)
    var isFullScreenMode by mutableStateOf(false)
    var isManuallyPaused by mutableStateOf(false)
    var isAppForeground by mutableStateOf(true)
    var slotMinutes by mutableIntStateOf(30)
    var remainingSeconds by mutableIntStateOf(30 * 60)
    var totalSeconds by mutableIntStateOf(30 * 60)
    var completedRewardPopup by mutableStateOf<Pair<Int, Int>?>(null)

    private var loaded = false

    private fun prefs(context: Context) =
        context.getSharedPreferences("study_arena_active_timer", Context.MODE_PRIVATE)

    fun loadIfNeeded(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        val savedActive = p.getBoolean("is_running", false)
        val savedSlot = p.getInt("slot_minutes", 30).coerceIn(30, 60)
        val savedRem = p.getInt("remaining_seconds", savedSlot * 60)
        val savedTot = p.getInt("total_seconds", savedSlot * 60).coerceAtLeast(60)
        val savedManualPause = p.getBoolean("is_manually_paused", false)
        slotMinutes = savedSlot
        if (savedActive && savedRem > 0) {
            isActive = true
            isFullScreenMode = false // show floating bubble until user enters Study Arena
            isManuallyPaused = savedManualPause
            remainingSeconds = savedRem
            totalSeconds = savedTot
        } else {
            isActive = false
            isFullScreenMode = false
            isManuallyPaused = false
            remainingSeconds = savedSlot * 60
            totalSeconds = savedSlot * 60
        }
    }

    fun persist(context: Context) {
        prefs(context).edit()
            .putBoolean("is_running", isActive)
            .putBoolean("is_manually_paused", isManuallyPaused)
            .putInt("remaining_seconds", remainingSeconds.coerceAtLeast(0))
            .putInt("total_seconds", totalSeconds.coerceAtLeast(60))
            .putInt("slot_minutes", slotMinutes)
            .apply()
    }

    fun startSession(context: Context, minutes: Int) {
        slotMinutes = minutes.coerceIn(30, 60)
        totalSeconds = slotMinutes * 60
        remainingSeconds = slotMinutes * 60
        isManuallyPaused = false
        isActive = true
        isFullScreenMode = true
        persist(context)
    }

    fun toggleManualPause(context: Context) {
        if (!isActive) return
        isManuallyPaused = !isManuallyPaused
        persist(context)
    }

    fun endSession(context: Context) {
        isActive = false
        isFullScreenMode = false
        isManuallyPaused = false
        remainingSeconds = slotMinutes * 60
        totalSeconds = slotMinutes * 60
        prefs(context).edit()
            .putBoolean("is_running", false)
            .putBoolean("is_manually_paused", false)
            .remove("remaining_seconds")
            .remove("total_seconds")
            .apply()
    }

    fun onAppBackgrounded(context: Context) {
        isAppForeground = false
        if (isActive && remainingSeconds > 0) {
            persist(context)
        }
    }

    fun onAppForegrounded(context: Context) {
        loadIfNeeded(context)
        isAppForeground = true
    }

    fun tickOneSecond(context: Context) {
        if (!isActive || !isAppForeground || isManuallyPaused) return
        if (remainingSeconds > 0) {
            remainingSeconds -= 1
            if (remainingSeconds % 5 == 0) persist(context)
        }
        if (remainingSeconds <= 0) {
            val mins = slotMinutes
            val earnedPts = if (mins >= 60) 10 else 5
            endSession(context)
            DiscussionRepository.recordCompletedStudySlot(context, mins, earnedPts)
            completedRewardPopup = mins to earnedPts
        }
    }
}

@Composable
fun FloatingFocusTimerOverlay() {
    val context = LocalContext.current

    // Global countdown ticker: runs anywhere inside Campusly, pauses on app exit, resumes on app return
    LaunchedEffect(
        FocusTimerManager.isActive,
        FocusTimerManager.isAppForeground,
        FocusTimerManager.isManuallyPaused
    ) {
        while (FocusTimerManager.isActive && FocusTimerManager.isAppForeground && !FocusTimerManager.isManuallyPaused) {
            delay(1000L)
            FocusTimerManager.tickOneSecond(context)
        }
    }

    // Global completion celebration dialog (even if timer finished while browsing another screen)
    FocusTimerManager.completedRewardPopup?.let { (mins, pts) ->
        AlertDialog(
            onDismissRequest = { FocusTimerManager.completedRewardPopup = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp),
            icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(44.dp)) },
            title = { Text("Focus Slot Complete! 🎉", fontWeight = FontWeight.ExtraBold, color = GenesisColors.TextPrimary) },
            text = {
                Text(
                    text = "Awesome discipline! You stayed focused for $mins minutes and earned +$pts Study Points on your class leaderboard!",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = { FocusTimerManager.completedRewardPopup = null },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("Awesome!", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Show draggable round floating timer ONLY when active AND moved out of full-screen mode
    if (!FocusTimerManager.isActive || FocusTimerManager.isFullScreenMode) return

    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val bubbleSizeDp = 72.dp
    val bubblePx = with(density) { bubbleSizeDp.toPx() }
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
    val marginEndPx = with(density) { 16.dp.toPx() }
    val marginBottomPx = with(density) { 90.dp.toPx() }

    // Default position: bottom-right side of screen (draggable anywhere within screen bounds)
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var showTimerMenu by remember { mutableStateOf(false) }

    val progress by animateFloatAsState(
        targetValue = if (FocusTimerManager.totalSeconds > 0) {
            1f - (FocusTimerManager.remainingSeconds.toFloat() / FocusTimerManager.totalSeconds.toFloat())
        } else 0f,
        label = "floating_focus_progress"
    )
    val minsLeft = FocusTimerManager.remainingSeconds / 60
    val secsLeft = FocusTimerManager.remainingSeconds % 60
    val clockText = String.format("%02d:%02d", minsLeft, secsLeft)
    val isPaused = FocusTimerManager.isManuallyPaused

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 90.dp)
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .size(bubbleSizeDp)
                .shadow(10.dp, CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        if (isPaused) listOf(Color(0xFF334155), Color(0xFF1E293B))
                        else listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))
                    ),
                    shape = CircleShape
                )
                .pointerInput(screenWidthPx, screenHeightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val minX = -(screenWidthPx - bubblePx - marginEndPx - 12f).coerceAtLeast(0f)
                        val maxX = (marginEndPx - 8f).coerceAtLeast(0f)
                        val minY = -(screenHeightPx - bubblePx - marginBottomPx - 48f).coerceAtLeast(0f)
                        val maxY = (marginBottomPx - 16f).coerceAtLeast(0f)
                        offsetX = (offsetX + dragAmount.x).coerceIn(minX, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                    }
                }
                .clickable { showTimerMenu = true },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                val stroke = 4.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.2f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = if (isPaused) Color(0xFF94A3B8) else Color(0xFFF59E0B),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = clockText,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isPaused) "PAUSED" else "FOCUS",
                    color = if (isPaused) Color(0xFFFCA5A5) else Color(0xFFFDE68A),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showTimerMenu) {
        AlertDialog(
            onDismissRequest = { showTimerMenu = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayCircle else Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = Color(0xFF1E3A8A),
                    modifier = Modifier.size(38.dp)
                )
            },
            title = {
                Text(
                    text = "Focus Timer • $clockText",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isPaused) "Timer is paused. Resume when you're ready to keep studying."
                        else "Staying inside Campusly keeps your timer running! Leaving the app pauses it automatically.",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            FocusTimerManager.toggleManualPause(context)
                            showTimerMenu = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaused) Color(0xFF16A34A) else Color(0xFF1E40AF)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isPaused) "Resume Timer" else "Pause Timer",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            FocusTimerManager.endSession(context)
                            showTimerMenu = false
                            Toast.makeText(context, "Focus session ended", Toast.LENGTH_SHORT).show()
                        },
                        border = BorderStroke(1.dp, GenesisColors.Emergency),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.StopCircle,
                            contentDescription = null,
                            tint = GenesisColors.Emergency,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "End Session",
                            color = GenesisColors.Emergency,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showTimerMenu = false }) {
                    Text("Close", color = GenesisColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
fun StudyArenaScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val student by DiscussionRepository.activeStudent.collectAsState()
    val myStudyPoints by DiscussionRepository.myStudyPoints.collectAsState()
    val myStudyMinutes by DiscussionRepository.myStudyMinutes.collectAsState()
    val myStudySessions by DiscussionRepository.myStudySessions.collectAsState()
    val myStreak by DiscussionRepository.myStudyStreakDays.collectAsState()
    val roster by DiscussionRepository.sectionStudentRoster.collectAsState()
    val markSheets by DiscussionRepository.studentExamSheets.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(student.id, availableClasses.size) {
        FocusTimerManager.loadIfNeeded(context)
        DiscussionRepository.loadMyStudyStats(context)
        val myClassName = student.className.ifBlank {
            student.classTitle.substringBefore("–").substringBefore("-").trim()
        }
        val sameGradeSections = availableClasses.filter { cls ->
            val cName = cls.className.ifBlank { cls.name.substringBefore("–").substringBefore("-").trim() }
            cName.equals(myClassName, ignoreCase = true)
        }
        sameGradeSections.forEach { cls ->
            DiscussionRepository.fetchClassRosterFromBackend(cls.id, coroutineScope)
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Focus Timer, 1 = Section Board, 2 = Class Board
    var selectedSlotMinutes by remember { mutableIntStateOf(FocusTimerManager.slotMinutes) }

    // Driven by global FocusTimerManager so leaving full-screen shows the draggable floating bubble
    val isSessionRunning = FocusTimerManager.isActive && FocusTimerManager.isFullScreenMode
    val remainingSeconds = FocusTimerManager.remainingSeconds
    val totalSessionSeconds = FocusTimerManager.totalSeconds
    var showAbandonDialog by remember { mutableStateOf(false) }

    val notificationManager = remember(context) {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    }
    var hasDndPermission by remember {
        mutableStateOf(notificationManager?.isNotificationPolicyAccessGranted == true)
    }
    var previousDndFilter by remember { mutableIntStateOf(NotificationManager.INTERRUPTION_FILTER_ALL) }

    fun setFocusDnd(enable: Boolean) {
        val nm = notificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) return
        runCatching {
            if (enable) {
                previousDndFilter = nm.currentInterruptionFilter
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else {
                nm.setInterruptionFilter(previousDndFilter)
            }
        }
    }

    // Full-screen horizontal (landscape) + immersive bars + keep screen awake + DND while in full-screen study mode
    DisposableEffect(isSessionRunning) {
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (isSessionRunning) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
            setFocusDnd(true)
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            setFocusDnd(false)
        }
        onDispose {
            if (!FocusTimerManager.isFullScreenMode) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
                setFocusDnd(false)
            }
        }
    }

    // ONLY when leaving StudyArenaScreen completely (e.g. tapping Home/My Class/Doubts/Forms),
    // switch out of full-screen mode so the draggable floating timer bubble appears!
    DisposableEffect(Unit) {
        onDispose {
            FocusTimerManager.isFullScreenMode = false
            val window = activity?.window
            val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            setFocusDnd(false)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasDndPermission = notificationManager?.isNotificationPolicyAccessGranted == true
                    if (isSessionRunning) setFocusDnd(true)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    setFocusDnd(false)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Pressing Back during full-screen Focus Mode minimizes into the draggable floating bubble (keeps timer running!)
    BackHandler {
        if (isSessionRunning) {
            FocusTimerManager.isFullScreenMode = false
            onBack()
        } else {
            onBack()
        }
    }

    // Build strict same-class leaderboards
    val sectionLeaderboard = remember(student, myStudyPoints, roster, markSheets) {
        DiscussionRepository.buildSameClassStudyLeaderboard(student, sectionOnly = true)
    }
    val classLeaderboard = remember(student, myStudyPoints, roster, markSheets) {
        DiscussionRepository.buildSameClassStudyLeaderboard(student, sectionOnly = false)
    }
    val mySectionEntry = sectionLeaderboard.find { it.isCurrentUser }

    // Abandon Confirmation Dialog
    if (showAbandonDialog) {
        AlertDialog(
            onDismissRequest = { showAbandonDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Leave Focus Session?", fontWeight = FontWeight.Bold, color = GenesisColors.Emergency) },
            text = {
                Text(
                    text = "If you stop early, you will forfeit your +${if (selectedSlotMinutes >= 60) 10 else 5} study points for this slot. Keep going!",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        FocusTimerManager.endSession(context)
                        showAbandonDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Emergency)
                ) {
                    Text("End Session", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAbandonDialog = false }) {
                    Text("Keep Studying", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // FULL-SCREEN HORIZONTAL STUDY FOCUS MODE (zero distractions!)
    if (isSessionRunning) {
        val progress by animateFloatAsState(
            targetValue = if (totalSessionSeconds > 0) {
                1f - (remainingSeconds.toFloat() / totalSessionSeconds.toFloat())
            } else 0f,
            label = "fullscreen_focus_progress"
        )
        val minsLeft = remainingSeconds / 60
        val secsLeft = remainingSeconds % 60
        val clockText = String.format("%02d:%02d", minsLeft, secsLeft)

        Box(modifier = Modifier.fillMaxSize()) {
            StudyDeskAnimatedBackground(modifier = Modifier.fillMaxSize())

            // Top-left discreet status pill
            Surface(
                color = Color(0x990F172A),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color(0x66F59E0B)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFFFCD34D), modifier = Modifier.size(15.dp))
                    Text(
                        text = "Focus Mode • +${if (selectedSlotMinutes >= 60) 10 else 5} Pts on completion",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Right-side floating translucent timer ring & clock (keeps cozy desk visible on the left!)
            Surface(
                color = Color(0xAA0F172A),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, Color(0x55F59E0B)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 36.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(170.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 11.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.18f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = Color(0xFFF59E0B),
                                startAngle = -90f,
                                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = clockText,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Stay Focused",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFFDE68A)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                FocusTimerManager.isFullScreenMode = false
                                onBack()
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color(0x99F59E0B)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("Minimize", color = Color(0xFFFDE68A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showAbandonDialog = true },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text("End Session", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(
            title = "Study Arena",
            onBack = {
                if (isSessionRunning) showAbandonDialog = true else onBack()
            }
        )

        // Top Sportive Score Summary Banner
        Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${mySectionEntry?.totalScore ?: myStudyPoints} Total Score",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Study: $myStudyPoints pts • Exam Bonus: +${mySectionEntry?.examBonusPoints ?: 0} pts",
                        color = Color(0xFF93C5FD),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = Color(0xFF451A03),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                    ) {
                        Text(
                            text = "🔥 ${myStreak}d",
                            color = Color(0xFFFDE68A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${myStudyMinutes}m",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 3 Tabs: Focus Timer | Section Leaderboard | Class Leaderboard
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            val mySec = student.section.ifBlank { "A" }
            val myCls = student.className.ifBlank { "Class" }
            listOf("Focus Timer", "Sec $mySec Board", "$myCls Board").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    enabled = !isSessionRunning || idx == 0,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 12.5.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) GenesisColors.Primary else GenesisColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> {
                // TAB 0: FOCUS TIMER WITH STRICT APP LOCK & DND
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Slot Picker (30 min = 5 pts | 1 hr = 10 pts)
                    item {
                        Text(
                            text = "Choose Study Slot",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listOf(
                                Triple(30, "30 Mins", "+5 Points"),
                                Triple(60, "1 Hour", "+10 Points")
                            ).forEach { (mins, label, reward) ->
                                val selected = selectedSlotMinutes == mins
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (selected) Color(0xFFEFF6FF) else Color.White
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) GenesisColors.Primary else GenesisColors.Border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = !FocusTimerManager.isActive) {
                                            selectedSlotMinutes = mins
                                            FocusTimerManager.slotMinutes = mins
                                            FocusTimerManager.totalSeconds = mins * 60
                                            FocusTimerManager.remainingSeconds = mins * 60
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = label,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            color = if (selected) GenesisColors.Primary else Color(0xFFF1F5F9),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = reward,
                                                color = if (selected) Color.White else GenesisColors.TextSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Cozy Animated Focus Desk Preview Card + Start Button (No subject selection — pure slot focus)
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                ) {
                                    StudyDeskAnimatedBackground(modifier = Modifier.fillMaxSize())
                                    Surface(
                                        color = Color(0xAA0F172A),
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, Color(0x66F59E0B)),
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 16.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = String.format("%02d:00", selectedSlotMinutes),
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                            Text(
                                                text = "+${if (selectedSlotMinutes >= 60) 10 else 5} Points",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFDE68A)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.White)
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = Color(0xFFF8FAFC),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, GenesisColors.Border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ScreenRotation,
                                                contentDescription = null,
                                                tint = GenesisColors.Primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Full-Screen Horizontal Focus • No distractions. Timer pauses if you leave the app and continues when you return.",
                                                fontSize = 11.5.sp,
                                                color = GenesisColors.TextPrimary,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            if (FocusTimerManager.isActive) {
                                                FocusTimerManager.isFullScreenMode = true
                                            } else {
                                                FocusTimerManager.startSession(context, selectedSlotMinutes)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Start $selectedSlotMinutes-Min Focus (+${if (selectedSlotMinutes >= 60) 10 else 5} Pts)",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Do Not Disturb (Silence Notifications) Card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Silence Notifications (Do Not Disturb)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Text(
                                        text = if (hasDndPermission) {
                                            "Active! Notifications auto-silence during your study slot."
                                        } else {
                                            "Allow Do Not Disturb access so pop-up notifications pause while you study."
                                        },
                                        fontSize = 11.5.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }
                                if (!hasDndPermission) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                            }.onFailure {
                                                Toast.makeText(context, "Open Settings to enable Do Not Disturb", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("Enable", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A))
                                }
                            }
                        }
                    }

                    // Exam Rank Bonus Points Card (100, 90, ..., 10)
                    item {
                        ExamRankBonusGuideCard(myExamRank = mySectionEntry?.examRank)
                    }
                }
            }

            1 -> {
                // TAB 1: MY SECTION LEADERBOARD ONLY
                LeaderboardTabContent(
                    title = "${student.classTitle} Leaderboard",
                    subtitle = "Competing only with classmates in your section",
                    entries = sectionLeaderboard,
                    showSectionTag = false
                )
            }

            else -> {
                // TAB 2: ALL SECTIONS OF MY CLASS LEADERBOARD
                val myCls = student.className.ifBlank { "My Class" }
                LeaderboardTabContent(
                    title = "$myCls — All Sections Leaderboard",
                    subtitle = "All students across every section of $myCls",
                    entries = classLeaderboard,
                    showSectionTag = true
                )
            }
        }
    }
}

@Composable
private fun LeaderboardTabContent(
    title: String,
    subtitle: String,
    entries: List<DiscussionRepository.StudyLeaderboardEntry>,
    showSectionTag: Boolean
) {
    val myIndex = entries.indexOfFirst { it.isCurrentUser }
    val myEntry = entries.getOrNull(myIndex)
    val personAbove = if (myIndex > 0) entries[myIndex - 1] else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sleek Header + Student Count Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
                    Text(subtitle, fontSize = 12.sp, color = GenesisColors.TextSecondary)
                }
                Surface(
                    color = GenesisColors.LightBlue,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${entries.size} Students",
                        color = GenesisColors.Primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Premium Top-3 Spotlight Podium
        if (entries.isNotEmpty()) {
            item {
                TopThreePodiumCard(entries = entries.take(3), showSectionTag = showSectionTag)
            }
        }

        // Competitive Motivator Banner
        if (myEntry != null) {
            item {
                val gapText = if (personAbove != null) {
                    val gap = (personAbove.totalScore - myEntry.totalScore).coerceAtLeast(1)
                    "You are #${myIndex + 1} • Only $gap pts behind #${myIndex} (${personAbove.studentName})!"
                } else {
                    "You are #1 on this board! Complete a 30-min focus slot to defend your lead."
                }
                Surface(
                    color = Color(0xFFFFFBEB),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = gapText,
                            color = Color(0xFF92400E),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // Crisp Ranked List
        itemsIndexed(entries, key = { _, e -> "${e.studentId}_${e.section}" }) { idx, entry ->
            val rank = idx + 1
            val rankBg = when (rank) {
                1 -> Color(0xFFFEF3C7)
                2 -> Color(0xFFF1F5F9)
                3 -> Color(0xFFFFEDD5)
                else -> Color(0xFFF8FAFC)
            }
            val rankFg = when (rank) {
                1 -> Color(0xFFB45309)
                2 -> Color(0xFF475569)
                3 -> Color(0xFFC2410C)
                else -> GenesisColors.TextSecondary
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (entry.isCurrentUser) Color(0xFFEFF6FF) else Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    width = if (entry.isCurrentUser) 1.5.dp else 1.dp,
                    color = if (entry.isCurrentUser) GenesisColors.Primary else GenesisColors.Border
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = if (entry.isCurrentUser) 2.dp else 0.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rank Circle Badge
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(rankBg, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "#$rank",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = rankFg
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))

                    // Initial Avatar
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(
                                if (entry.isCurrentUser) GenesisColors.Primary else Color(0xFFE2E8F0),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = entry.studentName.firstOrNull()?.uppercase() ?: "S",
                            color = if (entry.isCurrentUser) Color.White else GenesisColors.TextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = entry.studentName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = GenesisColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.isCurrentUser) {
                                Surface(color = GenesisColors.Primary, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "YOU",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (showSectionTag) {
                                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "Sec ${entry.section}",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.TextSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "⏱ ${entry.totalMinutes}m",
                                fontSize = 11.sp,
                                color = GenesisColors.TextSecondary
                            )
                            Text(
                                text = "⭐ ${entry.studyPoints} study",
                                fontSize = 11.sp,
                                color = GenesisColors.TextSecondary
                            )
                            if (entry.examBonusPoints > 0) {
                                Text(
                                    text = "🏆 +${entry.examBonusPoints} exam",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }

                    Surface(
                        color = if (rank == 1) Color(0xFFFEF3C7) else GenesisColors.LightBlue,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (rank == 1) Color(0xFFF59E0B).copy(alpha = 0.5f) else GenesisColors.Primary.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "${entry.totalScore} pts",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (rank == 1) Color(0xFFB45309) else GenesisColors.Primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopThreePodiumCard(
    entries: List<DiscussionRepository.StudyLeaderboardEntry>,
    showSectionTag: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1E3A8A), Color(0xFF0F172A))
                    )
                )
                .padding(horizontal = 16.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Bottom
            ) {
                val second = entries.getOrNull(1)
                val first = entries.getOrNull(0)
                val third = entries.getOrNull(2)

                if (second != null) {
                    PodiumSlot(
                        entry = second,
                        rankLabel = "2",
                        barHeightDp = 56,
                        accent = Color(0xFFCBD5E1),
                        showSectionTag = showSectionTag,
                        modifier = Modifier.width(96.dp)
                    )
                }
                if (first != null) {
                    PodiumSlot(
                        entry = first,
                        rankLabel = "1",
                        barHeightDp = 76,
                        accent = Color(0xFFF59E0B),
                        showSectionTag = showSectionTag,
                        isCrown = true,
                        modifier = Modifier.width(108.dp)
                    )
                }
                if (third != null) {
                    PodiumSlot(
                        entry = third,
                        rankLabel = "3",
                        barHeightDp = 46,
                        accent = Color(0xFFFB923C),
                        showSectionTag = showSectionTag,
                        modifier = Modifier.width(96.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PodiumSlot(
    entry: DiscussionRepository.StudyLeaderboardEntry,
    rankLabel: String,
    barHeightDp: Int,
    accent: Color,
    showSectionTag: Boolean,
    isCrown: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isCrown) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = Color(0xFFFCD34D),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
        // Circular Avatar with Rank Ring
        Box(
            modifier = Modifier
                .size(if (isCrown) 50.dp else 42.dp)
                .background(accent, CircleShape)
                .padding(2.5.dp)
                .background(Color(0xFF1E293B), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = entry.studentName.firstOrNull()?.uppercase() ?: "S",
                color = Color.White,
                fontSize = if (isCrown) 18.sp else 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = entry.studentName.substringBefore(" "),
            color = Color.White,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showSectionTag) {
            Text("Sec ${entry.section}", color = Color(0xFF93C5FD), fontSize = 10.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = accent.copy(alpha = 0.2f),
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeightDp.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "#$rankLabel",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${entry.totalScore} pts",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun ExamRankBonusGuideCard(myExamRank: Int?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                Text(
                    text = "Exam Top-10 Bonus Points",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = GenesisColors.TextPrimary
                )
            }
            Text(
                text = "Rank 1: +100 • Rank 2: +90 • Rank 3: +80 • Rank 4: +70 • Rank 5: +60 • Rank 6: +50 • Rank 7: +40 • Rank 8: +30 • Rank 9: +20 • Rank 10: +10",
                fontSize = 11.5.sp,
                color = GenesisColors.TextSecondary,
                lineHeight = 17.sp
            )
            if (myExamRank != null && myExamRank in 1..10) {
                Text(
                    text = "Your Current Exam Rank: #$myExamRank (+${DiscussionRepository.computeExamRankBonus(myExamRank)} bonus pts added!)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF15803D)
                )
            }
        }
    }
}

/**
 * Cozy lo-fi rainy study desk background with subtle 60fps Compose animations:
 *  • Gentle falling rain streaks near the left window
 *  • Soft breathing warm glow around the desk lamp
 *  • Subtle rising warm steam/mote particles
 */
@Composable
private fun StudyDeskAnimatedBackground(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "study_desk_ambience")
    val rainPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rain_phase"
    )
    val lampPulse by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lamp_pulse"
    )
    val steamPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "steam_phase"
    )

    Box(modifier = modifier) {
        Image(
            painter = painterResource(R.drawable.bg_study_focus_desk),
            contentDescription = "Cozy Study Desk",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Soft breathing warm glow around the desk lamp
            val lampCenter = Offset(w * 0.27f, h * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFB74D).copy(alpha = lampPulse),
                        Color(0xFFFF8F00).copy(alpha = lampPulse * 0.35f),
                        Color.Transparent
                    ),
                    center = lampCenter,
                    radius = w * 0.24f
                ),
                radius = w * 0.24f,
                center = lampCenter
            )

            // 2. Gentle falling rain streaks near the left window panes
            val rainCols = listOf(0.06f, 0.09f, 0.12f, 0.15f, 0.18f, 0.21f, 0.51f, 0.53f)
            rainCols.forEachIndexed { idx, xFrac ->
                val offsetY = ((rainPhase + idx * 0.17f) % 1f) * (h * 0.62f)
                val startX = w * xFrac
                val startY = offsetY
                drawLine(
                    color = Color(0xFF93C5FD).copy(alpha = 0.22f),
                    start = Offset(startX, startY),
                    end = Offset(startX - 4f, startY + 26f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }

            // 3. Subtle rising warm steam motes above the tea cup
            listOf(0.45f, 0.465f, 0.48f).forEachIndexed { idx, xFrac ->
                val p = (steamPhase + idx * 0.33f) % 1f
                val alpha = (1f - p) * 0.28f
                val cx = w * xFrac + kotlin.math.sin(p * 6.28f) * 6f
                val cy = h * 0.64f - p * (h * 0.14f)
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = 3.5f + p * 4f,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

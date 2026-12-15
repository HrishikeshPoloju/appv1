package com.schoolapp.android.ui.screens

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

    LaunchedEffect(student.id) {
        DiscussionRepository.loadMyStudyStats(context)
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Focus Timer, 1 = Section Rank, 2 = Class Rank
    var selectedSlotMinutes by remember { mutableIntStateOf(30) } // 30 -> 5 pts, 60 -> 10 pts
    var selectedSubject by remember { mutableStateOf("Mathematics") }

    // Focus Session State
    var isSessionRunning by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(30 * 60) }
    var totalSessionSeconds by remember { mutableIntStateOf(30 * 60) }
    var showAbandonDialog by remember { mutableStateOf(false) }
    var showViolationDialog by remember { mutableStateOf(false) }
    var completedRewardPopup by remember { mutableStateOf<Pair<Int, Int>?>(null) } // (minutes, points)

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

    // Keep screen awake while studying
    DisposableEffect(isSessionRunning) {
        if (isSessionRunning) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setFocusDnd(true)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setFocusDnd(false)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setFocusDnd(false)
        }
    }

    // Strict Foreground App-Lock Observer: leaving the app cancels the focus slot!
    DisposableEffect(lifecycleOwner, isSessionRunning) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasDndPermission = notificationManager?.isNotificationPolicyAccessGranted == true
            } else if (event == Lifecycle.Event.ON_STOP && isSessionRunning) {
                // Student left the app during an active focus session -> forfeit points!
                isSessionRunning = false
                remainingSeconds = selectedSlotMinutes * 60
                setFocusDnd(false)
                showViolationDialog = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Countdown ticker (only ticks while isSessionRunning == true in foreground)
    LaunchedEffect(isSessionRunning) {
        while (isSessionRunning && remainingSeconds > 0) {
            delay(1000L)
            if (isSessionRunning) {
                remainingSeconds -= 1
            }
        }
        if (isSessionRunning && remainingSeconds <= 0) {
            isSessionRunning = false
            setFocusDnd(false)
            val earnedPts = if (selectedSlotMinutes >= 60) 10 else 5
            DiscussionRepository.recordCompletedStudySlot(context, selectedSlotMinutes, earnedPts)
            completedRewardPopup = selectedSlotMinutes to earnedPts
            remainingSeconds = selectedSlotMinutes * 60
        }
    }

    // Intercept Back press during active focus session
    BackHandler {
        if (isSessionRunning) {
            showAbandonDialog = true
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
                        isSessionRunning = false
                        remainingSeconds = selectedSlotMinutes * 60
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

    // Focus Violation Dialog (when student switches apps)
    if (showViolationDialog) {
        AlertDialog(
            onDismissRequest = { showViolationDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = GenesisColors.Emergency, modifier = Modifier.size(36.dp)) },
            title = { Text("Focus Broken!", fontWeight = FontWeight.Bold, color = GenesisColors.Emergency) },
            text = {
                Text(
                    text = "You left the app during your study slot. To keep the leaderboard fair, points are only awarded when you stay inside Study Arena for the full slot.",
                    fontSize = 13.5.sp,
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { showViolationDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Try Again", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Celebratory Reward Dialog
    completedRewardPopup?.let { (mins, pts) ->
        AlertDialog(
            onDismissRequest = { completedRewardPopup = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp),
            icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(44.dp)) },
            title = { Text("Focus Slot Complete! 🎉", fontWeight = FontWeight.ExtraBold, color = GenesisColors.TextPrimary) },
            text = {
                Text(
                    text = "Awesome discipline! You stayed focused for $mins minutes and earned +$pts Study Points on your ${student.classTitle} leaderboard!",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        completedRewardPopup = null
                        selectedTab = 1 // Jump to Section Leaderboard to celebrate!
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("View Leaderboard", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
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

        // 3 Tabs: Focus Timer | Section Rank | Class Rank
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            val mySec = student.section.ifBlank { "A" }
            val myCls = student.className.ifBlank { "Class" }
            listOf("Focus Timer", "Sec $mySec Rank", "$myCls Rank").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    enabled = !isSessionRunning || idx == 0,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 13.sp,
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
                                        .clickable(enabled = !isSessionRunning) {
                                            selectedSlotMinutes = mins
                                            totalSessionSeconds = mins * 60
                                            remainingSeconds = mins * 60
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

                    // Subject Chips
                    if (!isSessionRunning) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Mathematics", "Science", "English", "Hindi", "Social", "Revision").forEach { subj ->
                                    SubjectChip(
                                        label = subj,
                                        selected = selectedSubject == subj,
                                        activeColor = GenesisColors.Primary,
                                        onClick = { selectedSubject = subj }
                                    )
                                }
                            }
                        }
                    }

                    // Circular Countdown Ring Card
                    item {
                        val progress by animateFloatAsState(
                            targetValue = if (totalSessionSeconds > 0) {
                                1f - (remainingSeconds.toFloat() / totalSessionSeconds.toFloat())
                            } else 0f,
                            label = "focus_progress"
                        )
                        val minsLeft = remainingSeconds / 60
                        val secsLeft = remainingSeconds % 60
                        val clockText = String.format("%02d:%02d", minsLeft, secsLeft)

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier.size(210.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stroke = 14.dp.toPx()
                                        drawArc(
                                            color = Color(0xFFE2E8F0),
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            color = if (isSessionRunning) Color(0xFF16A34A) else Color(0xFF2563EB),
                                            startAngle = -90f,
                                            sweepAngle = 360f * progress.coerceIn(0f, 1f),
                                            useCenter = false,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = clockText,
                                            fontSize = 42.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = GenesisColors.TextPrimary
                                        )
                                        Text(
                                            text = if (isSessionRunning) "Studying $selectedSubject" else "Ready to Focus",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isSessionRunning) Color(0xFF15803D) else GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                // Anti-Cheat & Focus Lock Status Pill
                                Surface(
                                    color = if (isSessionRunning) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (isSessionRunning) Color(0xFF22C55E) else GenesisColors.Border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSessionRunning) Icons.Rounded.Lock else Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = if (isSessionRunning) Color(0xFF15803D) else GenesisColors.Primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isSessionRunning) {
                                                "App Lock Active • Stay on this screen! Leaving cancels your +${if (selectedSlotMinutes >= 60) 10 else 5} pts."
                                            } else {
                                                "Fair Play Mode: Timer only counts while app stays open. Screen stays awake."
                                            },
                                            fontSize = 11.5.sp,
                                            color = GenesisColors.TextPrimary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                if (!isSessionRunning) {
                                    Button(
                                        onClick = {
                                            totalSessionSeconds = selectedSlotMinutes * 60
                                            remainingSeconds = selectedSlotMinutes * 60
                                            isSessionRunning = true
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
                                } else {
                                    OutlinedButton(
                                        onClick = { showAbandonDialog = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, GenesisColors.Emergency)
                                    ) {
                                        Text("Abandon Session", color = GenesisColors.Emergency, fontWeight = FontWeight.Bold)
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
                // TAB 2: ALL SECTIONS OF MY CLASS LEADERBOARD ONLY (NO INTER-CLASS COMPARISON)
                val myCls = student.className.ifBlank { "My Class" }
                LeaderboardTabContent(
                    title = "$myCls — All Sections Leaderboard",
                    subtitle = "Strictly $myCls vs $myCls (no inter-class comparisons)",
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
                Text(subtitle, fontSize = 12.sp, color = GenesisColors.TextSecondary)
            }
        }

        // Competitive Motivator Pill
        if (myEntry != null) {
            item {
                val gapText = if (personAbove != null) {
                    val gap = (personAbove.totalScore - myEntry.totalScore).coerceAtLeast(1)
                    "You are #${myIndex + 1} • Only $gap pts behind #${myIndex} (${personAbove.studentName})!"
                } else {
                    "👑 You are #1 in this leaderboard! Keep studying to hold the crown!"
                }
                Surface(
                    color = Color(0xFFEFF6FF),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = gapText,
                        color = GenesisColors.Primary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Top 3 Olympic Podium
        if (entries.isNotEmpty()) {
            item {
                TopThreePodiumCard(entries = entries.take(3), showSectionTag = showSectionTag)
            }
        }

        // Full Ranked List
        itemsIndexed(entries, key = { _, e -> "${e.studentId}_${e.section}" }) { idx, entry ->
            val rank = idx + 1
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (entry.isCurrentUser) Color(0xFFEFF6FF) else Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = if (entry.isCurrentUser) 1.5.dp else 1.dp,
                    color = if (entry.isCurrentUser) GenesisColors.Primary else GenesisColors.Border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val medal = when (rank) {
                        1 -> "🥇"
                        2 -> "🥈"
                        3 -> "🥉"
                        else -> "#$rank"
                    }
                    Text(
                        text = medal,
                        fontSize = if (rank <= 3) 20.sp else 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GenesisColors.TextPrimary,
                        modifier = Modifier.width(36.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (entry.isCurrentUser) "${entry.studentName} (You)" else entry.studentName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = GenesisColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showSectionTag) {
                                Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "Sec ${entry.section}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.TextSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Study: ${entry.studyPoints} pts (${entry.totalMinutes}m)" +
                                if (entry.examBonusPoints > 0) " • Exam Rank #${entry.examRank}: +${entry.examBonusPoints}" else "",
                            fontSize = 11.sp,
                            color = GenesisColors.TextSecondary
                        )
                    }
                    Surface(
                        color = if (rank == 1) Color(0xFFFEF3C7) else GenesisColors.LightBlue,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${entry.totalScore} pts",
                            fontSize = 13.sp,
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
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF0F172A))))
                .padding(horizontal = 12.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            val second = entries.getOrNull(1)
            val first = entries.getOrNull(0)
            val third = entries.getOrNull(2)

            if (second != null) PodiumSlot(entry = second, medal = "🥈", heightDp = 72, accent = Color(0xFFCBD5E1), showSectionTag = showSectionTag, modifier = Modifier.weight(1f))
            if (first != null) PodiumSlot(entry = first, medal = "🥇", heightDp = 96, accent = Color(0xFFF59E0B), showSectionTag = showSectionTag, modifier = Modifier.weight(1.1f))
            if (third != null) PodiumSlot(entry = third, medal = "🥉", heightDp = 58, accent = Color(0xFFD97706), showSectionTag = showSectionTag, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumSlot(
    entry: DiscussionRepository.StudyLeaderboardEntry,
    medal: String,
    heightDp: Int,
    accent: Color,
    showSectionTag: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(medal, fontSize = 24.sp)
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
            color = accent.copy(alpha = 0.22f),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            border = BorderStroke(1.dp, accent),
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "${entry.totalScore}\npts",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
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

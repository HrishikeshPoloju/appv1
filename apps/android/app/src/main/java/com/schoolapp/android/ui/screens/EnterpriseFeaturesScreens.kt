package com.schoolapp.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.schoolapp.android.R
import com.schoolapp.android.ui.theme.LocalSchoolBrand
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.schoolapp.android.data.*
import com.schoolapp.android.ui.theme.GenesisColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ============================================================================
// 1. ATTENDANCE TRACKER & TEACHER 1-TAP ROLL CALL
// ============================================================================

@Composable
fun AttendanceHubScreen(
    student: StudentProfile,
    currentRole: AppRole,
    selectedClass: SchoolClass,
    onBack: () -> Unit,
    initialStaffTab: Int = 0
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val globalSelectedClass by DiscussionRepository.selectedClass.collectAsState()
    var currentClass by remember(globalSelectedClass.id) { mutableStateOf(globalSelectedClass) }

    val roster by DiscussionRepository.rosterAttendance.collectAsState()
    val submittedAttendanceMap by DiscussionRepository.submittedClassesAttendance.collectAsState()
    val isStaff = currentRole == AppRole.TEACHER || currentRole == AppRole.ADMIN

    if (!isStaff) {
        StudentAttendanceRecordScreen(
            student = student,
            onBack = onBack
        )
        return
    }

    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    var showConfirmDialog by remember { mutableStateOf(false) }
    var showAbsenteeWhatsAppDialog by remember { mutableStateOf(false) }
    var postSubmitAbsentees by remember { mutableStateOf<List<RosterAttendanceStudent>>(emptyList()) }
    val notifiedViaWhatsApp = remember { mutableStateListOf<String>() }

    val classRoster = remember(roster, currentClass.id) {
        val filtered = roster.filter { it.classId == currentClass.id }
        if (filtered.isNotEmpty()) filtered else {
            listOf(
                RosterAttendanceStudent("r-${currentClass.id}-1", "01", "Aditya Narayan", "+91 98490 12345", "Present", currentClass.id),
                RosterAttendanceStudent("r-${currentClass.id}-2", "02", "Divya Spandana", "+91 97011 54321", "Present", currentClass.id),
                RosterAttendanceStudent("r-${currentClass.id}-3", "03", "Karan Malhotra", "+91 99881 22334", "Present", currentClass.id),
                RosterAttendanceStudent("r-${currentClass.id}-4", "04", "Sneha Kulkarni", "+91 90112 33445", "Absent", currentClass.id)
            )
        }
    }

    val presentCount = classRoster.count { it.status == "Present" }
    val absentCount = classRoster.count { it.status == "Absent" }
    val leaveCount = classRoster.count { it.status == "Leave" || it.status == "Late" }
    val absentStudents = classRoster.filter { it.status == "Absent" }
    val submissionTime = submittedAttendanceMap[currentClass.id]

    if (showConfirmDialog) {
        Dialog(onDismissRequest = { showConfirmDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        color = Color(0xFFEFF6FF),
                        shape = CircleShape,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.FactCheck,
                                contentDescription = null,
                                tint = GenesisColors.Primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Confirm Attendance Submission",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = GenesisColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Are you sure you want to submit attendance for ${currentClass.name}?",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Students:", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                                Text("${classRoster.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Present:", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                                Text("$presentCount", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Success)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Absent:", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                                Text(
                                    "$absentCount",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (absentCount > 0) GenesisColors.Emergency else GenesisColors.TextPrimary
                                )
                            }
                            if (absentStudents.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(color = GenesisColors.Border, thickness = 0.5.dp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Absent: " + absentStudents.joinToString(", ") { "${it.studentName} (#${it.rollNo})" },
                                    fontSize = 11.sp,
                                    color = GenesisColors.Emergency,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Reminder: Once submitted, attendance is saved for today and parent records will be updated.",
                        fontSize = 11.sp,
                        color = GenesisColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                val capturedAbsentees = absentStudents.toList()
                                DiscussionRepository.submitClassAttendance(currentClass.id)
                                showConfirmDialog = false
                                Toast.makeText(
                                    context,
                                    "Attendance for ${currentClass.name} submitted successfully!",
                                    Toast.LENGTH_LONG
                                ).show()
                                if (capturedAbsentees.isNotEmpty()) {
                                    postSubmitAbsentees = capturedAbsentees
                                    notifiedViaWhatsApp.clear()
                                    showAbsenteeWhatsAppDialog = true
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                            modifier = Modifier.weight(1.3f).height(44.dp)
                        ) {
                            Text("Confirm & Submit", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAbsenteeWhatsAppDialog && postSubmitAbsentees.isNotEmpty()) {
        val todayLabel = remember {
            LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US))
        }
        Dialog(onDismissRequest = { showAbsenteeWhatsAppDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = Color(0xFFDCFCE7),
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF15803D),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Attendance Saved!",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Text(
                                text = "${postSubmitAbsentees.size} absent in ${currentClass.name} • 1-Tap WhatsApp Alert",
                                fontSize = 11.5.sp,
                                color = GenesisColors.TextSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "App notifications have been triggered. Tap WhatsApp below to send an instant absentee message to parents directly:",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        postSubmitAbsentees.forEach { st ->
                            val sent = st.id in notifiedViaWhatsApp
                            Surface(
                                color = if (sent) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (sent) Color(0xFF86EFAC) else GenesisColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${st.rollNo} ${st.studentName}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = GenesisColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = st.parentPhone.ifBlank { "No phone number" },
                                            fontSize = 11.5.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val digits = st.parentPhone.filter { it.isDigit() }.let { d ->
                                                if (d.length == 10) "91$d" else d
                                            }
                                            val schoolTitle = activeSchool.name.ifBlank { "School Office" }
                                            val msg = "Namaste! This is an attendance update from $schoolTitle. Your child ${st.studentName} (${currentClass.name}) was marked ABSENT today ($todayLabel). Please inform the class teacher if on planned leave. Thank you!"
                                            val waUri = if (digits.isNotBlank()) {
                                                Uri.parse("https://wa.me/$digits?text=${java.net.URLEncoder.encode(msg, "UTF-8")}")
                                            } else {
                                                Uri.parse("https://wa.me/?text=${java.net.URLEncoder.encode(msg, "UTF-8")}")
                                            }
                                            val intent = Intent(Intent.ACTION_VIEW, waUri)
                                            runCatching {
                                                context.startActivity(intent)
                                                if (st.id !in notifiedViaWhatsApp) {
                                                    notifiedViaWhatsApp.add(st.id)
                                                }
                                            }.onFailure {
                                                Toast.makeText(context, "WhatsApp is not installed on this phone", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (sent) Color(0xFF15803D) else Color(0xFF16A34A),
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            if (sent) Icons.Rounded.Done else Icons.Rounded.Chat,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = if (sent) "Sent" else "WhatsApp",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { showAbsenteeWhatsAppDialog = false },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            }
        }
    }

    // Local confirmation popup for "Mark All Present" (0 API calls until confirmed)
    var showMarkAllPresentConfirm by remember { mutableStateOf(false) }
    var isRetakingAttendance by remember(currentClass.id) { mutableStateOf(false) }
    val alreadySubmittedToday = submissionTime != null && !isRetakingAttendance

    if (showMarkAllPresentConfirm) {
        AlertDialog(
            onDismissRequest = { showMarkAllPresentConfirm = false },
            title = { Text("Mark All Present?", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary) },
            text = {
                Text(
                    "Do you want to mark all ${classRoster.size} students in ${currentClass.name} as Present?",
                    fontSize = 13.sp,
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMarkAllPresentConfirm = false
                        DiscussionRepository.markAllPresentInClass(currentClass.id)
                        Toast.makeText(
                            context,
                            "Marked all ${classRoster.size} students in ${currentClass.name} Present.",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                ) {
                    Text("Confirm & Continue", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllPresentConfirm = false }) {
                    Text("Cancel", color = GenesisColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    val isAdmin = currentRole == AppRole.ADMIN
    var staffAttendanceTab by remember(currentRole, initialStaffTab) {
        mutableIntStateOf(if (isAdmin) 1 else initialStaffTab.coerceIn(0, 1))
    } // 0: Mark Roll Call, 1: Check by Date

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(
            title = when {
                isAdmin -> "Class Attendance Register"
                staffAttendanceTab == 1 -> "Class Attendance (By Date)"
                else -> "Class Roll Call (${currentClass.name})"
            },
            onBack = onBack
        )

        if (!isAdmin) {
            Surface(
                color = Color(0xFFEEF2F6),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(0, "Mark Roll Call", Icons.Default.Checklist),
                        Triple(1, "Check by Date", Icons.Default.CalendarMonth)
                    ).forEach { (idx, label, icon) ->
                        val selected = staffAttendanceTab == idx
                        Surface(
                            color = if (selected) Color(0xFF2563EB) else Color.Transparent,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clickable { staffAttendanceTab = idx }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else GenesisColors.TextSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) Color.White else GenesisColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin || staffAttendanceTab == 1) {
            ClassAttendanceCalendarViewer(
                initialClass = currentClass,
                availableClasses = availableClasses
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp)
        ) {
            if (isStaff) {
                // Top Class & Section Selector Dropdown Button (no Subjects button)
                item {
                    ClassSectionDropdownButton(
                        selectedClass = currentClass,
                        availableClasses = availableClasses,
                        onClassSelected = { cls ->
                            currentClass = cls
                            DiscussionRepository.switchClass(cls, coroutineScope)
                        },
                        label = "Class & Section",
                        allowClassManagement = false
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // 3-Card KPI Row: Total Students | Present | Absent + Action Button
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Total Students Card
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = classRoster.size.toString(),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF1E3A8A)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Groups,
                                        contentDescription = null,
                                        tint = Color(0xFF1E3A8A),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Total Students",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = GenesisColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }

                        // Present Card
                        Surface(
                            color = Color(0xFFECFDF5),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = presentCount.toString(),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF16A34A)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Present",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF15803D),
                                    maxLines = 1
                                )
                            }
                        }

                        // Absent Card
                        Surface(
                            color = Color(0xFFFEF2F2),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFFECACA)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = absentCount.toString(),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFDC2626)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Cancel,
                                        contentDescription = null,
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Absent",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFB91C1C),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (alreadySubmittedToday) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Taken at $submissionTime",
                                        color = Color(0xFF15803D),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                Button(
                                    onClick = { isRetakingAttendance = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Retake", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { showMarkAllPresentConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mark All Present", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Student Roll Call (${classRoster.size})",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                items(classRoster, key = { it.id }) { entry ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar circle with roll-no badge at bottom-right
                            Box(modifier = Modifier.size(44.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(Color(0xFFE0EAFF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = entry.studentName.firstOrNull()?.uppercase() ?: "S",
                                        color = Color(0xFF1D4ED8),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                }
                                Surface(
                                    color = Color(0xFFE2E8F0),
                                    shape = CircleShape,
                                    border = BorderStroke(1.5.dp, Color.White),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .align(Alignment.BottomEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = entry.rollNo.takeLast(2),
                                            color = Color(0xFF1E3A8A),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.studentName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = GenesisColors.TextPrimary,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = null,
                                        tint = GenesisColors.TextSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = entry.parentPhone,
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val isPresent = entry.status == "Present"
                                val isAbsent = entry.status == "Absent"
                                // P Pill Button
                                Surface(
                                    color = if (isPresent) Color(0xFF16A34A) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isPresent) Color(0xFF16A34A) else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clickable(enabled = !alreadySubmittedToday) {
                                            DiscussionRepository.markStudentAttendance(entry.id, "Present")
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPresent) Icons.Default.CheckCircleOutline else Icons.Default.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = if (isPresent) Color.White else GenesisColors.TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "P",
                                            color = if (isPresent) Color.White else GenesisColors.TextSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                // A Pill Button
                                Surface(
                                    color = if (isAbsent) Color(0xFFDC2626) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (isAbsent) Color(0xFFDC2626) else Color(0xFFCBD5E1)),
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clickable(enabled = !alreadySubmittedToday) {
                                            DiscussionRepository.markStudentAttendance(entry.id, "Absent")
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isAbsent) Icons.Default.HighlightOff else Icons.Default.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = if (isAbsent) Color.White else GenesisColors.TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "A",
                                            color = if (isAbsent) Color.White else GenesisColors.TextSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Re-verification of Absent Students (Replaces recent changes audit log)
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (absentStudents.isNotEmpty()) Color(0xFFFFF1F2) else Color(0xFFF0FDF4)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (absentStudents.isNotEmpty()) Color(0xFFFECDD3) else Color(0xFFBBF7D0)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (absentStudents.isNotEmpty()) Icons.Default.EventBusy else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (absentStudents.isNotEmpty()) GenesisColors.Emergency else GenesisColors.Success,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (absentStudents.isNotEmpty()) "Absent Students (${absentStudents.size}) — Reverify Before Submit" else "Zero Absentees Today",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (absentStudents.isNotEmpty()) Color(0xFF9F1239) else Color(0xFF166534)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (absentStudents.isNotEmpty())
                                    "Please check the absent students below. If any student is present, tap 'Mark Present' before submitting."
                                else
                                    "All ${classRoster.size} students in ${currentClass.name} are marked Present ✓",
                                fontSize = 12.sp,
                                color = if (absentStudents.isNotEmpty()) Color(0xFFBE123C) else Color(0xFF15803D)
                            )
                            if (absentStudents.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    absentStudents.forEach { absentStudent ->
                                        Surface(
                                            color = Color.White,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFFFECDD3)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Surface(
                                                        color = Color(0xFFFFE4E6),
                                                        shape = CircleShape,
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                text = absentStudent.rollNo,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp,
                                                                color = GenesisColors.Emergency
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = absentStudent.studentName,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 13.sp,
                                                            color = GenesisColors.TextPrimary
                                                        )
                                                        Text(
                                                            text = "Parent: ${absentStudent.parentPhone}",
                                                            fontSize = 11.sp,
                                                            color = GenesisColors.TextSecondary
                                                        )
                                                    }
                                                }
                                                TextButton(
                                                    onClick = {
                                                        DiscussionRepository.markStudentAttendance(absentStudent.id, "Present")
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "Mark Present",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GenesisColors.Success
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    if (!alreadySubmittedToday) {
                        Button(
                            onClick = {
                                showConfirmDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Submit Attendance for ${currentClass.name}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            } else {
                // Student / Parent Attendance View with Full-Year Interactive Calendar
                item {
                    val yearlyAttendance by DiscussionRepository.studentYearlyAttendance.collectAsState()
                    val allHolidays by DiscussionRepository.schoolHolidays.collectAsState()
                    val studentHolidays = remember(allHolidays, student.classId, student.className) {
                        allHolidays.filter {
                            DiscussionRepository.isHolidayForStudentOrClass(it, student.classId, student.className)
                        }.associateBy { it.dateIso }
                    }

                    val academicYearMonths = remember {
                        (0..11).map { offset -> YearMonth.of(2026, 6).plusMonths(offset.toLong()) }
                    }
                    var currentMonthIndex by remember { mutableIntStateOf(5) } // Default: Nov 2026
                    val activeMonth = academicYearMonths[currentMonthIndex]
                    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.of(2026, 11, 10)) }

                    val presentDays = yearlyAttendance.values.count { it == "Present" }
                    val absentDays = yearlyAttendance.values.count { it == "Absent" }
                    val totalDays = (presentDays + absentDays).coerceAtLeast(1)
                    val attendancePct = (presentDays * 100.0) / totalDays

                    Card(
                        colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${student.fullName} • ${student.classTitle}",
                                        color = Color(0xFFBFDBFE),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "%.1f%%".format(attendancePct),
                                        color = Color.White,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Overall Attendance",
                                        color = Color(0xFFDBEAFE),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Surface(
                                    color = if (attendancePct >= 75.0) Color(0xFF14532D) else Color(0xFF7F1D1D),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (attendancePct >= 75.0) "Regular" else "Low (<75%)",
                                        color = if (attendancePct >= 75.0) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                AttendanceMetricPill("Total Days", totalDays.toString(), Color(0xFF38BDF8))
                                AttendanceMetricPill("Present", presentDays.toString(), Color(0xFF22C55E))
                                AttendanceMetricPill("Absent", absentDays.toString(), Color(0xFFF59E0B))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Full-Year Month Quick Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        academicYearMonths.forEachIndexed { idx, ym ->
                            val isChosen = idx == currentMonthIndex
                            val label = "${ym.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} '${ym.year % 100}"
                            Surface(
                                color = if (isChosen) GenesisColors.Primary else Color.White,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (isChosen) GenesisColors.Primary else GenesisColors.Border),
                                modifier = Modifier.clickable { currentMonthIndex = idx }
                            ) {
                                Text(
                                    text = label,
                                    color = if (isChosen) Color.White else GenesisColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Monthly Attendance Calendar Card (Transparent Green / Red Bubbles)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (currentMonthIndex > 0) currentMonthIndex-- },
                                    enabled = currentMonthIndex > 0
                                ) {
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = "Previous Month",
                                        tint = if (currentMonthIndex > 0) GenesisColors.Primary else GenesisColors.Border
                                    )
                                }
                                Text(
                                    text = "${activeMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${activeMonth.year}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                IconButton(
                                    onClick = { if (currentMonthIndex < academicYearMonths.lastIndex) currentMonthIndex++ },
                                    enabled = currentMonthIndex < academicYearMonths.lastIndex
                                ) {
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = "Next Month",
                                        tint = if (currentMonthIndex < academicYearMonths.lastIndex) GenesisColors.Primary else GenesisColors.Border
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            AcademicMonthGrid(
                                month = activeMonth,
                                selectedDate = selectedDate,
                                onSelectDate = { selectedDate = it },
                                dayStyleProvider = { date ->
                                    val iso = date.toString()
                                    val attStatus = yearlyAttendance[iso]
                                    val isHoliday = studentHolidays.containsKey(iso) || date.dayOfWeek == DayOfWeek.SUNDAY
                                    when (attStatus) {
                                        "Present" -> CalendarDayVisual(
                                            bgColor = Color(0xFF16A34A).copy(alpha = 0.22f),
                                            borderColor = Color(0xFF16A34A).copy(alpha = 0.65f),
                                            textColor = Color(0xFF14532D)
                                        )
                                        "Absent" -> CalendarDayVisual(
                                            bgColor = Color(0xFFDC2626).copy(alpha = 0.22f),
                                            borderColor = Color(0xFFDC2626).copy(alpha = 0.65f),
                                            textColor = Color(0xFF991B1B)
                                        )
                                        else -> if (isHoliday) {
                                            CalendarDayVisual(
                                                bgColor = Color(0xFFF1F5F9),
                                                borderColor = Color.Transparent,
                                                textColor = GenesisColors.TextSecondary
                                            )
                                        } else {
                                            CalendarDayVisual(
                                                bgColor = Color.Transparent,
                                                borderColor = Color.Transparent,
                                                textColor = GenesisColors.TextPrimary
                                            )
                                        }
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CalendarLegendDot("Present", Color(0xFF16A34A).copy(alpha = 0.30f), Color(0xFF15803D))
                                Spacer(modifier = Modifier.width(18.dp))
                                CalendarLegendDot("Absent", Color(0xFFDC2626).copy(alpha = 0.30f), Color(0xFFB91C1C))
                                Spacer(modifier = Modifier.width(18.dp))
                                CalendarLegendDot("Off / Upcoming", Color(0xFFF1F5F9), GenesisColors.TextSecondary)
                            }
                        }
                    }

                    // Selected Date Details Pill
                    selectedDate?.let { picked ->
                        Spacer(modifier = Modifier.height(12.dp))
                        val iso = picked.toString()
                        val attStatus = yearlyAttendance[iso]
                        val holiday = studentHolidays[iso]
                        val statusLabel = when {
                            attStatus == "Present" -> "Present • Morning Roll Call"
                            attStatus == "Absent" -> "Absent"
                            holiday != null -> "Holiday • ${holiday.title}"
                            picked.dayOfWeek == DayOfWeek.SUNDAY -> "Sunday (Weekly Off)"
                            else -> "Scheduled School Day"
                        }
                        val pillBg = when (attStatus) {
                            "Present" -> Color(0xFF16A34A).copy(alpha = 0.14f)
                            "Absent" -> Color(0xFFDC2626).copy(alpha = 0.14f)
                            else -> Color.White
                        }
                        val pillTextColor = when (attStatus) {
                            "Present" -> Color(0xFF14532D)
                            "Absent" -> Color(0xFF991B1B)
                            else -> GenesisColors.TextPrimary
                        }
                        Surface(
                            color = pillBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = picked.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                Text(
                                    text = statusLabel,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = pillTextColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassAttendanceCalendarViewer(
    initialClass: SchoolClass,
    availableClasses: List<SchoolClass>
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val displayFmt = remember { DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.US) }

    var selectedDate by remember { mutableStateOf(today) }
    var showDatePicker by remember { mutableStateOf(false) }

    // Class & Section selection ("ALL" for entire school, or specific Class + Section)
    val initialClassName = initialClass.className.ifBlank { initialClass.name.substringBefore("–").substringBefore("-").trim() }
    val initialSectionName = initialClass.section.ifBlank { initialClass.name.substringAfter("Section", "A").trim() }
    var selectedClassFilter by remember(initialClass.id) { mutableStateOf(initialClassName.ifBlank { ALL_CLASSES_OPTION }) }
    var selectedSectionFilter by remember(initialClass.id) { mutableStateOf(initialSectionName.ifBlank { ALL_SECTIONS_OPTION }) }
    var selectedSectionClass by remember(initialClass.id) { mutableStateOf<SchoolClass?>(initialClass) }

    val isAllClasses = selectedClassFilter.equals(ALL_CLASSES_OPTION, ignoreCase = true)
    val isAllSections = selectedSectionFilter.equals(ALL_SECTIONS_OPTION, ignoreCase = true)
    val matchingClasses = remember(availableClasses, selectedClassFilter, selectedSectionFilter) {
        resolveMatchingClasses(availableClasses, selectedClassFilter, selectedSectionFilter)
    }
    val matchingClassIds = remember(matchingClasses) { matchingClasses.map { it.id.lowercase() }.toSet() }
    val activeScopeTitle = when {
        isAllClasses && isAllSections -> "Entire School Attendance"
        isAllClasses -> "All Classes – Section $selectedSectionFilter"
        isAllSections -> "$selectedClassFilter – All Sections"
        else -> selectedSectionClass?.name ?: "$selectedClassFilter – Section $selectedSectionFilter"
    }

    val activeClassId = if (isAllClasses || isAllSections) {
        "ALL"
    } else {
        selectedSectionClass?.id ?: DiscussionRepository.buildCanonicalClassId(selectedClassFilter, selectedSectionFilter)
    }

    var report by remember { mutableStateOf<ClassDateAttendanceReport?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PRESENT, ABSENT, LEAVE, NOT_MARKED
    var searchQuery by remember { mutableStateOf("") }

    fun loadForSelection() {
        isLoading = true
        errorMsg = null
        DiscussionRepository.fetchClassAttendanceByDate(
            classId = activeClassId,
            dateIso = selectedDate.toString(),
            scope = coroutineScope
        ) { res, err ->
            isLoading = false
            report = res
            errorMsg = err
        }
    }

    LaunchedEffect(activeClassId, selectedDate) {
        loadForSelection()
    }

    if (showDatePicker) {
        val initialMillis = selectedDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = java.time.Instant.ofEpochMilli(millis)
                                .atZone(java.time.ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select Date", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = GenesisColors.TextSecondary)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val allRecords = remember(report, isAllClasses, isAllSections, matchingClassIds, selectedClassFilter, selectedSectionFilter) {
        val raw = report?.records.orEmpty()
        if (!isAllClasses && !isAllSections) {
            raw
        } else if (isAllClasses && isAllSections) {
            raw
        } else {
            raw.filter { rec ->
                val cid = rec.classId.lowercase()
                if (cid.isNotBlank() && matchingClassIds.isNotEmpty()) {
                    cid in matchingClassIds
                } else {
                    val recCls = rec.className.substringBefore("–").substringBefore("-").trim()
                    val recSec = rec.className.substringAfter("Section", "").trim()
                    val matchC = isAllClasses || recCls.equals(selectedClassFilter, ignoreCase = true)
                    val matchS = isAllSections || recSec.equals(selectedSectionFilter, ignoreCase = true)
                    matchC && matchS
                }
            }
        }
    }
    val filteredRecords = remember(allRecords, statusFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allRecords.filter { rec ->
            val matchStatus = when (statusFilter) {
                "PRESENT" -> rec.status.equals("Present", true) || rec.status.equals("Late", true)
                "ABSENT" -> rec.status.equals("Absent", true)
                "LEAVE" -> rec.status.equals("Leave", true)
                "NOT_MARKED" -> rec.status.equals("Not Marked", true)
                else -> true
            }
            val matchQuery = q.isBlank() ||
                rec.studentName.lowercase().contains(q) ||
                rec.rollNo.lowercase().contains(q) ||
                rec.studentCode.lowercase().contains(q) ||
                rec.className.lowercase().contains(q)
            matchStatus && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Calendar Date Selector Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Attendance Date", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        }
                        if (selectedDate != today) {
                            TextButton(
                                onClick = { selectedDate = today },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Jump to Today", fontSize = 11.5.sp, color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { selectedDate = selectedDate.minusDays(1) },
                            modifier = Modifier
                                .size(38.dp)
                                .background(GenesisColors.Background, RoundedCornerShape(10.dp))
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Day", tint = GenesisColors.TextPrimary)
                        }

                        Surface(
                            color = GenesisColors.LightBlue,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .clickable { showDatePicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.DateRange, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedDate.format(displayFmt) + if (selectedDate == today) " (Today)" else "",
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        IconButton(
                            onClick = { if (selectedDate.isBefore(today)) selectedDate = selectedDate.plusDays(1) },
                            enabled = selectedDate.isBefore(today),
                            modifier = Modifier
                                .size(38.dp)
                                .background(GenesisColors.Background, RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = "Next Day",
                                tint = if (selectedDate.isBefore(today)) GenesisColors.TextPrimary else GenesisColors.Border
                            )
                        }
                    }

                    // Class & Section Picker with All Classes & All Sections
                    HorizontalDivider(color = GenesisColors.Border)
                    val dropdownSelected = selectedSectionClass ?: initialClass
                    ClassSectionDropdownButton(
                        selectedClass = dropdownSelected,
                        availableClasses = availableClasses,
                        onClassSelected = { cls ->
                            selectedSectionClass = cls
                        },
                        label = "Class & Section",
                        allowClassManagement = false,
                        allowAllOptions = true,
                        selectedClassFilter = selectedClassFilter,
                        selectedSectionFilter = selectedSectionFilter,
                        onFilterChanged = { clsName, secName, matched ->
                            selectedClassFilter = clsName
                            selectedSectionFilter = secName
                            if (matched != null) selectedSectionClass = matched
                        }
                    )
                }
            }
        }

        // 2. Summary KPI Card for Selected Date & Class
        item {
            val useScopedCounts = (isAllClasses != isAllSections)
            val total = if (useScopedCounts) allRecords.size else (report?.totalStudents ?: 0)
            val present = if (useScopedCounts) allRecords.count { it.status.equals("Present", true) || it.status.equals("Late", true) } else (report?.presentCount ?: 0)
            val absent = if (useScopedCounts) allRecords.count { it.status.equals("Absent", true) } else (report?.absentCount ?: 0)
            val leave = if (useScopedCounts) allRecords.count { it.status.equals("Leave", true) } else (report?.leaveCount ?: 0)
            val notMarked = if (useScopedCounts) allRecords.count { it.status.equals("Not Marked", true) } else (report?.notMarkedCount ?: 0)
            val pct = if (useScopedCounts) {
                val marked = present + absent + leave
                if (marked > 0) (present * 100.0) / marked else 0.0
            } else {
                report?.attendancePct ?: 0.0
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeScopeTitle,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = selectedDate.format(displayFmt),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp
                            )
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (total > 0 && notMarked < total) String.format(Locale.US, "%.1f%%", pct) else "Not Marked",
                                color = if (total > 0 && notMarked < total) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AttendanceMetricPill("Total", "$total", Color.White)
                        AttendanceMetricPill("Present", "$present", Color(0xFF4ADE80))
                        AttendanceMetricPill("Absent", "$absent", Color(0xFFF87171))
                        AttendanceMetricPill("Leave", "$leave", Color(0xFF60A5FA))
                    }
                }
            }
        }

        // 3. Status Filter Chips + Search Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All (${report?.totalStudents ?: 0})",
                        "PRESENT" to "Present (${report?.presentCount ?: 0})",
                        "ABSENT" to "Absent (${report?.absentCount ?: 0})",
                        "LEAVE" to "Leave (${report?.leaveCount ?: 0})",
                        "NOT_MARKED" to "Not Marked (${report?.notMarkedCount ?: 0})"
                    ).forEach { (key, label) ->
                        val sel = statusFilter == key
                        FilterChip(
                            selected = sel,
                            onClick = { statusFilter = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = if (sel) GenesisColors.Primary else GenesisColors.TextPrimary
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search student by name, roll no, or class") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Loading / Error / Empty / Live Student Attendance Rows
        if (isLoading) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Text("Loading attendance for ${selectedDate.format(displayFmt)}...", fontSize = 13.sp, color = GenesisColors.TextSecondary)
                    }
                }
            }
        } else if (errorMsg != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(errorMsg!!, color = Color(0xFF991B1B), fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { loadForSelection() }) {
                            Text("Retry", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (filteredRecords.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.EventNote, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("No matching students for this filter", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                    }
                }
            }
        } else {
            items(filteredRecords, key = { "${it.studentId}_${it.classId}" }) { rec ->
                val (pillBg, pillFg) = when {
                    rec.status.equals("Present", true) || rec.status.equals("Late", true) -> Color(0xFFDCFCE7) to GenesisColors.Success
                    rec.status.equals("Absent", true) -> Color(0xFFFEE2E2) to GenesisColors.Emergency
                    rec.status.equals("Leave", true) -> Color(0xFFDBEAFE) to GenesisColors.Primary
                    else -> Color(0xFFF1F5F9) to GenesisColors.TextSecondary
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = GenesisColors.LightBlue,
                            shape = CircleShape,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = rec.rollNo.ifBlank { rec.studentName.firstOrNull()?.uppercaseChar()?.toString() ?: "S" },
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.studentName, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = GenesisColors.TextPrimary)
                            val meta = buildString {
                                if ((isAllClasses || isAllSections) && rec.className.isNotBlank()) {
                                    append("${rec.className}-${rec.section}")
                                }
                                if (rec.parentPhone.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(rec.parentPhone)
                                }
                            }.ifBlank { rec.studentCode }
                            if (meta.isNotBlank()) {
                                Text(meta, fontSize = 11.5.sp, color = GenesisColors.TextSecondary)
                            }
                        }
                        if (rec.parentPhone.isNotBlank() && rec.status.equals("Absent", true)) {
                            IconButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${rec.parentPhone}")))
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Call Parent", tint = GenesisColors.Success, modifier = Modifier.size(18.dp))
                            }
                        }
                        Surface(color = pillBg, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = rec.status,
                                color = pillFg,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class CalendarDayVisual(
    val bgColor: Color,
    val borderColor: Color,
    val textColor: Color
)

@Composable
private fun AcademicMonthGrid(
    month: YearMonth,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
    dayStyleProvider: (LocalDate) -> CalendarDayVisual
) {
    val weekHeaders = listOf("S", "M", "T", "W", "T", "F", "S")
    Row(modifier = Modifier.fillMaxWidth()) {
        weekHeaders.forEach { day ->
            Text(
                text = day,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = GenesisColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))

    val firstOfMonth = month.atDay(1)
    val leadingBlanks = firstOfMonth.dayOfWeek.value % 7 // Sunday = 0, Monday = 1, ..., Saturday = 6
    val totalDays = month.lengthOfMonth()
    val cells = buildList<LocalDate?> {
        repeat(leadingBlanks) { add(null) }
        for (d in 1..totalDays) add(month.atDay(d))
        while (size % 7 != 0) add(null)
    }

    cells.chunked(7).forEach { week ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
        ) {
            week.forEach { date ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (date != null) {
                        val visual = dayStyleProvider(date)
                        val isSelected = selectedDate == date
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(visual.bgColor)
                                .border(
                                    width = if (isSelected) 2.dp else if (visual.borderColor != Color.Transparent) 1.dp else 0.dp,
                                    color = if (isSelected) GenesisColors.Primary else visual.borderColor,
                                    shape = CircleShape
                                )
                                .clickable { onSelectDate(date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected || visual.bgColor != Color.Transparent) FontWeight.Bold else FontWeight.Medium,
                                color = visual.textColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(label: String, bubbleColor: Color, borderColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(bubbleColor)
                .border(1.dp, borderColor, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AttendanceMetricPill(label: String, value: String, valueColor: Color) {
    Surface(
        color = Color(0xFF172554),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Color(0xFFDBEAFE), fontSize = 11.sp)
        }
    }
}

// ============================================================================
// 2. EXAM RESULTS & REPORT CARD (MARKS & PERCENTAGE ONLY + CLASS SUBJECT MANAGER)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamResultsReportCardScreen(
    student: StudentProfile,
    onOpenProudParentQr: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()
    val resultsByExam by DiscussionRepository.examResultsByExam.collectAsState()
    val studentExamSheets by DiscussionRepository.studentExamSheets.collectAsState()
    val availableExams by DiscussionRepository.availableExamsFlow.collectAsState()

    var selectedExam by remember(availableExams) {
        mutableStateOf(availableExams.firstOrNull() ?: "Term 1")
    }
    var examMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(selectedExam, student.id) {
        DiscussionRepository.fetchStudentExamResultsFromBackend(student.id, selectedExam)
    }

    val isStaff = currentRole == AppRole.TEACHER || currentRole == AppRole.ADMIN
    val isExamApproved = remember(studentExamSheets, student.id, selectedExam) {
        val matching = studentExamSheets.find {
            (it.studentId == student.id || it.studentId == "stu-sahasra") && it.examName == selectedExam
        }
        matching?.isApproved ?: true
    }
    val targetClassId = if (isStaff) selectedClass.id else student.classId
    val targetClassTitle = if (isStaff) selectedClass.name else student.classTitle
    val activeClassSubjects = classSubjectsMap[targetClassId]
        ?: DiscussionRepository.getSubjectsForClass(targetClassId)

    // Strictly use ONLY the exam marks returned from the PostgreSQL database for this student & exam
    val results = resultsByExam[selectedExam].orEmpty()

    val totalObtained = results.sumOf { it.marksObtained }
    val totalMax = results.sumOf { it.maxMarks }
    val percentage = if (totalMax > 0) (totalObtained * 100.0) / totalMax else 0.0

    var showEnterMarksDialog by remember { mutableStateOf(false) }
    var showManageSubjectsDialog by remember { mutableStateOf(false) }
    var selectedSubjectForEntry by remember { mutableStateOf("Mathematics") }
    var marksInput by remember { mutableStateOf("95") }
    var maxMarksInput by remember { mutableStateOf("100") }
    var newSubjectInput by remember { mutableStateOf("") }

    if (showEnterMarksDialog) {
        Dialog(onDismissRequest = { showEnterMarksDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Update Subject Marks", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$selectedSubjectForEntry • $targetClassTitle",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = marksInput,
                            onValueChange = { marksInput = it },
                            label = { Text("Marks Obtained") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMarksInput,
                            onValueChange = { maxMarksInput = it },
                            label = { Text("Max Marks") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showEnterMarksDialog = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                val obt = marksInput.toIntOrNull() ?: 90
                                val max = maxMarksInput.toIntOrNull() ?: 100
                                DiscussionRepository.enterOrUpdateSubjectMarks(
                                    subject = selectedSubjectForEntry,
                                    examName = selectedExam,
                                    marksObtained = obt,
                                    maxMarks = max
                                )
                                showEnterMarksDialog = false
                                Toast.makeText(
                                    context,
                                    "Saved $selectedExam • $selectedSubjectForEntry: $obt / $max",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Save Marks", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showManageSubjectsDialog) {
        Dialog(onDismissRequest = { showManageSubjectsDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Manage Class Subjects",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = targetClassTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GenesisColors.Primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newSubjectInput,
                            onValueChange = { newSubjectInput = it },
                            label = { Text("Add Subject (e.g. Sanskrit, AI)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val clean = newSubjectInput.trim()
                                if (clean.isNotBlank()) {
                                    val added = DiscussionRepository.addSubjectToClass(targetClassId, clean)
                                    if (added) {
                                        newSubjectInput = ""
                                        Toast.makeText(context, "Added $clean to $targetClassTitle", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "$clean is already in this class", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Active Subjects (${activeClassSubjects.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    activeClassSubjects.forEach { subjectName ->
                        Surface(
                            color = Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = subjectName,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                IconButton(
                                    onClick = {
                                        if (activeClassSubjects.size > 1) {
                                            DiscussionRepository.removeSubjectFromClass(targetClassId, subjectName)
                                            Toast.makeText(context, "Removed $subjectName from $targetClassTitle", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "At least 1 subject is required", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove Subject",
                                        tint = GenesisColors.Emergency,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { showManageSubjectsDialog = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    val brand = LocalSchoolBrand.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        // Branded Top Bar matching all other pages
        SubScreenTopBar(title = "Exam Results", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                Text(
                    text = "${student.fullName} • $targetClassTitle",
                    fontSize = 13.sp,
                    color = GenesisColors.TextSecondary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            // Exam Selector Dropdown (Clean White Surface)
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        shadowElevation = 1.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { examMenuExpanded = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Selected Exam",
                                    fontSize = 12.sp,
                                    color = GenesisColors.TextSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = selectedExam,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.TextPrimary
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Select Exam",
                                tint = brand.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = examMenuExpanded,
                        onDismissRequest = { examMenuExpanded = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        availableExams.forEach { examTitle ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = examTitle,
                                        fontWeight = if (examTitle == selectedExam) FontWeight.Bold else FontWeight.Medium,
                                        color = if (examTitle == selectedExam) brand.primary else GenesisColors.TextPrimary
                                    )
                                },
                                trailingIcon = {
                                    if (examTitle == selectedExam) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = brand.primary, modifier = Modifier.size(18.dp))
                                    }
                                },
                                onClick = {
                                    selectedExam = examTitle
                                    examMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            if (!isStaff && !isExamApproved) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(Color(0xFFFEF3C7), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.HourglassTop, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(28.dp))
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Results Awaiting Approval",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "$selectedExam marks are being verified and will appear automatically once approved by your Class Teacher.",
                                fontSize = 13.sp,
                                color = GenesisColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // Hero Performance Card with user's results.jpg asset background
                item {
                    val brand = LocalSchoolBrand.current
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, brand.borderTint.copy(alpha = 0.45f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(brand.headerStart, brand.headerEnd)
                                    )
                                )
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.asset_results),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .alpha(0.18f)
                            )
                            Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = Color(0xFF163C6F),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = selectedExam,
                                            color = Color(0xFF93C5FD),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "%.1f%%".format(percentage),
                                        color = Color.White,
                                        fontSize = 44.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Total Marks: $totalObtained / $totalMax",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                // Trophy Illustration
                                Image(
                                    painter = painterResource(id = R.drawable.ic_exam_trophy),
                                    contentDescription = "Exam Trophy",
                                    modifier = Modifier
                                        .size(86.dp)
                                        .padding(start = 8.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Action Buttons: Download PDF & Share Status (Figma 9:66 & 9:62)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val reportLines = mutableListOf(
                                            "SUBJECT                          MARKS OBTAINED        PERCENTAGE",
                                            "-----------------------------------------------------------------"
                                        )
                                        results.forEach { r ->
                                            val paddedSub = r.subject.padEnd(32, ' ')
                                            val paddedScore = "${r.marksObtained} / ${r.maxMarks}".padEnd(21, ' ')
                                            val subPct = (r.marksObtained * 100) / r.maxMarks.coerceAtLeast(1)
                                            reportLines.add("$paddedSub $paddedScore $subPct%")
                                        }
                                        reportLines.add("-----------------------------------------------------------------")
                                        reportLines.add("TOTAL MARKS: $totalObtained / $totalMax      |      PERCENTAGE: ${"%.1f".format(percentage)}%")

                                        val saved = generateRoyalReportCardPdf(
                                            context = context,
                                            fileNameBase = "ReportCard_${student.studentCode}_${selectedExam.replace(" ", "_")}",
                                            schoolName = DiscussionRepository.activeSchool.value.name,
                                            examTitle = "$selectedExam Results",
                                            studentName = student.fullName,
                                            classAndSection = targetClassTitle,
                                            academicYear = "2026 – 2027",
                                            approvalStatus = "Approved & Published (Class Teacher)",
                                            subjectRows = results.map { Triple(it.subject, it.marksObtained, it.maxMarks) },
                                            totalObtained = totalObtained,
                                            totalMax = totalMax,
                                            percentage = percentage
                                        )
                                        if (saved != null) {
                                            Toast.makeText(context, "Report Card saved to Downloads/${saved.fileName}", Toast.LENGTH_LONG).show()
                                            openPdfUri(context, saved.openableUri)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download PDF", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }

                                Button(
                                    onClick = onOpenProudParentQr,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Status", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subject-Wise Marks",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Surface(
                            color = brand.softTint,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = if (isStaff) "Tap to Edit" else "${results.size} Subjects",
                                fontSize = 12.sp,
                                color = brand.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (results.isEmpty()) {
                    item {
                        EmptyStateIllustrationCard(
                            title = "No Exam Marks Published Yet",
                            subtitle = "No marks have been entered for ${student.fullName} in $selectedExam yet. They will appear here automatically once published.",
                            illustrationType = EmptyStateIllustrationType.ACHIEVEMENTS,
                            drawableRes = R.drawable.asset_results
                        )
                    }
                }

                items(results, key = { it.subject }) { item ->
                    val subPercent = (item.marksObtained * 100) / item.maxMarks.coerceAtLeast(1)
                    val badgeColor = when {
                        subPercent >= 90 -> Color(0xFFD97706) // Amber
                        subPercent >= 80 -> Color(0xFF16A34A) // Emerald
                        subPercent >= 70 -> Color(0xFF2563EB) // Blue
                        else -> Color(0xFF64748B)
                    }
                    val iconRes = when {
                        item.subject.contains("telugu", ignoreCase = true) -> R.drawable.ic_sub_telugu
                        item.subject.contains("hindi", ignoreCase = true) -> R.drawable.ic_sub_hindi
                        item.subject.contains("math", ignoreCase = true) -> R.drawable.ic_sub_math
                        item.subject.contains("physic", ignoreCase = true) -> R.drawable.ic_sub_physics
                        item.subject.contains("chem", ignoreCase = true) -> R.drawable.ic_sub_chemistry
                        item.subject.contains("bio", ignoreCase = true) -> R.drawable.ic_sub_biology
                        item.subject.contains("eng", ignoreCase = true) -> R.drawable.ic_sub_english
                        item.subject.contains("soc", ignoreCase = true) || item.subject.contains("hist", ignoreCase = true) -> R.drawable.ic_sub_social
                        item.subject.contains("sci", ignoreCase = true) -> R.drawable.ic_sub_science
                        else -> R.drawable.ic_sub_math
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clickable(enabled = isStaff) {
                                selectedSubjectForEntry = item.subject
                                marksInput = item.marksObtained.toString()
                                maxMarksInput = item.maxMarks.toString()
                                showEnterMarksDialog = true
                            }
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Subject Icon Box
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(brand.softTint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = iconRes),
                                        contentDescription = item.subject,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                // Subject Name & Score
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.subject,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${item.marksObtained} / ${item.maxMarks}",
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }

                                // Percentage Pill Badge
                                Surface(
                                    color = badgeColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "$subPercent%",
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Progress Bar
                            LinearProgressIndicator(
                                progress = { (item.marksObtained / item.maxMarks.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = badgeColor,
                                trackColor = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 3. DIGITAL STUDENT ID CARD & EMERGENCY PARENT CALL PASS
// ============================================================================

@Composable
fun DigitalStudentIdCardScreen(
    student: StudentProfile,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val brand = LocalSchoolBrand.current
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()

    // 100% local phone storage for optional student ID & Home profile photo (zero API / zero cloud storage)
    val localPhotoFile = remember(student.id, student.studentCode) {
        getLocalStudentPhotoFile(context, student)
    }
    val avatarVersion by DiscussionRepository.localAvatarVersion.collectAsState()
    var showPhotoOptionsDialog by remember { mutableStateOf(false) }

    val localBitmap = remember(localPhotoFile.absolutePath, avatarVersion) {
        if (localPhotoFile.exists() && localPhotoFile.length() > 0L) {
            runCatching { android.graphics.BitmapFactory.decodeFile(localPhotoFile.absolutePath) }.getOrNull()
        } else null
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: android.graphics.Bitmap? ->
        if (bmp != null) {
            runCatching {
                localPhotoFile.outputStream().use { out ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
                DiscussionRepository.notifyLocalAvatarChanged()
                Toast.makeText(context, "Photo captured & saved on this device", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not save camera photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    localPhotoFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                DiscussionRepository.notifyLocalAvatarChanged()
                Toast.makeText(context, "Photo saved on this device", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not load selected photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showPhotoOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoOptionsDialog = false },
            title = { Text("Student Profile Photo", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Saved only in your phone's local storage (used for both Digital ID and Home profile — no cloud upload).",
                        fontSize = 12.5.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Button(
                        onClick = {
                            showPhotoOptionsDialog = false
                            cameraLauncher.launch(null)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = brand.headerStart),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Take Photo (Camera)", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            showPhotoOptionsDialog = false
                            photoPickerLauncher.launch("image/*")
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = brand.headerStart, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Choose from Gallery", color = brand.headerStart, fontWeight = FontWeight.Bold)
                    }
                    if (localBitmap != null) {
                        OutlinedButton(
                            onClick = {
                                if (rotateLocalPhotoFile90(localPhotoFile)) {
                                    DiscussionRepository.notifyLocalAvatarChanged()
                                    Toast.makeText(context, "Photo rotated 90°", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GenesisColors.Primary),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(Icons.Rounded.RotateRight, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Rotate Photo 90°", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                showPhotoOptionsDialog = false
                                runCatching { if (localPhotoFile.exists()) localPhotoFile.delete() }
                                DiscussionRepository.notifyLocalAvatarChanged()
                                Toast.makeText(context, "Photo removed", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Remove Photo", color = GenesisColors.Emergency, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoOptionsDialog = false }) {
                    Text("Cancel", color = GenesisColors.TextSecondary)
                }
            }
        )
    }

    val schoolDisplayName = activeSchool.name.ifBlank { "SCHOOL CAMPUS" }.uppercase()
    val studentDisplayName = student.fullName.ifBlank { student.firstName.ifBlank { "Student" } }
    val classDisplay = student.classTitle.ifBlank {
        listOf(student.className, student.section).filter { it.isNotBlank() }.joinToString(" - ")
    }
    val statusDisplay = when (student.verificationStatus.uppercase()) {
        "PENDING" -> "Pending Verification"
        "BLOCKED" -> "Restricted"
        else -> "Verified & Active"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Digital Student ID & Gate Pass", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    // School-branded premium gradient ID header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(brand.headerStart, brand.headerEnd)
                                )
                            )
                            .padding(top = 14.dp, bottom = 22.dp, start = 20.dp, end = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Subtle ID lanyard slot indicator
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(5.dp)
                                    .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = schoolDisplayName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "OFFICIAL STUDENT IDENTITY CARD • AY 2026-27",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            // Local-only circular profile avatar (default: standard grey person silhouette)
                            Box(
                                modifier = Modifier
                                    .size(98.dp)
                                    .clickable { showPhotoOptionsDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(94.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE2E8F0))
                                        .border(3.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (localBitmap != null) {
                                        Image(
                                            bitmap = localBitmap.asImageBitmap(),
                                            contentDescription = studentDisplayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = "Default Profile Avatar",
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(56.dp)
                                        )
                                    }
                                }
                                // Small camera badge to add/edit local photo
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(1.5.dp, brand.headerStart, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = "Add Photo",
                                        tint = brand.headerStart,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (localBitmap == null) "Tap photo to add (saved on device)" else "Tap photo to change",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.5.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = studentDisplayName,
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = "$classDisplay  •  ID #${student.studentCode}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Clean ID details body (No Bus Route, No Call Button, Display Only)
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IdDetailIconRow(
                            icon = Icons.Rounded.VerifiedUser,
                            iconTint = GenesisColors.Success,
                            label = "Classroom Status",
                            value = statusDisplay
                        )
                        if (student.parentPhone.isNotBlank()) {
                            HorizontalDivider(color = GenesisColors.Border)
                            IdDetailIconRow(
                                icon = Icons.Rounded.Phone,
                                iconTint = brand.headerStart,
                                label = "Parent / Emergency Contact",
                                value = student.parentPhone
                            )
                        }
                        if (student.parentEmail.isNotBlank()) {
                            HorizontalDivider(color = GenesisColors.Border)
                            IdDetailIconRow(
                                icon = Icons.Rounded.Email,
                                iconTint = brand.headerStart,
                                label = "Parent Email",
                                value = student.parentEmail
                            )
                        }
                        if (student.address.isNotBlank()) {
                            HorizontalDivider(color = GenesisColors.Border)
                            IdDetailIconRow(
                                icon = Icons.Rounded.Home,
                                iconTint = brand.headerStart,
                                label = "Residential Address",
                                value = student.address
                            )
                        }
                    }

                    // Clean footer strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF8FAFC))
                            .padding(vertical = 10.dp, horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Official Digital Gate Pass • ${activeSchool.schoolCode.ifBlank { schoolDisplayName }}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GenesisColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdDetailIconRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(iconTint.copy(alpha = 0.1f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, fontSize = 14.5.sp, color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ============================================================================
// 4. ASSIGNMENTS & PROJECTS (DEADLINE INDICATOR, ATTACHMENTS & TEACHER CONTROLS)
// ============================================================================

private fun calculateDeadlineIndicator(deadlineIso: String, dueText: String): Pair<String, Color> {
    try {
        val parts = deadlineIso.split("-")
        if (parts.size == 3) {
            val targetCal = java.util.Calendar.getInstance()
            targetCal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 23, 59, 59)
            val nowCal = java.util.Calendar.getInstance()
            val diffMs = targetCal.timeInMillis - nowCal.timeInMillis
            val diffDays = (diffMs / (1000 * 60 * 60 * 24)).toInt()
            return when {
                diffDays < 0 -> Pair("❌ Overdue", Color(0xFFDC2626))
                diffDays == 0 -> Pair("🚨 Due Today", Color(0xFFEA580C))
                diffDays == 1 -> Pair("⏳ Due Tomorrow", Color(0xFFD97706))
                else -> Pair("⏳ $diffDays days left", Color(0xFF2563EB))
            }
        }
    } catch (_: Exception) {}
    return if (dueText.contains("Tomorrow", ignoreCase = true)) {
        Pair("⏳ Due Tomorrow", Color(0xFFD97706))
    } else if (dueText.contains("Today", ignoreCase = true)) {
        Pair("🚨 Due Today", Color(0xFFEA580C))
    } else {
        Pair("⏳ $dueText", Color(0xFF2563EB))
    }
}

@Composable
fun AssignmentsAndProjectsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val homeworkList by DiscussionRepository.homeworkList.collectAsState()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()

    val isTeacherOrAdmin = currentRole == AppRole.TEACHER || currentRole == AppRole.ADMIN
    var selectedTab by remember { mutableStateOf("All") } // "All", "Assignments", "Projects"
    var selectedClassFilter by remember {
        mutableStateOf(selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").substringBefore("-").trim() })
    }
    var selectedSectionFilter by remember {
        mutableStateOf(selectedClass.section.ifBlank { selectedClass.name.substringAfter("Section", "A").trim() })
    }
    var currentClassFilter by remember(selectedClass.id, activeStudent.classId, isTeacherOrAdmin) {
        mutableStateOf(if (isTeacherOrAdmin) selectedClass.id else activeStudent.classId.ifBlank { selectedClass.id })
    }
    val effectiveClassId = if (isTeacherOrAdmin) currentClassFilter else activeStudent.classId.ifBlank { selectedClass.id }
    val matchingClassIds = remember(isTeacherOrAdmin, availableClasses, selectedClassFilter, selectedSectionFilter, effectiveClassId) {
        if (!isTeacherOrAdmin) {
            setOf(effectiveClassId.lowercase())
        } else {
            resolveMatchingClasses(availableClasses, selectedClassFilter, selectedSectionFilter)
                .map { it.id.lowercase() }
                .toSet()
                .ifEmpty { setOf(effectiveClassId.lowercase()) }
        }
    }

    LaunchedEffect(effectiveClassId) {
        DiscussionRepository.fetchClassSubjectsFromBackend(effectiveClassId, forceRefresh = true)
    }

    // Dialog states
    var showAddDialog by remember { mutableStateOf(false) }
    var showModifyDialog by remember { mutableStateOf<HomeworkItem?>(null) }
    var showDeadlineDialog by remember { mutableStateOf<HomeworkItem?>(null) }
    var showDeleteDialog by remember { mutableStateOf<HomeworkItem?>(null) }
    var deleteConfirmInput by remember { mutableStateOf("") }

    // Filtered items
    val filteredList = remember(homeworkList, matchingClassIds, selectedTab) {
        homeworkList.filter { item ->
            val matchClass = item.classId.lowercase() in matchingClassIds || item.classId.isBlank()
            val matchTab = when (selectedTab) {
                "Assignments" -> item.projectType.equals("Assignment", ignoreCase = true)
                "Projects" -> item.projectType.equals("Project", ignoreCase = true)
                else -> true
            }
            matchClass && matchTab
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Assignments & Projects", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Class Selector & Tabs Header
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        val currentClassObj = availableClasses.find { it.id.equals(effectiveClassId, ignoreCase = true) }
                            ?: selectedClass
                        val studentClassLabel = activeStudent.classTitle.ifBlank { currentClassObj.name }
                        if (isTeacherOrAdmin) {
                            ClassSectionDropdownButton(
                                selectedClass = currentClassObj,
                                availableClasses = availableClasses,
                                onClassSelected = { opt ->
                                    currentClassFilter = opt.id
                                },
                                label = "Select Class & Section",
                                allowClassManagement = false,
                                allowAllOptions = true,
                                selectedClassFilter = selectedClassFilter,
                                selectedSectionFilter = selectedSectionFilter,
                                onFilterChanged = { clsName, secName, matched ->
                                    selectedClassFilter = clsName
                                    selectedSectionFilter = secName
                                    if (matched != null) currentClassFilter = matched.id
                                }
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Class & Section:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.TextSecondary
                                )
                                Surface(
                                    color = GenesisColors.LightBlue,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = studentClassLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.Primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Filter Tabs: All, Assignments, Projects
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("All", "Assignments", "Projects").forEach { tab ->
                                val selected = selectedTab == tab
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    label = { Text(tab, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GenesisColors.Primary,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color(0xFFF8FAFC),
                                        labelColor = GenesisColors.TextSecondary
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border)
                                )
                            }
                        }
                    }
                }
            }

            // Teacher Action: Add Assignment / Project
            if (isTeacherOrAdmin) {
                item {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add New Assignment / Project", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            // Items List
            if (filteredList.isEmpty()) {
                item {
                    EmptyStateIllustrationCard(
                        title = "No $selectedTab Scheduled",
                        subtitle = "No pending items for this class. Everything is up-to-date!",
                        illustrationType = EmptyStateIllustrationType.HOMEWORK,
                        drawableRes = R.drawable.asset_homeworks,
                        actionLabel = if (isTeacherOrAdmin) "Add New Assignment" else null,
                        onAction = if (isTeacherOrAdmin) ({ showAddDialog = true }) else null
                    )
                }
            } else {
                items(filteredList, key = { it.id }) { item ->
                    val (indicatorText, indicatorColor) = calculateDeadlineIndicator(item.deadlineDateIso, item.dueText)
                    val submissionPct = if (item.totalStudents > 0) (item.submittedCount * 100) / item.totalStudents else 0

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Top Row: Subject chip, Type badge, Deadline indicator
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = Color(0xFFEFF6FF),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = item.subject,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenesisColors.Primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    val isProject = item.projectType.equals("Project", ignoreCase = true)
                                    Surface(
                                        color = if (isProject) Color(0xFFFCE7F3) else Color(0xFFEDE9FE),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = item.projectType,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isProject) Color(0xFFBE185D) else Color(0xFF6D28D9),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Deadline Indicator Chip
                                Surface(
                                    color = indicatorColor.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, indicatorColor.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = indicatorText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = indicatorColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Title & Description
                            Text(
                                text = item.title,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            if (item.instructions.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.instructions,
                                    fontSize = 13.sp,
                                    color = GenesisColors.TextSecondary,
                                    lineHeight = 18.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Due Date Text & Max Marks
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(item.dueText, fontSize = 12.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
                                }
                                Text("Max Marks: ${item.maxMarks}", fontSize = 12.sp, color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            }

                            // Attached Document Section
                            if (!item.attachedDocName.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Default.PictureAsPdf,
                                                contentDescription = null,
                                                tint = Color(0xFFDC2626),
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = item.attachedDocName ?: "Assignment.pdf",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = GenesisColors.TextPrimary,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = item.attachedDocSize ?: "1.2 MB",
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                Toast.makeText(context, "Opening ${item.attachedDocName}...", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("View", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Submission Status Progress Bar
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Submissions: ${item.submittedCount}/${item.totalStudents} students",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Text(
                                        text = "$submissionPct%",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.Primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { submissionPct / 100f },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = GenesisColors.Primary,
                                    trackColor = Color(0xFFE2E8F0)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Bottom Actions Row
                            if (isTeacherOrAdmin) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { showDeadlineDialog = item },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Deadline", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showModifyDialog = item },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            deleteConfirmInput = ""
                                            showDeleteDialog = item
                                        },
                                        modifier = Modifier.height(38.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, GenesisColors.Emergency.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.Emergency),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Delete", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            } else {
                                if (item.isCompleted) {
                                    Surface(
                                        color = Color(0xFFDCFCE7),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GenesisColors.Success, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Assignment Submitted Successfully", color = GenesisColors.Success, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            DiscussionRepository.submitStudentHomework(item.id)
                                            Toast.makeText(context, "Submitted ${item.title}!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.fillMaxWidth().height(42.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                                    ) {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Submit Assignment", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Strict "Type DELETE" Confirmation Popup before deleting an Assignment or Project
    showDeleteDialog?.let { targetItem ->
        val isDeleteConfirmed = deleteConfirmInput.trim().equals("delete", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = null
                deleteConfirmInput = ""
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFFFEE2E2), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = GenesisColors.Emergency)
                }
            },
            title = {
                Text(
                    text = "Delete ${targetItem.projectType.ifBlank { "Assignment" }}?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.Emergency
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "You are about to permanently delete \"${targetItem.title}\".",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = "Type DELETE below to confirm:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextPrimary
                    )
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        placeholder = { Text("Type DELETE") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        DiscussionRepository.deleteHomework(targetItem.id)
                        Toast.makeText(context, "Deleted \"${targetItem.title}\"", Toast.LENGTH_SHORT).show()
                        showDeleteDialog = null
                        deleteConfirmInput = ""
                    },
                    enabled = isDeleteConfirmed,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GenesisColors.Emergency,
                        disabledContainerColor = Color(0xFFFCA5A5)
                    )
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showDeleteDialog = null
                        deleteConfirmInput = ""
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    // Dialog: Modify Deadline Date
    showDeadlineDialog?.let { targetItem ->
        var deadlineInput by remember { mutableStateOf(targetItem.deadlineDateIso) }
        var dueTextInput by remember { mutableStateOf(targetItem.dueText) }

        Dialog(onDismissRequest = { showDeadlineDialog = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Modify Deadline Date", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(targetItem.title, fontSize = 13.sp, color = GenesisColors.TextSecondary, maxLines = 1)
                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Quick Extension:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("+2 Days", "2026-10-22", "Due 22 Oct 2026, 08:30 AM"),
                            Triple("+5 Days", "2026-10-25", "Due 25 Oct 2026, 08:30 AM"),
                            Triple("+1 Week", "2026-10-27", "Due 27 Oct 2026, 08:30 AM")
                        ).forEach { (label, iso, dueStr) ->
                            OutlinedButton(
                                onClick = {
                                    deadlineInput = iso
                                    dueTextInput = dueStr
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deadlineInput,
                        onValueChange = { deadlineInput = it },
                        label = { Text("Deadline ISO Date (YYYY-MM-DD)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dueTextInput,
                        onValueChange = { dueTextInput = it },
                        label = { Text("Display Due Text") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showDeadlineDialog = null }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                DiscussionRepository.modifyHomeworkDeadline(targetItem.id, deadlineInput.trim(), dueTextInput.trim())
                                Toast.makeText(context, "Deadline updated!", Toast.LENGTH_SHORT).show()
                                showDeadlineDialog = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Save Deadline", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Dialog: Add / Modify Assignment or Project
    val editingItem = showModifyDialog
    if (showAddDialog || editingItem != null) {
        var title by remember { mutableStateOf(editingItem?.title ?: "") }
        var subject by remember { mutableStateOf(editingItem?.subject ?: "Mathematics") }
        var projectType by remember { mutableStateOf(editingItem?.projectType ?: "Assignment") }
        var deadlineIso by remember { mutableStateOf(editingItem?.deadlineDateIso ?: "2026-10-25") }
        var dueText by remember { mutableStateOf(editingItem?.dueText ?: "Due 25 Oct 2026, 08:30 AM") }
        var instructions by remember { mutableStateOf(editingItem?.instructions ?: "") }
        var maxMarksStr by remember { mutableStateOf((editingItem?.maxMarks ?: 20).toString()) }
        var attachedDocName by remember { mutableStateOf(editingItem?.attachedDocName ?: "") }
        var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }
        var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
        var showConfirmAssign by remember { mutableStateOf(false) }

        val pdfPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                selectedPdfUri = uri
                attachedDocName = uri.lastPathSegment?.substringAfterLast("/") ?: "Assignment.pdf"
            }
        }
        val multiImagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            if (uris.isNotEmpty()) {
                selectedImageUris = (selectedImageUris + uris).distinct().take(6)
                if (attachedDocName.isBlank()) {
                    attachedDocName = "${selectedImageUris.size} attached photo(s)"
                }
            }
        }
        val openEndDatePicker = {
            val parts = deadlineIso.split("-")
            val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
            val m = (parts.getOrNull(1)?.toIntOrNull() ?: 11) - 1
            val d = parts.getOrNull(2)?.toIntOrNull() ?: 28
            android.app.DatePickerDialog(context, { _, year, month, dayOfMonth ->
                val iso = String.format("%04d-%02d-%02d", year, month + 1, dayOfMonth)
                deadlineIso = iso
                dueText = "Due $iso"
            }, y, m, d).show()
        }

        if (showConfirmAssign) {
            AlertDialog(
                onDismissRequest = { showConfirmAssign = false },
                title = { Text("Publish Assignment?", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary) },
                text = {
                    Text(
                        "Publish \"${title.trim()}\" (Max Marks: ${maxMarksStr.ifBlank { "20" }}, End Date: $deadlineIso) to students?",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showConfirmAssign = false
                            val maxM = maxMarksStr.toIntOrNull() ?: 20
                            val summaryDoc = buildString {
                                if (selectedPdfUri != null) append(attachedDocName.ifBlank { "Assignment.pdf" })
                                if (selectedImageUris.isNotEmpty()) {
                                    if (isNotEmpty()) append(" + ")
                                    append("${selectedImageUris.size} Photo(s)")
                                }
                                if (isEmpty() && attachedDocName.isNotBlank()) append(attachedDocName.trim())
                            }.ifBlank { null }
                            val newItem = HomeworkItem(
                                id = editingItem?.id ?: "hw-${System.currentTimeMillis()}",
                                classId = currentClassFilter,
                                subject = subject.trim(),
                                title = title.trim(),
                                dueText = dueText.trim().ifBlank { "Due $deadlineIso" },
                                status = "Pending",
                                instructions = instructions.trim(),
                                maxMarks = maxM,
                                deadlineDateIso = deadlineIso.trim(),
                                totalStudents = editingItem?.totalStudents ?: 40,
                                submittedCount = editingItem?.submittedCount ?: 0,
                                attachedDocName = summaryDoc,
                                attachedDocSize = if (selectedPdfUri != null || selectedImageUris.isNotEmpty()) "Attached" else null,
                                projectType = projectType
                            )
                            val primaryLocalUri = selectedPdfUri?.toString() ?: selectedImageUris.firstOrNull()?.toString()
                            DiscussionRepository.addOrUpdateHomework(newItem, primaryLocalUri)
                            Toast.makeText(context, if (editingItem != null) "Assignment updated!" else "Assignment published!", Toast.LENGTH_SHORT).show()
                            showAddDialog = false
                            showModifyDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Confirm & Publish", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirmAssign = false }) {
                        Text("Check Again", color = GenesisColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        BackHandler {
            showAddDialog = false
            showModifyDialog = null
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(GenesisColors.Background)
        ) {
            SubScreenTopBar(
                title = if (editingItem != null) "Edit Assignment" else "New Assignment / Project",
                onBack = {
                    showAddDialog = false
                    showModifyDialog = null
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                    // Card 1: Type & Title
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("1. Type & Title", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf("Assignment", "Project").forEach { type ->
                                    val sel = projectType == type
                                    Surface(
                                        color = if (sel) GenesisColors.Primary else Color(0xFFF8FAFC),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, if (sel) GenesisColors.Primary else GenesisColors.Border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clickable { projectType = type }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = type,
                                                color = if (sel) Color.White else GenesisColors.TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("Title *") },
                                placeholder = { Text("e.g. Chapter 4 Practice Sheet") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Card 2: Subject
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("2. Subject", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                            val assignmentClassSubjects = classSubjectsMap[currentClassFilter]
                                ?.takeIf { it.isNotEmpty() }
                                ?: DiscussionRepository.getSubjectsForClass(currentClassFilter)
                            if (assignmentClassSubjects.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    assignmentClassSubjects.forEach { subj ->
                                        val isPicked = subject.equals(subj, ignoreCase = true)
                                        Surface(
                                            color = if (isPicked) GenesisColors.Primary else Color(0xFFF1F5F9),
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, if (isPicked) GenesisColors.Primary else GenesisColors.Border),
                                            modifier = Modifier.clickable { subject = subj }
                                        ) {
                                            Text(
                                                text = subj,
                                                fontSize = 12.sp,
                                                fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isPicked) Color.White else GenesisColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = subject,
                                onValueChange = { subject = it },
                                label = { Text("Subject Name") },
                                placeholder = { Text("e.g. Mathematics, Physics") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Card 3: Due Date & Max Marks
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("3. Due Date & Marks", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { openEndDatePicker() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(56.dp)
                                ) {
                                    Icon(Icons.Default.CalendarToday, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.Start) {
                                        Text("End Date", fontSize = 10.5.sp, color = GenesisColors.TextSecondary)
                                        Text(deadlineIso, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, maxLines = 1)
                                    }
                                }
                                OutlinedTextField(
                                    value = maxMarksStr,
                                    onValueChange = { maxMarksStr = it.filter { ch -> ch.isDigit() }.take(3) },
                                    label = { Text("Max Marks") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.9f)
                                )
                            }
                        }
                    }

                    // Card 4: Attachments & Instructions
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("4. Attachments & Instructions", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pdfPickerLauncher.launch("application/pdf") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = GenesisColors.Emergency, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Upload PDF", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { multiImagePickerLauncher.launch("image/*") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Photos", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, maxLines = 1)
                                }
                            }

                            if (selectedPdfUri != null || selectedImageUris.isNotEmpty()) {
                                Surface(
                                    color = Color(0xFFEFF6FF),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = buildString {
                                                if (selectedPdfUri != null) append("PDF: $attachedDocName")
                                                if (selectedImageUris.isNotEmpty()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append("${selectedImageUris.size} photo(s) selected")
                                                }
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GenesisColors.Primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                selectedPdfUri = null
                                                selectedImageUris = emptyList()
                                                attachedDocName = ""
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text("Clear", fontSize = 12.sp, color = GenesisColors.Emergency, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = instructions,
                                onValueChange = { instructions = it },
                                label = { Text("Instructions / Details") },
                                placeholder = { Text("Add clear instructions or submission notes for students...") },
                                minLines = 4,
                                maxLines = 7,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Always-visible bottom action bar pinned cleanly above the app bottom nav
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showAddDialog = false
                                showModifyDialog = null
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(50.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Button(
                            onClick = {
                                if (title.isBlank()) {
                                    Toast.makeText(context, "Please enter a title", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                showConfirmAssign = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                            modifier = Modifier
                                .weight(1.65f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (editingItem != null) "Update Assignment" else "Publish Assignment",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 4B. EXAMINATION SCHEDULE (DATES, SUBJECTS, SYLLABUS & PREPARATION TIPS)
// ============================================================================

@Composable
fun ExaminationScheduleScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val examSchedules by DiscussionRepository.examSchedules.collectAsState()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()

    val isTeacherOrAdmin = currentRole == AppRole.TEACHER || currentRole == AppRole.ADMIN
    var selectedExamName by remember { mutableStateOf("Half-Yearly Exam") }
    var selectedClassFilter by remember {
        mutableStateOf(selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").substringBefore("-").trim() })
    }
    var selectedSectionFilter by remember {
        mutableStateOf(selectedClass.section.ifBlank { selectedClass.name.substringAfter("Section", "A").trim() })
    }
    var currentClassFilter by remember(selectedClass.id, activeStudent.classId, isTeacherOrAdmin) {
        mutableStateOf(if (isTeacherOrAdmin) selectedClass.id else activeStudent.classId.ifBlank { selectedClass.id })
    }
    val effectiveClassId = if (isTeacherOrAdmin) currentClassFilter else activeStudent.classId.ifBlank { selectedClass.id }
    val matchingClassIds = remember(isTeacherOrAdmin, availableClasses, selectedClassFilter, selectedSectionFilter, effectiveClassId) {
        if (!isTeacherOrAdmin) {
            setOf(effectiveClassId.lowercase())
        } else {
            resolveMatchingClasses(availableClasses, selectedClassFilter, selectedSectionFilter)
                .map { it.id.lowercase() }
                .toSet()
                .ifEmpty { setOf(effectiveClassId.lowercase()) }
        }
    }

    // Dialog states
    var showAddExamDialog by remember { mutableStateOf(false) }
    var showModifyExamDialog by remember { mutableStateOf<ExamScheduleItem?>(null) }

    // Available exams
    val examNames = remember(examSchedules) {
        val list = examSchedules.map { it.examName }.distinct()
        if (list.isEmpty()) listOf("Half-Yearly Exam", "Final Annual Exam", "Unit Test 1") else list
    }

    val filteredSchedules = remember(examSchedules, matchingClassIds, selectedExamName) {
        examSchedules.filter {
            it.classId.lowercase() in matchingClassIds &&
            it.examName.equals(selectedExamName, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Examination Schedule", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Controls: Class Selector & Exam Filter
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        val currentClassObj = availableClasses.find { it.id.equals(effectiveClassId, ignoreCase = true) }
                            ?: selectedClass
                        val studentClassLabel = activeStudent.classTitle.ifBlank { currentClassObj.name }
                        if (isTeacherOrAdmin) {
                            ClassSectionDropdownButton(
                                selectedClass = currentClassObj,
                                availableClasses = availableClasses,
                                onClassSelected = { opt ->
                                    currentClassFilter = opt.id
                                },
                                label = "Select Class & Section",
                                allowClassManagement = false,
                                allowAllOptions = true,
                                selectedClassFilter = selectedClassFilter,
                                selectedSectionFilter = selectedSectionFilter,
                                onFilterChanged = { clsName, secName, matched ->
                                    selectedClassFilter = clsName
                                    selectedSectionFilter = secName
                                    if (matched != null) currentClassFilter = matched.id
                                }
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Class & Section:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.TextSecondary
                                )
                                Surface(
                                    color = GenesisColors.LightBlue,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = studentClassLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.Primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Exam Name Chips
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            examNames.forEach { name ->
                                val selected = selectedExamName == name
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedExamName = name },
                                    label = { Text(name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GenesisColors.Primary,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color(0xFFF8FAFC),
                                        labelColor = GenesisColors.TextSecondary
                                    ),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border)
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons: Teacher Add Exam + Download Date Sheet
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTeacherOrAdmin) {
                        Button(
                            onClick = { showAddExamDialog = true },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Exam Date", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            Toast.makeText(context, "Downloading $selectedExamName Date Sheet (PDF)...", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // Schedules List
            if (filteredSchedules.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.EventBusy, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("No Schedule for $selectedExamName", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                if (isTeacherOrAdmin) "Tap 'Add Exam Date' above to set exam dates, syllabus, and preparation guides for this class."
                                else "Exam schedule has not been published yet. Please check back later.",
                                color = GenesisColors.TextSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredSchedules, key = { it.id }) { schedule ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Top Row: Date Badge + Subject and Timing
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Date Pill
                                Surface(
                                    color = GenesisColors.Primary.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.3f)),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    val dateParts = schedule.dateText.split(" ")
                                    val day = if (dateParts.isNotEmpty()) dateParts[0] else "24"
                                    val month = if (dateParts.size > 1) dateParts[1].uppercase() else "OCT"
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(day, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                                        Text(month, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = schedule.subject,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenesisColors.TextPrimary
                                        )
                                        Surface(
                                            color = Color(0xFFF1F5F9),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${schedule.maxMarks} Marks",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GenesisColors.TextPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("⏰ ${schedule.timeSlot}", fontSize = 12.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
                                        Text("📍 ${schedule.roomNo}", fontSize = 12.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Syllabus Section
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Examination Syllabus:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = schedule.syllabus,
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextPrimary,
                                        lineHeight = 18.sp
                                    )
                                }
                            }

                            // Preparation Tips & Schedule
                            if (schedule.preparationTips.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFFDE68A)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Preparation Schedule & Strategy:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = schedule.preparationTips,
                                            fontSize = 12.sp,
                                            color = Color(0xFF78350F),
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }

                            // Teacher Modify Action
                            if (isTeacherOrAdmin) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = { showModifyExamDialog = schedule },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Modify Schedule", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            DiscussionRepository.deleteExamSchedule(schedule.id)
                                            Toast.makeText(context, "Deleted ${schedule.subject} schedule", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Add / Modify Exam Schedule
    val editingExam = showModifyExamDialog
    if (showAddExamDialog || editingExam != null) {
        var examName by remember { mutableStateOf(editingExam?.examName ?: selectedExamName) }
        var subject by remember { mutableStateOf(editingExam?.subject ?: "Mathematics") }
        var dateText by remember { mutableStateOf(editingExam?.dateText ?: "28 Oct 2026") }
        var dateIso by remember { mutableStateOf(editingExam?.dateIso ?: "2026-10-28") }
        var timeSlot by remember { mutableStateOf(editingExam?.timeSlot ?: "09:30 AM – 12:30 PM") }
        var roomNo by remember { mutableStateOf(editingExam?.roomNo ?: "Hall 3A") }
        var syllabus by remember { mutableStateOf(editingExam?.syllabus ?: "") }
        var prepTips by remember { mutableStateOf(editingExam?.preparationTips ?: "") }
        var maxMarksStr by remember { mutableStateOf((editingExam?.maxMarks ?: 80).toString()) }

        Dialog(onDismissRequest = {
            showAddExamDialog = false
            showModifyExamDialog = null
        }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = if (editingExam != null) "Modify Exam Schedule" else "Add Exam Schedule",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = examName,
                        onValueChange = { examName = it },
                        label = { Text("Exam Name (e.g. Half-Yearly Exam)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it },
                            label = { Text("Date (e.g. 28 Oct 2026)") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMarksStr,
                            onValueChange = { maxMarksStr = it },
                            label = { Text("Max Marks") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = timeSlot,
                            onValueChange = { timeSlot = it },
                            label = { Text("Time Slot") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = roomNo,
                            onValueChange = { roomNo = it },
                            label = { Text("Hall / Room") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = syllabus,
                        onValueChange = { syllabus = it },
                        label = { Text("Syllabus Breakdown") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = prepTips,
                        onValueChange = { prepTips = it },
                        label = { Text("Preparation Tips & Revision Strategy") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            showAddExamDialog = false
                            showModifyExamDialog = null
                        }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (subject.isBlank()) {
                                    Toast.makeText(context, "Please enter subject name", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val maxM = maxMarksStr.toIntOrNull() ?: 80
                                val newItem = ExamScheduleItem(
                                    id = editingExam?.id ?: "es-${System.currentTimeMillis()}",
                                    classId = currentClassFilter,
                                    examName = examName.trim(),
                                    subject = subject.trim(),
                                    dateText = dateText.trim(),
                                    dateIso = dateIso.trim(),
                                    timeSlot = timeSlot.trim(),
                                    roomNo = roomNo.trim(),
                                    syllabus = syllabus.trim(),
                                    preparationTips = prepTips.trim(),
                                    maxMarks = maxM
                                )
                                DiscussionRepository.addOrUpdateExamSchedule(newItem)
                                Toast.makeText(context, if (editingExam != null) "Exam schedule updated!" else "Exam schedule added!", Toast.LENGTH_SHORT).show()
                                showAddExamDialog = false
                                showModifyExamDialog = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text(if (editingExam != null) "Update" else "Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// PracticeTestsScreen moved to PracticeTestsScreen.kt

@Composable
fun OnlinePracticeQuizScreen(
    onBack: () -> Unit,
    onOpenChatGPT: (String?, Uri?) -> Unit = { _, _ -> }
) {
    PracticeTestsScreen(onBack = onBack, onOpenChatGPT = onOpenChatGPT)
}

// ============================================================================
// 5. ACADEMIC CALENDAR, GREEN HOLIDAYS & TEACHER/ADMIN HOLIDAY MANAGER
// ============================================================================

@Composable
fun AcademicCalendarScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val allHolidays by DiscussionRepository.schoolHolidays.collectAsState()
    val classOptions by DiscussionRepository.classOptionsFlow.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val events = DiscussionRepository.academicCalendarEvents

    val isStaff = currentRole == AppRole.TEACHER || currentRole == AppRole.ADMIN

    // Month & Year Dropdown state (supports years up to 2030)
    val todayDate = remember { LocalDate.now() }
    val yearOptions = remember { (2025..2030).toList() }
    val monthNames = remember {
        listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    }
    var selectedYear by remember { mutableIntStateOf(todayDate.year.coerceIn(2025, 2030)) }
    var selectedMonthNum by remember { mutableIntStateOf(todayDate.monthValue) }
    val activeMonth = remember(selectedYear, selectedMonthNum) { YearMonth.of(selectedYear, selectedMonthNum) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var showDeclareHolidayDialog by remember { mutableStateOf(false) }
    var showAllYearHolidaysDialog by remember { mutableStateOf(false) }
    var monthDropdownOpen by remember { mutableStateOf(false) }
    var yearDropdownOpen by remember { mutableStateOf(false) }

    // Holidays visible on the calendar:
    val visibleHolidays = remember(allHolidays, isStaff, activeStudent.classId, activeStudent.className) {
        if (isStaff) {
            allHolidays
        } else {
            allHolidays.filter {
                DiscussionRepository.isHolidayForStudentOrClass(
                    holiday = it,
                    classId = activeStudent.classId,
                    className = activeStudent.className
                )
            }
        }
    }
    val holidaysByDate = remember(visibleHolidays) {
        visibleHolidays.groupBy { it.dateIso }
    }

    if (showAllYearHolidaysDialog) {
        val yearStr = selectedYear.toString()
        val yearHolidays = visibleHolidays.filter { it.dateIso.startsWith(yearStr) }.sortedBy { it.dateIso }
        val yearEvents = events.filter { it.dateIso.startsWith(yearStr) }.sortedBy { it.dateIso }
        Dialog(onDismissRequest = { showAllYearHolidaysDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Holidays & Events ($selectedYear)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = GenesisColors.TextPrimary
                        )
                        IconButton(onClick = { showAllYearHolidaysDialog = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = GenesisColors.TextSecondary)
                        }
                    }
                    HorizontalDivider(color = GenesisColors.Border, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (yearHolidays.isEmpty() && yearEvents.isEmpty()) {
                            Text(
                                text = "No holidays or events listed for $selectedYear yet.",
                                fontSize = 13.sp,
                                color = GenesisColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        yearHolidays.forEach { hol ->
                            Surface(
                                color = Color(0xFFF0FDF4),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hol.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                                        Text("${hol.dateIso} • ${hol.targetLabel}", fontSize = 12.sp, color = GenesisColors.Success)
                                    }
                                    if (isStaff) {
                                        IconButton(onClick = {
                                            DiscussionRepository.removeSchoolHoliday(hol.id)
                                            Toast.makeText(context, "Removed holiday", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = GenesisColors.Emergency)
                                        }
                                    }
                                }
                            }
                        }
                        yearEvents.forEach { ev ->
                            Surface(
                                color = Color(0xFFEFF6FF),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                                    Text("${ev.dateLabel} • ${ev.category}", fontSize = 12.sp, color = GenesisColors.Primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeclareHolidayDialog) {
        DeclareHolidayDialog(
            initialDate = selectedDate,
            classOptions = classOptions,
            availableClasses = availableClasses,
            defaultClassSection = selectedClass,
            onDismiss = { showDeclareHolidayDialog = false },
            onSave = { dateIso, title, scopeType, targetClassName, targetClassId, targetLabel ->
                DiscussionRepository.addSchoolHoliday(
                    dateIso = dateIso,
                    title = title,
                    scopeType = scopeType,
                    targetClassName = targetClassName,
                    targetClassId = targetClassId,
                    targetLabel = targetLabel,
                    createdBy = if (currentRole == AppRole.ADMIN) "Principal / Admin" else "Class Teacher"
                )
                runCatching { LocalDate.parse(dateIso) }.getOrNull()?.let { parsed ->
                    selectedDate = parsed
                    selectedYear = parsed.year.coerceIn(2025, 2030)
                    selectedMonthNum = parsed.monthValue
                }
                showDeclareHolidayDialog = false
                Toast.makeText(context, "Holiday / Event added ($targetLabel)", Toast.LENGTH_SHORT).show()
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Holidays & Calendar", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                // Month + Year (up to 2030) Dropdown Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1.3f)) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, GenesisColors.Primary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { monthDropdownOpen = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Month", fontSize = 10.sp, color = GenesisColors.TextSecondary)
                                    Text(monthNames[selectedMonthNum - 1], fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                                }
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Month", tint = GenesisColors.Primary)
                            }
                        }
                        DropdownMenu(expanded = monthDropdownOpen, onDismissRequest = { monthDropdownOpen = false }, modifier = Modifier.background(Color.White)) {
                            monthNames.forEachIndexed { idx, mName ->
                                DropdownMenuItem(
                                    text = { Text(mName, fontWeight = if (selectedMonthNum == idx + 1) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { selectedMonthNum = idx + 1; monthDropdownOpen = false }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(0.9f)) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, GenesisColors.Teal.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { yearDropdownOpen = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Year", fontSize = 10.sp, color = GenesisColors.TextSecondary)
                                    Text(selectedYear.toString(), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                                }
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Year", tint = GenesisColors.Teal)
                            }
                        }
                        DropdownMenu(expanded = yearDropdownOpen, onDismissRequest = { yearDropdownOpen = false }, modifier = Modifier.background(Color.White)) {
                            yearOptions.forEach { yr ->
                                DropdownMenuItem(
                                    text = { Text(yr.toString(), fontWeight = if (selectedYear == yr) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { selectedYear = yr; yearDropdownOpen = false }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "${activeMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${activeMonth.year}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = GenesisColors.TextPrimary,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        AcademicMonthGrid(
                            month = activeMonth,
                            selectedDate = selectedDate,
                            onSelectDate = { selectedDate = it },
                            dayStyleProvider = { date ->
                                val iso = date.toString()
                                val hasHoliday = holidaysByDate.containsKey(iso)
                                val hasEvent = events.any { it.dateIso == iso }
                                when {
                                    hasHoliday -> CalendarDayVisual(
                                        bgColor = Color(0xFF16A34A).copy(alpha = 0.24f),
                                        borderColor = Color(0xFF16A34A).copy(alpha = 0.75f),
                                        textColor = Color(0xFF14532D)
                                    )
                                    hasEvent -> CalendarDayVisual(
                                        bgColor = Color(0xFF2563EB).copy(alpha = 0.16f),
                                        borderColor = Color(0xFF2563EB).copy(alpha = 0.5f),
                                        textColor = GenesisColors.Primary
                                    )
                                    date.dayOfWeek == DayOfWeek.SUNDAY -> CalendarDayVisual(
                                        bgColor = Color(0xFFF1F5F9),
                                        borderColor = Color.Transparent,
                                        textColor = GenesisColors.TextSecondary
                                    )
                                    else -> CalendarDayVisual(
                                        bgColor = Color.Transparent,
                                        borderColor = Color.Transparent,
                                        textColor = GenesisColors.TextPrimary
                                    )
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CalendarLegendDot("Holiday", Color(0xFF16A34A).copy(alpha = 0.30f), Color(0xFF15803D))
                            Spacer(modifier = Modifier.width(18.dp))
                            CalendarLegendDot("School Event", Color(0xFF2563EB).copy(alpha = 0.22f), GenesisColors.Primary)
                            Spacer(modifier = Modifier.width(18.dp))
                            CalendarLegendDot("Sunday", Color(0xFFF1F5F9), GenesisColors.TextSecondary)
                        }

                        if (isStaff) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { showDeclareHolidayDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                            ) {
                                Icon(Icons.Default.EventAvailable, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "+ List Holiday (${selectedDate.format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH))})",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Selected Date Holiday / Event Info Card
            item {
                val iso = selectedDate.toString()
                val dayHolidays = holidaysByDate[iso].orEmpty()
                val dayEvents = events.filter { it.dateIso == iso }
                Surface(
                    color = if (dayHolidays.isNotEmpty()) Color(0xFF16A34A).copy(alpha = 0.12f) else Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (dayHolidays.isNotEmpty()) Color(0xFF16A34A).copy(alpha = 0.45f) else GenesisColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = selectedDate.format(DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy", Locale.ENGLISH)),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        when {
                            dayHolidays.isNotEmpty() -> {
                                dayHolidays.forEach { hol ->
                                    Text(
                                        text = "Holiday: ${hol.title} (${hol.targetLabel})",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF14532D)
                                    )
                                }
                            }
                            dayEvents.isNotEmpty() -> {
                                dayEvents.forEach { ev ->
                                    Text(
                                        text = "${ev.category}: ${ev.title}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GenesisColors.Primary
                                    )
                                }
                            }
                            selectedDate.dayOfWeek == DayOfWeek.SUNDAY -> {
                                Text("Weekly Off (Sunday)", fontSize = 13.sp, color = GenesisColors.TextSecondary)
                            }
                            else -> {
                                Text("Regular Working Day", fontSize = 13.sp, color = GenesisColors.TextSecondary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Single Clean Button to View All Holidays / Events for the Selected Year (replaces cluttered inline lists)
            item {
                OutlinedButton(
                    onClick = { showAllYearHolidaysDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, GenesisColors.Primary)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "List All Holidays / Events ($selectedYear)",
                        color = GenesisColors.Primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DeclareHolidayDialog(
    initialDate: LocalDate,
    classOptions: List<String>,
    availableClasses: List<SchoolClass>,
    defaultClassSection: SchoolClass,
    onDismiss: () -> Unit,
    onSave: (
        dateIso: String,
        title: String,
        scopeType: HolidayScopeType,
        targetClassName: String,
        targetClassId: String,
        targetLabel: String
    ) -> Unit
) {
    var pickedDate by remember { mutableStateOf(initialDate) }
    var title by remember { mutableStateOf("") }
    var scopeType by remember { mutableStateOf(HolidayScopeType.TOTAL_SCHOOL) }
    var selectedClassName by remember {
        mutableStateOf(
            classOptions.find { defaultClassSection.name.contains(it, ignoreCase = true) }
                ?: classOptions.lastOrNull()
                ?: "Class 10"
        )
    }
    var selectedSectionClass by remember { mutableStateOf(defaultClassSection) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("List School Holiday", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                Spacer(modifier = Modifier.height(12.dp))

                // Date Adjuster
                Text("Holiday Date", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = Color(0xFFF8FAFC),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { pickedDate = pickedDate.minusDays(1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Day", tint = GenesisColors.Primary)
                        }
                        Text(
                            text = pickedDate.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.ENGLISH)),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        IconButton(onClick = { pickedDate = pickedDate.plusDays(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next Day", tint = GenesisColors.Primary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Holiday Title (e.g. Local Festival)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Applies To", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        HolidayScopeType.TOTAL_SCHOOL to "Total School",
                        HolidayScopeType.CLASS_SPECIFIC to "Specific Class",
                        HolidayScopeType.SECTION_SPECIFIC to "Specific Section"
                    ).forEach { (type, label) ->
                        val active = scopeType == type
                        Surface(
                            color = if (active) GenesisColors.Success else Color(0xFFF8FAFC),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (active) GenesisColors.Success else GenesisColors.Border),
                            modifier = Modifier.clickable { scopeType = type }
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else GenesisColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (scopeType == HolidayScopeType.CLASS_SPECIFIC) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Select Class (Applies to all sections)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        classOptions.forEach { clsName ->
                            val selected = selectedClassName == clsName
                            Surface(
                                color = if (selected) GenesisColors.Primary else Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border),
                                modifier = Modifier.clickable { selectedClassName = clsName }
                            ) {
                                Text(
                                    text = clsName,
                                    color = if (selected) Color.White else GenesisColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                } else if (scopeType == HolidayScopeType.SECTION_SPECIFIC) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ClassSectionDropdownButton(
                        selectedClass = selectedSectionClass,
                        availableClasses = availableClasses,
                        onClassSelected = { sec -> selectedSectionClass = sec },
                        label = "Select Class & Section"
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = GenesisColors.TextPrimary)
                    }
                    Button(
                        onClick = {
                            val finalTitle = title.trim().ifBlank { "School Holiday" }
                            val (tClass, tId, tLabel) = when (scopeType) {
                                HolidayScopeType.TOTAL_SCHOOL -> Triple("", "", "Total School")
                                HolidayScopeType.CLASS_SPECIFIC -> Triple(selectedClassName, "", "$selectedClassName (All Sections)")
                                HolidayScopeType.SECTION_SPECIFIC -> Triple("", selectedSectionClass.id, selectedSectionClass.name)
                            }
                            onSave(pickedDate.toString(), finalTitle, scopeType, tClass, tId, tLabel)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                    ) {
                        Text("Save Holiday", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// 6. PRINCIPAL / ADMIN LIVE CAMPUS OPERATIONS & TERM FEE REMINDER NOTIFICATION
// ============================================================================

@Composable
fun PrincipalExecutiveCommandCard(
    onOpenRollCall: () -> Unit,
    onOpenFeeReview: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val liveIntel by DiscussionRepository.schoolIntelligenceFlow.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    var showFeeReminderDialog by remember { mutableStateOf(false) }

    val totalStudents = liveIntel.activeStudents.coerceAtLeast(0)
    val absentToday = liveIntel.absentTodayCount.coerceIn(0, totalStudents)
    val presentToday = (totalStudents - absentToday).coerceAtLeast(0)
    val computedAttendancePct = if (totalStudents > 0) {
        ((totalStudents - absentToday).toDouble() / totalStudents.toDouble()) * 100.0
    } else {
        0.0
    }

    if (showFeeReminderDialog) {
        TermFeeReminderNotificationDialog(
            availableClasses = availableClasses,
            authorName = activeStudent.fullName.ifBlank { "Principal's Office" },
            onDismiss = { showFeeReminderDialog = false },
            onSend = { title, message, targetAudience, expiresAtIso ->
                DiscussionRepository.postAdminNotice(
                    title = title,
                    content = message,
                    category = "FEES",
                    author = activeStudent.fullName.ifBlank { "Principal's Office" },
                    targetAudience = targetAudience,
                    expiresAtIso = expiresAtIso,
                    scope = coroutineScope
                )
                showFeeReminderDialog = false
                Toast.makeText(
                    context,
                    "Term fee payment reminder sent to $targetAudience!",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = GenesisColors.Surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PRINCIPAL & MANAGEMENT",
                        color = GenesisColors.Teal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Live Campus Operations",
                        color = GenesisColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = {
                        DiscussionRepository.fetchSchoolIntelligenceFromBackend(coroutineScope, forceRefresh = true)
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(GenesisColors.LightBlue, RoundedCornerShape(10.dp))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Campus Attendance",
                        tint = GenesisColors.Primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Full-width Live Campus Attendance Card: ((total - absent) / total) * 100
            Surface(
                color = GenesisColors.Background,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenRollCall() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HowToReg,
                                contentDescription = null,
                                tint = GenesisColors.Success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Campus Attendance Today",
                                color = GenesisColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (!liveIntel.isLoaded) "--" else String.format(Locale.US, "%.1f%%", computedAttendancePct),
                            color = GenesisColors.Success,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                !liveIntel.isLoaded -> "Syncing live campus attendance..."
                                totalStudents == 0 -> "0 students enrolled yet"
                                else -> "$presentToday / $totalStudents Present Today • $absentToday Absent"
                            },
                            color = GenesisColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }

                    if (liveIntel.isLoaded && totalStudents > 0) {
                        Surface(
                            color = if (absentToday > 0) Color(0xFFFEF2F2) else Color(0xFFDCFCE7),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (absentToday > 0) Color(0xFFFECACA) else Color(0xFF86EFAC)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$absentToday",
                                    color = if (absentToday > 0) Color(0xFFDC2626) else Color(0xFF15803D),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Absent",
                                    color = if (absentToday > 0) Color(0xFF991B1B) else Color(0xFF166534),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { showFeeReminderDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GenesisColors.Primary,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Send Term Fee Payment Reminder",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminFeeReminderScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val ledger by DiscussionRepository.studentFeeLedgerFlow.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Fee Status Tracker, 1 = Send Reminder
    var sentTargetAudience by remember { mutableStateOf<String?>(null) }
    var prefillTargetSection by remember { mutableStateOf<String?>(null) }
    var prefillTermLabel by remember { mutableStateOf<String?>(null) }
    var prefillUnpaidOnly by remember { mutableStateOf(false) }

    val classOptions = remember(availableClasses) {
        availableClasses.ifEmpty {
            listOf(SchoolClass(id = "class-8a", name = "Class 8 – Section A", className = "Class 8", section = "A"))
        }
    }
    var selectedClass by remember(classOptions) { mutableStateOf(classOptions.first()) }
    var classDropdownExpanded by remember { mutableStateOf(false) }
    val terms = listOf("Term 1", "Term 2", "Term 3")
    var selectedTerm by remember { mutableStateOf("Term 1") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, UNPAID, PARTIAL, PAID
    var isLoadingLedger by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<StudentFeeLedgerItem?>(null) }

    LaunchedEffect(selectedClass.id, selectedTerm, activeSchool.id) {
        isLoadingLedger = true
        DiscussionRepository.fetchClassFeeLedger(
            classId = selectedClass.id,
            termName = selectedTerm,
            scope = coroutineScope
        ) {
            isLoadingLedger = false
        }
    }

    if (sentTargetAudience != null) {
        FullScreenSubmissionSuccessDialog(
            topBarTitle = "Fee Payment Reminder",
            title = "Fee Reminder Sent!",
            subtitle = "Your fee payment reminder has been delivered to $sentTargetAudience.",
            buttonText = "Back to Fee Tracker",
            onAction = {
                sentTargetAudience = null
                selectedTab = 0
            }
        )
        return
    }

    if (selectedTab == 1) {
        TermFeeReminderNotificationDialog(
            availableClasses = availableClasses,
            authorName = activeStudent.fullName.ifBlank { "Principal's Office" },
            initialTargetSection = prefillTargetSection,
            initialTermLabel = prefillTermLabel,
            initialUnpaidOnly = prefillUnpaidOnly,
            onDismiss = {
                prefillTargetSection = null
                prefillTermLabel = null
                prefillUnpaidOnly = false
                selectedTab = 0
            },
            onSend = { title, message, targetAudience, expiresAtIso ->
                DiscussionRepository.postAdminNotice(
                    title = title,
                    content = message,
                    category = "FEES",
                    author = activeStudent.fullName.ifBlank { "Principal's Office" },
                    targetAudience = targetAudience,
                    expiresAtIso = expiresAtIso,
                    scope = coroutineScope
                )
                prefillTargetSection = null
                prefillTermLabel = null
                prefillUnpaidOnly = false
                sentTargetAudience = targetAudience
            }
        )
        return
    }

    editingStudent?.let { item ->
        var chosenStatus by remember(item) { mutableStateOf(if (item.status == "UNPAID") "PAID" else item.status) }
        var chosenMode by remember(item) { mutableStateOf(item.paymentMode.ifBlank { "Cash" }) }
        var paidAmountText by remember(item) {
            mutableStateOf(
                when {
                    item.paidAmount > 0 -> item.paidAmount.toString()
                    item.totalAmount > 0 -> item.totalAmount.toString()
                    else -> ""
                }
            )
        }
        var notesText by remember(item) { mutableStateOf(item.notes) }

        AlertDialog(
            onDismissRequest = { editingStudent = null },
            containerColor = Color.White,
            title = {
                Column {
                    Text(item.fullName, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = GenesisColors.TextPrimary)
                    Text(
                        "${selectedClass.name} • $selectedTerm" + if (item.totalAmount > 0) " • Fee ₹%,d".format(item.totalAmount) else "",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Payment Status", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = GenesisColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("PAID", "PARTIAL", "UNPAID").forEach { st ->
                            val selected = chosenStatus == st
                            val activeBg = when (st) {
                                "PAID" -> Color(0xFF15803D)
                                "PARTIAL" -> Color(0xFFD97706)
                                else -> Color(0xFFDC2626)
                            }
                            Surface(
                                color = if (selected) activeBg else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        chosenStatus = st
                                        if (st == "PAID" && item.totalAmount > 0) {
                                            paidAmountText = item.totalAmount.toString()
                                        } else if (st == "UNPAID") {
                                            paidAmountText = "0"
                                        }
                                    }
                            ) {
                                Text(
                                    text = st,
                                    color = if (selected) Color.White else GenesisColors.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    if (chosenStatus != "UNPAID") {
                        Text("Received Via (School Office)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = GenesisColors.TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Cash", "School QR", "Bank").forEach { mode ->
                                val selected = chosenMode.equals(mode, ignoreCase = true)
                                Surface(
                                    color = if (selected) GenesisColors.Primary else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { chosenMode = mode }
                                ) {
                                    Text(
                                        text = mode,
                                        color = if (selected) Color.White else GenesisColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 9.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = paidAmountText,
                            onValueChange = { paidAmountText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Amount Received (₹)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Office Remark / Receipt Ref (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paidVal = if (chosenStatus == "UNPAID") 0 else (paidAmountText.toIntOrNull() ?: item.totalAmount)
                        val target = item
                        editingStudent = null
                        DiscussionRepository.markStudentFeeStatus(
                            studentId = target.studentId,
                            termName = selectedTerm,
                            academicYear = target.academicYear,
                            totalAmount = target.totalAmount,
                            paidAmount = paidVal,
                            status = chosenStatus,
                            paymentMode = chosenMode,
                            notes = notesText.trim(),
                            updatedBy = activeStudent.fullName.ifBlank { "School Office" },
                            scope = coroutineScope
                        ) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary, contentColor = Color.White)
                ) {
                    Text("Save Status", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingStudent = null }) {
                    Text("Cancel", color = GenesisColors.TextSecondary)
                }
            }
        )
    }

    val paidCount = ledger.count { it.status == "PAID" }
    val partialCount = ledger.count { it.status == "PARTIAL" }
    val unpaidList = ledger.filter { it.status != "PAID" }
    val filteredLedger = when (statusFilter) {
        "PAID" -> ledger.filter { it.status == "PAID" }
        "PARTIAL" -> ledger.filter { it.status == "PARTIAL" }
        "UNPAID" -> ledger.filter { it.status == "UNPAID" }
        else -> ledger
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Fee Tracker & Reminders", onBack = onBack)

        // Top 2-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = GenesisColors.Primary,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable { selectedTab = 0 }
            ) {
                Text(
                    text = "Fee Status Tracker",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        prefillTargetSection = selectedClass.name
                        prefillTermLabel = "$selectedTerm Fee"
                        prefillUnpaidOnly = false
                        selectedTab = 1
                    }
            ) {
                Text(
                    text = "Broadcast Reminder",
                    color = GenesisColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
            }
        }
        HorizontalDivider(color = GenesisColors.Border)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Class & Term Selector Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExposedDropdownMenuBox(
                            expanded = classDropdownExpanded,
                            onExpandedChange = { classDropdownExpanded = !classDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedClass.name,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select Class & Section") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classDropdownExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = classDropdownExpanded,
                                onDismissRequest = { classDropdownExpanded = false }
                            ) {
                                classOptions.forEach { cls ->
                                    DropdownMenuItem(
                                        text = { Text(cls.name) },
                                        onClick = {
                                            selectedClass = cls
                                            classDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            terms.forEach { term ->
                                val active = selectedTerm == term
                                Surface(
                                    color = if (active) GenesisColors.LightBlue else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) GenesisColors.Primary else GenesisColors.Border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedTerm = term }
                                ) {
                                    Text(
                                        text = term,
                                        color = if (active) GenesisColors.Primary else GenesisColors.TextSecondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        // Summary Stats & Filter Row
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            val chips = listOf(
                                Triple("ALL", "All (${ledger.size})", GenesisColors.Primary),
                                Triple("PAID", "Paid ($paidCount)", Color(0xFF15803D)),
                                Triple("PARTIAL", "Partial ($partialCount)", Color(0xFFD97706)),
                                Triple("UNPAID", "Unpaid (${ledger.count { it.status == "UNPAID" }})", Color(0xFFDC2626))
                            )
                            chips.forEach { (code, label, tint) ->
                                val sel = statusFilter == code
                                Surface(
                                    color = if (sel) tint else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { statusFilter = code }
                                ) {
                                    Text(
                                        text = label,
                                        color = if (sel) Color.White else tint,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (unpaidList.isNotEmpty()) {
                            Button(
                                onClick = {
                                    prefillTargetSection = selectedClass.name
                                    prefillTermLabel = "$selectedTerm Fee"
                                    prefillUnpaidOnly = true
                                    selectedTab = 1
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFDC2626),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Remind Unpaid Only (${unpaidList.size} Students)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            if (isLoadingLedger) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = GenesisColors.Primary)
                    }
                }
            } else if (filteredLedger.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No students match this filter in ${selectedClass.name}.",
                            fontSize = 13.sp,
                            color = GenesisColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        )
                    }
                }
            } else {
                items(filteredLedger, key = { it.studentId }) { item ->
                    val (bg, fg) = when (item.status) {
                        "PAID" -> Color(0xFFDCFCE7) to Color(0xFF15803D)
                        "PARTIAL" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                        else -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (item.rollNo.isNotBlank()) "#${item.rollNo} ${item.fullName}" else item.fullName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = GenesisColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            text = item.status,
                                            color = fg,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 9.5.sp,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                val detailLine = when (item.status) {
                                    "PAID" -> "Paid ₹%,d • %s".format(item.paidAmount, item.paymentMode.ifBlank { "Office" })
                                    "PARTIAL" -> "Paid ₹%,d / ₹%,d • Balance ₹%,d".format(item.paidAmount, item.totalAmount, item.balanceAmount)
                                    else -> if (item.totalAmount > 0) "Pending ₹%,d ($selectedTerm)".format(item.totalAmount) else "$selectedTerm Pending"
                                }
                                Text(detailLine, fontSize = 12.sp, color = GenesisColors.TextSecondary)
                            }

                            if (item.status != "PAID" && item.parentPhone.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        val digits = item.parentPhone.filter { it.isDigit() }.let { d ->
                                            if (d.length == 10) "91$d" else d
                                        }
                                        val msg = "Namaste! Gentle fee reminder from ${activeSchool.name.ifBlank { "School Office" }} for ${item.fullName} (${selectedClass.name}) — $selectedTerm fee" +
                                            (if (item.balanceAmount > 0) " of ₹%,d".format(item.balanceAmount) else "") +
                                            " is pending. Please pay at the school office / official school QR and collect your digital receipt in the app. Thank you!"
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://wa.me/$digits?text=${java.net.URLEncoder.encode(msg, "UTF-8")}")
                                        )
                                        runCatching { context.startActivity(intent) }
                                            .onFailure { Toast.makeText(context, "WhatsApp not installed", Toast.LENGTH_SHORT).show() }
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Chat,
                                        contentDescription = "WhatsApp Reminder",
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { editingStudent = item },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, GenesisColors.Primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (item.status == "PAID") "Edit" else "Mark Paid",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.Primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TermFeeReminderNotificationDialog(
    availableClasses: List<SchoolClass>,
    authorName: String,
    initialTargetSection: String? = null,
    initialTermLabel: String? = null,
    initialUnpaidOnly: Boolean = false,
    onDismiss: () -> Unit,
    onSend: (title: String, message: String, targetAudience: String, expiresAtIso: String) -> Unit
) {
    val context = LocalContext.current
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US) }

    // 1. Target Audience Mode: Entire School, Specific Class, Specific Section
    var audienceMode by remember { mutableStateOf(if (!initialTargetSection.isNullOrBlank()) "SECTION" else "SCHOOL") } // SCHOOL, CLASS, SECTION
    val distinctClassNames = remember(availableClasses) {
        availableClasses.map { it.name.substringBefore("–").substringBefore("-").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Class 1", "Class 2", "Class 3", "Class 10") }
    }
    var selectedClassName by remember(distinctClassNames) { mutableStateOf(distinctClassNames.first()) }
    var selectedSectionLabel by remember(availableClasses, initialTargetSection) {
        mutableStateOf(initialTargetSection?.ifBlank { null } ?: availableClasses.firstOrNull()?.name ?: "Class 10 – Section A")
    }

    // 2. Fee Term / Type
    val feeTypePresets = listOf("Term 1 Fee", "Term 2 Fee", "Term 3 Fee", "Annual Fee", "Exam Fee", "Custom")
    var selectedFeeType by remember {
        mutableStateOf(initialTermLabel?.takeIf { it in feeTypePresets } ?: "Term 2 Fee")
    }
    var customFeeLabel by remember { mutableStateOf("") }

    // 3. Optional Amount & Customizable Due Date
    var amountText by remember { mutableStateOf("") }
    var dueDateText by remember { mutableStateOf(LocalDate.now().plusDays(7).format(dateFmt)) }

    // 4. Visibility / Expiry Duration
    val expiryOptions = listOf("24 Hours" to 24L, "3 Days" to 72L, "7 Days" to 168L, "14 Days" to 336L)
    var selectedExpiryHours by remember { mutableStateOf(72L) }

    // Helper to build default customizable title & message
    val resolvedFeeLabel = if (selectedFeeType == "Custom") customFeeLabel.trim().ifBlank { "School Fee" } else selectedFeeType
    val resolvedTarget = when (audienceMode) {
        "CLASS" -> selectedClassName
        "SECTION" -> selectedSectionLabel
        else -> "Entire School"
    }

    fun buildDefaultTitle(): String = if (initialUnpaidOnly) {
        "$resolvedFeeLabel Pending Balance Reminder"
    } else {
        "$resolvedFeeLabel Payment Reminder"
    }
    fun buildDefaultMessage(): String {
        val amountClause = amountText.trim().takeIf { it.isNotBlank() }?.let { " of ₹$it" } ?: ""
        val dueClause = dueDateText.trim().takeIf { it.isNotBlank() }?.let { " on or before $it" } ?: " at the earliest"
        val audienceClause = if (resolvedTarget == "Entire School") "" else " ($resolvedTarget)"
        val unpaidPrefix = if (initialUnpaidOnly) "For parents with pending fee balance only: " else ""
        return "${unpaidPrefix}Dear Parents$audienceClause, this is a gentle reminder to pay the $resolvedFeeLabel$amountClause$dueClause. Parents who have already paid can download their official receipt from the Fee Structure screen. Thank you — $authorName."
    }

    var titleText by remember { mutableStateOf(buildDefaultTitle()) }
    var messageText by remember { mutableStateOf(buildDefaultMessage()) }
    var userEditedManually by remember { mutableStateOf(false) }

    LaunchedEffect(resolvedFeeLabel, amountText, dueDateText, resolvedTarget) {
        if (!userEditedManually) {
            titleText = buildDefaultTitle()
            messageText = buildDefaultMessage()
        }
    }

    // Full-page, spacious, easy-to-use Fee Payment Reminder screen
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = GenesisColors.Background,
            topBar = {
                SubScreenTopBar(
                    title = "Fee Payment Reminder",
                    onBack = onDismiss
                )
            },
            bottomBar = {
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 52.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(0.9f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = GenesisColors.TextPrimary
                            )
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Button(
                            onClick = {
                                val cleanTitle = titleText.trim()
                                val cleanMsg = messageText.trim()
                                if (cleanTitle.isBlank() || cleanMsg.isBlank()) {
                                    Toast.makeText(context, "Please enter a title and reminder message", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val expiresAt = java.time.Instant.now()
                                    .plus(java.time.Duration.ofHours(selectedExpiryHours))
                                    .toString()
                                onSend(cleanTitle, cleanMsg, resolvedTarget, expiresAt)
                            },
                            modifier = Modifier
                                .weight(1.6f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GenesisColors.Primary,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Reminder", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Card 1: Send To (Target Parents)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("1. Send To (Target Parents)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("SCHOOL" to "Entire School", "CLASS" to "Specific Class", "SECTION" to "Specific Section").forEach { (key, label) ->
                                val selected = audienceMode == key
                                FilterChip(
                                    selected = selected,
                                    onClick = { audienceMode = key },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                    }
                                )
                            }
                        }

                        if (audienceMode == "CLASS") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                distinctClassNames.forEach { clsName ->
                                    val selected = selectedClassName == clsName
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedClassName = clsName },
                                        label = {
                                            Text(
                                                text = clsName,
                                                fontSize = 12.sp,
                                                color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                            )
                                        }
                                    )
                                }
                            }
                        } else if (audienceMode == "SECTION") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                availableClasses.forEach { cls ->
                                    val selected = selectedSectionLabel == cls.name
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedSectionLabel = cls.name },
                                        label = {
                                            Text(
                                                text = cls.name,
                                                fontSize = 12.sp,
                                                color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Card 2: Fee Term, Due Date & Optional Amount (Full-width fields — zero clipping)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("2. Fee Term & Due Date", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            feeTypePresets.forEach { preset ->
                                val selected = selectedFeeType == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedFeeType = preset },
                                    label = {
                                        Text(
                                            text = preset,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                    }
                                )
                            }
                        }

                        if (selectedFeeType == "Custom") {
                            OutlinedTextField(
                                value = customFeeLabel,
                                onValueChange = { customFeeLabel = it },
                                label = { Text("Custom Fee Name (e.g. Lab Fee, Uniform Fee)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = dueDateText,
                            onValueChange = { dueDateText = it },
                            label = { Text("Due Date") },
                            leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = GenesisColors.Primary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "In 3 Days" to LocalDate.now().plusDays(3).format(dateFmt),
                                "In 7 Days" to LocalDate.now().plusDays(7).format(dateFmt),
                                "In 15 Days" to LocalDate.now().plusDays(15).format(dateFmt),
                                "Month End" to YearMonth.now().atEndOfMonth().format(dateFmt)
                            ).forEach { (chipLabel, dateVal) ->
                                AssistChip(
                                    onClick = { dueDateText = dateVal },
                                    label = { Text(chipLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.Primary) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text("Amount in ₹ (Optional)") },
                            placeholder = { Text("e.g. 12,500") },
                            leadingIcon = { Icon(Icons.Rounded.CurrencyRupee, contentDescription = null, tint = GenesisColors.Primary) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                // Card 3: Keep Active Duration
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("3. Keep Reminder Active For", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            expiryOptions.forEach { (label, hrs) ->
                                val selected = selectedExpiryHours == hrs
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedExpiryHours = hrs },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Card 4: Editable Notification Preview
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("4. Notification Message", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                            if (userEditedManually) {
                                TextButton(
                                    onClick = {
                                        userEditedManually = false
                                        titleText = buildDefaultTitle()
                                        messageText = buildDefaultMessage()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Reset Template", fontSize = 12.sp, color = GenesisColors.Primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = titleText,
                            onValueChange = {
                                userEditedManually = true
                                titleText = it
                            },
                            label = { Text("Notification Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = messageText,
                            onValueChange = {
                                userEditedManually = true
                                messageText = it
                            },
                            label = { Text("Message to Parents") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// 6. SIBLINGS CAPTURE POPUP DIALOG (2-MINUTE TIMED POPUP FOR FAMILIES)
// ============================================================================

@Composable
fun SiblingsCaptureDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()

    // Controls whether the popup shows the initial prompt or the simple 3-field form
    var isFormOpen by remember { mutableStateOf(false) }

    // Simple 3-field state: Sibling Name, Class, School
    var siblingName by remember { mutableStateOf("") }
    var siblingClass by remember { mutableStateOf("") }
    var siblingSchool by remember { mutableStateOf("") }

    Dialog(onDismissRequest = {
        // Only allow dismissing via popup initial screen or cancel button;
        // inside the form, user completes submission or uses "No siblings" option
        if (!isFormOpen) onDismiss()
    }) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                if (!isFormOpen) {
                    // ----------------------------------------------------
                    // POPUP REMINDER: Clean, minimal with Open Form Button
                    // ----------------------------------------------------
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("⏱️ Just 2 min to fill the form!", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancel popup",
                                tint = GenesisColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Visual Icon
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .align(Alignment.CenterHorizontally)
                            .background(Color(0xFFEFF6FF), CircleShape)
                            .border(1.dp, Color(0xFFBFDBFE), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.FamilyRestroom,
                            contentDescription = "Family & Siblings",
                            tint = GenesisColors.Primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Family & Sibling Information",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Help us sync family records to unlock priority admissions and exclusive Sibling Fee Concessions for your family.",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Only button to open the form!
                    Button(
                        onClick = { isFormOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Icon(Icons.Default.Assignment, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Sibling Form", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                } else {
                    // ----------------------------------------------------
                    // SIMPLE 3-FIELD SIBLINGS FORM: Name, Class, School
                    // ----------------------------------------------------
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Sibling Details",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Text(
                                text = "Please enter 3 simple details below",
                                fontSize = 11.sp,
                                color = GenesisColors.TextSecondary
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Form",
                                tint = GenesisColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Field 1: Sibling's Name
                    OutlinedTextField(
                        value = siblingName,
                        onValueChange = { siblingName = it },
                        label = { Text("Sibling's Name *", fontSize = 12.sp) },
                        placeholder = { Text("e.g. Rahul Sharma", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(20.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Field 2: Class
                    OutlinedTextField(
                        value = siblingClass,
                        onValueChange = { siblingClass = it },
                        label = { Text("Class / Grade *", fontSize = 12.sp) },
                        placeholder = { Text("e.g. Class 3, UKG, 7th", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.School, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(20.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Field 3: School
                    OutlinedTextField(
                        value = siblingSchool,
                        onValueChange = { siblingSchool = it },
                        label = { Text("School Name *", fontSize = 12.sp) },
                        placeholder = { Text("e.g. Genesis School, DPS, etc.", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Apartment, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(20.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary Submit Button
                    Button(
                        onClick = {
                            val trimmedName = siblingName.trim()
                            val trimmedClass = siblingClass.trim()
                            val trimmedSchool = siblingSchool.trim()

                            if (trimmedName.isBlank()) {
                                Toast.makeText(context, "Please enter sibling's name", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (trimmedClass.isBlank()) {
                                Toast.makeText(context, "Please enter sibling's class/grade", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (trimmedSchool.isBlank()) {
                                Toast.makeText(context, "Please enter sibling's school name", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            val isGenesis = trimmedSchool.contains("genesis", ignoreCase = true)
                            val entry = SiblingEntry(
                                fullName = trimmedName,
                                age = 0,
                                currentGrade = trimmedClass,
                                schoolType = if (isGenesis) "GENESIS" else "OTHER",
                                schoolName = trimmedSchool,
                                reasonOtherSchool = "Submitted via Sibling Portal",
                                targetAdmissionYear = "2026-2027",
                                admissionStatus = "NEW_LEAD"
                            )
                            val submission = SiblingSubmission(
                                studentId = activeStudent.id,
                                studentName = activeStudent.fullName,
                                className = activeStudent.classTitle,
                                parentName = "Parent of ${activeStudent.fullName}",
                                parentPhone = activeStudent.parentPhone.ifBlank { "+91 98765 43210" },
                                parentEmail = activeStudent.parentEmail,
                                hasSiblings = true,
                                siblings = listOf(entry)
                            )
                            DiscussionRepository.submitSiblingsForm(context, submission, coroutineScope)
                            Toast.makeText(context, "Sibling details submitted successfully! Thank you.", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Submit Sibling Details", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Small option below form: "No siblings"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val submission = SiblingSubmission(
                                    studentId = activeStudent.id,
                                    studentName = activeStudent.fullName,
                                    className = activeStudent.classTitle,
                                    parentName = "Parent of ${activeStudent.fullName}",
                                    parentPhone = activeStudent.parentPhone.ifBlank { "+91 98765 43210" },
                                    parentEmail = activeStudent.parentEmail,
                                    hasSiblings = false,
                                    siblings = emptyList()
                                )
                                DiscussionRepository.submitSiblingsForm(context, submission, coroutineScope)
                                Toast.makeText(context, "Recorded: No siblings. Thank you!", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        ) {
                            Text(
                                text = "No siblings? Click here to submit",
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 7. ADMIN SIBLINGS ADMISSIONS HUB (WITH FILTERS & DIRECT CALL / WHATSAPP)
// ============================================================================

@Composable
fun AdminSiblingsHubScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val siblingSubmissions by DiscussionRepository.siblingSubmissions.collectAsState()

    var schoolTypeFilter by remember { mutableStateOf("ALL") } // "ALL", "OTHER", "GENESIS"
    var gradeFilter by remember { mutableStateOf("All Grades") }
    var searchQuery by remember { mutableStateOf("") }

    // Flatten into individual sibling records for admin lead targeting
    val allLeads = remember(siblingSubmissions) {
        val list = mutableListOf<Pair<SiblingSubmission, SiblingEntry>>()
        siblingSubmissions.forEach { sub ->
            if (sub.hasSiblings) {
                sub.siblings.forEach { sib ->
                    list.add(Pair(sub, sib))
                }
            }
        }
        list
    }

    val filteredLeads = remember(allLeads, schoolTypeFilter, gradeFilter, searchQuery) {
        allLeads.filter { (sub, sib) ->
            val matchSchool = when (schoolTypeFilter) {
                "OTHER" -> sib.schoolType == "OTHER"
                "GENESIS" -> sib.schoolType == "GENESIS"
                else -> true
            }
            val matchGrade = if (gradeFilter == "All Grades") true else sib.currentGrade.contains(gradeFilter.replace("Pre-Primary", "KG").replace("Primary", "Class").replace("Middle", "Class").replace("High School", "Class 10"), ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchSearch = if (q.isBlank()) true else {
                sib.fullName.lowercase().contains(q) ||
                sub.studentName.lowercase().contains(q) ||
                sub.parentPhone.contains(q) ||
                sib.schoolName.lowercase().contains(q)
            }
            matchSchool && matchGrade && matchSearch
        }
    }

    val otherSchoolLeadsCount = allLeads.count { it.second.schoolType == "OTHER" }
    val genesisSiblingsCount = allLeads.count { it.second.schoolType == "GENESIS" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Sibling Admissions Hub", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary KPI Cards (ROI Standard)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Other School Siblings", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF166534))
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("$otherSchoolLeadsCount Leads", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF15803D))
                            Text("High conversion target", fontSize = 10.sp, color = Color(0xFF166534))
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE9FE)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Genesis Siblings", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5B21B6))
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("$genesisSiblingsCount Enrolled", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF6D28D9))
                            Text("Family loyalty retention", fontSize = 10.sp, color = Color(0xFF5B21B6))
                        }
                    }
                }
            }

            // Search Bar & Filter Controls
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search by Sibling name, Parent phone...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = GenesisColors.TextSecondary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // School Type Filter Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Pair("ALL", "All (${allLeads.size})"),
                                Pair("OTHER", "Other School ($otherSchoolLeadsCount)"),
                                Pair("GENESIS", "Genesis ($genesisSiblingsCount)")
                            ).forEach { (key, label) ->
                                val sel = schoolTypeFilter == key
                                FilterChip(
                                    selected = sel,
                                    onClick = { schoolTypeFilter = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GenesisColors.Primary,
                                        selectedLabelColor = Color.White,
                                        containerColor = Color(0xFFF8FAFC),
                                        labelColor = GenesisColors.TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Leads List
            if (filteredLeads.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.PeopleOutline, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("No Sibling Leads Found", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, fontSize = 16.sp)
                            Text("Try adjusting your filters or search query.", color = GenesisColors.TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                items(filteredLeads, key = { it.second.id }) { (submission, sibling) ->
                    val isOtherSchool = sibling.schoolType == "OTHER"

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (isOtherSchool) Color(0xFF86EFAC) else GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Top Row: Sibling name + Lead Status Badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = sibling.fullName,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("(${sibling.currentGrade}, Age ${sibling.age})", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                                }

                                Surface(
                                    color = if (isOtherSchool) Color(0xFFDCFCE7) else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = if (isOtherSchool) "🔥 Target Lead" else "Enrolled",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isOtherSchool) Color(0xFF15803D) else GenesisColors.TextSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Current School & Reason
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.School, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isOtherSchool) "Currently at: ${sibling.schoolName.ifBlank { "Other School" }}" else "Studying at Genesis School",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isOtherSchool) Color(0xFFB45309) else GenesisColors.TextPrimary
                                )
                            }
                            if (sibling.reasonOtherSchool.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Notes: ${sibling.reasonOtherSchool}",
                                    fontSize = 12.sp,
                                    color = GenesisColors.TextSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Linked Student & Parent
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "Enrolled Genesis Student: ${submission.studentName} (${submission.className})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GenesisColors.Primary
                                    )
                                    Text(
                                        text = "Parent: ${submission.parentName} • ${submission.parentPhone}",
                                        fontSize = 11.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }
                            }

                            // Admin Actions: 1-Tap Call & WhatsApp Offer
                            if (isOtherSchool) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${submission.parentPhone}"))
                                            context.startActivity(dialIntent)
                                        },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Call Parent", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            val msg = "Dear ${submission.parentName}, as ${submission.studentName} is studying in ${submission.className} at Genesis School Beeramguda, we are pleased to offer an exclusive Sibling Fee Concession for ${sibling.fullName} for ${sibling.currentGrade} admissions (2026-27). Would you like to schedule a quick campus visit?"
                                            val waUrl = "https://api.whatsapp.com/send?phone=${submission.parentPhone.replace("[^0-9]".toRegex(), "")}&text=${java.net.URLEncoder.encode(msg, "UTF-8")}"
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                        },
                                        modifier = Modifier.weight(1.3f).height(38.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                                    ) {
                                        Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("WhatsApp Offer", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// MistakeAnalysisScreen moved to MistakeAnalysisScreen.kt

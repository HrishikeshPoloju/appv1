package com.schoolapp.android.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schoolapp.android.data.*
import com.schoolapp.android.ui.theme.GenesisColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminStudentExplorerScreen(
    onBack: () -> Unit,
    showBackButton: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val roster by DiscussionRepository.sectionStudentRoster.collectAsState()

    // Group distinct class names (e.g., "Class 1", "Class 2", ...) and their sections
    val classNames = remember(availableClasses) {
        availableClasses.map { it.name.substringBefore("–").substringBefore("-").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Class 1", "Class 10") }
    }
    var selectedClassName by remember(classNames) {
        mutableStateOf(classNames.firstOrNull() ?: "Class 1")
    }
    val sectionsForSelectedClass = remember(availableClasses, selectedClassName) {
        availableClasses.filter {
            it.name.substringBefore("–").substringBefore("-").trim().equals(selectedClassName, ignoreCase = true)
        }
    }
    var selectedSectionClass by remember(sectionsForSelectedClass) {
        mutableStateOf(sectionsForSelectedClass.firstOrNull())
    }
    val activeClassId = selectedSectionClass?.id
        ?: DiscussionRepository.buildCanonicalClassId(selectedClassName, "A")

    var searchQuery by remember { mutableStateOf("") }
    var selectedStudent by remember { mutableStateOf<SectionRosterStudent?>(null) }
    var fullProfile by remember { mutableStateOf<AdminStudentFullProfile?>(null) }
    var isLoadingProfile by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }

    // Fetch live students from Cloud SQL whenever Class or Section changes
    LaunchedEffect(activeClassId) {
        DiscussionRepository.fetchClassRosterFromBackend(activeClassId, coroutineScope)
    }

    // Fetch live 360 full profile from Cloud SQL when a student is tapped
    LaunchedEffect(selectedStudent?.id) {
        val stu = selectedStudent ?: return@LaunchedEffect
        isLoadingProfile = true
        profileError = null
        fullProfile = null
        DiscussionRepository.fetchAdminStudentFullProfile(stu.id, coroutineScope) { profile, err ->
            isLoadingProfile = false
            fullProfile = profile
            profileError = err
        }
    }

    BackHandler(enabled = selectedStudent != null || showBackButton) {
        if (selectedStudent != null) {
            selectedStudent = null
            fullProfile = null
            profileError = null
        } else {
            onBack()
        }
    }

    val classStudents = remember(roster, activeClassId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        roster.filter { stu ->
            stu.classId.equals(activeClassId, ignoreCase = true) && (
                q.isBlank() ||
                    stu.fullName.lowercase().contains(q) ||
                    stu.rollNo.lowercase().contains(q) ||
                    stu.studentCode.lowercase().contains(q) ||
                    stu.parentPhone.contains(q)
            )
        }.sortedBy { it.rollNo.toIntOrNull() ?: 999 }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        if (selectedStudent != null) {
            SubScreenTopBar(
                title = selectedStudent!!.fullName,
                onBack = {
                    selectedStudent = null
                    fullProfile = null
                    profileError = null
                }
            )
            AdminStudentDetailContent(
                fallbackStudent = selectedStudent!!,
                profile = fullProfile,
                isLoading = isLoadingProfile,
                errorText = profileError,
                onRetry = {
                    val stu = selectedStudent ?: return@AdminStudentDetailContent
                    isLoadingProfile = true
                    profileError = null
                    DiscussionRepository.fetchAdminStudentFullProfile(stu.id, coroutineScope) { p, e ->
                        isLoadingProfile = false
                        fullProfile = p
                        profileError = e
                    }
                },
                onCallPhone = { phone ->
                    if (phone.isNotBlank()) {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                    }
                }
            )
        } else {
            if (showBackButton) {
                SubScreenTopBar(title = "Student Data Explorer", onBack = onBack)
            } else {
                Surface(
                    color = GenesisColors.Primary,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Student Data Explorer",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Select class & section to inspect any student's full marks, attendance & profile",
                            color = Color(0xFFDBEAFE),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Step 1: Class & Section Picker Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "1. Select Class",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                classNames.forEach { cls ->
                                    val selected = selectedClassName.equals(cls, ignoreCase = true)
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedClassName = cls },
                                        label = {
                                            Text(
                                                text = cls,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                            )
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "2. Select Section",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sectionsForSelectedClass.forEach { secClass ->
                                    val secLabel = secClass.name.substringAfter("Section", "A").trim().ifBlank { "A" }
                                    val selected = selectedSectionClass?.id == secClass.id
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedSectionClass = secClass },
                                        label = {
                                            Text(
                                                text = "Section $secLabel",
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (selected) GenesisColors.Primary else GenesisColors.TextPrimary
                                            )
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search student by name, roll no, or phone") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Header count
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedSectionClass?.name ?: selectedClassName} • ${classStudents.size} Students",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        TextButton(
                            onClick = { DiscussionRepository.fetchClassRosterFromBackend(activeClassId, coroutineScope) }
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Refresh", color = GenesisColors.Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (classStudents.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No students found in this section",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                Text(
                                    text = "Try selecting another class or section above.",
                                    fontSize = 12.sp,
                                    color = GenesisColors.TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(classStudents, key = { it.id }) { stu ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedStudent = stu }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(GenesisColors.LightBlue, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stu.fullName.firstOrNull()?.uppercaseChar()?.toString() ?: "S",
                                        color = GenesisColors.Primary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stu.fullName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = GenesisColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subMeta = buildString {
                                        if (stu.rollNo.isNotBlank()) append("Roll #${stu.rollNo}")
                                        if (stu.studentCode.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(stu.studentCode)
                                        }
                                        if (stu.parentPhone.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(stu.parentPhone)
                                        }
                                    }.ifBlank { "${stu.className} - ${stu.section}" }
                                    Text(
                                        text = subMeta,
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Inspect",
                                    tint = GenesisColors.Primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStudentDetailContent(
    fallbackStudent: SectionRosterStudent,
    profile: AdminStudentFullProfile?,
    isLoading: Boolean,
    errorText: String?,
    onRetry: () -> Unit,
    onCallPhone: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isLoading) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("Loading full marks, attendance & profile from Cloud SQL...", fontSize = 13.sp, color = GenesisColors.TextSecondary)
                }
            }
        } else if (errorText != null && profile == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFFFECACA)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(errorText, color = Color(0xFF991B1B), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary, contentColor = Color.White)
                    ) {
                        Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        val name = profile?.fullName?.ifBlank { fallbackStudent.fullName } ?: fallbackStudent.fullName
        val classSec = "${profile?.className?.ifBlank { fallbackStudent.className } ?: fallbackStudent.className} – Section ${profile?.section?.ifBlank { fallbackStudent.section } ?: fallbackStudent.section}"
        val rollNo = profile?.rollNo?.ifBlank { fallbackStudent.rollNo } ?: fallbackStudent.rollNo
        val code = profile?.studentCode?.ifBlank { fallbackStudent.studentCode } ?: fallbackStudent.studentCode
        val verStatus = profile?.verificationStatus?.ifBlank { fallbackStudent.verificationStatus } ?: fallbackStudent.verificationStatus
        val parentPhone = profile?.parentPhone?.ifBlank { fallbackStudent.parentPhone } ?: fallbackStudent.parentPhone
        val phoneToCall = parentPhone.ifBlank { profile?.phone.orEmpty() }

        // 1. Identity & Parent Contact Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GenesisColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                        Text(classSec, fontSize = 13.sp, color = GenesisColors.Primary, fontWeight = FontWeight.SemiBold)
                    }
                    Surface(
                        color = if (verStatus.equals("BLOCKED", true)) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = verStatus,
                            color = if (verStatus.equals("BLOCKED", true)) GenesisColors.Emergency else GenesisColors.Success,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                HorizontalDivider(color = GenesisColors.Border)
                ExplorerInfoRow("Roll No", rollNo.ifBlank { "—" })
                ExplorerInfoRow("Admission / Code", code.ifBlank { "—" })
                ExplorerInfoRow("Parent Mobile", parentPhone.ifBlank { "—" })
                if (!profile?.phone.isNullOrBlank() && profile?.phone != parentPhone) {
                    ExplorerInfoRow("Student Mobile", profile!!.phone)
                }
                ExplorerInfoRow("Parent Email", profile?.parentEmail?.ifBlank { profile.email }?.ifBlank { "—" } ?: "—")
                ExplorerInfoRow("Address", profile?.address?.ifBlank { "—" } ?: "—")
                if (!profile?.joinedAt.isNullOrBlank()) {
                    ExplorerInfoRow("Enrolled On", profile!!.joinedAt)
                }
                if (phoneToCall.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { onCallPhone(phoneToCall) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success, contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Call Parent ($phoneToCall)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }

        // 2. Attendance Full Data Card
        val att = profile?.attendance
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GenesisColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attendance Record", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = GenesisColors.TextPrimary)
                    Text(
                        text = if (att != null && att.totalDays > 0) String.format(Locale.US, "%.1f%%", att.percentage) else "No records",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = GenesisColors.Success
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricBox("Total", "${att?.totalDays ?: 0}", GenesisColors.TextPrimary, Modifier.weight(1f))
                    MiniMetricBox("Present", "${att?.presentDays ?: 0}", GenesisColors.Success, Modifier.weight(1f))
                    MiniMetricBox("Absent", "${att?.absentDays ?: 0}", GenesisColors.Emergency, Modifier.weight(1f))
                    MiniMetricBox("Leave", "${att?.leaveDays ?: 0}", GenesisColors.Primary, Modifier.weight(1f))
                }
                if (att != null && att.recentRecords.isNotEmpty()) {
                    Text("Recent Attendance Days", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        att.recentRecords.take(15).forEach { rec ->
                            val isAbs = rec.status.equals("ABSENT", true)
                            val isLv = rec.status.equals("LEAVE", true) || rec.status.equals("EXCUSED", true)
                            val bg = when {
                                isAbs -> Color(0xFFFEE2E2)
                                isLv -> Color(0xFFDBEAFE)
                                else -> Color(0xFFDCFCE7)
                            }
                            val fg = when {
                                isAbs -> GenesisColors.Emergency
                                isLv -> GenesisColors.Primary
                                else -> GenesisColors.Success
                            }
                            Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(rec.date, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = fg)
                                    Text(rec.status, fontSize = 10.sp, color = fg)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Exam Marks & Report Cards
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GenesisColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Exam Marks & Report Cards", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = GenesisColors.TextPrimary)
                val exams = profile?.exams.orEmpty()
                if (exams.isEmpty()) {
                    Text("No exam marks recorded for this student yet.", fontSize = 12.5.sp, color = GenesisColors.TextSecondary)
                } else {
                    exams.forEach { exam ->
                        Surface(
                            color = GenesisColors.Background,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(exam.examName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                                    Surface(color = GenesisColors.LightBlue, shape = RoundedCornerShape(999.dp)) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f%%", exam.percentage)} • ${exam.grade}",
                                            color = GenesisColors.Primary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                exam.subjects.forEach { sub ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(sub.subjectName, fontSize = 12.5.sp, color = GenesisColors.TextPrimary)
                                        Text(
                                            text = "${sub.marksObtained.toInt()} / ${sub.maxMarks.toInt()}  (${sub.grade.ifBlank { "-" }})",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GenesisColors.TextPrimary
                                        )
                                    }
                                }
                                HorizontalDivider(color = GenesisColors.Border)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (exam.isApproved) "Approved & Published" else "Pending Approval",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (exam.isApproved) GenesisColors.Success else GenesisColors.Warning
                                    )
                                    Text(
                                        text = "Total: ${exam.totalObtained.toInt()} / ${exam.totalMax.toInt()}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GenesisColors.Primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Applicable Class Fee Structure
        profile?.feeStructure?.let { fee ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Class Fee Structure (${fee.className})", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = GenesisColors.TextPrimary)
                    ExplorerInfoRow("Per Term", "₹ %,d".format(fee.termTotal))
                    ExplorerInfoRow("Annual (${fee.termsCount} Terms)", "₹ %,d".format(fee.annualTotal))
                    ExplorerInfoRow("Tuition / Exam / Activity", "₹ %,d / ₹ %,d / ₹ %,d".format(fee.tuitionFee, fee.examFee, fee.activityFee))
                }
            }
        }

        // 5. Leaves, Absence Notes & Activity Summary
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, GenesisColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Leaves & Academic Activity", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = GenesisColors.TextPrimary)
                ExplorerInfoRow("Classroom Doubts Asked", "${profile?.doubtsCount ?: 0}")
                val leaves = profile?.leaves.orEmpty()
                if (leaves.isEmpty()) {
                    Text("No leave applications submitted.", fontSize = 12.5.sp, color = GenesisColors.TextSecondary)
                } else {
                    leaves.forEach { lv ->
                        Surface(
                            color = GenesisColors.Background,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${lv.leaveType} (${lv.startDate} – ${lv.endDate})", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = GenesisColors.TextPrimary)
                                    Text(lv.status, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = GenesisColors.Primary)
                                }
                                if (lv.reason.isNotBlank()) {
                                    Text(lv.reason, fontSize = 11.5.sp, color = GenesisColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
                val expls = profile?.absenceExplanations.orEmpty()
                if (expls.isNotEmpty()) {
                    Text("Parent Absence Notes", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary)
                    expls.forEach { ex ->
                        Text("• ${ex.dateText}: ${ex.explanation} (${ex.status})", fontSize = 12.sp, color = GenesisColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.5.sp, color = GenesisColors.TextSecondary)
        Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextPrimary)
    }
}

@Composable
private fun MiniMetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = GenesisColors.Background,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = color)
            Text(label, fontSize = 10.5.sp, color = GenesisColors.TextSecondary)
        }
    }
}

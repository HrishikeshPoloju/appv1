package com.schoolapp.android.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.schoolapp.android.data.*
import com.schoolapp.android.ui.theme.GenesisColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ============================================================================
// STAFF & HR MANAGEMENT (PHASE 2)
//  • Teacher / Staff: My Profile, 1-tap Capture Attendance (500 m + Fingerprint), Leave Applications
//  • Principal / Admin: Staff Directory, Staff Attendance Register, Leave Approvals
// ============================================================================

@Composable
fun StaffHrHubScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
    onOpenSubstitutionHub: () -> Unit = {}
) {
    BackHandler { onBack() }
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val isAdmin = currentRole == AppRole.ADMIN
    val tabs = if (isAdmin) listOf("Staff", "Leave") else listOf("Profile", "Attendance", "Leave")
    var selectedTab by remember(initialTab, isAdmin) {
        val mapped = if (isAdmin) {
            if (initialTab >= 2) 1 else 0
        } else {
            initialTab.coerceIn(0, 2)
        }
        mutableIntStateOf(mapped)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = if (isAdmin) "Staff & HR" else "My Staff Desk", onBack = onBack)

        TabRow(
            selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) GenesisColors.Primary else GenesisColors.TextSecondary
                        )
                    }
                )
            }
        }

        if (isAdmin) {
            when (selectedTab) {
                0 -> AdminStaffDirectoryTab()
                else -> AdminLeaveApprovalsTab(onOpenSubstitutionHub = onOpenSubstitutionHub)
            }
        } else {
            when (selectedTab) {
                0 -> MyStaffProfileTab()
                1 -> MyStaffAttendanceTab()
                else -> MyLeaveApplicationsTab()
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Teacher / Staff — My Profile
// ----------------------------------------------------------------------------

@Composable
private fun MyStaffProfileTab() {
    val context = LocalContext.current
    val staffList by DiscussionRepository.staffDirectory.collectAsState()
    val currentStaffId by DiscussionRepository.currentStaffId.collectAsState()
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val localDepartment by DiscussionRepository.staffDepartment.collectAsState()
    val localDesignation by DiscussionRepository.staffDesignation.collectAsState()
    val localEmployeeId by DiscussionRepository.staffEmployeeId.collectAsState()

    val directoryMatch = staffList.find { it.id == currentStaffId }
    val me = remember(
        directoryMatch,
        currentStaffId,
        activeStudent,
        localDepartment,
        localDesignation,
        localEmployeeId
    ) {
        val resolvedName = activeStudent.fullName.ifBlank { directoryMatch?.name ?: "Teacher" }
        val resolvedDept = localDepartment.ifBlank { directoryMatch?.department.orEmpty().ifBlank { directoryMatch?.subjects.orEmpty() } }
        val resolvedDesig = "Teacher / Staff"
        val resolvedPhone = activeStudent.parentPhone.ifBlank { directoryMatch?.phone.orEmpty() }
        val resolvedEmail = activeStudent.parentEmail.ifBlank { directoryMatch?.email.orEmpty() }
        val resolvedEmpId = localEmployeeId.ifBlank { directoryMatch?.employeeId.orEmpty() }
        StaffMemberRecord(
            id = currentStaffId.ifBlank { activeStudent.id },
            name = resolvedName,
            designation = resolvedDesig,
            department = resolvedDept,
            attendanceStatus = directoryMatch?.attendanceStatus ?: "Active",
            classesAssigned = directoryMatch?.classesAssigned.orEmpty(),
            workloadPeriodsPerWeek = directoryMatch?.workloadPeriodsPerWeek ?: 0,
            employeeId = resolvedEmpId,
            phone = resolvedPhone,
            email = resolvedEmail,
            qualification = directoryMatch?.qualification.orEmpty(),
            joiningDate = directoryMatch?.joiningDate.orEmpty(),
            subjects = resolvedDept
        )
    }
    val colleagues = staffList.filter { it.id != me.id }
    var showEditDialog by remember { mutableStateOf(false) }

    if (showEditDialog) {
        EditStaffContactDialog(
            staff = me,
            onDismiss = { showEditDialog = false },
            onSave = { phone, email, dept ->
                DiscussionRepository.updateLocalStaffContactProfile(
                    context = context,
                    phone = phone,
                    email = email,
                    department = dept
                )
                showEditDialog = false
                Toast.makeText(context, "Profile updated locally", Toast.LENGTH_SHORT).show()
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            StaffHeaderCard(staff = me)
            Spacer(modifier = Modifier.height(16.dp))
        }
        item {
            // Show ONLY the details provided by the teacher at login time (100% local, no API/cloud calls)
            SectionCard(title = "My Details") {
                ProfileRow(Icons.Default.Person, "Full Name", me.name.ifBlank { "—" })
                if (activeSchool.name.isNotBlank()) {
                    ProfileRow(Icons.Default.School, "School", activeSchool.name)
                }
                ProfileRow(Icons.Default.Badge, "Role", "Teacher / Staff")
                ProfileRow(Icons.Default.MenuBook, "Department / Subject", me.department.ifBlank { me.subjects.ifBlank { "—" } })
                ProfileRow(Icons.Default.Phone, "Mobile", me.phone.ifBlank { "—" })
                if (me.email.isNotBlank()) {
                    ProfileRow(Icons.Default.Email, "Email", me.email)
                }
                if (me.employeeId.isNotBlank()) {
                    ProfileRow(Icons.Default.Numbers, "Employee ID", me.employeeId)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
        item {
            OutlinedButton(
                onClick = { showEditDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GenesisColors.Primary)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit Contact Details", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
            }
            if (colleagues.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "School Teachers (${colleagues.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = GenesisColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
        // Colleagues list: Name and Subject/Department ONLY (no Present/Absent attendance badge)
        items(colleagues, key = { it.id }) { colleague ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(GenesisColors.LightBlue, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = colleague.name.firstOrNull()?.uppercase() ?: "T",
                            color = GenesisColors.Primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(colleague.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                        Text(
                            text = colleague.subjects.ifBlank { colleague.department },
                            fontSize = 12.sp,
                            color = GenesisColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditStaffContactDialog(
    staff: StaffMemberRecord,
    onDismiss: () -> Unit,
    onSave: (phone: String, email: String, department: String) -> Unit
) {
    var phone by remember { mutableStateOf(staff.phone) }
    var email by remember { mutableStateOf(staff.email) }
    var department by remember { mutableStateOf(staff.department.ifBlank { staff.subjects }) }
    val phoneValid = phone.filter { it.isDigit() }.length >= 10

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Edit Contact Details", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile") },
                    singleLine = true,
                    isError = !phoneValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = department,
                    onValueChange = { department = it },
                    label = { Text("Department / Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = GenesisColors.TextPrimary)
                    }
                    Button(
                        onClick = { onSave(phone, email, department) },
                        enabled = phoneValid,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Teacher / Staff — My Attendance (1-tap Capture Attendance with 500 m GPS + Fingerprint)
// ----------------------------------------------------------------------------

@Composable
private fun MyStaffAttendanceTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentStaffId by DiscussionRepository.currentStaffId.collectAsState()
    val attendance by DiscussionRepository.staffAttendance.collectAsState()
    val geofence by DiscussionRepository.schoolCampusGeofence.collectAsState()
    val (isCheckingGps, startVerifiedCheckIn) = rememberTeacherGeofenceFingerprintCheckIn(currentStaffId)

    var isCapturingStart by remember { mutableStateOf(false) }
    var liveDistanceMeters by remember { mutableStateOf<Int?>(null) }

    fun refreshLiveDistance(targetGeofence: SchoolCampusGeofence = geofence) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return
        scope.launch {
            val loc = obtainCurrentDeviceLocation(context, preferFresh = true)
            if (loc != null) {
                liveDistanceMeters = calculateDistanceMeters(
                    loc.latitude,
                    loc.longitude,
                    targetGeofence.latitude,
                    targetGeofence.longitude
                )
            }
        }
    }

    fun captureStartPointNow() {
        isCapturingStart = true
        scope.launch {
            val loc = captureStartingCampusGps(context)
            isCapturingStart = false
            if (loc != null) {
                liveDistanceMeters = 0
                Toast.makeText(
                    context,
                    "Starting location captured! Stay within 500 m for fingerprint attendance.",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(context, "Turn ON GPS / Location Services to capture start point.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val startLocationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            captureStartPointNow()
        }
    }

    // If starting GPS isn't captured yet and permission isn't granted, ask permission on start to capture once.
    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse && !geofence.isCalibratedFromDevice) {
            startLocationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        } else if (hasFine || hasCoarse) {
            refreshLiveDistance(geofence)
        }
    }

    val myDays = attendance.filter { it.staffId == currentStaffId }
    val today = myDays.find { it.dateLabel == "Today" }
    val history = myDays.filter { it.dateLabel != "Today" }

    val presentCount = myDays.count { it.status == "Present" }
    val lateCount = myDays.count { it.status == "Late" }
    val leaveCount = myDays.count { it.status == "On Leave" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Today • ${geofence.radiusMeters} m Campus Geofence",
                        color = Color(0xFFBFDBFE),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = today?.status ?: "Attendance Not Captured",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    TimeStat("Captured At", today?.checkIn ?: "--:--")
                    if (!today?.verificationMethod.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Verified: ${today!!.verificationMethod}",
                            color = Color(0xFF86EFAC),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    when {
                        today?.status == "On Leave" -> {
                            Surface(color = Color(0xFF172554), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "You are on approved leave today",
                                    color = Color(0xFFDBEAFE),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        today?.checkIn == null -> {
                            Button(
                                onClick = { startVerifiedCheckIn() },
                                enabled = !isCheckingGps,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                            ) {
                                if (isCheckingGps) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Verifying 500 m GPS...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                } else {
                                    Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Capture Attendance (500 m)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }
                        else -> {
                            Surface(color = Color(0xFF14532D), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Attendance Captured ✓ at ${today.checkIn}",
                                    color = Color(0xFF86EFAC),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Active 500 m Campus / Captured Start Location Anchor Card
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "500 m Attendance Zone",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = GenesisColors.TextPrimary
                            )
                        }
                        Surface(
                            color = if (geofence.isCalibratedFromDevice) Color(0xFFDCFCE7) else Color(0xFFEFF6FF),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (geofence.isCalibratedFromDevice) "Start Captured" else "Eden Garden Preset",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (geofence.isCalibratedFromDevice) GenesisColors.Success else GenesisColors.Primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = geofence.schoolName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Text(
                        text = "Anchor: %.5f, %.5f • Stay within %d m".format(
                            geofence.latitude,
                            geofence.longitude,
                            geofence.radiusMeters
                        ),
                        fontSize = 11.sp,
                        color = GenesisColors.TextSecondary
                    )
                    liveDistanceMeters?.let { dist ->
                        val inside = dist <= geofence.radiusMeters
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (inside) {
                                "Live distance: $dist m — Inside ${geofence.radiusMeters} m (Fingerprint ready)"
                            } else {
                                "Live distance: $dist m — Outside ${geofence.radiusMeters} m zone"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (inside) GenesisColors.Success else GenesisColors.Emergency
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (hasFine || hasCoarse) {
                                    captureStartPointNow()
                                } else {
                                    startLocationPermLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                    )
                                }
                            },
                            enabled = !isCapturingStart,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Text(
                                text = if (isCapturingStart) "Capturing..." else "Capture Start Here",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.Primary,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                DiscussionRepository.resetCampusToEdenGardenPune(context)
                                refreshLiveDistance(DiscussionRepository.schoolCampusGeofence.value)
                                Toast.makeText(
                                    context,
                                    "Zone set to Eden Garden, Viman Nagar, Pune (500 m)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Text(
                                text = "Eden Garden, Pune",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        item {
            // Show ONLY Present, Late, Leave summary cards (Recent Days log list removed)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryStatCard("Present", presentCount.toString(), GenesisColors.Success, Modifier.weight(1f))
                SummaryStatCard("Late", lateCount.toString(), GenesisColors.Warning, Modifier.weight(1f))
                SummaryStatCard("Leave", leaveCount.toString(), GenesisColors.Primary, Modifier.weight(1f))
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Teacher / Staff — Leave Applications
// ----------------------------------------------------------------------------

@Composable
private fun MyLeaveApplicationsTab() {
    val context = LocalContext.current
    val currentStaffId by DiscussionRepository.currentStaffId.collectAsState()
    val leaves by DiscussionRepository.staffLeaveRequests.collectAsState()
    val myLeaves = leaves.filter { it.staffId == currentStaffId }
    val balance = DiscussionRepository.staffLeaveBalance(currentStaffId, leaves)
    var showApplyDialog by remember { mutableStateOf(false) }
    var submittedLeaveSummary by remember { mutableStateOf<String?>(null) }
    var pendingWithdrawLeaveId by remember { mutableStateOf<String?>(null) }

    submittedLeaveSummary?.let { summary ->
        FullScreenSubmissionSuccessDialog(
            topBarTitle = "Staff Leave",
            title = "Leave Request Submitted",
            subtitle = summary,
            buttonText = "View My Applications",
            onAction = { submittedLeaveSummary = null }
        )
    }

    pendingWithdrawLeaveId?.let { leaveIdToWithdraw ->
        AlertDialog(
            onDismissRequest = { pendingWithdrawLeaveId = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Withdraw Leave?",
                    fontWeight = FontWeight.Bold,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to withdraw this leave request?",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        DiscussionRepository.cancelStaffLeave(leaveIdToWithdraw)
                        pendingWithdrawLeaveId = null
                        Toast.makeText(context, "Leave request withdrawn", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Emergency),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Yes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingWithdrawLeaveId = null },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border)
                ) {
                    Text("No", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showApplyDialog) {
        ApplyStaffLeaveDialog(
            balance = balance,
            onDismiss = { showApplyDialog = false },
            onSubmitDates = { type, selectedDatesIso, reason ->
                DiscussionRepository.applyStaffLeaveDates(currentStaffId, type, selectedDatesIso, reason)
                showApplyDialog = false
                submittedLeaveSummary = "Your $type request (${selectedDatesIso.size} day(s)) has been sent to the Principal for approval."
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text("Leave Balance", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                balance.forEach { (type, pair) ->
                    LeaveBalanceCard(
                        label = type.removeSuffix(" Leave"),
                        remaining = pair.first,
                        total = pair.second,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { showApplyDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Apply for Leave", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text("My Applications", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (myLeaves.isEmpty()) {
            item { EmptyHint("No leave applications yet") }
        }

        items(myLeaves, key = { it.id }) { leave ->
            LeaveRequestCard(
                leave = leave,
                showStaffName = false,
                actions = {
                    if (leave.status == "Pending") {
                        OutlinedButton(
                            onClick = { pendingWithdrawLeaveId = leave.id },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GenesisColors.Emergency),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFFFEF2F2),
                                contentColor = GenesisColors.Emergency
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = GenesisColors.Emergency,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Withdraw",
                                color = GenesisColors.Emergency,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun ApplyStaffLeaveDialog(
    balance: Map<String, Pair<Int, Int>>,
    onDismiss: () -> Unit,
    onSubmitDates: (type: String, selectedDatesIso: List<String>, reason: String) -> Unit
) {
    val today = remember { java.time.LocalDate.now() }
    val yearOptions = remember { (2025..2030).toList() }
    val monthNames = remember {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
    var selectedYear by remember { mutableIntStateOf(today.year.coerceIn(2025, 2030)) }
    var selectedMonth by remember { mutableIntStateOf(today.monthValue) }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var yearMenuOpen by remember { mutableStateOf(false) }

    var selectedDates by remember { mutableStateOf<Set<java.time.LocalDate>>(emptySet()) }
    var leaveType by remember { mutableStateOf(StaffLeavePolicy.annualQuota.keys.first()) }
    var leaveTypeMenuOpen by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var showConfirmLeavePopup by remember { mutableStateOf(false) }

    val remaining = balance[leaveType]?.first ?: 0
    val selectedCount = selectedDates.size
    val hasEnoughBalance = selectedCount > 0 && selectedCount <= remaining

    if (showConfirmLeavePopup) {
        AlertDialog(
            onDismissRequest = { showConfirmLeavePopup = false },
            title = { Text("Confirm Leave Request", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary) },
            text = {
                Text(
                    "Are you sure you want to apply for $selectedCount day(s) of $leaveType, or would you like to check again?",
                    fontSize = 13.sp,
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmLeavePopup = false
                        onSubmitDates(leaveType, selectedDates.sorted().map { it.toString() }, reason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Apply", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmLeavePopup = false }) {
                    Text("Check Again", color = GenesisColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Select Leave Dates", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = GenesisColors.TextPrimary)
                Text("Tap any dates on the calendar (you can select multiple random dates).", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                Spacer(modifier = Modifier.height(12.dp))

                // Month + Year (up to 2030) Dropdown Row
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { monthMenuOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Text(monthNames[selectedMonth - 1], fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, fontSize = 13.sp)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GenesisColors.Primary)
                        }
                        DropdownMenu(expanded = monthMenuOpen, onDismissRequest = { monthMenuOpen = false }, modifier = Modifier.background(Color.White)) {
                            monthNames.forEachIndexed { idx, mName ->
                                DropdownMenuItem(
                                    text = { Text(mName, fontWeight = if (selectedMonth == idx + 1) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { selectedMonth = idx + 1; monthMenuOpen = false }
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { yearMenuOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            Text(selectedYear.toString(), fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary, fontSize = 13.sp)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GenesisColors.Primary)
                        }
                        DropdownMenu(expanded = yearMenuOpen, onDismissRequest = { yearMenuOpen = false }, modifier = Modifier.background(Color.White)) {
                            yearOptions.forEach { yr ->
                                DropdownMenuItem(
                                    text = { Text(yr.toString(), fontWeight = if (selectedYear == yr) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { selectedYear = yr; yearMenuOpen = false }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Multi-Date Calendar Grid
                val ym = java.time.YearMonth.of(selectedYear, selectedMonth)
                val firstDayOffset = ym.atDay(1).dayOfWeek.value % 7 // Sun = 0
                val daysInMonth = ym.lengthOfMonth()
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                        Text(
                            text = d,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                val totalCells = firstDayOffset + daysInMonth
                val rows = (totalCells + 6) / 7
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        for (c in 0 until 7) {
                            val cellIdx = r * 7 + c
                            val dayNum = cellIdx - firstDayOffset + 1
                            if (dayNum in 1..daysInMonth) {
                                val dateObj = ym.atDay(dayNum)
                                val isSel = dateObj in selectedDates
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(2.dp)
                                        .height(34.dp)
                                        .background(
                                            if (isSel) GenesisColors.Primary else Color(0xFFF8FAFC),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            selectedDates = if (isSel) selectedDates - dateObj else selectedDates + dateObj
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else GenesisColors.TextPrimary
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Selected Count + Leave Type Dropdown Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = GenesisColors.LightBlue,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text("Selected", fontSize = 10.sp, color = GenesisColors.TextSecondary)
                            Text(
                                text = "$selectedCount day(s)",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = GenesisColors.Primary
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1.35f)) {
                        OutlinedButton(
                            onClick = { leaveTypeMenuOpen = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text(
                                text = "${leaveType.removeSuffix(" Leave")} ($remaining left)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary,
                                maxLines = 1
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GenesisColors.Primary)
                        }
                        DropdownMenu(expanded = leaveTypeMenuOpen, onDismissRequest = { leaveTypeMenuOpen = false }, modifier = Modifier.background(Color.White)) {
                            StaffLeavePolicy.annualQuota.keys.forEach { type ->
                                val rem = balance[type]?.first ?: 0
                                DropdownMenuItem(
                                    text = { Text("$type ($rem left)", fontWeight = if (leaveType == type) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { leaveType = type; leaveTypeMenuOpen = false }
                                )
                            }
                        }
                    }
                }

                if (selectedCount > remaining) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Only $remaining day(s) of $leaveType available (you selected $selectedCount).",
                        fontSize = 12.sp,
                        color = GenesisColors.Emergency,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (Optional)") },
                    placeholder = { Text("Optional note...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = GenesisColors.TextPrimary)
                    }
                    Button(
                        onClick = { showConfirmLeavePopup = true },
                        enabled = hasEnoughBalance,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Apply Leave", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Principal / Admin — Staff Directory
// ----------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminStaffDirectoryTab() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    if (currentRole != AppRole.ADMIN) return

    val staffList by DiscussionRepository.staffDirectory.collectAsState()
    val attendance by DiscussionRepository.staffAttendance.collectAsState()

    val today = remember { LocalDate.now() }
    val displayFmt = remember { DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.US) }
    var selectedDate by remember { mutableStateOf(today) }
    var showDatePicker by remember { mutableStateOf(false) }

    var dateReport by remember { mutableStateOf<AdminStaffDateAttendanceReport?>(null) }
    var isLoadingDate by remember { mutableStateOf(true) }
    var dateError by remember { mutableStateOf<String?>(null) }

    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, PRESENT, LEAVE, NOT_IN
    var selectedStaff by remember { mutableStateOf<StaffMemberRecord?>(null) }
    var selectedStaffAttendance by remember { mutableStateOf<StaffAttendanceDay?>(null) }

    fun loadStaffAttendanceForDate() {
        isLoadingDate = true
        dateError = null
        DiscussionRepository.fetchAdminStaffAttendanceByDate(
            dateIso = selectedDate.toString(),
            scope = coroutineScope
        ) { res, err ->
            isLoadingDate = false
            dateReport = res
            dateError = err
        }
    }

    LaunchedEffect(selectedDate) {
        loadStaffAttendanceForDate()
    }

    if (showDatePicker) {
        val initialMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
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

    // Merge live backend date records (or fall back to local staffList when offline on Today)
    val displayRows = remember(dateReport, staffList, attendance, selectedDate) {
        val serverRecords = dateReport?.records.orEmpty()
        if (serverRecords.isNotEmpty()) {
            serverRecords.map { row ->
                val localMatch = staffList.find { it.id == row.staffId }
                val staffRec = localMatch?.copy(attendanceStatus = row.status) ?: StaffMemberRecord(
                    id = row.staffId,
                    name = row.fullName,
                    designation = row.roleTitle,
                    department = row.department,
                    attendanceStatus = row.status,
                    classesAssigned = "",
                    workloadPeriodsPerWeek = 24,
                    employeeId = row.staffCode,
                    phone = row.phone
                )
                val dayRec = StaffAttendanceDay(
                    id = "${row.staffId}_${row.dateIso}",
                    staffId = row.staffId,
                    dateLabel = if (selectedDate == today) "Today" else selectedDate.format(displayFmt),
                    checkIn = row.checkIn.ifBlank { null },
                    checkOut = row.checkOut.ifBlank { null },
                    status = row.status,
                    distanceMeters = if (row.distanceMeters > 0) row.distanceMeters else null,
                    verificationMethod = row.verificationMethod
                )
                Triple(staffRec, dayRec, row.status)
            }
        } else if (selectedDate == today) {
            val todayMap = attendance.filter { it.dateLabel == "Today" }.associateBy { it.staffId }
            staffList.map { staff ->
                val dayRec = todayMap[staff.id]
                val st = dayRec?.status?.takeIf { it.isNotBlank() } ?: staff.attendanceStatus
                Triple(staff, dayRec, st)
            }
        } else {
            emptyList()
        }
    }

    val presentCount = displayRows.count { (_, _, st) -> st.equals("Present", true) || st.equals("Late", true) }
    val leaveCount = displayRows.count { (_, _, st) -> st.equals("On Leave", true) || st.equals("Leave", true) }
    val notInCount = displayRows.count { (_, _, st) -> st.equals("Not Checked In", true) || st.equals("Absent", true) }

    val filtered = displayRows.filter { (staff, _, st) ->
        val matchesFilter = when (statusFilter) {
            "PRESENT" -> st.equals("Present", true) || st.equals("Late", true)
            "LEAVE" -> st.equals("On Leave", true) || st.equals("Leave", true)
            "NOT_IN" -> st.equals("Not Checked In", true) || st.equals("Absent", true)
            else -> true
        }
        val matchesQuery = query.isBlank() ||
            staff.name.contains(query, true) ||
            staff.department.contains(query, true) ||
            staff.subjects.contains(query, true) ||
            staff.designation.contains(query, true)
        matchesFilter && matchesQuery
    }.sortedByDescending { (_, _, st) ->
        if (st.equals("Present", true) || st.equals("Late", true)) 1 else 0
    }

    selectedStaff?.let { s ->
        StaffProfileDetailDialog(
            staff = s,
            todayAttendance = selectedStaffAttendance,
            dateLabel = if (selectedDate == today) "Today's Login" else "Login (${selectedDate.format(displayFmt)})",
            onDismiss = {
                selectedStaff = null
                selectedStaffAttendance = null
            },
            onCall = {
                if (s.phone.isNotBlank()) {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${s.phone}")))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            // Admin-Only Interactive Teacher Attendance Calendar Picker
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Teacher Attendance Date",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                        if (selectedDate != today) {
                            TextButton(
                                onClick = { selectedDate = today },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Today", fontSize = 11.5.sp, color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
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
                                .size(36.dp)
                                .background(GenesisColors.Background, RoundedCornerShape(10.dp))
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Day", tint = GenesisColors.TextPrimary)
                        }
                        Surface(
                            color = GenesisColors.LightBlue,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .clickable { showDatePicker = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedDate.format(displayFmt) + if (selectedDate == today) " (Today)" else "",
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (selectedDate.isBefore(today)) selectedDate = selectedDate.plusDays(1) },
                            enabled = selectedDate.isBefore(today),
                            modifier = Modifier
                                .size(36.dp)
                                .background(GenesisColors.Background, RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = "Next Day",
                                tint = if (selectedDate.isBefore(today)) GenesisColors.TextPrimary else GenesisColors.Border
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryStatCard("Total", displayRows.size.toString(), GenesisColors.TextPrimary, Modifier.weight(1f))
                SummaryStatCard("Present", presentCount.toString(), GenesisColors.Success, Modifier.weight(1f))
                SummaryStatCard("On Leave", leaveCount.toString(), GenesisColors.Primary, Modifier.weight(1f))
                SummaryStatCard("Not In", notInCount.toString(), GenesisColors.Emergency, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All (${displayRows.size})",
                    "PRESENT" to "Present ($presentCount)",
                    "LEAVE" to "On Leave ($leaveCount)",
                    "NOT_IN" to "Not In ($notInCount)"
                ).forEach { (key, label) ->
                    val sel = statusFilter == key
                    FilterChip(
                        selected = sel,
                        onClick = { statusFilter = key },
                        label = {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                color = if (sel) GenesisColors.Primary else GenesisColors.TextPrimary
                            )
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search name, subject or department") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (isLoadingDate && displayRows.isEmpty()) {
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
                        Text("Loading teacher attendance for ${selectedDate.format(displayFmt)}...", fontSize = 13.sp, color = GenesisColors.TextSecondary)
                    }
                }
            }
        } else if (dateError != null && displayRows.isEmpty()) {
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
                        Text(dateError!!, color = Color(0xFF991B1B), fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { loadStaffAttendanceForDate() }) {
                            Text("Retry", color = GenesisColors.Primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { "${it.first.id}_${selectedDate}" }) { (staff, dayRec, st) ->
                StaffDirectoryRow(
                    staff = staff,
                    todayAttendance = dayRec,
                    effectiveStatus = st,
                    isToday = selectedDate == today,
                    onClick = {
                        selectedStaff = staff
                        selectedStaffAttendance = dayRec
                    }
                )
            }
        }
    }
}

@Composable
private fun StaffDirectoryRow(
    staff: StaffMemberRecord,
    todayAttendance: StaffAttendanceDay? = null,
    effectiveStatus: String = staff.attendanceStatus,
    isToday: Boolean = true,
    onClick: () -> Unit
) {
    val isPresent = effectiveStatus.equals("Present", true) || effectiveStatus.equals("Late", true)
    val prefix = if (isToday) "Today's Login" else "Login"
    val loginLine = when {
        !todayAttendance?.checkIn.isNullOrBlank() -> {
            val outSuffix = todayAttendance?.checkOut?.takeIf { it.isNotBlank() }?.let { " • Out: $it" } ?: ""
            "$prefix: ${todayAttendance!!.checkIn}$outSuffix"
        }
        isPresent -> if (isToday) "Present Today" else "Present"
        effectiveStatus.equals("On Leave", true) || effectiveStatus.equals("Leave", true) -> if (isToday) "On Leave Today" else "On Leave"
        else -> if (isToday) "Not logged in today" else "Not logged in on this date"
    }
    val loginColor = when {
        !todayAttendance?.checkIn.isNullOrBlank() || isPresent -> GenesisColors.Success
        effectiveStatus.equals("On Leave", true) || effectiveStatus.equals("Leave", true) -> GenesisColors.Primary
        else -> GenesisColors.TextSecondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialAvatar(staff.name, 42)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(staff.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                Text(
                    text = "${staff.designation} • ${staff.department}",
                    fontSize = 12.sp,
                    color = GenesisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = loginColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = loginLine,
                        fontSize = 11.5.sp,
                        fontWeight = if (isPresent || !todayAttendance?.checkIn.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Normal,
                        color = loginColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            StaffStatusChip(effectiveStatus)
        }
    }
}

@Composable
private fun StaffProfileDetailDialog(
    staff: StaffMemberRecord,
    todayAttendance: StaffAttendanceDay? = null,
    dateLabel: String = "Today's Login",
    onDismiss: () -> Unit,
    onCall: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                StaffHeaderCard(staff = staff)
                Spacer(modifier = Modifier.height(12.dp))
                val todayLoginDisplay = when {
                    !todayAttendance?.checkIn.isNullOrBlank() -> {
                        val outPart = todayAttendance?.checkOut?.takeIf { it.isNotBlank() }?.let { " (Out: $it)" } ?: ""
                        "${todayAttendance!!.checkIn}$outPart"
                    }
                    staff.attendanceStatus.equals("Present", true) -> "Present"
                    else -> "Not logged in"
                }
                ProfileRow(Icons.Default.Login, dateLabel, todayLoginDisplay)
                ProfileRow(Icons.Default.Badge, "Employee ID", staff.employeeId.ifBlank { "—" })
                ProfileRow(Icons.Default.Phone, "Phone", staff.phone.ifBlank { "—" })
                ProfileRow(Icons.Default.Email, "Email", staff.email.ifBlank { "—" })
                ProfileRow(Icons.Default.School, "Qualification", staff.qualification.ifBlank { "—" })
                ProfileRow(Icons.Default.Event, "Joined", staff.joiningDate.ifBlank { "—" })
                ProfileRow(Icons.Default.Groups, "Classes", staff.classesAssigned)
                ProfileRow(Icons.Default.Schedule, "Periods / Week", staff.workloadPeriodsPerWeek.toString())
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Close", color = GenesisColors.TextPrimary)
                    }
                    Button(
                        onClick = onCall,
                        enabled = staff.phone.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Call", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Principal / Admin — Staff Attendance Register
// ----------------------------------------------------------------------------

@Composable
private fun AdminStaffAttendanceTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val staffList by DiscussionRepository.staffDirectory.collectAsState()
    val attendance by DiscussionRepository.staffAttendance.collectAsState()
    val geofence by DiscussionRepository.schoolCampusGeofence.collectAsState()
    var isCalibrating by remember { mutableStateOf(false) }

    fun calibrateFromCurrentGps() {
        isCalibrating = true
        scope.launch {
            val loc = obtainCurrentDeviceLocation(context, preferFresh = true)
            isCalibrating = false
            if (loc != null) {
                DiscussionRepository.updateSchoolCampusLocation(loc.latitude, loc.longitude, 500, context = context)
                Toast.makeText(
                    context,
                    "School 500 m center updated to current GPS!",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(context, "Turn ON GPS and try again.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val gpsCalibratePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            calibrateFromCurrentGps()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "SCHOOL CAMPUS GEOFENCE (${geofence.radiusMeters} M RADIUS)",
                        color = GenesisColors.SkyAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = geofence.schoolName,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Lat %.5f, Lng %.5f".format(geofence.latitude, geofence.longitude),
                        color = Color(0xFFDBEAFE),
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (hasFine || hasCoarse) {
                                calibrateFromCurrentGps()
                            } else {
                                gpsCalibratePermLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        },
                        enabled = !isCalibrating,
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCalibrating) "Detecting GPS..." else "Set Current GPS as School Location",
                            color = GenesisColors.Primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Today's Staff Attendance & Check-In Times", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Teachers verify fingerprint within 500 m of school. Exact check-in time & method are logged below.",
                fontSize = 12.sp,
                color = GenesisColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        items(staffList, key = { it.id }) { staff ->
            val today = attendance.find { it.staffId == staff.id && it.dateLabel == "Today" }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InitialAvatar(staff.name, 36)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(staff.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                            Text(
                                text = when {
                                    today?.checkIn != null -> {
                                        val timePart = "Captured ${today.checkIn}"
                                        val methodPart = today.verificationMethod.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                                        timePart + methodPart
                                    }
                                    else -> "Attendance not captured yet"
                                },
                                fontSize = 12.sp,
                                color = if (today?.checkIn != null) GenesisColors.Success else GenesisColors.TextSecondary,
                                fontWeight = if (today?.checkIn != null) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                        StaffStatusChip(staff.attendanceStatus)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple("Present", "P", GenesisColors.Success),
                            Triple("Absent", "A", GenesisColors.Emergency),
                            Triple("On Leave", "Leave", GenesisColors.Primary)
                        ).forEach { (status, label, color) ->
                            val selected = staff.attendanceStatus == status ||
                                (status == "Present" && staff.attendanceStatus == "Late")
                            Surface(
                                color = if (selected) color else Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) color else GenesisColors.Border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { DiscussionRepository.adminMarkStaffAttendance(staff.id, status) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else GenesisColors.TextSecondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// Principal / Admin — Leave Approvals
// ----------------------------------------------------------------------------

@Composable
private fun AdminLeaveApprovalsTab(onOpenSubstitutionHub: () -> Unit) {
    val context = LocalContext.current
    val leaves by DiscussionRepository.staffLeaveRequests.collectAsState()
    val pending = leaves.filter { it.status == "Pending" }
    val reviewed = leaves.filter { it.status != "Pending" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Text("Pending Approval (${pending.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (pending.isEmpty()) {
            item { EmptyHint("No pending leave requests") }
        }
        items(pending, key = { it.id }) { leave ->
            LeaveRequestCard(
                leave = leave,
                showStaffName = true,
                actions = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                DiscussionRepository.rejectStaffLeave(leave.id)
                                Toast.makeText(context, "Leave rejected", Toast.LENGTH_SHORT).show()
                            },
                            border = BorderStroke(1.dp, GenesisColors.Emergency),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Reject", color = GenesisColors.Emergency, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                DiscussionRepository.approveStaffLeave(leave.id)
                                Toast.makeText(
                                    context,
                                    "Approved • Substitute request created automatically",
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                        ) {
                            Text("Approve", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(18.dp))
            Text("Recently Reviewed", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
        }
        items(reviewed, key = { it.id }) { leave ->
            LeaveRequestCard(
                leave = leave,
                showStaffName = true,
                actions = {}
            )
        }
    }
}

// ----------------------------------------------------------------------------
// Shared building blocks
// ----------------------------------------------------------------------------

@Composable
private fun StaffHeaderCard(staff: StaffMemberRecord) {
    Card(
        colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = staff.name.replace(Regex("^(Mr\\.|Mrs\\.|Ms\\.|Dr\\.)\\s*"), "").take(1).uppercase(),
                    color = GenesisColors.MeteorBlack,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(staff.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(staff.designation, color = Color(0xFFDBEAFE), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Surface(color = Color(0xFF172554), shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = "${staff.staffType} Staff",
                        color = Color(0xFFBFDBFE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun ProfileRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, fontSize = 14.sp, color = GenesisColors.TextSecondary, modifier = Modifier.width(110.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = GenesisColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TimeStat(label: String, value: String) {
    Column {
        Text(label, color = Color(0xFFBFDBFE), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SummaryStatCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
            Text(label, fontSize = 12.sp, color = GenesisColors.TextSecondary)
        }
    }
}

@Composable
private fun LeaveBalanceCard(label: String, remaining: Int, total: Int, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 12.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$remaining", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GenesisColors.Primary)
                Text(" / $total", fontSize = 13.sp, color = GenesisColors.TextSecondary, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else remaining / total.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
                color = GenesisColors.Primary,
                trackColor = Color(0xFFE2E8F0)
            )
        }
    }
}

@Composable
private fun LeaveRequestCard(
    leave: StaffLeaveRequest,
    showStaffName: Boolean,
    actions: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showStaffName) leave.staffName else leave.leaveType,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Text(
                        text = buildString {
                            if (showStaffName) append("${leave.leaveType} • ")
                            append(if (leave.days == 1) leave.fromDate else "${leave.fromDate} → ${leave.toDate}")
                            append(" • ${leave.days} day${if (leave.days > 1) "s" else ""}")
                        },
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                }
                LeaveStatusChip(leave.status)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(leave.reason, fontSize = 14.sp, color = GenesisColors.TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (leave.reviewedBy.isNotBlank()) "Reviewed by ${leave.reviewedBy}" else "Applied ${leave.appliedOn}",
                    fontSize = 11.sp,
                    color = GenesisColors.TextSecondary
                )
                actions()
            }
        }
    }
}

@Composable
private fun LeaveStatusChip(status: String) {
    val (bg, fg) = when (status) {
        "Approved" -> Color(0xFFDCFCE7) to GenesisColors.Success
        "Rejected" -> Color(0xFFFEE2E2) to GenesisColors.Emergency
        else -> Color(0xFFFEF3C7) to Color(0xFFB45309)
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(status, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun StaffStatusChip(status: String) {
    val (bg, fg) = when (status) {
        "Present" -> Color(0xFFDCFCE7) to GenesisColors.Success
        "Late" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        "On Leave" -> Color(0xFFDBEAFE) to GenesisColors.Primary
        "Absent" -> Color(0xFFFEE2E2) to GenesisColors.Emergency
        else -> Color(0xFFF1F5F9) to GenesisColors.TextSecondary
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
        Text(status, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun AttendanceDayRow(title: String, subtitle: String, status: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                Text(subtitle, fontSize = 13.sp, color = GenesisColors.TextSecondary)
            }
            StaffStatusChip(status)
        }
    }
}

@Composable
private fun InitialAvatar(name: String, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .background(Color(0xFFDBEAFE), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.replace(Regex("^(Mr\\.|Mrs\\.|Ms\\.|Dr\\.)\\s*"), "").take(1).uppercase(),
            color = GenesisColors.MeteorBlack,
            fontWeight = FontWeight.Bold,
            fontSize = (sizeDp / 2.6).sp
        )
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) GenesisColors.Primary else Color(0xFFF8FAFC),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else GenesisColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun StepperButton(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (enabled) Color(0xFFEFF6FF) else Color(0xFFF1F5F9),
        shape = CircleShape,
        modifier = Modifier
            .size(36.dp)
            .clickable(enabled = enabled) { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (enabled) GenesisColors.Primary else GenesisColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = GenesisColors.TextSecondary)
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        color = GenesisColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp)
    )
}


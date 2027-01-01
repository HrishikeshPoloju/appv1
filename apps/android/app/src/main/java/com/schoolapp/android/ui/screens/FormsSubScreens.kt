package com.schoolapp.android.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.schoolapp.android.data.*
import com.schoolapp.android.ui.theme.GenesisColors

@Composable
fun LeaveApplicationScreen(
    onBack: () -> Unit,
    onSubmitLeave: (leaveType: String, startDate: String, endDate: String, reason: String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var leaveType by remember { mutableStateOf("Sick Leave") }
    var startDate by remember { mutableStateOf("") }
    var endDate by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var attachedDocNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var isSubmitted by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val resolvedNames = uris.mapIndexed { idx, uri ->
                var displayName = "Supporting_File_${idx + 1}"
                runCatching {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idxCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idxCol >= 0) displayName = cursor.getString(idxCol) ?: displayName
                        }
                    }
                }
                displayName
            }
            attachedDocNames = (attachedDocNames + resolvedNames).distinct()
        }
    }

    val leaveHistory by DiscussionRepository.leaveRequests.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Leave Application", onBack = onBack)

        if (isSubmitted) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(Color(0xFFDCFCE7), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = GenesisColors.Success, modifier = Modifier.size(38.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("Leave Application Submitted", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Your $leaveType request ($startDate to $endDate) has been sent to the Class Teacher for approval.",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                StatusChip("Pending Review")
                Spacer(modifier = Modifier.height(28.dp))
                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Back to Services", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text("Leave Type", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    listOf("Sick Leave", "Casual Leave", "Family Function").forEach { type ->
                        val selected = leaveType == type
                        Surface(
                            color = if (selected) GenesisColors.Primary else Color.White,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clickable { leaveType = type }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = type,
                                    color = if (selected) Color.White else GenesisColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Start Date", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it; errorText = null },
                    placeholder = { Text("DD MMM YYYY (e.g. 19 Nov 2026)", fontSize = 13.sp) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = GenesisColors.Primary,
                            modifier = Modifier.clickable { startDate = "19 Nov 2026" }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text("End Date", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = endDate,
                    onValueChange = { endDate = it; errorText = null },
                    placeholder = { Text("DD MMM YYYY (e.g. 20 Nov 2026)", fontSize = 13.sp) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = GenesisColors.Primary,
                            modifier = Modifier.clickable { endDate = "20 Nov 2026" }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reason for Leave", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    VoiceCaptureChipButton(
                        label = "Voice Reason",
                        promptHint = "Speak reason for student leave...",
                        isAcademicText = false,
                        onResultText = { spoken ->
                            reason = mergeVoiceText(reason, spoken)
                            errorText = null
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; errorText = null },
                    placeholder = { Text("Type or speak reason for leave...", fontSize = 13.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text("Supporting Medical / Leave Notes (Optional)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                val hasDocs = attachedDocNames.isNotEmpty()
                Surface(
                    color = if (hasDocs) Color(0xFFDCFCE7) else Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (hasDocs) GenesisColors.Success else GenesisColors.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable { docPickerLauncher.launch("*/*") }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            if (hasDocs) Icons.Default.CheckCircle else Icons.Default.UploadFile,
                            contentDescription = null,
                            tint = if (hasDocs) GenesisColors.Success else GenesisColors.Primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                attachedDocNames.size > 1 -> "Attached ${attachedDocNames.size} files (${attachedDocNames.first()} + more)"
                                attachedDocNames.size == 1 -> "Attached: ${attachedDocNames.first()} (tap to add more)"
                                else -> "Select PDF(s) or Photo(s) from Phone"
                            },
                            color = if (hasDocs) GenesisColors.Success else GenesisColors.Primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (errorText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorText!!, color = GenesisColors.Emergency, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        if (startDate.isBlank() || endDate.isBlank() || reason.isBlank()) {
                            errorText = "Please fill in Start Date, End Date, and Reason."
                        } else {
                            onSubmitLeave(leaveType, startDate, endDate, reason)
                            isSubmitted = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Submit Leave Application", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }

                if (leaveHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text("Leave Application History", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    leaveHistory.forEach { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${item.leaveType} (${item.startDate} – ${item.endDate})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(item.reason, fontSize = 12.sp, color = GenesisColors.TextSecondary)
                                }
                                StatusChip(item.status)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeeDetailsScreen(
    student: StudentProfile,
    onBack: () -> Unit,
    onPaySuccess: () -> Unit = {}
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val feeStructures by DiscussionRepository.feeStructuresFlow.collectAsState()
    val studentFeeRecords by DiscussionRepository.activeStudentFeeStatusFlow.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val isAdmin = currentRole == AppRole.ADMIN

    LaunchedEffect(activeSchool.id, student.id) {
        DiscussionRepository.fetchFeeStructuresFromBackend(coroutineScope, forceRefresh = true)
        if (!isAdmin && student.id.isNotBlank()) {
            DiscussionRepository.fetchStudentFeeStatus(student.id, coroutineScope)
        }
    }

    var editingItem by remember { mutableStateOf<FeeStructureItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deletingItem by remember { mutableStateOf<FeeStructureItem?>(null) }

    if (showAddDialog || editingItem != null) {
        AddEditFeeStructureDialog(
            existing = editingItem,
            availableClasses = availableClasses,
            onDismiss = {
                showAddDialog = false
                editingItem = null
            },
            onSave = { item ->
                DiscussionRepository.saveFeeStructure(item, coroutineScope) { ok, msg ->
                    Toast.makeText(context, msg, if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                }
                showAddDialog = false
                editingItem = null
            }
        )
    }

    deletingItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Delete Fee Structure?",
                    fontWeight = FontWeight.Bold,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "Remove the fee structure for ${itemToDelete.className} (AY ${itemToDelete.academicYear})?",
                    color = GenesisColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = itemToDelete
                        deletingItem = null
                        DiscussionRepository.deleteFeeStructure(target.id, coroutineScope) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Emergency, contentColor = Color.White)
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { deletingItem = null },
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.TextPrimary)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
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
            title = if (isAdmin) "Manage Fee Structure" else "Fee Structure",
            onBack = onBack
        )

        if (isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GenesisColors.Primary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Fee Structure", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                if (feeStructures.isEmpty()) {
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
                            Icon(
                                imageVector = Icons.Default.CurrencyRupee,
                                contentDescription = null,
                                tint = GenesisColors.Primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No Fee Structures Added Yet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap 'Add Fee Structure' above to set term-wise tuition, exam, and activity fees per class. Parents and students will see your updates live.",
                                fontSize = 12.5.sp,
                                color = GenesisColors.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    feeStructures.forEach { fee ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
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
                                            text = fee.className,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = GenesisColors.TextPrimary
                                        )
                                        Text(
                                            text = "AY ${fee.academicYear} • ${fee.termsCount} Terms / Year",
                                            fontSize = 12.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    }
                                    Surface(
                                        color = GenesisColors.LightBlue,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "₹ %,d / Term".format(fee.termTotal),
                                            color = GenesisColors.Primary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = GenesisColors.Border)

                                FeeRow("Tuition Fee", "₹ %,d".format(fee.tuitionFee))
                                Spacer(modifier = Modifier.height(6.dp))
                                FeeRow("Examination & Lab Fee", "₹ %,d".format(fee.examFee))
                                Spacer(modifier = Modifier.height(6.dp))
                                FeeRow("Sports & Activity Fee", "₹ %,d".format(fee.activityFee))
                                if (fee.otherFee > 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FeeRow(fee.otherFeeLabel.ifBlank { "Other Fee" }, "₹ %,d".format(fee.otherFee))
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Annual Total (${fee.termsCount} Terms)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = GenesisColors.TextPrimary)
                                    Text("₹ %,d".format(fee.annualTotal), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = GenesisColors.Success)
                                }

                                if (fee.notes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = fee.notes,
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { editingItem = fee },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, GenesisColors.Primary),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.Primary)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Edit", color = GenesisColors.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { deletingItem = fee },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.Emergency)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = GenesisColors.Emergency, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Delete", color = GenesisColors.Emergency, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val studentClassBase = student.classTitle.substringBefore("–").substringBefore("-").trim()
            val matchedFee = feeStructures.firstOrNull {
                it.className.equals(studentClassBase, ignoreCase = true) ||
                    it.className.equals(student.classTitle, ignoreCase = true)
            } ?: feeStructures.firstOrNull { it.className.equals("All Classes", ignoreCase = true) }

            if (matchedFee == null) {
                // Strictly show ONLY Admin-published school-isolated fee structures (no static/dummy ₹15,000 fallback)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(GenesisColors.LightBlue, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CurrencyRupee,
                                    contentDescription = null,
                                    tint = GenesisColors.Primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Fee Structure Not Published Yet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = GenesisColors.TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${activeSchool.name.ifBlank { "Your school" }} admin has not published the fee structure for ${studentClassBase.ifBlank { student.classTitle }} yet. Once published, the official breakdown will appear here.",
                                fontSize = 13.sp,
                                color = GenesisColors.TextSecondary,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            } else {
                val tuitionFee = matchedFee.tuitionFee
                val examFee = matchedFee.examFee
                val activityFee = matchedFee.activityFee
                val otherFee = matchedFee.otherFee
                val otherFeeLabel = matchedFee.otherFeeLabel.ifBlank { "Other Fee" }
                val termsCount = matchedFee.termsCount.coerceAtLeast(1)
                val termFee = matchedFee.termTotal
                val annualFee = matchedFee.annualTotal
                val academicYear = matchedFee.academicYear.ifBlank { "2026-27" }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = GenesisColors.MeteorBlack),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "${student.classTitle} • AY $academicYear",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFBFDBFE)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "₹ %,d / Term".format(termFee),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Total Annual Fee: ₹ %,d ($termsCount Terms)".format(annualFee),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFDBEAFE)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Text(
                        text = "Term Fee Breakdown",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            FeeRow("Tuition Fee", "₹ %,d".format(tuitionFee))
                            if (examFee > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                FeeRow("Examination & Lab Fee", "₹ %,d".format(examFee))
                            }
                            if (activityFee > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                FeeRow("Sports & Smart Class Fee", "₹ %,d".format(activityFee))
                            }
                            if (otherFee > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                FeeRow(otherFeeLabel, "₹ %,d".format(otherFee))
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = GenesisColors.Border)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Per Term", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
                                Text("₹ %,d".format(termFee), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = GenesisColors.Primary)
                            }
                        if (matchedFee.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = matchedFee.notes,
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "Term-Wise Fee Schedule",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = GenesisColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))

                val defaultPeriods = listOf("June – September", "October – December", "January – March", "April – May")
                (1..termsCount.coerceIn(1, 4)).forEach { termIdx ->
                    val termLabel = "Term $termIdx"
                    val periodText = defaultPeriods.getOrElse(termIdx - 1) { termLabel }
                    val record = studentFeeRecords.firstOrNull { it.termName.equals(termLabel, ignoreCase = true) }
                    val status = record?.status?.uppercase() ?: "UNPAID"
                    val (badgeBg, badgeText) = when (status) {
                        "PAID" -> Color(0xFFDCFCE7) to Color(0xFF15803D)
                        "PARTIAL" -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                        else -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(termLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(color = badgeBg, shape = RoundedCornerShape(999.dp)) {
                                            Text(
                                                text = status,
                                                color = badgeText,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(periodText, fontSize = 13.sp, color = GenesisColors.TextSecondary)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "₹ %,d".format(termFee),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = GenesisColors.Primary
                                    )
                                    if (record != null && record.paidAmount > 0 && status == "PARTIAL") {
                                        Text(
                                            text = "Paid ₹ %,d".format(record.paidAmount),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFB45309)
                                        )
                                    }
                                }
                            }
                            if (record != null && record.paidAmount > 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        downloadAndOpenFeeReceiptPdf(
                                            context = context,
                                            student = student,
                                            schoolName = activeSchool.name,
                                            record = record.copy(totalAmount = if (record.totalAmount > 0) record.totalAmount else termFee)
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFFF0FDF4),
                                        contentColor = Color(0xFF15803D)
                                    )
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Download Official Receipt PDF (${record.paymentMode.ifBlank { "Verified" }})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditFeeStructureDialog(
    existing: FeeStructureItem?,
    availableClasses: List<SchoolClass>,
    onDismiss: () -> Unit,
    onSave: (FeeStructureItem) -> Unit
) {
    val context = LocalContext.current
    val classPresets = remember(availableClasses) {
        val dynamic = availableClasses.map { it.name.substringBefore("–").substringBefore("-").trim() }
            .filter { it.isNotBlank() }
            .distinct()
        (listOf("All Classes") + dynamic).distinct()
    }

    var className by remember { mutableStateOf(existing?.className ?: classPresets.firstOrNull() ?: "All Classes") }
    var academicYear by remember { mutableStateOf(existing?.academicYear ?: "2026-27") }
    var tuitionText by remember { mutableStateOf(if (existing != null) existing.tuitionFee.toString() else "12000") }
    var examText by remember { mutableStateOf(if (existing != null) existing.examFee.toString() else "1500") }
    var activityText by remember { mutableStateOf(if (existing != null) existing.activityFee.toString() else "1000") }
    var otherLabel by remember { mutableStateOf(existing?.otherFeeLabel ?: "") }
    var otherText by remember { mutableStateOf(if ((existing?.otherFee ?: 0) > 0) existing!!.otherFee.toString() else "") }
    var termsCount by remember { mutableIntStateOf(existing?.termsCount ?: 3) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }
    var attachedFileName by remember { mutableStateOf("") }
    var attachedIsPdf by remember { mutableStateOf(false) }

    fun queryDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty().ifBlank { fallback }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            attachedUri = uri
            attachedIsPdf = false
            attachedFileName = queryDisplayName(uri, "fee_structure_photo.jpg")
        }
    }
    val pdfPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            attachedUri = uri
            attachedIsPdf = true
            attachedFileName = queryDisplayName(uri, "fee_structure.pdf")
        }
    }

    val tuitionVal = tuitionText.filter { it.isDigit() }.toIntOrNull() ?: 0
    val examVal = examText.filter { it.isDigit() }.toIntOrNull() ?: 0
    val activityVal = activityText.filter { it.isDigit() }.toIntOrNull() ?: 0
    val otherVal = otherText.filter { it.isDigit() }.toIntOrNull() ?: 0
    val termTotal = tuitionVal + examVal + activityVal + otherVal
    val annualTotal = termTotal * termsCount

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
                    title = if (existing == null) "Add Fee Structure" else "Modify Fee Structure",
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
                                .weight(0.85f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.TextPrimary)
                        ) {
                            Text(
                                text = "Cancel",
                                color = GenesisColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                if (className.trim().isBlank()) {
                                    Toast.makeText(context, "Please enter a class name", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val finalNotes = buildString {
                                    val base = notes.trim()
                                    if (base.isNotBlank()) append(base)
                                    if (attachedUri != null && attachedFileName.isNotBlank()) {
                                        if (isNotEmpty()) append("\n")
                                        append(if (attachedIsPdf) "PDF Attached: $attachedFileName" else "Photo Attached: $attachedFileName")
                                    }
                                }
                                onSave(
                                    FeeStructureItem(
                                        id = existing?.id ?: "",
                                        className = className.trim(),
                                        academicYear = academicYear.trim().ifBlank { "2026-27" },
                                        tuitionFee = tuitionVal,
                                        examFee = examVal,
                                        activityFee = activityVal,
                                        otherFee = otherVal,
                                        otherFeeLabel = otherLabel.trim(),
                                        termsCount = termsCount,
                                        notes = finalNotes
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1.35f)
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary, contentColor = Color.White)
                        ) {
                            Text(
                                text = if (existing == null) "Save Fee Structure" else "Update Fee",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                        Text("Select Class", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            classPresets.forEach { preset ->
                                val sel = className.equals(preset, ignoreCase = true)
                                FilterChip(
                                    selected = sel,
                                    onClick = { className = preset },
                                    label = {
                                        Text(
                                            text = preset,
                                            fontSize = 12.sp,
                                            color = if (sel) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                    }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = className,
                                onValueChange = { className = it },
                                label = { Text("Class Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = academicYear,
                                onValueChange = { academicYear = it },
                                label = { Text("Year") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = tuitionText,
                            onValueChange = { tuitionText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Tuition Fee / Term (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = examText,
                                onValueChange = { examText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Exam & Lab (₹)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = activityText,
                                onValueChange = { activityText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Sports / Activity (₹)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = otherLabel,
                                onValueChange = { otherLabel = it },
                                label = { Text("Extra Fee Name (Opt.)") },
                                placeholder = { Text("e.g. Computer") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = otherText,
                                onValueChange = { otherText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Amount (₹)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Text("Terms Per Year", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1, 2, 3, 4).forEach { t ->
                                val sel = termsCount == t
                                FilterChip(
                                    selected = sel,
                                    onClick = { termsCount = t },
                                    label = {
                                        Text(
                                            text = "$t ${if (t == 1) "Term" else "Terms"}",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            color = if (sel) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes / Instructions (Optional)") },
                            placeholder = { Text("e.g. 10% sibling discount applicable") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                // Gallery Photo & PDF Attachment Card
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
                        Text(
                            text = "Attach Fee Chart Photo or PDF (Optional)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { photoPickerLauncher.launch("image/*") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GenesisColors.Primary)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gallery Photo", color = GenesisColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { pdfPickerLauncher.launch("application/pdf") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GenesisColors.Teal)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Select PDF", color = GenesisColors.Teal, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                            }
                        }

                        if (attachedUri != null) {
                            Surface(
                                color = GenesisColors.LightBlue,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (attachedIsPdf) Icons.Default.PictureAsPdf else Icons.Default.Image,
                                                contentDescription = null,
                                                tint = GenesisColors.Primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = attachedFileName,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = GenesisColors.TextPrimary,
                                                maxLines = 1
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                attachedUri = null
                                                attachedFileName = ""
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = GenesisColors.Emergency, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (!attachedIsPdf) {
                                        AsyncImage(
                                            model = attachedUri,
                                            contentDescription = "Selected Fee Photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Summary Pill
                Surface(
                    color = GenesisColors.LightBlue,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Per Term", fontSize = 11.5.sp, color = GenesisColors.TextSecondary)
                            Text("₹ %,d".format(termTotal), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = GenesisColors.Primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Annual ($termsCount Terms)", fontSize = 11.5.sp, color = GenesisColors.TextSecondary)
                            Text("₹ %,d".format(annualTotal), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = GenesisColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeeRow(label: String, amount: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = GenesisColors.TextSecondary)
        Text(amount, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextPrimary)
    }
}

@Composable
fun TransportPassScreen(
    student: StudentProfile,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Bus Transport Pass", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Assigned Bus Route", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = GenesisColors.Primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(student.busRoute, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Verified RFID Boarding Pass Active", fontSize = 12.sp, color = GenesisColors.Success, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 14.dp), color = GenesisColors.Border)

                    Text("Boarding Stop", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Place, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(student.pickupStop, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Morning Pickup", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(student.pickupTime, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Afternoon Drop", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(student.dropTime, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    OutlinedButton(
                        onClick = {
                            Toast.makeText(context, "Stop change request submitted to Transport Officer.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GenesisColors.Primary)
                    ) {
                        Icon(Icons.Default.DirectionsBus, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Request Stop / Route Change", color = GenesisColors.Primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        "Transport Helpline: +91 40 2345 6789 (Available 6:30 AM – 5:00 PM on working days).",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryRenewalScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val books by DiscussionRepository.libraryBooks.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Library Book Renewal", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("Issued Library Books", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(10.dp))

            books.forEach { book ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(book.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Author: ${book.author}", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                            }
                            StatusChip(if (book.isRenewed) "Approved" else "Due Soon")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Issued: ${book.issueDate} • Due: ${book.dueDate}", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { DiscussionRepository.renewLibraryBook(book.id) },
                            enabled = !book.isRenewed,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text(
                                text = if (book.isRenewed) "Renewed for 14 Days" else "Request 14-Day Renewal",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateStudentProfileScreen(
    student: StudentProfile,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var phone by remember(student.id) { mutableStateOf(student.parentPhone) }
    var email by remember(student.id) { mutableStateOf(student.parentEmail) }
    var address by remember(student.id) { mutableStateOf(student.address) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Student & Parent Profile", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = student.avatarUrl,
                contentDescription = student.fullName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .border(3.dp, GenesisColors.Primary, CircleShape)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(student.fullName, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
            Text("${student.classTitle} • ID #${student.studentCode}", fontSize = 13.sp, color = GenesisColors.TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = Color(0xFFDCFCE7),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "🔒 Official Class & Section Verified",
                    color = GenesisColors.Success,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Parent Contact Number *", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        leadingIcon = { Icon(Icons.Default.Call, contentDescription = null, tint = GenesisColors.Success) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text("Parent Email Address (Optional)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        placeholder = { Text("parent.email@gmail.com (Optional)", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = GenesisColors.Primary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Residential Address *", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                        VoiceCaptureChipButton(
                            label = "Voice Address",
                            promptHint = "Speak residential address...",
                            isAcademicText = false,
                            onResultText = { spoken -> address = mergeVoiceText(address, spoken.removeSuffix("?")) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FetchCurrentLocationButton(
                        onAddressFetched = { gpsAddress ->
                            address = gpsAddress
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, tint = GenesisColors.Primary) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Button(
                onClick = {
                    if (phone.count { it.isDigit() } < 10) {
                        Toast.makeText(context, "Please enter a valid 10-digit Parent Contact number.", Toast.LENGTH_SHORT).show()
                    } else {
                        DiscussionRepository.updateActiveStudentProfile(phone.trim(), email.trim(), address.trim(), context)
                        Toast.makeText(context, "Parent contact & address saved!", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
            ) {
                Text("Save Contact & Address", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ComplaintSuggestionScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var category by remember { mutableStateOf("Academic") }
    var priority by remember { mutableStateOf("Normal") }
    var message by remember { mutableStateOf("") }
    var createdTicketId by remember { mutableStateOf<String?>(null) }

    val tickets by DiscussionRepository.helpdeskTickets.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Parent Helpdesk & Suggestions", onBack = onBack)

        if (createdTicketId != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GenesisColors.Success, modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(14.dp))
                Text("Helpdesk Ticket Registered", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Your feedback has been routed to the Principal's Desk under Ticket #$createdTicketId. Expected response within 24 working hours.",
                    fontSize = 13.sp,
                    color = GenesisColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        createdTicketId = null
                        message = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("View Ticket Status", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text("Department Category", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Academic", "Transport", "Accounts / Fees", "Facilities", "Safety").forEach { cat ->
                        SubjectChip(label = cat, selected = category == cat, onClick = { category = cat })
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Priority Level", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Normal", "High Priority", "Urgent").forEach { p ->
                        val activeCol = if (p == "Urgent") GenesisColors.Emergency else GenesisColors.Primary
                        SubjectChip(label = p, selected = priority == p, activeColor = activeCol, onClick = { priority = p })
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Your Concern or Suggestion", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    VoiceCaptureChipButton(
                        label = "Voice Dictate",
                        promptHint = "Speak your message or suggestion clearly...",
                        isAcademicText = false,
                        onResultText = { spoken -> message = mergeVoiceText(message, spoken) }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    placeholder = { Text("Share your concern or suggestion confidentially with school management...", fontSize = 13.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        if (message.isNotBlank()) {
                            val ticket = DiscussionRepository.submitHelpdeskTicket(category, priority, message)
                            createdTicketId = ticket.ticketId
                        }
                    },
                    enabled = message.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Submit to Principal's Desk", color = Color.White, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = "My Submitted Complaints (${tickets.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = GenesisColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (tickets.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No complaints or suggestions submitted yet.",
                            fontSize = 13.sp,
                            color = GenesisColors.TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    tickets.forEach { t ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${t.ticketId} • ${t.category}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = GenesisColors.Primary
                                    )
                                    StatusChip(t.status)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = t.message,
                                    fontSize = 13.sp,
                                    color = GenesisColors.TextPrimary,
                                    lineHeight = 19.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Priority: ${t.priority}",
                                    fontSize = 11.5.sp,
                                    color = GenesisColors.TextSecondary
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
fun AdminReviewRequestScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val requests by DiscussionRepository.leaveRequests.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Staff Leave & Request Approvals", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("Student Leave & Service Requests", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(10.dp))

            requests.forEach { req ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(req.studentName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            StatusChip(req.status)
                        }
                        Text("${req.className} • ${req.leaveType}", fontSize = 12.sp, color = GenesisColors.Primary, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Dates: ${req.startDate} to ${req.endDate}", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                        Text("Reason: ${req.reason}", fontSize = 13.sp, color = GenesisColors.TextPrimary)

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { DiscussionRepository.updateLeaveStatus(req.id, "Approved") },
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Approve", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = { DiscussionRepository.updateLeaveStatus(req.id, "Rejected") },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, GenesisColors.Emergency),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GenesisColors.Emergency),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Reject", color = GenesisColors.Emergency, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}


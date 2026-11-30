package com.schoolapp.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.schoolapp.android.data.*
import com.schoolapp.android.ui.theme.GenesisColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ============================================================================
// TEACHER AUTOMATED MARKS ENGINE (NO EXCEL • SINGLE-ENTRY -> AUTO REPORT CARDS)
//  Teacher enters marks once -> System automatically:
//   1) Calculates Totals
//   2) Calculates Percentages
//   3) Assigns Grades per School Rules
//   4) Generates Report Cards (PDF)
//   5) Updates Student Performance History
//   6) Publishes Results to Students/Parents only after Approval
// ============================================================================

@Composable
fun TeacherMarksAutomationScreen(
    onBack: () -> Unit = {},
    showBackButton: Boolean = true,
    onOpenChatGPT: (String?, Uri?) -> Unit = { _, _ -> }
) {
    if (showBackButton) {
        BackHandler { onBack() }
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()
    val roster by DiscussionRepository.sectionStudentRoster.collectAsState()
    val allSheets by DiscussionRepository.studentExamSheets.collectAsState()
    val availableExams by DiscussionRepository.availableExamsFlow.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Enter Marks, 1: Report Cards & Approval
    var selectedExam by remember { mutableStateOf("Final Annual Exam") }
    var examDropdownOpen by remember { mutableStateOf(false) }

    var showCreateExamDialog by remember { mutableStateOf(false) }
    var newExamNameInput by remember { mutableStateOf("") }

    var showCreateSubjectDialog by remember { mutableStateOf(false) }
    var newSubjectNameInput by remember { mutableStateOf("") }
    var newSubjectMaxMarksInput by remember { mutableStateOf("100") }
    var subjectDropdownOpen by remember { mutableStateOf(false) }

    var showGradeScaleDialog by remember { mutableStateOf(false) }

    // --- Photo-to-Marks via ChatGPT Redirect (Zero API cost, Zero photo storage) ---
    var showPhotoAutoFillDialog by remember { mutableStateOf(false) }
    var selectedMarksPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var capturedMarksBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pastedChatGptReply by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { clearTransientChatGptShareFiles(context) }
    }

    val marksGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedMarksPhotoUri = uri
            capturedMarksBitmap = null
            Toast.makeText(context, "Marks sheet photo selected", Toast.LENGTH_SHORT).show()
        }
    }

    val marksCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            capturedMarksBitmap = bitmap
            selectedMarksPhotoUri = null
            Toast.makeText(context, "Marks sheet photo captured", Toast.LENGTH_SHORT).show()
        }
    }

    val classSubjects = classSubjectsMap[selectedClass.id]
        ?: DiscussionRepository.getSubjectsForClass(selectedClass.id)
    var selectedSubject by remember(selectedClass.id, classSubjects) {
        mutableStateOf(classSubjects.firstOrNull() ?: "Mathematics")
    }
    var maxMarksInput by remember(selectedExam) {
        mutableStateOf(if (selectedExam.startsWith("Unit Test")) "25" else "100")
    }

    val classRoster = remember(roster, selectedClass.id) {
        roster.filter { it.classId == selectedClass.id && it.verificationStatus != "BLOCKED" }
    }

    val classSheetsForExam = remember(allSheets, selectedClass.id, selectedExam) {
        allSheets.filter { it.classId == selectedClass.id && it.examName == selectedExam }
    }

    // Local draft marks state keyed by studentId for current (classId, exam, subject)
    val draftMarks = remember(selectedClass.id, selectedExam, selectedSubject, classRoster, classSheetsForExam) {
        mutableStateMapOf<String, String>().apply {
            classRoster.forEach { stu ->
                val existingSheet = classSheetsForExam.find { it.studentId == stu.id }
                val existingVal = existingSheet?.subjectMarks?.get(selectedSubject)
                put(stu.id, existingVal?.toString() ?: "")
            }
        }
    }

    var autoFillSummary by remember(selectedClass.id, selectedExam, selectedSubject) {
        mutableStateOf<MarksAutoFillSummary?>(null)
    }
    var autoFilledStudentIds by remember(selectedClass.id, selectedExam, selectedSubject) {
        mutableStateOf<Set<String>>(emptySet())
    }

    // --- Clean 2-Step Photo Marks Auto-Fill Dialog (ChatGPT Redirect + Paste) ---
    if (showPhotoAutoFillDialog) {
        val maxInt = maxMarksInput.toIntOrNull()?.coerceAtLeast(1) ?: 100
        val hasPhoto = selectedMarksPhotoUri != null || capturedMarksBitmap != null
        val extractionPrompt = remember(selectedClass.name, selectedExam, selectedSubject, maxInt, classRoster) {
            buildChatGptMarksExtractionPrompt(
                className = selectedClass.name,
                examName = selectedExam,
                subject = selectedSubject,
                maxMarks = maxInt,
                roster = classRoster
            )
        }

        Dialog(
            onDismissRequest = { showPhotoAutoFillDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Fill Marks from Photo",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GenesisColors.TextPrimary
                            )
                            Text(
                                text = "${selectedClass.name} • $selectedSubject • Max $maxInt",
                                fontSize = 12.sp,
                                color = GenesisColors.Primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showPhotoAutoFillDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = GenesisColors.TextSecondary
                            )
                        }
                    }

                    // STEP 1: Pick Photo & Open ChatGPT
                    Surface(
                        color = Color(0xFFF8FAFF),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFDBEAFE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(GenesisColors.Primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("1", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Send Marks Photo to ChatGPT",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.TextPrimary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { marksCameraLauncher.launch() },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.White,
                                        contentColor = GenesisColors.Primary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Camera",
                                        tint = GenesisColors.Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Camera", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                                }

                                OutlinedButton(
                                    onClick = { marksGalleryLauncher.launch("image/*") },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.White,
                                        contentColor = GenesisColors.Primary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoLibrary,
                                        contentDescription = "Gallery",
                                        tint = GenesisColors.Primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Gallery", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                                }
                            }

                            if (hasPhoto) {
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (capturedMarksBitmap != null) {
                                            Image(
                                                bitmap = capturedMarksBitmap!!.asImageBitmap(),
                                                contentDescription = "Marks photo preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        } else if (selectedMarksPhotoUri != null) {
                                            AsyncImage(
                                                model = selectedMarksPhotoUri,
                                                contentDescription = "Marks photo preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Marks sheet ready",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GenesisColors.TextPrimary
                                            )
                                            Text(
                                                text = "Never uploaded or saved on server",
                                                fontSize = 11.sp,
                                                color = GenesisColors.TextSecondary
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                selectedMarksPhotoUri = null
                                                capturedMarksBitmap = null
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove photo",
                                                tint = GenesisColors.TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Marks Extraction Prompt", extractionPrompt))
                                    val shareUri = selectedMarksPhotoUri
                                        ?: capturedMarksBitmap?.let { createTransientShareUri(context, it) }
                                    val msg = if (shareUri != null) {
                                        "Opening ChatGPT with photo (prompt copied — paste if needed)"
                                    } else {
                                        "Prompt copied & opening ChatGPT — attach your marks photo there"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    onOpenChatGPT(extractionPrompt, shareUri)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GenesisColors.Primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasPhoto) "Open ChatGPT with Photo" else "Open ChatGPT (Attach There)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            Text(
                                text = "Includes ${classRoster.size} class students so ChatGPT matches names accurately.",
                                fontSize = 11.sp,
                                color = GenesisColors.TextSecondary
                            )
                        }
                    }

                    // STEP 2: Paste ChatGPT Reply & Auto-Fill
                    Surface(
                        color = Color(0xFFF0FDF4),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(GenesisColors.Success, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("2", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Paste ChatGPT Reply",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.TextPrimary
                                    )
                                }

                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier.clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        if (clipText.isBlank()) {
                                            Toast.makeText(context, "Clipboard is empty — copy ChatGPT's reply first", Toast.LENGTH_SHORT).show()
                                        } else {
                                            pastedChatGptReply = clipText
                                            Toast.makeText(context, "Pasted from clipboard", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentPaste,
                                            contentDescription = "Paste",
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Paste",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF15803D)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = pastedChatGptReply,
                                onValueChange = { pastedChatGptReply = it },
                                placeholder = {
                                    Text(
                                        text = "Copy ChatGPT's output & tap Paste:\n1 | Aarav Sharma | 87\n2 | Diya Patel | 92",
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary,
                                        lineHeight = 17.sp
                                    )
                                },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = GenesisColors.Success,
                                    unfocusedBorderColor = Color(0xFFBBF7D0)
                                ),
                                trailingIcon = {
                                    if (pastedChatGptReply.isNotEmpty()) {
                                        IconButton(onClick = { pastedChatGptReply = "" }) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear",
                                                tint = GenesisColors.TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    if (pastedChatGptReply.isBlank()) {
                                        Toast.makeText(context, "Paste ChatGPT's response first", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val result = parseChatGptMarksResponse(
                                        rawText = pastedChatGptReply,
                                        roster = classRoster,
                                        maxMarks = maxInt
                                    )
                                    if (result.matchedMarks.isEmpty()) {
                                        Toast.makeText(
                                            context,
                                            "Could not match student marks. Paste lines like '1 | Name | 85'.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        result.matchedMarks.forEach { (studentId, mark) ->
                                            draftMarks[studentId] = mark.toString()
                                        }
                                        autoFilledStudentIds = result.matchedMarks.keys
                                        autoFillSummary = result
                                        pastedChatGptReply = ""
                                        showPhotoAutoFillDialog = false
                                        Toast.makeText(
                                            context,
                                            "Auto-filled ${result.matchedMarks.size}/${classRoster.size} students! Review & tap Save.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GenesisColors.Success,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Auto-Fill Student Marks",
                                    color = Color.White,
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

    // --- Create New Exam Dialog ---
    if (showCreateExamDialog) {
        Dialog(onDismissRequest = { showCreateExamDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Assignment, contentDescription = null, tint = GenesisColors.Primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Create New Exam",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Add a new exam or assessment cycle for your school.",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = newExamNameInput,
                        onValueChange = { newExamNameInput = it },
                        label = { Text("Exam Name (e.g. Unit Test 3, Pre-Board 1)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Suggestions:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Unit Test 3", "Midterm Exam", "Pre-Board 1").forEach { suggestion ->
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { newExamNameInput = suggestion }
                            ) {
                                Text(
                                    text = suggestion,
                                    fontSize = 11.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCreateExamDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                val clean = newExamNameInput.trim()
                                if (clean.isNotBlank()) {
                                    DiscussionRepository.addNewExamName(clean)
                                    selectedExam = clean
                                    Toast.makeText(context, "Created exam: $clean", Toast.LENGTH_SHORT).show()
                                    showCreateExamDialog = false
                                }
                            },
                            enabled = newExamNameInput.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Create Exam", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // --- Create New Subject Dialog ---
    if (showCreateSubjectDialog) {
        Dialog(onDismissRequest = { showCreateSubjectDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = GenesisColors.Primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Add New Subject",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Adding to ${selectedClass.name}",
                        fontSize = 12.sp,
                        color = GenesisColors.Primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = newSubjectNameInput,
                        onValueChange = { newSubjectNameInput = it },
                        label = { Text("Subject Name (e.g. Sanskrit, AI, EVS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Suggestions:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Hindi", "Sanskrit", "AI & Robotics", "EVS").forEach { suggestion ->
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { newSubjectNameInput = suggestion }
                            ) {
                                Text(
                                    text = suggestion,
                                    fontSize = 11.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCreateSubjectDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                val clean = newSubjectNameInput.trim()
                                if (clean.isNotBlank()) {
                                    DiscussionRepository.addSubjectToClass(
                                        classId = selectedClass.id,
                                        subjectName = clean,
                                        maxMarks = newSubjectMaxMarksInput.toIntOrNull() ?: 100
                                    )
                                    selectedSubject = clean
                                    Toast.makeText(context, "Added $clean to ${selectedClass.name}", Toast.LENGTH_SHORT).show()
                                    showCreateSubjectDialog = false
                                }
                            },
                            enabled = newSubjectNameInput.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Text("Add Subject", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // --- View Grade Rules & Marks Range Dialog for Selected Exam ---
    if (showGradeScaleDialog) {
        val maxInt = maxMarksInput.toIntOrNull()?.coerceAtLeast(1) ?: 100
        var testMarkInput by remember { mutableStateOf("") }
        val testMarkInt = testMarkInput.toIntOrNull()?.coerceIn(0, maxInt)
        val testGrade = testMarkInt?.let { SchoolGradingPolicy.assignGrade((it * 100.0) / maxInt) }

        data class GradeTier(
            val grade: String,
            val minPct: Double,
            val maxPct: Double,
            val badgeColor: Color,
            val bgColor: Color,
            val remarks: String
        )

        val tiers = listOf(
            GradeTier("A1", 91.0, 100.0, Color(0xFF15803D), Color(0xFFDCFCE7), "Outstanding"),
            GradeTier("A2", 81.0, 90.0, Color(0xFF16A34A), Color(0xFFF0FDF4), "Excellent"),
            GradeTier("B1", 71.0, 80.0, Color(0xFF2563EB), Color(0xFFDBEAFE), "Very Good"),
            GradeTier("B2", 61.0, 70.0, Color(0xFF0284C7), Color(0xFFE0F2FE), "Good"),
            GradeTier("C1", 51.0, 60.0, Color(0xFFD97706), Color(0xFFFEF3C7), "Satisfactory"),
            GradeTier("C2", 41.0, 50.0, Color(0xFFEA580C), Color(0xFFFFEDD5), "Average"),
            GradeTier("D", 33.0, 40.0, Color(0xFF9333EA), Color(0xFFF3E8FF), "Passing Grade"),
            GradeTier("E", 0.0, 32.0, Color(0xFFDC2626), Color(0xFFFEE2E2), "Needs Improvement")
        )

        Dialog(onDismissRequest = { showGradeScaleDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Top Row: Title + Close (X)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Grading Scale & Marks Range",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$selectedExam • Max Marks: $maxInt",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GenesisColors.Primary
                            )
                        }
                        IconButton(
                            onClick = { showGradeScaleDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = GenesisColors.TextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Grades for $selectedExam ($selectedSubject) are auto-calculated according to school policy based on $maxInt max marks:",
                            fontSize = 11.sp,
                            color = GenesisColors.TextSecondary,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Table Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF1F5F9), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Grade", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary, modifier = Modifier.width(42.dp))
                        Text("Marks Range", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary, modifier = Modifier.weight(1.3f))
                        Text("% Range", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary, modifier = Modifier.weight(1.1f))
                        Text("Remarks", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary, modifier = Modifier.weight(1.3f))
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Grade Rows
                    tiers.forEach { tier ->
                        val minMark = kotlin.math.round((tier.minPct * maxInt) / 100.0).toInt().coerceIn(0, maxInt)
                        val maxMark = kotlin.math.round((tier.maxPct * maxInt) / 100.0).toInt().coerceIn(0, maxInt)
                        val rangeDisplay = if (tier.grade == "E") {
                            val upper = kotlin.math.max(0, kotlin.math.round((32.0 * maxInt) / 100.0).toInt())
                            "0 – $upper"
                        } else {
                            "$minMark – $maxMark"
                        }
                        val pctDisplay = if (tier.grade == "E") "< 33%" else "${tier.minPct.toInt()}%–${tier.maxPct.toInt()}%"

                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFFF1F5F9)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = tier.bgColor,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, tier.badgeColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.width(36.dp)
                                ) {
                                    Text(
                                        text = tier.grade,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tier.badgeColor,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = rangeDisplay,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.TextPrimary,
                                    modifier = Modifier.weight(1.3f)
                                )
                                Text(
                                    text = pctDisplay,
                                    fontSize = 11.sp,
                                    color = GenesisColors.TextSecondary,
                                    modifier = Modifier.weight(1.1f)
                                )
                                Text(
                                    text = tier.remarks,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tier.badgeColor,
                                    modifier = Modifier.weight(1.3f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quick Interactive Mark Tester
                    Surface(
                        color = Color(0xFFEFF6FF),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "🎯 Live Mark-to-Grade Calculator",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.Primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = testMarkInput,
                                    onValueChange = { raw ->
                                        testMarkInput = raw.filter { it.isDigit() }.take(3)
                                    },
                                    placeholder = { Text("Test mark (0-$maxInt)", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                if (testGrade != null && testMarkInt != null) {
                                    val pct = (testMarkInt * 100.0) / maxInt
                                    Surface(
                                        color = Color(0xFFDCFCE7),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0xFF86EFAC))
                                    ) {
                                        Text(
                                            text = "Grade: $testGrade (%.0f%%)".format(pct),
                                            color = Color(0xFF15803D),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { showGradeScaleDialog = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        if (showBackButton) {
            SubScreenTopBar(title = "Marks & Report Card Automation", onBack = onBack)
        } else {
            Surface(
                color = GenesisColors.MeteorBlack,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = "Marks & Auto Report Cards",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Enter marks once • Auto totals, %, grades & approval",
                        fontSize = 12.sp,
                        color = GenesisColors.SkyAccent
                    )
                }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            val pendingApprovalCount = classSheetsForExam.count { !it.isApproved }
            listOf(
                "Enter Marks Once",
                if (pendingApprovalCount > 0) "Approve & Publish ($pendingApprovalCount)" else "Report Cards"
            ).forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) GenesisColors.Primary else GenesisColors.TextSecondary
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 90.dp)
        ) {
            // Class & Exam Selector Bar
            item {
                ClassSectionDropdownButton(
                    selectedClass = selectedClass,
                    availableClasses = availableClasses,
                    onClassSelected = { cls ->
                        DiscussionRepository.switchClass(cls, coroutineScope)
                    },
                    label = "Class & Section"
                )
                Spacer(modifier = Modifier.height(10.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { examDropdownOpen = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Exam", fontSize = 11.sp, color = GenesisColors.TextSecondary)
                                Text(selectedExam, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                            }
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Select Exam", tint = GenesisColors.Primary)
                        }
                    }

                    DropdownMenu(
                        expanded = examDropdownOpen,
                        onDismissRequest = { examDropdownOpen = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        availableExams.forEach { examTitle ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = examTitle,
                                            fontWeight = if (examTitle == selectedExam) FontWeight.Bold else FontWeight.Normal,
                                            color = if (examTitle == selectedExam) GenesisColors.Primary else GenesisColors.TextPrimary
                                        )
                                        if (examTitle == selectedExam) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = GenesisColors.Primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    selectedExam = examTitle
                                    examDropdownOpen = false
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = GenesisColors.Primary)
                            },
                            text = {
                                Text(
                                    text = "➕ Create New Exam",
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            onClick = {
                                examDropdownOpen = false
                                newExamNameInput = ""
                                showCreateExamDialog = true
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                // Quick Button to open the Grading Scale & Marks Range pop-up for the selected exam
                Surface(
                    color = Color(0xFFF0FDF4),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showGradeScaleDialog = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Grade, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Grading Scale & Marks Range ($selectedExam)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("View", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (selectedTab == 0) {
                // TAB 0: FAST BATCH SUBJECT MARK ENTRY (NO EXCEL NEEDED)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Subject", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextSecondary)
                        TextButton(
                            onClick = {
                                newSubjectNameInput = ""
                                newSubjectMaxMarksInput = "100"
                                showCreateSubjectDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Add Subject", color = GenesisColors.Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { subjectDropdownOpen = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.MenuBook,
                                        contentDescription = null,
                                        tint = GenesisColors.Primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = selectedSubject,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GenesisColors.TextPrimary
                                    )
                                }
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Select Subject", tint = GenesisColors.TextSecondary)
                            }
                        }

                        DropdownMenu(
                            expanded = subjectDropdownOpen,
                            onDismissRequest = { subjectDropdownOpen = false },
                            modifier = Modifier.background(Color.White)
                        ) {
                            classSubjects.forEach { subj ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = subj,
                                                fontWeight = if (subj == selectedSubject) FontWeight.Bold else FontWeight.Normal,
                                                color = if (subj == selectedSubject) GenesisColors.Primary else GenesisColors.TextPrimary
                                            )
                                            if (subj == selectedSubject) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = GenesisColors.Primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedSubject = subj
                                        subjectDropdownOpen = false
                                    }
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = GenesisColors.Primary)
                                },
                                text = {
                                    Text(
                                        text = "➕ Create New Subject",
                                        color = GenesisColors.Primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    subjectDropdownOpen = false
                                    newSubjectNameInput = ""
                                    newSubjectMaxMarksInput = "100"
                                    showCreateSubjectDialog = true
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Max Marks for $selectedSubject",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Text(
                                        text = "Type custom max marks or tap presets",
                                        fontSize = 11.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }

                                OutlinedTextField(
                                    value = maxMarksInput,
                                    onValueChange = { input ->
                                        val filtered = input.filter { it.isDigit() }.take(4)
                                        maxMarksInput = filtered
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.width(96.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    textStyle = LocalTextStyle.current.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = GenesisColors.Primary
                                    ),
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Custom Max Marks",
                                            tint = GenesisColors.TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Quick Presets:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.TextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("20", "25", "50", "80", "100").forEach { preset ->
                                        val active = maxMarksInput == preset
                                        Surface(
                                            color = if (active) GenesisColors.Primary else Color(0xFFF8FAFC),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, if (active) GenesisColors.Primary else GenesisColors.Border),
                                            modifier = Modifier.clickable { maxMarksInput = preset }
                                        ) {
                                            Text(
                                                text = preset,
                                                color = if (active) Color.White else GenesisColors.TextPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Clean 1-Tap Entry Point for Photo-to-Marks via ChatGPT Redirect
                    if (classRoster.isNotEmpty()) {
                        Surface(
                            color = Color(0xFFF5F3FF),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFDDD6FE)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPhotoAutoFillDialog = true }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(Color(0xFFEDE9FE), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DocumentScanner,
                                        contentDescription = "Auto-Fill Marks from Photo",
                                        tint = Color(0xFF6D28D9),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Auto-Fill Marks from Photo",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF3B0764)
                                    )
                                    Text(
                                        text = "Upload marks sheet to ChatGPT & paste reply",
                                        fontSize = 11.sp,
                                        color = Color(0xFF5B21B6),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = GenesisColors.Primary,
                                    shape = RoundedCornerShape(9.dp)
                                ) {
                                    Text(
                                        text = "Scan",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Compact dismissible result banner after Auto-Fill
                        autoFillSummary?.let { summary ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = Color(0xFFECFDF5),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF047857),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val detailParts = buildList {
                                            add("${summary.matchedMarks.size}/${classRoster.size} auto-filled")
                                            if (summary.absentCount > 0) add("${summary.absentCount} absent")
                                            val missing = classRoster.size - summary.matchedMarks.size - summary.absentCount
                                            if (missing > 0) add("$missing left blank")
                                        }
                                        Text(
                                            text = detailParts.joinToString(" • "),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF065F46)
                                        )
                                        val note = when {
                                            summary.clampedStudentNames.isNotEmpty() ->
                                                "Clamped to max marks for: ${summary.clampedStudentNames.take(2).joinToString(", ")}"
                                            summary.unmatchedLines.isNotEmpty() ->
                                                "${summary.unmatchedLines.size} line(s) unmatched — review below & tap Save."
                                            else ->
                                                "Review marks below & tap Save to generate report cards."
                                        }
                                        Text(
                                            text = note,
                                            fontSize = 11.sp,
                                            color = Color(0xFF047857)
                                        )
                                    }
                                    IconButton(
                                        onClick = { autoFillSummary = null },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            tint = Color(0xFF047857),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Surface(
                        color = Color(0xFFEFF6FF),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGradeScaleDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enter marks once — totals, %, school grades, PDF report cards & student history update automatically.",
                                    fontSize = 12.sp,
                                    color = GenesisColors.MeteorBlack,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Tap to view Grade Rules & Marks Range for $selectedExam ➔",
                                    fontSize = 11.sp,
                                    color = GenesisColors.Primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (classRoster.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No verified students in ${selectedClass.name} yet. Add or verify students in Student Control.",
                                fontSize = 13.sp,
                                color = GenesisColors.TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(classRoster, key = { it.id }) { stu ->
                        val maxInt = maxMarksInput.toIntOrNull()?.coerceAtLeast(1) ?: 100
                        val typedVal = draftMarks[stu.id].orEmpty()
                        val numericMark = typedVal.toIntOrNull()
                        val livePct = if (numericMark != null) (numericMark.coerceIn(0, maxInt) * 100.0) / maxInt else null
                        val liveGrade = livePct?.let { SchoolGradingPolicy.assignGrade(it) }
                        val wasAutoFilled = stu.id in autoFilledStudentIds

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (wasAutoFilled) Color(0xFFF7FEE7) else Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (wasAutoFilled) Color(0xFFBEF264) else GenesisColors.Border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(Color(0xFFEFF6FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stu.rollNo,
                                        color = GenesisColors.Primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stu.fullName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = GenesisColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (wasAutoFilled) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = Color(0xFFDCFCE7),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "Auto",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFF15803D),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (liveGrade != null && livePct != null) {
                                        Text(
                                            text = "Auto: %.0f%% • Grade %s".format(livePct, liveGrade),
                                            fontSize = 11.sp,
                                            color = GenesisColors.Success,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    } else {
                                        Text("Enter marks / $maxInt", fontSize = 11.sp, color = GenesisColors.TextSecondary)
                                    }
                                }
                                OutlinedTextField(
                                    value = typedVal,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        draftMarks[stu.id] = digits
                                        if (stu.id in autoFilledStudentIds) {
                                            autoFilledStudentIds = autoFilledStudentIds - stu.id
                                        }
                                    },
                                    placeholder = { Text("0-$maxInt", fontSize = 12.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.width(92.dp)
                                )
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                val maxInt = maxMarksInput.toIntOrNull()?.coerceAtLeast(1) ?: 100
                                val parsedMap = classRoster.mapNotNull { stu ->
                                    val m = draftMarks[stu.id]?.toIntOrNull()
                                    if (m != null) stu.id to m.coerceIn(0, maxInt) else null
                                }.toMap()

                                if (parsedMap.isEmpty()) {
                                    Toast.makeText(context, "Enter marks for at least one student.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val count = DiscussionRepository.saveClassSubjectMarksBatch(
                                        classId = selectedClass.id,
                                        examName = selectedExam,
                                        subject = selectedSubject,
                                        maxMarks = maxInt,
                                        marksByStudentId = parsedMap
                                    )
                                    Toast.makeText(
                                        context,
                                        "Saved $selectedSubject for $count student(s). Totals, grades & report cards ready for approval!",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    selectedTab = 1
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save & Auto-Calculate Report Cards", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                // TAB 1: AUTO-GENERATED REPORT CARDS, HISTORY & APPROVAL WORKFLOW
                item {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("School Grading Rule", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GenesisColors.TextPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(SchoolGradingPolicy.ruleSummary, fontSize = 11.sp, color = GenesisColors.TextSecondary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    val pendingCount = classSheetsForExam.count { !it.isApproved }
                    if (pendingCount > 0) {
                        Button(
                            onClick = {
                                val published = DiscussionRepository.approveAllClassExamResults(
                                    classId = selectedClass.id,
                                    examName = selectedExam,
                                    approverName = "Class Teacher"
                                )
                                Toast.makeText(
                                    context,
                                    "Approved & published $published $selectedExam report card(s) to students & parents!",
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Approve & Publish All ($pendingCount Pending)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                if (classSheetsForExam.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No mark sheets generated yet for ${selectedClass.name} ($selectedExam). Enter marks in the first tab to auto-generate totals, grades & report cards.",
                                fontSize = 13.sp,
                                color = GenesisColors.TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(classSheetsForExam, key = { it.id }) { sheet ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (sheet.isApproved) Color(0xFFBBF7D0) else Color(0xFFFDE68A)
                            ),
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
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .background(Color(0xFFEFF6FF), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(sheet.rollNo, color = GenesisColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(sheet.studentName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                                            Text(
                                                text = "Total: ${sheet.totalObtained}/${sheet.totalMax}  •  ${"%.1f".format(sheet.percentage)}%  •  Grade ${sheet.assignedGrade}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = GenesisColors.Primary
                                            )
                                        }
                                    }
                                    Surface(
                                        color = if (sheet.isApproved) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (sheet.isApproved) "Published" else "Pending Approval",
                                            color = if (sheet.isApproved) GenesisColors.Success else Color(0xFFB45309),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (sheet.performanceTrend.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "History Trend: ${sheet.performanceTrend}",
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val lines = mutableListOf(
                                                "SUBJECT                    MARKS         MAX       GRADE",
                                                "--------------------------------------------------------"
                                            )
                                            sheet.subjectMarks.forEach { (sub, obt) ->
                                                val max = sheet.subjectMaxMarks[sub] ?: 100
                                                val subPct = (obt * 100.0) / max.coerceAtLeast(1)
                                                val g = SchoolGradingPolicy.assignGrade(subPct)
                                                lines.add("${sub.padEnd(26, ' ')} ${obt.toString().padEnd(13, ' ')} ${max.toString().padEnd(9, ' ')} $g")
                                            }
                                            lines.add("--------------------------------------------------------")
                                            lines.add("TOTAL: ${sheet.totalObtained}/${sheet.totalMax}  |  ${"%.1f".format(sheet.percentage)}%  |  OVERALL GRADE: ${sheet.assignedGrade}")

                                            val saved = generateAndSaveSchoolPdf(
                                                context = context,
                                                fileNameBase = "ReportCard_${sheet.rollNo}_${sheet.studentName.replace(" ", "_")}",
                                                documentCategory = "Official Auto-Generated Report Card • AY 2026-27",
                                                documentTitle = "${sheet.examName} Results",
                                                subtitleLine = "${sheet.studentName} (Roll #${sheet.rollNo})  |  ${selectedClass.name}",
                                                metaLines = listOf(
                                                    "History: ${sheet.performanceTrend}",
                                                    "Approval Status: ${if (sheet.isApproved) "Approved & Published (${sheet.approvedBy})" else "Draft Preview (Pending Approval)"}"
                                                ),
                                                bodyLines = lines
                                            )
                                            if (saved != null) {
                                                Toast.makeText(context, "Generated PDF: ${saved.fileName}", Toast.LENGTH_SHORT).show()
                                                openPdfUri(context, saved.openableUri)
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp)
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("PDF Card", color = GenesisColors.Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (!sheet.isApproved) {
                                        Button(
                                            onClick = {
                                                DiscussionRepository.approveStudentExamResult(sheet.id, "Class Teacher")
                                                Toast.makeText(context, "Approved & published ${sheet.studentName}'s results!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f).height(38.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success),
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Approve", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Simple 4-Step Guide at Bottom for Teachers
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "How Auto Marks Works (4 Simple Steps)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Text("1. Choose Class & Section from the 2 dropdowns above.", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                        Text("2. Select the Exam (e.g. Unit Test 1 / Term 1) and Subject.", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                        Text("3. Type marks or tap Scan to auto-fill from a marks sheet photo via ChatGPT.", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                        Text("4. Tap Save Marks, then open Report Cards to approve & publish.", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                    }
                }
            }
        }
    }
}

private data class MarksAutoFillSummary(
    val matchedMarks: Map<String, Int>,
    val absentCount: Int,
    val clampedStudentNames: List<String>,
    val unmatchedLines: List<String>
)

private fun buildChatGptMarksExtractionPrompt(
    className: String,
    examName: String,
    subject: String,
    maxMarks: Int,
    roster: List<SectionRosterStudent>
): String {
    val rosterLines = roster.joinToString("\n") { "${it.rollNo} | ${it.fullName}" }
    return buildString {
        appendLine("Read the attached marks sheet photo and extract each student's marks for:")
        appendLine("- Class: $className")
        appendLine("- Exam: $examName")
        appendLine("- Subject: $subject (Max Marks: $maxMarks)")
        appendLine()
        appendLine("Match students against this exact class roster:")
        appendLine(rosterLines)
        appendLine()
        appendLine("STRICT OUTPUT RULES:")
        appendLine("1. Reply ONLY with one line per student in this exact format: ROLL | NAME | MARKS")
        appendLine("2. MARKS must be a whole number from 0 to $maxMarks, or ABSENT if not found/absent.")
        appendLine("3. Do not include headings, markdown tables, explanations, or extra text.")
    }.trim()
}

private fun parseChatGptMarksResponse(
    rawText: String,
    roster: List<SectionRosterStudent>,
    maxMarks: Int
): MarksAutoFillSummary {
    val matchedMarks = linkedMapOf<String, Int>()
    val matchedIds = hashSetOf<String>()
    val clampedNames = mutableListOf<String>()
    val unmatchedLines = mutableListOf<String>()
    var absentCount = 0

    val lines = rawText
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .split("\n")

    for (rawLine in lines) {
        var line = rawLine.trim()
        if (line.isBlank()) continue
        if (line.startsWith("```")) continue
        // Skip markdown table divider lines like |---|---|---|
        if (line.all { it == '|' || it == '-' || it == ':' || it == ' ' }) continue

        // Remove leading bullets (- , * , • ) and surrounding pipes
        line = line.replace(Regex("""^[\-\*\u2022]\s+"""), "").trim()
        line = line.trim('|').trim()
        if (line.isBlank()) continue

        // Skip obvious table header lines
        val lower = line.lowercase()
        if ((lower.contains("roll") || lower.contains("student") || lower.contains("name")) &&
            (lower.contains("mark") || lower.contains("score")) &&
            !lower.any { it.isDigit() }
        ) {
            continue
        }

        // Extract (rollCandidate, nameCandidate, markToken)
        var rollCandidate = ""
        var nameCandidate = ""
        var markToken = ""

        val delimiter = when {
            line.contains('|') -> '|'
            line.contains('\t') -> '\t'
            line.count { it == ',' } >= 2 -> ','
            else -> null
        }

        if (delimiter != null) {
            val parts = line.split(delimiter).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 3) {
                rollCandidate = parts[0]
                nameCandidate = parts.subList(1, parts.size - 1).joinToString(" ")
                markToken = parts.last()
            } else if (parts.size == 2) {
                val first = parts[0]
                markToken = parts[1]
                val leadingRoll = Regex("""^(?:roll\s*(?:no\.?)?\s*)?#?(\d{1,3})[\.\)\-:\s]+(.+)$""", RegexOption.IGNORE_CASE).find(first)
                if (leadingRoll != null) {
                    rollCandidate = leadingRoll.groupValues[1]
                    nameCandidate = leadingRoll.groupValues[2].trim()
                } else if (first.all { it.isDigit() }) {
                    rollCandidate = first
                } else {
                    nameCandidate = first
                }
            }
        } else {
            // Flexible patterns: "1. Aarav Sharma - 87/100", "Aarav Sharma: 87", "1 Aarav Sharma 87", "Aarav Sharma ABSENT"
            val kvMatch = Regex(
                """^(?:(?:roll\s*(?:no\.?)?\s*)?#?(\d{1,3})[\.\)\-:\s]+)?(.+?)[\s:\-–—=]+(\d+(?:\.\d+)?(?:\s*/\s*\d+)?|absent|ab|na|n/a|-)$""",
                RegexOption.IGNORE_CASE
            ).find(line)

            if (kvMatch != null) {
                rollCandidate = kvMatch.groupValues[1].trim()
                nameCandidate = kvMatch.groupValues[2].trim()
                markToken = kvMatch.groupValues[3].trim()
            } else {
                // Single comma "Name, 87"
                val commaParts = line.split(',').map { it.trim() }
                if (commaParts.size == 2) {
                    nameCandidate = commaParts[0]
                    markToken = commaParts[1]
                }
            }
        }

        if (markToken.isBlank()) {
            unmatchedLines.add(line)
            continue
        }

        // Check absent / blank markers
        val cleanedMarkLower = markToken.lowercase().trim()
        val isAbsent = cleanedMarkLower in setOf("absent", "ab", "a", "na", "n/a", "-", "--", "nil", "none")
        val parsedMark: Int? = if (isAbsent) {
            null
        } else {
            // Handle "87/100", "87 marks", "87.5"
            val numMatch = Regex("""(\d+(?:\.\d+)?)""").find(markToken)
            numMatch?.groupValues?.get(1)?.toDoubleOrNull()?.roundToInt()
        }

        if (!isAbsent && parsedMark == null) {
            unmatchedLines.add(line)
            continue
        }

        val matchedStudent = matchStudentFromRoster(
            rollCandidate = rollCandidate,
            nameCandidate = nameCandidate,
            roster = roster,
            alreadyMatchedIds = matchedIds
        )

        if (matchedStudent == null) {
            if (!isAbsent) unmatchedLines.add(line)
            continue
        }

        matchedIds.add(matchedStudent.id)
        if (isAbsent) {
            absentCount++
        } else if (parsedMark != null) {
            val safeMark = parsedMark.coerceIn(0, maxMarks)
            if (parsedMark > maxMarks) {
                clampedNames.add(matchedStudent.fullName)
            }
            matchedMarks[matchedStudent.id] = safeMark
        }
    }

    return MarksAutoFillSummary(
        matchedMarks = matchedMarks,
        absentCount = absentCount,
        clampedStudentNames = clampedNames,
        unmatchedLines = unmatchedLines
    )
}

private fun matchStudentFromRoster(
    rollCandidate: String,
    nameCandidate: String,
    roster: List<SectionRosterStudent>,
    alreadyMatchedIds: Set<String>
): SectionRosterStudent? {
    val remaining = roster.filter { it.id !in alreadyMatchedIds }
    if (remaining.isEmpty()) return null

    val normName = normalizeStudentName(nameCandidate)
    val normRoll = normalizeRollNumber(rollCandidate)

    // 1. Exact normalized full-name match
    if (normName.isNotEmpty()) {
        remaining.firstOrNull { normalizeStudentName(it.fullName) == normName }?.let { return it }
    }

    // 2. Roll number match (prefer when name is empty OR also loosely agrees with roll owner)
    val rollMatch = if (normRoll.isNotEmpty()) {
        remaining.firstOrNull { normalizeRollNumber(it.rollNo) == normRoll }
    } else null

    if (rollMatch != null) {
        if (normName.isEmpty()) return rollMatch
        if (nameSimilarityScore(normName, normalizeStudentName(rollMatch.fullName)) >= 0.45) {
            return rollMatch
        }
    }

    // 3. Best fuzzy name match (handles typos, partial names, first-name-only sheets)
    if (normName.isNotEmpty()) {
        val scored = remaining
            .map { stu -> stu to nameSimilarityScore(normName, normalizeStudentName(stu.fullName)) }
            .sortedByDescending { it.second }

        val best = scored.firstOrNull()
        val secondBestScore = scored.getOrNull(1)?.second ?: 0.0
        if (best != null && best.second >= 0.65 && (best.second - secondBestScore >= 0.08 || best.second >= 0.85)) {
            return best.first
        }
    }

    // 4. Fallback to unique roll number match even if handwriting mangled the name
    return rollMatch
}

private fun normalizeStudentName(raw: String): String {
    return raw.lowercase()
        .replace(Regex("""[^a-z0-9\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

private fun normalizeRollNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.isNotEmpty()) {
        return digits.trimStart('0').ifEmpty { "0" }
    }
    return raw.trim().lowercase()
}

private fun nameSimilarityScore(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    if (b.startsWith(a) || a.startsWith(b)) return 0.86

    val tokensA = a.split(" ").filter { it.length >= 2 }.toSet()
    val tokensB = b.split(" ").filter { it.length >= 2 }.toSet()
    val tokenScore = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
        val overlap = tokensA.intersect(tokensB).size.toDouble()
        overlap / max(tokensA.size, tokensB.size).toDouble()
    } else 0.0

    val dist = levenshteinDistance(a, b)
    val maxLen = max(a.length, b.length).coerceAtLeast(1)
    val editScore = 1.0 - (dist.toDouble() / maxLen.toDouble())

    // Also compare first names when a sheet only writes first name
    val firstA = a.substringBefore(" ")
    val firstB = b.substringBefore(" ")
    val firstNameScore = if (firstA.length >= 3 && firstB.length >= 3) {
        val d = levenshteinDistance(firstA, firstB)
        val m = max(firstA.length, firstB.length)
        val s = 1.0 - (d.toDouble() / m.toDouble())
        if (s >= 0.8) s * 0.82 else 0.0
    } else 0.0

    return max(max(editScore, tokenScore * 0.92), firstNameScore)
}

private fun levenshteinDistance(s: String, t: String): Int {
    val m = s.length
    val n = t.length
    val dp = IntArray(n + 1) { it }
    for (i in 1..m) {
        var prev = dp[0]
        dp[0] = i
        for (j in 1..n) {
            val temp = dp[j]
            val cost = if (s[i - 1] == t[j - 1]) 0 else 1
            dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
            prev = temp
        }
    }
    return dp[n]
}


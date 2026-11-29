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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.theme.GenesisColors
import com.schoolapp.android.ui.theme.LocalSchoolBrand

// ============================================================================
// MISTAKE ANALYSIS — COLOURFUL, CUSTOMIZABLE, ZERO-BACKEND CHATGPT FIX STUDIO
// ============================================================================

private enum class MistakeFixMode(
    val title: String,
    val badge: String,
    val description: String,
    val shortLabel: String,
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val badgeBg: Color
) {
    QUICK_FIX_ONLY(
        title = "Quick Fix Only",
        badge = "Short & Direct",
        description = "Pinpoints the exact mistake in 1–2 lines and shows the correct answer simply.",
        shortLabel = "Quick Fix",
        bgColor = Color(0xFFFEF3C7),
        borderColor = Color(0xFFD97706),
        accentColor = Color(0xFF92400E),
        badgeBg = Color(0xFFFDE68A)
    ),
    FIX_WITH_EXAMPLE(
        title = "Fix + Easy Example",
        badge = "Best for Clarity",
        description = "Shows what went wrong, simple correct steps, and 1 easy real-life example.",
        shortLabel = "Fix + Example",
        bgColor = Color(0xFFD1FAE5),
        borderColor = Color(0xFF059669),
        accentColor = Color(0xFF065F46),
        badgeBg = Color(0xFFA7F3D0)
    ),
    FIX_WITH_MINI_PRACTICE(
        title = "Fix + 2 Check Qs",
        badge = "Master & Verify",
        description = "Fixes the mistake simply and gives 2 tiny similar questions (no answers) to test yourself.",
        shortLabel = "Fix + 2 Qs",
        bgColor = Color(0xFFDBEAFE),
        borderColor = Color(0xFF2563EB),
        accentColor = Color(0xFF1E40AF),
        badgeBg = Color(0xFFBFDBFE)
    )
}

private data class MistakeCategoryOption(
    val label: String,
    val detail: String,
    val dotColor: Color
)

private data class MistakeToneOption(
    val label: String,
    val detail: String,
    val promptRule: String
)

private val MistakeCategoryOptions = listOf(
    MistakeCategoryOption("Auto-Detect (Not Sure)", "Let AI spot exactly what went wrong", Color(0xFF2563EB)),
    MistakeCategoryOption("Silly / Calculation Slip", "Sign error (+ / -), arithmetic or unit missed", Color(0xFFD97706)),
    MistakeCategoryOption("Concept Not Clear", "Confused about the core idea or rule", Color(0xFF7C3AED)),
    MistakeCategoryOption("Wrong Formula / Method", "Used the wrong formula or solved in wrong order", Color(0xFFDC2626)),
    MistakeCategoryOption("Missed Exam Steps", "Right idea, but lost marks on presentation/keywords", Color(0xFF059669)),
    MistakeCategoryOption("Grammar / Spelling Error", "Tense, sentence structure, or spelling slip", Color(0xFFDB2777))
)

private val MistakeToneOptions = listOf(
    MistakeToneOption(
        label = "Super Simple & Short",
        detail = "Only essential lines, super easy words",
        promptRule = "Keep every section super short (2–3 crisp lines each) using everyday child-friendly words."
    ),
    MistakeToneOption(
        label = "Step-by-Step Correction",
        detail = "Clean numbered steps from start to finish",
        promptRule = "Show the corrected solution in clean, short numbered steps so each step is effortless to follow."
    ),
    MistakeToneOption(
        label = "Memory Trick + Exam Tip",
        detail = "Adds a 1-line trick so you never repeat it",
        promptRule = "Include a catchy 1-line memory trick or exam tip so the student never repeats this mistake in tests."
    )
)

private val ExamSourceChips = listOf(
    "Unit Test",
    "Class Test",
    "Half-Yearly",
    "Homework",
    "Practice Sheet"
)

private fun quickMistakeNotesForSubject(subject: String): List<String> {
    return when {
        subject.contains("Math", ignoreCase = true) -> listOf(
            "Sign mistake (+ / -) while moving terms",
            "Used wrong formula in quadratic / linear problem",
            "Calculation slip in fractions or decimals",
            "Lost marks for skipping steps"
        )
        subject.contains("Phys", ignoreCase = true) -> listOf(
            "Sign error in mirror / lens formula",
            "Forgot to convert units (cm to m / km to m)",
            "Confused speed vs velocity / mass vs weight"
        )
        subject.contains("Chem", ignoreCase = true) -> listOf(
            "Changed subscripts while balancing equation",
            "Mixed up acids, bases & pH indicators",
            "Wrong chemical formula / valency"
        )
        subject.contains("Bio", ignoreCase = true) -> listOf(
            "Mixed up diagram labels",
            "Missed key science terms in definition",
            "Confused plant vs animal cell parts"
        )
        subject.contains("Sci", ignoreCase = true) -> listOf(
            "Missed important keywords in answer",
            "Unit conversion or formula mistake",
            "Wrong diagram labeling"
        )
        subject.contains("Eng", ignoreCase = true) -> listOf(
            "Tense mix-up in sentence",
            "Active to passive voice error",
            "Preposition / grammar mistake"
        )
        else -> listOf(
            "Missed key points in exam answer",
            "Confused two similar definitions",
            "Lost marks on small careless error"
        )
    }
}

private fun buildMistakeAnalysisPrompt(
    studentClass: String,
    boardLabel: String,
    subject: String,
    examSource: String,
    mistakeNote: String,
    mistakeCategory: MistakeCategoryOption,
    fixMode: MistakeFixMode,
    toneOption: MistakeToneOption,
    hasPhoto: Boolean
): String {
    val cleanClass = studentClass.trim().ifBlank { "Class 10" }
    val cleanBoard = boardLabel.trim().ifBlank { "CBSE" }
    val cleanSubject = subject.trim().ifBlank { "Mathematics" }
    val cleanExam = examSource.trim().ifBlank { "School Test" }
    val cleanNote = mistakeNote.trim().ifBlank {
        if (hasPhoto) "Please inspect the attached answer sheet photo and find where I went wrong."
        else "Explain this common mistake simply."
    }

    val formatRuleBlock = when (fixMode) {
        MistakeFixMode.QUICK_FIX_ONLY -> """
            - Section 1 ("❌ What Went Wrong"): Pinpoint the exact mistake in 1–2 short, clear lines.
            - Section 2 ("✅ Correct Way"): Show the right answer/method briefly and clearly.
            - Do NOT add extra paragraphs or long theory.
        """.trimIndent()

        MistakeFixMode.FIX_WITH_EXAMPLE -> """
            - Section 1 ("❌ What Went Wrong"): Pinpoint the exact mistake in 1–2 short lines.
            - Section 2 ("✅ How to Fix It"): Explain the right way simply in short, clean steps.
            - Section 3 ("💡 Easy Real-Life Example"): Give 1 super-simple daily-life example or quick trick so I never repeat this mistake.
        """.trimIndent()

        MistakeFixMode.FIX_WITH_MINI_PRACTICE -> """
            - Section 1 ("❌ What Went Wrong"): Pinpoint the exact mistake in 1–2 short lines.
            - Section 2 ("✅ How to Fix It"): Show the right method simply in crisp steps.
            - Section 3 ("📝 Try 2 Quick Check Questions"): Give 2 short, similar practice questions with NO answers so I can test myself (ask me to reply with my answers).
        """.trimIndent()
    }

    val photoLine = if (hasPhoto) "\n(I have attached a photo of my answer sheet / test paper.)" else ""

    return buildString {
        append("Act as a kind, supportive $cleanBoard school teacher for a $cleanClass student ($cleanSubject).")
        append("\nHelp me understand and fix my mistake from $cleanExam.$photoLine")
        append("\n\nMistake Details:")
        append("\n- Class: $cleanClass | Board: $cleanBoard | Subject: $cleanSubject")
        append("\n- Mistake Type: ${mistakeCategory.label}")
        append("\n- Note / Question: \"$cleanNote\"")
        append("\n- Help Format: ${fixMode.title} (${fixMode.badge})")
        append("\n\nFormat Rule (FOLLOW STRICTLY):")
        append("\n$formatRuleBlock")
        append("\n\nStyle & Readability Rules:")
        append("\n- ${toneOption.promptRule}")
        append("\n- Use very simple, encouraging English suitable for a $cleanClass child.")
        append("\n- Return ONLY what was requested — keep it short, clean, and strictly the required length with bold headings and neat spacing.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MistakeAnalysisScreen(
    onBack: () -> Unit,
    onOpenChatGPT: (String?, Uri?) -> Unit = { _, _ -> }
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val brand = LocalSchoolBrand.current

    // Read only local in-memory state (zero backend API calls)
    val activeStudent by DiscussionRepository.activeStudent.collectAsState()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()

    val initialClassName = remember(activeStudent, selectedClass, currentRole) {
        if (currentRole == AppRole.STUDENT) {
            activeStudent.className.ifBlank {
                activeStudent.classTitle.substringBefore("–").substringBefore("-").trim()
            }.ifBlank {
                selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").trim() }
            }.ifBlank { "Class 10" }
        } else {
            selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").trim() }
                .ifBlank { "Class 10" }
        }
    }

    var targetClassName by remember(initialClassName) { mutableStateOf(initialClassName) }
    var classDropdownExpanded by remember { mutableStateOf(false) }

    // Board: CBSE vs State Board
    var selectedBoard by remember { mutableStateOf("CBSE") }
    var selectedStateName by remember { mutableStateOf("General State Board") }
    var stateDropdownExpanded by remember { mutableStateOf(false) }

    val effectiveBoardLabel = remember(selectedBoard, selectedStateName) {
        if (selectedBoard == "CBSE") "CBSE"
        else if (selectedStateName == "General State Board") "State Board"
        else "$selectedStateName State Board"
    }

    // Subjects
    val subjectList = remember(classSubjectsMap, activeStudent.classId, selectedClass.id) {
        val targetId = if (currentRole == AppRole.STUDENT) activeStudent.classId else selectedClass.id
        val inMemory = classSubjectsMap[targetId].orEmpty()
        val merged = linkedSetOf<String>()
        inMemory.forEach { merged.add(it) }
        DefaultPracticeSubjects.forEach { merged.add(it.first) }
        merged.toList()
    }

    var selectedSubject by remember { mutableStateOf(subjectList.firstOrNull() ?: "Mathematics") }
    var selectedExamSource by remember { mutableStateOf("Unit Test") }
    var mistakeNote by remember { mutableStateOf("") }

    // Photo capture / gallery
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Customizations
    var selectedFixMode by remember { mutableStateOf(MistakeFixMode.FIX_WITH_EXAMPLE) }
    var selectedMistakeCategory by remember { mutableStateOf(MistakeCategoryOptions[0]) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var selectedTone by remember { mutableStateOf(MistakeToneOptions[0]) }
    var toneExpanded by remember { mutableStateOf(false) }
    var showPromptPreview by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { clearTransientChatGptShareFiles(context) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            // Pass system content URI directly — do not store any copy on disk
            selectedImageUri = uri
            capturedBitmap = null
            Toast.makeText(context, "Answer sheet selected from Gallery", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            // Keep only in memory until ChatGPT redirect — never persist to disk
            capturedBitmap = bitmap
            selectedImageUri = null
            Toast.makeText(context, "Answer sheet photo captured!", Toast.LENGTH_SHORT).show()
        }
    }

    val hasPhoto = selectedImageUri != null || capturedBitmap != null

    val currentPrompt = remember(
        targetClassName,
        effectiveBoardLabel,
        selectedSubject,
        selectedExamSource,
        mistakeNote,
        selectedMistakeCategory,
        selectedFixMode,
        selectedTone,
        hasPhoto
    ) {
        buildMistakeAnalysisPrompt(
            studentClass = targetClassName,
            boardLabel = effectiveBoardLabel,
            subject = selectedSubject,
            examSource = selectedExamSource,
            mistakeNote = mistakeNote,
            mistakeCategory = selectedMistakeCategory,
            fixMode = selectedFixMode,
            toneOption = selectedTone,
            hasPhoto = hasPhoto
        )
    }

    fun launchMistakeFixOnChatGPT(
        overrideSubject: String? = null,
        overrideNote: String? = null
    ) {
        val finalSubject = overrideSubject ?: selectedSubject
        val finalNote = (overrideNote ?: mistakeNote).trim()
        val effectiveUri = selectedImageUri ?: capturedBitmap?.let { createTransientShareUri(context, it) }

        if (finalNote.isBlank() && effectiveUri == null) {
            Toast.makeText(
                context,
                "Please attach an answer sheet photo, speak, or type your mistake",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val prompt = buildMistakeAnalysisPrompt(
            studentClass = targetClassName,
            boardLabel = effectiveBoardLabel,
            subject = finalSubject,
            examSource = selectedExamSource,
            mistakeNote = finalNote,
            mistakeCategory = selectedMistakeCategory,
            fixMode = selectedFixMode,
            toneOption = selectedTone,
            hasPhoto = effectiveUri != null
        )

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ChatGPT Mistake Fix Prompt", prompt))

        val toastMsg = if (effectiveUri != null) {
            "Opening ChatGPT with sheet photo (prompt copied — paste if needed)"
        } else {
            "Opening ChatGPT (${selectedFixMode.shortLabel})..."
        }
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        onOpenChatGPT(prompt, effectiveUri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Mistake Analysis", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. WARM PEACH-CORAL COLOURFUL HERO CARD
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEDD5)),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.5.dp, Color(0xFFFDBA74)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                // Dynamic Class Picker Pill
                                Box {
                                    Surface(
                                        color = Color(0xFF0F172A),
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.clickable { classDropdownExpanded = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.School,
                                                contentDescription = null,
                                                tint = Color(0xFFFDBA74),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = targetClassName,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDropDown,
                                                contentDescription = "Change class",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = classDropdownExpanded,
                                        onDismissRequest = { classDropdownExpanded = false }
                                    ) {
                                        DefaultClassChoices.forEach { cls ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = cls,
                                                        fontWeight = if (cls == targetClassName) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (cls == targetClassName) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                },
                                                onClick = {
                                                    targetClassName = cls
                                                    classDropdownExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Fix Your Mistakes Easily",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Snap your test sheet or note your mistake — get a simple fix on ChatGPT!",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StudentWhiteboardIllustration(modifier = Modifier.size(86.dp, 72.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroSummaryChip(text = "🏛️ $effectiveBoardLabel", borderColor = Color(0xFFFB923C).copy(alpha = 0.5f))
                            HeroSummaryChip(text = "${subjectEmoji(selectedSubject)} $selectedSubject", borderColor = Color(0xFFFB923C).copy(alpha = 0.5f))
                            HeroSummaryChip(text = "🛠️ ${selectedFixMode.shortLabel}", borderColor = Color(0xFFFB923C).copy(alpha = 0.5f))
                            HeroSummaryChip(text = "🎯 ${selectedMistakeCategory.label.substringBefore("(").trim()}", borderColor = Color(0xFFFB923C).copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // 2. BOARD, SUBJECT & MISTAKE INPUT CARD
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Step 1: Board Selector (CBSE vs State)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "1. Choose Syllabus Board",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GenesisColors.TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val isCbse = selectedBoard == "CBSE"
                                Surface(
                                    color = if (isCbse) Color(0xFFDBEAFE) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isCbse) 2.dp else 1.dp,
                                        color = if (isCbse) Color(0xFF2563EB) else GenesisColors.Border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedBoard = "CBSE" }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isCbse) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = if (isCbse) Color(0xFF1D4ED8) else GenesisColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                text = "CBSE",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isCbse) Color(0xFF1E3A8A) else GenesisColors.TextPrimary
                                            )
                                            Text(
                                                text = "NCERT Pattern",
                                                fontSize = 10.sp,
                                                color = if (isCbse) Color(0xFF1D4ED8) else GenesisColors.TextSecondary
                                            )
                                        }
                                    }
                                }

                                val isState = selectedBoard == "State"
                                Surface(
                                    color = if (isState) Color(0xFFD1FAE5) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (isState) 2.dp else 1.dp,
                                        color = if (isState) Color(0xFF059669) else GenesisColors.Border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedBoard = "State" }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isState) Icons.Rounded.CheckCircle else Icons.Rounded.AccountBalance,
                                            contentDescription = null,
                                            tint = if (isState) Color(0xFF047857) else GenesisColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                text = "State Board",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isState) Color(0xFF065F46) else GenesisColors.TextPrimary
                                            )
                                            Text(
                                                text = "SCERT / State",
                                                fontSize = 10.sp,
                                                color = if (isState) Color(0xFF047857) else GenesisColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = selectedBoard == "State") {
                                Box(modifier = Modifier.padding(top = 4.dp)) {
                                    Surface(
                                        color = Color(0xFFF0FDF4),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, Color(0xFFA7F3D0)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { stateDropdownExpanded = true }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "State Syllabus (Optional):",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF065F46),
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = selectedStateName,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFF047857)
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDropDown,
                                                contentDescription = "Select state",
                                                tint = Color(0xFF047857)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = stateDropdownExpanded,
                                        onDismissRequest = { stateDropdownExpanded = false }
                                    ) {
                                        PopularStateBoards.forEach { st ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = st,
                                                        fontWeight = if (st == selectedStateName) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (st == selectedStateName) Color(0xFF059669) else GenesisColors.TextPrimary
                                                    )
                                                },
                                                onClick = {
                                                    selectedStateName = st
                                                    stateDropdownExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = GenesisColors.Border)

                        // Step 2: Subject Picker (Sunny Yellow pills matching Practice Tests)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "2. Select Subject",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GenesisColors.TextPrimary
                                )
                                Text(
                                    text = "${subjectEmoji(selectedSubject)} $selectedSubject",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = brand.primary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                subjectList.forEach { subj ->
                                    val isSelected = selectedSubject == subj
                                    Surface(
                                        color = if (isSelected) Color(0xFFFACC15) else Color(0xFFF8FAFC),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color(0xFFEAB308) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.clickable { selectedSubject = subj }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = subjectEmoji(subj), fontSize = 13.sp)
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = subj,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isSelected) Color(0xFF0F172A) else Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = GenesisColors.Border)

                        // Step 3: Upload Answer Sheet + Mistake Note + Voice + Test Source
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "3. Upload Sheet or Describe Mistake",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = GenesisColors.TextPrimary
                            )

                            // Quick Exam Source Pills
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ExamSourceChips.forEach { src ->
                                    val isPicked = selectedExamSource == src
                                    Surface(
                                        color = if (isPicked) Color(0xFFEDE9FE) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPicked) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.clickable { selectedExamSource = src }
                                    ) {
                                        Text(
                                            text = src,
                                            fontSize = 11.sp,
                                            fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isPicked) Color(0xFF5B21B6) else GenesisColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            // Colourful Photo Upload Box
                            Surface(
                                color = if (hasPhoto) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (hasPhoto) GenesisColors.Success.copy(alpha = 0.55f) else Color(0xFFFDE68A)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (hasPhoto) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (capturedBitmap != null) {
                                                Image(
                                                    bitmap = capturedBitmap!!.asImageBitmap(),
                                                    contentDescription = "Answer sheet photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(1.dp, GenesisColors.Border, RoundedCornerShape(10.dp))
                                                )
                                            } else if (selectedImageUri != null) {
                                                AsyncImage(
                                                    model = selectedImageUri,
                                                    contentDescription = "Answer sheet photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(1.dp, GenesisColors.Border, RoundedCornerShape(10.dp))
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Answer sheet attached!",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.Success
                                                )
                                                Text(
                                                    text = "ChatGPT will check this photo and explain your mistake",
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary,
                                                    lineHeight = 15.sp
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    selectedImageUri = null
                                                    capturedBitmap = null
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove photo",
                                                    tint = GenesisColors.Emergency
                                                )
                                            }
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .background(Color(0xFFFEF3C7), RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DocumentScanner,
                                                    contentDescription = null,
                                                    tint = Color(0xFFD97706),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Snap Your Checked Answer Sheet",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0F172A)
                                                )
                                                Text(
                                                    text = "Take a clear photo of the question & your written answer",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF475569)
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { cameraLauncher.launch() },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color.White,
                                                contentColor = brand.primary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoCamera,
                                                contentDescription = "Camera",
                                                tint = brand.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Camera",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = brand.primary
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { galleryLauncher.launch("image/*") },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.5f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color.White,
                                                contentColor = brand.primary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoLibrary,
                                                contentDescription = "Gallery",
                                                tint = brand.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Gallery",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = brand.primary
                                            )
                                        }
                                    }
                                }
                            }

                            // Mistake Note Input + Voice Capture
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Mistake Note / Question (Optional if photo attached)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                VoiceCaptureChipButton(
                                    label = "Speak",
                                    promptHint = "Speak what went wrong in your test...",
                                    onResultText = { spoken ->
                                        mistakeNote = mergeVoiceText(mistakeNote, spoken)
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = mistakeNote,
                                onValueChange = { mistakeNote = it },
                                placeholder = {
                                    Text(
                                        text = "e.g., Q5 lost 2 marks — I got -5 instead of +5 in quadratic equation",
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = brand.primary,
                                    unfocusedBorderColor = GenesisColors.Border,
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFFAFCFF)
                                ),
                                trailingIcon = {
                                    if (mistakeNote.isNotEmpty()) {
                                        IconButton(onClick = { mistakeNote = "" }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear note",
                                                tint = GenesisColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Quick Tap Common Mistake Chips
                            Text(
                                text = "Quick pick common $selectedSubject mistake:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GenesisColors.TextSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                quickMistakeNotesForSubject(selectedSubject).forEach { noteChip ->
                                    val isPicked = mistakeNote.equals(noteChip, ignoreCase = true)
                                    Surface(
                                        color = if (isPicked) Color(0xFFFCE7F3) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPicked) Color(0xFFDB2777) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.clickable { mistakeNote = noteChip }
                                    ) {
                                        Text(
                                            text = noteChip,
                                            fontSize = 11.sp,
                                            fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isPicked) Color(0xFF9D174D) else GenesisColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. COLOURFUL HELP FORMAT CARDS (Quick Fix / Fix + Example / Fix + 2 Check Qs)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "4. How Should AI Help You?",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )

                        MistakeFixMode.entries.forEach { mode ->
                            val isSelected = selectedFixMode == mode
                            Surface(
                                color = if (isSelected) mode.bgColor else Color(0xFFFAFCFF),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) mode.borderColor else GenesisColors.Border
                                ),
                                shadowElevation = if (isSelected) 2.dp else 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFixMode = mode }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isSelected) mode.borderColor else GenesisColors.TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = mode.title,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isSelected) mode.accentColor else GenesisColors.TextPrimary
                                            )
                                            Surface(
                                                color = if (isSelected) mode.badgeBg else Color(0xFFF1F5F9),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = mode.badge,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) mode.accentColor else GenesisColors.TextSecondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = mode.description,
                                            fontSize = 12.sp,
                                            color = if (isSelected) mode.accentColor.copy(alpha = 0.85f) else GenesisColors.TextSecondary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. CUSTOMIZE ANALYSIS DROPDOWNS (Mistake Type & Explanation Style)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "5. Customize Mistake Fix",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )

                        // Mistake Type Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "What Kind of Mistake Happened?",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Box {
                                Surface(
                                    color = Color(0xFFFAFCFF),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { categoryExpanded = true }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(selectedMistakeCategory.dotColor, CircleShape)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedMistakeCategory.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedMistakeCategory.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose mistake type",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = categoryExpanded,
                                    onDismissRequest = { categoryExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    MistakeCategoryOptions.forEach { cat ->
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .background(cat.dotColor, CircleShape)
                                                )
                                            },
                                            text = {
                                                Column {
                                                    Text(
                                                        text = cat.label,
                                                        fontWeight = if (cat == selectedMistakeCategory) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (cat == selectedMistakeCategory) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = cat.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedMistakeCategory = cat
                                                categoryExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Explanation Style Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Explanation Style",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = GenesisColors.TextPrimary
                            )
                            Box {
                                Surface(
                                    color = Color(0xFFFAFCFF),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { toneExpanded = true }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .background(Color(0xFFCCFBF1), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.TipsAndUpdates,
                                                    contentDescription = null,
                                                    tint = GenesisColors.Teal,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedTone.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedTone.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose explanation style",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = toneExpanded,
                                    onDismissRequest = { toneExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    MistakeToneOptions.forEach { tone ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = tone.label,
                                                        fontWeight = if (tone == selectedTone) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (tone == selectedTone) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = tone.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedTone = tone
                                                toneExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. COLLAPSIBLE EXACT CHATGPT PROMPT PREVIEW
            item {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPromptPreview = !showPromptPreview },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = brand.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Preview Exact ChatGPT Prompt",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.TextPrimary
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = brand.softTint,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Mistake Fix Prompt", currentPrompt))
                                        Toast.makeText(context, "Prompt copied!", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy prompt",
                                            tint = brand.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Copy",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = brand.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = if (showPromptPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle prompt preview",
                                    tint = GenesisColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showPromptPreview) {
                            Surface(
                                color = Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GenesisColors.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                            ) {
                                Text(
                                    text = currentPrompt,
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 6. COLOURFUL 2x2 PASTEL COMMON PITFALLS PACKS
            item {
                Column {
                    Text(
                        text = "Common Exam Pitfalls to Fix",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap any card to fix it in ChatGPT using your chosen settings ($effectiveBoardLabel • ${selectedFixMode.shortLabel})",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PastelPracticePackCard(
                            badge = "Maths Pitfall",
                            title = "Sign & Bracket Errors",
                            bgColor = Color(0xFFFEF3C7),
                            borderColor = Color(0xFFFDE68A),
                            badgeBg = Color(0xFFFDE68A),
                            badgeTextColor = Color(0xFF92400E),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Mathematics"
                                mistakeNote = "Plus/minus sign and bracket expansion mistakes in equations"
                                launchMistakeFixOnChatGPT(
                                    overrideSubject = "Mathematics",
                                    overrideNote = "Plus/minus sign and bracket expansion mistakes in equations"
                                )
                            },
                            illustration = {
                                StudentDiscussionIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )

                        PastelPracticePackCard(
                            badge = "Chemistry Pitfall",
                            title = "Balancing Equations",
                            bgColor = Color(0xFFD1FAE5),
                            borderColor = Color(0xFFA7F3D0),
                            badgeBg = Color(0xFFA7F3D0),
                            badgeTextColor = Color(0xFF065F46),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Chemistry"
                                mistakeNote = "Changing subscripts instead of coefficients while balancing chemical equations"
                                launchMistakeFixOnChatGPT(
                                    overrideSubject = "Chemistry",
                                    overrideNote = "Changing subscripts instead of coefficients while balancing chemical equations"
                                )
                            },
                            illustration = {
                                StudentWhiteboardIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PastelPracticePackCard(
                            badge = "Physics Pitfall",
                            title = "Lens & Unit Signs",
                            bgColor = Color(0xFFDBEAFE),
                            borderColor = Color(0xFFBFDBFE),
                            badgeBg = Color(0xFFBFDBFE),
                            badgeTextColor = Color(0xFF1E40AF),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Physics"
                                mistakeNote = "Sign convention errors in mirror/lens formula and forgetting SI unit conversion"
                                launchMistakeFixOnChatGPT(
                                    overrideSubject = "Physics",
                                    overrideNote = "Sign convention errors in mirror/lens formula and forgetting SI unit conversion"
                                )
                            },
                            illustration = {
                                StudentCelebrationIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )

                        PastelPracticePackCard(
                            badge = "English Pitfall",
                            title = "Tense & Voice Mix-ups",
                            bgColor = Color(0xFFFCE7F3),
                            borderColor = Color(0xFFFBCFE8),
                            badgeBg = Color(0xFFFBCFE8),
                            badgeTextColor = Color(0xFF9D174D),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "English"
                                mistakeNote = "Confusing tenses and active-to-passive voice rules in grammar questions"
                                launchMistakeFixOnChatGPT(
                                    overrideSubject = "English",
                                    overrideNote = "Confusing tenses and active-to-passive voice rules in grammar questions"
                                )
                            },
                            illustration = {
                                StudentReadingDeskIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(6.dp)) }
        }

        // 7. PINNED HIGH-CONTRAST ACTION BAR
        Surface(
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = { launchMistakeFixOnChatGPT() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = brand.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Analyze & Fix Mistake on ChatGPT",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.NorthEast,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "$targetClassName • $effectiveBoardLabel • $selectedSubject • ${selectedFixMode.shortLabel}",
                    fontSize = 11.sp,
                    color = GenesisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

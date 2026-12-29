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
        append("\n- VISUAL FORMAT FIRST (NO LENGTHY PARAGRAPHS): Show the fix visually using a clean side-by-side `❌ Mistake vs ✅ Correct` table, short arrow steps (`Step 1 → Step 2 → Final Answer`), a highlighted formula/rule box, or a simple text diagram whenever helpful.")
        append("\n- Use very simple, encouraging English suitable for a $cleanClass child.")
        append("\n- Return ONLY what was requested — keep it short, visual, and scannable on mobile with bold headings and neat spacing.")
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

    // Static subjects for Student AI features (no API dependency, no duplicates, with "Other" default)
    val subjectList = remember {
        listOf(
            "English",
            "Hindi",
            "Mathematics",
            "Science",
            "Social Science",
            "Computer",
            "Other"
        )
    }

    var selectedSubject by remember { mutableStateOf("Mathematics") }
    var selectedExamSource by remember { mutableStateOf("Unit Test") }
    var mistakeNote by remember { mutableStateOf("") }

    // Photo capture / gallery
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var capturedBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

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
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            // Pass system content URIs directly — do not store any copy on disk
            selectedImageUris = (selectedImageUris + uris).distinct()
            val msg = if (uris.size == 1) "1 answer sheet photo added" else "${uris.size} answer sheet photos added"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            // Keep only in memory until ChatGPT redirect — never persist to disk
            capturedBitmaps = capturedBitmaps + bitmap
            Toast.makeText(context, "Answer sheet photo added (${selectedImageUris.size + capturedBitmaps.size} total)", Toast.LENGTH_SHORT).show()
        }
    }

    val hasPhoto = selectedImageUris.isNotEmpty() || capturedBitmaps.isNotEmpty()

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
        val allShareUris = selectedImageUris + createTransientShareUris(context, capturedBitmaps)

        if (finalNote.isBlank() && allShareUris.isEmpty()) {
            Toast.makeText(
                context,
                "Please attach answer sheet photo(s), speak, or type your mistake",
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
            hasPhoto = allShareUris.isNotEmpty()
        )

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ChatGPT Mistake Fix Prompt", prompt))

        val toastMsg = when {
            allShareUris.size > 1 -> "Opening ChatGPT with ${allShareUris.size} answer sheet photos (prompt copied — paste if needed)"
            allShareUris.size == 1 -> "Opening ChatGPT with sheet photo (prompt copied — paste if needed)"
            else -> "Opening ChatGPT (${selectedFixMode.shortLabel})..."
        }
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        openChatGptWithImages(context, prompt, allShareUris)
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
            // 1. WARM PEACH-TO-LAVENDER AI HERO CARD (Matches unified AI family)
            item {
                val activeAi by selectedAiProviderState
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFFFEDD5), Color(0xFFFEF3C7), Color(0xFFE0E7FF), Color(0xFFEDE9FE))
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Fix Your Mistakes with ${activeAi.displayName}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    lineHeight = 23.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Snap your test sheet, use dropdowns, or describe your mistake for a simple fix!",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StudentWhiteboardIllustration(modifier = Modifier.size(82.dp, 68.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroSummaryChip(text = "🎓 $targetClassName", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "🏛️ $effectiveBoardLabel", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "${subjectEmoji(selectedSubject)} $selectedSubject", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "🛠️ ${selectedFixMode.shortLabel}", borderColor = Color(0xFFCBD5E1))
                        }
                    }
                }
            }

            // 2. COMPACT 2x2 "SELECT OPTIONS" CARD (Class, Board, Subject, Exam Source)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Select Options",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AiOptionDropdownCell(
                                label = "Class",
                                value = targetClassName,
                                icon = Icons.Rounded.School,
                                iconTint = Color(0xFF1E3A8A),
                                modifier = Modifier.weight(1f)
                            )
                            AiOptionDropdownCell(
                                label = "Board",
                                value = if (selectedBoard == "CBSE") "CBSE (NCERT)" else "State Board",
                                icon = Icons.Rounded.AccountBalance,
                                iconTint = Color(0xFF059669),
                                options = listOf("CBSE (NCERT)", "State Board"),
                                onSelect = { picked ->
                                    selectedBoard = if (picked.startsWith("CBSE")) "CBSE" else "State"
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        AnimatedVisibility(visible = selectedBoard == "State") {
                            AiOptionDropdownCell(
                                label = "State Syllabus",
                                value = selectedStateName,
                                icon = Icons.Rounded.Public,
                                iconTint = Color(0xFF047857),
                                options = PopularStateBoards,
                                onSelect = { selectedStateName = it },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AiOptionDropdownCell(
                                label = "Subject",
                                value = selectedSubject,
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                iconTint = Color(0xFF2563EB),
                                options = subjectList,
                                onSelect = { selectedSubject = it },
                                modifier = Modifier.weight(1f)
                            )
                            AiOptionDropdownCell(
                                label = "Test Source",
                                value = selectedExamSource,
                                icon = Icons.Rounded.Assignment,
                                iconTint = Color(0xFFD97706),
                                options = ExamSourceChips,
                                onSelect = { selectedExamSource = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. SNAP CHECKED SHEET OR DESCRIBE MISTAKE CARD (Visible immediately above the fold!)
            item {
                AiSnapPhotoAndInputCard(
                    sectionTitle = "Snap Checked Sheet or Describe Mistake",
                    textValue = mistakeNote,
                    onTextValueChange = { mistakeNote = it },
                    placeholderText = "Describe mistake or tap mic to speak...",
                    voicePromptHint = "Speak what went wrong in your test...",
                    onCameraClick = { cameraLauncher.launch() },
                    onGalleryClick = { galleryLauncher.launch("image/*") },
                    imageUris = selectedImageUris,
                    capturedBitmaps = capturedBitmaps,
                    photoPreviewSubtitle = "AI will check all attached pages & explain mistakes • Tap ↻ to rotate",
                    onRemoveUri = { uri -> selectedImageUris = selectedImageUris - uri },
                    onRemoveBitmap = { idx ->
                        capturedBitmaps = capturedBitmaps.filterIndexed { i, _ -> i != idx }
                    },
                    onRotateUri = { idx, uri ->
                        val rotated = rotateImageUri90(context, uri)
                        selectedImageUris = selectedImageUris.mapIndexed { i, u -> if (i == idx) rotated else u }
                    },
                    onRotateBitmap = { idx ->
                        capturedBitmaps = capturedBitmaps.mapIndexed { i, b -> if (i == idx) rotateBitmap90(b) else b }
                    },
                    onClearAllPhotos = {
                        selectedImageUris = emptyList()
                        capturedBitmaps = emptyList()
                    },
                    quickChipsLabel = "Quick pick common $selectedSubject mistake:",
                    quickChips = quickMistakeNotesForSubject(selectedSubject),
                    onQuickChipClick = { noteChip -> mistakeNote = noteChip }
                )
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

            item { Spacer(modifier = Modifier.height(6.dp)) }
        }

        // 6. PINNED HIGH-CONTRAST ACTION BAR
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiGradientPrimaryButton(
                        text = "Analyze Mistake",
                        onClick = { launchMistakeFixOnChatGPT() },
                        modifier = Modifier.weight(1f)
                    )
                    AiProviderDropdownButton()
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

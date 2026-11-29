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
// ASK AI TUTOR — COLOURFUL, CUSTOMIZABLE, ZERO-BACKEND CHATGPT DOUBT STUDIO
// ============================================================================

private enum class TutorAnswerFormat(
    val title: String,
    val badge: String,
    val description: String,
    val shortLabel: String,
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val badgeBg: Color
) {
    SIMPLE_AND_SHORT(
        title = "Simple & Short",
        badge = "Best for Clarity",
        description = "Direct, easy explanation in a few short lines — no heavy jargon.",
        shortLabel = "Simple & Short",
        bgColor = Color(0xFFFEF3C7),
        borderColor = Color(0xFFD97706),
        accentColor = Color(0xFF92400E),
        badgeBg = Color(0xFFFDE68A)
    ),
    STEP_BY_STEP(
        title = "Step-by-Step",
        badge = "Maths & Problems",
        description = "Clean numbered steps so you can follow every calculation easily.",
        shortLabel = "Step-by-Step",
        bgColor = Color(0xFFD1FAE5),
        borderColor = Color(0xFF059669),
        accentColor = Color(0xFF065F46),
        badgeBg = Color(0xFFA7F3D0)
    ),
    EXAM_POINTS(
        title = "Exam-Ready Points",
        badge = "2–5 Mark Answer",
        description = "Short, neat bullet points written just like a top-scoring exam answer.",
        shortLabel = "Exam Points",
        bgColor = Color(0xFFDBEAFE),
        borderColor = Color(0xFF2563EB),
        accentColor = Color(0xFF1E40AF),
        badgeBg = Color(0xFFBFDBFE)
    )
}

private data class TutorLengthOption(
    val label: String,
    val detail: String,
    val dotColor: Color,
    val promptRule: String
)

private data class TutorExampleOption(
    val label: String,
    val detail: String,
    val promptRule: String
)

private val TutorLengthOptions = listOf(
    TutorLengthOption(
        label = "Short & Exact",
        detail = "Only the required length — crisp & easy",
        dotColor = Color(0xFF16A34A),
        promptRule = "Keep the answer short and strictly the required length (3–5 short lines) — no long paragraphs or extra fluff."
    ),
    TutorLengthOption(
        label = "Ultra-Short (2–3 Lines)",
        detail = "Super quick revision answer",
        dotColor = Color(0xFFD97706),
        promptRule = "Keep the answer ultra-short (maximum 2–3 crisp lines) so it can be read in 10 seconds."
    ),
    TutorLengthOption(
        label = "Detailed but Simple",
        detail = "Slightly fuller breakdown for tricky topics",
        dotColor = Color(0xFF2563EB),
        promptRule = "Give a clear, well-spaced breakdown with short bullet points (still keep it concise and easy to read)."
    )
)

private val TutorExampleOptions = listOf(
    TutorExampleOption(
        label = "Everyday Real-Life Example",
        detail = "1 relatable daily-life example kids know",
        promptRule = "End with 1 best, super-simple daily-life example so I understand and remember it instantly."
    ),
    TutorExampleOption(
        label = "Solved Number Example",
        detail = "1 tiny worked example with easy numbers",
        promptRule = "End with 1 short, easy solved example using small numbers so I can see how it works."
    ),
    TutorExampleOption(
        label = "Fun Story / Memory Trick",
        detail = "1 fun analogy or quick memory trick",
        promptRule = "End with 1 fun 2-line analogy or memory trick so I never forget this concept."
    ),
    TutorExampleOption(
        label = "No Example Needed",
        detail = "Just the clean, direct answer",
        promptRule = "Do NOT add an extra example — return only the clean, direct answer."
    )
)

/**
 * Builds a clear, class-aware & board-aware ChatGPT prompt that enforces:
 * - Student's exact class & syllabus board
 * - Simple, child-friendly everyday English
 * - Strictly required short length (no lengthy filler)
 * - Clean formatting and chosen example style
 */
internal fun buildStudentDoubtPrompt(
    studentClass: String,
    subject: String,
    topic: String = "",
    doubt: String,
    answerStyle: String = "Simple & Short",
    hasPhoto: Boolean = false,
    boardLabel: String = "CBSE",
    lengthRule: String = TutorLengthOptions[0].promptRule,
    exampleRule: String = TutorExampleOptions[0].promptRule
): String {
    val cleanClass = studentClass.trim().ifBlank { "Class 10" }
    val cleanBoard = boardLabel.trim().ifBlank { "CBSE" }
    val cleanSubject = subject.trim().ifBlank { "General" }
    val cleanTopic = topic.trim()
    val cleanDoubt = doubt.trim().ifBlank {
        if (hasPhoto) "Please solve and explain the question shown in the attached photo."
        else ""
    }

    val styleInstruction = when (answerStyle) {
        "Step-by-Step" -> "Give only the essential numbered steps (short and clear, no extra filler)."
        "Exam-Ready Points", "Exam Points" -> "Format as 3–4 short, exam-ready bullet points suitable for school tests."
        else -> "Explain directly in simple, easy-to-read lines."
    }

    return buildString {
        append("I am a $cleanClass ($cleanBoard) student. Please clear my $cleanSubject doubt.")
        if (cleanTopic.isNotBlank()) {
            append("\nChapter / Topic: $cleanTopic")
        }
        append("\n\nDoubt: $cleanDoubt")
        if (hasPhoto) {
            append("\n(I have also attached a photo of the question.)")
        }
        append("\n\nAnswer Rules (FOLLOW STRICTLY):")
        append("\n1. Match $cleanClass level using very simple, easy-to-understand English.")
        append("\n2. $lengthRule")
        append("\n3. $styleInstruction")
        append("\n4. $exampleRule")
        append("\n5. Return ONLY what was asked with clean headings and neat spacing for easy reading.")
    }
}

private fun sampleDoubtsForSubject(subject: String): List<String> {
    return when {
        subject.contains("Math", ignoreCase = true) -> listOf(
            "How do I solve quadratic equations easily?",
            "Difference between perimeter and area?",
            "Easy trick to understand fractions & ratios"
        )
        subject.contains("Physics", ignoreCase = true) -> listOf(
            "What is Newton's 3rd Law of Motion?",
            "Difference between speed and velocity?",
            "How does Ohm's Law work?"
        )
        subject.contains("Chem", ignoreCase = true) -> listOf(
            "Difference between acids and bases?",
            "Chemical change vs physical change?",
            "How to balance a chemical equation easily?"
        )
        subject.contains("Bio", ignoreCase = true) -> listOf(
            "How does photosynthesis work?",
            "Difference between plant and animal cells?",
            "How does the human heart pump blood?"
        )
        subject.contains("Science", ignoreCase = true) -> listOf(
            "Why do we see lightning before thunder?",
            "How does photosynthesis work?",
            "Difference between mass and weight?"
        )
        subject.contains("English", ignoreCase = true) -> listOf(
            "Difference between active and passive voice?",
            "When to use 'has', 'have', and 'had'?",
            "How to write a neat formal letter?"
        )
        subject.contains("Social", ignoreCase = true) || subject.contains("History", ignoreCase = true) -> listOf(
            "What are the 3 branches of government?",
            "Difference between weather and climate?",
            "Why is democracy important?"
        )
        else -> listOf(
            "Explain this concept in very simple words",
            "Give me a quick 3-line summary of this chapter",
            "Help me understand this homework question"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiHomeworkBuddyScreen(
    onOpenChatGPT: (String, Uri?) -> Unit,
    onNavigateHome: () -> Unit
) {
    BackHandler { onNavigateHome() }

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

    // Subject inventory (merged in-memory + Class 1-10 defaults)
    val availableSubjects = remember(classSubjectsMap, activeStudent.classId, selectedClass.id, currentRole) {
        val targetId = if (currentRole == AppRole.STUDENT) activeStudent.classId else selectedClass.id
        val inMemory = classSubjectsMap[targetId].orEmpty()
        val merged = linkedSetOf<String>()
        inMemory.forEach { merged.add(it) }
        DefaultPracticeSubjects.forEach { merged.add(it.first) }
        merged.toList()
    }

    var selectedSubject by remember { mutableStateOf(availableSubjects.firstOrNull() ?: "Mathematics") }
    var topicText by remember { mutableStateOf("") }
    var doubtText by remember { mutableStateOf("") }

    // Customizations
    var selectedFormat by remember { mutableStateOf(TutorAnswerFormat.SIMPLE_AND_SHORT) }
    var selectedLength by remember { mutableStateOf(TutorLengthOptions[0]) }
    var lengthExpanded by remember { mutableStateOf(false) }
    var selectedExample by remember { mutableStateOf(TutorExampleOptions[0]) }
    var exampleExpanded by remember { mutableStateOf(false) }

    // Optional Photo
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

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
            Toast.makeText(context, "Question photo selected from Gallery", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            // Keep only in memory until ChatGPT redirect — never persist to disk
            capturedBitmap = bitmap
            selectedImageUri = null
            Toast.makeText(context, "Question photo captured!", Toast.LENGTH_SHORT).show()
        }
    }

    val hasPhoto = selectedImageUri != null || capturedBitmap != null

    val generatedPrompt = remember(
        targetClassName,
        effectiveBoardLabel,
        selectedSubject,
        topicText,
        doubtText,
        selectedFormat,
        selectedLength,
        selectedExample,
        hasPhoto
    ) {
        buildStudentDoubtPrompt(
            studentClass = targetClassName,
            subject = selectedSubject,
            topic = topicText,
            doubt = doubtText,
            answerStyle = selectedFormat.title,
            hasPhoto = hasPhoto,
            boardLabel = effectiveBoardLabel,
            lengthRule = selectedLength.promptRule,
            exampleRule = selectedExample.promptRule
        )
    }

    fun launchChatGptWithDoubt() {
        val finalSubject = selectedSubject
        val finalTopic = topicText.trim()
        val finalDoubt = doubtText.trim()
        val effectiveImageUri = selectedImageUri ?: capturedBitmap?.let { createTransientShareUri(context, it) }

        if (finalDoubt.isBlank() && effectiveImageUri == null) {
            Toast.makeText(context, "Please type, speak, or attach a photo of your doubt", Toast.LENGTH_SHORT).show()
            return
        }

        val finalPrompt = buildStudentDoubtPrompt(
            studentClass = targetClassName,
            subject = finalSubject,
            topic = finalTopic,
            doubt = finalDoubt,
            answerStyle = selectedFormat.title,
            hasPhoto = effectiveImageUri != null,
            boardLabel = effectiveBoardLabel,
            lengthRule = selectedLength.promptRule,
            exampleRule = selectedExample.promptRule
        )

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AI Tutor Doubt Prompt", finalPrompt))

        val toastText = if (effectiveImageUri != null) {
            "Opening ChatGPT with photo (prompt copied — paste if needed)"
        } else {
            "Opening ChatGPT for $targetClassName doubt..."
        }
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
        onOpenChatGPT(finalPrompt, effectiveImageUri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Ask AI Tutor", onBack = onNavigateHome)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. BRIGHT MINT-AQUA COLOURFUL HERO CARD (Matches Practice Tests Family)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFD1FAE5)),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.5.dp, Color(0xFF6EE7B7)),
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
                                                tint = Color(0xFF6EE7B7),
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
                                    text = "Clear Any Doubt Easily",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Short, simple explanations for your class with an easy example on ChatGPT!",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StudentReadingDeskIllustration(modifier = Modifier.size(86.dp, 72.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroSummaryChip(text = "🏛️ $effectiveBoardLabel", borderColor = Color(0xFF10B981).copy(alpha = 0.45f))
                            HeroSummaryChip(text = "${subjectEmoji(selectedSubject)} $selectedSubject", borderColor = Color(0xFF10B981).copy(alpha = 0.45f))
                            HeroSummaryChip(text = "✨ ${selectedFormat.shortLabel}", borderColor = Color(0xFF10B981).copy(alpha = 0.45f))
                            HeroSummaryChip(text = "📏 ${selectedLength.label.substringBefore("(").trim()}", borderColor = Color(0xFF10B981).copy(alpha = 0.45f))
                        }
                    }
                }
            }

            // 2. BOARD, SUBJECT & DOUBT COLLECTION CARD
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
                                availableSubjects.forEach { subject ->
                                    val isSelected = subject == selectedSubject
                                    Surface(
                                        color = if (isSelected) Color(0xFFFACC15) else Color(0xFFF8FAFC),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color(0xFFEAB308) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.clickable { selectedSubject = subject }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = subjectEmoji(subject), fontSize = 13.sp)
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = subject,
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

                        // Step 3: Chapter/Topic + Doubt Input + Voice + Photo
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "3. Your Doubt / Question",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GenesisColors.TextPrimary
                                )
                                VoiceCaptureChipButton(
                                    label = "Speak Doubt",
                                    promptHint = "Speak your $selectedSubject doubt clearly...",
                                    isAcademicText = true,
                                    onResultText = { spoken ->
                                        doubtText = mergeVoiceText(doubtText, spoken)
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = topicText,
                                onValueChange = { topicText = it },
                                placeholder = {
                                    Text(
                                        text = "Chapter / Topic (Optional) — e.g., Fractions, Light, Tenses",
                                        fontSize = 12.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = brand.primary,
                                    unfocusedBorderColor = GenesisColors.Border,
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFFAFCFF)
                                ),
                                trailingIcon = {
                                    if (topicText.isNotEmpty()) {
                                        IconButton(onClick = { topicText = "" }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear topic",
                                                tint = GenesisColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = doubtText,
                                onValueChange = { doubtText = it },
                                placeholder = {
                                    Text(
                                        text = "Type or speak your question clearly...\ne.g., Why does ice float on water?",
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextSecondary,
                                        lineHeight = 19.sp
                                    )
                                },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = brand.primary,
                                    unfocusedBorderColor = GenesisColors.Border,
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color(0xFFFAFCFF)
                                ),
                                trailingIcon = {
                                    if (doubtText.isNotEmpty()) {
                                        IconButton(onClick = { doubtText = "" }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear doubt",
                                                tint = GenesisColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Quick sample doubts for selected subject
                            Text(
                                text = "Quick pick for $selectedSubject:",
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
                                sampleDoubtsForSubject(selectedSubject).forEach { sample ->
                                    val isPicked = doubtText.equals(sample, ignoreCase = true)
                                    Surface(
                                        color = if (isPicked) Color(0xFFEDE9FE) else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPicked) Color(0xFF7C3AED) else Color(0xFFE2E8F0)
                                        ),
                                        modifier = Modifier.clickable { doubtText = sample }
                                    ) {
                                        Text(
                                            text = sample,
                                            fontSize = 11.sp,
                                            fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isPicked) Color(0xFF5B21B6) else GenesisColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            // Question Photo Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { cameraLauncher.launch() },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFFF8FAFF),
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
                                        text = "Snap Question",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = brand.primary
                                    )
                                }

                                OutlinedButton(
                                    onClick = { galleryLauncher.launch("image/*") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, brand.primary.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFFF8FAFF),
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
                                        text = "From Gallery",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = brand.primary
                                    )
                                }
                            }

                            if (hasPhoto) {
                                Surface(
                                    color = Color(0xFFF0FDF4),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Success.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        if (capturedBitmap != null) {
                                            Image(
                                                bitmap = capturedBitmap!!.asImageBitmap(),
                                                contentDescription = "Captured question photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, GenesisColors.Border, RoundedCornerShape(8.dp))
                                            )
                                        } else if (selectedImageUri != null) {
                                            AsyncImage(
                                                model = selectedImageUri,
                                                contentDescription = "Selected question photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, GenesisColors.Border, RoundedCornerShape(8.dp))
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Question photo ready",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GenesisColors.Success
                                            )
                                            Text(
                                                text = "Will be shared directly to ChatGPT with your prompt",
                                                fontSize = 11.sp,
                                                color = GenesisColors.TextSecondary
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
                                                tint = GenesisColors.Emergency,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. COLOURFUL ANSWER FORMAT CARDS (Simple & Short / Step-by-Step / Exam Points)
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
                            text = "4. Choose Answer Format",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )

                        TutorAnswerFormat.entries.forEach { mode ->
                            val isSelected = selectedFormat == mode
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
                                    .clickable { selectedFormat = mode }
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

            // 4. CUSTOMIZE TUTOR RESPONSE DROPDOWNS (Length & Example Style)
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
                            text = "5. Customize Length & Example",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )

                        // Response Length Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Answer Length",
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
                                        .clickable { lengthExpanded = true }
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
                                                    .background(selectedLength.dotColor, CircleShape)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedLength.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedLength.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose answer length",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = lengthExpanded,
                                    onDismissRequest = { lengthExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    TutorLengthOptions.forEach { opt ->
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .background(opt.dotColor, CircleShape)
                                                )
                                            },
                                            text = {
                                                Column {
                                                    Text(
                                                        text = opt.label,
                                                        fontWeight = if (opt == selectedLength) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (opt == selectedLength) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = opt.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedLength = opt
                                                lengthExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Example Type Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Example Style",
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
                                        .clickable { exampleExpanded = true }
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
                                                    .background(Color(0xFFFEF3C7), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lightbulb,
                                                    contentDescription = null,
                                                    tint = Color(0xFFD97706),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedExample.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedExample.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose example style",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = exampleExpanded,
                                    onDismissRequest = { exampleExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    TutorExampleOptions.forEach { ex ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = ex.label,
                                                        fontWeight = if (ex == selectedExample) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (ex == selectedExample) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = ex.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedExample = ex
                                                exampleExpanded = false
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
                                        clipboard.setPrimaryClip(ClipData.newPlainText("AI Tutor Doubt Prompt", generatedPrompt))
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
                                    contentDescription = "Toggle preview",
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
                                    text = generatedPrompt,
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
                Button(
                    onClick = { launchChatGptWithDoubt() },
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
                        text = "Ask AI Tutor on ChatGPT",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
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
                    text = "$targetClassName • $effectiveBoardLabel • $selectedSubject • ${selectedFormat.shortLabel}",
                    fontSize = 11.sp,
                    color = GenesisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

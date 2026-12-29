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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.theme.GenesisColors
import java.io.File
import java.io.FileOutputStream

// ============================================================================
// TEACHER LESSON PLANNER (1-TAP VISUAL LESSON PLAN VIA CHATGPT — $0 API COST)
//  • Designed to save teachers 30+ mins/day with zero confusing tech:
//    Pick Board (CBSE / State Board), Class, Subject, Chapter & Days -> 1 tap!
// ============================================================================

@Composable
fun TeacherLessonPlanScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()

    val defaultClass = remember(selectedClass.id) {
        selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").substringBefore("-").trim() }
            .ifBlank { "Class 8" }
    }
    val classSubjects = remember(selectedClass.id, classSubjectsMap) {
        val dynamic = classSubjectsMap[selectedClass.id].orEmpty()
        (dynamic + listOf("Mathematics", "Science", "English", "Hindi", "Telugu", "Social", "Physics", "Chemistry", "Biology"))
            .distinct()
    }

    var board by remember { mutableStateOf("CBSE") } // "CBSE" or "State Board"
    var className by remember { mutableStateOf(defaultClass) }
    var subject by remember { mutableStateOf(classSubjects.firstOrNull() ?: "Mathematics") }
    var chapterName by remember { mutableStateOf("") }
    var daysInput by remember { mutableStateOf("5") }

    fun buildVisualLessonPlanPrompt(): String {
        val cleanDays = daysInput.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 30) ?: 5
        val boardLabel = if (board == "CBSE") "CBSE (NCERT syllabus)" else "Indian State Board syllabus"
        return """
Act as an expert Indian school master teacher and instructional designer.
Create a crisp, ready-to-teach, VISUAL day-by-day Lesson Plan for:
• Board: $boardLabel
• Class: $className
• Subject: $subject
• Chapter: ${chapterName.trim()}
• Duration: $cleanDays Days (40 minutes per period)

Make it super easy for a teacher to scan in 2 minutes before class — NO long paragraphs!
Use clean tables, bullet points, emojis, and simple VISUAL diagrams (ASCII flowcharts, mind maps, or blackboard sketches I can draw on the board in 30 seconds).

Include:
1. **Chapter Overview & Visual Mind Map** (1 simple tree/diagram showing how all topics in "${chapterName.trim()}" connect).
2. **Day-by-Day Plan (Day 1 to Day $cleanDays)** — for EACH day give:
   - **Topic & Learning Goal** (1 line)
   - **40-Min Period Flow:**
     • 5 min Hook / Real-life Indian example
     • 20 min Core Concept + Simple Blackboard Visual/Diagram to draw
     • 10 min Quick Classroom Activity / Solved Example
     • 5 min Recap & Exit Check
   - **3 Quick Oral Check Questions** (with short answers)
   - **Short Homework** (2–3 questions max)
3. **Common Student Mistakes & Easy Memory Tricks** (3–5 bullets).
4. **End-of-Chapter Quick Assessment** (5 mixed questions: MCQ, short answer, application).

Keep the language clear, practical, and directly usable in a real classroom.
        """.trimIndent()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "AI Lesson Planner", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Simple helpful intro banner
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
                                    colors = listOf(Color(0xFFFEF08A), Color(0xFFFEF9C3), Color(0xFFE0E7FF), Color(0xFFDDD6FE))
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
                                    text = "Smart Lesson Plan with ${activeAi.displayName}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A),
                                    lineHeight = 23.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Snap a textbook page or pick options — get a visual day-by-day teaching plan!",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF4F46E5), modifier = Modifier.size(38.dp))
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroSummaryChip(text = "🏛️ $board", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "🎓 $className", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "${subjectEmoji(subject)} $subject", borderColor = Color(0xFFCBD5E1))
                            HeroSummaryChip(text = "📅 ${daysInput.ifBlank { "3" }} Days", borderColor = Color(0xFFCBD5E1))
                        }
                    }
                }
            }

            // Compact 2x2 Select Options Card + Photo/Chapter Card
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Select Options",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )

                        // Row 1: Board | Class
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AiOptionDropdownCell(
                                label = "Board",
                                value = board,
                                icon = Icons.Rounded.AccountBalance,
                                iconTint = Color(0xFF059669),
                                options = listOf("CBSE", "State Board"),
                                onSelect = { board = it },
                                modifier = Modifier.weight(1f)
                            )
                            AiOptionDropdownCell(
                                label = "Class",
                                value = className,
                                icon = Icons.Rounded.School,
                                iconTint = Color(0xFF1E3A8A),
                                options = (1..12).map { "Class $it" },
                                onSelect = { className = it },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Row 2: Subject | Days
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AiOptionDropdownCell(
                                label = "Subject",
                                value = subject,
                                icon = Icons.Rounded.MenuBook,
                                iconTint = Color(0xFF2563EB),
                                options = classSubjects,
                                onSelect = { subject = it },
                                modifier = Modifier.weight(1f)
                            )
                            AiOptionDropdownCell(
                                label = "Days",
                                value = "${daysInput.ifBlank { "3" }} Days",
                                icon = Icons.Rounded.CalendarMonth,
                                iconTint = Color(0xFF4F46E5),
                                options = listOf("2 Days", "3 Days", "5 Days", "7 Days", "10 Days"),
                                onSelect = { d -> daysInput = d.substringBefore(" ").trim() },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // 4. Chapter Name OR Textbook Photo (Camera / Gallery)
                        var attachedPhotoUri by remember { mutableStateOf<Uri?>(null) }

                        val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                            if (uri != null) attachedPhotoUri = uri
                        }
                        val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
                            if (bmp != null) {
                                runCatching {
                                    val dir = File(context.cacheDir, "lesson_plan_photos").apply { mkdirs() }
                                    val file = File(dir, "chapter_${System.currentTimeMillis()}.jpg")
                                    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                    attachedPhotoUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                }
                            }
                        }

                        AiSnapPhotoAndInputCard(
                            sectionTitle = if (attachedPhotoUri != null) "4. Snap Textbook Page or Chapter (Optional)" else "4. Snap Textbook Page or Enter Chapter *",
                            textValue = chapterName,
                            onTextValueChange = { chapterName = it },
                            placeholderText = "Type chapter name or tap mic to speak...",
                            voicePromptHint = "Speak chapter name...",
                            onCameraClick = { cameraLauncher.launch(null) },
                            onGalleryClick = { galleryLauncher.launch("image/*") },
                            imageUris = listOfNotNull(attachedPhotoUri),
                            photoPreviewSubtitle = "Textbook page attached • Tap ↻ to rotate",
                            onRemoveUri = { attachedPhotoUri = null },
                            onRotateUri = { _, uri -> attachedPhotoUri = rotateImageUri90(context, uri) },
                            onClearAllPhotos = { attachedPhotoUri = null },
                            quickChipsLabel = "Quick chapter examples:",
                            quickChips = listOf("Quadratic Equations", "Photosynthesis", "Force & Pressure", "Light & Reflection", "Tenses"),
                            onQuickChipClick = { chap -> chapterName = chap }
                        )

                        // 5. Number of Days
                        Column {
                            Text("5. Teaching Days *", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("2", "3", "5", "7", "10").forEach { d ->
                                    val sel = daysInput == d
                                    Surface(
                                        color = if (sel) GenesisColors.Primary else Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clickable { daysInput = d }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${d}d",
                                                color = if (sel) Color.White else GenesisColors.TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = daysInput,
                                onValueChange = { daysInput = it.filter { ch -> ch.isDigit() }.take(2) },
                                label = { Text("Or enter custom days (1–30)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val canGenerate = (chapterName.trim().length >= 2 || attachedPhotoUri != null) && (daysInput.toIntOrNull() ?: 0) >= 1

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AiGradientPrimaryButton(
                                text = "Generate Lesson Plan",
                                onClick = {
                                    if (!canGenerate) {
                                        Toast.makeText(context, "Please enter a chapter name or attach a textbook photo", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val prompt = buildVisualLessonPlanPrompt()
                                        openChatGptWithImages(context, prompt, listOfNotNull(attachedPhotoUri))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            AiProviderDropdownButton()
                        }

                        OutlinedButton(
                            onClick = {
                                val prompt = buildVisualLessonPlanPrompt()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Lesson Plan Prompt", prompt))
                                Toast.makeText(context, "Lesson Plan prompt copied!", Toast.LENGTH_SHORT).show()
                            },
                            enabled = canGenerate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Prompt", color = GenesisColors.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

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
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(24.dp))
                        Column {
                            Text(
                                text = "Ready-to-Teach Visual Lesson Plan in 10 Seconds",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Text(
                                text = "Enter board, chapter & days — get a day-by-day plan with blackboard diagrams, activities & homework.",
                                fontSize = 11.5.sp,
                                color = GenesisColors.TextSecondary,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // Form Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 1. Board Selector: CBSE vs State Board
                        Column {
                            Text("1. Select Board *", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf("CBSE", "State Board").forEach { option ->
                                    val selected = board == option
                                    Surface(
                                        color = if (selected) GenesisColors.Primary else Color(0xFFF8FAFC),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, if (selected) GenesisColors.Primary else GenesisColors.Border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clickable { board = option }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = option,
                                                color = if (selected) Color.White else GenesisColors.TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Class Quick Selector
                        Column {
                            Text("2. Class *", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                (1..12).map { "Class $it" }.forEach { cls ->
                                    SubjectChip(
                                        label = cls,
                                        selected = className.equals(cls, ignoreCase = true),
                                        activeColor = GenesisColors.Primary,
                                        onClick = { className = cls }
                                    )
                                }
                            }
                        }

                        // 3. Subject Quick Selector
                        Column {
                            Text("3. Subject *", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GenesisColors.TextPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                classSubjects.forEach { subj ->
                                    SubjectChip(
                                        label = subj,
                                        selected = subject.equals(subj, ignoreCase = true),
                                        activeColor = GenesisColors.Teal,
                                        onClick = { subject = subj }
                                    )
                                }
                            }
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

                        OutlinedTextField(
                            value = chapterName,
                            onValueChange = { chapterName = it },
                            label = { Text(if (attachedPhotoUri != null) "4. Chapter Name (Optional with photo)" else "4. Chapter Name *") },
                            placeholder = { Text("e.g. Quadratic Equations, Photosynthesis, Light") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Camera & Gallery Photo Upload (No typing needed if photo is uploaded!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { cameraLauncher.launch(null) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GenesisColors.Primary)
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Camera", color = GenesisColors.Primary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            }
                            OutlinedButton(
                                onClick = { galleryLauncher.launch("image/*") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, GenesisColors.Teal)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = GenesisColors.Teal, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gallery", color = GenesisColors.Teal, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            }
                        }

                        if (attachedPhotoUri != null) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = attachedPhotoUri,
                                    contentDescription = "Chapter Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                IconButton(
                                    onClick = {
                                        attachedPhotoUri?.let { current ->
                                            attachedPhotoUri = rotateImageUri90(context, current)
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(32.dp)
                                        .background(Color(0xDD1E40AF), RoundedCornerShape(999.dp))
                                ) {
                                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90°", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { attachedPhotoUri = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(28.dp)
                                        .background(Color(0xAA0F172A), RoundedCornerShape(999.dp))
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    val prompt = buildVisualLessonPlanPrompt()
                                    openChatGptWithImages(context, prompt, listOfNotNull(attachedPhotoUri))
                                },
                                enabled = canGenerate,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Generate Lesson Plan",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1
                                )
                            }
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

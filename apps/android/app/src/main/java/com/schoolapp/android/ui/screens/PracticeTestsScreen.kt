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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.theme.GenesisColors
import com.schoolapp.android.ui.theme.LocalSchoolBrand

// ============================================================================
// PRACTICE TESTS — STUDENT-USABLE, ZERO-BACKEND CHATGPT PRACTICE STUDIO
// ============================================================================

private enum class PracticeFormatMode(
    val title: String,
    val badge: String,
    val description: String,
    val shortLabel: String,
    val bgColor: Color,
    val borderColor: Color,
    val accentColor: Color,
    val badgeBg: Color
) {
    QUESTIONS_ONLY(
        title = "Questions Only",
        badge = "Strictly No Answers",
        description = "Pure self-test! Only questions — zero answers or hints.",
        shortLabel = "No Answers",
        bgColor = Color(0xFFFEF3C7),
        borderColor = Color(0xFFD97706),
        accentColor = Color(0xFF92400E),
        badgeBg = Color(0xFFFDE68A)
    ),
    QUESTIONS_WITH_ANSWERS(
        title = "Questions + Answers",
        badge = "Answer Key at End",
        description = "All questions first, followed by a short, clean Answer Key.",
        shortLabel = "With Answers",
        bgColor = Color(0xFFD1FAE5),
        borderColor = Color(0xFF059669),
        accentColor = Color(0xFF065F46),
        badgeBg = Color(0xFFA7F3D0)
    ),
    EXAMPLES_BEFORE_QUESTIONS(
        title = "Examples First + Questions",
        badge = "Learn & Practise",
        description = "Simple concept & 1–2 easy examples first, then practice questions.",
        shortLabel = "Examples + Qs",
        bgColor = Color(0xFFDBEAFE),
        borderColor = Color(0xFF2563EB),
        accentColor = Color(0xFF1E40AF),
        badgeBg = Color(0xFFBFDBFE)
    )
}

private data class DifficultyOption(
    val label: String,
    val detail: String,
    val dotColor: Color
)

private data class QuestionTypeOption(
    val label: String,
    val detail: String,
    val promptRule: String
)

private val PracticeDifficultyOptions = listOf(
    DifficultyOption("Easy", "Basics & warm-up", Color(0xFF16A34A)),
    DifficultyOption("Medium", "Standard school exam level", Color(0xFFD97706)),
    DifficultyOption("Hard", "Challenging & HOTS questions", Color(0xFFDC2626)),
    DifficultyOption("Mixed (Easy to Hard)", "Starts easy and steps up", Color(0xFF7C3AED))
)

private val PracticeQuestionTypeOptions = listOf(
    QuestionTypeOption(
        label = "Normal Textbook Questions (No Options)",
        detail = "Standard textbook exercise questions without MCQ options",
        promptRule = "Every question MUST be a normal school textbook exercise question (direct question with NO multiple-choice options)."
    ),
    QuestionTypeOption(
        label = "MCQs (4 Options A–D)",
        detail = "Choose the right option from A, B, C, D",
        promptRule = "Every question MUST be a multiple-choice question with exactly 4 options labeled A), B), C), D)."
    ),
    QuestionTypeOption(
        label = "Short Answer (No Options)",
        detail = "Direct questions without options (2–3 lines)",
        promptRule = "Every question MUST be a direct short-answer question with NO multiple-choice options."
    ),
    QuestionTypeOption(
        label = "Fill in the Blanks",
        detail = "Complete the missing word or number",
        promptRule = "Every question MUST be a Fill-in-the-Blank sentence using '_____' for the missing word or value (NO MCQ options)."
    ),
    QuestionTypeOption(
        label = "True or False",
        detail = "Decide whether each statement is True or False",
        promptRule = "Every question MUST be a clear True or False statement ending with '[True / False]'."
    ),
    QuestionTypeOption(
        label = "Very Short / One-Word",
        detail = "1-word, 1-number, or 1-line answers (No options)",
        promptRule = "Every question MUST be a very short question needing only a 1-word, 1-number, or 1-line answer (NO MCQ options)."
    ),
    QuestionTypeOption(
        label = "Match the Following",
        detail = "Neat Column A & shuffled Column B table",
        promptRule = "Present a clean two-column Match the Following table: Column A numbered 1..N and shuffled Column B labeled a, b, c... with NO extra MCQ options."
    ),
    QuestionTypeOption(
        label = "Word Problems / Numericals",
        detail = "Real-life math & science problems (No options)",
        promptRule = "Every question MUST be a simple, practical word problem or numerical suitable for the student's class (NO MCQ options)."
    ),
    QuestionTypeOption(
        label = "Long Answer (3–5 Marks)",
        detail = "Structured school exam questions (No options)",
        promptRule = "Every question MUST be a clear 3-to-5 mark school exam question with NO multiple-choice options."
    ),
    QuestionTypeOption(
        label = "Case-Based / Passage",
        detail = "Short 3-line story/passage + questions",
        promptRule = "Start with one short, easy 3-line real-life passage, then ask the requested number of simple questions based on it."
    ),
    QuestionTypeOption(
        label = "Mixed Exam Pattern",
        detail = "MCQs + Fill in the Blanks + Short Answers",
        promptRule = "Include a balanced mix of MCQs (with A–D options), Fill in the Blanks, and Short Answer questions (without options), with each type clearly labeled."
    )
)

internal val DefaultPracticeSubjects = listOf(
    "Mathematics" to "📐",
    "Science" to "🔬",
    "Physics" to "⚡",
    "Chemistry" to "🧪",
    "Biology" to "🌱",
    "English" to "📖",
    "Social Studies" to "🌍",
    "Hindi" to "📝",
    "Telugu" to "✍️",
    "Computer Science" to "💻",
    "EVS / GK" to "🌟"
)

internal val PopularStateBoards = listOf(
    "General State Board",
    "Telangana",
    "Andhra Pradesh",
    "Maharashtra",
    "Tamil Nadu",
    "Karnataka",
    "Kerala",
    "Uttar Pradesh",
    "Gujarat"
)

internal val DefaultClassChoices = (1..10).map { "Class $it" }.reversed()

internal fun clearTransientChatGptShareFiles(context: Context) {
    runCatching {
        context.cacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("chatgpt_transient_share")) {
                file.delete()
            }
        }
    }
}

internal fun createTransientShareUri(context: Context, bitmap: Bitmap): Uri? {
    return createTransientShareUris(context, listOf(bitmap)).firstOrNull()
}

internal fun createTransientShareUris(context: Context, bitmaps: List<Bitmap>): List<Uri> {
    clearTransientChatGptShareFiles(context)
    val result = mutableListOf<Uri>()
    bitmaps.forEachIndexed { idx, bitmap ->
        runCatching {
            val file = java.io.File(context.cacheDir, "chatgpt_transient_share_$idx.jpg")
            java.io.FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            }
            file.deleteOnExit()
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            result.add(uri)
        }
    }
    return result
}

enum class AiProvider(
    val displayName: String,
    val packages: List<String>,
    val playStorePackage: String,
    val webBaseUrl: String
) {
    CHATGPT("ChatGPT", listOf("com.openai.chatgpt"), "com.openai.chatgpt", "https://chatgpt.com/"),
    GEMINI("Gemini", listOf("com.google.android.apps.bard", "com.google.android.googlequicksearchbox"), "com.google.android.apps.bard", "https://gemini.google.com/app"),
    CLAUDE("Claude", listOf("com.anthropic.claude"), "com.anthropic.claude", "https://claude.ai/new")
}

internal data class PendingAiLaunch(
    val prompt: String?,
    val imageUris: List<Uri>,
    val provider: AiProvider
)

internal val selectedAiProviderState = mutableStateOf(AiProvider.CHATGPT)
internal val pendingAiInstallPromptState = mutableStateOf<PendingAiLaunch?>(null)
internal var pendingAutoLaunchAfterInstall: PendingAiLaunch? = null

internal fun isAiProviderInstalled(context: Context, provider: AiProvider): Boolean {
    val pm = context.packageManager
    return provider.packages.any { pkg ->
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }
}

private fun openPlayStoreForAiApp(context: Context, packageName: String) {
    try {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(marketIntent)
    } catch (_: Exception) {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
    }
}

@Composable
internal fun AiAppInstallPromptDialog() {
    val pending = pendingAiInstallPromptState.value ?: return
    val context = LocalContext.current
    val providerName = pending.provider.displayName
    val hasPhotos = pending.imageUris.isNotEmpty()

    AlertDialog(
        onDismissRequest = { pendingAiInstallPromptState.value = null },
        containerColor = Color.White,
        shape = RoundedCornerShape(22.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(GenesisColors.Primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = GenesisColors.Primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        },
        title = {
            Text(
                text = "Install $providerName for 1-Tap Photo AI",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = GenesisColors.TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (hasPhotos) {
                        "$providerName app is not installed on this phone yet. Install the free official $providerName app from Play Store so your photo and prompt open directly inside the app — even without typing!"
                    } else {
                        "$providerName app is not installed on this phone yet. Install the free official $providerName app from Play Store for the fastest 1-tap AI experience with photo support."
                    },
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    lineHeight = 20.sp
                )
                Surface(
                    color = Color(0xFFF0F9FF),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFBAE6FD))
                ) {
                    Text(
                        text = "Tip: After installing from Play Store, return to Campusly — your photo & prompt will open automatically!",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0369A1),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    pendingAutoLaunchAfterInstall = pending
                    pendingAiInstallPromptState.value = null
                    openPlayStoreForAiApp(context, pending.provider.playStorePackage)
                },
                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Download from Play Store", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    pendingAiInstallPromptState.value = null
                    openChatGptWithImages(
                        context = context,
                        prompt = pending.prompt,
                        imageUris = pending.imageUris,
                        provider = pending.provider,
                        bypassInstallPrompt = true
                    )
                }
            ) {
                Text("Continue in Chrome", color = GenesisColors.TextSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun AiProviderDropdownButton(
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected by selectedAiProviderState

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color(0xFF0F172A)
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(50.dp)
        ) {
            Text(
                text = selected.displayName,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Choose AI",
                tint = Color(0xFF475569),
                modifier = Modifier.size(18.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(Color.White)
        ) {
            AiProvider.entries.forEach { provider ->
                val isSel = provider == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = provider.displayName,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSel) GenesisColors.Primary else GenesisColors.TextPrimary,
                            fontSize = 14.sp
                        )
                    },
                    trailingIcon = if (isSel) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(16.dp)) }
                    } else null,
                    onClick = {
                        selectedAiProviderState.value = provider
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
internal fun AiGradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradientBrush = androidx.compose.ui.graphics.Brush.horizontalGradient(
        colors = listOf(Color(0xFF2563EB), Color(0xFF4F46E5))
    )
    Surface(
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 3.dp,
        color = Color.Transparent,
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(gradientBrush)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AiSnapPhotoAndInputCard(
    sectionTitle: String,
    textValue: String,
    onTextValueChange: (String) -> Unit,
    placeholderText: String,
    voicePromptHint: String,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    imageUris: List<Uri> = emptyList(),
    capturedBitmaps: List<Bitmap> = emptyList(),
    photoPreviewSubtitle: String = "Tap ↻ to rotate photo",
    onRemoveUri: (Uri) -> Unit = {},
    onRemoveBitmap: (Int) -> Unit = {},
    onRotateUri: ((Int, Uri) -> Unit)? = null,
    onRotateBitmap: ((Int) -> Unit)? = null,
    onClearAllPhotos: () -> Unit = {},
    quickChipsLabel: String? = null,
    quickChips: List<String> = emptyList(),
    onQuickChipClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val spoken = res.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            onTextValueChange(mergeVoiceText(textValue, spoken))
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = sectionTitle,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF0F172A)
        )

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
                // Prominent 2-Tile Photo Bar: Take Photo | Upload Photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clickable(onClick = onCameraClick)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = "Take Photo",
                                tint = Color(0xFF1E293B),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = "Take Photo",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }
                    }

                    Surface(
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clickable(onClick = onGalleryClick)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Upload Photo",
                                tint = Color(0xFF1E293B),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = "Upload Photo",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                        }
                    }
                }

                // Rounded Text Input with Circular Blue Mic Icon Inside
                OutlinedTextField(
                    value = textValue,
                    onValueChange = onTextValueChange,
                    placeholder = {
                        Text(
                            text = placeholderText,
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8)
                        )
                    },
                    minLines = 1,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF2563EB),
                        unfocusedBorderColor = Color(0xFFCBD5E1),
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            if (textValue.isNotEmpty()) {
                                IconButton(
                                    onClick = { onTextValueChange("") },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB))
                                    .clickable {
                                        runCatching {
                                            val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                putExtra(
                                                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                                )
                                                putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, voicePromptHint)
                                            }
                                            speechLauncher.launch(intent)
                                        }.onFailure {
                                            Toast.makeText(context, "Voice input not available on this device", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "Speak",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Attached Photo Preview Strip with 1-Tap Rotate 90°
                if (imageUris.isNotEmpty() || capturedBitmaps.isNotEmpty()) {
                    MultiPhotoPreviewStrip(
                        imageUris = imageUris,
                        capturedBitmaps = capturedBitmaps,
                        subtitle = photoPreviewSubtitle,
                        accentColor = GenesisColors.Success,
                        onRemoveUri = onRemoveUri,
                        onRemoveBitmap = onRemoveBitmap,
                        onRotateUri = onRotateUri,
                        onRotateBitmap = onRotateBitmap,
                        onClearAll = onClearAllPhotos
                    )
                }

                // Micro Suggestion Chips
                if (quickChips.isNotEmpty() && onQuickChipClick != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!quickChipsLabel.isNullOrBlank()) {
                            Text(
                                text = quickChipsLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = GenesisColors.TextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            quickChips.forEach { chip ->
                                val isPicked = textValue.equals(chip, ignoreCase = true)
                                Surface(
                                    color = if (isPicked) Color(0xFFDBEAFE) else Color(0xFFF8FAFC),
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPicked) Color(0xFF2563EB) else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier.clickable { onQuickChipClick(chip) }
                                ) {
                                    Text(
                                        text = chip,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPicked) Color(0xFF1D4ED8) else Color(0xFF334155),
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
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

private fun saveImageToGalleryForChromeAttach(context: Context, uri: Uri) {
    runCatching {
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return
        val fileName = "Campusly_AI_${System.currentTimeMillis()}.jpg"
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Campusly")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val destUri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(destUri)?.use { it.write(bytes) }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
        }
    }
}

private fun openUrlInChromeOrBrowser(context: Context, url: String) {
    val parsedUri = Uri.parse(url)
    try {
        val chromeIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
            setPackage("com.android.chrome")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chromeIntent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_VIEW, parsedUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }
}

internal fun openChatGptWithImages(
    context: Context,
    prompt: String?,
    imageUris: List<Uri>,
    provider: AiProvider = selectedAiProviderState.value,
    bypassInstallPrompt: Boolean = false
) {
    // Always copy prompt to clipboard so user can 1-tap paste if any AI app/browser ignores prefill
    if (!prompt.isNullOrBlank()) {
        runCatching {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cb?.setPrimaryClip(ClipData.newPlainText("${provider.displayName} Prompt", prompt))
        }
    }

    val cleanUris = imageUris.distinct()
    // 1. Check if the selected native AI app is installed -> open directly with images + prompt
    if (isAiProviderInstalled(context, provider)) {
        if (cleanUris.size == 1) {
            val singleUri = cleanUris.first()
            for (pkg in provider.packages) {
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_STREAM, singleUri)
                        if (!prompt.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, prompt)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        setPackage(pkg)
                    }
                    context.startActivity(shareIntent)
                    return
                } catch (_: Exception) {}
            }
        } else if (cleanUris.size > 1) {
            val uriList = ArrayList(cleanUris)
            for (pkg in provider.packages) {
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriList)
                        if (!prompt.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, prompt)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        setPackage(pkg)
                    }
                    context.startActivity(shareIntent)
                    return
                } catch (_: Exception) {}
            }
        } else if (!prompt.isNullOrBlank()) {
            for (pkg in provider.packages) {
                try {
                    val textIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, prompt)
                        setPackage(pkg)
                    }
                    context.startActivity(textIntent)
                    return
                } catch (_: Exception) {}
            }
        }
    } else if (!bypassInstallPrompt) {
        // Selected AI app is NOT installed -> show Play Store install popup (with Chrome fallback option)
        pendingAiInstallPromptState.value = PendingAiLaunch(
            prompt = prompt,
            imageUris = cleanUris,
            provider = provider
        )
        return
    }

    // 2. Native AI app not installed -> Open directly in Chrome with pre-filled prompt!
    // If pictures were attached, save them to Gallery (Pictures/Campusly) so they appear #1 in Recents when tapping Attach in Chrome.
    if (cleanUris.isNotEmpty()) {
        cleanUris.forEach { saveImageToGalleryForChromeAttach(context, it) }
        val photoWord = if (cleanUris.size == 1) "photo is" else "${cleanUris.size} photos are"
        android.widget.Toast.makeText(
            context,
            "Opening ${provider.displayName} in Chrome! Your $photoWord saved at the top of Gallery — tap 📎 to attach.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }

    val url = when {
        provider == AiProvider.CHATGPT && !prompt.isNullOrBlank() ->
            "https://chatgpt.com/?q=" + java.net.URLEncoder.encode(prompt, "UTF-8")
        provider == AiProvider.CLAUDE && !prompt.isNullOrBlank() ->
            "https://claude.ai/new?q=" + java.net.URLEncoder.encode(prompt, "UTF-8")
        else -> provider.webBaseUrl
    }
    openUrlInChromeOrBrowser(context, url)
}

internal fun rotateBitmap90(bitmap: Bitmap): Bitmap {
    return runCatching {
        val matrix = android.graphics.Matrix().apply { postRotate(90f) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}

internal fun rotateImageUri90(context: Context, uri: Uri): Uri {
    return runCatching {
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return uri
        val exifDegrees = runCatching {
            val exif = android.media.ExifInterface(java.io.ByteArrayInputStream(bytes))
            when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return uri
        val matrix = android.graphics.Matrix().apply { postRotate(exifDegrees + 90f) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

        val dir = java.io.File(context.cacheDir, "rotated_images").apply { mkdirs() }
        val outFile = java.io.File(dir, "rot_${System.currentTimeMillis()}_${(100..999).random()}.jpg")
        java.io.FileOutputStream(outFile).use { out ->
            rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }.getOrDefault(uri)
}

internal fun rotateLocalPhotoFile90(file: java.io.File): Boolean {
    return runCatching {
        if (!file.exists()) return false
        val bytes = file.readBytes()
        val exifDegrees = runCatching {
            val exif = android.media.ExifInterface(java.io.ByteArrayInputStream(bytes))
            when (exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return false
        val matrix = android.graphics.Matrix().apply { postRotate(exifDegrees + 90f) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        java.io.FileOutputStream(file).use { out ->
            rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        true
    }.getOrDefault(false)
}

@Composable
internal fun MultiPhotoPreviewStrip(
    imageUris: List<Uri>,
    capturedBitmaps: List<Bitmap> = emptyList(),
    subtitle: String = "Tap Camera or Gallery to add more • Tap ↻ to rotate",
    accentColor: Color = GenesisColors.Primary,
    onRemoveUri: (Uri) -> Unit,
    onRemoveBitmap: (Int) -> Unit = {},
    onRotateUri: ((Int, Uri) -> Unit)? = null,
    onRotateBitmap: ((Int) -> Unit)? = null,
    onClearAll: () -> Unit
) {
    val totalCount = imageUris.size + capturedBitmaps.size
    if (totalCount == 0) return

    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (totalCount == 1) "1 Photo Attached" else "$totalCount Photos Attached",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    Text(
                        text = subtitle,
                        fontSize = 10.sp,
                        color = GenesisColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onClearAll,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Clear All", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Emergency)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                capturedBitmaps.forEachIndexed { idx, bmp ->
                    Box(modifier = Modifier.size(82.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Captured photo ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, GenesisColors.Border, RoundedCornerShape(10.dp))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(22.dp)
                                .background(Color(0xCCDC2626), CircleShape)
                                .clickable { onRemoveBitmap(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove photo",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        if (onRotateBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(24.dp)
                                    .background(Color(0xDD1E40AF), CircleShape)
                                    .clickable { onRotateBitmap(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = "Rotate 90°",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
                imageUris.forEachIndexed { idx, uri ->
                    Box(modifier = Modifier.size(82.dp)) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "Selected photo ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, GenesisColors.Border, RoundedCornerShape(10.dp))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(22.dp)
                                .background(Color(0xCCDC2626), CircleShape)
                                .clickable { onRemoveUri(uri) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove photo",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        if (onRotateUri != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .size(24.dp)
                                    .background(Color(0xDD1E40AF), CircleShape)
                                    .clickable { onRotateUri(idx, uri) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = "Rotate 90°",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun subjectEmoji(subject: String): String {
    return when {
        subject.contains("Math", ignoreCase = true) -> "📐"
        subject.contains("Phys", ignoreCase = true) -> "⚡"
        subject.contains("Chem", ignoreCase = true) -> "🧪"
        subject.contains("Bio", ignoreCase = true) -> "🌱"
        subject.contains("Sci", ignoreCase = true) -> "🔬"
        subject.contains("Eng", ignoreCase = true) -> "📖"
        subject.contains("Social", ignoreCase = true) || subject.contains("Hist", ignoreCase = true) -> "🌍"
        subject.contains("Comp", ignoreCase = true) -> "💻"
        subject.contains("Hindi", ignoreCase = true) -> "📝"
        subject.contains("Telugu", ignoreCase = true) -> "✍️"
        else -> "📚"
    }
}

private fun quickChaptersForSubject(subject: String): List<String> {
    return when {
        subject.contains("Math", ignoreCase = true) -> listOf(
            "Fractions & Decimals",
            "Linear Equations",
            "Quadratic Equations",
            "Triangles & Angles",
            "Percentages & Ratio"
        )
        subject.contains("Phys", ignoreCase = true) -> listOf(
            "Laws of Motion",
            "Light & Reflection",
            "Electricity & Ohm's Law",
            "Force & Pressure",
            "Sound Waves"
        )
        subject.contains("Chem", ignoreCase = true) -> listOf(
            "Acids, Bases & Salts",
            "Chemical Reactions",
            "Metals & Non-Metals",
            "Atoms & Molecules",
            "Carbon Compounds"
        )
        subject.contains("Bio", ignoreCase = true) -> listOf(
            "Photosynthesis",
            "Cell Structure",
            "Human Digestive System",
            "Life Processes",
            "Heredity & Genetics"
        )
        subject.contains("Sci", ignoreCase = true) -> listOf(
            "Photosynthesis",
            "Force & Motion",
            "Acids & Bases",
            "Light & Shadows",
            "Water Cycle"
        )
        subject.contains("Eng", ignoreCase = true) -> listOf(
            "Tenses & Verbs",
            "Active & Passive Voice",
            "Direct & Indirect Speech",
            "Parts of Speech",
            "Reading Comprehension"
        )
        subject.contains("Social", ignoreCase = true) -> listOf(
            "Indian Constitution",
            "Freedom Struggle",
            "Weather & Climate",
            "Resources & Agriculture",
            "Democracy & Rights"
        )
        subject.contains("Comp", ignoreCase = true) -> listOf(
            "Basics of Computers",
            "Internet & Cyber Safety",
            "HTML Basics",
            "Python Fundamentals",
            "Flowcharts & Logic"
        )
        else -> listOf(
            "Chapter 1 Revision",
            "Important Definitions",
            "Grammar & Basics",
            "Key Concepts Quiz"
        )
    }
}

private fun buildPracticeTestPrompt(
    studentClass: String,
    boardLabel: String,
    subject: String,
    chapterOrConcept: String,
    questionCount: Int,
    difficulty: DifficultyOption,
    questionType: QuestionTypeOption,
    formatMode: PracticeFormatMode,
    hasPhoto: Boolean
): String {
    val cleanClass = studentClass.trim().ifBlank { "Class 10" }
    val cleanBoard = boardLabel.trim().ifBlank { "CBSE" }
    val cleanSubject = subject.trim().ifBlank { "Mathematics" }
    val cleanTopic = chapterOrConcept.trim().ifBlank {
        if (hasPhoto) "the attached textbook page / question sheet"
        else "$cleanSubject key concepts"
    }

    val formatRuleBlock = when (formatMode) {
        PracticeFormatMode.QUESTIONS_ONLY -> """
            - Print ONLY the $questionCount numbered questions (Q1 to Q$questionCount).
            - STRICTLY DO NOT include answers, answer keys, solutions, hints, or explanations anywhere in your reply.
            - End with 1 short line only: "Reply with your answers (e.g., Q1: ..., Q2: ...) and I will check them!"
        """.trimIndent()

        PracticeFormatMode.QUESTIONS_WITH_ANSWERS -> """
            - First, list all $questionCount numbered questions cleanly (Q1 to Q$questionCount).
            - After a divider line (---), add a neat "✅ Answer Key" section with short, easy 1–2 line answers for every question.
        """.trimIndent()

        PracticeFormatMode.EXAMPLES_BEFORE_QUESTIONS -> """
            - Section 1 ("💡 Simple Concept & Examples"): Explain the concept in 2–3 very easy lines, then show 1–2 short, super-easy worked examples with simple steps.
            - Section 2 ("📝 Practice Questions"): List exactly $questionCount numbered practice questions (Q1 to Q$questionCount) matching the Question Type Rule.
            - Section 3 ("✅ Quick Answer Key"): After a divider line (---), provide a compact, short Answer Key at the bottom.
        """.trimIndent()
    }

    val photoLine = if (hasPhoto) "\n(Use the attached photo of the textbook page / questions as the reference.)" else ""

    return buildString {
        append("Act as a friendly $cleanBoard school teacher for $cleanClass ($cleanSubject).")
        append("\nCreate a practice test on: \"$cleanTopic\".$photoLine")
        append("\n\nTest Settings:")
        append("\n- Class: $cleanClass | Board: $cleanBoard | Subject: $cleanSubject")
        append("\n- Number of Questions: Exactly $questionCount")
        append("\n- Question Type: ${questionType.label}")
        append("\n- Difficulty: ${difficulty.label} (${difficulty.detail})")
        append("\n- Practice Format: ${formatMode.title} (${formatMode.badge})")
        append("\n\nQuestion Type Rule (FOLLOW STRICTLY):")
        append("\n- ${questionType.promptRule}")
        append("\n\nFormat Rule (FOLLOW STRICTLY):")
        append("\n$formatRuleBlock")
        append("\n\nStyle & Readability Rules:")
        append("\n- Use very simple, easy-to-understand English suited for a $cleanClass child.")
        append("\n- VISUAL FORMAT FIRST (NO LENGTHY PARAGRAPHS): Keep worked examples, hints, and answers concise and visual — use short arrow steps (`Step 1 → Step 2 → Answer`), formula boxes, Markdown tables, or simple text diagrams whenever helpful.")
        append("\n- Return ONLY what was requested — no long intro, no extra commentary, no unnecessary fluff.")
        append("\n- Format cleanly with bold question numbers (Q1., Q2.), neat spacing between questions, and clear headings so a child can read it easily on mobile.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeTestsScreen(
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

    // Board: CBSE or State Board (+ optional specific state selector)
    var selectedBoard by remember { mutableStateOf("CBSE") }
    var selectedStateName by remember { mutableStateOf("General State Board") }
    var stateDropdownExpanded by remember { mutableStateOf(false) }

    val effectiveBoardLabel = remember(selectedBoard, selectedStateName) {
        if (selectedBoard == "CBSE") {
            "CBSE"
        } else {
            if (selectedStateName == "General State Board") "State Board"
            else "$selectedStateName State Board"
        }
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
    var chapterInput by remember { mutableStateOf("") }

    // Practice Format: Questions Only | Questions + Answers | Examples First + Questions
    var selectedFormat by remember { mutableStateOf(PracticeFormatMode.QUESTIONS_WITH_ANSWERS) }

    // Number of questions input (blank -> default 5)
    var questionCountInput by remember { mutableStateOf("") }
    val effectiveQuestionCount = remember(questionCountInput) {
        val parsed = questionCountInput.trim().toIntOrNull()
        when {
            parsed == null || parsed <= 0 -> 5
            parsed > 30 -> 30
            else -> parsed
        }
    }

    // Difficulty Dropdown
    var selectedDifficulty by remember { mutableStateOf(PracticeDifficultyOptions[1]) } // Medium default
    var difficultyExpanded by remember { mutableStateOf(false) }

    // Question Type Dropdown
    var selectedQuestionType by remember { mutableStateOf(PracticeQuestionTypeOptions[0]) } // MCQs default
    var questionTypeExpanded by remember { mutableStateOf(false) }

    // Optional Multiple Photo Attachments (Zero persistent storage)
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var capturedBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    // Prompt preview toggle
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
            val msg = if (uris.size == 1) "1 textbook/question photo added" else "${uris.size} textbook/question photos added"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            // Keep only in memory until ChatGPT redirect — never persist to disk
            capturedBitmaps = capturedBitmaps + bitmap
            Toast.makeText(context, "Photo added (${selectedImageUris.size + capturedBitmaps.size} total)", Toast.LENGTH_SHORT).show()
        }
    }

    val hasPhoto = selectedImageUris.isNotEmpty() || capturedBitmaps.isNotEmpty()

    val currentPrompt = remember(
        targetClassName,
        effectiveBoardLabel,
        selectedSubject,
        chapterInput,
        effectiveQuestionCount,
        selectedDifficulty,
        selectedQuestionType,
        selectedFormat,
        hasPhoto
    ) {
        buildPracticeTestPrompt(
            studentClass = targetClassName,
            boardLabel = effectiveBoardLabel,
            subject = selectedSubject,
            chapterOrConcept = chapterInput,
            questionCount = effectiveQuestionCount,
            difficulty = selectedDifficulty,
            questionType = selectedQuestionType,
            formatMode = selectedFormat,
            hasPhoto = hasPhoto
        )
    }

    fun launchPracticeOnChatGPT(
        overrideSubject: String? = null,
        overrideTopic: String? = null
    ) {
        val finalSubject = overrideSubject ?: selectedSubject
        val finalTopic = (overrideTopic ?: chapterInput).trim()
        val allShareUris = selectedImageUris + createTransientShareUris(context, capturedBitmaps)

        if (finalTopic.isBlank() && allShareUris.isEmpty()) {
            Toast.makeText(
                context,
                "Please enter a chapter/concept, pick a quick topic, or attach photo(s)",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val prompt = buildPracticeTestPrompt(
            studentClass = targetClassName,
            boardLabel = effectiveBoardLabel,
            subject = finalSubject,
            chapterOrConcept = finalTopic,
            questionCount = effectiveQuestionCount,
            difficulty = selectedDifficulty,
            questionType = selectedQuestionType,
            formatMode = selectedFormat,
            hasPhoto = allShareUris.isNotEmpty()
        )

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ChatGPT Practice Test Prompt", prompt))

        val toastMsg = when {
            allShareUris.size > 1 -> "Opening ChatGPT with ${allShareUris.size} photos (prompt copied — paste if needed)"
            allShareUris.size == 1 -> "Opening ChatGPT with photo (prompt copied — paste if needed)"
            else -> "Opening ChatGPT ($effectiveQuestionCount Qs • ${selectedFormat.shortLabel})..."
        }
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        openChatGptWithImages(context, prompt, allShareUris)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Practice Tests & Quizzes", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. MODERN PASTEL INDIGO/SKY AI HERO CARD (Live Test Summary)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = listOf(Color(0xFFEFF6FF), Color(0xFFE0E7FF), Color(0xFFEDE9FE))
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
                                // Fixed Student Class Badge (no class switching dropdown)
                                Surface(
                                    color = Color(0xFF1E3A8A),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.School,
                                            contentDescription = null,
                                            tint = Color(0xFF93C5FD),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = targetClassName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "Build Your Practice Test",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF0F172A)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Snap a textbook page or pick a topic to practice with AI",
                                    fontSize = 12.sp,
                                    color = Color(0xFF334155),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            ScientistDiscoveryIllustration(modifier = Modifier.size(86.dp, 72.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Live Configuration Pills Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HeroSummaryChip(text = "🏛️ $effectiveBoardLabel", borderColor = Color(0xFFBFDBFE))
                            HeroSummaryChip(text = "${subjectEmoji(selectedSubject)} $selectedSubject", borderColor = Color(0xFFBFDBFE))
                            HeroSummaryChip(text = "🔢 $effectiveQuestionCount Qs", borderColor = Color(0xFFBFDBFE))
                            HeroSummaryChip(text = "⚡ ${selectedDifficulty.label}", borderColor = Color(0xFFBFDBFE))
                            HeroSummaryChip(text = "📋 ${selectedFormat.shortLabel}", borderColor = Color(0xFFBFDBFE))
                        }
                    }
                }
            }

            // 2. BOARD (CBSE / STATE) & SUBJECT SELECTOR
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
                        // Step 1A: Board Selection (CBSE vs State)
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

                            // Optional State selector when State Board is chosen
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

                        // Step 1B: Subject Colourful Pill Strip (Sunny Yellow active pill)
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

                        // Step 1C: Snap Photo or Enter Topic (Modern Photo-First + Voice Input Card)
                        AiSnapPhotoAndInputCard(
                            sectionTitle = "3. Snap Photo or Enter Topic",
                            textValue = chapterInput,
                            onTextValueChange = { chapterInput = it },
                            placeholderText = "Type chapter or tap mic to speak...",
                            voicePromptHint = "Speak chapter or concept name...",
                            onCameraClick = { cameraLauncher.launch() },
                            onGalleryClick = { galleryLauncher.launch("image/*") },
                            imageUris = selectedImageUris,
                            capturedBitmaps = capturedBitmaps,
                            photoPreviewSubtitle = "Questions will be created using all attached pages • Tap ↻ to rotate",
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
                            quickChipsLabel = "Quick pick for $selectedSubject:",
                            quickChips = quickChaptersForSubject(selectedSubject),
                            onQuickChipClick = { chap -> chapterInput = chap }
                        )
                    }
                }
            }

            // 3. COLOURFUL PRACTICE FORMAT SELECTOR (Questions Only / With Answers / Examples First)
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
                            text = "4. Choose Practice Format",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )
                        Text(
                            text = "ChatGPT will strictly follow the exact format you choose below:",
                            fontSize = 12.sp,
                            color = GenesisColors.TextSecondary
                        )

                        PracticeFormatMode.entries.forEach { mode ->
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

            // 4. QUESTIONS COUNT + DIFFICULTY DROPDOWN + QUESTION TYPE DROPDOWN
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
                            text = "5. Questions, Difficulty & Type",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = GenesisColors.TextPrimary
                        )

                        // Number of Questions Input (Default = 5 if blank)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Number of Questions",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GenesisColors.TextPrimary
                                )
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (questionCountInput.isBlank()) "Default: 5 Qs" else "$effectiveQuestionCount Questions",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = questionCountInput,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(2)
                                        questionCountInput = digits
                                    },
                                    placeholder = {
                                        Text(
                                            text = "5 (default)",
                                            fontSize = 13.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = brand.primary,
                                        unfocusedBorderColor = GenesisColors.Border
                                    ),
                                    modifier = Modifier.width(124.dp)
                                )

                                // Quick 1-tap question count pills
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(5, 10, 15, 20).forEach { preset ->
                                        val isPicked = effectiveQuestionCount == preset &&
                                            (questionCountInput.isNotBlank() || preset == 5)
                                        Surface(
                                            color = if (isPicked) Color(0xFFFACC15) else Color(0xFFF1F5F9),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isPicked) Color(0xFFEAB308) else Color(0xFFE2E8F0)
                                            ),
                                            modifier = Modifier.clickable {
                                                questionCountInput = preset.toString()
                                            }
                                        ) {
                                            Text(
                                                text = "$preset",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF0F172A),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Difficulty Level Dropdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Difficulty Level",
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
                                        .clickable { difficultyExpanded = true }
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
                                                    .background(selectedDifficulty.dotColor, CircleShape)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedDifficulty.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedDifficulty.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose difficulty",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = difficultyExpanded,
                                    onDismissRequest = { difficultyExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    PracticeDifficultyOptions.forEach { diff ->
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .background(diff.dotColor, CircleShape)
                                                )
                                            },
                                            text = {
                                                Column {
                                                    Text(
                                                        text = diff.label,
                                                        fontWeight = if (diff == selectedDifficulty) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (diff == selectedDifficulty) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = diff.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedDifficulty = diff
                                                difficultyExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Question Type Dropdown (MCQs, Non-MCQs, Fill-ups, True/False, Match, Word Problems, etc.)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Type of Questions",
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
                                        .clickable { questionTypeExpanded = true }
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
                                                    .background(Color(0xFFEDE9FE), RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Quiz,
                                                    contentDescription = null,
                                                    tint = Color(0xFF7C3AED),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = selectedQuestionType.label,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GenesisColors.TextPrimary
                                                )
                                                Text(
                                                    text = selectedQuestionType.detail,
                                                    fontSize = 11.sp,
                                                    color = GenesisColors.TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Choose question type",
                                            tint = GenesisColors.TextSecondary
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = questionTypeExpanded,
                                    onDismissRequest = { questionTypeExpanded = false },
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                ) {
                                    PracticeQuestionTypeOptions.forEach { qType ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = qType.label,
                                                        fontWeight = if (qType == selectedQuestionType) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (qType == selectedQuestionType) brand.primary else GenesisColors.TextPrimary
                                                    )
                                                    Text(
                                                        text = qType.detail,
                                                        fontSize = 11.sp,
                                                        color = GenesisColors.TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedQuestionType = qType
                                                questionTypeExpanded = false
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
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Practice Test Prompt", currentPrompt))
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

            // 6. COLOURFUL PASTEL QUICK-START PACKS (Uses student's selected Board, Count, Format, Difficulty & Type!)
            item {
                Column {
                    Text(
                        text = "Quick-Start Practice Packs",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap any colourful pack to launch with your chosen settings ($effectiveBoardLabel • $effectiveQuestionCount Qs • ${selectedFormat.shortLabel})",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Row 1: Warm Peach & Mint Green Pastel Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PastelPracticePackCard(
                            badge = "Maths Pack",
                            title = "Everyday Algebra",
                            bgColor = Color(0xFFFEF3C7),
                            borderColor = Color(0xFFFDE68A),
                            badgeBg = Color(0xFFFDE68A),
                            badgeTextColor = Color(0xFF92400E),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Mathematics"
                                chapterInput = "Algebra, Equations & Word Problems"
                                launchPracticeOnChatGPT(
                                    overrideSubject = "Mathematics",
                                    overrideTopic = "Algebra, Equations & Word Problems"
                                )
                            },
                            illustration = {
                                StudentDiscussionIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )

                        PastelPracticePackCard(
                            badge = "Science Pack",
                            title = "Lab & Reactions",
                            bgColor = Color(0xFFD1FAE5),
                            borderColor = Color(0xFFA7F3D0),
                            badgeBg = Color(0xFFA7F3D0),
                            badgeTextColor = Color(0xFF065F46),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Science"
                                chapterInput = "Chemical Reactions, Acids & Bases"
                                launchPracticeOnChatGPT(
                                    overrideSubject = "Science",
                                    overrideTopic = "Chemical Reactions, Acids & Bases"
                                )
                            },
                            illustration = {
                                StudentWhiteboardIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Row 2: Periwinkle Blue & Pastel Pink Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PastelPracticePackCard(
                            badge = "Physics Pack",
                            title = "Light & Motion",
                            bgColor = Color(0xFFDBEAFE),
                            borderColor = Color(0xFFBFDBFE),
                            badgeBg = Color(0xFFBFDBFE),
                            badgeTextColor = Color(0xFF1E40AF),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "Physics"
                                chapterInput = "Light, Reflection & Laws of Motion"
                                launchPracticeOnChatGPT(
                                    overrideSubject = "Physics",
                                    overrideTopic = "Light, Reflection & Laws of Motion"
                                )
                            },
                            illustration = {
                                StudentCelebrationIllustration(modifier = Modifier.size(80.dp, 58.dp))
                            }
                        )

                        PastelPracticePackCard(
                            badge = "English Pack",
                            title = "Smart Grammar",
                            bgColor = Color(0xFFFCE7F3),
                            borderColor = Color(0xFFFBCFE8),
                            badgeBg = Color(0xFFFBCFE8),
                            badgeTextColor = Color(0xFF9D174D),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                selectedSubject = "English"
                                chapterInput = "Tenses, Active-Passive Voice & Grammar"
                                launchPracticeOnChatGPT(
                                    overrideSubject = "English",
                                    overrideTopic = "Tenses, Active-Passive Voice & Grammar"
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
                val activeAi by selectedAiProviderState
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AiGradientPrimaryButton(
                        text = "Start $effectiveQuestionCount-Q Practice",
                        onClick = { launchPracticeOnChatGPT() },
                        modifier = Modifier.weight(1f)
                    )
                    AiProviderDropdownButton()
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "$targetClassName • $effectiveBoardLabel • $selectedSubject • ${selectedQuestionType.label.substringBefore("(").trim()}",
                    fontSize = 11.sp,
                    color = GenesisColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun HeroSummaryChip(
    text: String,
    borderColor: Color = Color(0xFFEAB308).copy(alpha = 0.45f)
) {
    Surface(
        color = Color.White.copy(alpha = 0.9f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF0F172A),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun PastelPracticePackCard(
    badge: String,
    title: String,
    bgColor: Color,
    borderColor: Color,
    badgeBg: Color,
    badgeTextColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    illustration: @Composable () -> Unit
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 2.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeTextColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF1E293B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                illustration()
            }
        }
    }
}

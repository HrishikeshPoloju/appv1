package com.schoolapp.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.schoolapp.android.R
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.data.ProgramEnrollmentRecord
import com.schoolapp.android.data.SchoolProgramBanner
import com.schoolapp.android.ui.theme.GenesisColors
import com.schoolapp.android.ui.theme.LocalSchoolBrand

internal fun programCategoryFallbackRes(category: String): Int {
    return when (category.uppercase()) {
        "SPORTS", "MARTIAL_ARTS" -> R.drawable.asset_myclass
        "COURSE" -> R.drawable.asset_results
        else -> R.drawable.asset_reading_student
    }
}

private fun programCategoryLabel(category: String): String {
    return when (category.uppercase()) {
        "ADMISSIONS" -> "Admissions Open"
        "COURSE" -> "Course / IIT"
        "SPORTS" -> "Sports"
        "MARTIAL_ARTS" -> "Kung Fu / Martial Arts"
        "ARTS" -> "Arts & Music"
        "EVENT" -> "Campus Event"
        else -> category
    }
}

// ============================================================================
// STUDENT / PARENT PROGRAM DETAIL & 1-TAP JOIN DIALOG (Triggered from Home Banner)
// ============================================================================

@Composable
fun ProgramBannerDetailDialog(
    banner: SchoolProgramBanner,
    currentRole: AppRole,
    onDismiss: () -> Unit,
    onOpenAdminManager: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val brand = LocalSchoolBrand.current
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val isAdmissionsBanner = banner.category.equals("ADMISSIONS", ignoreCase = true) ||
        banner.title.contains("admission", ignoreCase = true)

    // Dedicated Full-Screen Admissions Open & Referral Page for Students / Parents
    if (isAdmissionsBanner && (currentRole == AppRole.STUDENT || currentRole == AppRole.PARENT)) {
        var showLeadForm by remember { mutableStateOf(false) }
        var leadName by remember { mutableStateOf("") }
        var leadPhone by remember { mutableStateOf("") }
        var isSendingLead by remember { mutableStateOf(false) }
        var showSuccessScreen by remember { mutableStateOf(false) }
        val schoolName = activeSchool.name.ifBlank { "Our School" }

        if (showSuccessScreen) {
            FullScreenSubmissionSuccessDialog(
                topBarTitle = "Admissions Open",
                title = "Student Details Shared!",
                subtitle = "Thank you for referring a family to $schoolName. Our Admissions Office will contact them shortly.",
                buttonText = "Back to Home",
                onAction = {
                    showSuccessScreen = false
                    onDismiss()
                }
            )
            return
        }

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
                    SubScreenTopBar(title = "Admissions Open", onBack = onDismiss)
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Top Hero Card with School's Uploaded Brochure / Banner Image
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(185.dp)
                            ) {
                                if (banner.imageUrl.isNotBlank() && !banner.imageUrl.endsWith(".pdf", ignoreCase = true)) {
                                    AsyncImage(
                                        model = DiscussionRepository.resolveRenderableMediaUrl(banner.imageUrl),
                                        contentDescription = banner.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(programCategoryFallbackRes(banner.category)),
                                        contentDescription = banner.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, Color(0xCC0F172A))
                                            )
                                        )
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(16.dp)
                                ) {
                                    Surface(
                                        color = Color(0xFFF59E0B),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "ADMISSIONS OPEN",
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = banner.title.ifBlank { "$schoolName Admissions Open" },
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (banner.subtitle.isNotBlank()) {
                                        Text(
                                            text = banner.subtitle,
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.5.sp
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = banner.description.ifBlank {
                                        "Admissions are open at $schoolName! Refer your friends, neighbours, or colleagues by sharing our school brochure on WhatsApp or submitting their contact details below."
                                    },
                                    fontSize = 13.5.sp,
                                    color = GenesisColors.TextSecondary,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }

                    // 2 Primary Action Buttons: Share on WhatsApp | Share Student Details
                    Button(
                        onClick = {
                            val shareText = buildString {
                                append("🎓 *Admissions Open at $schoolName!*\n\n")
                                append("${banner.title}\n")
                                if (banner.subtitle.isNotBlank()) append("${banner.subtitle}\n")
                                if (banner.imageUrl.isNotBlank()) {
                                    append("\n📄 Brochure: ${DiscussionRepository.resolveRenderableMediaUrl(banner.imageUrl)}\n")
                                }
                                append("\nSharing from Campusly Parent Portal.")
                            }
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                setPackage("com.whatsapp")
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                val chooser = android.content.Intent.createChooser(
                                    android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                                    },
                                    "Share Admissions Brochure"
                                )
                                context.startActivity(chooser)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    Button(
                        onClick = { showLeadForm = !showLeadForm },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share Student Details", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }

                    if (showLeadForm) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GenesisColors.Primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Refer a Friend or Neighbour",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                OutlinedTextField(
                                    value = leadName,
                                    onValueChange = { leadName = it },
                                    label = { Text("Student / Parent Name *") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = leadPhone,
                                    onValueChange = { leadPhone = it.filter { ch -> ch.isDigit() }.take(10) },
                                    label = { Text("10-Digit Contact Number *") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (leadName.trim().isBlank() || leadPhone.length != 10) {
                                            Toast.makeText(context, "Enter name and 10-digit mobile number", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        DiscussionRepository.submitAdmissionReferral(
                                            context = context,
                                            friendParentName = leadName.trim(),
                                            childName = leadName.trim(),
                                            targetClass = "Admission Inquiry",
                                            phone = "+91 $leadPhone",
                                            notes = "Referred via Admissions Open Home Banner"
                                        )
                                        showSuccessScreen = true
                                    },
                                    enabled = !isSendingLead && leadName.trim().isNotBlank() && leadPhone.length == 10,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                                ) {
                                    Text(
                                        text = if (isSendingLead) "Submitting..." else "Submit Student Details",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
        return
    }
    var note by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var hasJoined by remember(banner.id, banner.hasEnrolled) { mutableStateOf(banner.hasEnrolled) }
    var joinedStatus by remember(banner.id, banner.myEnrollmentStatus) {
        mutableStateOf(banner.myEnrollmentStatus.ifBlank { "INTERESTED" })
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header visual
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                ) {
                    if (banner.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = banner.imageUrl,
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(programCategoryFallbackRes(banner.category)),
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.2f),
                                        brand.headerStart.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(32.dp)
                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        Surface(
                            color = GenesisColors.SkyAccent.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = banner.badgeText.ifBlank { programCategoryLabel(banner.category).uppercase() },
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = banner.title,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 23.sp
                        )
                    }
                }

                Column(modifier = Modifier.padding(18.dp)) {
                    if (banner.subtitle.isNotBlank()) {
                        Text(
                            text = banner.subtitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GenesisColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    // Key highlights pills (Fee, Schedule, Classes, Days Left)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (banner.feeText.isNotBlank()) {
                            ProgramInfoChip(icon = Icons.Rounded.CurrencyRupee, text = banner.feeText, tint = GenesisColors.Primary)
                        }
                        if (banner.scheduleText.isNotBlank()) {
                            ProgramInfoChip(icon = Icons.Rounded.Schedule, text = banner.scheduleText, tint = GenesisColors.Teal)
                        }
                        if (banner.targetClasses.isNotBlank()) {
                            ProgramInfoChip(icon = Icons.Rounded.Groups, text = banner.targetClasses, tint = GenesisColors.Primary)
                        }
                        if (banner.daysRemaining > 0 && !banner.isExpired) {
                            ProgramInfoChip(
                                icon = Icons.Rounded.Timer,
                                text = "${banner.daysRemaining}d left",
                                tint = GenesisColors.Warning
                            )
                        }
                    }

                    if (banner.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Program Details",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = banner.description,
                            fontSize = 13.5.sp,
                            color = GenesisColors.TextPrimary,
                            lineHeight = 20.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    when (currentRole) {
                        AppRole.ADMIN -> {
                            Surface(
                                color = GenesisColors.LightBlue,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val studentWord = if (banner.enrollmentCount == 1) "Student" else "Students"
                                        Text(
                                            text = "${banner.enrollmentCount} $studentWord Interested",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = GenesisColors.Primary
                                        )
                                        Text(
                                            text = "${banner.enrolledCount} Enrolled • ${banner.daysRemaining}d left",
                                            fontSize = 11.5.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    }
                                    if (onOpenAdminManager != null) {
                                        Button(
                                            onClick = {
                                                onDismiss()
                                                onOpenAdminManager()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                                        ) {
                                            Text(
                                                text = "Manage",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = Color.White,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        AppRole.STUDENT, AppRole.PARENT -> {
                            if (hasJoined) {
                                Surface(
                                    color = Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GenesisColors.Success, modifier = Modifier.size(22.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = if (joinedStatus == "ENROLLED") "Confirmed Enrolled!" else "Interest Registered!",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = GenesisColors.Success
                                            )
                                            Text(
                                                text = "Your school office has received your request and will contact you shortly.",
                                                fontSize = 12.sp,
                                                color = GenesisColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it },
                                    label = { Text("Optional note (preferred batch / question)", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        isSubmitting = true
                                        DiscussionRepository.enrollInSchoolProgram(
                                            programId = banner.id,
                                            note = note,
                                            scope = scope
                                        ) { ok, msg ->
                                            isSubmitting = false
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            if (ok) {
                                                hasJoined = true
                                                joinedStatus = "INTERESTED"
                                            }
                                        }
                                    },
                                    enabled = !isSubmitting,
                                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    if (isSubmitting) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                    } else {
                                        Icon(Icons.Rounded.HowToReg, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = banner.ctaLabel.ifBlank { "Join Now" },
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        else -> {
                            // Teacher view-only info
                            Text(
                                text = "Students & Parents can register interest directly from their Home banner.",
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramInfoChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color
) {
    Surface(
        color = tint.copy(alpha = 0.1f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = text, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ============================================================================
// ADMIN PROGRAMS & HOME BANNERS MANAGER SCREEN (Admin Only)
// ============================================================================

@Composable
fun AdminProgramBannersScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val banners by DiscussionRepository.programBanners.collectAsState()
    val enrollments by DiscussionRepository.programEnrollments.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Banners, 1: Student Sign-Ups
    var isLoading by remember { mutableStateOf(true) }
    var showPublishDialog by remember { mutableStateOf(false) }
    var bannerToDelete by remember { mutableStateOf<SchoolProgramBanner?>(null) }
    var bannerToExtend by remember { mutableStateOf<SchoolProgramBanner?>(null) }
    var selectedProgramFilter by remember { mutableStateOf<String?>(null) }
    var selectedStatusFilter by remember { mutableStateOf("ALL") }

    LaunchedEffect(Unit) {
        isLoading = true
        DiscussionRepository.fetchSchoolProgramsFromBackend(includeAll = true, scope = scope) {
            isLoading = false
        }
        DiscussionRepository.fetchProgramEnrollmentsFromBackend(scope = scope)
    }

    // Delete Confirmation Popup (Exact Yes / No requirement)
    bannerToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { bannerToDelete = null },
            icon = {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = GenesisColors.Emergency, modifier = Modifier.size(28.dp))
            },
            title = {
                Text("Delete the banner?", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
            },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${target.title}\"?\n\nIf no active custom banners remain, the 3 default school slides will be shown on the Home page.",
                    fontSize = 13.5.sp,
                    color = GenesisColors.TextSecondary,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = target.id
                        bannerToDelete = null
                        DiscussionRepository.deleteProgramBanner(id, scope) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Emergency),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Yes", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { bannerToDelete = null },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("No", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Quick Extend Promotion Days Dialog
    bannerToExtend?.let { target ->
        var customDaysText by remember(target.id) { mutableStateOf(target.durationDays.coerceAtLeast(7).toString()) }
        AlertDialog(
            onDismissRequest = { bannerToExtend = null },
            title = { Text("Set Promotion Days", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary) },
            text = {
                Column {
                    Text(
                        text = "Choose how many days \"${target.title}\" should stay live on Student & Parent Home starting today:",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 14, 30, 60).forEach { preset ->
                            FilterChip(
                                selected = customDaysText == preset.toString(),
                                onClick = { customDaysText = preset.toString() },
                                label = { Text("${preset}d", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customDaysText,
                        onValueChange = { v -> customDaysText = v.filter { it.isDigit() }.take(3) },
                        label = { Text("Custom days (1–365)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val days = customDaysText.toIntOrNull()?.coerceIn(1, 365) ?: 14
                        bannerToExtend = null
                        DiscussionRepository.updateProgramBanner(
                            programId = target.id,
                            isActive = true,
                            durationDays = days,
                            resetExpiry = true,
                            scope = scope
                        ) { ok, msg ->
                            Toast.makeText(context, if (ok) "Banner active for $days days" else msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Save Days", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { bannerToExtend = null }) {
                    Text("Cancel", color = GenesisColors.TextSecondary)
                }
            }
        )
    }

    if (showPublishDialog) {
        PublishProgramBannerDialog(
            onDismiss = { showPublishDialog = false },
            onPublished = {
                showPublishDialog = false
                DiscussionRepository.fetchSchoolProgramsFromBackend(includeAll = true, scope = scope)
            }
        )
    }

    val activeLiveCount = banners.count { it.isActive && !it.isExpired }
    val totalSignUps = enrollments.size
    val totalConfirmed = enrollments.count { it.status.equals("ENROLLED", ignoreCase = true) }

    Scaffold(
        containerColor = GenesisColors.Background,
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { showPublishDialog = true },
                    containerColor = GenesisColors.Primary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Rounded.Campaign, contentDescription = null) },
                    text = { Text("Publish Banner", fontWeight = FontWeight.Bold) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(GenesisColors.Background)
        ) {
            SubScreenTopBar(
                title = "Programs & Home Banners",
                onBack = onBack
            )

            // Summary KPI Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProgramKpiPill(label = "Live Banners", value = "$activeLiveCount", color = GenesisColors.Primary, modifier = Modifier.weight(1f))
                ProgramKpiPill(label = "Interested", value = "$totalSignUps", color = GenesisColors.Teal, modifier = Modifier.weight(1f))
                ProgramKpiPill(label = "Enrolled", value = "$totalConfirmed", color = GenesisColors.Success, modifier = Modifier.weight(1f))
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = GenesisColors.Primary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "Home Banners (${banners.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.5.sp
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        DiscussionRepository.fetchProgramEnrollmentsFromBackend(scope = scope)
                    },
                    text = {
                        Text(
                            "Student Sign-Ups (${enrollments.size})",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.5.sp
                        )
                    }
                )
            }

            if (isLoading && banners.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = GenesisColors.Primary)
                }
            } else if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (banners.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, GenesisColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(44.dp))
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No Custom Banners Published",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = GenesisColors.TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Students & Parents currently see the 3 default school slides. Publish a new IIT course, Kung Fu, Sports, or Club banner to showcase it on their Home page and collect 1-tap enrollments!",
                                        fontSize = 13.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        items(banners, key = { it.id }) { banner ->
                            AdminBannerManagementCard(
                                banner = banner,
                                onToggleActive = { active ->
                                    DiscussionRepository.updateProgramBanner(
                                        programId = banner.id,
                                        isActive = active,
                                        scope = scope
                                    ) { ok, msg ->
                                        Toast.makeText(context, if (ok) (if (active) "Banner activated" else "Banner paused") else msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onExtendDays = { bannerToExtend = banner },
                                onViewSignUps = {
                                    selectedProgramFilter = banner.id
                                    selectedTab = 1
                                },
                                onDeleteClick = { bannerToDelete = banner }
                            )
                        }
                    }
                }
            } else {
                // Tab 2: Student Sign-Ups (Revenue Pipeline)
                val filteredEnrollments = remember(enrollments, selectedProgramFilter, selectedStatusFilter) {
                    enrollments.filter { rec ->
                        val matchesProgram = selectedProgramFilter == null || rec.programId == selectedProgramFilter
                        val matchesStatus = selectedStatusFilter == "ALL" || rec.status.equals(selectedStatusFilter, ignoreCase = true)
                        matchesProgram && matchesStatus
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    // Program filter row
                    if (banners.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedProgramFilter == null,
                                onClick = { selectedProgramFilter = null },
                                label = { Text("All Programs", fontSize = 12.sp) }
                            )
                            banners.forEach { b ->
                                FilterChip(
                                    selected = selectedProgramFilter == b.id,
                                    onClick = { selectedProgramFilter = b.id },
                                    label = { Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    // Status filter row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("ALL", "INTERESTED", "CONTACTED", "ENROLLED", "DECLINED").forEach { st ->
                            FilterChip(
                                selected = selectedStatusFilter == st,
                                onClick = { selectedStatusFilter = st },
                                label = {
                                    Text(
                                        st.lowercase().replaceFirstChar { it.uppercase() },
                                        fontSize = 11.5.sp
                                    )
                                }
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (filteredEnrollments.isEmpty()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, GenesisColors.Border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Rounded.PeopleOutline, contentDescription = null, tint = GenesisColors.TextSecondary, modifier = Modifier.size(38.dp))
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text("No student sign-ups yet", fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                                        Text(
                                            "When parents or students tap Join on any Home banner, they will appear here with 1-tap Call & Enroll controls.",
                                            fontSize = 12.5.sp,
                                            color = GenesisColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredEnrollments, key = { it.id }) { rec ->
                                AdminEnrollmentCard(
                                    record = rec,
                                    onCallParent = {
                                        if (rec.parentPhone.isNotBlank()) {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${rec.parentPhone}")))
                                        } else {
                                            Toast.makeText(context, "Parent phone not available", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onStatusChange = { newStatus ->
                                        DiscussionRepository.updateProgramEnrollmentStatus(
                                            enrollmentId = rec.id,
                                            status = newStatus,
                                            scope = scope
                                        ) { _, msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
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
private fun ProgramKpiPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = color)
            Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
        }
    }
}

@Composable
private fun AdminBannerManagementCard(
    banner: SchoolProgramBanner,
    onToggleActive: (Boolean) -> Unit,
    onExtendDays: () -> Unit,
    onViewSignUps: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val statusText = when {
        banner.isExpired -> "Expired"
        !banner.isActive -> "Paused"
        else -> "Live • ${banner.daysRemaining}d left"
    }
    val statusBg = when {
        banner.isExpired -> Color(0xFFFEE2E2)
        !banner.isActive -> Color(0xFFFEF3C7)
        else -> Color(0xFFDCFCE7)
    }
    val statusColor = when {
        banner.isExpired -> GenesisColors.Emergency
        !banner.isActive -> GenesisColors.Warning
        else -> GenesisColors.Success
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    if (banner.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = banner.imageUrl,
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(programCategoryFallbackRes(banner.category)),
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = GenesisColors.LightBlue, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = programCategoryLabel(banner.category),
                                color = GenesisColors.Primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Surface(color = statusBg, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = banner.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = GenesisColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (banner.subtitle.isNotBlank()) {
                        Text(
                            text = banner.subtitle,
                            fontSize = 12.sp,
                            color = GenesisColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (banner.feeText.isNotBlank() || banner.scheduleText.isNotBlank()) {
                        Text(
                            text = listOf(banner.feeText, banner.scheduleText).filter { it.isNotBlank() }.joinToString(" • "),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = GenesisColors.Teal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete banner", tint = GenesisColors.Emergency)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = GenesisColors.Border)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onViewSignUps,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.People, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${banner.enrollmentCount} Sign-Ups", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExtendDays,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${banner.durationDays}d", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (banner.isActive) "Active" else "Paused",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GenesisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = banner.isActive,
                        onCheckedChange = onToggleActive
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminEnrollmentCard(
    record: ProgramEnrollmentRecord,
    onCallParent: () -> Unit,
    onStatusChange: (String) -> Unit
) {
    val (badgeBg, badgeFg) = when (record.status.uppercase()) {
        "ENROLLED" -> Color(0xFFDCFCE7) to GenesisColors.Success
        "CONTACTED" -> GenesisColors.LightBlue to GenesisColors.Primary
        "DECLINED" -> Color(0xFFFEE2E2) to GenesisColors.Emergency
        else -> Color(0xFFFEF3C7) to GenesisColors.Warning
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GenesisColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.studentName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                    Text(
                        text = "${record.className.ifBlank { "Student" }} • ${record.programTitle}",
                        fontSize = 12.sp,
                        color = GenesisColors.Primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (record.parentName.isNotBlank() || record.parentPhone.isNotBlank()) {
                        Text(
                            text = "Parent: ${record.parentName.ifBlank { "—" }} (${record.parentPhone.ifBlank { "No phone" }})",
                            fontSize = 12.sp,
                            color = GenesisColors.TextSecondary
                        )
                    }
                    if (record.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text("Note: ${record.note}", fontSize = 12.sp, color = GenesisColors.TextPrimary)
                    }
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = record.status,
                        color = badgeFg,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCallParent,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Call", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (!record.status.equals("CONTACTED", ignoreCase = true) && !record.status.equals("ENROLLED", ignoreCase = true)) {
                    OutlinedButton(
                        onClick = { onStatusChange("CONTACTED") },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Contacted", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (!record.status.equals("ENROLLED", ignoreCase = true)) {
                    Button(
                        onClick = { onStatusChange("ENROLLED") },
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Success),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Mark Enrolled", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// ADMIN PUBLISH NEW PROGRAM BANNER DIALOG (With Promotion Days & Photo Picker)
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublishProgramBannerDialog(
    onDismiss: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()

    var category by remember { mutableStateOf("COURSE") }
    var customCategoryName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var feeText by remember { mutableStateOf("") }
    var scheduleText by remember { mutableStateOf("") }

    // Eligible Classes selector: All School / Specific Class / Specific Section (with dropdown)
    var eligibilityMode by remember { mutableStateOf("ALL_SCHOOL") } // ALL_SCHOOL, CLASS, SECTION
    val distinctClassNames = remember(availableClasses) {
        availableClasses.map { it.name.substringBefore("–").substringBefore("-").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("Class 1", "Class 2", "Class 3", "Class 4", "Class 5", "Class 6", "Class 7", "Class 8", "Class 9", "Class 10") }
    }
    val sectionOptions = remember(availableClasses) {
        availableClasses.map { it.name }.filter { it.isNotBlank() }.distinct()
            .ifEmpty { listOf("Class 1 – Section A", "Class 5 – Section A", "Class 10 – Section A") }
    }
    var selectedClassName by remember(distinctClassNames) { mutableStateOf(distinctClassNames.first()) }
    var selectedSectionName by remember(sectionOptions) { mutableStateOf(sectionOptions.first()) }
    var classDropdownExpanded by remember { mutableStateOf(false) }
    var sectionDropdownExpanded by remember { mutableStateOf(false) }

    val resolvedTargetClasses = when (eligibilityMode) {
        "CLASS" -> selectedClassName
        "SECTION" -> selectedSectionName
        else -> "All School"
    }

    var durationDaysText by remember { mutableStateOf("14") }
    var notifyParents by remember { mutableStateOf(true) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var isPublishing by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        pickedImageUri = uri
    }

    val categories = listOf(
        "ADMISSIONS" to "Admissions Open",
        "COURSE" to "Course / IIT",
        "SPORTS" to "Sports",
        "MARTIAL_ARTS" to "Kung Fu / Martial Arts",
        "ARTS" to "Arts & Music",
        "EVENT" to "Event",
        "CUSTOM" to "+ New Category"
    )

    Dialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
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
                    title = "Publish Home Banner",
                    onBack = { if (!isPublishing) onDismiss() }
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
                            onClick = { if (!isPublishing) onDismiss() },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GenesisColors.Border),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(50.dp)
                        ) {
                            Text("Cancel", color = GenesisColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Button(
                            onClick = {
                                if (title.isBlank()) {
                                    Toast.makeText(context, "Please enter a program title", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                if (category == "CUSTOM" && customCategoryName.isBlank()) {
                                    Toast.makeText(context, "Please enter your new category name", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val days = durationDaysText.toIntOrNull()?.coerceIn(1, 365) ?: 14
                                val finalCategory = if (category == "CUSTOM") {
                                    customCategoryName.trim().uppercase()
                                } else category
                                val badge = when (category) {
                                    "SPORTS" -> "NEW SPORTS"
                                    "MARTIAL_ARTS" -> "MARTIAL ARTS"
                                    "ARTS" -> "ARTS & MUSIC"
                                    "EVENT" -> "CAMPUS EVENT"
                                    "CUSTOM" -> customCategoryName.trim().uppercase()
                                    else -> "NEW COURSE"
                                }
                                isPublishing = true
                                DiscussionRepository.publishProgramBanner(
                                    category = finalCategory,
                                    badgeText = badge,
                                    title = title.trim(),
                                    subtitle = subtitle.trim(),
                                    description = description.trim(),
                                    feeText = feeText.trim(),
                                    scheduleText = scheduleText.trim(),
                                    targetClasses = resolvedTargetClasses,
                                    durationDays = days,
                                    imageUri = pickedImageUri?.toString(),
                                    ctaLabel = "Join Now",
                                    notifyParents = notifyParents,
                                    scope = scope
                                ) { ok, msg ->
                                    isPublishing = false
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    if (ok) onPublished()
                                }
                            },
                            enabled = !isPublishing,
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.65f)
                                .height(50.dp)
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("Publish to Home Banner", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Publish a course, sport, or promotion directly onto Student & Parent Home banners so parents can join in 1 tap.",
                    fontSize = 12.5.sp,
                    color = GenesisColors.TextSecondary
                )

                // Card 1: Category (with + New Category at the end)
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
                        Text("1. Category", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { (code, label) ->
                                FilterChip(
                                    selected = category == code,
                                    onClick = { category = code },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (category == code || code == "CUSTOM") FontWeight.Bold else FontWeight.SemiBold,
                                            color = if (code == "CUSTOM" && category != "CUSTOM") GenesisColors.Primary else Color.Unspecified
                                        )
                                    }
                                )
                            }
                        }
                        if (category == "CUSTOM") {
                            OutlinedTextField(
                                value = customCategoryName,
                                onValueChange = { customCategoryName = it },
                                label = { Text("New Category Name *") },
                                placeholder = { Text("e.g. Robotics, Abacus, Dance, Olympiad") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Card 2: Program Details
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
                        Text("2. Banner & Program Details", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Program / Banner Title *") },
                            placeholder = { Text("e.g. IIT Foundation Batch / Kung Fu Academy") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = subtitle,
                            onValueChange = { subtitle = it },
                            label = { Text("Short Tagline (Shown on Banner)") },
                            placeholder = { Text("e.g. Admissions Open • Limited Seats") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Full Program Details") },
                            placeholder = { Text("Coach details, benefits, syllabus, trial class info...") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = feeText,
                                onValueChange = { feeText = it },
                                label = { Text("Fee (Optional)") },
                                placeholder = { Text("₹1,200/mo") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = scheduleText,
                                onValueChange = { scheduleText = it },
                                label = { Text("Timings") },
                                placeholder = { Text("Mon-Fri 4 PM") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Card 3: Eligible Classes (All School / Class / Section Dropdown)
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
                        Text("3. Eligible Audience", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "ALL_SCHOOL" to "All School",
                                "CLASS" to "Class",
                                "SECTION" to "Section"
                            ).forEach { (modeKey, modeLabel) ->
                                FilterChip(
                                    selected = eligibilityMode == modeKey,
                                    onClick = { eligibilityMode = modeKey },
                                    label = {
                                        Text(
                                            text = modeLabel,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (eligibilityMode == modeKey) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                )
                            }
                        }

                        if (eligibilityMode == "CLASS") {
                            ExposedDropdownMenuBox(
                                expanded = classDropdownExpanded,
                                onExpandedChange = { classDropdownExpanded = !classDropdownExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedClassName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Class") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classDropdownExpanded) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .menuAnchor()
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = classDropdownExpanded,
                                    onDismissRequest = { classDropdownExpanded = false }
                                ) {
                                    distinctClassNames.forEach { clsName ->
                                        DropdownMenuItem(
                                            text = { Text(clsName, fontWeight = FontWeight.Medium) },
                                            onClick = {
                                                selectedClassName = clsName
                                                classDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else if (eligibilityMode == "SECTION") {
                            ExposedDropdownMenuBox(
                                expanded = sectionDropdownExpanded,
                                onExpandedChange = { sectionDropdownExpanded = !sectionDropdownExpanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedSectionName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Select Class & Section") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectionDropdownExpanded) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .menuAnchor()
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = sectionDropdownExpanded,
                                    onDismissRequest = { sectionDropdownExpanded = false }
                                ) {
                                    sectionOptions.forEach { secName ->
                                        DropdownMenuItem(
                                            text = { Text(secName, fontWeight = FontWeight.Medium) },
                                            onClick = {
                                                selectedSectionName = secName
                                                sectionDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Card 4: Promotion Duration (Days), Photo & Push Notification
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
                        Text("4. Promotion Duration (Days) *", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GenesisColors.TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3, 7, 14, 30, 60).forEach { preset ->
                                FilterChip(
                                    selected = durationDaysText == preset.toString(),
                                    onClick = { durationDaysText = preset.toString() },
                                    label = { Text("$preset Days", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = durationDaysText,
                            onValueChange = { v -> durationDaysText = v.filter { it.isDigit() }.take(3) },
                            label = { Text("Custom Number of Days (1–365)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { imagePickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pickedImageUri != null) "Change Banner Photo (Selected)" else "Upload Banner Photo (Optional)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (pickedImageUri != null) {
                            AsyncImage(
                                model = pickedImageUri,
                                contentDescription = "Selected banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }

                        HorizontalDivider(color = GenesisColors.Border)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notify All Parents", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = GenesisColors.TextPrimary)
                                Text("Send instant push alert when published", fontSize = 12.sp, color = GenesisColors.TextSecondary)
                            }
                            Switch(checked = notifyParents, onCheckedChange = { notifyParents = it })
                        }
                    }
                }
            }
        }
    }
}

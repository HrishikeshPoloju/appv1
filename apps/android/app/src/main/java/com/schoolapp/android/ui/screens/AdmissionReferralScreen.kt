package com.schoolapp.android.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.data.StudentProfile
import com.schoolapp.android.ui.theme.GenesisColors
import java.io.File
import java.io.FileOutputStream

// ============================================================================
// SEPARATE ADMISSION REFERRAL FEATURE (IN FORMS)
//  • Admin: Trigger whenever admissions are needed, set optional custom benefit
//           (NO default bonus), pushes straight to Notifications/Notices,
//           and view submitted parent referrals.
//  • Parent/Student: Clean referral form showing Admin's active drive & custom
//           benefit (if any).
// ============================================================================

@Composable
fun AdmissionReferralScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentRole by DiscussionRepository.currentRole.collectAsState()
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val campaign by DiscussionRepository.admissionReferralCampaign.collectAsState()
    val submissions by DiscussionRepository.admissionReferralSubmissions.collectAsState()

    LaunchedEffect(activeSchool.id) {
        DiscussionRepository.loadAdmissionReferralCampaign(context)
    }

    val isAdmin = currentRole == AppRole.ADMIN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(
            title = if (isAdmin) "Admissions & Referral Leads" else "Admission Referral",
            onBack = onBack
        )

        if (isAdmin) {
            val schoolSubmissions = remember(submissions, activeSchool.id) {
                submissions.filter { it.schoolId.isBlank() || it.schoolId == activeSchool.id }
            }
            AdminAdmissionReferralContent(
                schoolId = activeSchool.id,
                campaign = campaign,
                submissions = schoolSubmissions,
                onTrigger = { title, message, customBonus, academicYear, mediaUri, mediaMime, mediaName ->
                    DiscussionRepository.triggerAdmissionReferralCampaign(
                        context = context,
                        title = title,
                        message = message,
                        customBonus = customBonus,
                        academicYear = academicYear,
                        mediaUri = mediaUri,
                        mediaMimeType = mediaMime,
                        mediaName = mediaName,
                        scope = coroutineScope
                    )
                    Toast.makeText(
                        context,
                        "Admissions Open triggered & sent to parent notifications & Home banner!",
                        Toast.LENGTH_LONG
                    ).show()
                },
                onClose = {
                    DiscussionRepository.closeAdmissionReferralCampaign(context)
                    Toast.makeText(context, "Admission Referral Drive paused", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            ParentAdmissionReferralContent(
                schoolName = activeSchool.name.ifBlank { "Our School" },
                campaign = campaign,
                onSubmit = { parentName, childName, targetClass, phone, notes ->
                    DiscussionRepository.submitAdmissionReferral(
                        context = context,
                        friendParentName = parentName,
                        childName = childName,
                        targetClass = targetClass,
                        phone = phone,
                        notes = notes
                    )
                    Toast.makeText(
                        context,
                        "Admission referral submitted! Our admissions team will reach out.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }
}

@Composable
private fun AdminAdmissionReferralContent(
    schoolId: String,
    campaign: DiscussionRepository.AdmissionReferralCampaign,
    submissions: List<DiscussionRepository.AdmissionReferralSubmission>,
    onTrigger: (
        title: String,
        message: String,
        customBonus: String,
        academicYear: String,
        mediaUri: String,
        mediaMime: String,
        mediaName: String
    ) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var titleInput by remember(campaign.title) { mutableStateOf(campaign.title.ifBlank { "Admissions Open" }) }
    var yearInput by remember(campaign.academicYear) { mutableStateOf(campaign.academicYear.ifBlank { "AY 2026–27" }) }
    var messageInput by remember(campaign.message) {
        mutableStateOf(
            campaign.message.ifBlank {
                "We are open for admissions! Please refer your friends' children or neighbours."
            }
        )
    }
    // Completely optional & customizable — NO default referral bonus!
    var customBonusInput by remember(campaign.customBonus) { mutableStateOf(campaign.customBonus) }
    var mediaPath by remember(campaign.mediaUri) { mutableStateOf(campaign.mediaUri) }
    var mediaMime by remember(campaign.mediaMimeType) { mutableStateOf(campaign.mediaMimeType) }
    var mediaName by remember(campaign.mediaName) { mutableStateOf(campaign.mediaName) }

    fun savePickedBrochure(uri: Uri, mime: String, ext: String, label: String) {
        runCatching {
            val outFile = File(context.filesDir, "admission_brochure_${schoolId.ifBlank { "school" }}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
            mediaPath = outFile.absolutePath
            mediaMime = mime
            mediaName = label
            Toast.makeText(context, "Attached $label for WhatsApp sharing", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Unable to attach file", Toast.LENGTH_SHORT).show()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) savePickedBrochure(uri, "image/jpeg", "jpg", "School_Admissions_Poster.jpg")
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) savePickedBrochure(uri, "application/pdf", "pdf", "School_Admissions_Brochure.pdf")
    }

    var activeAdminTab by remember { mutableIntStateOf(0) } // 0 = Student Leads, 1 = Drive Settings
    var sourceFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = From Banner, 2 = From Form

    val bannerLeadsCount = remember(submissions) {
        submissions.count { it.notes.contains("Banner", ignoreCase = true) }
    }
    val formLeadsCount = submissions.size - bannerLeadsCount
    val filteredSubmissions = remember(submissions, sourceFilter) {
        when (sourceFilter) {
            1 -> submissions.filter { it.notes.contains("Banner", ignoreCase = true) }
            2 -> submissions.filter { !it.notes.contains("Banner", ignoreCase = true) }
            else -> submissions
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented Tab Switcher: Student Leads (Default) | Drive Settings
        Surface(
            color = Color(0xFFF1F5F9),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                listOf("Student Leads (${submissions.size})", "Drive Settings").forEachIndexed { idx, label ->
                    val sel = activeAdminTab == idx
                    Surface(
                        color = if (sel) GenesisColors.Primary else Color.Transparent,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeAdminTab = idx }
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color.White else GenesisColors.TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 9.dp)
                        )
                    }
                }
            }
        }

        if (activeAdminTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 3-Card Summary KPI Strip (Total | From Banner | From Form)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("Total Leads", submissions.size.toString(), Color(0xFF1E3A8A)),
                            Triple("From Banner", bannerLeadsCount.toString(), Color(0xFF2563EB)),
                            Triple("From Form", formLeadsCount.toString(), Color(0xFF059669))
                        ).forEach { (lbl, cnt, col) ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, GenesisColors.Border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(cnt, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = col)
                                    Text(lbl, fontSize = 10.5.sp, color = GenesisColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Filter Pills: All | From Banner | From Form
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All (${submissions.size})", "Banner ($bannerLeadsCount)", "Form ($formLeadsCount)").forEachIndexed { idx, txt ->
                            val sel = sourceFilter == idx
                            Surface(
                                color = if (sel) Color(0xFFDBEAFE) else Color.White,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, if (sel) GenesisColors.Primary else Color(0xFFCBD5E1)),
                                modifier = Modifier.clickable { sourceFilter = idx }
                            ) {
                                Text(
                                    text = txt,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (sel) GenesisColors.Primary else GenesisColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredSubmissions.isEmpty()) {
                    item {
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
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No Admission Leads Yet", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = GenesisColors.TextPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Student details submitted by parents through the Admissions Open Banner or Admission Referral Form will appear right here.",
                                    fontSize = 12.sp,
                                    color = GenesisColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredSubmissions, key = { it.id }) { sub ->
                        val isBannerLead = sub.notes.contains("Banner", ignoreCase = true)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sub.childName.ifBlank { "Prospective Student" },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = GenesisColors.TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = if (isBannerLead) Color(0xFFDBEAFE) else Color(0xFFDCFCE7),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = if (isBannerLead) "Banner Lead" else "Form Lead",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isBannerLead) Color(0xFF1D4ED8) else Color(0xFF047857),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Target Class: ${sub.targetClass.ifBlank { "General Admission" }}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.Primary
                                )
                                Text(
                                    text = "Parent: ${sub.friendParentName} • ${sub.phone}",
                                    fontSize = 12.5.sp,
                                    color = GenesisColors.TextPrimary
                                )
                                if (sub.referredByStudent.isNotBlank()) {
                                    Text(
                                        text = "Referred by: ${sub.referredByStudent}",
                                        fontSize = 11.5.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }
                                if (sub.notes.isNotBlank()) {
                                    Text(
                                        text = sub.notes,
                                        fontSize = 11.5.sp,
                                        color = GenesisColors.TextSecondary
                                    )
                                }
                                if (sub.phone.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${sub.phone}")))
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, GenesisColors.Primary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Icon(Icons.Rounded.Phone, contentDescription = "Call", tint = GenesisColors.Primary, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Call Parent", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                                        }
                                        Button(
                                            onClick = {
                                                val cleanPhone = sub.phone.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
                                                val msg = Uri.encode("Hello ${sub.friendParentName}, thank you for your admission enquiry for ${sub.childName} (${sub.targetClass}). We would love to assist you!")
                                                val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanPhone?text=$msg"))
                                                runCatching { context.startActivity(waIntent) }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).height(38.dp)
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "WhatsApp", tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
        // Status Banner
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (campaign.isActive) Color(0xFFECFDF5) else Color(0xFFF8FAFC)
                ),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (campaign.isActive) Color(0xFF10B981) else GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (campaign.isActive) "DRIVE ACTIVE" else "DRIVE NOT ACTIVE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (campaign.isActive) Color(0xFF047857) else GenesisColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (campaign.isActive) {
                                "${campaign.title} (${campaign.academicYear}) is live in Parent Forms & Notifications."
                            } else {
                                "Trigger an admission referral drive whenever you want new admissions."
                            },
                            fontSize = 12.sp,
                            color = GenesisColors.TextPrimary
                        )
                    }
                    if (campaign.isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onClose,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GenesisColors.Emergency),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Pause", color = GenesisColors.Emergency, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Configure & Trigger Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GenesisColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Configure & Trigger Admissions Drive",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Text(
                        text = "Parents will receive a notification and can submit referrals in Forms → Admission Referral.",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Campaign Title *") },
                        placeholder = { Text("e.g. Admissions Open for 2026–27") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = yearInput,
                        onValueChange = { yearInput = it },
                        label = { Text("Academic Year") },
                        placeholder = { Text("e.g. AY 2026–27") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = customBonusInput,
                        onValueChange = { customBonusInput = it },
                        label = { Text("Custom Referral Benefit / Bonus (Optional)") },
                        placeholder = { Text("Leave blank if no bonus, or enter custom benefit") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        label = { Text("Message to Parents *") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Optional School Poster Image or Brochure PDF for Parent WhatsApp Sharing
                    Text(
                        text = "School Poster / Brochure for WhatsApp Share (Optional)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = GenesisColors.Primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Image", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = GenesisColors.Primary)
                        }
                        OutlinedButton(
                            onClick = { pdfPicker.launch("application/pdf") },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                        }
                    }
                    if (mediaName.isNotBlank()) {
                        Surface(
                            color = Color(0xFFEFF6FF),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Attached: $mediaName",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.Primary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        mediaPath = ""
                                        mediaMime = ""
                                        mediaName = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("Remove", fontSize = 11.sp, color = GenesisColors.Emergency, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onTrigger(titleInput, messageInput, customBonusInput, yearInput, mediaPath, mediaMime, mediaName)
                        },
                        enabled = titleInput.trim().isNotBlank() && messageInput.trim().isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (campaign.isActive) "Update & Notify Parents" else "Trigger & Notify Parents",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
            }
        }
    }
}

private data class ReferralStatusTheme(
    val id: String,
    val chipLabel: String,
    val badgeTitle: String,
    val quote: String
)

@Composable
private fun ParentAdmissionReferralContent(
    schoolName: String,
    campaign: DiscussionRepository.AdmissionReferralCampaign,
    onSubmit: (parentName: String, childName: String, targetClass: String, phone: String, notes: String) -> Unit
) {
    val context = LocalContext.current
    val student by DiscussionRepository.activeStudent.collectAsState()
    val avatarVersion by DiscussionRepository.localAvatarVersion.collectAsState()
    val localPhotoFile = remember(student.id, student.studentCode) {
        getLocalStudentPhotoFile(context, student)
    }
    val localBitmap = remember(localPhotoFile.absolutePath, avatarVersion) {
        if (localPhotoFile.exists() && localPhotoFile.length() > 0L) {
            runCatching { android.graphics.BitmapFactory.decodeFile(localPhotoFile.absolutePath) }.getOrNull()
        } else null
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Post on WhatsApp Status, 1 = Refer a Friend Form
    val yearLabel = campaign.academicYear.ifBlank { "AY 2026–27" }
    val customBenefit = if (campaign.isActive) campaign.customBonus.trim() else ""

    val statusThemes = remember(schoolName, student.firstName, yearLabel) {
        listOf(
            ReferralStatusTheme(
                id = "happy_parent",
                chipLabel = "💬 Happy Parent",
                badgeTitle = "HAPPY PARENT RECOMMENDATION",
                quote = "We're really happy with $schoolName! Admissions are open for $yearLabel — message me for honest parent feedback or a reference."
            ),
            ReferralStatusTheme(
                id = "neighbour_tip",
                chipLabel = "🏫 Neighbourhood Tip",
                badgeTitle = "TRUSTED PARENT REFERENCE",
                quote = "Looking for a great school nearby? ${student.firstName} loves studying at $schoolName. DM me to know about teachers & campus!"
            ),
            ReferralStatusTheme(
                id = "campus_visit",
                chipLabel = "🎓 Campus Visit",
                badgeTitle = "ADMISSIONS OPEN • $yearLabel",
                quote = "Admissions are open at $schoolName ($yearLabel). Feel free to message me if you'd like a parent reference for a campus visit!"
            )
        )
    }
    var selectedTheme by remember(statusThemes) { mutableStateOf(statusThemes.first()) }

    var friendParentName by remember { mutableStateOf("") }
    var childName by remember { mutableStateOf("") }
    var targetClass by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            listOf("WhatsApp Status", "Refer a Friend").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == idx) GenesisColors.Primary else GenesisColors.TextSecondary
                        )
                    }
                )
            }
        }

        if (selectedTab == 0) {
            // TAB 0: POST ON WHATSAPP STATUS ("Happy Parent Recommendation")
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "Choose Recommendation Style",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        statusThemes.forEach { theme ->
                            SubjectChip(
                                label = theme.chipLabel,
                                selected = selectedTheme.id == theme.id,
                                activeColor = GenesisColors.Primary,
                                onClick = { selectedTheme = theme }
                            )
                        }
                    }
                }

                // Live Preview of the Warm "Happy Parent Recommendation" WhatsApp Status Card
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        border = BorderStroke(1.5.dp, Color(0xFF38BDF8)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF0F172A),
                                            Color(0xFF1E3A8A),
                                            Color(0xFF0F172A)
                                        )
                                    )
                                )
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = Color(0xFF14532D),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0xFF22C55E))
                            ) {
                                Text(
                                    text = "★ ${selectedTheme.badgeTitle} ★",
                                    color = Color(0xFF86EFAC),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = schoolName.uppercase(),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Admissions Open • $yearLabel",
                                color = Color(0xFFFCD34D),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Student Local Profile Photo (100% local phone storage)
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .background(Color(0xFF38BDF8), CircleShape)
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE2E8F0)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (localBitmap != null) {
                                    Image(
                                        bitmap = localBitmap.asImageBitmap(),
                                        contentDescription = student.fullName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(46.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Happy Parent of ${student.fullName}",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = student.classTitle,
                                color = Color(0xFF93C5FD),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                color = Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "\"${selectedTheme.quote}\"",
                                    color = Color(0xFFF1F5F9),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Custom Admin Benefit Pill (ONLY if Admin configured one)
                            Surface(
                                color = if (customBenefit.isNotBlank()) Color(0xFF451A03) else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (customBenefit.isNotBlank()) Color(0xFFF59E0B) else Color(0xFF38BDF8).copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (customBenefit.isNotBlank()) {
                                        "🎁 Parent Reference Benefit: $customBenefit"
                                    } else {
                                        "Trusted Parent Reference • Priority Campus Visit"
                                    },
                                    color = if (customBenefit.isNotBlank()) Color(0xFFFDE68A) else Color(0xFFBAE6FD),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "Reply to this status for honest feedback or admission help!",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            shareAdmissionReferralStatusToWhatsApp(
                                context = context,
                                student = student,
                                schoolName = schoolName,
                                yearLabel = yearLabel,
                                theme = selectedTheme,
                                customBenefit = customBenefit,
                                localStudentBitmap = localBitmap
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Post on WhatsApp Status", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        } else {
            // TAB 1: REFER A FRIEND FORM
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Admin-Triggered Campaign Banner
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (campaign.isActive) Color(0xFFEFF6FF) else Color(0xFFF8FAFC)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (campaign.isActive) GenesisColors.Primary.copy(alpha = 0.45f) else GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = null,
                                    tint = if (campaign.isActive) GenesisColors.Primary else GenesisColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (campaign.isActive) "${campaign.title} (${campaign.academicYear})" else "$schoolName Admissions Referral",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = GenesisColors.TextPrimary
                                )
                            }
                            Text(
                                text = if (campaign.isActive && campaign.message.isNotBlank()) {
                                    campaign.message
                                } else {
                                    "Know a family looking for a great school? Share their details below and our admissions desk will connect with them."
                                },
                                fontSize = 12.5.sp,
                                color = GenesisColors.TextSecondary,
                                lineHeight = 18.sp
                            )
                            if (campaign.isActive && campaign.customBonus.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                                ) {
                                    Text(
                                        text = "Referral Benefit: ${campaign.customBonus}",
                                        color = Color(0xFF92400E),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Referral Form Card
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Refer a Friend or Neighbour",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = GenesisColors.TextPrimary
                            )

                            OutlinedTextField(
                                value = friendParentName,
                                onValueChange = { friendParentName = it },
                                label = { Text("Parent / Guardian Name *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = childName,
                                onValueChange = { childName = it },
                                label = { Text("Child's Name *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = targetClass,
                                onValueChange = { targetClass = it },
                                label = { Text("Admission For Class *") },
                                placeholder = { Text("e.g. Nursery, LKG, Class 1, Class 6") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                                label = { Text("Parent Mobile Number (10 Digits) *") },
                                prefix = { Text("+91 ", fontWeight = FontWeight.Bold) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("Notes / Locality (Optional)") },
                                minLines = 2,
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            val canSubmit = friendParentName.trim().length >= 2 &&
                                childName.trim().length >= 2 &&
                                targetClass.trim().isNotBlank() &&
                                phone.length == 10

                            Button(
                                onClick = {
                                    onSubmit(friendParentName, childName, targetClass, "+91 $phone", notes)
                                    friendParentName = ""
                                    childName = ""
                                    targetClass = ""
                                    phone = ""
                                    notes = ""
                                },
                                enabled = canSubmit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Submit Admission Referral", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shareAdmissionReferralStatusToWhatsApp(
    context: Context,
    student: StudentProfile,
    schoolName: String,
    yearLabel: String,
    theme: ReferralStatusTheme,
    customBenefit: String,
    localStudentBitmap: Bitmap?
) {
    try {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        // 1. Royal Navy Gradient Background + Crisp Border
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(
                    android.graphics.Color.parseColor("#0F172A"),
                    android.graphics.Color.parseColor("#1E3A8A"),
                    android.graphics.Color.parseColor("#0F172A")
                ),
                null,
                android.graphics.Shader.TileMode.CLAMP
            )
        })
        canvas.drawRoundRect(RectF(40f, 40f, width - 40f, height - 40f), 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = 8f
        })

        val cx = width / 2f

        // 2. Top Recommendation Badge Pill
        val topPill = RectF(150f, 140f, width - 150f, 215f)
        canvas.drawRoundRect(topPill, 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#14532D")
        })
        canvas.drawText("★ ${theme.badgeTitle} ★", cx, 188f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#86EFAC")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        })

        // 3. School Name & Academic Year
        canvas.drawText(schoolName.uppercase().take(32), cx, 320f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 52f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        })
        canvas.drawText("Admissions Open • $yearLabel", cx, 385f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FCD34D")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        })

        // 4. Student Local Photo in Circular Sky-Blue Frame
        val cy = 620f
        val photoRadius = 145f
        canvas.drawCircle(cx, cy, photoRadius + 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#38BDF8")
        })
        canvas.drawCircle(cx, cy, photoRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#E2E8F0")
        })
        if (localStudentBitmap != null) {
            val saveCount = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addCircle(cx, cy, photoRadius, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            val srcSize = minOf(localStudentBitmap.width, localStudentBitmap.height)
            val srcLeft = (localStudentBitmap.width - srcSize) / 2
            val srcTop = (localStudentBitmap.height - srcSize) / 2
            canvas.drawBitmap(
                localStudentBitmap,
                android.graphics.Rect(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize),
                RectF(cx - photoRadius, cy - photoRadius, cx + photoRadius, cy + photoRadius),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            canvas.restoreToCount(saveCount)
        } else {
            val personPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#94A3B8")
            }
            canvas.drawCircle(cx, cy - 34f, 44f, personPaint)
            canvas.drawArc(RectF(cx - 82f, cy + 20f, cx + 82f, cy + 150f), 180f, 180f, true, personPaint)
        }

        // 5. Happy Parent of [Student]
        canvas.drawText("Happy Parent of ${student.fullName}", cx, 865f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        })
        canvas.drawText(student.classTitle, cx, 925f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#93C5FD")
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        })

        // 6. Quote Box (wrapped cleanly across 2-3 lines)
        val quoteRect = RectF(95f, 990f, width - 95f, 1260f)
        canvas.drawRoundRect(quoteRect, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#22FFFFFF")
        })
        val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#F1F5F9")
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        val words = "\"${theme.quote}\"".split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (quotePaint.measureText(candidate) <= (width - 250f)) {
                current = candidate
            } else {
                lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        var lineY = 1075f
        lines.take(4).forEach { ln ->
            canvas.drawText(ln, cx, lineY, quotePaint)
            lineY += 48f
        }

        // 7. Benefit / Reference Badge
        val benefitRect = RectF(110f, 1340f, width - 110f, 1440f)
        canvas.drawRoundRect(benefitRect, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor(if (customBenefit.isNotBlank()) "#451A03" else "#1E293B")
        })
        canvas.drawText(
            if (customBenefit.isNotBlank()) "Parent Reference Benefit: $customBenefit" else "Trusted Parent Reference • Priority Campus Visit",
            cx,
            1402f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor(if (customBenefit.isNotBlank()) "#FDE68A" else "#BAE6FD")
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
        )

        // 8. Footer Call-to-Action
        canvas.drawText("Reply to this status for honest feedback or admission help!", cx, 1650f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#CBD5E1")
            textSize = 30f
            textAlign = Paint.Align.CENTER
        })

        val file = File(context.cacheDir, "admission_referral_status_${student.studentCode}.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        val shareCaption = buildString {
            append("${theme.quote}\n")
            if (customBenefit.isNotBlank()) append("Parent Reference Benefit: $customBenefit\n")
            append("Message me if you'd like to know more about $schoolName!")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareCaption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Post Admission Referral on WhatsApp Status"))
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to share status card", Toast.LENGTH_SHORT).show()
    }
}

// ============================================================================
// PARENT/STUDENT HOME BANNER: ADMISSIONS OPEN (2-BUTTON QUICK ACTION BANNER)
//  • Appears directly in the Home Banner section whenever Admin triggers Admissions Open
//  • Button 1: Share on WhatsApp (shares Admin's attached School Image/PDF + message)
//  • Button 2: Share Student Details (opens simple Name + Contact popup form)
// ============================================================================

@Composable
fun AdmissionsOpenHomeBannerCard() {
    val context = LocalContext.current
    val activeSchool by DiscussionRepository.activeSchool.collectAsState()
    val campaign by DiscussionRepository.admissionReferralCampaign.collectAsState()

    LaunchedEffect(activeSchool.id) {
        DiscussionRepository.loadAdmissionReferralCampaign(context)
    }

    // Strict school isolation: only show if active AND belongs to current school
    if (!campaign.isActive || (campaign.schoolId.isNotBlank() && campaign.schoolId != activeSchool.id)) {
        return
    }

    var showQuickReferDialog by remember { mutableStateOf(false) }
    var studentNameInput by remember { mutableStateOf("") }
    var parentNameInput by remember { mutableStateOf("") }
    var contactInput by remember { mutableStateOf("") }

    if (showQuickReferDialog) {
        val canSubmit = studentNameInput.trim().length >= 2 &&
            parentNameInput.trim().length >= 2 &&
            contactInput.length == 10
        AlertDialog(
            onDismissRequest = { showQuickReferDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(22.dp),
            title = {
                Column {
                    Text(
                        text = "Refer for Admissions",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Text(
                        text = "Share your friend or neighbour's simple name & contact details.",
                        fontSize = 12.sp,
                        color = GenesisColors.TextSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = studentNameInput,
                        onValueChange = { studentNameInput = it },
                        label = { Text("Student Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = parentNameInput,
                        onValueChange = { parentNameInput = it },
                        label = { Text("Parent Name *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contactInput,
                        onValueChange = { contactInput = it.filter { ch -> ch.isDigit() }.take(10) },
                        label = { Text("Contact Mobile (10 Digits) *") },
                        prefix = { Text("+91 ", fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        DiscussionRepository.submitAdmissionReferral(
                            context = context,
                            friendParentName = parentNameInput,
                            childName = studentNameInput,
                            phone = "+91 $contactInput"
                        )
                        Toast.makeText(
                            context,
                            "Thank you! Details sent to ${activeSchool.name.ifBlank { "school" }} admissions desk.",
                            Toast.LENGTH_LONG
                        ).show()
                        studentNameInput = ""
                        parentNameInput = ""
                        contactInput = ""
                        showQuickReferDialog = false
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Submit", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showQuickReferDialog = false },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = BorderStroke(1.5.dp, Color(0xFFF59E0B)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFF451A03),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Text(
                        text = "🎓 ${campaign.title.uppercase()} • ${campaign.academicYear}",
                        color = Color(0xFFFDE68A),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = campaign.message.ifBlank {
                    "We are open for admissions! Refer your friends' children or neighbours."
                },
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp
            )

            if (campaign.customBonus.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "🎁 ${campaign.customBonus}",
                    color = Color(0xFFFCD34D),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        shareAdmissionsDriveToWhatsApp(
                            context = context,
                            schoolName = activeSchool.name.ifBlank { "Our School" },
                            campaign = campaign
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                }

                Button(
                    onClick = { showQuickReferDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Details", color = Color(0xFF0F172A), fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, maxLines = 1)
                }
            }
        }
    }
}

private fun shareAdmissionsDriveToWhatsApp(
    context: Context,
    schoolName: String,
    campaign: DiscussionRepository.AdmissionReferralCampaign
) {
    val shareText = buildString {
        append("🎓 ${campaign.title} (${campaign.academicYear}) at $schoolName!\n\n")
        append(campaign.message.ifBlank { "Admissions are now open. Great teachers, smart campus & caring environment!" })
        if (campaign.customBonus.isNotBlank()) {
            append("\n\n🎁 ${campaign.customBonus}")
        }
        append("\n\nReply to me if you'd like honest parent feedback or admission details!")
    }
    try {
        val file = if (campaign.mediaUri.isNotBlank()) File(campaign.mediaUri) else null
        if (file != null && file.exists() && file.length() > 0L) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = campaign.mediaMimeType.ifBlank {
                if (file.name.endsWith(".pdf", true)) "application/pdf" else "image/*"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Admissions Info on WhatsApp"))
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(intent, "Share Admissions Info on WhatsApp"))
        }
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open WhatsApp share", Toast.LENGTH_SHORT).show()
    }
}

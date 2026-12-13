package com.schoolapp.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schoolapp.android.data.AppRole
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.ui.theme.GenesisColors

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
            title = if (isAdmin) "Admission Referral Drive" else "Admission Referral",
            onBack = onBack
        )

        if (isAdmin) {
            AdminAdmissionReferralContent(
                campaign = campaign,
                submissions = submissions,
                onTrigger = { title, message, customBonus, academicYear ->
                    DiscussionRepository.triggerAdmissionReferralCampaign(
                        context = context,
                        title = title,
                        message = message,
                        customBonus = customBonus,
                        academicYear = academicYear,
                        scope = coroutineScope
                    )
                    Toast.makeText(
                        context,
                        "Admission Referral Drive triggered & sent to parent notifications!",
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
    campaign: DiscussionRepository.AdmissionReferralCampaign,
    submissions: List<DiscussionRepository.AdmissionReferralSubmission>,
    onTrigger: (title: String, message: String, customBonus: String, academicYear: String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var titleInput by remember(campaign.title) { mutableStateOf(campaign.title.ifBlank { "Admissions Open" }) }
    var yearInput by remember(campaign.academicYear) { mutableStateOf(campaign.academicYear.ifBlank { "AY 2026–27" }) }
    var messageInput by remember(campaign.message) {
        mutableStateOf(
            campaign.message.ifBlank {
                "We are welcoming new admissions. Refer friends or neighbours who would love our school."
            }
        )
    }
    // Completely optional & customizable — NO default referral bonus!
    var customBonusInput by remember(campaign.customBonus) { mutableStateOf(campaign.customBonus) }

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

                    Button(
                        onClick = {
                            onTrigger(titleInput, messageInput, customBonusInput, yearInput)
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

        // Submitted Referrals List
        item {
            Text(
                text = "Parent Referrals Received (${submissions.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = GenesisColors.TextPrimary
            )
        }

        if (submissions.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No parent admission referrals submitted yet.",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(submissions, key = { it.id }) { sub ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${sub.childName} • ${sub.targetClass}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Text(
                                text = "Parent: ${sub.friendParentName} • ${sub.phone}",
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary
                            )
                            Text(
                                text = "Referred by: ${sub.referredByStudent}",
                                fontSize = 11.sp,
                                color = GenesisColors.Primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (sub.notes.isNotBlank()) {
                                Text(
                                    text = sub.notes,
                                    fontSize = 11.sp,
                                    color = GenesisColors.TextSecondary
                                )
                            }
                        }
                        if (sub.phone.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${sub.phone}")))
                                }
                            ) {
                                Icon(Icons.Rounded.Phone, contentDescription = "Call", tint = GenesisColors.Primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentAdmissionReferralContent(
    schoolName: String,
    campaign: DiscussionRepository.AdmissionReferralCampaign,
    onSubmit: (parentName: String, childName: String, targetClass: String, phone: String, notes: String) -> Unit
) {
    var friendParentName by remember { mutableStateOf("") }
    var childName by remember { mutableStateOf("") }
    var targetClass by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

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
                    // Only show custom referral benefit if Admin explicitly set one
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

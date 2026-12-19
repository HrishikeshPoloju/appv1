package com.schoolapp.android.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schoolapp.android.data.DiscussionRepository
import com.schoolapp.android.data.SchoolClass
import com.schoolapp.android.ui.theme.GenesisColors

// ============================================================================
// TEACHER FEATURE 1: ADD & MANAGE SUBJECTS (CLASS & SECTION DROPDOWN + POPUPS)
//  • Select Class & Section dropdown (with All Classes & All Sections)
//  • Confirmation popup before adding a subject
//  • Strict "type DELETE" confirmation popup before deleting a subject
// ============================================================================

@Composable
fun TeacherManageSubjectsScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectedClass by DiscussionRepository.selectedClass.collectAsState()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()
    val classSubjectsMap by DiscussionRepository.classSubjectsMap.collectAsState()

    var selectedClassFilter by remember {
        mutableStateOf(selectedClass.className.ifBlank { selectedClass.name.substringBefore("–").substringBefore("-").trim() })
    }
    var selectedSectionFilter by remember {
        mutableStateOf(selectedClass.section.ifBlank { selectedClass.name.substringAfter("Section", "A").trim() })
    }

    val matchingClasses = remember(availableClasses, selectedClass, selectedClassFilter, selectedSectionFilter) {
        resolveMatchingClasses(availableClasses, selectedClassFilter, selectedSectionFilter)
            .ifEmpty { listOf(selectedClass) }
    }
    val targetScopeLabel = remember(selectedClass, selectedClassFilter, selectedSectionFilter) {
        when {
            selectedClassFilter.equals(ALL_CLASSES_OPTION, true) && selectedSectionFilter.equals(ALL_SECTIONS_OPTION, true) ->
                "All Classes – All Sections"
            selectedClassFilter.equals(ALL_CLASSES_OPTION, true) ->
                "All Classes – Section $selectedSectionFilter"
            selectedSectionFilter.equals(ALL_SECTIONS_OPTION, true) ->
                "$selectedClassFilter – All Sections"
            else -> "$selectedClassFilter – Section $selectedSectionFilter"
        }
    }

    // Fetch live subjects for selected class(es)
    LaunchedEffect(matchingClasses.map { it.id }) {
        matchingClasses.forEach { cls ->
            DiscussionRepository.fetchClassSubjectsFromBackend(cls.id, coroutineScope, forceRefresh = matchingClasses.size == 1)
        }
    }

    val activeSubjects = remember(matchingClasses, classSubjectsMap) {
        matchingClasses.flatMap { cls ->
            classSubjectsMap[cls.id] ?: DiscussionRepository.getSubjectsForClass(cls.id)
        }.distinct()
    }

    var newSubjectInput by remember { mutableStateOf("") }
    var pendingAddSubject by remember { mutableStateOf<String?>(null) }
    var pendingEditSubject by remember { mutableStateOf<String?>(null) }
    var editSubjectInput by remember { mutableStateOf("") }
    var pendingDeleteSubject by remember { mutableStateOf<String?>(null) }
    var deleteConfirmInput by remember { mutableStateOf("") }

    // Edit Subject Name Dialog
    pendingEditSubject?.let { oldSubjectName ->
        AlertDialog(
            onDismissRequest = {
                pendingEditSubject = null
                editSubjectInput = ""
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(GenesisColors.LightBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = GenesisColors.Primary)
                }
            },
            title = {
                Text(
                    text = "Edit Subject Name",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Rename \"$oldSubjectName\" in $targetScopeLabel:",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = editSubjectInput,
                        onValueChange = { editSubjectInput = it },
                        label = { Text("Subject Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = editSubjectInput.trim()
                        if (updated.isNotBlank() && !updated.equals(oldSubjectName, ignoreCase = true)) {
                            val uniqueGradeTargets = matchingClasses.distinctBy {
                                it.className.ifBlank { it.name.substringBefore("–").substringBefore("-").trim() }.lowercase()
                            }
                            uniqueGradeTargets.forEach { cls ->
                                DiscussionRepository.addSubjectToClass(
                                    classId = cls.id,
                                    subjectName = updated,
                                    scope = coroutineScope
                                )
                                DiscussionRepository.removeSubjectFromClass(
                                    classId = cls.id,
                                    subjectName = oldSubjectName,
                                    scope = coroutineScope
                                )
                            }
                            Toast.makeText(context, "Renamed \"$oldSubjectName\" to \"$updated\"", Toast.LENGTH_SHORT).show()
                        }
                        pendingEditSubject = null
                        editSubjectInput = ""
                    },
                    enabled = editSubjectInput.trim().isNotBlank() && !editSubjectInput.trim().equals(oldSubjectName, ignoreCase = true),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingEditSubject = null
                        editSubjectInput = ""
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    // Confirmation Popup BEFORE Adding Subject
    pendingAddSubject?.let { subjectToAdd ->
        AlertDialog(
            onDismissRequest = { pendingAddSubject = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(GenesisColors.LightBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.LibraryAdd, contentDescription = null, tint = GenesisColors.Primary)
                }
            },
            title = {
                Text(
                    text = "Confirm Add Subject",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "Add \"$subjectToAdd\" to $targetScopeLabel?",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        var addedCount = 0
                        val uniqueGradeTargets = matchingClasses.distinctBy {
                            it.className.ifBlank { it.name.substringBefore("–").substringBefore("-").trim() }.lowercase()
                        }
                        uniqueGradeTargets.forEach { cls ->
                            val added = DiscussionRepository.addSubjectToClass(
                                classId = cls.id,
                                subjectName = subjectToAdd,
                                scope = coroutineScope
                            )
                            if (added) addedCount++
                        }
                        if (addedCount > 0) {
                            Toast.makeText(context, "Added \"$subjectToAdd\" to $targetScopeLabel", Toast.LENGTH_SHORT).show()
                            newSubjectInput = ""
                        } else {
                            Toast.makeText(context, "\"$subjectToAdd\" already exists in $targetScopeLabel", Toast.LENGTH_SHORT).show()
                        }
                        pendingAddSubject = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Confirm Add", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingAddSubject = null },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    // Strict "Type DELETE" Confirmation Popup BEFORE Deleting Subject
    pendingDeleteSubject?.let { subjectToDelete ->
        val isDeleteConfirmed = deleteConfirmInput.trim().equals("delete", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                pendingDeleteSubject = null
                deleteConfirmInput = ""
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0xFFFEE2E2), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = GenesisColors.Emergency)
                }
            },
            title = {
                Text(
                    text = "Delete Subject?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.Emergency
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "You are about to permanently delete \"$subjectToDelete\" from $targetScopeLabel.",
                        fontSize = 13.sp,
                        color = GenesisColors.TextSecondary,
                        lineHeight = 19.sp
                    )
                    Text(
                        text = "Type DELETE below to confirm:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = GenesisColors.TextPrimary
                    )
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        placeholder = { Text("Type DELETE") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uniqueGradeTargets = matchingClasses.distinctBy {
                            it.className.ifBlank { it.name.substringBefore("–").substringBefore("-").trim() }.lowercase()
                        }
                        uniqueGradeTargets.forEach { cls ->
                            DiscussionRepository.removeSubjectFromClass(
                                classId = cls.id,
                                subjectName = subjectToDelete,
                                scope = coroutineScope
                            )
                        }
                        Toast.makeText(context, "Deleted \"$subjectToDelete\" from $targetScopeLabel", Toast.LENGTH_SHORT).show()
                        pendingDeleteSubject = null
                        deleteConfirmInput = ""
                    },
                    enabled = isDeleteConfirmed,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GenesisColors.Emergency,
                        disabledContainerColor = Color(0xFFFCA5A5)
                    )
                ) {
                    Text("Delete Subject", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingDeleteSubject = null
                        deleteConfirmInput = ""
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Add & Manage Subjects", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Class & Section Selector Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        ClassSectionDropdownButton(
                            selectedClass = selectedClass,
                            availableClasses = availableClasses,
                            onClassSelected = { cls ->
                                DiscussionRepository.switchClass(cls, coroutineScope)
                            },
                            label = "Select Class & Section",
                            allowClassManagement = false,
                            allowAllOptions = true,
                            selectedClassFilter = selectedClassFilter,
                            selectedSectionFilter = selectedSectionFilter,
                            onFilterChanged = { clsName, secName, matched ->
                                selectedClassFilter = clsName
                                selectedSectionFilter = secName
                                if (matched != null) DiscussionRepository.switchClass(matched, coroutineScope)
                            }
                        )
                    }
                }
            }

            // 2. Add Subject Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Add New Subject",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Target: $targetScopeLabel",
                            fontSize = 12.sp,
                            color = GenesisColors.Primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newSubjectInput,
                            onValueChange = { newSubjectInput = it },
                            label = { Text("Subject Name") },
                            placeholder = { Text("e.g. Mathematics, Physics, Sanskrit") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Mathematics", "Science", "English", "Hindi", "Telugu", "Social", "Computer", "Sanskrit", "AI").forEach { preset ->
                                Surface(
                                    color = Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable { newSubjectInput = preset }
                                ) {
                                    Text(
                                        text = preset,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = GenesisColors.Primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val clean = newSubjectInput.trim()
                                if (clean.isNotBlank()) {
                                    pendingAddSubject = clean
                                }
                            },
                            enabled = newSubjectInput.trim().isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Subject", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }

            // 3. Active Subjects Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subjects in $targetScopeLabel",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Surface(
                        color = GenesisColors.LightBlue,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${activeSubjects.size}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = GenesisColors.Primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (activeSubjects.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No subjects added yet for $targetScopeLabel. Add one above.",
                            fontSize = 13.sp,
                            color = GenesisColors.TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(activeSubjects, key = { it }) { subjectName ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GenesisColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(GenesisColors.LightBlue, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = GenesisColors.Primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = subjectName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = GenesisColors.TextPrimary
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = GenesisColors.LightBlue,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable {
                                        editSubjectInput = subjectName
                                        pendingEditSubject = subjectName
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Edit $subjectName",
                                            tint = GenesisColors.Primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Edit",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenesisColors.Primary
                                        )
                                    }
                                }
                                Surface(
                                    color = Color(0xFFFEE2E2),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable {
                                        if (activeSubjects.size <= 1) {
                                            Toast.makeText(context, "At least 1 subject must remain in a class", Toast.LENGTH_SHORT).show()
                                        } else {
                                            deleteConfirmInput = ""
                                            pendingDeleteSubject = subjectName
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete $subjectName",
                                            tint = GenesisColors.Emergency,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Delete",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenesisColors.Emergency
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
}

// ============================================================================
// TEACHER FEATURE 2: ADD CLASS & SECTION
//  • Mode 0: Add a brand-new Class (with initial Section)
//  • Mode 1: Add a new Section to an existing Class
//  • Live school Classes & Sections summary below
// ============================================================================

@Composable
fun TeacherAddClassSectionScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val availableClasses by DiscussionRepository.availableClassesFlow.collectAsState()

    val groupedByClass = remember(availableClasses) {
        val map = linkedMapOf<String, MutableList<SchoolClass>>()
        availableClasses.forEach { sc ->
            val cName = sc.className.ifBlank { sc.name.substringBefore("–").substringBefore("-").trim() }
            map.getOrPut(cName) { mutableListOf() }.add(sc)
        }
        map
    }
    val existingClassNames = remember(groupedByClass) { groupedByClass.keys.toList() }

    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Add New Class, 1 = Add Section to Class
    var newClassInput by remember { mutableStateOf("") }
    var newClassSectionInput by remember { mutableStateOf("A") }

    var pickedExistingClass by remember(existingClassNames) {
        mutableStateOf(existingClassNames.firstOrNull() ?: "Class 1")
    }
    var existingClassDropdownExpanded by remember { mutableStateOf(false) }
    var addSectionInput by remember { mutableStateOf("") }

    var pendingConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingEditClassSection by remember { mutableStateOf<SchoolClass?>(null) }
    var editClassNameInput by remember { mutableStateOf("") }
    var editSectionNameInput by remember { mutableStateOf("") }

    pendingEditClassSection?.let { editingClass ->
        AlertDialog(
            onDismissRequest = { pendingEditClassSection = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(GenesisColors.LightBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = GenesisColors.Primary)
                }
            },
            title = {
                Text(
                    text = "Edit Class & Section",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editClassNameInput,
                        onValueChange = { editClassNameInput = it },
                        label = { Text("Class Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSectionNameInput,
                        onValueChange = { editSectionNameInput = it },
                        label = { Text("Section Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ok = DiscussionRepository.renameClassSection(
                            classId = editingClass.id,
                            newClassName = editClassNameInput,
                            newSection = editSectionNameInput,
                            scope = coroutineScope
                        )
                        if (ok) {
                            Toast.makeText(
                                context,
                                "Updated to ${editClassNameInput.trim()} – Section ${editSectionNameInput.trim()}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        pendingEditClassSection = null
                    },
                    enabled = editClassNameInput.trim().isNotBlank() && editSectionNameInput.trim().isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingEditClassSection = null },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    pendingConfirm?.let { (clsInput, secInput) ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(GenesisColors.LightBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DomainAdd, contentDescription = null, tint = GenesisColors.Primary)
                }
            },
            title = {
                Text(
                    text = if (selectedMode == 0) "Create New Class?" else "Add New Section?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = GenesisColors.TextPrimary
                )
            },
            text = {
                Text(
                    text = "This will add \"$clsInput – Section $secInput\" to your school's active classes and dropdowns.",
                    fontSize = 14.sp,
                    color = GenesisColors.TextSecondary,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = DiscussionRepository.createNewClassAndSection(
                            classNameInput = clsInput,
                            sectionInput = secInput,
                            seatCapacity = 40,
                            scope = coroutineScope
                        )
                        Toast.makeText(context, "Added ${created.name}", Toast.LENGTH_SHORT).show()
                        if (selectedMode == 0) {
                            newClassInput = ""
                            newClassSectionInput = "A"
                        } else {
                            addSectionInput = ""
                        }
                        pendingConfirm = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                ) {
                    Text("Confirm", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { pendingConfirm = null },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Cancel", color = GenesisColors.TextPrimary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GenesisColors.Background)
    ) {
        SubScreenTopBar(title = "Add Class & Section", onBack = onBack)

        TabRow(
            selectedTabIndex = selectedMode,
            containerColor = Color.White,
            contentColor = GenesisColors.Primary
        ) {
            listOf("Add New Class", "Add Section").forEachIndexed { idx, label ->
                Tab(
                    selected = selectedMode == idx,
                    onClick = { selectedMode = idx },
                    text = {
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = if (selectedMode == idx) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedMode == idx) GenesisColors.Primary else GenesisColors.TextSecondary
                        )
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (selectedMode == 0) {
                            Text(
                                text = "Create a New Class",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Enter the new class name and its first section.",
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = newClassInput,
                                onValueChange = { newClassInput = it },
                                label = { Text("Class Name *") },
                                placeholder = { Text("e.g. Class 11, Class 12, UKG, Nursery") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Nursery", "LKG", "UKG", "Class 1", "Class 6", "Class 9", "Class 10", "Class 11", "Class 12").forEach { preset ->
                                    Surface(
                                        color = Color(0xFFF1F5F9),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable { newClassInput = preset }
                                    ) {
                                        Text(
                                            text = preset,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GenesisColors.Primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedTextField(
                                value = newClassSectionInput,
                                onValueChange = { newClassSectionInput = it },
                                label = { Text("Initial Section *") },
                                placeholder = { Text("e.g. A, B, Rose, IIT") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("A", "B", "C", "D", "E", "Rose", "Lotus", "IIT").forEach { sec ->
                                    Surface(
                                        color = Color(0xFFF0FDFA),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable { newClassSectionInput = sec }
                                    ) {
                                        Text(
                                            text = sec,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GenesisColors.Teal,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val c = newClassInput.trim()
                                    val s = newClassSectionInput.trim()
                                    if (c.isNotBlank() && s.isNotBlank()) {
                                        pendingConfirm = c to s
                                    }
                                },
                                enabled = newClassInput.trim().isNotBlank() && newClassSectionInput.trim().isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Primary)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add Class & Section", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        } else {
                            // Mode 1: Add Section to an Existing Class
                            Text(
                                text = "Add a New Section to a Class",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = GenesisColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Choose an existing class and add a new section to it.",
                                fontSize = 12.sp,
                                color = GenesisColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, GenesisColors.Primary.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { existingClassDropdownExpanded = true }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Select Class", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = GenesisColors.TextSecondary)
                                            Text(pickedExistingClass, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = GenesisColors.TextPrimary)
                                        }
                                        Icon(
                                            imageVector = if (existingClassDropdownExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Select Class",
                                            tint = GenesisColors.Primary
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = existingClassDropdownExpanded,
                                    onDismissRequest = { existingClassDropdownExpanded = false },
                                    modifier = Modifier.background(Color.White)
                                ) {
                                    existingClassNames.forEach { clsName ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = clsName,
                                                    fontWeight = if (clsName == pickedExistingClass) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (clsName == pickedExistingClass) GenesisColors.Primary else GenesisColors.TextPrimary
                                                )
                                            },
                                            onClick = {
                                                pickedExistingClass = clsName
                                                existingClassDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            val currentSections = groupedByClass[pickedExistingClass].orEmpty()
                                .map { it.section.ifBlank { it.name.substringAfter("Section", "A").trim() } }
                            if (currentSections.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Existing Sections: ${currentSections.joinToString(", ")}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = GenesisColors.Teal
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = addSectionInput,
                                onValueChange = { addSectionInput = it },
                                label = { Text("New Section Name *") },
                                placeholder = { Text("e.g. D, E, Rose, IIT") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("A", "B", "C", "D", "E", "F", "Rose", "Lotus", "IIT").forEach { sec ->
                                    val alreadyExists = currentSections.any { it.equals(sec, ignoreCase = true) }
                                    Surface(
                                        color = if (alreadyExists) Color(0xFFF1F5F9) else Color(0xFFF0FDFA),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clickable(enabled = !alreadyExists) { addSectionInput = sec }
                                    ) {
                                        Text(
                                            text = if (alreadyExists) "$sec ✓" else sec,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (alreadyExists) GenesisColors.TextSecondary else GenesisColors.Teal,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val s = addSectionInput.trim()
                                    if (currentSections.any { it.equals(s, ignoreCase = true) }) {
                                        Toast.makeText(context, "Section $s already exists in $pickedExistingClass", Toast.LENGTH_SHORT).show()
                                    } else if (s.isNotBlank()) {
                                        pendingConfirm = pickedExistingClass to s
                                    }
                                },
                                enabled = addSectionInput.trim().isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = GenesisColors.Teal)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add Section to $pickedExistingClass", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }

            // Live overview of current school classes & sections (tap any section chip to edit Class / Section name)
            item {
                Column {
                    Text(
                        text = "Current School Classes (${groupedByClass.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = GenesisColors.TextPrimary
                    )
                    Text(
                        text = "Tap any section chip to edit its Class or Section name",
                        fontSize = 11.5.sp,
                        color = GenesisColors.TextSecondary
                    )
                }
            }

            items(existingClassNames, key = { it }) { clsName ->
                val secs = groupedByClass[clsName].orEmpty()
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, GenesisColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = clsName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = GenesisColors.TextPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            secs.forEach { sc ->
                                val secLabel = sc.section.ifBlank { sc.name.substringAfter("Section", "A").trim() }
                                Surface(
                                    color = GenesisColors.LightBlue,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        editClassNameInput = sc.className.ifBlank { clsName }
                                        editSectionNameInput = secLabel
                                        pendingEditClassSection = sc
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Sec $secLabel",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GenesisColors.Primary
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit $clsName Section $secLabel",
                                            tint = GenesisColors.Primary,
                                            modifier = Modifier.size(12.dp)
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
}

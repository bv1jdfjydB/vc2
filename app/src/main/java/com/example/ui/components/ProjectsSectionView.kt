package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.ProjectListing
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun ProjectsSectionView(
    projects: List<ProjectListing>,
    onSubmitProposal: (String) -> Unit,
    onOpenChatWithClient: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf("الكل") }
    var selectedProjectForProposal by remember { mutableStateOf<ProjectListing?>(null) }

    val filterChips = listOf("الكل", "مشاريع تقنية", "بناء وتشطيبات", "كهرباء وصيانة", "تصميم وهوية")

    val filteredProjects = remember(projects, selectedFilter) {
        if (selectedFilter == "الكل") projects
        else projects.filter {
            it.title.contains(selectedFilter.take(4)) || it.requiredProfession.contains(selectedFilter.take(4))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 8.dp)
    ) {
        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filterChips) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        // Projects List
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filteredProjects, key = { it.id }) { project ->
                ProjectCard(
                    project = project,
                    onSendProposal = { selectedProjectForProposal = project },
                    onChat = { onOpenChatWithClient(project.clientName, project.id) }
                )
            }
        }
    }

    // Submit Proposal Modal
    if (selectedProjectForProposal != null) {
        SubmitProposalDialog(
            project = selectedProjectForProposal!!,
            onDismiss = { selectedProjectForProposal = null },
            onSubmit = {
                onSubmitProposal(selectedProjectForProposal!!.id)
                selectedProjectForProposal = null
            }
        )
    }
}

@Composable
fun ProjectCard(
    project: ProjectListing,
    onSendProposal: () -> Unit,
    onChat: () -> Unit
) {
    var isPlayingVoice by remember { mutableStateOf(false) }

    LaunchedEffect(isPlayingVoice) {
        if (isPlayingVoice) {
            delay(project.voiceBriefDurationSec * 1000L)
            isPlayingVoice = false
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Client Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(
                        model = project.clientAvatar.ifBlank { "https://images.unsplash.com/photo-1573496359142-b8d87734a5a2" },
                        contentDescription = project.clientName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(project.clientName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (project.isVerifiedClient) {
                                Icon(Icons.Default.Verified, contentDescription = "شركة موثقة", tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                            }
                        }
                        Text(project.wilaya, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }

                // Urgency or Time Badge
                if (project.isUrgent) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "عاجل",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Project Title
            Text(
                text = project.title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 22.sp
            )

            // Profession Tag
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldPrimary.copy(alpha = 0.12f),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Icon(Icons.Default.Handyman, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(14.dp))
                    Text(
                        text = "المطلوب: ${project.requiredProfession}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                }
            }

            // Description
            Text(
                text = project.description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                lineHeight = 18.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            // Voice Brief Audio Player
            if (project.hasVoiceBrief) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { isPlayingVoice = !isPlayingVoice },
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isPlayingVoice) EmeraldPrimary else MaterialTheme.colorScheme.surface)
                        ) {
                            Icon(
                                imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play Brief",
                                tint = if (isPlayingVoice) Color.White else EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isPlayingVoice) "استماع للملخص الصوتي للمشروع..." else "تسجيل صوتي من صاحب المشروع (${project.voiceBriefDurationSec}s)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ForestTeal
                        )
                    }
                }
            }

            // Budget & Deadline Highlights
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("الميزانية المرصودة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text(project.budgetRangeDzd, fontSize = 14.sp, fontWeight = FontWeight.Black, color = EmeraldPrimary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("المهلة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text("${project.deadlineDays} يوم", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("العروض المقدمة", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    Text("${project.proposalsCount} عروض", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                }
            }

            // Actions: Submit Proposal & Chat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSendProposal,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("تقديم عرض / مقترح", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onChat,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestTeal),
                    border = BorderStroke(1.dp, ForestTeal.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("استفسار", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun SubmitProposalDialog(
    project: ProjectListing,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    var proposedPrice by remember { mutableStateOf("140,000 دج") }
    var executionDays by remember { mutableStateOf("10") }
    var proposalLetter by remember { mutableStateOf("") }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("تقديم عرض لمشروع: ${project.title}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = proposedPrice,
                    onValueChange = { proposedPrice = it },
                    label = { Text("سعرك المقترح (دج)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = executionDays,
                    onValueChange = { executionDays = it },
                    label = { Text("مدة التنفيذ بالايام") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                OutlinedTextField(
                    value = proposalLetter,
                    onValueChange = { proposalLetter = it },
                    label = { Text("رسالة توضيحية ونماذج أعمال سابقة...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    Toast.makeText(context, "تم إرسال مقترحك بنجاح", Toast.LENGTH_SHORT).show()
                    onSubmit()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("إرسال المقترح لصاحب المشروع")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

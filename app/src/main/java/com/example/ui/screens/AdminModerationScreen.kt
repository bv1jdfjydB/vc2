package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ModerationReport
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminModerationScreen(
    isAdmin: Boolean,
    reports: List<ModerationReport>,
    onResolveReport: (reportId: String, status: String, notes: String, minCreatedAt: Long, onDone: (Result<Unit>) -> Unit) -> Unit,
    onDeletePost: (postId: String, reportId: String, minCreatedAt: Long, onDone: (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf("ALL") } // "ALL", "OPEN", "ACTION_TAKEN", "DISMISSED"

    BackHandler { onBack() }

    val openCount = remember(reports) { reports.count { it.status == "OPEN" } }
    val actionCount = remember(reports) { reports.count { it.status == "ACTION_TAKEN" } }
    val dismissedCount = remember(reports) { reports.count { it.status == "DISMISSED" } }

    val filteredReports = remember(reports, statusFilter) {
        if (statusFilter == "ALL") reports else reports.filter { it.status == statusFilter }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_moderation_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "لوحة الإدارة ومراقبة المحتوى",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = if (isAdmin) "صلاحية مشرف مفعّلة" else "بلاغاتك المرسلة للمراجعة",
                            fontSize = 11.sp,
                            color = if (isAdmin) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("admin_moderation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .testTag("admin_reports_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "admin_role_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isAdmin) EmeraldPrimary.copy(alpha = 0.12f) else AmberGold.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (isAdmin) EmeraldPrimary.copy(alpha = 0.4f) else AmberGold.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isAdmin) EmeraldPrimary else Color(0xFFB45309),
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAdmin) "وضع المشرف العام (Admin Active)" else "صلاحيات الإدارة محمية من الخادم",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = if (isAdmin) {
                                        "يمكنك مراجعة البلاغات، اتخاذ إجراء فوري، أو حذف المنشورات المخالفة."
                                    } else {
                                        "يتم تعيين المشرفين حصرياً عبر قاعدة البيانات. يمكنك هنا متابعة حالة بلاغاتك المرسلة."
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Live Metrics Row
                item(key = "metrics_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModerationStatCard("مفتوحة", openCount, AmberGold, Modifier.weight(1f))
                        ModerationStatCard("تم الإجراء", actionCount, MaterialTheme.colorScheme.error, Modifier.weight(1f))
                        ModerationStatCard("مغلقة", dismissedCount, EmeraldPrimary, Modifier.weight(1f))
                    }
                }

                // Filter Chips
                item(key = "filter_chips") {
                    val filters = listOf(
                        "ALL" to "الكل (${reports.size})",
                        "OPEN" to "مفتوحة ($openCount)",
                        "ACTION_TAKEN" to "تم الإجراء ($actionCount)",
                        "DISMISSED" to "مرفوضة ($dismissedCount)"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters, key = { it.first }) { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                if (filteredReports.isEmpty()) {
                    item(key = "empty_reports") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ReportProblem,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text("لا توجد بلاغات في هذا القسم", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                } else {
                    items(filteredReports, key = { it.id }) { report ->
                        ModerationReportCard(
                            report = report,
                            isAdmin = isAdmin,
                            onDismissReport = { notes ->
                                onResolveReport(report.id, "DISMISSED", notes, report.createdAt) { res ->
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "تم إغلاق البلاغ" else "تعذر التحديث",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onTakeAction = { notes ->
                                onResolveReport(report.id, "ACTION_TAKEN", notes, report.createdAt) { res ->
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "تم تسجيل الإجراء الإداري" else "تعذر التحديث",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onDeletePost = {
                                onDeletePost(report.targetId, report.id, report.createdAt) { res ->
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "تم حذف المنشور المخالف" else "تعذر حذف المنشور",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModerationStatCard(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("$count", fontSize = 20.sp, fontWeight = FontWeight.Black, color = color)
            Text(label, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ModerationReportCard(
    report: ModerationReport,
    isAdmin: Boolean,
    onDismissReport: (String) -> Unit,
    onTakeAction: (String) -> Unit,
    onDeletePost: () -> Unit
) {
    var notes by remember(report.id, report.adminNotes) { mutableStateOf(report.adminNotes) }
    val statusColor = when (report.status) {
        "OPEN" -> AmberGold
        "ACTION_TAKEN" -> MaterialTheme.colorScheme.error
        "DISMISSED" -> EmeraldPrimary
        else -> IndigoAccent
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("moderation_report_card_${report.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${report.targetType} • ${report.targetTitle.ifBlank { report.targetId.take(10) }}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = report.status,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (statusColor == AmberGold) Color(0xFFB45309) else statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = "السبب: ${report.reason}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "المُبلّغ: ${report.reporterName.ifBlank { report.reporterId.take(8) }}",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.adminNotes.isNotBlank() && !isAdmin) {
                Text(
                    text = "ملاحظة الإدارة: ${report.adminNotes}",
                    fontSize = 12.sp,
                    color = IndigoAccent
                )
            }

            if (isAdmin) {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات المشرف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDismissReport(notes.ifBlank { "لا توجد مخالفة" }) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("moderation_dismiss_${report.id}")
                    ) {
                        Text("تجاهل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onTakeAction(notes.ifBlank { "تم اتخاذ إجراء إداري" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("moderation_action_${report.id}")
                    ) {
                        Text("اتخاذ إجراء", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (report.targetType == "POST" && report.targetId.isNotBlank()) {
                    Button(
                        onClick = onDeletePost,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("moderation_delete_post_${report.id}")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حذف المنشور المخالف نهائياً", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurfaceVariant
import com.example.ui.theme.IndigoAccent
import com.example.util.TeenSafetyConfig
import com.example.util.TeenSafetyManager

/**
 * TeenSafetyScreen: إعدادات المراهقين والرقابة الأبوية
 * Allows configuring safe browsing, DM restriction, screen time limit, and age protection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeenSafetyScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val teenManager = remember { TeenSafetyManager.getInstance(context) }
    val currentConfig by teenManager.config.collectAsState()

    var isTeenMode by remember(currentConfig) { mutableStateOf(currentConfig.isTeenModeEnabled) }
    var strictFilter by remember(currentConfig) { mutableStateOf(currentConfig.isStrictContentFilterActive) }
    var restrictedDm by remember(currentConfig) { mutableStateOf(currentConfig.isDirectMessagesRestrictedToFriends) }
    var hideLocation by remember(currentConfig) { mutableStateOf(currentConfig.isLocationHidden) }
    var nightLock by remember(currentConfig) { mutableStateOf(currentConfig.isNightLockEnabled) }
    var timeLimit by remember(currentConfig) { mutableFloatStateOf(currentConfig.dailyScreenTimeLimitMinutes.toFloat()) }

    fun saveSettings() {
        val updated = currentConfig.copy(
            isTeenModeEnabled = isTeenMode,
            isStrictContentFilterActive = strictFilter,
            isDirectMessagesRestrictedToFriends = restrictedDm,
            isLocationHidden = hideLocation,
            isNightLockEnabled = nightLock,
            dailyScreenTimeLimitMinutes = timeLimit.toInt()
        )
        teenManager.updateConfig(updated)
        Toast.makeText(context, "تم حفظ إعدادات حماية المراهقين بنجاح", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Header Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = if (isTeenMode) EmeraldPrimary.copy(alpha = 0.15f) else IndigoAccent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, if (isTeenMode) EmeraldPrimary else IndigoAccent.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isTeenMode) EmeraldPrimary else IndigoAccent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Teen Safety",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إعدادات أمان المراهقين (13-17 سنة)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isTeenMode) "وضع حماية المراهق نشط ومحمي" else "قم بتفعيل وضع الحماية لتأمين الحساب",
                        fontSize = 12.sp,
                        color = if (isTeenMode) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = isTeenMode,
                    onCheckedChange = {
                        isTeenMode = it
                        saveSettings()
                    },
                    modifier = Modifier.testTag("teen_mode_main_switch")
                )
            }
        }

        // Section 1: Content Moderation & Safe Browsing
        Text(
            text = "الحماية والفلترة الذكية (Safe Browsing)",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = IndigoAccent,
            letterSpacing = 0.5.sp
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassSurfaceVariant,
            border = BorderStroke(1.dp, GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Strict Content Filter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.FilterList, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("فلترة المحتوى الحساس والمسيء", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("حظر منشورات ومقاطع غير ملائمة للأعمار تحت 18 سنة", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = strictFilter,
                        onCheckedChange = {
                            strictFilter = it
                            saveSettings()
                        },
                        enabled = isTeenMode
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                // DM Restrictions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.LockPerson, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("حظر رسائل الغرباء (DM Security)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("استقبال الرسائل من جهات الاتصال والأصدقاء المؤكدين فقط", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = restrictedDm,
                        onCheckedChange = {
                            restrictedDm = it
                            saveSettings()
                        },
                        enabled = isTeenMode
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                // Location Privacy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.LocationOff, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(20.dp))
                        Column {
                            Text("إخفاء الموقع الجغرافي والولاية", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("حماية سرية موقع المراهق وعدم ظهوره في الملف الشخصي", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = hideLocation,
                        onCheckedChange = {
                            hideLocation = it
                            saveSettings()
                        },
                        enabled = isTeenMode
                    )
                }
            }
        }

        // Section 2: Screen Time & Digital Wellbeing
        Text(
            text = "إدارة وقت الاستخدام والراحة (Screen Time)",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = AmberGold,
            letterSpacing = 0.5.sp
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassSurfaceVariant,
            border = BorderStroke(1.dp, GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.HourglassBottom, contentDescription = null, tint = AmberGold, modifier = Modifier.size(20.dp))
                        Text("الحد اليومي للاستخدام:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text(
                        text = "${timeLimit.toInt() / 60} ساعات و ${timeLimit.toInt() % 60} دقيقة",
                        fontWeight = FontWeight.Bold,
                        color = AmberGold,
                        fontSize = 13.sp
                    )
                }

                Slider(
                    value = timeLimit,
                    onValueChange = { timeLimit = it },
                    valueRange = 30f..360f,
                    steps = 10,
                    enabled = isTeenMode,
                    colors = SliderDefaults.colors(
                        thumbColor = AmberGold,
                        activeTrackColor = AmberGold
                    )
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))

                // Night Lock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Bedtime, contentDescription = null, tint = AmberGold, modifier = Modifier.size(20.dp))
                        Column {
                            Text("قفل النوم الليلي (من 10 مساءً إلى 6 صباحاً)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("تذكير بالنوم وإيقاف التنبيهات المزعجة ليلاً", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = nightLock,
                        onCheckedChange = {
                            nightLock = it
                            saveSettings()
                        },
                        enabled = isTeenMode
                    )
                }
            }
        }

        // Save Button
        Button(
            onClick = {
                saveSettings()
                onNavigateBack()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("حفظ وتطبيق إعدادات الحماية", fontWeight = FontWeight.Bold)
        }
    }
}

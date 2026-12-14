package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.PremiumTier
import com.example.data.model.UserSubscription
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumSubscriptionsScreen(
    currentUser: UserProfileEntity?,
    subscription: UserSubscription?,
    onSubscribe: (PremiumTier, onDone: (Result<UserSubscription>) -> Unit) -> Unit,
    onCancelSubscription: (onDone: (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingTier by remember { mutableStateOf<PremiumTier?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    val activeTier = remember(subscription, currentUser) {
        val fromSub = subscription?.takeIf { it.status == "ACTIVE" }?.planId
        PremiumTier.fromId(fromSub ?: currentUser?.premiumTier)
    }

    val expiryFormatted = remember(subscription?.expiresAt) {
        val ts = subscription?.expiresAt ?: 0L
        if (ts > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(ts)) else ""
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("premium_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "اشتراكات litpro Premium",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "ترقية الحساب والمزايا الحصرية",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("premium_back_button")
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
                    .widthIn(max = 600.dp)
                    .testTag("premium_tiers_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "current_plan_banner") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.5.dp, IndigoAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            IndigoAccent.copy(alpha = 0.14f),
                                            AmberGold.copy(alpha = 0.10f)
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = IndigoAccent,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.WorkspacePremium,
                                            contentDescription = "الباقة الحالية",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "باقتك الحالية: ${activeTier.titleAr}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        text = if (activeTier == PremiumTier.FREE) {
                                            "قم بالترقية للحصول على الشارة المميزة وأولوية الظهور"
                                        } else {
                                            "نشطة • تتجدد حتى $expiryFormatted"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                items(PremiumTier.entries, key = { it.id }) { tier ->
                    val isCurrent = activeTier == tier
                    val accent = when (tier) {
                        PremiumTier.FREE -> EmeraldPrimary
                        PremiumTier.PRO -> AmberGold
                        PremiumTier.BUSINESS_VIP -> Color(0xFF8B5CF6)
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("premium_tier_card_${tier.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = tier.titleAr,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = accent.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = tier.badgeLabel,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (accent == AmberGold) Color(0xFFB45309) else accent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = tier.subtitleAr,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = if (tier.priceDzd == 0) "مجاني" else "${tier.priceDzd} د.ج/شهر",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (accent == AmberGold) Color(0xFFB45309) else accent
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

                            tier.features.forEach { feature ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = feature,
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (isCurrent) {
                                OutlinedButton(
                                    onClick = {},
                                    enabled = false,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("subscribe_plan_${tier.id}")
                                ) {
                                    Text("مفعّلة حالياً ✓", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = { pendingTier = tier },
                                    enabled = !isProcessing,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent,
                                        contentColor = if (accent == AmberGold) Color.Black else Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("subscribe_plan_${tier.id}")
                                ) {
                                    Text(
                                        text = if (tier.priceDzd == 0) "الانتقال للباقة المجانية" else "اشترك الآن (${tier.priceDzd} د.ج)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (activeTier != PremiumTier.FREE) {
                    item(key = "cancel_sub_section") {
                        OutlinedButton(
                            onClick = {
                                isProcessing = true
                                onCancelSubscription { res ->
                                    isProcessing = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "تم إلغاء الاشتراك والعودة للباقة المجانية" else "تعذر إلغاء الاشتراك",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("cancel_subscription_button")
                        ) {
                            Text(
                                text = "إلغاء الاشتراك المميز",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    pendingTier?.let { chosen ->
        AlertDialog(
            onDismissRequest = { pendingTier = null },
            title = { Text("تأكيد الاشتراك في ${chosen.titleAr}", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (chosen.priceDzd == 0) {
                        "هل تريد التبديل إلى الباقة المجانية؟"
                    } else {
                        "سيتم تفعيل باقة ${chosen.titleAr} بقيمة ${chosen.priceDzd} د.ج شهرياً وتحديث شارة حسابك فوراً."
                    },
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        isProcessing = true
                        onSubscribe(chosen) { res ->
                            isProcessing = false
                            pendingTier = null
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "تم تفعيل ${chosen.titleAr} بنجاح!" else "فشل التفعيل",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.testTag("confirm_subscribe_button")
                ) {
                    Text("تأكيد التفعيل")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTier = null }) { Text("إلغاء") }
            }
        )
    }
}

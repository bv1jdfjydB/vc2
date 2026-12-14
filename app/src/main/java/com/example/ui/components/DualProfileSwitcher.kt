package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.ProfileMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

/**
 * Compact segmented Dual-Profile Switcher placed in the top app bar / header.
 * Uses coordinated spring physics to smoothly transition the active pill, icon scale,
 * and accent colors between Personal (Social) and Business modes.
 */
@Composable
fun DualProfileSwitcherHeader(
    activeMode: ProfileMode,
    onSwitchMode: (ProfileMode) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp
) {
    val isBusiness = activeMode.isBusinessOrInvestor
    val personalInteraction = remember { MutableInteractionSource() }
    val businessInteraction = remember { MutableInteractionSource() }

    val transition = updateTransition(
        targetState = isBusiness,
        label = "dual_profile_header_transition"
    )

    val borderColor by transition.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
        label = "dual_profile_border_color"
    ) { business ->
        if (business) AmberGold.copy(alpha = 0.62f) else IndigoAccent.copy(alpha = 0.50f)
    }

    val containerBg by transition.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
        label = "dual_profile_container_bg"
    ) { business ->
        val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        if (business) {
            Color(
                red = (base.red * 0.92f + AmberGold.red * 0.08f).coerceIn(0f, 1f),
                green = (base.green * 0.92f + AmberGold.green * 0.08f).coerceIn(0f, 1f),
                blue = (base.blue * 0.92f + AmberGold.blue * 0.08f).coerceIn(0f, 1f),
                alpha = 0.85f
            )
        } else {
            Color(
                red = (base.red * 0.92f + IndigoAccent.red * 0.08f).coerceIn(0f, 1f),
                green = (base.green * 0.92f + IndigoAccent.green * 0.08f).coerceIn(0f, 1f),
                blue = (base.blue * 0.92f + IndigoAccent.blue * 0.08f).coerceIn(0f, 1f),
                alpha = 0.85f
            )
        }
    }

    var pillPulseFlip by remember { mutableStateOf(false) }
    LaunchedEffect(isBusiness) {
        pillPulseFlip = true
        kotlinx.coroutines.delay(90L)
        pillPulseFlip = false
    }
    val pillScaleX by animateFloatAsState(
        targetValue = if (pillPulseFlip) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dual_profile_pill_scale_x"
    )
    val pillScaleY by animateFloatAsState(
        targetValue = if (pillPulseFlip) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dual_profile_pill_scale_y"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerBg,
        border = BorderStroke(
            width = 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
            .testTag("dual_profile_switcher")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(3.dp)
        ) {
            val segmentWidth = maxWidth / 2
            val sliderOffset by transition.animateDp(
                transitionSpec = {
                    spring(
                        dampingRatio = 0.68f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                },
                label = "dual_profile_slider"
            ) { business ->
                if (business) segmentWidth else 0.dp
            }
            val sliderColor by transition.animateColor(
                transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
                label = "dual_profile_slider_color"
            ) { business ->
                if (business) AmberGold else IndigoAccent
            }

            Box(
                modifier = Modifier
                    .offset(x = sliderOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = pillScaleX
                        scaleY = pillScaleY
                    }
                    .shadow(3.dp, RoundedCornerShape(15.dp))
                    .clip(RoundedCornerShape(15.dp))
                    .background(sliderColor)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Personal Mode Segment
                val personalTextColor by transition.animateColor(
                    transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
                    label = "personal_text_color"
                ) { business ->
                    if (!business) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                }
                val personalIconScale by transition.animateFloat(
                    transitionSpec = {
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    },
                    label = "personal_icon_scale"
                ) { business ->
                    if (!business) 1.12f else 0.94f
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(15.dp))
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "الوضع الشخصي Personal Mode"
                        }
                        .clickable(
                            interactionSource = personalInteraction,
                            indication = null
                        ) {
                            if (isBusiness) onSwitchMode(ProfileMode.SOCIAL)
                        }
                        .testTag("switcher_personal_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (!isBusiness) Icons.Default.Person else Icons.Outlined.Person,
                            contentDescription = null,
                            tint = personalTextColor,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer {
                                    scaleX = personalIconScale
                                    scaleY = personalIconScale
                                }
                        )
                        Text(
                            text = "شخصي • Personal",
                            fontSize = 12.sp,
                            fontWeight = if (!isBusiness) FontWeight.Black else FontWeight.SemiBold,
                            color = personalTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Business Mode Segment
                val businessTextColor by transition.animateColor(
                    transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
                    label = "business_text_color"
                ) { business ->
                    if (business) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                }
                val businessIconScale by transition.animateFloat(
                    transitionSpec = {
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    },
                    label = "business_icon_scale"
                ) { business ->
                    if (business) 1.12f else 0.94f
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(15.dp))
                        .semantics {
                            role = Role.RadioButton
                            contentDescription = "وضع الأعمال Business Mode"
                        }
                        .clickable(
                            interactionSource = businessInteraction,
                            indication = null
                        ) {
                            if (!isBusiness) onSwitchMode(ProfileMode.BUSINESS)
                        }
                        .testTag("switcher_business_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isBusiness) Icons.Default.BusinessCenter else Icons.Outlined.BusinessCenter,
                            contentDescription = null,
                            tint = businessTextColor,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer {
                                    scaleX = businessIconScale
                                    scaleY = businessIconScale
                                }
                        )
                        Text(
                            text = "أعمال • Business",
                            fontSize = 12.sp,
                            fontWeight = if (isBusiness) FontWeight.Black else FontWeight.SemiBold,
                            color = businessTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Rich Dual-Profile Switcher card for the Profile / Settings screen, showing the active context
 * (Personal social identity vs Business/Enterprise identity) with spring transition physics.
 */
@Composable
fun DualProfileSwitcherCard(
    user: UserProfileEntity?,
    activeMode: ProfileMode,
    onSwitchMode: (ProfileMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusiness = activeMode.isBusinessOrInvestor
    val transition = updateTransition(
        targetState = isBusiness,
        label = "dual_profile_card_transition"
    )
    val accentColor by transition.animateColor(
        transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
        label = "card_accent_color"
    ) { business ->
        if (business) AmberGold else IndigoAccent
    }
    val isVerified = user?.verificationStatus?.contains("VERIFIED") == true

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_dual_switcher_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val badgeIconScale by transition.animateFloat(
                        transitionSpec = {
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        },
                        label = "card_badge_icon_scale"
                    ) { business ->
                        if (business) 1.08f else 1.0f
                    }
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.18f),
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer {
                                scaleX = badgeIconScale
                                scaleY = badgeIconScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(
                                targetState = isBusiness,
                                transitionSpec = {
                                    (slideInVertically(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) { it / 2 } + fadeIn(tween(150))) togetherWith
                                        (slideOutVertically(
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        ) { -it / 2 } + fadeOut(tween(120)))
                                },
                                label = "card_header_icon"
                            ) { business ->
                                Icon(
                                    imageVector = if (business) Icons.Default.BusinessCenter else Icons.Default.Person,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = isBusiness,
                        transitionSpec = {
                            val dir = if (targetState) 1 else -1
                            (slideInVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) { dir * it / 3 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { -dir * it / 3 } + fadeOut(tween(140))) using
                                SizeTransform(clip = false)
                        },
                        label = "card_header_copy"
                    ) { business ->
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (business) "الوضع التجاري والأعمال (Business)" else "الوضع الشخصي والاجتماعي (Personal)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (business && isVerified) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = "موثق",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (business) {
                                    "تظهر في الخلاصة: المشاريع، الخدمات، سوق الجملة وقصص الأعمال"
                                } else {
                                    "تظهر في الخلاصة: يوميات الأصدقاء، الريلز والمحتوى الاجتماعي"
                                },
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Segmented Pill Slider
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(3.dp)
            ) {
                val segmentWidth = maxWidth / 2
                val offset by transition.animateDp(
                    transitionSpec = {
                        spring(
                            dampingRatio = 0.68f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    },
                    label = "card_slider_offset"
                ) { business ->
                    if (business) segmentWidth else 0.dp
                }
                val pillColor by transition.animateColor(
                    transitionSpec = { spring(stiffness = Spring.StiffnessMediumLow) },
                    label = "card_pill_color"
                ) { business ->
                    if (business) AmberGold else IndigoAccent
                }

                Box(
                    modifier = Modifier
                        .offset(x = offset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .shadow(3.dp, RoundedCornerShape(11.dp))
                        .clip(RoundedCornerShape(11.dp))
                        .background(pillColor)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    val personalColor by transition.animateColor(
                        transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
                        label = "card_personal_text_color"
                    ) { business ->
                        if (!business) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable { onSwitchMode(ProfileMode.SOCIAL) }
                            .testTag("profile_card_personal_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = personalColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "حساب شخصي",
                                fontSize = 12.sp,
                                fontWeight = if (!isBusiness) FontWeight.Black else FontWeight.Medium,
                                color = personalColor
                            )
                        }
                    }

                    val businessColor by transition.animateColor(
                        transitionSpec = { spring(stiffness = Spring.StiffnessMedium) },
                        label = "card_business_text_color"
                    ) { business ->
                        if (business) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable { onSwitchMode(ProfileMode.BUSINESS) }
                            .testTag("profile_card_business_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BusinessCenter,
                                contentDescription = null,
                                tint = businessColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "حساب أعمال",
                                fontSize = 12.sp,
                                fontWeight = if (isBusiness) FontWeight.Black else FontWeight.Medium,
                                color = businessColor
                            )
                        }
                    }
                }
            }
        }
    }
}


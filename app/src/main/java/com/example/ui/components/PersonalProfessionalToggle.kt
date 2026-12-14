package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ProfileViewType defines the active perspective of the user's profile.
 */
enum class ProfileViewType {
    PERSONAL,
    PROFESSIONAL;

    val isProfessional: Boolean
        get() = this == PROFESSIONAL
}

/**
 * PersonalProfessionalToggle
 *
 * A modern, accessible Material 3 component that allows users to switch seamlessly
 * between their 'Personal' (Social / Freelancer) and 'Professional' (Business / Company / Portfolio)
 * profile views, triggering state updates across the app.
 *
 * @param isProfessional Current state indicator (true for Professional, false for Personal)
 * @param onToggleChange Callback invoked when the user selects a different view mode
 * @param modifier Custom layout modifier
 */
@Composable
fun PersonalProfessionalToggle(
    isProfessional: Boolean,
    onToggleChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isVerified: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_view_toggle_container")
    ) {
        Column(
            modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header Info & Status Badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isProfessional) Icons.Default.BusinessCenter else Icons.Default.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isProfessional) "عرض الحساب المهني والأعمال" else "عرض الحساب الشخصي والاجتماعي",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isProfessional) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isProfessional) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        )
                        Text(
                            text = if (isProfessional) "Professional" else "Personal",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Segmented Pill Slider Toggle
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                    .padding(4.dp)
            ) {
                val segmentWidth = maxWidth / 2

                // Smooth sliding highlight background indicator
                val sliderOffset by animateDpAsState(
                    targetValue = if (isProfessional) segmentWidth else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "pill_slider"
                )

                // Background active pill
                Box(
                    modifier = Modifier
                        .offset(x = sliderOffset)
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .shadow(4.dp, RoundedCornerShape(16.dp))
                )

                // The Two Segment Buttons
                Row(modifier = Modifier.fillMaxSize()) {
                    // 1. Personal Button
                    val personalContentColor by animateColorAsState(
                        targetValue = if (!isProfessional) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        animationSpec = tween(200),
                        label = "personal_color"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.RadioButton
                                contentDescription = "التبديل إلى الحساب الشخصي"
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                if (isProfessional) onToggleChange(false)
                            }
                            .testTag("personal_view_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (!isProfessional) Icons.Default.Person else Icons.Outlined.Person,
                                contentDescription = null,
                                tint = personalContentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "شخصي",
                                    fontSize = 13.sp,
                                    fontWeight = if (!isProfessional) FontWeight.Black else FontWeight.Medium,
                                    color = personalContentColor
                                )
                                Text(
                                    text = "Personal Profile",
                                    fontSize = 9.sp,
                                    color = personalContentColor.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // 2. Professional Button
                    val professionalContentColor by animateColorAsState(
                        targetValue = if (isProfessional) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        animationSpec = tween(200),
                        label = "professional_color"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.RadioButton
                                contentDescription = "التبديل إلى الحساب المهني والأعمال"
                            }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                if (!isProfessional) onToggleChange(true)
                            }
                            .testTag("professional_view_toggle_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isProfessional) Icons.Default.BusinessCenter else Icons.Outlined.BusinessCenter,
                                contentDescription = null,
                                tint = professionalContentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(horizontalAlignment = Alignment.Start) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "مهني / أعمال",
                                        fontSize = 13.sp,
                                        fontWeight = if (isProfessional) FontWeight.Black else FontWeight.Medium,
                                        color = professionalContentColor
                                    )
                                    if (isVerified) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = "موثق",
                                            tint = professionalContentColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Professional View",
                                    fontSize = 9.sp,
                                    color = professionalContentColor.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

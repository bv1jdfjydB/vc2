package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.Diversity1
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.UserProfileEntity
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.IndigoAccent

/**
 * HeaderPersonaToggle: A profile toggle component seamlessly embedded
 * in the main navigation header to switch between 'Social' and 'Business/Investor' personas.
 */
@Composable
fun HeaderPersonaToggle(
    currentUser: UserProfileEntity?,
    onSwitchToSocial: () -> Unit,
    onSwitchToBusiness: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusiness = currentUser?.accountType == "BUSINESS" || currentUser?.accountType == "INVESTOR"
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder),
        modifier = modifier
            .testTag("header_persona_toggle_container")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // SOCIAL PERSONA PILL
            val socialBgColor by animateColorAsState(
                targetValue = if (!isBusiness) IndigoAccent else Color.Transparent,
                label = "social_bg"
            )
            val socialTextColor by animateColorAsState(
                targetValue = if (!isBusiness) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                label = "social_text"
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(socialBgColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) { onSwitchToSocial() }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("header_toggle_social_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Diversity1,
                        contentDescription = "Social Persona",
                        tint = socialTextColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Social",
                        fontSize = 11.sp,
                        fontWeight = if (!isBusiness) FontWeight.Bold else FontWeight.Medium,
                        color = socialTextColor
                    )
                }
            }

            // BUSINESS / INVESTOR PERSONA PILL
            val businessBgColor by animateColorAsState(
                targetValue = if (isBusiness) AmberGold else Color.Transparent,
                label = "business_bg"
            )
            val businessTextColor by animateColorAsState(
                targetValue = if (isBusiness) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                label = "business_text"
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(businessBgColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) { onSwitchToBusiness() }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("header_toggle_business_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BusinessCenter,
                        contentDescription = "Business Persona",
                        tint = businessTextColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (currentUser?.accountType == "INVESTOR") "Investor" else "Business",
                        fontSize = 11.sp,
                        fontWeight = if (isBusiness) FontWeight.Bold else FontWeight.Medium,
                        color = businessTextColor
                    )
                }
            }
        }
    }
}

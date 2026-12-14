package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.IndigoAccent

data class CountryPrefix(
    val flag: String,
    val name: String,
    val code: String
)

val POPULAR_COUNTRY_PREFIXES = listOf(
    CountryPrefix("🇩🇿", "Algeria", "+213"),
    CountryPrefix("🇫🇷", "France", "+33"),
    CountryPrefix("🇸🇦", "Saudi Arabia", "+966"),
    CountryPrefix("🇦🇪", "UAE", "+971"),
    CountryPrefix("🇹🇳", "Tunisia", "+216"),
    CountryPrefix("🇲🇦", "Morocco", "+212"),
    CountryPrefix("🇺🇸", "USA / Canada", "+1"),
    CountryPrefix("🇬🇧", "United Kingdom", "+44"),
    CountryPrefix("🇹🇷", "Turkey", "+90"),
    CountryPrefix("🇩🇪", "Germany", "+49"),
    CountryPrefix("🇪🇸", "Spain", "+34"),
    CountryPrefix("🇮🇹", "Italy", "+39"),
    CountryPrefix("🇶🇦", "Qatar", "+974"),
    CountryPrefix("🇰🇼", "Kuwait", "+965"),
    CountryPrefix("🇮🇳", "India", "+91")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneInputFieldWithCountryCode(
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    selectedPrefix: CountryPrefix,
    onPrefixChange: (CountryPrefix) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Phone Number / رقم الهاتف",
    placeholder: String = "6 55 12 34 56",
    isRequired: Boolean = true
) {
    var expandedPrefixMenu by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            )
            if (isRequired) {
                Text(
                    text = "*",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        OutlinedTextField(
            value = phoneNumber,
            onValueChange = { input ->
                // Filter digits and spaces only
                val cleaned = input.filter { it.isDigit() || it.isWhitespace() }
                onPhoneNumberChange(cleaned)
            },
            label = {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            leadingIcon = {
                Box {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .padding(start = 8.dp, end = 4.dp)
                            .clickable { expandedPrefixMenu = true }
                            .testTag("country_code_selector")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(selectedPrefix.flag, fontSize = 16.sp)
                            Text(
                                text = selectedPrefix.code,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select Country Code",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = expandedPrefixMenu,
                        onDismissRequest = { expandedPrefixMenu = false },
                        modifier = Modifier
                            .heightIn(max = 280.dp)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        POPULAR_COUNTRY_PREFIXES.forEach { prefix ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(prefix.flag, fontSize = 18.sp)
                                        Text(
                                            text = prefix.name,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.5.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = prefix.code,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = IndigoAccent
                                        )
                                    }
                                },
                                onClick = {
                                    onPrefixChange(prefix)
                                    expandedPrefixMenu = false
                                },
                                modifier = Modifier.testTag("country_prefix_${prefix.code}")
                            )
                        }
                    }
                }
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Phone,
                    contentDescription = null,
                    tint = IndigoAccent.copy(alpha = 0.8f),
                    modifier = Modifier.size(20.dp)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("phone_number_field"),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IndigoAccent,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                focusedLabelColor = IndigoAccent,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        )
    }
}

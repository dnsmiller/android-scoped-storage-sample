package com.sample.scoped_storage.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val baseline = Typography()

internal val Typography = Typography(
    displaySmall = baseline.displaySmall.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1).sp
    ),
    titleLarge = baseline.titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = baseline.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = baseline.bodyMedium.copy(letterSpacing = 0.sp)
)

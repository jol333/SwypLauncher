package com.joyal.swyplauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Rocket
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.theme.BentoColors
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

@Composable
fun TrySwypLauncherCard(
    onOpenLauncher: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(BentoColors.BackgroundDark) // Base color
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0x0D4AD7A3), // rgba(74, 215, 163, 0.05)
                        Color(0x8018181B)  // rgba(24, 24, 27, 0.5)
                    )
                )
            )
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0x0DF0B100), // rgba(240, 177, 0, 0.05)
                        Color(0x0DFF6900)  // rgba(255, 105, 0, 0.05)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = BentoColors.BorderLight, // rgba(255, 255, 255, 0.1)
                shape = RoundedCornerShape(24.dp)
            )
            .padding(24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.try_swyp_launcher),
                        color = BentoColors.TextPrimary,
                        style = BentoTypography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.test_ui_features),
                        color = BentoColors.TextSecondary,
                        style = BentoTypography.bodyMedium
                    )
                }
                
                // Rocket icon container
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x33000000)), // Black with 20% opacity
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Rocket,
                        contentDescription = stringResource(R.string.launch),
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }
            }
            
            // Try it now button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .clickable { onOpenLauncher() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.try_it_now),
                    color = Color.Black,
                    style = BentoTypography.labelButton
                )
            }
        }
    }
}

@Composable
fun LaunchModesCardContent(count: Int) {
    SettingsTileContent(
        icon = Icons.Outlined.TouchApp,
        title = stringResource(R.string.launch_modes),
        value = count.toString(),
        description = stringResource(R.string.modes_selected)
    )
}

@Composable
fun ConversionCategoriesCardContent(count: Int) {
    SettingsTileContent(
        icon = Icons.Outlined.Calculate,
        title = stringResource(R.string.conversions_card_title),
        value = count.toString(),
        description = stringResource(
            if (count == 1) R.string.categories_enabled_singular else R.string.categories_enabled_plural
        )
    )
}

/** Magic words. [toFix] is how many hold something that can't be opened any more. */
@Composable
fun AppShortcutsCardContent(count: Int, toFix: Int) {
    SettingsTileContent(
        icon = Icons.AutoMirrored.Outlined.Label,
        title = stringResource(R.string.app_shortcuts),
        value = count.toString(),
        description = needAFix(toFix) ?: stringResource(
            if (count == 1) R.string.active_shortcut_singular else R.string.active_shortcuts_plural
        ),
        descriptionColor = if (toFix > 0) BentoColors.Attention else BentoColors.TextSecondary
    )
}

@Composable
fun CustomGesturesCardContent(count: Int, toFix: Int) {
    SettingsTileContent(
        icon = Icons.Outlined.Gesture,
        title = stringResource(R.string.gestures_card_title),
        value = count.toString(),
        description = needAFix(toFix) ?: stringResource(
            if (count == 1) R.string.active_gesture_singular else R.string.active_gesture_plural
        ),
        descriptionColor = if (toFix > 0) BentoColors.Attention else BentoColors.TextSecondary
    )
}

@Composable
private fun needAFix(count: Int): String? =
    if (count > 0) pluralStringResource(R.plurals.count_need_a_fix, count, count) else null

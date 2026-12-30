package com.joyal.swyplauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.ui.theme.BentoColors

/**
 * The frame of a settings card; what is in it is padded by [SettingsCardPadding]. With [fadesIn] its
 * background starts out transparent at the top. A card without [onClick] isn't a button.
 */
internal fun Modifier.settingsCard(fadesIn: Boolean = true, onClick: (() -> Unit)? = null): Modifier {
    val shape = RoundedCornerShape(24.dp)
    val colors = listOf(BentoColors.CardBackground.copy(alpha = 0.6f), BentoColors.CardBackground)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(if (fadesIn) listOf(Color.Transparent) + colors else colors))
        .border(width = 1.dp, color = BentoColors.BorderLight, shape = shape)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
}

internal val SettingsCardPadding = 24.dp

/** What a card is about: a small icon and a label. */
@Composable
internal fun SettingsCardHeader(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = BentoColors.AccentGreen
        )
        Text(
            text = title,
            color = BentoColors.TextLabel,
            style = BentoTypography.labelLarge
        )
    }
}

/** A half-width card that opens something. */
@Composable
internal fun SettingsTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fadesIn: Boolean = true,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.settingsCard(fadesIn, onClick).padding(SettingsCardPadding)) { content() }
}

/** What a tile shows: its header at the top, and at the bottom the current [value] and what it means. */
@Composable
internal fun SettingsTileContent(
    icon: ImageVector,
    title: String,
    value: String?,
    description: String,
    descriptionColor: Color = BentoColors.TextSecondary
) {
    Column {
        SettingsCardHeader(icon, title)

        Spacer(Modifier.weight(1f))

        if (value != null) {
            Text(
                text = value,
                color = BentoColors.AccentGreen,
                style = BentoTypography.displayLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible
            )
        }
        Text(
            text = description,
            color = descriptionColor,
            style = BentoTypography.bodyMedium
        )
    }
}

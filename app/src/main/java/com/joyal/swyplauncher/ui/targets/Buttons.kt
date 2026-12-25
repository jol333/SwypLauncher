package com.joyal.swyplauncher.ui.targets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.settings.BentoTypography

/** The one main action of a screen or sheet. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = BentoColors.AccentGreen,
            // Dark on the green: white would be too low in contrast
            contentColor = Color(0xFF00150D),
            disabledContainerColor = BentoColors.CardBackgroundLight,
            disabledContentColor = BentoColors.TextMuted
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        Text(text, style = BentoTypography.labelButton, textAlign = TextAlign.Center)
    }
}

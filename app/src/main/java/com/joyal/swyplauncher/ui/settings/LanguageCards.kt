package com.joyal.swyplauncher.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.domain.model.AppLanguage
import com.joyal.swyplauncher.ui.theme.BentoColors

@Composable
fun LanguageCardContent(currentLanguage: AppLanguage) {
    SettingsTileContent(
        icon = Icons.Outlined.Translate,
        title = stringResource(R.string.language),
        // The language's own name, and its English one below
        value = currentLanguage.nativeName,
        description = if (currentLanguage == AppLanguage.SYSTEM) stringResource(R.string.system_default)
        else currentLanguage.displayName
    )
}

@Composable
fun LanguageDialogContent(
    currentLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onSelect: (AppLanguage) -> Unit
) {
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text(
            stringResource(R.string.select_language),
            style = MaterialTheme.typography.titleLarge,
            color = BentoColors.TextPrimary
        )
        Spacer(Modifier.height(16.dp))

        AppLanguage.entries.forEach { language ->
            Surface(
                onClick = { onSelect(language) },
                shape = RoundedCornerShape(12.dp),
                color = if (language == currentLanguage)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = language == currentLanguage,
                        onClick = null
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        // Show native name prominently
                        Text(
                            text = language.nativeName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        // Show English name as subtitle (except for languages that are the same)
                        if (language.nativeName != language.displayName) {
                            Text(
                                text = language.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

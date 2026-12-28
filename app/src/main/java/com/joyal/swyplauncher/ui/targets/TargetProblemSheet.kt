package com.joyal.swyplauncher.ui.targets

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.SettingsActivity
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.TargetProblem
import com.joyal.swyplauncher.ui.settings.BentoTypography
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.util.appDetailsIntent
import com.joyal.swyplauncher.util.isPlayStoreAvailable
import com.joyal.swyplauncher.util.openStorePage
import com.joyal.swyplauncher.util.playStoreSearchIntent
import com.joyal.swyplauncher.util.safeStartActivity

/** Shown when a result couldn't be opened: what happened, the way to fix it, and a way to drop it. */
@Composable
fun TargetProblemSheet(
    target: LaunchTarget,
    problem: TargetProblem,
    cornerRadiusPercent: Float,
    onChange: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val text = problemText(target, problem)
    TargetSheet(onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            TargetIcon(target, size = 72.dp, cornerRadiusPercent = cornerRadiusPercent, hasProblem = true)
            Spacer(Modifier.height(20.dp))
            Text(text.title, style = BentoTypography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(text.help, style = BentoTypography.bodyMedium, color = BentoColors.TextSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            PrimaryButton(text.action, onClick = {
                onDismiss()
                context.runFix(target, problem, onChange, onRetry)
            })
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { onDismiss(); onRemove() }) {
                Text(stringResource(R.string.remove_it), color = BentoColors.TextSecondary)
            }
        }
    }
}

/** Does what the fix button of [problem] promises. */
fun Context.runFix(target: LaunchTarget, problem: TargetProblem, onChange: () -> Unit, onRetry: () -> Unit) {
    fun open(intent: Intent) = safeStartActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    when (problem.fix) {
        TargetFix.GET_APP -> problem.packageName?.let { openStorePage(it, isPlayStoreAvailable()) }
        TargetFix.APP_INFO -> problem.packageName?.let { open(appDetailsIntent(it)) }
        TargetFix.APP_SETTINGS -> open(Intent(this, SettingsActivity::class.java))
        TargetFix.ABOUT_PHONE -> open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
        TargetFix.FIND_BROWSER -> open(Intent(Intent.ACTION_VIEW, "market://search?q=browser&c=apps".toUri()))
        TargetFix.FIND_VIEWER -> {
            val type = (target as? LaunchTarget.File)?.extension.orEmpty().lowercase()
            open(playStoreSearchIntent("$type viewer".trim()))
        }
        TargetFix.CHANGE -> onChange()
        TargetFix.RETRY -> onRetry()
    }
}

package com.joyal.swyplauncher.ui.settings

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.app.role.RoleManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.widget.SwypLauncherWidgetReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PINNED_SHORTCUT_ID = "swyp_launcher_pinned"

@Composable
fun LaunchOptionsCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    offsetX: Float = 0f
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                translationX = offsetX
                transformOrigin = TransformOrigin(1f, 0.5f)
                cameraDistance = 12f * density
            }
            .height(192.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        BentoColors.CardBackground.copy(alpha = 0.6f),
                        BentoColors.CardBackground
                    )
                )
            )
            .border(
                width = 1.dp,
                color = BentoColors.BorderLight,
                shape = RoundedCornerShape(24.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures { onClick() }
            }
            .padding(24.dp)
    ) {
        LaunchOptionsCardContent()
    }
}

@Composable
fun LaunchOptionsCardContent() {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.RocketLaunch,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = BentoColors.AccentGreen
            )
            Text(
                text = stringResource(R.string.launch_options_card),
                color = BentoColors.TextLabel,
                style = BentoTypography.labelLarge
            )
        }

        Spacer(Modifier.weight(1f))

        Text(
            text = stringResource(R.string.access_assistant),
            color = BentoColors.TextSecondary,
            style = BentoTypography.bodyMedium
        )
    }
}

/** Which of the ways to open Swyp are already set up. */
internal data class ActiveLaunchOptions(
    val assistant: Boolean = false,
    val widget: Boolean = false,
    val shortcut: Boolean = false,
    val quickSettingsTile: Boolean = false
)

@Composable
fun LaunchOptionsDialogContent(
    openFromAppIcon: Boolean,
    onOpenFromAppIconChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var active by remember { mutableStateOf(ActiveLaunchOptions()) }

    // Re-read on every resume: the options are set up in system screens and dialogs
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            active = withContext(Dispatchers.IO) { readActiveLaunchOptions(context) }
        }
    }

    // Short screens get tighter tiles, so that everything still fits without scrolling
    val compact = LocalConfiguration.current.screenHeightDp < 780
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier.padding(
            start = if (compact) 12.dp else 18.dp,
            end = if (compact) 12.dp else 18.dp,
            top = if (compact) 20.dp else 28.dp,
            bottom = if (compact) 6.dp else 14.dp
        )
    ) {
        Text(
            stringResource(R.string.launch_options_popup_title),
            style = MaterialTheme.typography.titleLarge,
            color = BentoColors.TextPrimary,
            modifier = Modifier.padding(
                start = 8.dp,
                end = 8.dp,
                bottom = if (compact) 12.dp else 20.dp
            )
        )

        // Only the tiles scroll if they don't fit (tiny screens, landscape, large font): the title
        // and the close button stay in view
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(24.dp))
                .fadingScrollEdges(scrollState)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            AssistantOptionTile(
                label = stringResource(R.string.default_digital_assistant),
                isOn = active.assistant,
                compact = compact,
                onClick = {
                    val intent = Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                }
            )

            LaunchOptionTileRow {
                // The app icon opens the assistant instead of settings; tapping again undoes it
                LaunchOptionTile(
                    label = stringResource(R.string.launch_from_app_icon),
                    isOn = openFromAppIcon,
                    compact = compact,
                    onClick = { onOpenFromAppIconChange(!openFromAppIcon) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { AppIconPicture() }
                LaunchOptionTile(
                    label = stringResource(R.string.add_home_screen_widget),
                    isOn = active.widget,
                    compact = compact,
                    onClick = { requestPinWidget(context) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { WidgetPicture() }
            }

            LaunchOptionTileRow {
                LaunchOptionTile(
                    label = stringResource(R.string.quick_settings_tile),
                    isOn = active.quickSettingsTile,
                    compact = compact,
                    onClick = {
                        requestAddTile(context) { active = active.copy(quickSettingsTile = true) }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { QuickSettingsPicture() }
                LaunchOptionTile(
                    label = stringResource(R.string.add_shortcut_home),
                    isOn = active.shortcut,
                    compact = compact,
                    onClick = { requestPinShortcut(context) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { ShortcutPicture() }
            }
        }

        androidx.compose.material3.TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.End)
                .padding(top = if (compact) 2.dp else 10.dp)
        ) {
            Text(stringResource(R.string.close))
        }
    }
}

/** Fades content out at an edge it continues past, rather than cutting it off there. */
private fun Modifier.fadingScrollEdges(state: ScrollState) = this
    .graphicsLayer {
        // The fade erases from the content's own layer; not needed while everything fits
        compositingStrategy = if (state.canScrollForward || state.canScrollBackward) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
    .drawWithContent {
        drawContent()
        val edge = 40.dp.toPx()
        if (state.canScrollForward) {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Black, Color.Transparent),
                    startY = size.height - edge,
                    endY = size.height
                ),
                blendMode = BlendMode.DstIn
            )
        }
        if (state.canScrollBackward) {
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = edge),
                blendMode = BlendMode.DstIn
            )
        }
    }

/** Two tiles side by side, both as tall as the taller one. */
@Composable
private fun LaunchOptionTileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

internal fun readActiveLaunchOptions(context: Context) = ActiveLaunchOptions(
    assistant = checkIsDefaultAssistant(context),
    widget = runCatching {
        AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, SwypLauncherWidgetReceiver::class.java))
            .isNotEmpty()
    }.getOrDefault(false),
    shortcut = runCatching {
        context.getSystemService(ShortcutManager::class.java)
            .pinnedShortcuts.any { it.id == PINNED_SHORTCUT_ID }
    }.getOrDefault(false),
    quickSettingsTile = context.getSharedPreferences("swyplauncher_prefs", Context.MODE_PRIVATE)
        .getBoolean("qs_tile_added", false)
)

private fun checkIsDefaultAssistant(context: Context): Boolean {
    return try {
        val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
        roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    } catch (e: Exception) {
        false
    }
}

internal fun requestPinWidget(context: Context) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val widgetProvider = ComponentName(context, SwypLauncherWidgetReceiver::class.java)
    if (appWidgetManager.isRequestPinAppWidgetSupported) {
        appWidgetManager.requestPinAppWidget(widgetProvider, null, null)
    }
}

internal fun requestPinShortcut(context: Context) {
    val shortcutManager = context.getSystemService(ShortcutManager::class.java) ?: return
    if (!shortcutManager.isRequestPinShortcutSupported) return

    val intent = Intent(context, com.joyal.swyplauncher.ui.AssistActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    val shortcutInfo = ShortcutInfo.Builder(context, PINNED_SHORTCUT_ID)
        .setShortLabel(context.getString(R.string.app_name))
        .setLongLabel(context.getString(R.string.app_name))
        .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()

    shortcutManager.requestPinShortcut(shortcutInfo, null)
}

internal fun requestAddTile(context: Context, onAdded: () -> Unit) {
    val statusBarManager = context.getSystemService(StatusBarManager::class.java)
    statusBarManager?.requestAddTileService(
        ComponentName(context, com.joyal.swyplauncher.service.SwypLauncherTileService::class.java),
        context.getString(R.string.swyp_launcher_tile_label),
        android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_quick_tile),
        context.mainExecutor
    ) { result ->
        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
            result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
        ) {
            context.getSharedPreferences("swyplauncher_prefs", Context.MODE_PRIVATE)
                .edit { putBoolean("qs_tile_added", true) }
            onAdded()
        }
    }
}

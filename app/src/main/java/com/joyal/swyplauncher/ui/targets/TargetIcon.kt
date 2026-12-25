package com.joyal.swyplauncher.ui.targets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.joyal.swyplauncher.domain.model.AppInfo
import com.joyal.swyplauncher.domain.model.ContactAction
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.ShortcutIcon
import com.joyal.swyplauncher.ui.components.ShortcutIconGlyph
import com.joyal.swyplauncher.ui.theme.BentoColors
import com.joyal.swyplauncher.ui.util.AppIconFetcher
import com.joyal.swyplauncher.util.LinkParser

private val PlateColor = BentoColors.CardBackgroundLight

// Behind a contact's initials; quiet enough to sit next to real app icons
private val ContactPlates = listOf(
    Color(0xFF1F4D44), Color(0xFF3B3A6B), Color(0xFF5A3550), Color(0xFF5B4426), Color(0xFF27506B)
)

/**
 * The icon of anything a magic word or gesture opens, in the shape of the launcher's app icons
 * ([cornerRadiusPercent]: 0 = square, 1 = circle). [hasProblem] dims it and marks it for fixing.
 * [isStacked]: the next icon covers its end, so it has no badge for the kind of link or contact.
 */
@Composable
fun TargetIcon(
    target: LaunchTarget,
    size: Dp,
    cornerRadiusPercent: Float,
    modifier: Modifier = Modifier,
    hasProblem: Boolean = false,
    isStacked: Boolean = false
) {
    val shape = RoundedCornerShape(size / 2 * cornerRadiusPercent)
    Box(modifier = modifier.size(size)) {
        Box(Modifier.alpha(if (hasProblem) 0.4f else 1f)) {
            when (target) {
                is LaunchTarget.App -> AppTargetIcon(target, size, shape)
                is LaunchTarget.Shortcut -> ShortcutTargetIcon(target, size, shape)
                is LaunchTarget.Link -> LinkTargetIcon(target, size, shape)
                is LaunchTarget.Settings -> GlyphPlate(settingsScreenIcon(target.id), size, shape)
                is LaunchTarget.Contact -> LetterPlate(
                    initialsOf(target.name), size, shape, ContactPlates[Math.floorMod(target.name.hashCode(), ContactPlates.size)]
                )
                is LaunchTarget.File -> FilePlate(target.extension, size, shape)
                is LaunchTarget.Unknown -> GlyphPlate(Icons.Rounded.QuestionMark, size, shape, Color.White.copy(alpha = 0.5f))
            }
        }
        // In a stack the next icon covers the end
        val badge = Modifier.align(if (isStacked) Alignment.BottomStart else Alignment.BottomEnd)
            .offset(x = size * if (isStacked) -0.07f else 0.07f, y = size * 0.07f)
        when {
            hasProblem -> Badge(Icons.Rounded.PriorityHigh, size, badge, Color.Black, BentoColors.Attention)
            isStacked -> Unit
            target is LaunchTarget.Link -> Badge(Icons.Rounded.Link, size, badge)
            target is LaunchTarget.Contact -> ContactBadge(target.action, size, badge)
        }
    }
}

@Composable
private fun AppTargetIcon(target: LaunchTarget.App, size: Dp, shape: Shape) {
    val loader = LocalTargetLoader.current
    // Null while looking, so an installed app never flashes the plate of a missing one
    val found by produceState<Result<AppInfo?>?>(null, target.id, loader) {
        value = Result.success(loader?.findApp(target))
    }
    val app = found?.getOrNull()
    when {
        app != null -> AppImage(app, size, shape)
        found == null -> Plate(size, shape, Color.White.copy(alpha = 0.06f))
        target.label.isNotBlank() -> LetterPlate(target.label.take(1).uppercase(), size, shape)
        else -> GlyphPlate(Icons.Rounded.Android, size, shape, Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun AppImage(app: AppInfo, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val iconKey = AppIconFetcher.memoryCacheKey(app)
    val request = remember(app, context, iconKey) {
        ImageRequest.Builder(context).data(app).size(168).memoryCacheKey(iconKey).build()
    }
    AsyncImage(model = request, contentDescription = null, modifier = modifier.size(size).clip(shape))
}

@Composable
private fun ShortcutTargetIcon(target: LaunchTarget.Shortcut, size: Dp, shape: Shape) {
    val loader = LocalTargetLoader.current
    val icon by produceState<ShortcutIcon?>(null, target.id, loader) { value = loader?.shortcutIcon(target) }
    ShortcutIconGlyph(
        bitmap = icon?.bitmap?.asImageBitmap(),
        isDark = icon?.isDark == true,
        contentDescription = null,
        shape = shape,
        size = size,
        darkInsetSize = size * 0.78f
    )
}

@Composable
private fun LinkTargetIcon(target: LaunchTarget.Link, size: Dp, shape: Shape) {
    val loader = LocalTargetLoader.current
    val app by produceState<AppInfo?>(null, target.handlerPackage, loader) {
        value = target.handlerPackage?.let { loader?.findApp(it) }
    }
    val handler = app
    if (handler != null) {
        AppImage(handler, size, shape)
    } else {
        val letter = LinkParser.hostOf(target.uri).removePrefix("www.").ifEmpty { target.name }.take(1).uppercase()
        LetterPlate(letter, size, shape)
    }
}

/** The app of a messenger; null for the ways that open whatever app the phone uses for them. */
@Composable
private fun rememberMessenger(action: ContactAction): AppInfo? {
    val loader = LocalTargetLoader.current
    val app by produceState<AppInfo?>(null, action, loader) {
        value = action.packages.firstNotNullOfOrNull { loader?.findApp(it) }
    }
    return app
}

private val ContactAction.glyph: ImageVector
    get() = if (this == ContactAction.CALL) Icons.Rounded.Call else Icons.AutoMirrored.Rounded.Chat

/** A way to reach someone, on its own. */
@Composable
internal fun ContactActionIcon(action: ContactAction, size: Dp, cornerRadiusPercent: Float) {
    val shape = RoundedCornerShape(size / 2 * cornerRadiusPercent)
    val messenger = rememberMessenger(action)
    if (messenger != null) AppImage(messenger, size, shape) else GlyphPlate(action.glyph, size, shape)
}

@Composable
private fun ContactBadge(action: ContactAction, size: Dp, modifier: Modifier) {
    val messenger = rememberMessenger(action)
    if (messenger != null) {
        val badgeSize = size * 0.4f
        Box(modifier.background(Color.Black, CircleShape).padding(1.5.dp)) {
            AppImage(messenger, badgeSize - 3.dp, CircleShape)
        }
    } else {
        Badge(action.glyph, size, modifier)
    }
}

@Composable
private fun Badge(
    icon: ImageVector,
    iconSize: Dp,
    modifier: Modifier,
    tint: Color = BentoColors.AccentGreenLight,
    background: Color = BentoColors.SliderTrack
) {
    val size = iconSize * 0.4f
    Box(
        // The black ring keeps it readable on any icon
        modifier = modifier.size(size).background(Color.Black, CircleShape).padding(1.5.dp)
            .background(background, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.62f))
    }
}

@Composable
private fun Plate(size: Dp, shape: Shape, color: Color = PlateColor, content: @Composable () -> Unit = {}) {
    Box(Modifier.size(size).clip(shape).background(color), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun GlyphPlate(icon: ImageVector, size: Dp, shape: Shape, tint: Color = BentoColors.AccentGreenLight) {
    Plate(size, shape) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.46f)) }
}

@Composable
internal fun LetterPlate(letters: String, size: Dp, shape: Shape, color: Color = PlateColor) {
    Plate(size, shape, color) { PlateText(letters, size * 0.36f, Color.White) }
}

/** Sized by the plate, not by the font scale: it is part of the picture. */
@Composable
private fun PlateText(text: String, size: Dp, color: Color) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(text, color = color, fontSize = fontSize, lineHeight = fontSize, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
}

/** A sheet of paper with a folded corner, with the file's type on it. */
@Composable
private fun FilePlate(extension: String, size: Dp, shape: Shape) {
    Plate(size, shape) {
        Box(Modifier.size(width = size * 0.5f, height = size * 0.62f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val w = this.size.width
                val h = this.size.height
                val fold = w * 0.32f
                val r = w * 0.1f
                drawPath(Path().apply {
                    moveTo(r, 0f); lineTo(w - fold, 0f); lineTo(w, fold); lineTo(w, h - r)
                    quadraticTo(w, h, w - r, h); lineTo(r, h); quadraticTo(0f, h, 0f, h - r)
                    lineTo(0f, r); quadraticTo(0f, 0f, r, 0f); close()
                }, Color(0xFFE4E4E7))
                drawPath(Path().apply {
                    moveTo(w - fold, 0f); lineTo(w - fold, fold); lineTo(w, fold); close()
                }, Color(0xFFA1A1AA))
            }
            if (extension.isNotEmpty()) {
                Box(Modifier.padding(top = size * 0.12f)) {
                    PlateText(extension, size * if (extension.length > 4) 0.12f else 0.15f, Color(0xFF18181B))
                }
            }
        }
    }
}

private fun initialsOf(name: String): String {
    val words = name.split(' ').filter { it.firstOrNull()?.isLetter() == true }
    val letters = if (words.size > 1) listOf(words.first(), words.last()) else words
    // By code point: a letter can be more than one Char
    return letters.joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase().ifEmpty { "#" }
}

/** Stands for "a file" where there is none yet to show the type of. */
val FileKindIcon: ImageVector get() = Icons.AutoMirrored.Rounded.InsertDriveFile

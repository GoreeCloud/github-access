package com.goreecloud.githubaccess

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val Pill = RoundedCornerShape(50)

@Composable
internal fun Glyph(id: Int, label: String? = null, tint: Color = LocalContentColor.current, modifier: Modifier = Modifier.size(24.dp)) =
    Icon(androidx.compose.ui.res.painterResource(id), contentDescription = label, tint = tint, modifier = modifier)

@Composable
internal fun RoundButton(icon: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val b = LocalBlue.current
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = b.chip, contentColor = b.onTop, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Glyph(icon, label, modifier = Modifier.size(21.dp)) }
    }
}

@Composable
internal fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 54.dp), enabled, shape = Pill, contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)) {
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }

@Composable
internal fun QuietButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color? = null, onClick: () -> Unit) {
    val b = LocalBlue.current
    Button(
        onClick, modifier.heightIn(min = 54.dp), enabled, shape = Pill, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = b.quietAction, contentColor = color ?: b.onQuietAction),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** The person's picture at the top right. It opens the profile and settings. Not provided on pages without an account. */
internal class ProfileButton(val photo: android.graphics.Bitmap?, val login: String, val open: () -> Unit)
internal val LocalProfile = androidx.compose.runtime.compositionLocalOf<ProfileButton?> { null }

/** A picture is much brighter than the see-through button beside it, so at 44 dp it looked bigger. At 40 dp both look the same size. The touch area stays 48 dp. */
@Composable
internal fun ProfilePicture() {
    val profile = LocalProfile.current ?: return
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = "Open settings", role = Role.Button, onClick = profile.open).semantics { contentDescription = "Your profile and settings" }, Alignment.Center) { Avatar(profile.photo, profile.login, Modifier.size(40.dp)) }
}

/** Product name and actions, then what the screen says. */
@Composable
internal fun TopArea(title: String, subtitle: String?, actions: @Composable RowScope.() -> Unit = {}) {
    val b = LocalBlue.current
    Column(Modifier.fillMaxWidth().background(b.top).statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            AppMark(32.dp)
            Text("GitHub Access", Modifier.weight(1f), color = b.onTop, style = MaterialTheme.typography.titleSmall)
            actions()
            ProfilePicture()
        }
        Spacer(Modifier.height(20.dp))
        Text(title, Modifier.semantics { heading() }, color = b.onTop, style = MaterialTheme.typography.headlineLarge)
        if (subtitle != null) Text(subtitle, Modifier.padding(top = 4.dp), color = b.softTop, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One entry on the line that runs through the lists. */
@Composable
internal fun LineRow(mark: Mark, title: String, note: String, spoken: String, first: Boolean, last: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val b = LocalBlue.current
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(horizontal = 20.dp)
            .drawBehind {
                val x = 16.dp.toPx()
                val middle = 28.dp.toPx()
                drawLine(b.rail, Offset(x, if (first) middle else 0f), Offset(x, if (last) middle else size.height), 4.dp.toPx(), StrokeCap.Round)
            }
            .padding(vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$spoken. $title. $note" },
        Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(32.dp), Alignment.Center) { MarkGlyph(mark, b.ground) }
        Column(Modifier.weight(1f).padding(top = 4.dp)) {
            Text(title, color = b.text, style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Text(note, Modifier.padding(top = 2.dp), color = b.muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp).semantics { heading() }, color = LocalBlue.current.text, style = MaterialTheme.typography.titleSmall)

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), color = LocalBlue.current.muted, style = MaterialTheme.typography.bodyMedium)

/** A short message inside a page that otherwise has something to show. */
@Composable
internal fun Notice(text: String, good: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    val b = LocalBlue.current
    Row(Modifier.fillMaxWidth().background(b.bar).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (good) MarkGlyph(Mark.PASSED, b.bar, 22.dp) else Glyph(R.drawable.gc_alert, tint = b.text, modifier = Modifier.size(22.dp))
        Text(text, Modifier.weight(1f), color = b.text, style = MaterialTheme.typography.bodyMedium)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

/** Keeps the color behind the phone's white clock when the page scrolls under it. */
@Composable
internal fun Modifier.clockBand(color: Color, shown: () -> Boolean = { true }): Modifier {
    val high = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    return drawWithContent {
        drawContent()
        if (shown()) drawRect(color, size = Size(size.width, high))
    }
}

/** A whole screen for one situation: quiet, offline, or not allowed. */
@Composable
internal fun StateScreen(badge: Badge, title: String, text: String, action: String, onAction: () -> Unit, second: String? = null, onSecond: () -> Unit = {}, note: String? = null, bottom: PaddingValues) {
    val b = LocalBlue.current
    val quiet = badge == Badge.CHECK
    val ground = if (quiet) Navy else b.stateGround
    val strong = if (quiet) Color.White else b.text
    val soft = if (quiet) Color(0xFFDBEAFE) else b.stateText
    Column(Modifier.fillMaxSize().background(ground).verticalScroll(rememberScrollState()).padding(bottom = bottom.calculateBottomPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
        PassArt(400, 150, ground, badge)
        Text(title, Modifier.padding(horizontal = 28.dp).semantics { heading() }, color = strong, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(text, Modifier.padding(horizontal = 40.dp, vertical = 10.dp).widthIn(max = 340.dp), color = soft, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        if (quiet) {
            Button(onAction, Modifier.heightIn(min = 54.dp), shape = Pill, contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDBEAFE), contentColor = Color(0xFF14286B))) {
                Text(action, style = MaterialTheme.typography.labelLarge)
            }
        } else MainButton(action, onClick = onAction)
        if (second != null) TextButton(onSecond, Modifier.padding(top = 6.dp).heightIn(min = 48.dp)) { Text(second, color = if (quiet) Color.White else b.link, style = MaterialTheme.typography.labelLarge) }
        if (note != null) Text(note, Modifier.padding(horizontal = 40.dp, vertical = 8.dp), color = soft, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
    }
}

internal data class Place(val id: String, val label: String, val icon: Int)
internal val places = listOf(
    Place("Home", "Home", R.drawable.gc_home), Place("Repos", "Repos", R.drawable.gc_repo), Place("Activity", "Activity", R.drawable.gc_pulse),
    Place("Inbox", "Inbox", R.drawable.gc_inbox), Place("Settings", "Settings", R.drawable.gc_sliders),
)

/** Floating and rounded, as the navigation standard asks, in the approved colors. */
@Composable
internal fun BottomBar(selected: String, onSelect: (String) -> Unit) {
    val b = LocalBlue.current
    // Five labels share one line, so they stop growing at 130 percent. Everything else follows the phone's text size.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), Alignment.Center) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().shadow(6.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(if (b.dark) b.quietAction else b.bar).padding(6.dp).selectableGroup()) {
            for (place in places) {
                val on = place.id == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.Tab) { if (!on) onSelect(place.id) }.heightIn(min = 54.dp).padding(vertical = 6.dp),
                    Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    val tint = if (on) b.link else b.muted
                    Glyph(place.icon, tint = tint)
                    Text(place.label, color = tint, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight(if (on) 700 else 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    }
}

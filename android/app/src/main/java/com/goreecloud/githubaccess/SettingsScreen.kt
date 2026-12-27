package com.goreecloud.githubaccess

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

internal data class SettingsView(
    val login: String,
    val photo: Bitmap?,
    val ownPhoto: Boolean,
    val photoBusy: Boolean,
    val photoError: String,
    val appearance: String,
    val blockScreenshots: Boolean,
    val changesAllowed: Boolean,
    val busy: Boolean,
    val version: String,
    /** The name of the GoreeCloud account, only for showing it. */
    val account: String? = null,
)

internal interface SettingsActions {
    fun choosePhoto()
    fun useGitHubPhoto()
    fun appearance(mode: String)
    fun blockScreenshots(on: Boolean)
    fun allowChanges(on: Boolean)
    fun report()
    fun token()
    fun disconnect()
    fun signOut()
}

@Composable
internal fun SettingsScreen(view: SettingsView, act: SettingsActions, bottom: PaddingValues) {
    val b = LocalBlue.current
    LazyColumn(Modifier.fillMaxSize().background(b.ground).clockBand(b.top), contentPadding = bottom) {
        item { TopArea("Settings", if (view.login.isBlank()) "Not connected" else "Connected as " + view.login) }
        item {
            Heading("Profile")
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Avatar(view.photo, view.login, Modifier.size(68.dp))
                Column(Modifier.weight(1f)) {
                    Text(view.login.ifBlank { "No account" }, color = b.text, style = MaterialTheme.typography.titleLarge)
                    Text(if (view.ownPhoto) "Your own picture, kept on this phone" else "Picture from GitHub", color = b.muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Note(if (view.account == null) "Signed in with Identity" else "Signed in with Identity as " + view.account)
            if (view.photoError.isNotBlank()) Note(view.photoError)
            SettingLink(R.drawable.gc_edit, "Change picture", null, !view.photoBusy && view.login.isNotBlank(), act::choosePhoto)
            SettingLink(R.drawable.gc_sync, if (view.ownPhoto) "Use the GitHub picture" else "Refresh the GitHub picture", null, !view.photoBusy && view.login.isNotBlank(), act::useGitHubPhoto)
            Line()
        }
        item {
            Heading("Look")
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                Choice("Light", view.appearance == "light") { act.appearance("light") }
                Choice("Dark", view.appearance == "dark") { act.appearance("dark") }
            }
            Line()
        }
        item {
            Heading("Privacy")
            SettingRow(R.drawable.gc_shield, "Block screenshots", "Also blocks screen recording and sharing. The token page is always blocked.", view.blockScreenshots, change = act::blockScreenshots)
            if (view.login.isNotBlank()) SettingLink(R.drawable.gc_lock, "What your token can do", "It is encrypted and stays on this phone.", open = act::token) else Note("Your GitHub token is encrypted and stays on this phone.")
            Line()
        }
        item {
            Heading("Repositories")
            SettingRow(R.drawable.gc_repo, "Allow changes", if (view.changesAllowed) "You can change things on GitHub, if your token and GitHub let you." else "Read only. Nothing on GitHub can be changed from here.", view.changesAllowed, view.login.isNotBlank() && !view.busy, act::allowChanges)
            Line()
        }
        item {
            Heading("Support")
            SettingLink(R.drawable.gc_external, "Report a problem", "Opens a public page on GitHub in your browser. Leave out private details.", open = act::report)
            Note("GitHub Access " + view.version.ifBlank { "(version unknown)" })
            if (view.login.isNotBlank()) QuietButton("Disconnect GitHub", Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp), !view.busy, MaterialTheme.colorScheme.error, act::disconnect)
            QuietButton("Sign out", Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp), !view.busy, onClick = act::signOut)
        }
    }
}

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color = LocalBlue.current.divider)

@Composable
internal fun Avatar(photo: Bitmap?, login: String, modifier: Modifier) {
    val b = LocalBlue.current
    Surface(modifier, CircleShape, b.quietAction, b.onQuietAction) {
        Box(contentAlignment = Alignment.Center) {
            if (photo != null) Image(photo.asImageBitmap(), null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            else Text(login.take(1).uppercase().ifEmpty { "G" }, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

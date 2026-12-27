package com.goreecloud.githubaccess

import java.net.URI
import androidx.browser.customtabs.CustomTabsIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Home answers "what needs me now", so an answer older than this is read again when the app comes back. */
internal const val STALE_AFTER_MS = 10 * 60 * 1000L
internal fun isStale(leftAt: Long, now: Long) = leftAt > 0 && now - leftAt >= STALE_AFTER_MS

class MainActivity : ComponentActivity() {
    private var returns by mutableIntStateOf(0)
    private var leftAt = 0L

    /** What the browser brought back. Only the sign-in that this app began can use it, and only once. */
    private var answer by mutableStateOf<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == SIGNED_IN) answer = intent.data
    }

    companion object {
        const val SIGNED_IN = "com.goreecloud.githubaccess.SIGNED_IN"
    }

    override fun onStart() {
        super.onStart()
        if (isStale(leftAt, SystemClock.elapsedRealtime())) returns++
    }

    override fun onStop() {
        leftAt = SystemClock.elapsedRealtime()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setCaptureProtection(window, true)
        if (savedInstanceState == null && intent.action == SIGNED_IN) answer = intent.data
        val look = getSharedPreferences("appearance", MODE_PRIVATE)
        val privacy = getSharedPreferences("privacy", MODE_PRIVATE)
        setContent {
            var appearance by remember { mutableStateOf(normalizedAppearance(look.getString("mode", null))) }
            var paleTop by remember { mutableStateOf(false) }
            // Read here, not only inside the effect, or a change would not reach the bars.
            val dark = appearance == "dark"
            val pale = paleTop
            SideEffect { styleBars(dark, pale) }
            BlueTheme(appearance) {
                GitHubAccess(
                    appearance = appearance,
                    changeAppearance = { appearance = normalizedAppearance(it); look.edit().putString("mode", appearance).apply() },
                    blockAll = privacy.getBoolean("protect_all_screens", false),
                    saveBlockAll = { privacy.edit().putBoolean("protect_all_screens", it).apply() },
                    protect = { setCaptureProtection(window, it) },
                    paleTop = { paleTop = it },
                    returns = returns,
                    answer = answer,
                    answered = { answer = null },
                )
            }
        }
    }
}

/** Icons of the status bar follow what is behind them, not only the chosen look. */
internal fun ComponentActivity.styleBars(dark: Boolean, paleTop: Boolean) {
    val clear = AndroidColor.TRANSPARENT
    enableEdgeToEdge(
        statusBarStyle = if (paleTop && !dark) SystemBarStyle.light(clear, AndroidColor.BLACK) else SystemBarStyle.dark(clear),
        navigationBarStyle = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, AndroidColor.BLACK),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GitHubAccess(appearance: String, changeAppearance: (String) -> Unit, blockAll: Boolean, saveBlockAll: (Boolean) -> Unit, protect: (Boolean) -> Unit, paleTop: (Boolean) -> Unit, returns: Int, answer: Uri?, answered: () -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val people = remember { IdentityStore(context) }
    val identity = remember { IdentityClient(URI(context.packageName + ":/signed-in"), System::currentTimeMillis) }
    val access = remember { Access(people, identity::renew, System::currentTimeMillis) }
    /** The person who is signed in with GoreeCloud Identity. Without one, nothing else opens. */
    var grant by remember { mutableStateOf<Grant?>(null) }
    var grantRead by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var address by remember { mutableStateOf("") }
    val store = remember(grant?.place) { grant?.let { tokenStore(context, it) } }
    val photoStore = remember { ProfilePhotoStore(context) }
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }

    var token by remember { mutableStateOf("") }
    var restored by remember { mutableStateOf(false) }
    var screenshotsBlocked by remember { mutableStateOf(blockAll) }
    var draft by remember { mutableStateOf("") }
    var login by remember { mutableStateOf("") }
    var accountId by remember { mutableLongStateOf(0) }
    var avatarUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    /** True for a token that was just typed and that GitHub has not accepted yet. */
    var typed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }

    var repos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var needs by remember { mutableStateOf<NeedsYou?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var events by remember { mutableStateOf<List<JSONObject>?>(null) }
    var inbox by remember { mutableStateOf<List<JSONObject>?>(null) }
    var inboxStatus by remember { mutableStateOf("Not loaded") }
    var totals by remember { mutableStateOf<String?>(null) }
    var browserMissing by remember { mutableStateOf(false) }

    var tab by rememberSaveable { mutableStateOf("Home") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var byName by rememberSaveable { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchRetry by remember { mutableIntStateOf(0) }
    var focusSearch by remember { mutableStateOf(false) }

    var selected by remember { mutableStateOf<JSONObject?>(null) }
    var repoTab by remember { mutableStateOf(repoTabs.first()) }
    var codeOpen by remember { mutableStateOf(false) }
    var changesAllowed by remember { mutableStateOf(true) }
    /** A pull request, an issue or a run that is open on top of everything else. */
    var item by remember { mutableStateOf<Item?>(null) }
    var itemRefresh by remember { mutableIntStateOf(0) }
    var itemPage by remember(item) { mutableStateOf<Any?>(null) }
    var itemError by remember(item) { mutableStateOf<String?>(null) }
    var changes by remember(item) { mutableStateOf<List<ChangedFile>?>(null) }
    var changesOpen by remember(item) { mutableStateOf(false) }
    var changesError by remember(item) { mutableStateOf("") }
    var changesRefresh by remember { mutableIntStateOf(0) }
    var doing by remember { mutableStateOf(Doing()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var tokenOpen by remember { mutableStateOf(false) }
    var tokenEnds by remember { mutableStateOf<String?>(null) }
    var may by remember { mutableStateOf<Map<Ability, Boolean>>(emptyMap()) }
    var mayBusy by remember { mutableStateOf(false) }
    var mayError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    var photo by remember(accountId) { mutableStateOf<Bitmap?>(null) }
    var ownPhoto by remember(accountId) { mutableStateOf(false) }
    var photoRefresh by remember { mutableIntStateOf(0) }
    var photoError by remember { mutableStateOf("") }
    var photoBusy by remember { mutableStateOf(false) }
    var pickerAccount by remember { mutableLongStateOf(0) }

    SideEffect { protect(captureProtected(restored, token.isNotBlank() && login.isNotBlank(), screenshotsBlocked)) }

    fun forget(message: String) {
        protect(true)
        token = ""; draft = ""; query = ""; login = ""; accountId = 0; avatarUrl = ""; photoError = ""
        repos = emptyList(); needs = null; progress = 0 to 0; events = null; inbox = null; inboxStatus = "Not loaded"; totals = null
        selected = null; codeOpen = false; creating = false; deleting = false; offline = false; changesAllowed = true; tab = "Home"
        item = null; doing = Doing(); sheet = null; tokenOpen = false; tokenEnds = null; may = emptyMap(); mayError = null
        error = message
    }

    fun openWeb(url: String) {
        browserMissing = false
        val target = Uri.parse(url)
        if (target.scheme != "https" || target.host != "github.com") return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (e: ActivityNotFoundException) {
            browserMissing = true
        } catch (e: SecurityException) {
            browserMissing = true
        }
    }

    LaunchedEffect(Unit) {
        address = withContext(Dispatchers.IO) { people.host }
        grant = withContext(Dispatchers.IO) { people.grant }
        grantRead = true
    }

    LaunchedEffect(answer, grantRead) {
        val back = answer ?: return@LaunchedEffect
        if (!grantRead) return@LaunchedEffect
        answered()
        scope.launch {
            signingIn = true; signInError = null
            try {
                val next = withContext(Dispatchers.IO) {
                    // Forgotten before it is used, so that the same answer cannot be used again.
                    val pending = people.pending ?: return@withContext null
                    people.pending = null
                    identity.finish(pending, URI(back.toString())).also { people.grant = it; people.leftHere = false }
                }
                if (next != null) {
                    if (grant?.place != next.place) { forget(""); restored = false }
                    grant = next
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                signInError = signInWords(e)
            } catch (e: Exception) {
                signInError = "Signing in did not work. Please try again."
            } finally {
                signingIn = false
            }
        }
    }

    // GoreeCloud Identity may have ended the sign-in. Being without a connection does not.
    LaunchedEffect(grant?.place, refresh, returns) {
        if (grant == null) return@LaunchedEffect
        val still = withContext(Dispatchers.IO) { try { access.token() != null } catch (_: IOException) { true } }
        if (!still) { forget(""); grant = null; signInError = "Your sign-in ended. Please sign in again." }
    }

    LaunchedEffect(grantRead, store) {
        if (!grantRead) return@LaunchedEffect
        if (store == null) { restored = true; return@LaunchedEffect }
        try {
            token = withContext(Dispatchers.IO) { loadToken(store, SessionStore(context)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Your saved sign-in could not be opened. Connect again."
        } finally {
            restored = true
        }
    }

    LaunchedEffect(token, refresh, restored, returns) {
        if (token.isBlank() || !restored) return@LaunchedEffect
        busy = true; error = ""
        try {
            val api = GitHubApi(token)
            val user = withContext(Dispatchers.IO) { api.user() }
            typed = false
            tokenEnds = tokenEnd(api.ends)
            try {
                withContext(Dispatchers.IO) { store!!.save(token) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Connected, but your sign-in could not be saved on this phone."
            }
            val list = withContext(Dispatchers.IO) { api.repos() }
            login = user.getString("login"); accountId = user.optLong("id"); avatarUrl = user.optString("avatar_url"); repos = list; offline = false
            val owned = list.filter { it.optJSONObject("owner")?.optString("login") == login && !it.optBoolean("archived") && it.words("default_branch").isNotBlank() }
                .sortedByDescending { it.words("pushed_at") }.map { it.words("full_name") to it.words("default_branch") }
            needs = loadNeeds(api, login, owned) { done, all -> progress = done to all }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when {
                typed -> {
                    // Nothing was saved, so the person stays on the token page.
                    val entered = token
                    typed = false
                    forget(if (e is GitHubHttpException && e.status == 401) "GitHub did not accept this token. Check it and try again." else if (e is IOException) "No connection. Try again when you are back online." else e.message ?: "GitHub could not be reached.")
                    if (e is IOException) draft = entered
                }
                e is GitHubHttpException && e.status == 401 -> try {
                    withContext(Dispatchers.IO) { store!!.clear() }
                    forget("GitHub ended this sign-in. Connect again.")
                } catch (c: CancellationException) {
                    throw c
                } catch (c: Exception) {
                    error = "GitHub ended this sign-in, but it could not be removed from this phone. Disconnect in Settings."
                }
                e is IOException -> { offline = true; error = "No connection. This may be out of date." }
                else -> error = e.message ?: "GitHub could not be reached."
            }
        } finally {
            busy = false
        }
    }

    // Activity and inbox are read when they are opened, so that Home stays quick.
    LaunchedEffect(tab, token, login, refresh) {
        if (login.isBlank()) return@LaunchedEffect
        val api = GitHubApi(token)
        if (tab == "Activity") {
            withContext(Dispatchers.IO) { runCatching { api.events(login) }.getOrNull() }?.let { events = it.sortedByDescending { e -> e.words("created_at") } }
            val issues = withContext(Dispatchers.IO) { runCatching { api.count(login, "issue") }.getOrNull() }
            val names = repos.filter { it.optJSONObject("owner")?.optString("login") == login }.map { it.words("full_name") }
            val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)
            totals = activityTotals(issues, loadWorkflowOverview(names) { api.workflowCount(it, now) })
        }
        if (tab == "Inbox") {
            val found = withContext(Dispatchers.IO) { runCatching { api.notifications() } }
            inbox = found.getOrNull()
            inboxStatus = if (found.isSuccess) "Ready" else notificationAccessStatus((found.exceptionOrNull() as? GitHubHttpException)?.status)
        }
    }

    val openName = selected?.words("full_name")
    var inspection by remember(openName) { mutableStateOf<RepoInspection?>(null) }
    var inspectionFailed by remember(openName) { mutableStateOf(false) }
    LaunchedEffect(openName, token, itemRefresh, item == null) {
        // Read again on the way back from an item, because it may have been closed or merged there.
        if (openName == null || token.isBlank() || item != null && inspection != null) return@LaunchedEffect
        try {
            inspection = withContext(Dispatchers.IO) { GitHubApi(token).inspect(openName) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            inspectionFailed = true
        }
    }

    LaunchedEffect(accountId, avatarUrl, photoRefresh) {
        if (accountId <= 0) return@LaunchedEffect
        val id = accountId
        photoError = ""
        try {
            val local = withContext(Dispatchers.IO) { photoStore.local(id) }
            ownPhoto = local != null
            photo = local ?: withContext(Dispatchers.IO) { photoStore.remote(id, avatarUrl) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            photoError = "The picture could not be loaded. You can choose your own."
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = pickerAccount
        pickerAccount = 0
        if (uri != null && id > 0 && id == accountId) scope.launch {
            photoBusy = true; photoError = ""
            try {
                val image = withContext(Dispatchers.IO) { photoStore.choose(id, uri) }
                if (accountId == id) { photo = image; ownPhoto = true; photoRefresh++ }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                photoError = "That picture did not work. Choose a JPEG, PNG or WebP under 8 MB."
            } finally {
                photoBusy = false
            }
        }
    }

    fun change(action: (GitHubApi) -> Unit) {
        if (!changesAllowed || busy) return
        val api = GitHubApi(token, true)
        scope.launch {
            busy = true; error = ""
            try {
                withContext(Dispatchers.IO) { action(api) }
                creating = false; deleting = false; selected = null
                try {
                    repos = withContext(Dispatchers.IO) { api.repos() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The list no longer matches GitHub, so nothing may be changed from it.
                    repos = emptyList(); needs = null
                    error = "GitHub made the change, but the list did not reload. Try again before you change anything else."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = (e.message ?: "The request failed.") + " Check the repository on GitHub before you try again."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(item, token, itemRefresh) {
        val open = item ?: return@LaunchedEffect
        if (token.isBlank()) return@LaunchedEffect
        val api = GitHubApi(token)
        itemError = null
        try {
            itemPage = withContext(Dispatchers.IO) {
                when (open) {
                    is Item.Pull -> api.pullPage(open.repo, open.number)
                    is Item.Issue -> api.issuePage(open.repo, open.number)
                    is Item.Run -> api.runPage(open.repo, open.run)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            itemError = when { e is GitHubHttpException && e.status == 401 -> { refresh++; "GitHub ended this sign-in." }; e is GitHubHttpException -> "GitHub did not share this. It may be gone, or your token may not allow it."; e is IOException -> "No connection. Try again when you are back online."; else -> "GitHub did not answer as expected." }
        }
    }
    // The end of the log comes from another place and can be long, so the steps do not wait for it.
    val failedJob = (itemPage as? RunPage)?.job
    var lastLines by remember(item, failedJob) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(item, token, failedJob, itemRefresh) {
        val open = item as? Item.Run ?: return@LaunchedEffect
        if (failedJob == null || token.isBlank()) return@LaunchedEffect
        try {
            lastLines = withContext(Dispatchers.IO) { GitHubApi(token).log(open.repo, failedJob) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (lastLines == null) lastLines = emptyList()
        }
    }
    LaunchedEffect(item, token, changesOpen, changesRefresh) {
        val open = item as? Item.Pull ?: return@LaunchedEffect
        if (!changesOpen || token.isBlank()) return@LaunchedEffect
        changesError = ""; changes = null
        try {
            changes = withContext(Dispatchers.IO) { GitHubApi(token).changedFiles(open.repo, open.number) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            changesError = "The changed files could not be read. Try again."
        }
    }

    fun repoFor(name: String) = selected?.takeIf { it.words("full_name").equals(name, true) } ?: repos.find { it.words("full_name").equals(name, true) }

    /** One change on GitHub. The page and Home are read again afterwards, so they show what GitHub says and not what we hope. */
    fun act(ability: Ability, repo: String, done: String, change: (GitHubApi, Long) -> Unit) {
        if (!changesAllowed || doing.busy) return
        val api = GitHubApi(token, true)
        val id = repoFor(repo)?.optLong("id") ?: 0
        doing = Doing(true)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { change(api, id) }
                may = may + (ability to true)
                sheet = null
                doing = Doing(false, done, true)
                itemRefresh++; refresh++
            } catch (e: CancellationException) {
                doing = Doing()
                throw e
            } catch (e: Exception) {
                if (e is GitHubHttpException && allowed(e.status, e.reason) == false) may = may + (ability to false)
                doing = Doing(false, changeError(e, ability))
            }
        }
    }

    fun checkToken() {
        if (mayBusy) return
        val name = repos.filter { it.optJSONObject("owner")?.optString("login") == login && !it.optBoolean("archived") }.maxByOrNull { it.words("pushed_at") }?.words("full_name")
        if (name == null) { mayError = "There is no repository of yours to ask about."; return }
        val changing = changesAllowed
        mayBusy = true; mayError = null
        scope.launch {
            try {
                val api = GitHubApi(token, changing)
                may = may + withContext(Dispatchers.IO) { api.abilities(name, changing) }
                tokenEnds = tokenEnd(api.ends) ?: tokenEnds
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mayError = if (e is IOException) "No connection. Try again when you are back online." else "GitHub did not answer as expected."
            } finally {
                mayBusy = false
            }
        }
    }

    fun openItem(next: Item?) { focus.clearFocus(); doing = Doing(); sheet = null; item = next }

    var leave: () -> Unit = {}
    val actions = object : SettingsActions {
        override fun token() { tokenOpen = true; if (may.isEmpty()) checkToken() }
        override fun choosePhoto() { pickerAccount = accountId; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        override fun useGitHubPhoto() {
            val id = accountId
            if (id <= 0 || photoBusy) return
            scope.launch {
                photoBusy = true; photoError = ""
                try {
                    withContext(Dispatchers.IO) { photoStore.reset(id) }
                    if (accountId == id) { photo = null; ownPhoto = false; photoRefresh++ }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    photoError = "The picture could not be changed. Try again."
                } finally {
                    photoBusy = false
                }
            }
        }
        override fun appearance(mode: String) = changeAppearance(mode)
        override fun blockScreenshots(on: Boolean) { if (on) protect(true); screenshotsBlocked = on; saveBlockAll(on) }
        override fun allowChanges(on: Boolean) { changesAllowed = on }
        override fun report() = openWeb("https://github.com/GoreeCloud/github-access/issues/new")
        override fun signOut() = leave()
        override fun disconnect() {
            if (busy) return
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) { store?.clear() }
                    forget("")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = "Your sign-in could not be removed. Try Disconnect again."
                } finally {
                    busy = false
                }
            }
        }
    }

    fun signIn() {
        if (signingIn) return
        val issuer = issuerOf(BuildConfig.IDENTITY_HOST.ifBlank { address })
        if (issuer == null) { signInError = "That is not an address. It looks like identity.example.org."; return }
        scope.launch {
            signingIn = true; signInError = null
            try {
                val target = withContext(Dispatchers.IO) {
                    val (page, pending) = identity.begin(identity.discover(issuer), people.leftHere)
                    people.pending = pending
                    if (BuildConfig.IDENTITY_HOST.isBlank()) people.host = address.trim()
                    page
                }
                CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).setShowTitle(true).build().launchUrl(context, Uri.parse(target.toString()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ActivityNotFoundException) {
                signInError = "This phone has no browser to sign in with."
            } catch (e: IOException) {
                signInError = signInWords(e)
            } catch (e: Exception) {
                signInError = "Signing in did not work. Please try again."
            } finally {
                signingIn = false
            }
        }
    }

    /** Ends the sign-in here and at Identity. The GitHub connection stays sealed for this person, because it is made only once. */
    fun signOut() {
        val leaving = grant ?: return
        if (busy && login.isNotBlank()) return
        scope.launch {
            try {
                withContext(Dispatchers.IO) { people.grant = null; people.pending = null; people.leftHere = true }
                forget(""); signInError = null; grant = null
                withContext(Dispatchers.IO) { runCatching { identity.revoke(leaving) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Signing out did not work. Please try again."
            }
        }
    }

    leave = ::signOut

    val term = query.trim()
    val searching = login.isNotBlank() && tab == "Repos" && term.isNotEmpty()
    var found by remember(token, login, term, searchRetry, searching) { mutableStateOf<RepositorySearchResult?>(null) }
    var searchError by remember(token, login, term, searchRetry, searching) { mutableStateOf<String?>(null) }
    LaunchedEffect(token, login, term, searchRetry, searching) {
        if (!searching) return@LaunchedEffect
        try {
            repositorySearchPath(login, term)
            delay(650)
            found = withContext(Dispatchers.IO) { GitHubApi(token).searchRepositories(login, term) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GitHubHttpException) {
            searchError = repositorySearchError(e.status)
        } catch (e: IllegalArgumentException) {
            searchError = "Use letters, numbers, spaces, dots, hyphens or underscores."
        } catch (e: Exception) {
            searchError = "GitHub search did not answer. Check your connection and try again."
        }
    }

    fun openRepo(repo: JSONObject, at: String = repoTabs.first()) { focus.clearFocus(); repoTab = at; codeOpen = false; selected = repo }
    fun repoNamed(name: String) = repos.find { it.words("full_name").equals(name, true) }

    val connected = token.isNotBlank() && login.isNotBlank()
    val lost = offline && !connected
    val stateOnHome = tab == "Inbox" && inbox == null && inboxStatus !in listOf("Not loaded", "Ready")
    LaunchedEffect(lost, stateOnHome, connected, selected != null, item != null, tokenOpen) { paleTop((lost && restored) || (connected && stateOnHome && selected == null && item == null && !tokenOpen)) }

    when {
        !restored -> OpeningScreen()
        grant == null -> SignInScreen(if (BuildConfig.IDENTITY_HOST.isBlank()) address else null, signInError, signingIn, { address = it.take(300) }, ::signIn)
        token.isBlank() -> ConnectScreen(draft, error.ifBlank { null }, false, { draft = it.take(4096) }, { typed = true; token = draft.trim(); draft = "" }, { openWeb("https://github.com/settings/tokens") }) { signOut() }
        lost && !busy -> StateScreen(Badge.CROSS, "No connection", "Your sign-in is safe on this phone. Try again when you are back online.", "Try again", { refresh++ }, bottom = WindowInsets.navigationBars.asPaddingValues())
        needs == null && !busy && error.isNotBlank() -> StateScreen(Badge.CROSS, "GitHub did not answer", error, "Try again", { refresh++ }, "Use another token", { actions.disconnect() }, bottom = WindowInsets.navigationBars.asPaddingValues())
        tokenOpen -> {
            BackHandler { tokenOpen = false }
            TokenScreen(tokenEnds, may, mayBusy, changesAllowed, mayError, { tokenOpen = false }, ::checkToken) { doing = Doing(); sheet = "token" }
        }
        item != null -> {
            val open = item!!
            val page = itemPage
            val back = { openItem(null) }
            val canChange = changesAllowed && repoFor(open.repo)?.let { !it.optBoolean("archived") } == true
            if (!changesOpen) BackHandler { back() }
            when {
                changesOpen && page is PullPage -> ChangesScreen(shortName(open.repo) + " #" + page.number, changes, changesError, changes == null && changesError.isEmpty(), { changesOpen = false }) { changesRefresh++ }
                page is PullPage -> PullScreen(page, needs?.checks?.get(pullKey(page.repo, page.number)), if (sheet == null) doing else Doing(doing.busy), canChange, back, { changesOpen = true }, { doing = Doing(); sheet = "merge" }, { doing = Doing(); sheet = "comment" }, { doing = Doing(); sheet = if (it) "open" else "close" }) { openWeb(page.url) }
                page is IssuePage -> IssueScreen(page, if (sheet == null) doing else Doing(doing.busy), canChange, back, { doing = Doing(); sheet = "comment" }, { doing = Doing(); sheet = if (it) "open" else "close" }) { openWeb(page.url) }
                page is RunPage -> RunScreen(page, lastLines, if (sheet == null) doing else Doing(doing.busy), canChange, back, { doing = Doing(); sheet = "again" }) { openWeb(page.url) }
                else -> {
                    val (title, address) = when (open) { is Item.Pull -> "Pull request #${open.number}" to "pull/${open.number}"; is Item.Issue -> "Issue #${open.number}" to "issues/${open.number}"; is Item.Run -> "Check" to "actions/runs/${open.run}" }
                    WaitScreen(title, shortName(open.repo), itemError, back, { itemRefresh++ }) { openWeb("https://github.com/${open.repo}/$address") }
                }
            }
        }
        codeOpen && selected != null -> CodeExplorer(token, selected!!.words("full_name"), selected!!.words("default_branch")) { codeOpen = false }
        selected != null -> {
            val repo = selected!!
            val name = repo.words("full_name")
            val canChange = changesAllowed && !repo.optBoolean("archived")
            BackHandler { doing = Doing(); selected = null }
            RepoScreen(
                repo, inspection, inspectionFailed, needs?.checks.orEmpty(), repoTab, canChange, canChange && repo.optJSONObject("permissions")?.optBoolean("admin") == true, if (sheet == null) doing.message else null,
                { repoTab = it }, { doing = Doing(); selected = null }, { codeOpen = true }, ::openWeb,
                { row -> when { row.run > 0 -> openItem(Item.Run(name, row.run)); row.number > 0 && repoTab == "Issues" -> openItem(Item.Issue(name, row.number)); row.number > 0 -> openItem(Item.Pull(name, row.number)); row.url != null -> openWeb(row.url) } },
                { doing = Doing(); sheet = "stage" }, { doing = Doing(); sheet = "issue" },
            ) { deleting = true }
        }
        else -> {
            BackHandler(tab != "Home") { tab = "Home" }
            Scaffold(containerColor = LocalBlue.current.ground, contentWindowInsets = WindowInsets(0, 0, 0, 0), bottomBar = { BottomBar(tab) { focus.clearFocus(); focusSearch = false; tab = it } }) { padding ->
                val under = PaddingValues(bottom = padding.calculateBottomPadding())
                CompositionLocalProvider(LocalProfile provides if (connected) ProfileButton(photo, login) { tab = "Settings" } else null) { PullToRefreshBox(busy && connected && needs != null, { if (!busy) refresh++ }) { when (tab) {
                    "Home" -> HomeScreen(needs, progress, error.ifBlank { null }, under, { focusSearch = true; tab = "Repos" }, { refresh++ }, { w -> when { w.number != null -> openItem(Item.Pull(w.repo, w.number)); w.run > 0 -> openItem(Item.Run(w.repo, w.run)); else -> openWeb(w.url) } }, { name -> repoNamed(name)?.let { openRepo(it) } }) { tab = "Repos" }
                    "Repos" -> ReposScreen(
                        repos.filter { visibilityMatches(filter, it.optBoolean("private"), it.optBoolean("archived")) }.let { list -> if (byName) list.sortedBy { it.words("name").lowercase() } else list },
                        repos.size, filter, byName, SearchView(query, searching, found, searchError), showRepositoryCreate(tab, connected, changesAllowed, busy) && !searching, focusSearch, under,
                        { query = it.take(100) }, { focus.clearFocus(); searchRetry++ }, { filter = it }, { byName = !byName }, { creating = true }, { openRepo(it) },
                    )
                    "Activity" -> ActivityScreen(events, events == null && !offline, totals, under, { refresh++ }) { e -> itemOf(e)?.let { next -> { openItem(next) } } ?: e.optJSONObject("repo")?.words("name")?.let { repoNamed(it) }?.let { repo -> { openRepo(repo) } } }
                    "Inbox" -> InboxScreen(inbox, inboxStatus, inboxStatus == "Not loaded", browserMissing, under, { refresh++ }, { openWeb("https://github.com/notifications") }) { tab = "Settings" }
                    else -> SettingsScreen(SettingsView(login, photo, ownPhoto, photoBusy, photoError.ifBlank { error }, appearance, screenshotsBlocked, changesAllowed, busy, version, grant?.account), actions, under)
                } } }
            }
        }
    }
    val sheetRepo = item?.repo ?: selected?.words("full_name")
    val hidden = sheetRepo?.let { repoFor(it) }?.optBoolean("private") == true
    val closeSheet = { sheet = null; doing = Doing() }
    val page = itemPage
    when {
        sheet == "token" -> AskSheet("Use another token?", "This disconnects GitHub on this phone. Have the new token ready.", "Disconnect", Doing(busy, error.ifBlank { null }), closeSheet) { actions.disconnect() }
        sheetRepo == null -> Unit
        sheet == "merge" && page is PullPage -> MergeSheet(page, doing, closeSheet) { act(Ability.MERGE, sheetRepo, "Merged into ${page.base}.") { api, id -> api.merge(sheetRepo, id, page) } }
        sheet == "again" && page is RunPage -> AskSheet("Run the failed jobs again?", "GitHub starts them on ${page.branch} in ${shortName(sheetRepo)}. This uses your GitHub minutes.", "Run again", doing, closeSheet) { act(Ability.RERUN, sheetRepo, "GitHub started it again.") { api, id -> api.runAgain(sheetRepo, id, page.run) } }
        sheet == "stage" -> StageSheet(sheetRepo, !hidden, repoFor(sheetRepo)?.let { stageOf(topicsOf(it)) }, doing, closeSheet) { stage ->
            act(Ability.STAGE, sheetRepo, "The stage is now $stage.") { api, id ->
                val topics = org.json.JSONArray(api.setStage(sheetRepo, id, stage))
                scope.launch { selected = selected?.let { JSONObject(it.toString()).put("topics", topics) } }
            }
        }
        sheet == "issue" -> WriteSheet("New issue in ${shortName(sheetRepo)}", !hidden, true, doing, closeSheet) { title, text -> act(Ability.WRITE, sheetRepo, "The issue is open.") { api, id ->
            // GitHub's list needs a moment before it knows a new issue, so the issue itself is opened.
            val number = api.newIssue(sheetRepo, id, title, text)
            scope.launch { openItem(Item.Issue(sheetRepo, number)) }
        } }
        page is PullPage || page is IssuePage -> {
            val number = (page as? PullPage)?.number ?: (page as IssuePage).number
            val kind = if (page is PullPage) "pull request" else "issue"
            when (sheet) {
                "comment" -> WriteSheet("Comment on #$number", !hidden, false, doing, closeSheet) { _, text -> act(Ability.WRITE, sheetRepo, "Your comment is on GitHub.") { api, id -> api.comment(sheetRepo, id, number, text) } }
                "close" -> AskSheet("Close this $kind?", if (page is PullPage) "Nothing is merged. You can open it again later." else "You can open it again later.", "Close it", doing, closeSheet) { act(Ability.WRITE, sheetRepo, "Closed.") { api, id -> api.setOpen(sheetRepo, id, number, false) } }
                "open" -> AskSheet("Open this $kind again?", "It goes back to the open ones.", "Open it", doing, closeSheet) { act(Ability.WRITE, sheetRepo, "Open again.") { api, id -> api.setOpen(sheetRepo, id, number, true) } }
            }
        }
    }
    if (creating) CreateDialog(busy, error, { creating = false }) { name, about, hidden -> change { it.create(name, about, hidden) } }
    if (deleting) selected?.let { repo -> DeleteDialog(repo.words("full_name"), busy, error, { deleting = false }) { typed -> change { it.remove(repo.words("full_name"), typed, repo.optLong("id")) } } }
}

/** Events about one pull request or issue open it. All others open the repository. */
internal fun itemOf(event: JSONObject): Item? {
    val repo = event.optJSONObject("repo")?.words("name").orEmpty()
    val payload = event.optJSONObject("payload")
    val issue = payload?.optJSONObject("issue")
    val number = eventNumber(payload).removePrefix(" #").toIntOrNull() ?: return null
    if (runCatching { repoPath(repo) }.isFailure) return null
    return when {
        event.words("type").startsWith("PullRequest") || issue?.isNull("pull_request") == false -> Item.Pull(repo, number)
        event.words("type").startsWith("Issue") -> Item.Issue(repo, number)
        else -> null
    }
}

internal fun activityTotals(issues: Int?, runs: WorkflowOverview?): String? = listOfNotNull(
    runs?.total?.let { grouped(it) + " workflow runs in 7 days" + if (runs.complete) "" else " (${runs.checked} of ${runs.eligible} repositories)" },
    issues?.let { if (it == 1) "1 open issue" else grouped(it) + " open issues" },
).joinToString(" · ").ifBlank { null }

@Composable
internal fun CreateDialog(busy: Boolean, error: String, close: () -> Unit, create: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(true) }
    val field = RoundedCornerShape(16.dp)
    AlertDialog(
        onDismissRequest = { if (!busy) close() }, shape = RoundedCornerShape(28.dp), title = { Text("New repository", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = field, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                OutlinedTextField(about, { about = it.take(350) }, Modifier.fillMaxWidth(), label = { Text("Description, if you like") }, shape = field)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Choice("Private", hidden) { hidden = true }; Choice("Public", !hidden) { hidden = false } }
                Text(if (hidden) "Only people you allow can see it." else "Everyone on the internet can see it.", style = MaterialTheme.typography.bodyMedium)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button({ create(name, about, hidden) }, enabled = !busy && name.matches(Regex("[A-Za-z0-9_.-]+"))) { Text(if (busy) "Creating…" else "Create") } },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } },
    )
}

@Composable
internal fun DeleteDialog(full: String, busy: Boolean, error: String, close: () -> Unit, delete: (String) -> Unit) {
    var typed by remember(full) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) close() }, shape = RoundedCornerShape(28.dp), title = { Text("Delete this repository?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("This removes $full from GitHub for good, with its code, issues and pull requests. Type its full name to confirm.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text(full) }, singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton({ delete(typed) }, enabled = !busy && typed == full) { Text(if (busy) "Deleting…" else "Delete for good", color = if (!busy && typed == full) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = .5f)) } },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Keep it") } },
    )
}

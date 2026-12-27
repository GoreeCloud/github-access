package com.goreecloud.githubaccess

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException

/** Who is signed in with GoreeCloud Identity. Everything secret is sealed with a key that Android never releases. */
internal class IdentityStore(context: Context) : GrantStore {
    private val prefs = context.applicationContext.getSharedPreferences("identity", Context.MODE_PRIVATE)
    private val signedIn = SessionStore(context, "identity_grant_v1", 32 * 1024)
    private val waiting = SessionStore(context, "identity_pending_v1", 32 * 1024)

    override var grant: Grant?
        get() = open(signedIn, Grant::of)
        set(value) = if (value == null) signedIn.clear() else signedIn.save(value.toJson().toString())

    /** A sign-in that is open in the browser. It also survives when Android closes the app meanwhile. */
    var pending: PendingSignIn?
        get() = open(waiting, PendingSignIn::of)
        set(value) = if (value == null) waiting.clear() else waiting.save(value.toJson().toString())

    /** Somebody signed out on purpose, so the next sign-in asks who it is. */
    var leftHere: Boolean
        get() = prefs.getBoolean("left", false)
        set(value) { check(prefs.edit().putBoolean("left", value).commit()) }

    /** The address of one's own Identity, for an app that was built without one. */
    var host: String
        get() = prefs.getString("host", null).orEmpty()
        set(value) { check(prefs.edit().putString("host", value).commit()) }

    /** Null when there is nothing, or when it can no longer be read. Then the person signs in again. */
    private fun <T> open(store: SessionStore, read: (JSONObject) -> T): T? = try {
        store.load().ifBlank { null }?.let { read(JSONObject(it)) }
    } catch (_: JSONException) {
        null
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** Where one person's GitHub token is kept. */
internal fun tokenStore(context: Context, grant: Grant) = SessionStore(context, "github_" + grant.place)

/** A token from before GoreeCloud Identity belongs to the first person who signs in on this phone. */
internal fun loadToken(own: SessionStore, before: SessionStore): String = own.load().ifBlank {
    before.load().also { if (it.isNotBlank()) { own.save(it); before.clear() } }
}

/** The browser comes back here. Brings the app to the front and closes the browser tab above it. */
class SignInReturnActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java).setAction(MainActivity.SIGNED_IN).setData(intent.data)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}

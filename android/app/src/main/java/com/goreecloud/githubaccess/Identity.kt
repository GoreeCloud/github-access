// Adapted from GoreeCloud Notify, clients/android/.../signin. Copyright GoreeCloud, MIT License.
package com.goreecloud.githubaccess

import com.nimbusds.jose.JOSEException
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.proc.BadJOSEException
import com.nimbusds.oauth2.sdk.AuthorizationCodeGrant
import com.nimbusds.oauth2.sdk.OAuth2Error
import com.nimbusds.oauth2.sdk.ParseException
import com.nimbusds.oauth2.sdk.RefreshTokenGrant
import com.nimbusds.oauth2.sdk.ResponseType
import com.nimbusds.oauth2.sdk.Scope
import com.nimbusds.oauth2.sdk.TokenRequest
import com.nimbusds.oauth2.sdk.TokenRevocationRequest
import com.nimbusds.oauth2.sdk.http.HTTPRequest
import com.nimbusds.oauth2.sdk.http.HTTPResponse
import com.nimbusds.oauth2.sdk.id.ClientID
import com.nimbusds.oauth2.sdk.id.Issuer
import com.nimbusds.oauth2.sdk.id.State
import com.nimbusds.oauth2.sdk.pkce.CodeChallengeMethod
import com.nimbusds.oauth2.sdk.pkce.CodeVerifier
import com.nimbusds.oauth2.sdk.token.RefreshToken
import com.nimbusds.openid.connect.sdk.AuthenticationRequest
import com.nimbusds.openid.connect.sdk.AuthenticationResponseParser
import com.nimbusds.openid.connect.sdk.Nonce
import com.nimbusds.openid.connect.sdk.OIDCTokenResponse
import com.nimbusds.openid.connect.sdk.OIDCTokenResponseParser
import com.nimbusds.openid.connect.sdk.Prompt
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

internal enum class SignInProblem { NotSupported, Cancelled, Expired, Refused }

/** Why signing in did not work. Holds no detail from the server. A lost connection is a plain IOException. */
internal class SignInException(val problem: SignInProblem) : IOException("Sign-in failed: $problem")

/** One Identity issuer, as its own metadata describes it. */
internal data class Identity(val issuer: String, val authorize: String, val token: String, val revoke: String, val keys: String) {
    fun toJson(): JSONObject = JSONObject().put("issuer", issuer).put("authorize", authorize).put("token", token).put("revoke", revoke).put("keys", keys)

    companion object {
        fun of(json: JSONObject) = Identity(json.getString("issuer"), json.getString("authorize"), json.getString("token"), json.getString("revoke"), json.getString("keys"))
    }
}

/** A sign-in that is open in the browser. Works once, for ten minutes. */
internal data class PendingSignIn(val identity: Identity, val state: String, val nonce: String, val verifier: String, val started: Long) {
    override fun toString() = "PendingSignIn(redacted)"

    fun toJson(): JSONObject = JSONObject().put("identity", identity.toJson())
        .put("state", state).put("nonce", nonce).put("verifier", verifier).put("started", started)

    companion object {
        fun of(json: JSONObject) = PendingSignIn(
            Identity.of(json.getJSONObject("identity")),
            json.getString("state"), json.getString("nonce"), json.getString("verifier"), json.getLong("started"),
        )
    }
}

/** What Identity gave this phone. The person is issuer plus subject; the account name is only for display. */
internal data class Grant(val identity: Identity, val subject: String, val account: String?, val accessToken: String, val expires: Long, val refreshToken: String) {
    override fun toString() = "Grant(redacted)"

    /** Names this person's own storage on the phone, without holding the account itself. */
    val place: String get() = MessageDigest.getInstance("SHA-256").digest((identity.issuer + " " + subject).toByteArray()).take(12).joinToString("") { "%02x".format(it) }

    fun toJson(): JSONObject = JSONObject().put("identity", identity.toJson()).put("subject", subject).put("account", account)
        .put("accessToken", accessToken).put("expires", expires).put("refreshToken", refreshToken)

    companion object {
        fun of(json: JSONObject) = Grant(
            Identity.of(json.getJSONObject("identity")), json.getString("subject"), if (json.isNull("account")) null else json.getString("account"),
            json.getString("accessToken"), json.getLong("expires"), json.getString("refreshToken"),
        )
    }
}

/**
 * Signs a person in through GoreeCloud Identity with the phone's own browser: OpenID Connect,
 * authorization code and PKCE (RFC 8252). The app never sees the password. Nimbus does the
 * protocol and signature work. Blocking calls; use from a background thread.
 */
internal class IdentityClient(private val redirect: URI, private val now: () -> Long, private val allowLocalHttp: Boolean = false) {

    /** Reads the settings of the one Identity that this app uses. */
    fun discover(issuer: String): Identity {
        if (!issuer.startsWith("https://") && !allowLocalHttp) throw SignInException(SignInProblem.NotSupported)
        val metadata = fetchJson("$issuer/.well-known/openid-configuration") ?: throw SignInException(SignInProblem.NotSupported)
        if (metadata.optString("issuer") != issuer) throw SignInException(SignInProblem.NotSupported)
        // Every address belongs to this issuer, so a code or token cannot be sent to another one.
        fun endpoint(name: String): String = metadata.optString(name).takeIf { it.startsWith("$issuer/") && !it.contains("..") } ?: throw SignInException(SignInProblem.NotSupported)
        return Identity(issuer, endpoint("authorization_endpoint"), endpoint("token_endpoint"), endpoint("revocation_endpoint"), endpoint("jwks_uri"))
    }

    /** The address to open in the browser, and what is needed to finish afterwards. With ask, Identity
     *  shows its form even if the browser is still signed in, so that someone else can take over. */
    fun begin(identity: Identity, ask: Boolean = false): Pair<URI, PendingSignIn> {
        val state = State()
        val nonce = Nonce()
        val verifier = CodeVerifier()
        val builder = AuthenticationRequest.Builder(ResponseType.CODE, Scope(*SCOPES), CLIENT, redirect).endpointURI(URI(identity.authorize))
            .state(state).nonce(nonce).codeChallenge(verifier, CodeChallengeMethod.S256)
        if (ask) builder.prompt(Prompt(Prompt.Type.LOGIN))
        val request = builder.build()
        return request.toURI() to PendingSignIn(identity, state.value, nonce.value, verifier.value, now())
    }

    /** Finishes with the address that the browser returned. The caller has already forgotten the pending
     *  sign-in, so that one answer works once. */
    fun finish(pending: PendingSignIn, answer: URI): Grant {
        val response = attempt { AuthenticationResponseParser.parse(answer) }
        // Any app can open this address. Only the browser that we sent has the matching state.
        if (response.state == null || response.state != State(pending.state)) throw SignInException(SignInProblem.Expired)
        if (now() - pending.started !in 0..LIFETIME_MS) throw SignInException(SignInProblem.Expired)
        if (response.issuer != null && response.issuer.value != pending.identity.issuer) throw SignInException(SignInProblem.Refused)
        if (!response.indicatesSuccess()) {
            val code = response.toErrorResponse().errorObject?.code
            throw SignInException(if (code == OAuth2Error.ACCESS_DENIED.code) SignInProblem.Cancelled else SignInProblem.Refused)
        }
        val code = response.toSuccessResponse().authorizationCode ?: throw SignInException(SignInProblem.Refused)
        val asked = now()
        val tokens = send(TokenRequest.Builder(URI(pending.identity.token), CLIENT, AuthorizationCodeGrant(code, redirect, CodeVerifier(pending.verifier))).build().toHTTPRequest())
        return attempt {
            val parsed = OIDCTokenResponseParser.parse(tokens)
            if (!parsed.indicatesSuccess()) throw SignInException(SignInProblem.Refused)
            val granted = (parsed.toSuccessResponse() as OIDCTokenResponse).oidcTokens
            val keys = fetchJson(pending.identity.keys) ?: throw SignInException(SignInProblem.Refused)
            val claims = IDTokenValidator(Issuer(pending.identity.issuer), CLIENT, JWSAlgorithm.RS256, JWKSet.parse(keys.toString()))
                .validate(granted.idToken, Nonce(pending.nonce))
            Grant(
                pending.identity, claims.subject.value, claims.getStringClaim("preferred_username")?.take(200),
                granted.accessToken.value, expiry(asked, granted.accessToken.lifetime),
                granted.refreshToken?.value ?: throw SignInException(SignInProblem.Refused),
            )
        }
    }

    /** A fresh access token. Null when Identity has ended this sign-in. */
    fun renew(grant: Grant): Grant? {
        val asked = now()
        val answer = send(TokenRequest.Builder(URI(grant.identity.token), CLIENT, RefreshTokenGrant(RefreshToken(grant.refreshToken))).build().toHTTPRequest())
        // Only a clear refusal ends the sign-in. An outage must not sign anyone out.
        if (answer.statusCode == 400 || answer.statusCode == 401) return null
        if (answer.statusCode != 200) throw IOException("Identity unavailable")
        return attempt {
            val tokens = com.nimbusds.oauth2.sdk.AccessTokenResponse.parse(answer).tokens
            grant.copy(accessToken = tokens.accessToken.value, expires = expiry(asked, tokens.accessToken.lifetime), refreshToken = tokens.refreshToken?.value ?: grant.refreshToken)
        }
    }

    /** Ends this phone's sign-in at Identity (RFC 7009). */
    fun revoke(grant: Grant) {
        val answer = send(TokenRevocationRequest(URI(grant.identity.revoke), CLIENT, RefreshToken(grant.refreshToken)).toHTTPRequest())
        if (answer.statusCode != 200) throw IOException("Identity did not end the sign-in")
    }

    /** Null when there is nothing of that kind. Never follows a redirect and never reads without end. */
    private fun fetchJson(address: String): JSONObject? {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode in 500..599) throw IOException("Identity unavailable")
            if (connection.responseCode != 200) return null
            val text = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val part = ByteArray(8192)
                while (true) {
                    val read = input.read(part)
                    if (read < 0) break
                    out.write(part, 0, read)
                    if (out.size() > 1024 * 1024) return null
                }
                out.toString("UTF-8")
            }
            return try { JSONObject(text) } catch (_: org.json.JSONException) { null }
        } finally {
            connection.disconnect()
        }
    }

    private fun expiry(asked: Long, seconds: Long) = asked + seconds.coerceIn(0, 3600) * 1000

    private fun send(request: HTTPRequest): HTTPResponse {
        request.connectTimeout = 10_000
        request.readTimeout = 15_000
        request.followRedirects = false
        return request.send()
    }

    /** Whatever cannot be read or checked is refused. The library's messages may hold content, so they stop here. */
    private fun <T> attempt(block: () -> T): T = try {
        block()
    } catch (_: ParseException) {
        throw SignInException(SignInProblem.Refused)
    } catch (_: java.text.ParseException) {
        throw SignInException(SignInProblem.Refused)
    } catch (_: BadJOSEException) {
        throw SignInException(SignInProblem.Refused)
    } catch (_: JOSEException) {
        throw SignInException(SignInProblem.Refused)
    } catch (_: IllegalArgumentException) {
        throw SignInException(SignInProblem.Refused)
    }

    companion object {
        /** Public name of this app at every Identity. Not a secret; an installed app cannot keep one. */
        val CLIENT = ClientID("github-access-android")
        val SCOPES = arrayOf("openid", "offline_access")
        const val LIFETIME_MS = 10 * 60_000L
    }
}

private val HOST = Regex("(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}")

/** The address that a person typed, as the issuer of GoreeCloud Identity. Null if it is no address. */
internal fun issuerOf(typed: String): String? {
    val host = typed.trim().lowercase().removePrefix("https://").removeSuffix("/")
    return if (HOST.matches(host)) "https://$host/realms/personal" else null
}

internal fun signInWords(e: IOException) = when ((e as? SignInException)?.problem) {
    null -> "No connection. Try again when you are back online."
    SignInProblem.NotSupported -> "There is no GoreeCloud Identity at this address."
    SignInProblem.Cancelled -> null
    SignInProblem.Expired -> "That took too long. Please sign in again."
    SignInProblem.Refused -> "Signing in did not work. Please try again."
}

/** Keeps the grant. Saving returns only once it is stored. */
internal interface GrantStore {
    var grant: Grant?
}

/**
 * Hands out a valid access token and renews it before it ends. One renewal at a time: Identity
 * accepts each refresh token once, so two at the same moment would end the sign-in.
 */
internal class Access(private val store: GrantStore, private val renew: (Grant) -> Grant?, private val now: () -> Long) {

    /** Null when the person has to sign in. Throws IOException when Identity cannot be reached. */
    @Synchronized
    fun token(): String? {
        val grant = store.grant ?: return null
        return if (grant.expires - now() > EARLY_MS) grant.accessToken else renewed(grant)?.accessToken
    }

    /** After the server refused a token that still looked valid, for example because of a wrong clock. */
    @Synchronized
    fun replace(refused: String?): Boolean {
        val grant = store.grant ?: return false
        return grant.accessToken != refused || renewed(grant) != null
    }

    private fun renewed(grant: Grant): Grant? = renew(grant).also { store.grant = it }

    companion object {
        const val EARLY_MS = 15_000L
    }
}

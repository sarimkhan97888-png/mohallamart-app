package com.mohallamart.app.ui

import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.tr
import android.content.Intent
import android.os.Bundle
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.mohallamart.app.BuildConfig
import com.mohallamart.app.data.AuthReq
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Push
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.databinding.ActivityLoginBinding
import com.mohallamart.app.ui.customer.MainActivity
import com.mohallamart.app.ui.customer.ProfileSetupActivity
import com.mohallamart.app.util.Lang
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.show
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class LoginActivity : BaseActivity() {
    private lateinit var b: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Net.prefs.loggedIn) { route(); return }
        b = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnGoogle.setOnClickListener { signIn() }
        b.btnLangEn.setOnClickListener { if (Lang.code != "en") Lang.set(this, "en") }
        b.btnLangHi.setOnClickListener { if (Lang.code != "hi") Lang.set(this, "hi") }
    }

    private fun route() {
        val next = if (Net.prefs.hasProfile) MainActivity::class.java else ProfileSetupActivity::class.java
        startActivity(Intent(this, next))
        finish()
    }

    private fun setLoading(on: Boolean) {
        b.progress.show(on)
        b.btnGoogle.isEnabled = !on
    }

    private fun signIn() {
        if (BuildConfig.BASE_URL.contains("YOUR-APP")) {
            errorDialog(tr("Server URL is not set. Add your Render URL as BASE_URL (see README).",
                "सर्वर का URL सेट नहीं है। अपना Render URL BASE_URL में डालें (README देखें)।"))
            return
        }
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.startsWith("REPLACE")) {
            errorDialog(tr("GOOGLE_WEB_CLIENT_ID is not set. See the Google login step in the README.", "GOOGLE_WEB_CLIENT_ID सेट नहीं है। README का Google लॉगिन चरण देखें।"))
            return
        }
        val ld = Loading.show(this, tr("Signing in…", "लॉगिन हो रहा है…"))
        lifecycleScope.launch {
            try {
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val res = CredentialManager.create(this@LoginActivity).getCredential(this@LoginActivity, request)
                val cred = res.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    apiCall { Net.api.googleLogin(AuthReq(idToken, Net.prefs.fcmToken)) }
                        .onSuccess { a ->
                            Net.prefs.token = a.token
                            Net.prefs.saveUser(a.user)
                            Net.prefs.isAdmin = a.isAdmin
                            Push.sync(lifecycleScope)
                            route()
                        }
                        .onFailure { errorDialog(it.userMessage()) }
                } else {
                    errorDialog(tr("Google login failed. Please try again.", "Google लॉगिन नहीं हो पाया। फिर कोशिश करें।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                // user ne khud cancel kiya
            } catch (e: NoCredentialException) {
                errorDialog(tr("No Google account found on this phone. Add one in Settings and try again.", "इस फ़ोन में कोई Google खाता नहीं मिला। सेटिंग्स में खाता जोड़कर फिर कोशिश करें।"))
            } catch (e: GetCredentialException) {
                errorDialog(tr("Google login failed: ${e.message}", "Google लॉगिन विफल: ${e.message}"))
            } catch (e: Exception) {
                errorDialog(tr("Something went wrong. Please try again.", "कुछ गड़बड़ हो गई। कृपया फिर कोशिश करें।"))
            } finally {
                ld.dismiss()
            }
        }
    }
}

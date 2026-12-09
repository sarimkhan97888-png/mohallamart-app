package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.tr
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.ProfileIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityProfileSetupBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.LocationFetcher
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.isValidPhone
import com.mohallamart.app.util.show
import kotlinx.coroutines.launch

/** Pehli baar profile + "Address badlo" (EXTRA_EDIT = true) dono yahi screen. */
class ProfileSetupActivity : BaseActivity() {

    companion object { const val EXTRA_EDIT = "edit" }

    private lateinit var b: ActivityProfileSetupBinding
    private val locFetcher = LocationFetcher(this)
    private var lat: Double? = null
    private var lng: Double? = null
    private var editMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityProfileSetupBinding.inflate(layoutInflater)
        setContentView(b.root)

        editMode = intent.getBooleanExtra(EXTRA_EDIT, false)
        val p = Net.prefs
        b.etName.setText(p.userName)        // Google ka naam pehle se bhara aata hai
        b.etPhone.setText(p.userPhone)
        b.etArea.setText(p.area)
        b.etLandmark.setText(p.landmark)
        b.etAddress.setText(p.fullAddress)
        lat = p.lat; lng = p.lng
        if (editMode) b.tvTitle.text = tr("Change address", "पता बदलें")
        if (lat != null) b.tvLocStatus.text = tr("📍 Your previous location is saved. Tap the button for a new one.", "📍 पुरानी लोकेशन सहेजी हुई है। नई चाहिए तो बटन दबाएँ।")

        b.btnLocation.setOnClickListener { detectLocation() }
        b.btnSave.setOnClickListener { save() }
    }

    private fun detectLocation() {
        b.btnLocation.isEnabled = false
        b.tvLocStatus.text = tr("Finding your location…", "लोकेशन खोज रहे हैं…")
        locFetcher.fetch { geo ->
            b.btnLocation.isEnabled = true
            if (geo == null) {
                b.tvLocStatus.text = tr("Couldn't get your location. Turn on GPS and try again.", "लोकेशन नहीं मिली। GPS चालू करके फिर कोशिश करें।")
                return@fetch
            }
            lat = geo.lat; lng = geo.lng
            b.tvLocStatus.text = tr("📍 Location found", "📍 लोकेशन मिल गई")
            // sirf khaali fields bharo, jo user ne likha use mat badlo
            if (b.etArea.text.isNullOrBlank() && !geo.area.isNullOrBlank()) b.etArea.setText(geo.area)
            if (b.etAddress.text.isNullOrBlank() && !geo.address.isNullOrBlank()) b.etAddress.setText(geo.address)
        }
    }

    private fun save() {
        val name = b.etName.text.toString().trim()
        val phone = b.etPhone.text.toString().trim()
        val area = b.etArea.text.toString().trim()
        val landmark = b.etLandmark.text.toString().trim()
        val address = b.etAddress.text.toString().trim()

        b.tilName.error = null; b.tilPhone.error = null
        var ok = true
        if (name.length < 2) { b.tilName.error = tr("Enter your name (at least 2 characters)", "अपना नाम लिखें (कम से कम 2 अक्षर)"); ok = false }
        if (!phone.isValidPhone()) { b.tilPhone.error = tr("Enter a valid 10-digit mobile number", "सही 10 अंकों का मोबाइल नंबर डालें"); ok = false }
        if (!ok) return
        val la = lat; val ln = lng
        if (la == null || ln == null) {
            errorDialog(tr("First tap \"Use My Current Location\" so we can show nearby shops.", "पहले \"मेरी वर्तमान लोकेशन इस्तेमाल करें\" दबाएँ, तभी आस-पास की दुकानें दिखेंगी।"))
            return
        }

        val ld = Loading.show(this, tr("Saving…", "सहेज रहे हैं…"))
        lifecycleScope.launch {
            val res = apiCall {
                Net.api.saveProfile(ProfileIn(name, phone, area.ifBlank { null }, landmark.ifBlank { null },
                    address.ifBlank { null }, la, ln))
            }
            ld.dismiss()
            res.onSuccess { user ->
                Net.prefs.saveUser(user)
                if (editMode) setResult(Activity.RESULT_OK)
                else startActivity(Intent(this@ProfileSetupActivity, MainActivity::class.java))
                finish()
            }.onFailure { fail(it) }
        }
    }

    private fun setLoading(on: Boolean) {
        b.progress.show(on)
        b.btnSave.isEnabled = !on
        b.btnLocation.isEnabled = !on
    }
}

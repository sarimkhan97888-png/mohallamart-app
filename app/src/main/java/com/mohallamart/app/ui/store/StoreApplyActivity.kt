package com.mohallamart.app.ui.store

import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.tr
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreApplyIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityStoreApplyBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.LocationFetcher
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.isValidPhone
import com.mohallamart.app.util.show
import com.mohallamart.app.util.uploadPhoto
import kotlinx.coroutines.launch

/** "Dukaan-daar bano": dukaan + malik ki photo, address, location -> admin ko request. */
class StoreApplyActivity : BaseActivity() {
    private lateinit var b: ActivityStoreApplyBinding
    private val locFetcher = LocationFetcher(this)
    private var lat: Double? = null
    private var lng: Double? = null
    private var area: String? = null
    private var shopUrl: String? = null
    private var ownerUrl: String? = null
    private var target = 0          // 0 = dukaan photo, 1 = malik photo
    private var uploading = 0

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) upload(uri, target)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityStoreApplyBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.etPhone.setText(Net.prefs.userPhone)

        b.btnShopPhoto.setOnClickListener { target = 0; picker.launch("image/*") }
        b.btnOwnerPhoto.setOnClickListener { target = 1; picker.launch("image/*") }
        b.btnLocation.setOnClickListener { pinLocation() }
        b.btnSubmit.setOnClickListener { submit() }
    }

    private fun upload(uri: Uri, which: Int) {
        val iv = if (which == 0) b.ivShop else b.ivOwner
        Glide.with(this).load(uri).centerCrop().into(iv)
        if (which == 0) shopUrl = null else ownerUrl = null
        uploading++
        b.progress.show(true)
        lifecycleScope.launch {
            uploadPhoto(this@StoreApplyActivity, uri)
                .onSuccess { if (which == 0) shopUrl = it else ownerUrl = it }
                .onFailure {
                    iv.setImageResource(com.mohallamart.app.R.drawable.ic_placeholder)
                    fail(it)
                }
            uploading--
            b.progress.show(uploading > 0)
        }
    }

    private fun pinLocation() {
        b.btnLocation.isEnabled = false
        b.tvLoc.text = tr("Finding your location…", "लोकेशन खोज रहे हैं…")
        locFetcher.fetch { geo ->
            b.btnLocation.isEnabled = true
            if (geo == null) { b.tvLoc.text = tr("Couldn't get your location. Turn on GPS and try again.", "लोकेशन नहीं मिली। GPS चालू करके फिर कोशिश करें।"); return@fetch }
            lat = geo.lat; lng = geo.lng; area = geo.area
            b.tvLoc.text = tr("✅ Location pinned", "✅ लोकेशन पिन हो गई")
            if (b.etAddress.text.isNullOrBlank() && !geo.address.isNullOrBlank()) b.etAddress.setText(geo.address)
        }
    }

    private fun submit() {
        val shop = b.etShop.text.toString().trim()
        val phone = b.etPhone.text.toString().trim()
        val address = b.etAddress.text.toString().trim()
        val famous = b.etFamous.text.toString().trim()
        b.tilShop.error = null; b.tilPhone.error = null; b.tilAddress.error = null
        var ok = true
        if (shop.length < 2) { b.tilShop.error = tr("Enter the shop name", "दुकान का नाम लिखें"); ok = false }
        if (!phone.isValidPhone()) { b.tilPhone.error = tr("Enter a valid 10-digit number", "सही 10 अंकों का नंबर डालें"); ok = false }
        if (address.length < 3) { b.tilAddress.error = tr("Enter the shop address", "दुकान का पता लिखें"); ok = false }
        if (!ok) return
        if (uploading > 0) { errorDialog(tr("Photo is uploading, please wait.", "फ़ोटो अपलोड हो रही है, थोड़ा रुकें।")); return }
        val s = shopUrl; val o = ownerUrl
        if (s == null) { errorDialog(tr("Add a photo of the shop.", "दुकान की फ़ोटो लगाएँ।")); return }
        if (o == null) { errorDialog(tr("Add your own photo.", "अपनी फ़ोटो लगाएँ।")); return }
        val la = lat; val ln = lng
        if (la == null || ln == null) { errorDialog(tr("Go to the shop and tap \"Pin the shop location\".", "दुकान पर जाकर \"दुकान की लोकेशन पिन करें\" दबाएँ।")); return }

        val ld = Loading.show(this, tr("Sending your request…", "अनुरोध भेज रहे हैं…"))
        lifecycleScope.launch {
            val r = apiCall {
                Net.api.applyStore(StoreApplyIn(shop, phone, s, o, address, famous.ifBlank { null }, area, la, ln))
            }
            ld.dismiss()
            r.onSuccess {
                MaterialAlertDialogBuilder(this@StoreApplyActivity)
                    .setTitle(tr("✅ Request sent", "✅ अनुरोध भेज दिया गया"))
                    .setMessage(tr("The admin will review your shop. You'll get a notification once it's approved, then \"Open My Shop Panel\" appears in Profile.", "एडमिन आपकी दुकान जाँचेगा। मंज़ूर होते ही सूचना आएगी, फिर प्रोफ़ाइल में \"मेरी दुकान का पैनल खोलें\" खुल जाएगा।"))
                    .setCancelable(false)
                    .setPositiveButton(tr("OK", "ठीक है")) { _, _ -> finish() }
                    .show()
            }.onFailure { fail(it) }
        }
    }
}

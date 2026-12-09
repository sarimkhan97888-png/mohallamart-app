package com.mohallamart.app.ui.store

import com.mohallamart.app.ui.HelpRows
import com.mohallamart.app.ui.Row
import com.mohallamart.app.util.Notifs
import androidx.core.app.NotificationManagerCompat
import android.provider.Settings
import android.net.Uri
import android.content.Intent
import com.mohallamart.app.util.tr
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.StoreUpdateIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.FragmentStoreProfileBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.LocationFetcher
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.isValidPhone
import com.mohallamart.app.util.isValidUpi
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.round

/** Store profile: phone, UPI, delivery charge (distance se), min order, payment options, location. */
class StoreProfileFragment : Fragment() {
    private var _b: FragmentStoreProfileBinding? = null
    private val b get() = _b!!
    private val locFetcher = LocationFetcher(this)
    private var newLat: Double? = null
    private var newLng: Double? = null
    private var newAddress: String? = null

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentStoreProfileBinding.inflate(i, c, false)
        return b.root
    }

    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        HelpRows.render(b.helpBox)
        HelpRows.renderGrid(b.toolsBox, listOf(
            Row("📒", tr("Khata Book", "खाता-बुक"), tr("Customers' credit (udhaar) & payments", "ग्राहकों का उधार और भुगतान")) {
                startActivity(Intent(requireContext(), StoreKhataActivity::class.java)) },
            Row("📊", tr("Daily accounts", "रोज़ का हिसाब"), tr("Sales, cash vs online vs khata, top items", "बिक्री, कैश / ऑनलाइन / खाता, टॉप सामान")) {
                startActivity(Intent(requireContext(), StoreSummaryActivity::class.java)) },
            Row("🕘", tr("Shop timing & delivery time", "दुकान का समय और डिलीवरी समय"), tr("Auto open/close, preparation time", "अपने-आप खुलना/बंद होना, तैयारी का समय")) {
                ShopHoursDialog.show(requireContext()) },
            Row("⭐", tr("My reviews", "मेरे रिव्यू"), tr("What customers say about your shop", "ग्राहक आपकी दुकान के बारे में क्या कहते हैं")) {
                StoreSession.store?.let { st -> startActivity(Intent(requireContext(), com.mohallamart.app.ui.customer.ReviewsActivity::class.java)
                    .putExtra(com.mohallamart.app.ui.customer.ReviewsActivity.EXTRA_STORE_ID, st.id)
                    .putExtra(com.mohallamart.app.ui.customer.ReviewsActivity.EXTRA_STORE_NAME, st.shopName)) } }
        ))
        val s = StoreSession.store ?: return
        b.tvStoreHead.text = "${s.shopName}  ✅"
        b.etPhone.setText(s.phone ?: "")
        b.etUpi.setText(s.upiId ?: "")
        b.swCod.isChecked = s.codEnabled
        b.swQr.isChecked = s.onlineQrEnabled
        b.etBase.setText(s.deliveryBaseCharge.toString())
        b.etStepKm.setText(fmt(s.deliveryStepKm))
        b.etStepCharge.setText(s.deliveryStepCharge.toString())
        b.etMaxKm.setText(fmt(s.maxDeliveryKm))
        b.etMin.setText(if (s.minOrderAmount > 0) s.minOrderAmount.toString() else "")
        b.tvPin.text = "📍 ${s.address ?: ""}"

        setupAlerts()
        b.etBase.doAfterTextChanged { preview() }
        b.etStepKm.doAfterTextChanged { preview() }
        b.etStepCharge.doAfterTextChanged { preview() }
        preview()

        b.btnPin.setOnClickListener {
            b.btnPin.isEnabled = false
            locFetcher.fetch { geo ->
                b.btnPin.isEnabled = true
                if (geo == null) { b.tvPin.text = tr("Couldn't get the location. Turn on GPS and try again.", "लोकेशन नहीं मिली। GPS चालू करके फिर कोशिश करें।"); return@fetch }
                newLat = geo.lat; newLng = geo.lng; newAddress = geo.address
                b.tvPin.text = tr("📍 New location found — tap Save below", "📍 नई लोकेशन मिली — नीचे सहेजें दबाएँ")
            }
        }
        b.btnSave.setOnClickListener { save() }
    }

    /** Notification ki sthiti + test button (sound + voice) + battery setting. */
    private fun setupAlerts() {
        val ctx = requireContext()
        b.tvAlertTitle.text = tr("🔔 New-order alerts", "🔔 नए ऑर्डर के अलर्ट")
        b.btnTestAlert.text = tr("🔔 Test alert (sound + voice)", "🔔 अलर्ट टेस्ट करें (आवाज़ + बोलकर)")
        b.btnBattery.text = tr("🔋 Allow background running", "🔋 बैकग्राउंड में चलने दें")
        val allowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        val push = Net.prefs.fcmToken != null
        b.tvAlertStatus.text = listOf(
            if (allowed) tr("✅ Notifications allowed", "✅ नोटिफ़िकेशन की अनुमति है")
            else tr("❌ Notifications are blocked — allow them in phone Settings", "❌ नोटिफ़िकेशन बंद हैं — फ़ोन की सेटिंग्स में चालू करें"),
            if (push) tr("✅ Push connected", "✅ पुश जुड़ा हुआ है")
            else tr("⚠️ Push not connected (Firebase setup missing) — the backup listener still alerts you while the shop is online",
                "⚠️ पुश नहीं जुड़ा (Firebase सेटअप बाकी) — दुकान ऑनलाइन रहने तक बैकअप लिसनर अलर्ट देगा"),
            tr("ℹ️ Keep the shop ONLINE (switch on top) to receive alerts", "ℹ️ अलर्ट पाने के लिए दुकान ऑनलाइन रखें (ऊपर का स्विच)")
        ).joinToString("\n")
        b.btnTestAlert.setOnClickListener {
            if (!allowed) {
                try { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
                catch (e: Exception) { ctx.toast(tr("Open Settings → Notifications and allow them", "सेटिंग्स → नोटिफ़िकेशन में जाकर चालू करें")) }
            } else Notifs.testAlert(ctx)
        }
        b.btnBattery.setOnClickListener {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
            }
        }
    }

    private fun preview() {
        val base = b.etBase.text.toString().toIntOrNull() ?: 0
        val sk = b.etStepKm.text.toString().toDoubleOrNull()
        val sc = b.etStepCharge.text.toString().toIntOrNull()
        if (sk == null || sk <= 0 || sc == null) { b.tvPreview.text = ""; return }
        fun ch(d: Double) = base + ceil(round(d / sk * 1e6) / 1e6).toInt() * sc
        b.tvPreview.text = tr("Preview →  0.5 km: ₹${ch(0.5)}   •   1 km: ₹${ch(1.0)}   •   2 km: ₹${ch(2.0)}   •   5 km: ₹${ch(5.0)}", "पूर्वावलोकन →  0.5 किमी: ₹${ch(0.5)}   •   1 किमी: ₹${ch(1.0)}   •   2 किमी: ₹${ch(2.0)}   •   5 किमी: ₹${ch(5.0)}")
    }

    private fun save() {
        val ctx = requireContext()
        val phone = b.etPhone.text.toString().trim()
        val upi = b.etUpi.text.toString().trim()
        val cod = b.swCod.isChecked
        val qr = b.swQr.isChecked
        val base = b.etBase.text.toString().trim().ifEmpty { "0" }.toIntOrNull()
        val stepKm = b.etStepKm.text.toString().trim().toDoubleOrNull()
        val stepCharge = b.etStepCharge.text.toString().trim().ifEmpty { "0" }.toIntOrNull()
        val maxKm = b.etMaxKm.text.toString().trim().toDoubleOrNull()
        val minOrder = b.etMin.text.toString().trim().ifEmpty { "0" }.toIntOrNull()

        listOf(b.tilPhone, b.tilUpi, b.tilBase, b.tilStepKm, b.tilStepCharge, b.tilMaxKm, b.tilMin).forEach { it.error = null }
        var ok = true
        if (!phone.isValidPhone()) { b.tilPhone.error = tr("Enter a valid 10-digit number", "सही 10 अंकों का नंबर डालें"); ok = false }
        if (upi.isNotEmpty() && !upi.isValidUpi()) { b.tilUpi.error = tr("Invalid UPI ID (example: name@upi)", "UPI आईडी गलत है (उदाहरण: name@upi)"); ok = false }
        if (base == null || base !in 0..500) { b.tilBase.error = tr("Between 0 and 500", "0 से 500 के बीच"); ok = false }
        if (stepKm == null || stepKm < 0.05 || stepKm > 10) { b.tilStepKm.error = tr("Between 0.05 and 10 km", "0.05 से 10 किमी के बीच"); ok = false }
        if (stepCharge == null || stepCharge !in 0..500) { b.tilStepCharge.error = tr("Between 0 and 500", "0 से 500 के बीच"); ok = false }
        if (maxKm == null || maxKm < 0.5 || maxKm > 15) { b.tilMaxKm.error = tr("Between 0.5 and 15 km", "0.5 से 15 किमी के बीच"); ok = false }
        if (minOrder == null || minOrder !in 0..5000) { b.tilMin.error = tr("Between 0 and 5000", "0 से 5000 के बीच"); ok = false }
        if (!ok) return
        if (!cod && !qr) { ctx.errorDialog(tr("Keep at least one payment option on (Cash or UPI QR).", "कम से कम एक भुगतान विकल्प चालू रखें (कैश या UPI QR)।")); return }
        if (qr && upi.isEmpty()) { b.tilUpi.error = tr("A UPI ID is required for UPI QR", "UPI QR के लिए UPI आईडी ज़रूरी है"); return }

        val body = StoreUpdateIn(
            phone = phone, upiId = upi.ifEmpty { null },
            deliveryBaseCharge = base, deliveryStepKm = stepKm, deliveryStepCharge = stepCharge,
            maxDeliveryKm = maxKm, minOrderAmount = minOrder, codEnabled = cod, onlineQrEnabled = qr,
            latitude = newLat, longitude = newLng, address = if (newLat != null) newAddress else null
        )
        b.progress.show(true)
        b.btnSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.updateStore(body) }
            if (_b == null) return@launch
            b.progress.show(false)
            b.btnSave.isEnabled = true
            r.onSuccess {
                StoreSession.store = it
                newLat = null; newLng = null; newAddress = null
                b.tvPin.text = "📍 ${it.address ?: ""}"
                (activity as? StorePanelActivity)?.refreshHeader()
                ctx.toast(tr("Saved ✅", "सहेज लिया गया ✅"))
            }.onFailure { fail(it) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

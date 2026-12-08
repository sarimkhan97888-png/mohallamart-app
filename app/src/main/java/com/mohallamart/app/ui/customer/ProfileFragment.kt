package com.mohallamart.app.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Push
import com.mohallamart.app.data.StoreInfo
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.databinding.FragmentProfileBinding
import com.mohallamart.app.fcm.OrderWatcherService
import com.mohallamart.app.ui.HelpRows
import com.mohallamart.app.ui.admin.AdminPanelActivity
import com.mohallamart.app.ui.LoginActivity
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.ui.store.StoreApplyActivity
import com.mohallamart.app.ui.store.StorePanelActivity
import com.mohallamart.app.util.Lang
import com.mohallamart.app.util.loadCircle
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Profile (Zomato jaisa header + rows) + "Dukaan-daar bano" / approve ke baad "Meri Dukaan ka Panel". */
class ProfileFragment : Fragment() {
    private var _b: FragmentProfileBinding? = null
    private val b get() = _b!!

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentProfileBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.tvRowAddress.text = tr("Delivery address", "डिलीवरी पता")
        b.tvRowLang.text = tr("Language", "भाषा")
        b.tvLangValue.text = if (Lang.isHi) "हिन्दी" else "English"
        b.tvStoreTitle.text = "🏪  " + tr("Shopkeeper", "दुकानदार")
        b.tvRowLogout.text = tr("Logout", "लॉग आउट")
        HelpRows.render(b.helpBox)
        HelpRows.renderRows(b.toolsBox, listOf(
            com.mohallamart.app.ui.Row("📒", tr("My Khata", "मेरा खाता"), tr("Credit (udhaar) at shops that added you", "जिन दुकानों ने आपको जोड़ा, वहाँ का उधार")) {
                startActivity(android.content.Intent(requireContext(), MyKhataActivity::class.java)) }
        ))
        b.btnAdminPanel.setOnClickListener { startActivity(Intent(requireContext(), AdminPanelActivity::class.java)) }
        b.btnEditAddress.setOnClickListener {
            startActivity(Intent(requireContext(), ProfileSetupActivity::class.java)
                .putExtra(ProfileSetupActivity.EXTRA_EDIT, true))
        }
        b.btnLanguage.setOnClickListener {
            val codes = arrayOf("en", "hi")
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Language / भाषा")
                .setSingleChoiceItems(arrayOf("English", "हिन्दी"), codes.indexOf(Lang.code)) { d, which ->
                    d.dismiss()
                    if (codes[which] != Lang.code) {
                        Lang.set(requireContext(), codes[which])
                        Push.syncLang(Net.appScope)
                    }
                }
                .setNegativeButton("✕", null)
                .show()
        }
        b.btnLogout.setOnClickListener {
            MmDialog.show(requireContext(), "👋", tr("Log out?", "लॉग आउट करें?"),
                tr("You will need to sign in again.", "आपको दोबारा साइन इन करना होगा।"),
                tr("Logout", "लॉग आउट"), tr("No", "नहीं"), danger = true) { logout() }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        viewLifecycleOwner.lifecycleScope.launch {
            apiCall { Net.api.me() }
                .onSuccess { me -> Net.prefs.saveUser(me.user); Net.prefs.isAdmin = me.isAdmin; render(); showStore(me.store) }
                .onFailure { if (_b != null) b.tvStoreState.text = it.userMessage() }
        }
    }

    private fun showAdmin() {
        if (_b == null) return
        val on = Net.prefs.isAdmin
        b.adminCard.show(on)
        if (on) {
            b.tvAdminTitle.text = "🛡️  " + tr("Admin", "एडमिन")
            b.tvAdminSub.text = tr("Approve or reject shops, see users, shops, orders and support messages.",
                "दुकानें मंज़ूर या अस्वीकार करें, उपयोगकर्ता, दुकानें, ऑर्डर और सहायता संदेश देखें।")
            b.btnAdminPanel.text = tr("🛡️  Open Admin Panel", "🛡️  एडमिन पैनल खोलें")
        }
    }

    private fun render() {
        if (_b == null) return
        showAdmin()
        val p = Net.prefs
        b.ivPhoto.loadCircle(p.userPhoto.ifEmpty { null })
        b.tvName.text = p.userName
        b.tvEmail.text = p.userEmail
        b.tvPhone.text = if (p.userPhone.isNotEmpty()) "📞 ${p.userPhone}" else ""
        b.tvAddress.text = listOf(p.fullAddress, p.landmark, p.area).filter { it.isNotBlank() }
            .joinToString("\n").ifEmpty { tr("Address not set", "पता सेट नहीं है") }
    }

    private fun showStore(s: StoreInfo?) {
        if (_b == null) return
        val btn = b.btnStoreAction
        if (s == null) {
            b.tvStoreState.text = tr("Want to run your shop online? Send a request. Once the admin approves, your panel opens right here.",
                "अपनी दुकान ऑनलाइन चलानी है? अनुरोध भेजें। एडमिन मंज़ूर करेगा तो पैनल यहीं खुल जाएगा।")
            btn.show(true); btn.text = tr("🏪  Become a shopkeeper", "🏪  दुकानदार बनें")
            btn.setOnClickListener { startActivity(Intent(requireContext(), StoreApplyActivity::class.java)) }
            return
        }
        when (s.status) {
            "PENDING" -> {
                b.tvStoreState.text = tr("⏳ Your request for '${s.shopName}' is with the admin. You'll get a notification once it's approved.",
                    "⏳ आपकी दुकान '${s.shopName}' का अनुरोध एडमिन के पास है। मंज़ूर होते ही आपको सूचना मिलेगी।")
                btn.show(false)
            }
            "REJECTED" -> {
                b.tvStoreState.text = tr("❌ Request rejected.\nReason: ${s.rejectReason ?: "-"}", "❌ अनुरोध अस्वीकार हुआ।\nकारण: ${s.rejectReason ?: "-"}")
                btn.show(true); btn.text = tr("Request again", "दोबारा अनुरोध करें")
                btn.setOnClickListener { startActivity(Intent(requireContext(), StoreApplyActivity::class.java)) }
            }
            else -> { // APPROVED
                StoreSession.store = s
                b.tvStoreState.text = tr("✅ '${s.shopName}' is approved. Manage orders, products and profile from the panel.",
                    "✅ '${s.shopName}' मंज़ूर हो चुकी है। पैनल से ऑर्डर, प्रोडक्ट और प्रोफ़ाइल संभालें।")
                btn.show(true); btn.text = tr("🏪  Open My Shop Panel", "🏪  मेरी दुकान का पैनल खोलें")
                btn.setOnClickListener { startActivity(Intent(requireContext(), StorePanelActivity::class.java)) }
            }
        }
    }

    private fun logout() {
        OrderWatcherService.sync(requireContext(), false)     // backup listener band
        Net.prefs.logout()
        Cart.clear()
        StoreSession.store = null
        startActivity(Intent(requireContext(), LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.tr
import android.content.Intent
import android.os.Bundle
import android.graphics.drawable.Animatable
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.CartItemIn
import com.mohallamart.app.data.CartLine
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.OrderIn
import com.mohallamart.app.data.QuoteResponse
import com.mohallamart.app.data.lineTotal
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityCartBinding
import com.mohallamart.app.databinding.DialogSuccessBinding
import com.mohallamart.app.databinding.ItemCartLineBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import kotlinx.coroutines.launch

/** Cart + checkout: bill, minimum order check, payment hint, Place Order. */
class CartActivity : BaseActivity() {
    private lateinit var b: ActivityCartBinding
    private var quote: QuoteResponse? = null
    private var placed = false
    private val listener: () -> Unit = { render() }
    private val adapter = SimpleAdapter<CartLine, ItemCartLineBinding>(ItemCartLineBinding::inflate) { v, l, _ ->
        v.img.loadUrl(l.p.imageUrl)
        v.tvName.text = l.p.name
        v.tvUnit.text = "${l.p.unit ?: ""} • ${rupee(l.p.price)}"
        v.tvQty.text = l.qty.toString()
        val lt = l.p.lineTotal(l.qty)
        v.tvLineTotal.text = rupee(lt)
        v.tvUnit.text = "${l.p.unit ?: ""} • ${rupee(l.p.price)}" +
            if (lt < l.p.price * l.qty) "  🏷️ " + tr("offer", "ऑफ़र") else ""
        v.btnPlus.setOnClickListener { Cart.add(l.p) }
        v.btnMinus.setOnClickListener { Cart.dec(l.p.inventoryId) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityCartBinding.inflate(layoutInflater)
        setContentView(b.root)
        if (Cart.isEmpty()) { finish(); return }
        b.tvShop.setOnClickListener { finish() }
        b.rv.layoutManager = LinearLayoutManager(this)
        b.rv.adapter = adapter
        b.btnPlace.setOnClickListener { onPlaceClicked() }
        b.etNote.hint = tr("Note for the shop (optional)", "दुकान के लिए संदेश (वैकल्पिक)")
        b.rbCod.text = "💵 " + tr("Cash on delivery", "डिलीवरी पर कैश")
        b.rbUpi.text = "📲 " + tr("Online (UPI QR)", "ऑनलाइन (UPI QR)")
        render()
        loadQuote()
    }

    override fun onStart() {
        super.onStart()
        Cart.addListener(listener)
    }

    override fun onStop() {
        super.onStop()
        Cart.removeListener(listener)
    }

    private fun loadQuote() {
        lifecycleScope.launch {
            apiCall { Net.api.quote(Cart.storeId) }
                .onSuccess { q ->
                    quote = q
                    b.rbCod.show(q.codEnabled)
                    b.rbUpi.show(q.onlineQrEnabled)
                    val k = q.khata
                    b.rbKhata.show(k?.has == true)     // khata tabhi dikhega jab dukaandaar ne aapka khata banaya ho
                    if (k?.has == true) b.rbKhata.text = "📒 " + tr("Khata (due ${rupee(k.balance)})", "खाता (बकाया ${rupee(k.balance)})")
                    if (!q.codEnabled && q.onlineQrEnabled) b.rbUpi.isChecked = true
                    if (!q.codEnabled && !q.onlineQrEnabled && k?.has == true) b.rbKhata.isChecked = true
                    b.tvEta.show(q.etaMin != null)
                    b.tvEta.text = "🕒 " + tr("Estimated delivery: ~${q.etaMin} min", "अनुमानित डिलीवरी: ~${q.etaMin} मिनट")
                    b.btnPlace.isEnabled = true
                    render()
                }
                .onFailure { fail(it) }
        }
    }

    private fun render() {
        if (Cart.isEmpty()) { if (!placed) finish(); return }
        b.tvShop.text = "←  🏪 ${Cart.shopName}"
        adapter.items = Cart.lines.values.toList()
        val sub = Cart.subtotal()
        b.tvItemTotal.text = rupee(sub)
        val saved = Cart.lines.values.sumOf { maxOf(0, it.p.mrp * it.qty - it.p.lineTotal(it.qty)) }
        b.tvSavings.show(saved > 0)
        b.tvSavings.text = tr("🎉 You save ${rupee(saved)} on this order", "🎉 इस ऑर्डर पर आपकी ${rupee(saved)} की बचत")
        val q = quote
        if (q == null) { b.tvDelivery.text = "…"; b.tvGrand.text = rupee(sub); return }
        b.tvDelivery.text = "${rupee(q.deliveryCharge)}  (${kmText(q.distanceKm)})"
        b.tvGrand.text = rupee(sub + q.deliveryCharge)
        val warn = when {
            !q.isOpen -> tr("This shop is closed right now.", "यह दुकान अभी बंद है।")
            !q.deliverable -> tr("This shop delivers only up to ${q.maxDeliveryKm} km.", "यह दुकान केवल ${q.maxDeliveryKm} किमी तक डिलीवरी करती है।")
            sub < q.minOrderAmount -> tr("Minimum order is ${rupee(q.minOrderAmount)}. Add items worth ${rupee(q.minOrderAmount - sub)} more.", "न्यूनतम ऑर्डर ${rupee(q.minOrderAmount)} का है। ${rupee(q.minOrderAmount - sub)} का और सामान जोड़ें।")
            else -> null
        }
        b.tvWarn.show(warn != null)
        b.tvWarn.text = warn ?: ""
    }

    private fun onPlaceClicked() {
        val q = quote ?: return
        val sub = Cart.subtotal()
        when {
            !q.isOpen -> errorDialog(tr("This shop is closed right now.", "यह दुकान अभी बंद है।"))
            !q.deliverable -> errorDialog(tr("This shop delivers only up to ${q.maxDeliveryKm} km. You are ${kmText(q.distanceKm)} away.", "यह दुकान केवल ${q.maxDeliveryKm} किमी तक डिलीवरी करती है। आप ${kmText(q.distanceKm)} दूर हैं।"))
            sub < q.minOrderAmount -> errorDialog(
                tr("Minimum order is ${rupee(q.minOrderAmount)}.\nAdd items worth ${rupee(q.minOrderAmount - sub)} more.", "न्यूनतम ऑर्डर ${rupee(q.minOrderAmount)} का है।\n${rupee(q.minOrderAmount - sub)} का और सामान जोड़ें।"), tr("Minimum order", "न्यूनतम ऑर्डर"))
            else -> MmDialog.show(this, "🛒", tr("Place the order?", "ऑर्डर करें?"),
                tr("${Cart.shopName}\nTotal: ${rupee(sub + q.deliveryCharge)} (including delivery)", "${Cart.shopName}\nकुल: ${rupee(sub + q.deliveryCharge)} (डिलीवरी सहित)"),
                tr("Yes, place order", "हाँ, ऑर्डर करें"), tr("Back", "वापस")) { place() }
        }
    }

    private fun place() {
        val pref = when {
            b.rbKhata.isChecked && b.rbKhata.visibility == android.view.View.VISIBLE -> "KHATA"
            b.rbUpi.isChecked && b.rbUpi.visibility == android.view.View.VISIBLE -> "UPI"
            b.rbCod.visibility == android.view.View.VISIBLE -> "COD"
            else -> null
        }
        val items = Cart.lines.values.map { CartItemIn(it.p.inventoryId, it.qty) }
        val loading = Loading.show(this, tr("Placing your order…", "आपका ऑर्डर दिया जा रहा है…"))
        lifecycleScope.launch {
            val r = apiCall { Net.api.placeOrder(OrderIn(Cart.storeId, items, pref, b.etNote.text.toString().trim().ifEmpty { null })) }
            loading.dismiss()
            r.onSuccess { o ->
                placed = true          // cart khaali hone par screen band na ho, pehle popup dikhao
                Cart.clear()
                showSuccess(o)
            }.onFailure { e ->
                fail(e)
                loadQuote()
            }
        }
    }

    private fun showSuccess(o: Order) {
        val v = DialogSuccessBinding.inflate(layoutInflater)
        v.tvSuccessTitle.text = tr("Order placed!", "ऑर्डर दे दिया गया!")
        v.tvSuccessSub.text = "${o.orderCode}  •  ${rupee(o.totalAmount)}\n" +
            tr("The shop will accept it shortly.", "दुकान जल्द ही इसे स्वीकार करेगी।")
        v.btnTrack.text = tr("Track order", "ऑर्डर ट्रैक करें")
        val sheet = BottomSheetDialog(this)
        sheet.setContentView(v.root)
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        var went = false
        val go = {
            if (!went) {
                went = true
                startActivity(Intent(this, OrderTrackingActivity::class.java).putExtra(OrderTrackingActivity.EXTRA_ID, o.id))
                finish()
            }
        }
        v.btnTrack.setOnClickListener { sheet.dismiss() }
        sheet.setOnDismissListener { go() }       // neeche swipe karo ya button dabao: dono se tracking khulti hai
        sheet.show()
        (v.ivTick.drawable as? Animatable)?.start()
    }

}

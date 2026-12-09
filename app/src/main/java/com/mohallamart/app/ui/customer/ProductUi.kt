package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.tr
import android.content.Context
import android.graphics.Paint
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.ProductItem
import com.mohallamart.app.data.lineTotal
import com.mohallamart.app.databinding.ItemProductBinding
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.pop
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast

/** Home feed aur store catalog dono ka product card + Add/stepper logic. */
object ProductUi {
    private var lastAdded = 0L      // jisse abhi add kiya uspe bounce animation


    fun adapter(ctx: Context, showShop: Boolean, canBuy: () -> Boolean = { true }): SimpleAdapter<ProductItem, ItemProductBinding> {
        lateinit var ad: SimpleAdapter<ProductItem, ItemProductBinding>
        ad = SimpleAdapter<ProductItem, ItemProductBinding>(ItemProductBinding::inflate) { b, p, _ ->
            bind(ctx, b, p, showShop, canBuy) { ad.notifyDataSetChanged() }
        }
        return ad
    }

    private fun bind(ctx: Context, b: ItemProductBinding, p: ProductItem, showShop: Boolean,
                     canBuy: () -> Boolean, refresh: () -> Unit) {
        b.img.loadUrl(p.imageUrl)
        b.tvName.text = p.name
        b.tvMeta.text = listOfNotNull(p.brand, p.unit).filter { it.isNotBlank() }.joinToString(" • ")
        b.tvShop.show(showShop)
        if (showShop) b.tvShop.text = "🏪 ${p.shopName ?: ""} • ${kmText(p.distanceKm)}"
        b.tvPrice.text = rupee(p.price)
        b.tvMrp.show(p.mrp > p.price)
        b.tvMrp.text = rupee(p.mrp)
        b.tvMrp.paintFlags = b.tvMrp.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        b.tvOff.show(p.mrp > p.price && p.mrp > 0)
        if (p.mrp > p.price && p.mrp > 0) b.tvOff.text = "${(p.mrp - p.price) * 100 / p.mrp}% " + tr("OFF", "छूट")
        b.btnAdd.text = tr("ADD", "जोड़ें")
        val hint = mutableListOf<String>()
        if (p.bulkQty != null && p.bulkPrice != null && p.bulkPrice < p.bulkQty * p.price)
            hint += "🏷️ " + tr("${p.bulkQty} for ${rupee(p.bulkPrice)}", "${p.bulkQty} के ${rupee(p.bulkPrice)}")
        if (p.stockQty != null && p.stockQty <= 5) hint += "⚡ " + tr("Only ${p.stockQty} left", "सिर्फ़ ${p.stockQty} बचे")
        b.tvBulk.show(hint.isNotEmpty())
        b.tvBulk.text = hint.joinToString("  ")

        val q = Cart.qty(p.inventoryId)
        b.btnAdd.show(q == 0)
        b.stepper.show(q > 0)
        b.tvQty.text = q.toString()
        b.btnAdd.setOnClickListener { tryAdd(ctx, p, canBuy, refresh) }
        b.btnPlus.setOnClickListener { tryAdd(ctx, p, canBuy, refresh) }
        b.btnMinus.setOnClickListener { Cart.dec(p.inventoryId); refresh() }
        if (lastAdded == p.inventoryId) { lastAdded = 0L; (if (q > 0) b.stepper else b.btnAdd).pop() }
    }

    private fun tryAdd(ctx: Context, p: ProductItem, canBuy: () -> Boolean, refresh: () -> Unit) {
        if (!canBuy()) { ctx.toast(tr("This shop is closed right now", "यह दुकान अभी बंद है")); return }
        if (!Cart.canAdd(p)) {
            MaterialAlertDialogBuilder(ctx)
                .setTitle(tr("Items from another shop", "दूसरी दुकान का सामान"))
                .setMessage(tr("Your cart has items from '${Cart.shopName}'. Clear it and add items from '${p.shopName}'?", "आपके कार्ट में '${Cart.shopName}' का सामान है। पुराना हटाकर '${p.shopName}' का सामान जोड़ें?"))
                .setPositiveButton(tr("Yes, new cart", "हाँ, नया कार्ट")) { _, _ -> Cart.clear(); lastAdded = p.inventoryId; Cart.add(p); refresh() }
                .setNegativeButton(tr("No", "नहीं"), null)
                .show()
            return
        }
        if (p.stockQty != null && Cart.qty(p.inventoryId) >= p.stockQty) {
            ctx.toast(tr("Only ${p.stockQty} available", "सिर्फ़ ${p.stockQty} उपलब्ध हैं")); return
        }
        lastAdded = p.inventoryId
        Cart.add(p)
        refresh()
    }
}

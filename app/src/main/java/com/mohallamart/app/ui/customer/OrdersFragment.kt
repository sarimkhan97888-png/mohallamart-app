package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.renderThumbs
import com.mohallamart.app.util.skeletonRow
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.brand
import com.mohallamart.app.util.tr
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.gson.reflect.TypeToken
import com.mohallamart.app.util.OfflineCache
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.ReorderResponse
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.FragmentListBinding
import com.mohallamart.app.databinding.ItemOrderBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.statusBg
import com.mohallamart.app.util.statusText
import kotlinx.coroutines.launch

/** Meri orders + 1-tap Reorder. */
class OrdersFragment : Fragment() {
    private var _b: FragmentListBinding? = null
    private val b get() = _b!!
    private lateinit var adapter: SimpleAdapter<Order, ItemOrderBinding>
    private val skeleton by lazy { skeletonRow(3) }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentListBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.tvHeader.text = tr("My orders", "मेरे ऑर्डर")
        b.swipe.brand()
        adapter = SimpleAdapter<Order, ItemOrderBinding>(ItemOrderBinding::inflate) { v, o, _ -> bind(v, o) }
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        b.rv.adapter = adapter
        b.swipe.setOnRefreshListener { load() }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun bind(v: ItemOrderBinding, o: Order) {
        v.tvCode.text = o.orderCode
        v.tvStatus.text = statusText(o.orderStatus)
        v.tvStatus.setBackgroundResource(statusBg(o.orderStatus))
        v.tvShop.text = "${o.shopName ?: ""} • ${o.createdAt.prettyTime()}"
        v.thumbs.renderThumbs(o.items)
        v.tvItems.text = o.items?.joinToString(", ") { "${it.name} x${it.qty}" } ?: ""
        v.tvTotal.text = tr("Total ${rupee(o.totalAmount)}", "कुल ${rupee(o.totalAmount)}")
        v.root.setOnClickListener {
            startActivity(Intent(requireContext(), OrderTrackingActivity::class.java)
                .putExtra(OrderTrackingActivity.EXTRA_ID, o.id))
        }
        v.btnReorder.setOnClickListener { reorder(v, o) }
    }

    private fun reorder(v: ItemOrderBinding, o: Order) {
        v.btnReorder.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.reorder(o.id) }
            v.btnReorder.isEnabled = true
            r.onSuccess { handleReorder(it) }.onFailure { fail(it) }
        }
    }

    private fun handleReorder(r: ReorderResponse) {
        val ctx = requireContext()
        if (!r.storeOpen) { ctx.errorDialog(tr("This shop is closed right now. Try again later.", "यह दुकान अभी बंद है। बाद में कोशिश करें।")); return }
        if (r.available.isEmpty()) { ctx.errorDialog(tr("None of the items from this order are available right now.", "इस ऑर्डर का कोई सामान अभी उपलब्ध नहीं है।")); return }
        val go = {
            Cart.fill(r.available)
            startActivity(Intent(ctx, CartActivity::class.java))
        }
        if (r.unavailable.isEmpty()) go()
        else MaterialAlertDialogBuilder(ctx)
            .setTitle(tr("Some items are out of stock", "कुछ सामान खत्म है"))
            .setMessage(r.unavailable.joinToString("\n• ", prefix = "• ") + tr("\n\nAdd the remaining items to the cart?", "\n\nबाकी सामान कार्ट में डालें?"))
            .setPositiveButton(tr("Yes", "हाँ")) { _, _ -> go() }
            .setNegativeButton(tr("No", "नहीं"), null)
            .show()
    }

    private fun load() {
        if (adapter.items.isEmpty()) b.rv.adapter = skeleton
        b.swipe.isRefreshing = adapter.items.isNotEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.myOrders() }
            b.swipe.isRefreshing = false
            if (b.rv.adapter !== adapter) b.rv.adapter = adapter
            r.onSuccess {
                OfflineCache.save("my_orders", it)
                adapter.items = it
                b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("🧾", tr("You haven't placed any orders yet.", "आपने अभी तक कोई ऑर्डर नहीं किया है।"))
                b.tvEmpty.show(it.isEmpty())
            }.onFailure { e ->
                val cached = if (OfflineCache.usable(e))
                    OfflineCache.load("my_orders", object : TypeToken<List<Order>>() {}) else null
                if (cached != null) {
                    adapter.items = cached
                    b.tvEmpty.show(false)
                    OfflineCache.notice(requireContext())
                } else fail(e)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

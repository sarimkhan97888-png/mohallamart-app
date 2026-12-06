package com.mohallamart.app.ui.store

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.tabs.TabLayout
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.httpCode
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.databinding.FragmentStoreOrdersBinding
import com.mohallamart.app.databinding.ItemStoreOrderBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.statusBg
import com.mohallamart.app.util.statusText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Orders: Naye | Chalu | Poore. Har 15 sec auto-refresh. Card tap = poori detail. */
class StoreOrdersFragment : Fragment() {
    private var _b: FragmentStoreOrdersBinding? = null
    private val b get() = _b!!
    private lateinit var adapter: SimpleAdapter<Order, ItemStoreOrderBinding>
    private val skeleton by lazy { skeletonRow(3) }
    private val keys = listOf("new", "active", "completed")
    private val empties = listOf(tr("No new orders yet.", "अभी कोई नया ऑर्डर नहीं।"), tr("No orders in progress.", "कोई ऑर्डर चालू नहीं।"), tr("No completed orders yet.", "अभी कोई पूरा ऑर्डर नहीं।"))

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentStoreOrdersBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        listOf(tr("🆕 New", "🆕 नए"), tr("🛵 Active", "🛵 चालू"), tr("✅ Done", "✅ पूरे")).forEach { b.tabs.addTab(b.tabs.newTab().setText(it)) }
        adapter = SimpleAdapter<Order, ItemStoreOrderBinding>(ItemStoreOrderBinding::inflate) { v, o, _ -> bind(v, o) }
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        b.rv.adapter = adapter
        b.swipe.brand()
        b.swipe.setOnRefreshListener { viewLifecycleOwner.lifecycleScope.launch { load() } }
        b.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                adapter.items = emptyList()
                viewLifecycleOwner.lifecycleScope.launch { load() }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { load(); delay(15_000) }
            }
        }
    }

    private fun bind(v: ItemStoreOrderBinding, o: Order) {
        v.tvCode.text = o.orderCode
        v.tvStatus.text = statusText(o.orderStatus)
        v.tvStatus.setBackgroundResource(statusBg(o.orderStatus))
        v.tvCustomer.text = "👤 ${o.customerName ?: ""}"
        v.tvArea.text = "📍 ${o.customerAddress ?: ""}" + (o.distanceKm?.let { " • ${kmText(it)}" } ?: "")
        v.thumbs.renderThumbs(o.items)
        v.tvItems.text = o.items?.joinToString(", ") { it.name + (it.brand?.takeIf { x -> x.isNotBlank() }?.let { x -> " ($x)" } ?: "") + " x${it.qty}" } ?: ""
        val pay = when (o.paymentPref) { "UPI" -> "UPI"; "COD" -> tr("Cash", "कैश"); else -> "-" }
        v.tvTotal.text = "${rupee(o.totalAmount)} • $pay • ${o.createdAt.prettyTime()}"
        v.root.setOnClickListener {
            startActivity(Intent(requireContext(), StoreOrderDetailActivity::class.java)
                .putExtra(StoreOrderDetailActivity.EXTRA_ID, o.id))
        }
    }

    private suspend fun load() {
        val pos = b.tabs.selectedTabPosition.coerceAtLeast(0)
        if (adapter.items.isEmpty() && b.rv.adapter !== skeleton) b.rv.adapter = skeleton
        val r = apiCall { Net.api.storeOrders(keys[pos]) }
        if (_b == null) return
        b.swipe.isRefreshing = false
        if (b.rv.adapter !== adapter) b.rv.adapter = adapter
        r.onSuccess {
            val changed = adapter.items.map { o -> o.id } != it.map { o -> o.id }
            adapter.items = it
            if (changed) b.rv.scheduleLayoutAnimation()
            b.tvEmpty.emptyState(if (pos == 0) "🔔" else if (pos == 1) "🛵" else "✅", empties[pos]); b.tvEmpty.show(it.isEmpty())
            if (pos == 0) (activity as? StorePanelActivity)?.setOrdersBadge(it.size)
        }
            .onFailure {
                if (it.httpCode() == 401) fail(it)
                else { b.tvEmpty.text = it.userMessage(); b.tvEmpty.show(adapter.items.isEmpty()) }
            }
    }

    override fun onResume() {
        super.onResume()
        // detail screen se wapas aane par turant refresh
        if (_b != null) viewLifecycleOwner.lifecycleScope.launch { load() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

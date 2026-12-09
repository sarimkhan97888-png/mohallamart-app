package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.skeletonRow
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.brand
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorMatrix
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
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreInfo
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.FragmentListBinding
import com.mohallamart.app.databinding.ItemStoreBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import kotlinx.coroutines.launch

/** Stores tab: store chuno -> sirf usi dukaan ka saman dikhega. */
class StoresFragment : Fragment() {
    private var _b: FragmentListBinding? = null
    private val b get() = _b!!
    private lateinit var adapter: SimpleAdapter<StoreInfo, ItemStoreBinding>
    private val skeleton by lazy { skeletonRow(3) }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentListBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.tvHeader.text = tr("Shops near you", "आस-पास की दुकानें")
        b.swipe.brand()
        adapter = SimpleAdapter<StoreInfo, ItemStoreBinding>(ItemStoreBinding::inflate) { v, s, _ -> bind(v, s) }
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        b.rv.adapter = adapter
        b.swipe.setOnRefreshListener { load() }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun bind(v: ItemStoreBinding, s: StoreInfo) {
        v.img.loadUrl(s.shopPhotoUrl)
        v.img.colorFilter = if (s.isOpen) null else ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        v.img.alpha = if (s.isOpen) 1f else 0.75f
        v.tvName.text = (if (s.isFav == true) "❤️ " else "") + s.shopName
        v.tvArea.text = listOfNotNull(s.areaName, s.famousPlace).filter { it.isNotBlank() }
            .joinToString(" • ").ifEmpty { s.address ?: "" }
        v.tvBadge.text = if (s.isOpen) tr("Open", "खुली") else tr("Closed", "बंद")
        v.tvBadge.setBackgroundResource(if (s.isOpen) R.drawable.bg_badge_open else R.drawable.bg_badge_closed)
        var info = tr("${kmText(s.distanceKm)} • Delivery ${rupee(s.deliveryCharge ?: 0)}", "${kmText(s.distanceKm)} • डिलीवरी ${rupee(s.deliveryCharge ?: 0)}")
        if (s.minOrderAmount > 0) info += tr(" • Min ${rupee(s.minOrderAmount)}", " • न्यूनतम ${rupee(s.minOrderAmount)}")
        if (s.deliverable == false) info += tr(" • Too far", " • बहुत दूर")
        if (s.etaMin != null && s.isOpen) info += " • 🕒 ~${s.etaMin} " + tr("min", "मिनट")
        if ((s.ratingCount ?: 0) > 0) info += " • ⭐ ${"%.1f".format(java.util.Locale.US, s.ratingAvg ?: 0.0)} (${s.ratingCount})"
        v.tvInfo.text = info
        v.root.setOnClickListener {
            when {
                !s.isOpen -> MaterialAlertDialogBuilder(requireContext())
                    .setMessage(tr("This shop is closed right now.", "यह दुकान अभी बंद है।")).setPositiveButton(tr("OK", "ठीक है"), null).show()
                s.deliverable == false -> MaterialAlertDialogBuilder(requireContext())
                    .setMessage(tr("This shop delivers only up to ${s.maxDeliveryKm} km.", "यह दुकान केवल ${s.maxDeliveryKm} किमी तक डिलीवरी करती है।"))
                    .setPositiveButton(tr("OK", "ठीक है"), null).show()
                else -> startActivity(Intent(requireContext(), StoreCatalogActivity::class.java)
                    .putExtra(StoreCatalogActivity.EXTRA_STORE_ID, s.id)
                    .putExtra(StoreCatalogActivity.EXTRA_STORE_NAME, s.shopName))
            }
        }
    }

    private fun load() {
        val lat = Net.prefs.lat ?: return
        val lng = Net.prefs.lng ?: return
        if (adapter.items.isEmpty()) b.rv.adapter = skeleton
        b.swipe.isRefreshing = adapter.items.isNotEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.nearbyStores(lat, lng) }
            b.swipe.isRefreshing = false
            if (b.rv.adapter !== adapter) b.rv.adapter = adapter
            r.onSuccess {
                OfflineCache.save("nearby_stores", it)
                adapter.items = it
                b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("🏪", tr("There are no shops within 5 km of you yet.", "आपके 5 किमी के दायरे में अभी कोई दुकान नहीं है।"))
                b.tvEmpty.show(it.isEmpty())
            }.onFailure { e ->
                val cached = if (OfflineCache.usable(e))
                    OfflineCache.load("nearby_stores", object : TypeToken<List<StoreInfo>>() {}) else null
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

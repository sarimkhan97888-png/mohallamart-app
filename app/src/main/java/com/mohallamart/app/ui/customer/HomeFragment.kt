package com.mohallamart.app.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import com.google.gson.reflect.TypeToken
import com.mohallamart.app.util.OfflineCache
import com.mohallamart.app.util.VoiceSearch
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.ProductItem
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.FragmentHomeBinding
import com.mohallamart.app.databinding.ItemProductBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.brand
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.setupCategoryTiles
import com.mohallamart.app.util.show
import com.mohallamart.app.util.skeletonGrid
import com.mohallamart.app.util.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Home = aas-paas ki open dukaanon ka saman (har product ek baar, sabse paas wali dukaan se). */
class HomeFragment : Fragment() {
    private var _b: FragmentHomeBinding? = null
    private val b get() = _b!!
    private lateinit var adapter: SimpleAdapter<ProductItem, ItemProductBinding>
    private val skeleton by lazy { skeletonGrid(6) }
    private var category: String? = null
    private var query = ""
    private var searchJob: Job? = null
    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (_b != null) VoiceSearch.apply(b.etSearch, r)
    }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentHomeBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = ProductUi.adapter(requireContext(), showShop = true)
        b.rv.layoutManager = GridLayoutManager(requireContext(), 2)
        b.rv.adapter = adapter
        b.swipe.brand()
        b.etSearch.hint = tr("🔍  Search atta, tea, biscuits…", "🔍  आटा, चाय, बिस्कुट खोजें…")
        b.tvArea.setOnClickListener {
            startActivity(Intent(requireContext(), ProfileSetupActivity::class.java)
                .putExtra(ProfileSetupActivity.EXTRA_EDIT, true))
        }
        VoiceSearch.attach(b.etSearch) { voice.launch(it) }
        b.catBox.setupCategoryTiles { cat -> category = cat; load() }
        b.etSearch.doAfterTextChanged { t ->
            searchJob?.cancel()
            searchJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(400)
                query = t?.toString()?.trim().orEmpty()
                load()
            }
        }
        b.swipe.setOnRefreshListener { load() }
    }

    override fun onResume() {
        super.onResume()
        b.tvArea.text = "📍 ${Net.prefs.areaLabel()}  ▾"
        adapter.notifyDataSetChanged()      // Cart me hui badlaav dikhao
        load()
    }

    private fun load() {
        val lat = Net.prefs.lat ?: return
        val lng = Net.prefs.lng ?: return
        if (adapter.items.isEmpty()) b.rv.adapter = skeleton      // pehli baar: shimmer
        b.tvEmpty.show(false)
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.nearbyProducts(lat, lng, query.ifBlank { null }, category) }
            if (_b == null) return@launch
            b.swipe.isRefreshing = false
            if (b.rv.adapter !== adapter) b.rv.adapter = adapter
            val plain = query.isBlank() && category == null
            r.onSuccess {
                if (plain) OfflineCache.save("home_products", it)
                adapter.items = it
                b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("🛒", tr("No shop is open near you right now, or this item wasn't found.",
                    "आपके आस-पास अभी कोई दुकान खुली नहीं है या यह सामान नहीं मिला।"))
                b.tvEmpty.show(it.isEmpty())
            }.onFailure { e ->
                val cached = if (plain && OfflineCache.usable(e))
                    OfflineCache.load("home_products", object : TypeToken<List<ProductItem>>() {}) else null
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

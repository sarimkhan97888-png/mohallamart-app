package com.mohallamart.app.ui.customer

import android.content.Intent
import android.os.Bundle
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityStoreCatalogBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.setupCategoryTiles
import com.mohallamart.app.util.show
import com.mohallamart.app.util.skeletonGrid
import com.mohallamart.app.util.slideShow
import com.mohallamart.app.util.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ek dukaan ka poora catalog (search + category + cart). */
class StoreCatalogActivity : BaseActivity() {

    companion object {
        const val EXTRA_STORE_ID = "store_id"
        const val EXTRA_STORE_NAME = "store_name"
    }

    private lateinit var b: ActivityStoreCatalogBinding
    private var storeId = 0L
    private var isOpen = true
    private var category: String? = null
    private var query = ""
    private var searchJob: Job? = null
    private var fav = false
    private val voice = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        com.mohallamart.app.util.VoiceSearch.apply(b.etSearch, r)
    }
    private val adapter by lazy { ProductUi.adapter(this, showShop = false) { isOpen } }
    private val skeleton by lazy { skeletonGrid(6) }
    private val cartListener: () -> Unit = { updateCartBar() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityStoreCatalogBinding.inflate(layoutInflater)
        setContentView(b.root)
        storeId = intent.getLongExtra(EXTRA_STORE_ID, 0L)
        if (storeId == 0L) { finish(); return }
        b.tvTitle.text = "←  " + (intent.getStringExtra(EXTRA_STORE_NAME) ?: tr("Shop", "दुकान"))
        b.tvTitle.setOnClickListener { finish() }
        b.etSearch.hint = tr("🔍  Search in this shop", "🔍  इस दुकान में खोजें")
        b.tvCartGo.text = tr("View Cart  ›", "कार्ट देखें  ›")

        b.rv.layoutManager = GridLayoutManager(this, 2)
        b.rv.adapter = adapter
        com.mohallamart.app.util.VoiceSearch.attach(b.etSearch) { voice.launch(it) }
        b.tvFav.setOnClickListener { toggleFav() }
        renderFav()
        b.tvInfo.setOnClickListener {
            startActivity(Intent(this, ReviewsActivity::class.java)
                .putExtra(ReviewsActivity.EXTRA_STORE_ID, storeId)
                .putExtra(ReviewsActivity.EXTRA_STORE_NAME, intent.getStringExtra(EXTRA_STORE_NAME)))
        }
        b.catBox.setupCategoryTiles { cat -> category = cat; load() }
        b.etSearch.doAfterTextChanged { t ->
            searchJob?.cancel()
            searchJob = lifecycleScope.launch {
                delay(400)
                query = t?.toString()?.trim().orEmpty()
                load()
            }
        }
        b.cartBar.setOnClickListener { startActivity(Intent(this, CartActivity::class.java)) }
        load()
    }

    override fun onStart() {
        super.onStart()
        Cart.addListener(cartListener)
        updateCartBar()
        if (b.rv.adapter != null) adapter.notifyDataSetChanged()   // CartActivity me badli quantity dikhao
    }

    override fun onStop() {
        super.onStop()
        Cart.removeListener(cartListener)
    }

    private fun updateCartBar() {
        val n = Cart.count()
        b.cartBar.slideShow(n > 0)
        if (n > 0) b.tvCartInfo.text = "🛒 $n " + tr("item(s)", "सामान") + " • ${rupee(Cart.subtotal())}"
    }

    private fun renderFav() {
        b.tvFav.text = if (fav) "❤️ " + tr("Favourite shop", "पसंदीदा दुकान") else "🤍 " + tr("Add to favourites", "पसंदीदा में जोड़ें")
    }

    private fun toggleFav() {
        val want = !fav
        fav = want; renderFav()
        b.tvFav.animate().scaleX(1.15f).scaleY(1.15f).setDuration(120).withEndAction { b.tvFav.animate().scaleX(1f).scaleY(1f).setDuration(160).start() }.start()
        lifecycleScope.launch {
            val r = apiCall { if (want) Net.api.addFavorite(storeId) else Net.api.removeFavorite(storeId) }
            r.onFailure { fav = !want; renderFav(); fail(it) }
        }
    }

    private fun load() {
        if (adapter.items.isEmpty()) b.rv.adapter = skeleton
        b.tvEmpty.show(false)
        lifecycleScope.launch {
            val r = apiCall { Net.api.catalog(storeId, query.ifBlank { null }, category) }
            if (b.rv.adapter !== adapter) b.rv.adapter = adapter
            r.onSuccess { c ->
                isOpen = c.store.isOpen
                val s = c.store
                var info = "${if (isOpen) tr("🟢 Open", "🟢 खुली") else tr("🔴 Closed", "🔴 बंद")} • ${kmText(s.distanceKm)} • " +
                    tr("Delivery", "डिलीवरी") + " ${rupee(s.deliveryCharge ?: 0)}"
                if (s.minOrderAmount > 0) info += " • " + tr("Min", "न्यूनतम") + " ${rupee(s.minOrderAmount)}"
                info += if ((s.ratingCount ?: 0) > 0) " • ⭐ ${"%.1f".format(java.util.Locale.US, s.ratingAvg ?: 0.0)} (${s.ratingCount}) ›"
                        else " • " + tr("No reviews yet", "अभी कोई रिव्यू नहीं")
                if (s.etaMin != null && isOpen) info += " • 🕒 ~${s.etaMin} " + tr("min", "मिनट")
                if (s.closesAt != null && isOpen) info += " • " + tr("closes ${s.closesAt}", "${s.closesAt} बंद")
                b.tvInfo.text = info
                fav = s.isFav == true
                renderFav()
                adapter.items = c.products
                b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("🔍", tr("This item wasn't found in this shop.", "यह सामान इस दुकान में नहीं मिला।"))
                b.tvEmpty.show(c.products.isEmpty())
            }.onFailure { fail(it) }
        }
    }
}

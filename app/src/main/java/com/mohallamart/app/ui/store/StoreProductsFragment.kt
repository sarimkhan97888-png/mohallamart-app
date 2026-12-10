package com.mohallamart.app.ui.store

import com.mohallamart.app.util.skeletonRow
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.brand
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.MmDialog
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import android.view.WindowManager
import com.mohallamart.app.util.tr
import android.app.Activity
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.R
import com.mohallamart.app.data.InvRef
import com.mohallamart.app.data.InventoryItem
import com.mohallamart.app.data.InventoryPatchIn
import com.mohallamart.app.data.MasterProduct
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.NewProductIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.AddFromMasterIn
import com.mohallamart.app.data.CatalogItem
import com.mohallamart.app.data.httpCode
import com.mohallamart.app.databinding.DialogAddProductBinding
import com.mohallamart.app.databinding.FragmentStoreProductsBinding
import com.mohallamart.app.databinding.ItemInventoryBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.Categories
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.uploadPhoto
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Products: scan -> auto-fill (naam, unit, photo) -> sirf price daalo. In stock / Out of stock toggle. */
class StoreProductsFragment : Fragment() {
    companion object {
        /** "Add items" tab: catalog se price daalo & add, ya scan / manual. */
        fun newAddMode() = StoreProductsFragment().apply { arguments = Bundle().apply { putBoolean("add", true) } }
    }
    private val addMode get() = arguments?.getBoolean("add") == true
    private var category = "ALL"
    private var offset = 0
    private var loadingMore = false
    private var endReached = false
    private lateinit var catAdapter: SimpleAdapter<CatalogItem, com.mohallamart.app.databinding.ItemCatalogAddBinding>
    private var _b: FragmentStoreProductsBinding? = null
    private val b get() = _b!!
    private lateinit var adapter: SimpleAdapter<InventoryItem, ItemInventoryBinding>
    private val skeleton by lazy { skeletonRow(4) }
    private var query = ""
    private var searchJob: Job? = null
    private var dlg: DialogAddProductBinding? = null
    private var dlgImageUrl: String? = null
    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (_b != null) com.mohallamart.app.util.VoiceSearch.apply(b.etSearch, r)
    }

    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringExtra(ScannerActivity.EXTRA_CODE)?.let { lookup(it) }
        }
    }
    private val pickLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uploadDialogPhoto(uri)
    }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentStoreProductsBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = SimpleAdapter<InventoryItem, ItemInventoryBinding>(ItemInventoryBinding::inflate) { v, item, _ -> bind(v, item) }
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        b.rv.adapter = adapter
        b.swipe.brand()
        if (addMode) setupAddMode() else b.addBar.show(false)
        b.btnScan.text = tr("📷 Scan & Add", "📷 स्कैन करें & जोड़ें")
        b.btnManual.text = tr("✍️ No barcode", "✍️ बिना बारकोड")
        b.etSearch.hint = tr("🔍  Search your products", "🔍  अपने प्रोडक्ट खोजें")
        b.swipe.setOnRefreshListener { loadList() }
        b.btnScan.setOnClickListener {
            // Render free server so jata hai: scan ke dauran use jaga do (jawab ignore)
            viewLifecycleOwner.lifecycleScope.launch { runCatching { Net.api.health().close() } }
            scanLauncher.launch(Intent(requireContext(), ScannerActivity::class.java)) }
        b.btnManual.setOnClickListener { showAddDialog("MM" + System.currentTimeMillis(), null, null, false, null) }
        com.mohallamart.app.util.VoiceSearch.attach(b.etSearch) { voice.launch(it) }
        b.etSearch.doAfterTextChanged { t ->
            searchJob?.cancel()
            searchJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(400)
                query = t?.toString()?.trim().orEmpty()
                loadList()
            }
        }
        loadList()
    }

    // ---------------- "Add items" tab ----------------
    private fun setupAddMode() {
        b.tvAddTitle.show(true)
        b.tvAddTitle.text = "➕ " + tr("Add products to your shop", "अपनी दुकान में प्रोडक्ट जोड़ें")
        b.chipScroll.show(true)
        b.etSearch.hint = tr("🔍  Search all products (name or brand)", "🔍  सारे प्रोडक्ट खोजें (नाम या ब्रांड)")
        catAdapter = SimpleAdapter(com.mohallamart.app.databinding.ItemCatalogAddBinding::inflate) { v, item, _ -> bindCatalog(v, item) }
        val lm = LinearLayoutManager(requireContext())
        b.rv.layoutManager = lm
        b.rv.adapter = catAdapter
        b.rv.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                if (dy > 0 && !loadingMore && !endReached && lm.findLastVisibleItemPosition() >= catAdapter.items.size - 6) loadCatalog(more = true)
            }
        })
        val cats = listOf("ALL") + Categories.all
        cats.forEach { code ->
            val chip = com.google.android.material.chip.Chip(requireContext()).apply {
                text = if (code == "ALL") tr("All", "सभी") else Categories.label(code)
                isCheckable = true; isChecked = code == "ALL"
                setOnClickListener {
                    category = code
                    for (i in 0 until b.chips.childCount) (b.chips.getChildAt(i) as com.google.android.material.chip.Chip).isChecked = (i == cats.indexOf(code))
                    loadCatalog(more = false)
                }
            }
            b.chips.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = 8 })
        }
    }

    private fun bindCatalog(v: com.mohallamart.app.databinding.ItemCatalogAddBinding, item: CatalogItem) {
        v.img.loadUrl(item.imageUrl)
        v.tvName.text = listOfNotNull(item.brand?.takeIf { it.isNotBlank() && !item.name.startsWith(it, true) }, item.name).joinToString(" ")
        v.tvMeta.text = listOfNotNull(item.unit, if (item.mrp > 0) "MRP ${rupee(item.mrp)}" else null).joinToString(" • ")
        v.btnAdd.text = "➕ " + tr("Add", "जोड़ें")
        v.btnAdd.isEnabled = true
        val open = { showAddPopup(item) { removeCatalogRow(v, item) } }
        v.btnAdd.setOnClickListener { open() }
        v.root.setOnClickListener { open() }
        v.root.alpha = 1f; v.root.translationX = 0f
    }

    private fun removeCatalogRow(v: com.mohallamart.app.databinding.ItemCatalogAddBinding, item: CatalogItem) {
        v.root.animate().alpha(0f).translationX(160f).setDuration(260).withEndAction {
            if (_b != null) {
                catAdapter.items = catAdapter.items.filter { it.masterId != item.masterId }
                b.tvEmpty.show(catAdapter.items.isEmpty())
            }
        }.start()
    }

    /** Catalog ka saman tap karo -> naam, price, quantity badlo -> Add. */
    private fun showAddPopup(item: CatalogItem, onAdded: () -> Unit) {
        val ctx = requireContext()
        val v = com.mohallamart.app.databinding.DialogEditProductBinding.inflate(layoutInflater)
        val shown = listOfNotNull(item.brand?.takeIf { it.isNotBlank() && !item.name.startsWith(it, true) }, item.name).joinToString(" ")
        v.tvTitle.text = "➕ " + tr("Add to my shop", "मेरी दुकान में जोड़ें")
        v.lblName.text = "🏷️ " + tr("Product name (you can change)", "प्रोडक्ट का नाम (बदल सकते हैं)")
        v.etName.setText(shown)
        v.lblPrice.text = "💰 " + tr("Your selling price", "आपकी बिक्री कीमत") + (if (item.mrp > 0) "  (MRP ${rupee(item.mrp)})" else "")
        v.lblStock.text = "📦 " + tr("Quantity in stock (leave empty = don't track)", "स्टॉक में मात्रा (खाली = गिनती नहीं)")
        v.etPrice.setText("")
        v.etStock.setText("")
        v.swStock.show(false); v.btnDelete.show(false)
        v.lblBulk.show(false); (v.etBulkQty.parent as View).show(false); v.tvBulkPreview.show(false)
        v.btnNo.text = tr("Cancel", "रद्द करें")
        v.btnYes.text = "➕ " + tr("Add", "जोड़ें")
        val d = android.app.Dialog(ctx)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        d.setContentView(v.root)
        d.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((ctx.resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        v.btnNo.setOnClickListener { d.dismiss() }
        v.btnYes.setOnClickListener {
            val p = v.etPrice.text.toString().toIntOrNull()
            val nm = v.etName.text.toString().trim()
            val stockTxt = v.etStock.text.toString().trim()
            val stock = stockTxt.toIntOrNull()
            when {
                nm.length < 2 -> { ctx.toast(tr("Enter product name", "प्रोडक्ट का नाम डालें")); shake(v.etName) }
                p == null || p <= 0 || p > 100000 -> { ctx.toast(tr("Enter your selling price first", "पहले अपनी बिक्री कीमत डालें")); shake(v.etPrice) }
                item.mrp > 0 && p > item.mrp -> { ctx.toast(tr("Price can't be more than MRP (${rupee(item.mrp)})", "कीमत एमआरपी (${rupee(item.mrp)}) से ज़्यादा नहीं हो सकती")); shake(v.etPrice) }
                stockTxt.isNotEmpty() && stock == null -> ctx.toast(tr("Enter a valid quantity", "सही मात्रा डालें"))
                else -> {
                    v.btnYes.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        apiCall { Net.api.addFromMaster(AddFromMasterIn(item.masterId, p, null, customName = nm.takeIf { it != shown }, stockQty = stock)) }
                            .onSuccess {
                                d.dismiss()
                                if (_b == null) return@onSuccess
                                onAdded()
                                ctx.toast(tr("$nm added — see it in the Products tab", "$nm जुड़ गया — प्रोडक्ट टैब में देखें"))
                            }
                            .onFailure { v.btnYes.isEnabled = true; if (_b != null) fail(it) }
                    }
                }
            }
        }
        d.show()
        v.card.alpha = 0f; v.card.translationY = 40f
        v.card.animate().alpha(1f).translationY(0f).setDuration(240).start()
    }

    private fun shake(view: View) {
        view.animate().translationX(14f).setDuration(50).withEndAction {
            view.animate().translationX(-14f).setDuration(80).withEndAction { view.animate().translationX(0f).setDuration(50).start() }.start()
        }.start()
    }

    private fun loadCatalog(more: Boolean) {
        if (_b == null || loadingMore) return
        if (!more) { offset = 0; endReached = false }
        loadingMore = true
        if (!more && catAdapter.items.isEmpty()) b.swipe.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.storeBrowse(query.ifBlank { null }, category.takeIf { it != "ALL" }, offset) }
            loadingMore = false
            if (_b == null) return@launch
            b.swipe.isRefreshing = false
            r.onSuccess { list ->
                offset += list.size
                if (list.size < 60) endReached = true
                catAdapter.items = if (more) catAdapter.items + list else list
                if (!more) b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("🎉", tr("Nothing more to add here.\nUse Scan or No barcode for other items.", "यहाँ जोड़ने को और कुछ नहीं।\nदूसरे सामान के लिए स्कैन या बिना बारकोड इस्तेमाल करें।"))
                b.tvEmpty.show(catAdapter.items.isEmpty())
            }.onFailure { fail(it) }
        }
    }

    // ---------------- list ----------------
    private fun loadList() {
        if (_b == null) return
        if (addMode) { loadCatalog(more = false); return }
        if (adapter.items.isEmpty()) b.rv.adapter = skeleton
        b.swipe.isRefreshing = adapter.items.isNotEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.myInventory(query.ifBlank { null }) }
            if (_b == null) return@launch
            b.swipe.isRefreshing = false
            if (b.rv.adapter !== adapter) b.rv.adapter = adapter
            r.onSuccess {
                adapter.items = it
                b.rv.scheduleLayoutAnimation()
                b.tvEmpty.emptyState("📦", tr("No products yet.\nOpen the “Add items” tab to add products.", "अभी कोई प्रोडक्ट नहीं।\n“जोड़ें” टैब खोलकर प्रोडक्ट जोड़ें।"))
                b.tvEmpty.show(it.isEmpty())
            }.onFailure { fail(it) }
        }
    }

    private fun bind(v: ItemInventoryBinding, item: InventoryItem) {
        v.img.loadUrl(item.imageUrl)
        v.img.alpha = if (item.inStock) 1f else 0.45f
        v.tvName.text = listOfNotNull(item.brand?.takeIf { it.isNotBlank() && !item.name.startsWith(it, true) }, item.name).joinToString(" ")
        v.tvMeta.text = listOfNotNull(item.unit?.takeIf { it.isNotBlank() }, item.stockQty?.let { tr("Qty $it", "मात्रा $it") }).joinToString(" • ")
        v.tvPrice.text = rupee(item.price)
        v.tvStock.text = when {
            !item.inStock -> "⛔ " + tr("Out of stock", "स्टॉक खत्म")
            item.lowStock == true -> "⚠️ " + tr("Low stock", "स्टॉक कम")
            else -> "✅ " + tr("In stock", "स्टॉक में")
        }
        v.tvStock.setTextColor(Color.parseColor(if (!item.inStock) "#D32F2F" else if (item.lowStock == true) "#E65100" else "#2E7D32"))
        v.root.setOnClickListener { editPrice(item) }
        v.root.setOnLongClickListener { confirmDelete(item); true }
    }

    private fun patch(id: Long, body: InventoryPatchIn) {
        viewLifecycleOwner.lifecycleScope.launch {
            apiCall { Net.api.patchInventory(id, body) }.onFailure { fail(it) }
            loadList()
        }
    }

    /** Price + stock quantity + bulk offer (jaise 10 ke Rs 140) ek hi themed popup me. */
    private fun editPrice(item: InventoryItem) {
        val ctx = requireContext()
        val v = com.mohallamart.app.databinding.DialogEditProductBinding.inflate(layoutInflater)
        v.tvTitle.text = "✏️ " + tr("Edit product", "प्रोडक्ट बदलें")
        v.lblName.text = "🏷️ " + tr("Product name", "प्रोडक्ट का नाम")
        v.etName.setText(item.name)
        v.swStock.text = tr("Available (In stock)", "उपलब्ध (स्टॉक में)")
        v.swStock.isChecked = item.inStock
        v.btnDelete.text = "🗑️ " + tr("Remove from my shop", "मेरी दुकान से हटाएँ")
        lateinit var dRef: android.app.Dialog
        v.btnDelete.setOnClickListener { dRef.dismiss(); confirmDelete(item) }
        v.lblPrice.text = "💰 " + tr("Selling price", "बिक्री कीमत")
        v.lblStock.text = "📦 " + tr("Quantity in stock (leave empty = don't track)", "स्टॉक में मात्रा (खाली = गिनती नहीं)")
        v.lblBulk.text = "🏷️ " + tr("Bulk offer (optional)", "बल्क ऑफ़र (वैकल्पिक)")
        v.tvFor.text = tr("for ₹", "के ₹")
        v.etBulkQty.hint = tr("Qty", "मात्रा")
        v.etBulkPrice.hint = tr("Total", "कुल")
        v.etPrice.setText(item.price.toString())
        v.etStock.setText(item.stockQty?.toString() ?: "")
        v.etBulkQty.setText(item.bulkQty?.toString() ?: "")
        v.etBulkPrice.setText(item.bulkPrice?.toString() ?: "")
        v.btnNo.text = tr("Cancel", "रद्द करें")
        v.btnYes.text = tr("Save", "सहेजें")
        fun preview() {
            val q = v.etBulkQty.text.toString().toIntOrNull(); val bp = v.etBulkPrice.text.toString().toIntOrNull()
            val p = v.etPrice.text.toString().toIntOrNull() ?: item.price
            v.tvBulkPreview.text = when {
                q != null && bp != null && q >= 2 && bp < q * p -> tr("Customers see: $q for ${rupee(bp)} (saves ${rupee(q * p - bp)})", "ग्राहक को दिखेगा: $q के ${rupee(bp)} (${rupee(q * p - bp)} की बचत)")
                q != null || bp != null -> tr("Bulk total must be less than qty × price", "बल्क कुल, मात्रा × कीमत से कम होना चाहिए")
                else -> ""
            }
        }
        v.etBulkQty.doAfterTextChanged { preview() }; v.etBulkPrice.doAfterTextChanged { preview() }; v.etPrice.doAfterTextChanged { preview() }
        preview()
        val d = android.app.Dialog(ctx)
        dRef = d
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        d.setContentView(v.root)
        d.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((ctx.resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        v.btnNo.setOnClickListener { d.dismiss() }
        v.btnYes.setOnClickListener {
            val p = v.etPrice.text.toString().toIntOrNull()
            val newName = v.etName.text.toString().trim()
            val stockTxt = v.etStock.text.toString().trim()
            val stock = stockTxt.toIntOrNull()
            val bq = v.etBulkQty.text.toString().toIntOrNull(); val bp = v.etBulkPrice.text.toString().toIntOrNull()
            when {
                newName.length < 2 -> ctx.toast(tr("Enter product name", "प्रोडक्ट का नाम डालें"))
                p == null || p < 0 || p > 100000 -> ctx.toast(tr("Enter a valid price", "सही कीमत डालें"))
                item.mrp > 0 && p > item.mrp -> ctx.toast(tr("Price can't be more than MRP (${rupee(item.mrp)})", "कीमत एमआरपी (${rupee(item.mrp)}) से ज़्यादा नहीं हो सकती"))
                stockTxt.isNotEmpty() && stock == null -> ctx.toast(tr("Enter a valid quantity", "सही मात्रा डालें"))
                (bq == null) != (bp == null) -> ctx.toast(tr("Fill both bulk quantity and bulk total, or leave both empty", "बल्क की मात्रा और कुल दोनों भरें, या दोनों खाली छोड़ें"))
                bq != null && bp != null && (bq < 2 || bp >= bq * p) -> ctx.toast(tr("Bulk total must be less than qty × price", "बल्क कुल, मात्रा × कीमत से कम होना चाहिए"))
                else -> {
                    d.dismiss()
                    patch(item.inventoryId, InventoryPatchIn(
                        customName = newName.takeIf { it != item.name },
                        inStock = v.swStock.isChecked.takeIf { it != item.inStock },
                        customPrice = if (p != item.price) p else null,
                        stockQty = stock.takeIf { it != item.stockQty },
                        clearStock = if (stockTxt.isEmpty() && item.stockQty != null) true else null,
                        bulkQty = bq.takeIf { bq != null && (bq != item.bulkQty || bp != item.bulkPrice) },
                        bulkPrice = bp.takeIf { bq != null && (bq != item.bulkQty || bp != item.bulkPrice) },
                        clearBulk = if (bq == null && item.bulkQty != null) true else null))
                }
            }
        }
        d.show()
        v.card.alpha = 0f; v.card.translationY = 40f
        v.card.animate().alpha(1f).translationY(0f).setDuration(240).start()
    }

    private fun confirmDelete(item: InventoryItem) {
        MmDialog.show(requireContext(), "🗑️", tr("Remove product?", "प्रोडक्ट हटाएँ?"),
            tr("Remove '${item.name}' from your shop?", "'${item.name}' को अपनी दुकान से हटाएँ?"),
            tr("Yes, remove", "हाँ, हटाएँ"), tr("No", "नहीं"), danger = true) {
            viewLifecycleOwner.lifecycleScope.launch {
                apiCall { Net.api.deleteInventory(item.inventoryId) }.onFailure { fail(it) }
                loadList()
            }
        }
    }

    // ---------------- barcode -> add popup ----------------
    private fun lookup(code: String) {
        if (_b == null) return
        val ld = Loading.show(requireContext(), tr("Looking up the product…", "प्रोडक्ट खोज रहे हैं…"))
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { Net.api.byBarcode(code) }
            ld.dismiss()
            if (_b == null) return@launch
            r.onSuccess { res ->
                if (!res.found) {
                    val net = (res.checked ?: 0) > 0 && (res.reachable ?: 0) == 0
                    val msg = if (net) tr("Our product databases couldn't be reached right now, so no details were found. Fill them in by hand — they'll be saved for next time.",
                        "प्रोडक्ट डेटाबेस अभी नहीं मिल पाए, इसलिए जानकारी नहीं मिली। हाथ से भर दें — अगली बार के लिए सेव हो जाएगा।")
                    else tr("Barcode $code isn't in the online databases. Fill in the name once — it will be saved for all shops.",
                        "बारकोड $code ऑनलाइन डेटाबेस में नहीं है। नाम एक बार भर दें — सभी दुकानों के लिए सेव हो जाएगा।")
                    requireContext().requireContext().toast(msg)
                }
                showAddDialog(code, if (res.found) res.product else null, res.alreadyInShop, res.fromWeb == true, res.suggestedPrice)
            }.onFailure {
                if (it.httpCode() == 0) MmDialog.show(requireContext(), "📡", tr("No connection", "कनेक्शन नहीं"),
                    tr("Couldn't reach the server. It may be waking up (can take up to a minute). Try the scan again.", "सर्वर तक नहीं पहुँचे। वह जाग रहा हो सकता है (एक मिनट लग सकता है)। फिर स्कैन करें।"),
                    tr("OK", "ठीक है"))
                else fail(it)
            }
        }
    }

    private fun showAddDialog(barcode: String, master: MasterProduct?, existing: InvRef?, fromWeb: Boolean, suggested: Int? = null) {
        val ctx = requireContext()
        val d = DialogAddProductBinding.inflate(layoutInflater)
        dlg = d
        dlgImageUrl = master?.imageUrl
        val sheetRef = arrayOfNulls<BottomSheetDialog>(1)
        d.spCategory.adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, Categories.all.map { Categories.label(it) })

        if (master != null) {
            d.tvDlgTitle.text = tr("Add to My Shop", "मेरी दुकान में जोड़ें")
            d.tvDlgInfo.text = when {
                existing != null -> tr("This product is already in your shop. Its price will be updated.", "यह प्रोडक्ट आपकी दुकान में पहले से है। कीमत अपडेट हो जाएगी।")
                fromWeb -> tr("Name and photo found online ✅ Just enter your price.", "इंटरनेट से नाम और फ़ोटो मिल गई ✅ बस अपनी कीमत डालें।")
                else -> tr("Found in the catalog ✅ Just enter your price.", "कैटलॉग में मिल गया ✅ बस अपनी कीमत डालें।")
            } + (if (existing == null && suggested != null && suggested != master.mrp)
                "\n" + tr("Other shops sell it around ${rupee(suggested)}.", "दूसरी दुकानें इसे लगभग ${rupee(suggested)} में बेचती हैं।") else "")
            d.etName.setText(master.name); d.etName.isEnabled = false
            d.etUnit.setText(master.unit ?: ""); d.etUnit.isEnabled = master.unit.isNullOrBlank()   // khaali ho to bharne do
            d.spCategory.setSelection(Categories.all.indexOf(master.category).coerceAtLeast(0))
            d.spCategory.isEnabled = Categories.all.indexOf(master.category) < 0
            if (d.etName.text.isNullOrBlank()) d.etName.isEnabled = true
            d.etMrp.setText(if (master.mrp > 0) master.mrp.toString() else "")
            d.etMrp.isEnabled = master.mrp == 0          // MRP pata ho to badalne nahi dete
            d.etPrice.setText((existing?.customPrice ?: suggested ?: master.mrp.takeIf { it > 0 })?.toString() ?: "")
            d.ivProduct.loadUrl(master.imageUrl)
            // photo na mili ho to dukaandaar khud laga sake
            val noPhoto = master.imageUrl.isNullOrBlank()
            d.btnPhoto.show(noPhoto)
            if (noPhoto) {
                d.btnPhoto.text = tr("📷 Add product photo", "📷 प्रोडक्ट की फ़ोटो लगाएँ")
                d.btnPhoto.setOnClickListener { pickLauncher.launch("image/*") }
            }
        } else {
            d.tvDlgTitle.text = tr("New Product Entry", "नया प्रोडक्ट जोड़ें")
            d.tvDlgInfo.text = tr("This barcode isn't in the catalog. Fill in the details — it will help other shops too.", "यह बारकोड कैटलॉग में नहीं है। विवरण भरें, यह दूसरी दुकानों के भी काम आएगा।")
            d.btnPhoto.setOnClickListener { pickLauncher.launch("image/*") }
            setupSuggestions(d, barcode, sheetRef)
        }

        d.btnSave.text = tr("Save to Shop", "दुकान में सहेजें")
        val sheet = BottomSheetDialog(ctx)
        sheetRef[0] = sheet
        sheet.setContentView(d.root)
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        d.btnClose.setOnClickListener { sheet.dismiss() }          // ✕ se band
        d.btnSave.setOnClickListener { save(sheet, d, barcode, master) }
        sheet.setOnDismissListener { dlg = null }
        sheet.show()
    }

    private fun save(sheet: BottomSheetDialog, d: DialogAddProductBinding, barcode: String, master: MasterProduct?) {
        val name = d.etName.text.toString().trim()
        val unit = d.etUnit.text.toString().trim()
        val mrp = d.etMrp.text.toString().trim().toIntOrNull() ?: 0
        val price = d.etPrice.text.toString().trim().toIntOrNull()
        d.tilName.error = null; d.tilUnit.error = null; d.tilMrp.error = null; d.tilPrice.error = null
        var ok = true
        if (name.length < 2) { d.tilName.error = tr("Enter the name", "नाम लिखें"); ok = false }
        if (unit.isEmpty()) { d.tilUnit.error = tr("Enter the unit (500 g, 1 kg…)", "इकाई लिखें (500 ग्राम, 1 किग्रा…)"); ok = false }
        if (price == null) { d.tilPrice.error = tr("Enter your selling price", "अपनी बिक्री कीमत डालें"); ok = false }
        else if (mrp > 0 && price > mrp) { d.tilPrice.error = tr("Price can't be more than MRP (${rupee(mrp)})", "कीमत एमआरपी (${rupee(mrp)}) से ज़्यादा नहीं हो सकती"); ok = false }
        if (!ok || price == null) return

        val category = Categories.all[d.spCategory.selectedItemPosition.coerceIn(0, Categories.all.size - 1)]
        val btn = d.btnSave
        btn.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall {
                if (master != null) {
                    Net.api.addFromMaster(AddFromMasterIn(master.id, price, if (mrp > 0 && master.mrp == 0) mrp else null,
                        if (master.imageUrl.isNullOrBlank()) dlgImageUrl else null))
                } else {
                    Net.api.newProduct(NewProductIn(barcode, name, null, unit, category, mrp, price, dlgImageUrl))
                }
            }
            btn.isEnabled = true
            r.onSuccess {
                sheet.dismiss()
                context?.toast(tr("Added to your shop ✅", "दुकान में जुड़ गया ✅"))
                loadList()
            }.onFailure { fail(it) }
        }
    }

    /** Naam likhte hi catalog ke milte-julte products chips me; chip dabao to sab auto-fill. */
    private fun setupSuggestions(d: DialogAddProductBinding, barcode: String, sheetRef: Array<BottomSheetDialog?>) {
        var job: Job? = null
        d.etName.doAfterTextChanged { t ->
            job?.cancel()
            val q = t?.toString()?.trim().orEmpty()
            if (q.length < 3) { d.tvSuggest.show(false); d.scrollSuggest.show(false); return@doAfterTextChanged }
            job = viewLifecycleOwner.lifecycleScope.launch {
                delay(450)
                apiCall { Net.api.suggestProducts(q) }.onSuccess { list ->
                    if (_b == null || dlg !== d) return@onSuccess
                    d.chipSuggest.removeAllViews()
                    list.take(8).forEach { m ->
                        d.chipSuggest.addView(com.google.android.material.chip.Chip(requireContext()).apply {
                            text = listOfNotNull(m.name, m.unit?.takeIf { it.isNotBlank() }).joinToString(" • ")
                            setOnClickListener {
                                sheetRef[0]?.dismiss()
                                showAddDialog(barcode, m, null, false, null)
                            }
                        })
                    }
                    d.tvSuggest.text = tr("Already in the catalog? Tap to fill everything:", "कैटलॉग में पहले से है? दबाकर सब भरें:")
                    d.tvSuggest.show(list.isNotEmpty()); d.scrollSuggest.show(list.isNotEmpty())
                }
            }
        }
    }

    private fun uploadDialogPhoto(uri: Uri) {
        val d = dlg ?: return
        d.btnPhoto.isEnabled = false
        d.btnPhoto.text = tr("Uploading…", "अपलोड हो रही है…")
        Glide.with(this).load(uri).centerCrop().into(d.ivProduct)
        viewLifecycleOwner.lifecycleScope.launch {
            uploadPhoto(requireContext(), uri)
                .onSuccess { dlgImageUrl = it; d.btnPhoto.text = tr("📷 Change photo", "📷 फ़ोटो बदलें") }
                .onFailure {
                    dlgImageUrl = null
                    d.ivProduct.setImageResource(R.drawable.ic_placeholder)
                    d.btnPhoto.text = tr("📷 Add product photo", "📷 प्रोडक्ट की फ़ोटो लगाएँ")
                    fail(it)
                }
            d.btnPhoto.isEnabled = true
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}

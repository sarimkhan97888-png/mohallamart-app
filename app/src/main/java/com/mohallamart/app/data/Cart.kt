package com.mohallamart.app.data

data class CartLine(val p: ProductItem, var qty: Int)

/** Single-store cart (in memory). */
object Cart {
    var storeId = 0L
        private set
    var shopName = ""
        private set
    val lines = LinkedHashMap<Long, CartLine>()
    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun fire() = listeners.toList().forEach { it() }

    fun count() = lines.values.sumOf { it.qty }
    fun subtotal() = lines.values.sumOf { it.p.lineTotal(it.qty) }
    fun qty(id: Long) = lines[id]?.qty ?: 0
    fun isEmpty() = lines.isEmpty()
    fun canAdd(p: ProductItem) = lines.isEmpty() || storeId == p.storeId

    fun add(p: ProductItem) {
        if (lines.isEmpty()) { storeId = p.storeId; shopName = p.shopName ?: "" }
        val l = lines[p.inventoryId]
        if (l == null) lines[p.inventoryId] = CartLine(p, 1) else if (l.qty < 50) l.qty++
        fire()
    }

    fun dec(id: Long) {
        val l = lines[id] ?: return
        l.qty--
        if (l.qty <= 0) lines.remove(id)
        if (lines.isEmpty()) { storeId = 0L; shopName = "" }
        fire()
    }

    fun clear() {
        lines.clear(); storeId = 0L; shopName = ""
        fire()
    }

    fun fill(items: List<ReorderItem>) {
        clear()
        items.forEach { r ->
            val p = ProductItem(r.inventoryId, r.name, r.brand, r.unit, r.category, r.mrp, r.price,
                r.imageUrl, r.storeId, r.shopName, null, r.stockQty, r.bulkQty, r.bulkPrice)
            if (lines.isEmpty()) { storeId = p.storeId; shopName = p.shopName ?: "" }
            val cap = if (r.stockQty != null) minOf(50, r.stockQty) else 50
            if (cap >= 1) lines[p.inventoryId] = CartLine(p, r.qty.coerceIn(1, cap))
        }
        fire()
    }
}

/** Approved store owner ka loaded store (panel ke fragments yahin se padhte hain). */
object StoreSession {
    var store: StoreInfo? = null
}

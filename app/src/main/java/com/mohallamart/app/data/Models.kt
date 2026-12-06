package com.mohallamart.app.data

import com.google.gson.annotations.SerializedName

data class OkResponse(val ok: Boolean)
data class UploadResponse(val url: String)
data class FcmIn(val token: String)
data class LangIn(val lang: String)

// ===== auth / user =====
data class AuthReq(
    @SerializedName("id_token") val idToken: String,
    @SerializedName("fcm_token") val fcmToken: String?
)

data class User(
    val id: Long,
    val name: String?,
    val email: String?,
    val phone: String?,
    @SerializedName("photo_url") val photoUrl: String?,
    @SerializedName("area_name") val areaName: String?,
    val landmark: String?,
    @SerializedName("full_address") val fullAddress: String?,
    val latitude: Double?,
    val longitude: Double?
)

data class ProfileIn(
    val name: String,
    val phone: String,
    @SerializedName("area_name") val areaName: String?,
    val landmark: String?,
    @SerializedName("full_address") val fullAddress: String?,
    val latitude: Double,
    val longitude: Double
)

data class MeResponse(
    val user: User,
    val store: StoreInfo?,
    @SerializedName("is_admin") val isAdmin: Boolean = false
)
data class AuthResponse(
    val token: String,
    val user: User,
    val store: StoreInfo?,
    @SerializedName("is_admin") val isAdmin: Boolean = false
)

// ===== store =====
// status: PENDING | APPROVED | REJECTED
data class StoreInfo(
    val id: Long,
    @SerializedName("shop_name") val shopName: String?,
    @SerializedName("shop_photo_url") val shopPhotoUrl: String?,
    @SerializedName("owner_photo_url") val ownerPhotoUrl: String?,
    val phone: String?,
    val address: String?,
    @SerializedName("famous_place") val famousPlace: String?,
    @SerializedName("area_name") val areaName: String?,
    val latitude: Double?,
    val longitude: Double?,
    @SerializedName("upi_id") val upiId: String?,
    val status: String?,
    @SerializedName("reject_reason") val rejectReason: String?,
    @SerializedName("delivery_base_charge") val deliveryBaseCharge: Int,
    @SerializedName("delivery_step_km") val deliveryStepKm: Double,
    @SerializedName("delivery_step_charge") val deliveryStepCharge: Int,
    @SerializedName("max_delivery_km") val maxDeliveryKm: Double,
    @SerializedName("min_order_amount") val minOrderAmount: Int,
    @SerializedName("cod_enabled") val codEnabled: Boolean,
    @SerializedName("online_qr_enabled") val onlineQrEnabled: Boolean,
    @SerializedName("is_open") val isOpen: Boolean,
    // only in customer lists (computed for this customer's location)
    @SerializedName("distance_km") val distanceKm: Double?,
    @SerializedName("delivery_charge") val deliveryCharge: Int?,
    val deliverable: Boolean?,
    // sirf admin detail me
    @SerializedName("owner_name") val ownerName: String?,
    @SerializedName("owner_email") val ownerEmail: String?,
    @SerializedName("owner_phone") val ownerPhone: String?
)

data class StoreApplyIn(
    @SerializedName("shop_name") val shopName: String,
    val phone: String,
    @SerializedName("shop_photo_url") val shopPhotoUrl: String,
    @SerializedName("owner_photo_url") val ownerPhotoUrl: String,
    val address: String,
    @SerializedName("famous_place") val famousPlace: String?,
    @SerializedName("area_name") val areaName: String?,
    val latitude: Double,
    val longitude: Double
)

// null fields are not sent by Gson => only changed fields go to server
data class StoreUpdateIn(
    val phone: String? = null,
    @SerializedName("upi_id") val upiId: String? = null,
    val address: String? = null,
    @SerializedName("famous_place") val famousPlace: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerializedName("delivery_base_charge") val deliveryBaseCharge: Int? = null,
    @SerializedName("delivery_step_km") val deliveryStepKm: Double? = null,
    @SerializedName("delivery_step_charge") val deliveryStepCharge: Int? = null,
    @SerializedName("max_delivery_km") val maxDeliveryKm: Double? = null,
    @SerializedName("min_order_amount") val minOrderAmount: Int? = null,
    @SerializedName("cod_enabled") val codEnabled: Boolean? = null,
    @SerializedName("online_qr_enabled") val onlineQrEnabled: Boolean? = null,
    @SerializedName("is_open") val isOpen: Boolean? = null
)

// ===== products =====
data class ProductItem(
    @SerializedName("inventory_id") val inventoryId: Long,
    val name: String,
    val brand: String?,
    val unit: String?,
    val category: String?,
    val mrp: Int,
    val price: Int,
    @SerializedName("image_url") val imageUrl: String?,
    @SerializedName("store_id") val storeId: Long,
    @SerializedName("shop_name") val shopName: String?,
    @SerializedName("distance_km") val distanceKm: Double?
)

data class CatalogResponse(val store: StoreInfo, val categories: List<String>, val products: List<ProductItem>)

data class QuoteResponse(
    @SerializedName("shop_name") val shopName: String?,
    @SerializedName("is_open") val isOpen: Boolean,
    @SerializedName("distance_km") val distanceKm: Double,
    @SerializedName("delivery_charge") val deliveryCharge: Int,
    val deliverable: Boolean,
    @SerializedName("max_delivery_km") val maxDeliveryKm: Double,
    @SerializedName("min_order_amount") val minOrderAmount: Int,
    @SerializedName("cod_enabled") val codEnabled: Boolean,
    @SerializedName("online_qr_enabled") val onlineQrEnabled: Boolean
)

// ===== orders =====
data class CartItemIn(@SerializedName("inventory_id") val inventoryId: Long, val qty: Int)

data class OrderIn(
    @SerializedName("store_id") val storeId: Long,
    val items: List<CartItemIn>,
    @SerializedName("payment_pref") val paymentPref: String?   // COD | UPI | null
)

data class OrderItem(
    @SerializedName("inventory_id") val inventoryId: Long,
    val name: String,
    val brand: String? = null,
    val unit: String?,
    val price: Int,
    val qty: Int,
    @SerializedName("line_total") val lineTotal: Int,
    @SerializedName("image_url") val imageUrl: String?
)

// one class for customer + store order responses
data class Order(
    val id: Long,
    @SerializedName("order_code") val orderCode: String,
    @SerializedName("store_id") val storeId: Long?,
    @SerializedName("items_json") val items: List<OrderItem>?,
    val subtotal: Int,
    @SerializedName("delivery_charge") val deliveryCharge: Int,
    @SerializedName("total_amount") val totalAmount: Int,
    @SerializedName("delivery_distance_km") val distanceKm: Double?,
    @SerializedName("payment_pref") val paymentPref: String?,
    @SerializedName("payment_method") val paymentMethod: String?,
    @SerializedName("payment_status") val paymentStatus: String,
    @SerializedName("utr_number") val utrNumber: String?,
    @SerializedName("order_status") val orderStatus: String,
    @SerializedName("cancel_reason") val cancelReason: String?,
    @SerializedName("customer_name") val customerName: String?,
    @SerializedName("customer_phone") val customerPhone: String?,
    @SerializedName("customer_address") val customerAddress: String?,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("shop_name") val shopName: String?,
    @SerializedName("store_phone") val storePhone: String?
)

data class ReorderItem(
    @SerializedName("inventory_id") val inventoryId: Long,
    val name: String,
    val brand: String?,
    val unit: String?,
    val category: String?,
    val mrp: Int,
    val price: Int,
    @SerializedName("image_url") val imageUrl: String?,
    @SerializedName("store_id") val storeId: Long,
    @SerializedName("shop_name") val shopName: String?,
    val qty: Int
)

data class ReorderResponse(
    @SerializedName("store_open") val storeOpen: Boolean,
    val available: List<ReorderItem>,
    val unavailable: List<String>
)

data class CancelIn(val reason: String)
data class RejectIn(val reason: String)   // Out of stock | Shop closing | Too far
data class DeliverIn(
    @SerializedName("collected_via") val collectedVia: String,   // CASH | UPI
    @SerializedName("utr_number") val utrNumber: String?
)

// ===== inventory / barcode =====
data class MasterProduct(
    val id: Long,
    val barcode: String,
    val name: String,
    val brand: String?,
    val unit: String?,
    val category: String?,
    val mrp: Int,
    @SerializedName("image_url") val imageUrl: String?
)

data class InvRef(
    val id: Long,
    @SerializedName("custom_price") val customPrice: Int,
    @SerializedName("in_stock") val inStock: Boolean
)

data class BarcodeResponse(
    val found: Boolean,
    val barcode: String?,
    @SerializedName("from_web") val fromWeb: Boolean?,
    val product: MasterProduct?,
    @SerializedName("already_in_shop") val alreadyInShop: InvRef?,
    @SerializedName("suggested_price") val suggestedPrice: Int?
)

data class AddFromMasterIn(
    @SerializedName("master_product_id") val masterProductId: Long,
    @SerializedName("custom_price") val customPrice: Int,
    val mrp: Int?,
    @SerializedName("image_url") val imageUrl: String? = null
)

// ===== support =====
data class SupportIn(
    val category: String,                                   // ORDER | PAYMENT | OTHER
    @SerializedName("order_code") val orderCode: String?,
    val message: String
)

data class SupportMsg(
    val id: Long,
    val category: String,
    @SerializedName("order_code") val orderCode: String?,
    val message: String,
    val status: String,                                     // OPEN | DONE
    @SerializedName("created_at") val createdAt: String?
)

data class SupportRow(
    val id: Long,
    val category: String,
    @SerializedName("order_code") val orderCode: String?,
    val message: String,
    val status: String,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("user_name") val userName: String?,
    @SerializedName("user_email") val userEmail: String?,
    @SerializedName("user_phone") val userPhone: String?
)

data class NewProductIn(
    val barcode: String,
    val name: String,
    val brand: String?,
    val unit: String,
    val category: String,
    val mrp: Int,
    @SerializedName("selling_price") val sellingPrice: Int,
    @SerializedName("image_url") val imageUrl: String?
)

data class NewProductResponse(val product: MasterProduct, val inventory: InvRef)

data class InventoryItem(
    @SerializedName("inventory_id") val inventoryId: Long,
    val name: String,
    val brand: String?,
    val unit: String?,
    val category: String?,
    val mrp: Int,
    val price: Int,
    @SerializedName("in_stock") val inStock: Boolean,
    @SerializedName("image_url") val imageUrl: String?,
    val barcode: String?
)

data class InventoryPatchIn(
    @SerializedName("custom_price") val customPrice: Int? = null,
    @SerializedName("in_stock") val inStock: Boolean? = null
)

// ===== admin (app ke andar) =====
data class AdminStats(
    val users: Int,
    @SerializedName("users_today") val usersToday: Int,
    @SerializedName("stores_pending") val storesPending: Int,
    @SerializedName("stores_approved") val storesApproved: Int,
    @SerializedName("stores_rejected") val storesRejected: Int,
    @SerializedName("stores_online") val storesOnline: Int,
    val products: Int,
    @SerializedName("out_of_stock") val outOfStock: Int,
    val orders: Int,
    @SerializedName("orders_today") val ordersToday: Int,
    @SerializedName("orders_active") val ordersActive: Int,
    @SerializedName("orders_delivered") val ordersDelivered: Int,
    @SerializedName("orders_cancelled") val ordersCancelled: Int,
    val revenue: Long,
    @SerializedName("revenue_today") val revenueToday: Long
)

data class AdminStoreRow(
    val id: Long,
    @SerializedName("shop_name") val shopName: String?,
    @SerializedName("shop_photo_url") val shopPhotoUrl: String?,
    @SerializedName("owner_photo_url") val ownerPhotoUrl: String?,
    val phone: String?,
    val address: String?,
    @SerializedName("famous_place") val famousPlace: String?,
    val status: String?,
    @SerializedName("reject_reason") val rejectReason: String?,
    @SerializedName("is_open") val isOpen: Boolean,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("owner_name") val ownerName: String?,
    @SerializedName("owner_email") val ownerEmail: String?,
    @SerializedName("product_count") val productCount: Int,
    @SerializedName("out_of_stock") val outOfStock: Int,
    @SerializedName("order_count") val orderCount: Int
)

data class OrderStat(
    @SerializedName("order_status") val orderStatus: String,
    val n: Int,
    val amount: Long
)

data class AdminStoreDetail(
    val store: StoreInfo,
    val products: List<InventoryItem>,
    @SerializedName("order_stats") val orderStats: List<OrderStat>
)

data class AdminUserRow(
    val id: Long,
    val name: String?,
    val email: String?,
    val phone: String?,
    @SerializedName("area_name") val areaName: String?,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("order_count") val orderCount: Int,
    @SerializedName("store_status") val storeStatus: String?,
    @SerializedName("shop_name") val shopName: String?
)

data class AdminOrderRow(
    val id: Long,
    @SerializedName("order_code") val orderCode: String,
    @SerializedName("total_amount") val totalAmount: Int,
    @SerializedName("order_status") val orderStatus: String,
    @SerializedName("payment_method") val paymentMethod: String?,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("customer_name") val customerName: String?,
    @SerializedName("customer_phone") val customerPhone: String?,
    @SerializedName("shop_name") val shopName: String?
)

data class AdminRejectIn(val reason: String)

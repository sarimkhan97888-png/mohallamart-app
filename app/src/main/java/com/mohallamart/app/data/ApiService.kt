package com.mohallamart.app.data

import okhttp3.RequestBody
import retrofit2.http.*

interface ApiService {
    // ---- auth / profile ----
    @POST("api/auth/google") suspend fun googleLogin(@Body body: AuthReq): AuthResponse
    @GET("api/me") suspend fun me(): MeResponse
    @PUT("api/me/profile") suspend fun saveProfile(@Body body: ProfileIn): User
    @PUT("api/me/fcm") suspend fun saveFcm(@Body body: FcmIn): OkResponse
    @PUT("api/me/lang") suspend fun saveLang(@Body body: LangIn): OkResponse
    @POST("api/upload") suspend fun upload(@Body body: RequestBody): UploadResponse

    // ---- customer browsing ----
    @GET("api/stores/nearby")
    suspend fun nearbyStores(@Query("lat") lat: Double, @Query("lng") lng: Double): List<StoreInfo>

    @GET("api/products/nearby")
    suspend fun nearbyProducts(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("q") q: String? = null,
        @Query("category") category: String? = null
    ): List<ProductItem>

    @GET("api/stores/{id}/catalog")
    suspend fun catalog(
        @Path("id") storeId: Long,
        @Query("q") q: String? = null,
        @Query("category") category: String? = null
    ): CatalogResponse

    @GET("api/stores/{id}/quote") suspend fun quote(@Path("id") storeId: Long): QuoteResponse

    // ---- customer orders ----
    @POST("api/orders") suspend fun placeOrder(@Body body: OrderIn): Order
    @GET("api/orders") suspend fun myOrders(): List<Order>
    @GET("api/orders/{id}") suspend fun myOrder(@Path("id") id: Long): Order
    @POST("api/orders/{id}/cancel") suspend fun cancelOrder(@Path("id") id: Long, @Body body: CancelIn): Order
    @GET("api/orders/{id}/reorder") suspend fun reorder(@Path("id") id: Long): ReorderResponse

    @POST("api/orders/{id}/review") suspend fun reviewOrder(@Path("id") id: Long, @Body body: ReviewIn): OkResponse
    @GET("api/stores/{id}/reviews") suspend fun storeReviews(@Path("id") id: Long): ReviewsResponse
    @GET("api/store/summary") suspend fun storeSummary(@Query("days") days: Int): StoreSummary

    @GET("api/favorites") suspend fun favorites(): List<Long>
    @POST("api/favorites/{id}") suspend fun addFavorite(@Path("id") id: Long): OkResponse
    @DELETE("api/favorites/{id}") suspend fun removeFavorite(@Path("id") id: Long): OkResponse
    @GET("api/khata") suspend fun myKhatas(): List<MyKhata>
    @GET("api/khata/{id}") suspend fun myKhataDetail(@Path("id") id: Long): MyKhataDetail

    // ---- store owner ----
    @POST("api/store/khata") suspend fun khataAdd(@Body body: KhataAddIn): KhataAccount
    @GET("api/store/khata") suspend fun khataList(): KhataList
    @GET("api/store/khata/{id}") suspend fun khataDetail(@Path("id") id: Long): KhataDetail
    @POST("api/store/khata/{id}/entry") suspend fun khataEntry(@Path("id") id: Long, @Body body: KhataEntryIn): KhataBalance
    @DELETE("api/store/khata/{id}") suspend fun khataRemove(@Path("id") id: Long): OkResponse
    @POST("api/store/apply") suspend fun applyStore(@Body body: StoreApplyIn): StoreInfo
    @GET("api/store/me") suspend fun myStore(): StoreInfo
    @PATCH("api/store/me") suspend fun updateStore(@Body body: StoreUpdateIn): StoreInfo

    @GET("health") suspend fun health(): okhttp3.ResponseBody
    @GET("api/products/barcode/{code}") suspend fun byBarcode(@Path("code") code: String): BarcodeResponse
    @GET("api/products/suggest") suspend fun suggestProducts(@Query("q") q: String): List<MasterProduct>
    @POST("api/support") suspend fun sendSupport(@Body body: SupportIn): SupportMsg
    @GET("api/support/mine") suspend fun mySupport(): List<SupportMsg>
    @GET("api/admin/support") suspend fun adminSupport(@Query("status") status: String = "OPEN"): List<SupportRow>
    @POST("api/admin/support/{id}/reply") suspend fun adminSupportReply(@Path("id") id: Long, @Body body: SupportReplyIn): OkResponse
    @POST("api/admin/support/{id}/done") suspend fun adminSupportDone(@Path("id") id: Long): OkResponse
    @POST("api/inventory/add") suspend fun addFromMaster(@Body body: AddFromMasterIn): InvRef
    @POST("api/inventory/new-product") suspend fun newProduct(@Body body: NewProductIn): NewProductResponse
    @GET("api/store/browse") suspend fun storeBrowse(@Query("q") q: String? = null, @Query("category") category: String? = null, @Query("offset") offset: Int = 0, @Query("limit") limit: Int = 60): List<CatalogItem>
    @GET("api/inventory/me") suspend fun myInventory(@Query("q") q: String? = null): List<InventoryItem>
    @PATCH("api/inventory/{id}") suspend fun patchInventory(@Path("id") id: Long, @Body body: InventoryPatchIn): InvRef
    @DELETE("api/inventory/{id}") suspend fun deleteInventory(@Path("id") id: Long): OkResponse

    @GET("api/store/orders") suspend fun storeOrders(@Query("tab") tab: String): List<Order>   // new | active | completed
    @GET("api/store/orders/{id}") suspend fun storeOrder(@Path("id") id: Long): Order
    @POST("api/store/orders/{id}/accept") suspend fun acceptOrder(@Path("id") id: Long): Order
    @POST("api/store/orders/{id}/reject") suspend fun rejectOrder(@Path("id") id: Long, @Body body: RejectIn): Order
    @POST("api/store/orders/{id}/out-for-delivery") suspend fun outForDelivery(@Path("id") id: Long): Order
    @POST("api/store/orders/{id}/deliver") suspend fun deliverOrder(@Path("id") id: Long, @Body body: DeliverIn): Order

    // ---- admin (sirf ADMIN_EMAILS wale Google account) ----
    @GET("api/admin/stats") suspend fun adminStats(): AdminStats
    @GET("api/admin/stores") suspend fun adminStores(@Query("status") status: String): List<AdminStoreRow>
    @GET("api/admin/stores/{id}") suspend fun adminStore(@Path("id") id: Long): AdminStoreDetail
    @POST("api/admin/stores/{id}/approve") suspend fun adminApprove(@Path("id") id: Long): OkResponse
    @POST("api/admin/stores/{id}/reject") suspend fun adminReject(@Path("id") id: Long, @Body body: AdminRejectIn): OkResponse
    @GET("api/admin/users") suspend fun adminUsers(): List<AdminUserRow>
    @POST("api/admin/users/{id}/block") suspend fun adminBlockUser(@Path("id") id: Long, @Body body: BlockIn): OkResponse
    @POST("api/admin/users/{id}/unblock") suspend fun adminUnblockUser(@Path("id") id: Long): OkResponse
    @POST("api/admin/stores/{id}/suspend") suspend fun adminSuspendStore(@Path("id") id: Long, @Body body: BlockIn): OkResponse
    @POST("api/admin/stores/{id}/unsuspend") suspend fun adminUnsuspendStore(@Path("id") id: Long): OkResponse
    @GET("api/admin/orders") suspend fun adminOrders(): List<AdminOrderRow>
}

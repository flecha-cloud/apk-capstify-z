
package com.capstify.adminz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val AppBlack = Color(0xFF0B0A10)
private val AppPurple = Color(0xFFFF4FA3)
private val AppWhite = Color(0xFFFFF7FB)
private val AppGrey = Color(0xFFD9C8D3)
private val AppCard = Color(0xFF1B141D)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val api = CapstifyApi(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AppPurple,
                    onPrimary = AppWhite,
                    background = AppBlack,
                    onBackground = AppWhite,
                    surface = AppCard,
                    onSurface = AppWhite,
                    secondary = AppGrey
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AppBlack
                ) {
                    CapstifyApp(api)
                }
            }
        }
    }
}

@Composable
private fun CapstifyApp(api: CapstifyApi) {

    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var loggedIn by remember { mutableStateOf(false) }
    var checkingSession by remember { mutableStateOf(true) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var userName by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    var orders by remember {
        mutableStateOf(OrderStorage.load(context))
    }
    var remoteOrdersCursor by remember { mutableStateOf<Long?>(null) }
    var hasMoreRemoteOrders by remember { mutableStateOf(false) }
    var loadingMoreRemoteOrders by remember { mutableStateOf(false) }
    val remoteOrdersMutex = remember { Mutex() }

    var products by remember {
        mutableStateOf<List<ProductData>>(emptyList())
    }

    var loadingProducts by remember {
        mutableStateOf(false)
    }

    fun saveOrders(updated: List<OrderData>) {
        orders = updated
        OrderStorage.save(context, updated)
    }

    suspend fun loadRemoteOrders(reset: Boolean = true) {
        remoteOrdersMutex.withLock {
            if (!reset && !hasMoreRemoteOrders) return@withLock
            loadingMoreRemoteOrders = true
            try {
                val cursor = if (reset) null else remoteOrdersCursor
                val query = buildString {
                    append("/api/apk/orders?limit=100")
                    if (cursor != null) append("&beforeId=").append(cursor)
                }
                val result = withContext(Dispatchers.IO) { api.get(query) }
                val array = result.optJSONArray("orders") ?: org.json.JSONArray()
                val remoteOrders = mutableListOf<OrderData>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val isoDate = item.optString("order_date")
                    val displayDate = try {
                        val parser = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
                            timeZone = java.util.TimeZone.getTimeZone("UTC")
                            isLenient = false
                        }
                        parser.parse(isoDate)?.let { date ->
                            java.text.SimpleDateFormat("dd-MM-yyyy", java.util.Locale("id", "ID")).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }.format(date)
                        } ?: isoDate
                    } catch (_: Exception) { isoDate }
                    val remoteStatus = item.optString("order_status", "new").lowercase()
                    val localStatus = when (remoteStatus) {
                        "new", "pending" -> "Belum Diproses"
                        "processing" -> "Sedang Diproses"
                        "packed" -> "Siap Dikirim"
                        "shipped" -> "Dalam Perjalanan"
                        "delivered", "completed" -> "Selesai"
                        "cancelled" -> "Dibatalkan"
                        "partially_refunded" -> "Refund Sebagian"
                        "refunded" -> "Refund Penuh"
                        else -> "Belum Diproses"
                    }
                    val remoteId = item.optLong("id")
                    val shippingDetails = try { org.json.JSONObject(item.optString("shipping_notes", "{}")) } catch (_: Exception) { org.json.JSONObject() }
                    val remoteLines = try {
                        val parsed = org.json.JSONArray(item.optString("items_json", "[]"))
                        buildList {
                            for (lineIndex in 0 until parsed.length()) {
                                val line = parsed.optJSONObject(lineIndex) ?: continue
                                if (line.isNull("productName")) continue
                                add(OrderLineData(
                                    productId = line.optLong("productId", 0L),
                                    productName = line.optString("productName"),
                                    quantity = line.optInt("quantity", 0),
                                    totalPrice = line.optLong("totalPrice", 0L)
                                ))
                            }
                        }
                    } catch (_: Exception) { emptyList() }
                    remoteOrders.add(
                        OrderData(
                            id = remoteId,
                            platform = item.optString("platform"),
                            product = item.optString("product"),
                            quantity = item.optInt("quantity").toString(),
                            price = item.optDouble("total_amount").toLong().toString(),
                            orderNumber = item.optString("order_number"),
                            orderDate = displayDate,
                            courier = item.optString("courier"),
                            tracking = item.optString("tracking_number"),
                            trackingReceivedAt = item.optString("tracking_received_at"),
                            city = shippingDetails.optString("city"),
                            recipient = item.optString("customer_name").ifBlank { shippingDetails.optString("recipient") },
                            address = shippingDetails.optString("address").ifBlank { item.optString("shipping_address") },
                            status = localStatus,
                            paymentMethod = item.optString("payment_method", "non_cod").lowercase(),
                            locked = true,
                            productId = 0L,
                            customerPhone = item.optString("customer_phone").ifBlank { shippingDetails.optString("phone") },
                            synced = true,
                            remoteOrderId = remoteId,
                            items = remoteLines,
                            refundAmount = item.optLong("refund_amount", 0L),
                            stockReturned = item.optInt("stock_returned", 0) == 1,
                            createdAt = item.optString("created_at"),
                            shippedAt = item.optString("shipped_at"),
                            completedAt = item.optString("delivered_at")
                        )
                    )
                }
                val nextCursorValue = result.optLong("nextCursor", 0L)
                val pageHasMore = result.optBoolean("hasMore", false)
                val existingRemote = if (reset) emptyList() else orders.filter { it.synced }
                val drafts = orders.filter { !it.synced }
                // Incoming server records win so changed statuses/details replace cached values.
                val mergedRemote = (existingRemote + remoteOrders)
                    .associateBy { it.remoteOrderId }
                    .values
                    .sortedByDescending { it.remoteOrderId }
                saveOrders(mergedRemote + drafts)
                remoteOrdersCursor = if (nextCursorValue > 0L) nextCursorValue else null
                hasMoreRemoteOrders = pageHasMore && remoteOrdersCursor != null
                message = ""
            } catch (e: Exception) {
                message = e.message ?: "Gagal menyinkronkan daftar pesanan."
            } finally {
                loadingMoreRemoteOrders = false
            }
        }
    }

    suspend fun loadProducts() {
        loadingProducts = true

        try {
            val result = withContext(Dispatchers.IO) {
                api.get("/api/products")
            }

            val array = result.optJSONArray("products")
                ?: result.optJSONArray("data")
            val loaded = mutableListOf<ProductData>()

            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue

                    loaded.add(
                        ProductData(
                            id = item.optLong("id"),
                            sku = item.optString("sku"),
                            name = item.optString("name"),
                            variant = item.optString("variant"),
                            price = item.optDouble("price"),
                            stock = item.optInt("stock")
                        )
                    )
                }
            }

            products = loaded

        } catch (e: Exception) {
            message = e.message ?: "Gagal mengambil daftar produk."
        }

        loadingProducts = false
    }

    LaunchedEffect(Unit) {
        try {
            val result = withContext(Dispatchers.IO) {
                api.get("/api/me")
            }

            userName = result.optJSONObject("user")
                ?.optString("name")
                .orEmpty()

            loggedIn = true
            loadProducts()
            loadRemoteOrders()

        } catch (e: Exception) {
            if (e is ApiHttpException && e.statusCode == 401) {
                api.clearSession()
                loggedIn = false
            } else {
                // A network/server failure does not prove that the saved session expired.
                loggedIn = true
                message = "Tidak dapat memeriksa sesi karena koneksi bermasalah. Data lokal tetap bisa dibuka; coba muat ulang saat internet tersedia."
            }
        }

        checkingSession = false
    }

    if (checkingSession) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBlack),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = AppPurple)
        }
        return
    }

    if (!loggedIn) {
        LoginScreen(
            username = username,
            password = password,
            loading = loading,
            message = message,
            onUsernameChange = { username = it },
            onPasswordChange = { password = it },
            onLogin = {
                scope.launch {
                    loading = true
                    message = ""

                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post(
                                "/api/login",
                                org.json.JSONObject()
                                    .put("username", username)
                                    .put("password", password)
                            )
                        }

                        userName = result
                            .optJSONObject("user")
                            ?.optString("name")
                            .orEmpty()

                        loggedIn = true
                        password = ""
                        loadProducts()
                        loadRemoteOrders()

                    } catch (e: Exception) {
                        message = e.message ?: "Login gagal."
                    }

                    loading = false
                }
            }
        )
        return
    }

    OrderHomeScreen(
        userName = userName,
        orders = orders,
        products = products,
        loadingProducts = loadingProducts,
        connectionMessage = message,
        hasMoreOrders = hasMoreRemoteOrders,
        loadingMoreOrders = loadingMoreRemoteOrders,
        onLoadMoreOrders = {
            scope.launch { loadRemoteOrders(reset = false) }
        },
        onRefreshProducts = {
            scope.launch {
                loadProducts()
                loadRemoteOrders(reset = true)
            }
        },
        onOrdersChanged = { updated ->
            saveOrders(updated)
        },
        onCreateProcessingOrder = { order ->
            val remote = withContext(Dispatchers.IO) {
                val lines = org.json.JSONArray().apply {
                    val sourceItems = order.items.ifEmpty {
                        listOf(OrderLineData(order.productId, order.product, order.quantity.toIntOrNull() ?: 1, order.price.toLongOrNull() ?: 0L))
                    }
                    sourceItems.forEach { line ->
                        put(org.json.JSONObject()
                            .put("productId", line.productId)
                            .put("productName", line.productName)
                            .put("quantity", line.quantity)
                            .put("totalPrice", line.totalPrice))
                    }
                }
                val result = api.post(
                    "/api/apk/orders",
                    org.json.JSONObject()
                        .put("orderNumber", order.orderNumber)
                        .put("platform", order.platform)
                        .put("items", lines)
                        .put("orderDate", order.orderDate)
                        .put("paymentStatus", "unpaid")
                        .put("paymentMethod", order.paymentMethod)
                )
                val remoteId = result.optLong("orderId", 0L)
                if (remoteId <= 0L) throw java.io.IOException("Website tidak mengembalikan ID pesanan.")
                RemoteOrderResult(
                    id = remoteId,
                    status = result.optString("orderStatus", "new").lowercase()
                )
            }
            loadProducts()
            remote
        },
        onUpdateOrderStatus = { order, status ->
            withContext(Dispatchers.IO) {
                val shipping = org.json.JSONObject()
                    .put("courier", order.courier)
                    .put("trackingNumber", order.tracking)
                    .put("trackingReceivedAt", order.trackingReceivedAt)
                    .put("shippedAt", order.shippedAt)
                    .put("city", order.city)
                    .put("recipient", order.recipient)
                    .put("phone", order.customerPhone)
                    .put("address", order.address)
                api.post(
                    "/api/orders/${order.remoteOrderId}/status",
                    org.json.JSONObject().put("status", status).put("shipping", shipping)
                )
            }
            loadProducts()
        },
        onRefundOrder = { order, refundAmount, returnStock ->
            withContext(Dispatchers.IO) {
                api.post(
                    "/api/orders/${order.remoteOrderId}/refund",
                    org.json.JSONObject()
                        .put("refundAmount", refundAmount)
                        .put("returnStock", returnStock)
                )
            }
            loadProducts()
            loadRemoteOrders(reset = true)
        },
        onLogout = {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        api.post("/api/logout")
                    }
                } catch (_: Exception) {
                }

                api.clearSession()
                loggedIn = false
                username = ""
                password = ""
                userName = ""
                products = emptyList()
            }
        }
    )
}

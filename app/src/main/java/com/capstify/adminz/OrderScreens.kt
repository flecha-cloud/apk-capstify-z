package com.capstify.adminz

import android.app.Activity
import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import java.util.TimeZone

private val Black = Color(0xFF0B0A10)
private val Purple = Color(0xFFFF4FA3)
private val White = Color(0xFFFFF7FB)
private val Grey = Color(0xFFD9C8D3)
private val DarkCard = Color(0xFF1B141D)
private val Green = Color(0xFF65D6A5)
private val Red = Color(0xFFFF6B9F)

@Composable
fun LoginScreen(
    username: String,
    password: String,
    loading: Boolean,
    message: String,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "CAPSTIFY",
            color = Purple,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Admin Z",
            color = White,
            fontSize = 36.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Text(
            "Order Management",
            color = Grey
        )

        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = username,
            onValueChange = onUsernameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            singleLine = true,
            colors = fieldColors()
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            colors = fieldColors()
        )

        if (message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))

            Text(
                message,
                color = Red,
                fontSize = 12.sp
            )
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onLogin,
            enabled = !loading &&
                username.isNotBlank() &&
                password.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Purple
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                if (loading) "Memproses..." else "Masuk",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderHomeScreen(
    userName: String,
    orders: List<OrderData>,
    products: List<ProductData>,
    loadingProducts: Boolean,
    connectionMessage: String,
    hasMoreOrders: Boolean,
    loadingMoreOrders: Boolean,
    onLoadMoreOrders: () -> Unit,
    onRefreshProducts: () -> Unit,
    onOrdersChanged: (List<OrderData>) -> Unit,
    onCreateProcessingOrder: suspend (OrderData) -> RemoteOrderResult,
    onUpdateOrderStatus: suspend (OrderData, String) -> Unit,
    onRefundOrder: suspend (OrderData, Long, Boolean) -> Unit,
    onLogout: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Semua") }
    var selected by remember { mutableStateOf<OrderData?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var celebration by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var selectedRecapTab by remember { mutableIntStateOf(0) }

    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    var completing by remember { mutableStateOf(false) }
    var completionError by remember { mutableStateOf("") }

    // Tombol Back menutup formulir terlebih dahulu. Di halaman utama,
    // tampilkan konfirmasi agar aplikasi tidak langsung tertutup.
    BackHandler(enabled = true) {
        if (showForm) {
            if (!completing) {
                showForm = false
                selected = null
                completionError = ""
            }
        } else {
            showExitConfirm = true
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = DarkCard,
            title = { Text("Keluar dari aplikasi?", color = White) },
            text = {
                Text(
                    "Pilih Keluar untuk menutup aplikasi, atau Batal untuk tetap menggunakannya.",
                    color = Grey
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        (context as? Activity)?.finish()
                    }
                ) {
                    Text("Keluar", color = Purple)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Batal", color = Grey)
                }
            }
        )
    }

    if (showForm) {
        OrderEditor(
            order = selected,
            products = products,
            loadingProducts = loadingProducts,
            onRefreshProducts = onRefreshProducts,
            onRefundOrder = onRefundOrder,
            onSave = { order ->
                if (!completing && !order.synced) {
                    completing = true
                    completionError = ""
                    scope.launch {
                        try {
                            val remote = onCreateProcessingOrder(order)
                            val localStatus = when (remote.status) {
                                "processing" -> "Sedang Diproses"
                                "packed" -> "Siap Dikirim"
                                "shipped" -> "Dalam Perjalanan"
                                "delivered", "completed" -> "Selesai"
                                else -> "Belum Diproses"
                            }
                            val processed = order.copy(
                                status = localStatus,
                                synced = true,
                                remoteOrderId = remote.id
                            )
                            val updated = if (selected == null) orders + processed else orders.map {
                                if (it.id == processed.id) processed else it
                            }
                            onOrdersChanged(updated)
                            showForm = false
                            selected = null
                            onRefreshProducts()
                        } catch (e: Exception) {
                            completionError = e.message ?: "Gagal menyimpan pesanan ke website."
                        } finally {
                            completing = false
                        }
                    }
                }
            },
            onAdvance = { order, nextStatus ->
                if (!completing && order.synced && order.remoteOrderId > 0L) {
                    completing = true
                    completionError = ""
                    scope.launch {
                        try {
                            val apiStatus = when (nextStatus) {
                                "Sedang Diproses" -> "processing"
                                "Siap Dikirim" -> "packed"
                                "Dalam Perjalanan" -> "shipped"
                                "Selesai" -> "delivered"
                                else -> throw IllegalArgumentException("Perubahan status tidak valid.")
                            }
                            onUpdateOrderStatus(order, apiStatus)
                            val updatedOrder = order.copy(status = nextStatus)
                            onOrdersChanged(orders.map {
                                if (it.id == updatedOrder.id) updatedOrder else it
                            })
                            showForm = false
                            selected = null
                            if (nextStatus == "Selesai") celebration = true
                            onRefreshProducts()
                        } catch (e: Exception) {
                            completionError = e.message ?: "Gagal memperbarui status di website."
                        } finally {
                            completing = false
                        }
                    }
                }
            },
            onCancel = {
                if (!completing) {
                    showForm = false
                    selected = null
                    completionError = ""
                }
            }
        )

        if (completing) {
            AlertDialog(
                onDismissRequest = {},
                containerColor = DarkCard,
                title = {
                    Text(
                        "Mengirim Pesanan",
                        color = White
                    )
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Purple,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Menghubungkan ke website...",
                            color = Grey
                        )
                    }
                },
                confirmButton = {}
            )
        }

        if (completionError.isNotBlank()) {
            AlertDialog(
                onDismissRequest = {
                    completionError = ""
                },
                containerColor = DarkCard,
                title = {
                    Text(
                        "Gagal Mengirim Pesanan",
                        color = Red
                    )
                },
                text = {
                    Text(
                        completionError,
                        color = White
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            completionError = ""
                        }
                    ) {
                        Text("Mengerti", color = Purple)
                    }
                }
            )
        }

        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    "CAPSTIFY",
                    color = Purple,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Pesanan",
                    color = White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Halo, ${userName.ifBlank { "Admin" }}",
                    color = Grey,
                    fontSize = 12.sp
                )
            }

            IconButton(onClick = onRefreshProducts) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Refresh produk",
                    tint = Grey
                )
            }

            IconButton(onClick = onLogout) {
                Icon(
                    Icons.Default.Logout,
                    contentDescription = "Keluar",
                    tint = Grey
                )
            }
        }

        if (connectionMessage.isNotBlank()) {
            Text(
                connectionMessage,
                color = Red,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        TabRow(
            selectedTabIndex = selectedRecapTab,
            containerColor = DarkCard,
            contentColor = Purple
        ) {
            listOf("Detail Pesanan", "Harian", "Mingguan", "Bulanan").forEachIndexed { index, title ->
                Tab(
                    selected = selectedRecapTab == index,
                    onClick = { selectedRecapTab = index },
                    text = { Text(title, fontSize = 11.sp, color = if (selectedRecapTab == index) Purple else Grey) }
                )
            }
        }

        if (selectedRecapTab == 0) {
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                selected = null
                completionError = ""
                showForm = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Purple
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Tambah Pesanan")
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    "Cari nama, produk, nomor pesanan...",
                    color = Grey
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = Grey
                )
            },
            singleLine = true,
            colors = fieldColors()
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.horizontalScroll(
                rememberScrollState()
            ),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "Semua",
                "Belum Diproses",
                "Sedang Diproses",
                "Siap Dikirim",
                "Dalam Perjalanan",
                "Selesai",
                "Dibatalkan"
            ).forEach { status ->
                FilterChip(
                    selected = filter == status,
                    onClick = { filter = status },
                    label = {
                        Text(
                            when (status) {
                                "Belum Diproses" -> "Belum"
                                "Sedang Diproses" -> "Proses"
                                "Siap Dikirim" -> "Siap Kirim"
                                "Dalam Perjalanan" -> "Perjalanan"
                                "Selesai" -> "Selesai"
                                "Dibatalkan" -> "Batal"
                                else -> "Semua"
                            },
                            fontSize = 11.sp
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Purple,
                        selectedLabelColor = White,
                        labelColor = Grey
                    )
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            "${orders.size} pesanan tersimpan",
            color = Grey,
            fontSize = 12.sp
        )

        Spacer(Modifier.height(8.dp))

        val filtered = orders.filter { order ->
            val matchesFilter =
                filter == "Semua" || order.status == filter

            val matchesSearch = listOf(
                order.product,
                order.orderNumber,
                order.recipient,
                order.tracking,
                order.platform
            ).any {
                it.contains(search, ignoreCase = true)
            }

            matchesFilter && matchesSearch
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Inventory2,
                        contentDescription = null,
                        tint = Grey,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        "Belum ada pesanan",
                        color = Grey
                    )

                    Text(
                        "Tekan Tambah Pesanan untuk memulai.",
                        color = Grey,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.id }
                ) { order ->
                    OrderCard(
                        order = order,
                        onClick = {
                            selected = order
                            completionError = ""
                            showForm = true
                        },
                        onToggleLock = {
                            val updated = orders.map {
                                if (it.id == order.id) {
                                    it.copy(locked = !it.locked)
                                } else {
                                    it
                                }
                            }
                            onOrdersChanged(updated)
                        }
                    )
                }
            }
        }

        if (hasMoreOrders) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLoadMoreOrders,
                enabled = !loadingMoreOrders,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Purple),
                border = androidx.compose.foundation.BorderStroke(1.dp, Purple),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (loadingMoreOrders) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Purple
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Memuat pesanan...")
                } else {
                    Text("Muat Pesanan Lainnya")
                }
            }
        }
        } else {
            OrderRecapScreen(orders = orders, selectedTab = selectedRecapTab, modifier = Modifier.weight(1f))
        }
    }

    if (celebration) {
        AlertDialog(
            onDismissRequest = {
                celebration = false
            },
            containerColor = DarkCard,
            title = {
                Text(
                    "Pesanan Selesai! 🎉",
                    color = Purple
                )
            },
            text = {
                Text(
                    "Status pesanan berhasil diperbarui dan tersinkron ke website.",
                    color = White
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { celebration = false }
                ) {
                    Text("Mantap!", color = Purple)
                }
            }
        )
    }
}
private fun localDateFromTimestamp(value: String): String {
    if (value.isBlank()) return ""
    if (value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return value
    if (value.contains("T00:00:00+07:00")) return value.take(10)
    return try {
        val input = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = input.parse(value) ?: return ""
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }.format(date)
    } catch (_: Exception) { "" }
}

private fun orderCreatedDay(order: OrderData): String =
    localDateFromTimestamp(order.createdAt).ifBlank {
        try {
            val parsed = SimpleDateFormat("dd-MM-yyyy", Locale("id", "ID")).parse(order.orderDate)
            if (parsed == null) "" else SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parsed)
        } catch (_: Exception) { "" }
    }

@Composable
private fun OrderRecapScreen(orders: List<OrderData>, selectedTab: Int, modifier: Modifier = Modifier) {
    val zone = TimeZone.getTimeZone("Asia/Jakarta")
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date()) }
    val calendar = remember(today) {
        Calendar.getInstance(zone).apply {
            time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(today) ?: Date()
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
    }
    val from: String
    val to: String
    val title: String
    when (selectedTab) {
        1 -> { from = today; to = today; title = "Rekap Harian — $today" }
        2 -> {
            from = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
            val end = (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 6) }
            to = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(end.time)
            title = "Rekap Mingguan — $from s.d. $to"
        }
        else -> {
            val month = today.substring(0, 7)
            from = "$month-01"
            val end = (calendar.clone() as Calendar).apply {
                time = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(today) ?: Date()
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            }
            to = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(end.time)
            title = "Rekap Bulanan — ${SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(end.time)}"
        }
    }
    val inPeriod = orders.filter { val day = orderCreatedDay(it); day >= from && day <= to }
    val receiptInPeriod = orders.filter { val day = localDateFromTimestamp(it.trackingReceivedAt); day.isNotBlank() && day >= from && day <= to }
    val shippedInPeriod = orders.filter { val day = localDateFromTimestamp(it.shippedAt); day.isNotBlank() && day >= from && day <= to }
    val unprocessedInPeriod = inPeriod.count { it.status == "Belum Diproses" }
    val inTransit = orders.filter { it.status == "Dalam Perjalanan" }
    val orderCount = inPeriod.size
    val transitQuantity = inTransit.sumOf { it.quantity.toIntOrNull() ?: 0 }
    val revenue = inPeriod.filter { it.status != "Dibatalkan" }.sumOf {
        ((it.price.toLongOrNull() ?: 0L) - it.refundAmount).coerceAtLeast(0L)
    }
    val moneyFormat = java.text.NumberFormat.getCurrencyInstance(Locale("id", "ID"))

    Column(modifier = modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(title, color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (selectedTab == 0) {
            Text("Daftar pesanan dari database yang sama dengan halaman Pesanan.", color = Grey, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("No.", "Tanggal Pesanan", "No. Pesanan", "Platform", "Pembayaran", "Produk", "Jumlah", "Harga", "Status").forEach { h ->
                    Text(h, color = Purple, fontSize = 10.sp, modifier = Modifier.width(115.dp).padding(5.dp))
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(orders.sortedByDescending { it.remoteOrderId }.withIndex().toList()) { indexed ->
                    val order = indexed.value
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).background(DarkCard, RoundedCornerShape(8.dp)).padding(vertical = 8.dp)) {
                        val statusLabel = if (localDateFromTimestamp(order.shippedAt) == today && order.status == "Dalam Perjalanan") "Dikirim Hari Ini" else order.status
                        listOf(
                            (indexed.index + 1).toString(), order.orderDate, order.orderNumber, order.platform,
                            if (order.paymentMethod == "cod") "COD" else "Non-COD",
                            order.items.joinToString { it.productName }.ifBlank { order.product },
                            order.quantity, moneyFormat.format(order.price.toLongOrNull() ?: 0L), statusLabel
                        ).forEach { value -> Text(value, color = White, fontSize = 10.sp, modifier = Modifier.width(115.dp).padding(5.dp)) }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
            RecapMetric(if (selectedTab == 1) "Order Masuk" else "Order Masuk pada Periode", orderCount.toString())
            RecapMetric("Barang Sudah Ada Resi", receiptInPeriod.size.toString())
            RecapMetric("Diserahkan ke Logistik", shippedInPeriod.size.toString())
            RecapMetric("Barang Belum Diproses", unprocessedInPeriod.toString())
            RecapMetric("Jumlah Barang Dalam Perjalanan Saat Ini", transitQuantity.toString())
            RecapMetric("Total Pendapatan", moneyFormat.format(revenue))
            Spacer(Modifier.height(12.dp))
            Text("Aktivitas pesanan", color = White, fontWeight = FontWeight.SemiBold)
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(inPeriod.sortedByDescending { it.remoteOrderId }) { order ->
                    Column(modifier = Modifier.fillMaxWidth().background(DarkCard, RoundedCornerShape(10.dp)).padding(12.dp)) {
                        Text(order.orderNumber, color = White, fontWeight = FontWeight.Bold)
                        Text("Dibuat: ${orderCreatedDay(order).ifBlank { order.orderDate }} · Dikirim: ${localDateFromTimestamp(order.shippedAt).ifBlank { "—" }} · Selesai: ${localDateFromTimestamp(order.completedAt).ifBlank { "—" }}", color = Grey, fontSize = 10.sp)
                        Text("${order.platform} · ${order.quantity} barang · ${moneyFormat.format(order.price.toLongOrNull() ?: 0L)} · ${order.status}", color = White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapMetric(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).background(DarkCard, RoundedCornerShape(10.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Grey, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(value, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

private class OrderLineDraft(
    initialName: String = "",
    initialQuantity: String = "1",
    initialTotal: String = ""
) {
    var name by mutableStateOf(initialName)
    var quantity by mutableStateOf(initialQuantity)
    var total by mutableStateOf(initialTotal)
    var expanded by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
private fun todayJakartaIso(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }.format(Date())

@Composable
private fun ReportDateField(label: String, value: String, onValueChange: (String) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"))
            try {
                val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value.take(10))
                if (parsed != null) calendar.time = parsed
            } catch (_: Exception) { }
            DatePickerDialog(
                context,
                { _, year, month, day ->
                    onValueChange(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = White)
    ) {
        Text("$label: $value", color = White)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun OrderEditor(
    order: OrderData?,
    products: List<ProductData>,
    loadingProducts: Boolean,
    onRefreshProducts: () -> Unit,
    onRefundOrder: suspend (OrderData, Long, Boolean) -> Unit,
    onSave: (OrderData) -> Unit,
    onAdvance: (OrderData, String) -> Unit,
    onCancel: () -> Unit
) {
    val editorScope = rememberCoroutineScope()

    var platform by remember(order?.id) { mutableStateOf(order?.platform ?: "TikTok") }
    var orderNumber by remember(order?.id) { mutableStateOf(order?.orderNumber ?: "") }
    var orderDate by remember(order?.id) {
        mutableStateOf(order?.orderDate ?: SimpleDateFormat("dd-MM-yyyy", Locale("id", "ID")).format(Date()))
    }
    var paymentMethod by remember(order?.id) { mutableStateOf(order?.paymentMethod ?: "non_cod") }
    var courier by remember(order?.id) { mutableStateOf(order?.courier ?: "") }
    var tracking by remember(order?.id) { mutableStateOf(order?.tracking ?: "") }
    var trackingReceivedDate by remember(order?.id) {
        mutableStateOf(order?.trackingReceivedAt?.take(10)?.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) } ?: todayJakartaIso())
    }
    var handoverDate by remember(order?.id) {
        mutableStateOf(order?.shippedAt?.take(10)?.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) } ?: todayJakartaIso())
    }
    var city by remember(order?.id) { mutableStateOf(order?.city ?: "") }
    var recipient by remember(order?.id) { mutableStateOf(order?.recipient ?: "") }
    var phone by remember(order?.id) { mutableStateOf(order?.customerPhone ?: "") }
    var address by remember(order?.id) { mutableStateOf(order?.address ?: "") }
    var error by remember { mutableStateOf("") }
    var showRefundDialog by remember(order?.id) { mutableStateOf(false) }
    var refundInput by remember(order?.id) { mutableStateOf(order?.refundAmount?.toString() ?: "0") }
    var returnStockInput by remember(order?.id) { mutableStateOf(false) }
    var refundLoading by remember { mutableStateOf(false) }
    var platformExpanded by remember { mutableStateOf(false) }
    val lines = remember(order?.id) {
        mutableStateListOf<OrderLineDraft>().apply {
            if (order == null) add(OrderLineDraft())
            else if (order.items.isNotEmpty()) order.items.forEach {
                add(OrderLineDraft(it.productName, it.quantity.toString(), it.totalPrice.toString()))
            }
            else if (order.product.isNotBlank()) add(OrderLineDraft(order.product, order.quantity, order.price))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Black).statusBarsPadding()
            .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(if (order == null) "Pesanan Baru" else "Detail Pesanan", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)

        if (order?.synced == true) {
            Text("Pesanan sudah tersinkron ke website.", color = Green, fontSize = 13.sp)
            Text("Nomor: ${order.orderNumber}", color = White)
            Text("Platform: ${order.platform}", color = White)
            Text("Rincian produk", color = Grey, fontWeight = FontWeight.SemiBold)
            if (order.items.isNotEmpty()) {
                order.items.forEach { line ->
                    Text("${line.productName} · ${line.quantity} · ${java.text.NumberFormat.getCurrencyInstance(Locale("id", "ID")).format(line.totalPrice)}", color = White)
                }
            } else {
                Text("${order.product} · ${order.quantity} · ${order.price}", color = White)
            }
            Text("Pembayaran: ${if (order.paymentMethod == "cod") "COD" else "Non-COD"}", color = White)
            Text("Status: ${order.status}", color = White)
            if (order.status in listOf("Dalam Perjalanan", "Selesai")) {
                if (order.refundAmount > 0L) {
                    Text("Pengurang refund tercatat: Rp${java.text.NumberFormat.getIntegerInstance(Locale("id", "ID")).format(order.refundAmount)}", color = Grey)
                } else {
                    Button(
                        onClick = { refundInput = ""; returnStockInput = false; showRefundDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Purple)
                    ) { Text("Catat Refund", color = White) }
                }
                Text("Stok barang dikembalikan: ${if (order.stockReturned) "Ya" else "Tidak"}", color = Grey)
            }


            if (order.status == "Belum Diproses" && order.remoteOrderId > 0L) {
                Button(onClick = { onAdvance(order, "Sedang Diproses") }, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Mulai Proses Pengemasan", color = White) }
            } else if (order.status == "Sedang Diproses" && order.remoteOrderId > 0L) {
                Divider(color = DarkCard)
                Text("Informasi Pengiriman", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = courier, onValueChange = { courier = it }, label = { Text("Kurir / Logistik") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = tracking, onValueChange = { tracking = it }, label = { Text("Nomor resi") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                ReportDateField("Tanggal resi diterbitkan platform", trackingReceivedDate) { trackingReceivedDate = it }
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Tujuan / Kota (opsional)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = recipient, onValueChange = { recipient = it }, label = { Text("Nama penerima (opsional)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Nomor HP (opsional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat lengkap (opsional)") }, minLines = 2, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                Button(
                    onClick = {
                        error = when {
                            courier.isBlank() -> "Kurir wajib diisi."
                            tracking.isBlank() -> "Nomor resi wajib diisi."
                            else -> ""
                        }
                        if (error.isBlank()) onAdvance(order.copy(courier = courier, tracking = tracking, trackingReceivedAt = trackingReceivedDate, city = city, recipient = recipient, customerPhone = phone, address = address), "Siap Dikirim")
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Purple)
                ) { Text("Siap Dikirim", color = White) }
                if (error.isNotBlank()) Text(error, color = Red)
            } else if (order.status == "Siap Dikirim" && order.remoteOrderId > 0L) {
                ReportDateField("Tanggal diserahkan ke logistik", handoverDate) { handoverDate = it }
                Button(onClick = { onAdvance(order.copy(shippedAt = handoverDate), "Dalam Perjalanan") }, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("Sudah Diserahkan ke Logistik", color = White) }
            } else if (order.status == "Dalam Perjalanan" && order.remoteOrderId > 0L) {
                Button(onClick = { onAdvance(order, "Selesai") }, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Green)) { Text("Tandai Selesai", color = Black) }
            } else if (order.status == "Selesai") {
                Text("Pesanan sudah selesai.", color = Green)
            }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Kembali", color = White) }
            if (showRefundDialog && order != null) {
                AlertDialog(
                    onDismissRequest = { if (!refundLoading) showRefundDialog = false },
                    containerColor = DarkCard,
                    title = { Text("Catat Refund", color = White) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Masukkan nominal pengurang pendapatan. Gabungkan biaya ongkir/kerugian jika ada. Hanya dicatat satu kali.", color = Grey)
                            OutlinedTextField(value = refundInput, onValueChange = { refundInput = it.filter { ch -> ch.isDigit() } }, label = { Text("Pengurang pendapatan (Rp)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                            if (error.isNotBlank()) Text(error, color = Red)
                            if (!order.stockReturned) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = returnStockInput, onCheckedChange = { returnStockInput = it })
                                    Text("SEMUA barang sudah kembali dan layak dijual (stok seluruh item)", color = White)
                                }
                            } else {
                                Text("Stok sudah pernah dikembalikan dan tidak dapat dikembalikan lagi.", color = Grey)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !refundLoading, onClick = {
                            val amount = refundInput.toLongOrNull() ?: 0L
                            if (amount <= 0L || amount > 1_000_000_000_000L || order.refundAmount > 0L) {
                                error = "Nominal harus lebih dari 0 dan refund hanya dapat dicatat satu kali."
                            } else {
                                refundLoading = true
                                error = ""
                                editorScope.launch {
                                    try {
                                        onRefundOrder(order, amount, returnStockInput && !order.stockReturned)
                                        showRefundDialog = false
                                        onCancel()
                                    } catch (e: Exception) {
                                        error = e.message ?: "Gagal menyimpan refund."
                                    } finally { refundLoading = false }
                                }
                            }
                        }) { Text(if (refundLoading) "Menyimpan..." else "Simpan", color = Purple) }
                    },
                    dismissButton = { TextButton(onClick = { showRefundDialog = false }, enabled = !refundLoading) { Text("Batal", color = Grey) } }
                )
            }
            return@Column
        }

        if (order?.locked == true) {
            Text("Pesanan ini terkunci. Buka kunci dari daftar pesanan untuk mengedit.", color = Red)
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Kembali", color = White) }
            return@Column
        }

        Text("Platform", color = Grey)
        ExposedDropdownMenuBox(expanded = platformExpanded, onExpandedChange = { platformExpanded = !platformExpanded }) {
            OutlinedTextField(value = platform, onValueChange = {}, readOnly = true, label = { Text("Pilih platform") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = platformExpanded) }, modifier = Modifier.fillMaxWidth().menuAnchor(), colors = fieldColors())
            ExposedDropdownMenu(expanded = platformExpanded, onDismissRequest = { platformExpanded = false }) {
                listOf("TikTok", "Shopee", "Web").forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { platform = option; platformExpanded = false })
                }
            }
        }
        OutlinedTextField(value = orderNumber, onValueChange = { orderNumber = it }, label = { Text("Nomor pesanan") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())
        OutlinedTextField(value = orderDate, onValueChange = { orderDate = it }, label = { Text("Tanggal pesanan (DD-MM-YYYY)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors())

        Divider(color = DarkCard)
        Text("Produk dalam pesanan", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("Pilih dari katalog atau ketik nama produk baru. Isi total harga untuk setiap produk.", color = Grey, fontSize = 12.sp)
        lines.forEachIndexed { index, line ->
            Card(colors = CardDefaults.cardColors(containerColor = DarkCard), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Produk ${index + 1}", color = White, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        if (lines.size > 1) TextButton(onClick = { lines.remove(line) }) { Text("Hapus", color = Red) }
                    }
                    ExposedDropdownMenuBox(expanded = line.expanded, onExpandedChange = { line.expanded = !line.expanded }) {
                        OutlinedTextField(value = line.name, onValueChange = { line.name = it; line.expanded = true }, label = { Text("Nama produk") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = line.expanded) }, modifier = Modifier.fillMaxWidth().menuAnchor(), colors = fieldColors())
                        ExposedDropdownMenu(expanded = line.expanded, onDismissRequest = { line.expanded = false }) {
                            products.filter { it.name.contains(line.name, ignoreCase = true) && line.name.isNotBlank() }.take(8).forEach { product ->
                                DropdownMenuItem(text = { Column { Text(product.name); Text("Stok: ${product.stock}", color = Grey, fontSize = 11.sp) } }, onClick = { line.name = product.name; line.expanded = false })
                            }
                            if (line.name.isNotBlank() && products.none { it.name.equals(line.name.trim(), ignoreCase = true) }) {
                                DropdownMenuItem(text = { Text("Gunakan produk baru: ${line.name}", color = Purple) }, onClick = { line.expanded = false })
                            }
                        }
                    }
                    OutlinedTextField(value = line.quantity, onValueChange = { line.quantity = it.filter(Char::isDigit) }, label = { Text("Jumlah") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                    OutlinedTextField(value = line.total, onValueChange = { line.total = it.filter(Char::isDigit) }, label = { Text("Total harga produk (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                }
            }
        }
        OutlinedButton(onClick = { lines.add(OrderLineDraft()) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Purple)) { Text("＋ Tambah Produk") }

        Divider(color = DarkCard)
        Text("Metode Pembayaran", color = Grey, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(selected = paymentMethod == "cod", onClick = { paymentMethod = "cod" }, label = { Text("COD") }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Purple, selectedLabelColor = White, labelColor = Grey))
            FilterChip(selected = paymentMethod == "non_cod", onClick = { paymentMethod = "non_cod" }, label = { Text("NONCOD") }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Purple, selectedLabelColor = White, labelColor = Grey))
        }
        if (error.isNotBlank()) Text(error, color = Red)
        Button(
            onClick = {
                val parsedLines = lines.mapNotNull { line ->
                    val name = line.name.trim()
                    val qty = line.quantity.toIntOrNull() ?: 0
                    val total = line.total.toLongOrNull() ?: -1L
                    val product = products.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    if (name.isBlank() || qty < 1 || total < 0) null
                    else OrderLineData(product?.id ?: 0L, name, qty, total)
                }
                error = when {
                    orderNumber.isBlank() -> "Nomor pesanan wajib diisi."
                    !Regex("\\d{2}-\\d{2}-\\d{4}").matches(orderDate) -> "Tanggal harus menggunakan format DD-MM-YYYY."
                    parsedLines.size != lines.size || parsedLines.isEmpty() -> "Lengkapi nama produk, jumlah, dan total harga setiap produk."
                    else -> ""
                }
                if (error.isBlank()) {
                    val total = parsedLines.sumOf { it.totalPrice }
                    val first = parsedLines.first()
                    onSave(OrderData(
                        id = System.currentTimeMillis(), platform = platform,
                        product = parsedLines.joinToString(", ") { it.productName },
                        quantity = parsedLines.sumOf { it.quantity }.toString(),
                        price = total.toString(), orderNumber = orderNumber.trim(), orderDate = orderDate,
                        status = "Belum Diproses", paymentMethod = paymentMethod,
                        productId = first.productId, items = parsedLines
                    ))
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) { Text("Simpan Pesanan", color = White) }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Kembali", color = White) }
        if (loadingProducts) Text("Memuat katalog produk...", color = Grey)
        TextButton(onClick = onRefreshProducts, modifier = Modifier.fillMaxWidth()) { Text("Muat ulang katalog", color = Purple) }
    }
}

@Composable
fun OrderCard(
    order: OrderData,
    onClick: () -> Unit,
    onToggleLock: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = order.synced || !order.locked) {
                onClick()
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = DarkCard
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        order.orderNumber.ifBlank {
                            "Pesanan tanpa nomor"
                        },
                        color = White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )

                    Text(
                        "${order.platform} • ${order.orderDate}",
                        color = Grey,
                        fontSize = 12.sp
                    )
                }

                IconButton(
                    onClick = onToggleLock,
                    enabled = !order.synced
                ) {
                    Icon(
                        imageVector = if (order.locked) {
                            Icons.Default.Lock
                        } else {
                            Icons.Default.LockOpen
                        },
                        contentDescription = when {
                            order.synced -> "Pesanan tersinkronisasi"
                            order.locked -> "Buka kunci pesanan"
                            else -> "Kunci pesanan"
                        },
                        tint = if (order.synced) Green else if (order.locked) Red else Green
                    )
                }
            }

            Divider(color = Black)

            Text(
                order.product,
                color = White,
                fontWeight = FontWeight.Medium
            )

            Text(
                "Jumlah: ${order.quantity}",
                color = Grey,
                fontSize = 13.sp
            )

            Text(
                "Penerima: ${order.recipient.ifBlank { "-" }}",
                color = Grey,
                fontSize = 13.sp
            )

            Text(
                "Kurir: ${order.courier.ifBlank { "-" }}",
                color = Grey,
                fontSize = 13.sp
            )

            Text(
                "Pembayaran: ${if (order.paymentMethod == "cod") "COD" else "Non-COD"}",
                color = Grey,
                fontSize = 13.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when (order.status) {
                        "Selesai" ->
                            Green.copy(alpha = 0.15f)

                        "Siap Dikirim", "Dalam Perjalanan" ->
                            Purple.copy(alpha = 0.2f)

                        else ->
                            Grey.copy(alpha = 0.15f)
                    }
                ) {
                    Text(
                        order.status,
                        color = when (order.status) {
                            "Selesai" -> Green
                            "Siap Dikirim", "Dalam Perjalanan" -> Purple
                            else -> White
                        },
                        fontSize = 11.sp,
                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 7.dp
                        )
                    )
                }

                if (order.synced) {
                    Text(
                        "TERSINKRON",
                        color = Green,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else if (order.locked) {
                    Text(
                        "TERKUNCI",
                        color = Red,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        "Ketuk untuk detail",
                        color = Grey,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun fieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = White,
        unfocusedTextColor = White,
        disabledTextColor = Grey,
        focusedBorderColor = Purple,
        unfocusedBorderColor = Grey,
        focusedLabelColor = Purple,
        unfocusedLabelColor = Grey,
        cursorColor = Purple,
        focusedContainerColor = DarkCard,
        unfocusedContainerColor = DarkCard,
        disabledContainerColor = DarkCard,
        focusedLeadingIconColor = Purple,
        unfocusedLeadingIconColor = Grey,
        focusedTrailingIconColor = Purple,
        unfocusedTrailingIconColor = Grey
    )

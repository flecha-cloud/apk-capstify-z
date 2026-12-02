
package com.capstify.adminz

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ProductData(
    val id: Long,
    val sku: String,
    val name: String,
    val variant: String = "",
    val price: Double = 0.0,
    val stock: Int = 0
) {
    val displayName: String
        get() = if (variant.isBlank()) name else "$name - $variant"
}

data class RemoteOrderResult(
    val id: Long,
    val status: String
)

data class OrderLineData(
    val productId: Long = 0L,
    val productName: String,
    val quantity: Int,
    val totalPrice: Long
)

data class OrderData(
    val id: Long,
    val platform: String,
    val product: String,
    val quantity: String,
    val price: String,
    val orderNumber: String,
    val orderDate: String,
    val courier: String = "",
    val tracking: String = "",
    val trackingReceivedAt: String = "",
    val city: String = "",
    val recipient: String = "",
    val address: String = "",
    val status: String = "Belum Diproses",
    val paymentMethod: String = "non_cod",
    val locked: Boolean = false,
    val productId: Long = 0L,
    val customerPhone: String = "",
    val synced: Boolean = false,
    val remoteOrderId: Long = 0L,
    val items: List<OrderLineData> = emptyList(),
    val refundAmount: Long = 0L,
    val stockReturned: Boolean = false,
    val createdAt: String = "",
    val shippedAt: String = "",
    val completedAt: String = ""
)

object OrderStorage {

    private const val PREFS_NAME = "capstify_orders"
    private const val ORDERS_KEY = "saved_orders"

    fun load(context: Context): List<OrderData> {
        return try {
            val preferences = context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )

            val savedData = preferences.getString(
                ORDERS_KEY,
                "[]"
            ) ?: "[]"

            val jsonArray = JSONArray(savedData)

            buildList {
                for (index in 0 until jsonArray.length()) {
                    val item = jsonArray.optJSONObject(index)
                        ?: continue

                    add(
                        OrderData(
                            id = item.optLong("id"),
                            platform = item.optString("platform"),
                            product = item.optString("product"),
                            quantity = item.optString("quantity"),
                            price = item.optString("price"),
                            orderNumber = item.optString("orderNumber"),
                            orderDate = item.optString("orderDate"),
                            courier = item.optString("courier"),
                            tracking = item.optString("tracking"),
                            trackingReceivedAt = item.optString("trackingReceivedAt"),
                            city = item.optString("city"),
                            recipient = item.optString("recipient"),
                            address = item.optString("address"),
                            status = item.optString("status", "Belum Diproses"),
                            paymentMethod = item.optString("paymentMethod", "non_cod"),
                            locked = item.optBoolean("locked", false),
                            productId = item.optLong("productId", 0L),
                            customerPhone = item.optString("customerPhone"),
                            synced = item.optBoolean("synced", false),
                            remoteOrderId = item.optLong("remoteOrderId", 0L),
                            refundAmount = item.optLong("refundAmount", 0L),
                            stockReturned = item.optBoolean("stockReturned", false),
                            createdAt = item.optString("createdAt"),
                            shippedAt = item.optString("shippedAt"),
                            completedAt = item.optString("completedAt"),
                            items = item.optJSONArray("items")?.let { lines ->
                                buildList {
                                    for (lineIndex in 0 until lines.length()) {
                                        val line = lines.optJSONObject(lineIndex) ?: continue
                                        add(OrderLineData(
                                            productId = line.optLong("productId", 0L),
                                            productName = line.optString("productName"),
                                            quantity = line.optInt("quantity", 1),
                                            totalPrice = line.optLong("totalPrice", 0L)
                                        ))
                                    }
                                }
                            } ?: emptyList()
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(
        context: Context,
        orders: List<OrderData>
    ) {
        val jsonArray = JSONArray()

        orders.forEach { order ->
            val item = JSONObject().apply {
                put("id", order.id)
                put("platform", order.platform)
                put("product", order.product)
                put("quantity", order.quantity)
                put("price", order.price)
                put("orderNumber", order.orderNumber)
                put("orderDate", order.orderDate)
                put("courier", order.courier)
                put("tracking", order.tracking)
                put("trackingReceivedAt", order.trackingReceivedAt)
                put("city", order.city)
                put("recipient", order.recipient)
                put("address", order.address)
                put("status", order.status)
                put("paymentMethod", order.paymentMethod)
                put("locked", order.locked)
                put("productId", order.productId)
                put("customerPhone", order.customerPhone)
                put("synced", order.synced)
                put("remoteOrderId", order.remoteOrderId)
                put("refundAmount", order.refundAmount)
                put("stockReturned", order.stockReturned)
                put("createdAt", order.createdAt)
                put("shippedAt", order.shippedAt)
                put("completedAt", order.completedAt)
                put("items", JSONArray().apply {
                    order.items.forEach { line ->
                        put(JSONObject().apply {
                            put("productId", line.productId)
                            put("productName", line.productName)
                            put("quantity", line.quantity)
                            put("totalPrice", line.totalPrice)
                        })
                    }
                })
            }

            jsonArray.put(item)
        }

        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putString(ORDERS_KEY, jsonArray.toString())
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .remove(ORDERS_KEY)
            .apply()
    }
}

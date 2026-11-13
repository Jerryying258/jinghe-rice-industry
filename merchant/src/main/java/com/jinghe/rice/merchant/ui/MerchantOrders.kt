@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jinghe.rice.merchant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jinghe.rice.common.ui.EmptyState
import com.jinghe.rice.common.ui.InfoRow
import com.jinghe.rice.common.ui.JingheColors
import com.jinghe.rice.common.ui.PriceText
import com.jinghe.rice.common.ui.SectionTitle
import com.jinghe.rice.common.ui.StatusPill
import com.jinghe.rice.common.ui.rememberMutableStateOf
import com.jinghe.rice.merchant.data.MerchantRepository
import com.jinghe.rice.shared.model.CancelRequestStatus
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.Validation
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MerchantOrdersScreen(
    orders: List<OrderDto>,
    onOrder: (OrderDto) -> Unit,
    onRefresh: () -> Unit,
) {
    var filter by rememberMutableStateOf("全部")
    val visible = when (filter) {
        "待接单" -> orders.filter { it.status == OrderStatus.PENDING_ACCEPT }
        "待支付" -> orders.filter { it.status == OrderStatus.PENDING_PAYMENT }
        "待核款" -> orders.filter { it.status == OrderStatus.PENDING_CONFIRM }
        "已完成" -> orders.filter { it.status == OrderStatus.COMPLETED }
        "已取消" -> orders.filter { it.status == OrderStatus.CANCELLED }
        "异常" -> orders.filter { it.abnormal }
        else -> orders
    }
    Column(Modifier.fillMaxSize()) {
        SectionTitle(
            "订单管理",
            "状态以服务端为准",
            action = "刷新",
            onAction = onRefresh,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf("全部", "待接单", "待支付", "待核款", "已完成", "已取消", "异常").forEach {
                FilterChip(filter == it, { filter = it }, label = { Text(it) })
            }
        }
        if (visible.isEmpty()) {
            EmptyState("没有符合条件的订单", "订单状态变化后，下拉刷新或等待自动刷新。")
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp),
            ) {
                items(visible, key = { it.id }) { order ->
                    MerchantOrderCard(order, onClick = { onOrder(order) })
                }
            }
        }
    }
}

@Composable
fun MerchantOrderDetail(
    order: OrderDto,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
    onDismiss: () -> Unit,
    onUpdated: (OrderDto) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by rememberMutableStateOf(false)
    var action by rememberMutableStateOf<String?>(null)
    var rejectReason by rememberMutableStateOf("")
    var cancelNote by rememberMutableStateOf("")
    var refundAmount by rememberMutableStateOf(
        BigDecimal.valueOf(order.actualPaidCents ?: order.totalCents, 2).stripTrailingZeros().toPlainString(),
    )
    var refundReason by rememberMutableStateOf("")

    fun runAction(name: String, block: suspend () -> OrderDto) {
        scope.launch {
            busy = true
            runCatching { block() }
                .onSuccess {
                    onUpdated(it)
                    snackbar.showSnackbar("${name}成功")
                    action = null
                }
                .onFailure { snackbar.showSnackbar(it.merchantMessage()) }
            busy = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("订单详情") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.ArrowBack, "返回")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = JingheColors.WarmRice),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(JingheColors.WarmRice),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(17.dp)) {
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text(order.orderNo, color = JingheColors.Muted, fontSize = 11.sp)
                                    Text(statusTitle(order), style = MaterialTheme.typography.titleLarge)
                                }
                                StatusPill(order.status, order.abnormal)
                            }
                            if (order.paymentReminderDue) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (order.abnormal) "已申报付款超过 72 小时，库存仍持续占用"
                                    else "申报付款已超过 24 小时，请尽快人工核实",
                                    color = JingheColors.Alert,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(17.dp)) {
                            Text("客户与配送", fontWeight = FontWeight.SemiBold)
                            InfoRow("客户", order.customerName)
                            InfoRow("收货人", order.recipient)
                            InfoRow("电话", order.phone)
                            Text(order.address, color = JingheColors.Muted, modifier = Modifier.padding(vertical = 4.dp))
                            InfoRow("期望送达", order.expectedDeliveryTime)
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(17.dp)) {
                            Text("商品快照", fontWeight = FontWeight.SemiBold)
                            order.items.forEach { line ->
                                Row(Modifier.padding(vertical = 7.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(line.spuName)
                                        Text(
                                            "${line.skuVariety} · ${Validation.formatWeight(line.weightKg)} ×${line.quantity}",
                                            color = JingheColors.Muted,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    Text(Validation.formatMoney(line.subtotalCents))
                                }
                            }
                            Divider(Modifier.padding(vertical = 7.dp))
                            InfoRow("商品小计", Validation.formatMoney(order.itemsSubtotalCents))
                            InfoRow("配送费", Validation.formatMoney(order.deliveryFeeCents))
                            Row {
                                Text("订单总额", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                PriceText(order.totalCents)
                            }
                            order.refund?.let {
                                Spacer(Modifier.height(8.dp))
                                Surface(color = JingheColors.Alert.copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("退款 ${Validation.formatMoney(it.amountCents)}", color = JingheColors.Alert)
                                        Text("${it.reason} · ${formatMerchantDate(it.createdAt)}", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                order.cancelRequest?.let { request ->
                    item {
                        Surface(
                            color = JingheColors.Harvest.copy(alpha = 0.09f),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Column(Modifier.padding(17.dp)) {
                                Text("客户取消申请", fontWeight = FontWeight.SemiBold)
                                Text("原因：${request.reason}")
                                Text("状态：${cancelStateText(request.status)}", color = JingheColors.Muted, fontSize = 12.sp)
                                if (request.merchantNote.isNotBlank()) {
                                    Text("商户意见：${request.merchantNote}", color = JingheColors.Muted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(17.dp)) {
                            Text("操作记录", fontWeight = FontWeight.SemiBold)
                            order.events.forEach { event ->
                                Row(Modifier.padding(top = 10.dp)) {
                                    Box(Modifier.padding(top = 5.dp).size(7.dp).background(JingheColors.Sprout, CircleShape))
                                    Spacer(Modifier.width(9.dp))
                                    Column {
                                        Text(event.description, fontSize = 13.sp)
                                        Text(formatMerchantDate(event.createdAt), color = JingheColors.Muted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    if (busy) {
                        Row(
                            Modifier.fillMaxWidth().padding(18.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) { CircularProgressIndicator(color = JingheColors.RiceGreen) }
                    } else {
                        OrderActions(
                            order = order,
                            onAccept = { runAction("接单") { repository.accept(order.id) } },
                            onReject = { action = "reject" },
                            onCancelDecision = { action = "decision" },
                            onCancel = { action = "cancel" },
                            onConfirm = { runAction("确认收款") { repository.confirmPayment(order.id) } },
                            onRefund = { action = "refund" },
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }

    when (action) {
        "reject" -> AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("拒绝接单") },
            text = {
                OutlinedTextField(
                    rejectReason,
                    { rejectReason = it },
                    label = { Text("拒绝原因（选填）") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runAction("拒单") {
                            repository.reject(order.id, rejectReason.ifBlank { "商户暂时无法接单" })
                        }
                    },
                ) { Text("确认拒单", color = JingheColors.Alert) }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("返回") } },
        )
        "decision" -> AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("处理取消申请") },
            text = {
                Column {
                    Text("同意后将关闭订单并释放整单库存；拒绝后订单继续。")
                    Spacer(Modifier.height(9.dp))
                    OutlinedTextField(
                        cancelNote,
                        { cancelNote = it },
                        label = { Text("商户意见（选填）") },
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = { runAction("拒绝取消申请") { repository.decideCancel(order.id, false, cancelNote) } },
                    ) { Text("拒绝") }
                    TextButton(
                        onClick = { runAction("同意取消") { repository.decideCancel(order.id, true, cancelNote) } },
                    ) { Text("同意", color = JingheColors.Alert) }
                }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("返回") } },
        )
        "cancel" -> AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("主动取消订单？") },
            text = { Text("订单尚未申报付款，取消后会释放整单预占库存并通知客户。") },
            confirmButton = {
                TextButton(onClick = { runAction("取消订单") { repository.cancel(order.id) } }) {
                    Text("确认取消", color = JingheColors.Alert)
                }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("返回") } },
        )
        "refund" -> AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("登记线下退款") },
            text = {
                Column {
                    Text("每个已完成订单只能登记一次退款，退款不恢复库存。")
                    Spacer(Modifier.height(9.dp))
                    OutlinedTextField(
                        refundAmount,
                        { refundAmount = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("退款金额（元）") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        refundReason,
                        { refundReason = it },
                        label = { Text("退款原因") },
                    )
                }
            },
            confirmButton = {
                val amount = refundAmount.toBigDecimalOrNull()
                    ?.multiply(BigDecimal(100))
                    ?.setScale(0, java.math.RoundingMode.HALF_UP)
                    ?.toLong()
                TextButton(
                    enabled = amount != null && amount in 1..(order.actualPaidCents ?: order.totalCents) &&
                        refundReason.isNotBlank(),
                    onClick = {
                        runAction("退款") {
                            repository.refund(order.id, amount ?: 0, refundReason)
                        }
                    },
                ) { Text("确认退款", color = JingheColors.Alert) }
            },
            dismissButton = { TextButton(onClick = { action = null }) { Text("返回") } },
        )
    }
}

@Composable
private fun OrderActions(
    order: OrderDto,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onCancelDecision: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onRefund: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            order.status == OrderStatus.PENDING_ACCEPT -> {
                Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("接单并预占库存")
                }
                OutlinedButton(onClick = onReject, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("拒绝接单", color = JingheColors.Alert)
                }
            }
            order.status == OrderStatus.PENDING_PAYMENT -> {
                if (order.cancelRequest?.status == CancelRequestStatus.PENDING) {
                    Button(onClick = onCancelDecision, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Text("处理取消申请")
                    }
                } else {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                        Text("主动取消并释放库存", color = JingheColors.Alert)
                    }
                }
            }
            order.status == OrderStatus.PENDING_CONFIRM -> {
                Button(onClick = onConfirm, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("已人工核实，确认收款")
                }
                Text(
                    "若尚未收到款，订单会继续停留在待确认并占用库存。",
                    color = JingheColors.Muted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            order.status == OrderStatus.COMPLETED && !order.refunded -> {
                OutlinedButton(onClick = onRefund, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("登记线下退款")
                }
            }
        }
    }
}

private fun statusTitle(order: OrderDto): String = when (order.status) {
    OrderStatus.PENDING_ACCEPT -> "等待接单"
    OrderStatus.PENDING_PAYMENT -> "等待客户线下付款"
    OrderStatus.PENDING_CONFIRM -> "等待核实到账"
    OrderStatus.COMPLETED -> if (order.refunded) "已完成 · 已退款" else "已完成"
    OrderStatus.CANCELLED -> order.cancelReason ?: "已取消"
}

private fun cancelStateText(status: CancelRequestStatus): String = when (status) {
    CancelRequestStatus.PENDING -> "待处理"
    CancelRequestStatus.APPROVED -> "已同意"
    CancelRequestStatus.REJECTED -> "已拒绝"
}

private fun formatMerchantDate(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("MM-dd HH:mm")
        .withZone(ZoneId.of("Asia/Shanghai"))
        .format(Instant.parse(iso))
}.getOrDefault(iso)

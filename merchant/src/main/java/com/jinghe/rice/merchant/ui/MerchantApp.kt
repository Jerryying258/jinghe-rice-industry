@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jinghe.rice.merchant.ui

import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.network.ApiClient
import com.jinghe.rice.common.network.ApiException
import com.jinghe.rice.common.ui.EmptyState
import com.jinghe.rice.common.ui.JingheButton
import com.jinghe.rice.common.ui.JingheColors
import com.jinghe.rice.common.ui.OnResumeEffect
import com.jinghe.rice.common.ui.PriceText
import com.jinghe.rice.common.ui.RiceFieldArtwork
import com.jinghe.rice.common.ui.SectionTitle
import com.jinghe.rice.common.ui.StatusPill
import com.jinghe.rice.common.ui.rememberMutableStateOf
import com.jinghe.rice.merchant.data.MerchantRepository
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.StatisticsDto
import com.jinghe.rice.shared.model.StoreConfigDto
import com.jinghe.rice.shared.model.Validation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class MerchantTab(val label: String) {
    DASHBOARD("工作台"),
    PRODUCTS("商品"),
    ORDERS("订单"),
    SETTINGS("我的"),
}

@Composable
fun MerchantApp() {
    val context = LocalContext.current.applicationContext
    val session = remember { SessionStore(context, "jinghe_merchant_session") }
    val repository = remember { MerchantRepository(session) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var privacyAccepted by rememberMutableStateOf(session.privacyAccepted)
    var token by rememberMutableStateOf(session.token)
    var configured by rememberMutableStateOf<Boolean?>(null)
    var serviceUrl by rememberMutableStateOf(session.apiBaseUrl)

    LaunchedEffect(Unit) {
        if (privacyAccepted) {
            configured = runCatching { repository.bootstrap().merchantConfigured }.getOrNull()
        }
    }

    if (!privacyAccepted) {
        MerchantPrivacyScreen(
            onAccept = {
                session.privacyAccepted = true
                privacyAccepted = true
                scope.launch {
                    configured = runCatching { repository.bootstrap().merchantConfigured }.getOrNull()
                }
            },
        )
        return
    }

    if (token == null) {
        when (configured) {
            null -> MerchantLoading("正在连接店铺服务…")
            false -> MerchantPasswordSetup(
                serviceUrl = serviceUrl,
                onServiceUrlChanged = {
                    serviceUrl = it
                    session.apiBaseUrl = it
                    repository.api.baseUrl = ApiClient.normalizeBaseUrl(it)
                },
                repository = repository,
                snackbar = snackbar,
                onReady = { auth ->
                    session.save(auth)
                    token = auth.token
                    configured = true
                },
            )
            true -> MerchantLoginScreen(
                serviceUrl = serviceUrl,
                onServiceUrlChanged = {
                    serviceUrl = it
                    session.apiBaseUrl = it
                    repository.api.baseUrl = ApiClient.normalizeBaseUrl(it)
                },
                repository = repository,
                snackbar = snackbar,
                onLoggedIn = { auth ->
                    session.save(auth)
                    token = auth.token
                },
            )
        }
        return
    }

    MerchantShell(
        repository = repository,
        session = session,
        snackbar = snackbar,
        onLoggedOut = {
            session.clear()
            token = null
        },
    )
}

@Composable
private fun MerchantPrivacyScreen(onAccept: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice)
                .padding(24.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(170.dp)) {
                RiceFieldArtwork(Modifier.fillMaxSize(), dark = true)
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Text("京禾米业", color = Color.White, style = MaterialTheme.typography.displaySmall)
                    Text("商户工作台", color = Color.White.copy(alpha = 0.78f))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("首次使用说明", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            PolicyLine("固定老板账号", "第一版仅一个老板账号，首次部署设置密码，密码由加密哈希保存。")
            PolicyLine("经营数据", "商品、库存、订单、统计和备份操作均以服务端记录为准。")
            PolicyLine("最少权限", "仅联网和振动；商品图与收款码只在你主动选择文件后读取。")
            PolicyLine("前台提醒", "新订单提醒仅在 App 前台工作；22:00 至次日 06:00 关闭声音和振动。")
            Spacer(Modifier.weight(1f))
            JingheButton("同意并进入", onAccept)
        }
    }
}

@Composable
private fun PolicyLine(title: String, body: String) {
    Row(Modifier.padding(vertical = 9.dp)) {
        Box(Modifier.padding(top = 6.dp).size(7.dp).background(JingheColors.Harvest, CircleShape))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, color = JingheColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun MerchantPasswordSetup(
    serviceUrl: String,
    onServiceUrlChanged: (String) -> Unit,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
    onReady: (com.jinghe.rice.shared.model.AuthResponse) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by rememberMutableStateOf("")
    var repeatPassword by rememberMutableStateOf("")
    var busy by rememberMutableStateOf(false)
    var error by rememberMutableStateOf<String?>(null)
    var serviceOpen by rememberMutableStateOf(false)
    var serviceDraft by rememberMutableStateOf(serviceUrl)

    MerchantAuthLayout(
        eyebrow = "首次部署",
        title = "设置老板密码",
        subtitle = "账号固定为 boss。密码至少 8 位且不能全部为数字。",
        serviceUrl = serviceUrl,
        onServiceClick = { serviceOpen = true },
    ) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("设置密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = repeatPassword,
            onValueChange = { repeatPassword = it },
            label = { Text("再次输入密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = JingheColors.Alert, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        JingheButton(
            "完成设置并登录",
            busy = busy,
            onClick = {
                val validation = Validation.password(password)
                if (!validation.valid) {
                    error = validation.message
                } else if (password != repeatPassword) {
                    error = "两次输入的密码不一致"
                } else {
                    scope.launch {
                        busy = true
                        error = null
                        runCatching { repository.setup(password) }
                            .onSuccess(onReady)
                            .onFailure {
                                error = it.userMessage()
                                snackbar.showSnackbar(error ?: "设置失败")
                            }
                        busy = false
                    }
                }
            },
        )
    }
    if (serviceOpen) {
        MerchantServiceDialog(
            draft = serviceDraft,
            onDraft = { serviceDraft = it },
            onDismiss = { serviceOpen = false },
            onSave = {
                onServiceUrlChanged(ApiClient.normalizeBaseUrl(serviceDraft))
                serviceOpen = false
            },
        )
    }
}

@Composable
private fun MerchantLoginScreen(
    serviceUrl: String,
    onServiceUrlChanged: (String) -> Unit,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
    onLoggedIn: (com.jinghe.rice.shared.model.AuthResponse) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by rememberMutableStateOf("")
    var busy by rememberMutableStateOf(false)
    var error by rememberMutableStateOf<String?>(null)
    var serviceOpen by rememberMutableStateOf(false)
    var serviceDraft by rememberMutableStateOf(serviceUrl)
    MerchantAuthLayout(
        eyebrow = "商户端",
        title = "回到工作台",
        subtitle = "固定账号：boss",
        serviceUrl = serviceUrl,
        onServiceClick = { serviceOpen = true },
    ) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = JingheColors.Alert)
        }
        Spacer(Modifier.height(18.dp))
        JingheButton(
            "登录",
            busy = busy,
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    runCatching { repository.login(password) }
                        .onSuccess(onLoggedIn)
                        .onFailure {
                            error = it.userMessage()
                            snackbar.showSnackbar(error ?: "登录失败")
                        }
                    busy = false
                }
            },
        )
    }
    if (serviceOpen) {
        MerchantServiceDialog(
            draft = serviceDraft,
            onDraft = { serviceDraft = it },
            onDismiss = { serviceOpen = false },
            onSave = {
                onServiceUrlChanged(ApiClient.normalizeBaseUrl(serviceDraft))
                serviceOpen = false
            },
        )
    }
}

@Composable
private fun MerchantAuthLayout(
    eyebrow: String,
    title: String,
    subtitle: String,
    serviceUrl: String,
    onServiceClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice),
        ) {
            RiceFieldArtwork(
                Modifier.fillMaxWidth().height(260.dp).align(Alignment.TopCenter),
                dark = true,
            )
            IconButton(
                onClick = onServiceClick,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            ) {
                Icon(Icons.Default.Settings, "服务设置", tint = Color.White)
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
            ) {
                Surface(
                    color = JingheColors.RicePaper,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 5.dp,
                ) {
                    Column(Modifier.padding(22.dp)) {
                        Text(eyebrow, color = JingheColors.Harvest, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(title, style = MaterialTheme.typography.headlineMedium)
                        Text(subtitle, color = JingheColors.Muted, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(20.dp))
                        content()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "服务：$serviceUrl",
                            color = JingheColors.Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MerchantServiceDialog(
    draft: String,
    onDraft: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("服务地址") },
        text = {
            Column {
                Text(
                    "模拟器用 10.0.2.2；真机用电脑或服务器的局域网地址。",
                    color = JingheColors.Muted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(draft, onDraft, label = { Text("http://10.0.2.2:8080") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } },
    )
}

@Composable
private fun MerchantShell(
    repository: MerchantRepository,
    session: SessionStore,
    snackbar: SnackbarHostState,
    onLoggedOut: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var tab by rememberMutableStateOf(MerchantTab.DASHBOARD)
    var categories by rememberMutableStateOf<List<CategoryDto>>(emptyList())
    var products by rememberMutableStateOf<List<ProductDto>>(emptyList())
    var orders by rememberMutableStateOf<List<OrderDto>>(emptyList())
    var stats by rememberMutableStateOf<StatisticsDto?>(null)
    var storeConfig by rememberMutableStateOf<StoreConfigDto?>(null)
    var range by rememberMutableStateOf("TODAY")
    var loading by rememberMutableStateOf(true)
    var error by rememberMutableStateOf<String?>(null)
    var selectedOrder by rememberMutableStateOf<OrderDto?>(null)
    var editingProduct by rememberMutableStateOf<ProductDto?>(null)
    var newProductOpen by rememberMutableStateOf(false)
    val knownPendingIds = remember { mutableStateListOf<String>() }

    suspend fun loadAll(showLoading: Boolean = true) {
        if (showLoading) loading = true
        error = null
        runCatching {
            categories = repository.categories()
            products = repository.products()
            orders = repository.orders()
            stats = repository.statistics(range)
            storeConfig = repository.storeConfig()
        }.onFailure {
            error = it.userMessage()
            if ((it as? ApiException)?.statusCode == 401) {
                onLoggedOut()
            }
        }
        loading = false
    }

    suspend fun refreshOrders(alert: Boolean = true) {
        val fresh = repository.orders()
        val freshPending = fresh.filter { it.status == OrderStatus.PENDING_ACCEPT }.map { it.id }
        val newlyArrived = if (knownPendingIds.isEmpty()) emptyList()
        else freshPending.filterNot { it in knownPendingIds }
        orders = fresh
        knownPendingIds.clear()
        knownPendingIds.addAll(freshPending)
        if (alert && newlyArrived.isNotEmpty()) {
            snackbar.showSnackbar("收到 ${newlyArrived.size} 个新订单")
            playForegroundAlert(context)
        }
    }

    LaunchedEffect(Unit) { loadAll() }
    OnResumeEffect {
        scope.launch { runCatching { loadAll(showLoading = false) } }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            runCatching {
                refreshOrders()
                products = repository.products()
                selectedOrder?.let { current ->
                    orders.firstOrNull { it.id == current.id }?.let { selectedOrder = it }
                }
            }
                .onFailure {
                    snackbar.showSnackbar(it.userMessage())
                    if ((it as? ApiException)?.statusCode == 401) {
                        onLoggedOut()
                    }
                }
        }
    }
    LaunchedEffect(range) {
        stats = runCatching { repository.statistics(range) }.getOrNull()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = JingheColors.RicePaper) {
                MerchantTab.entries.forEach { item ->
                    val pendingCount = orders.count { it.status == OrderStatus.PENDING_ACCEPT }
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = {
                            when (item) {
                                MerchantTab.DASHBOARD -> Icon(Icons.Default.Home, null)
                                MerchantTab.PRODUCTS -> Icon(Icons.Default.Menu, null)
                                MerchantTab.ORDERS -> Icon(Icons.Default.ShoppingCart, null)
                                MerchantTab.SETTINGS -> Icon(Icons.Default.Person, null)
                            }
                        },
                        label = {
                            Text(
                                if (item == MerchantTab.ORDERS && pendingCount > 0) "订单 $pendingCount"
                                else item.label,
                            )
                        },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice),
        ) {
            when {
                loading -> MerchantLoading("正在整理今日经营数据…")
                error != null && products.isEmpty() -> MerchantConnectionError(
                    error ?: "网络错误",
                    session.apiBaseUrl,
                    onRetry = { scope.launch { loadAll() } },
                    onLogout = onLoggedOut,
                )
                tab == MerchantTab.DASHBOARD -> DashboardScreen(
                    orders = orders,
                    products = products,
                    stats = stats,
                    range = range,
                    onRange = { range = it },
                    onOrder = { selectedOrder = it },
                    onGoOrders = { tab = MerchantTab.ORDERS },
                    onGoProducts = { tab = MerchantTab.PRODUCTS },
                )
                tab == MerchantTab.PRODUCTS -> ProductManagementScreen(
                    categories = categories,
                    products = products,
                    onAdd = { newProductOpen = true },
                    onEdit = { editingProduct = it },
                    onRefresh = { scope.launch { loadAll(false) } },
                    repository = repository,
                    snackbar = snackbar,
                )
                tab == MerchantTab.ORDERS -> MerchantOrdersScreen(
                    orders = orders,
                    onOrder = { selectedOrder = it },
                    onRefresh = { scope.launch { refreshOrders(false) } },
                )
                else -> MerchantSettingsScreen(
                    storeConfig = storeConfig,
                    serviceUrl = session.apiBaseUrl,
                    repository = repository,
                    onConfigUpdated = { storeConfig = it },
                    onServiceChanged = {
                        session.apiBaseUrl = it
                        repository.api.baseUrl = ApiClient.normalizeBaseUrl(it)
                        scope.launch { loadAll() }
                    },
                    onLogout = {
                        scope.launch {
                            runCatching { repository.logout() }
                            onLoggedOut()
                        }
                    },
                )
            }
        }
    }

    selectedOrder?.let { order ->
        MerchantOrderDetail(
            order = order,
            repository = repository,
            snackbar = snackbar,
            onDismiss = { selectedOrder = null },
            onUpdated = { updated ->
                selectedOrder = updated
                orders = orders.map { if (it.id == updated.id) updated else it }
                scope.launch {
                    stats = runCatching { repository.statistics(range) }.getOrNull()
                    products = runCatching { repository.products() }.getOrElse { products }
                }
            },
        )
    }
    if (newProductOpen || editingProduct != null) {
        ProductEditor(
            product = editingProduct,
            categories = categories,
            repository = repository,
            snackbar = snackbar,
            onDismiss = {
                newProductOpen = false
                editingProduct = null
            },
            onSaved = {
                newProductOpen = false
                editingProduct = null
                scope.launch { loadAll(false) }
            },
        )
    }
}

@Composable
private fun DashboardScreen(
    orders: List<OrderDto>,
    products: List<ProductDto>,
    stats: StatisticsDto?,
    range: String,
    onRange: (String) -> Unit,
    onOrder: (OrderDto) -> Unit,
    onGoOrders: () -> Unit,
    onGoProducts: () -> Unit,
) {
    val pendingAccept = orders.filter { it.status == OrderStatus.PENDING_ACCEPT }
    val paymentReminders = orders.filter { it.status == OrderStatus.PENDING_CONFIRM && it.paymentReminderDue }
    val soldOut = products.filter { product ->
        !product.archived && product.skus.any { it.stock == 0 }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(190.dp)) {
                RiceFieldArtwork(Modifier.fillMaxSize(), dark = true)
                Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                    Text("经营工作台", color = Color.White, style = MaterialTheme.typography.displaySmall)
                    Text(
                        DateTimeFormatter.ofPattern("M 月 d 日 · EEEE")
                            .withZone(ZoneId.of("Asia/Shanghai"))
                            .format(Instant.now()) + " / 京禾米业",
                        color = Color.White.copy(alpha = 0.76f),
                    )
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("TODAY" to "今日", "DAYS_7" to "近 7 天", "DAYS_30" to "近 30 天").forEach {
                    FilterChip(
                        selected = range == it.first,
                        onClick = { onRange(it.first) },
                        label = { Text(it.second) },
                    )
                }
            }
        }
        item {
            Row(
                Modifier.padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                MetricCard("完成订单", "${stats?.completedOrderCount ?: 0}", Modifier.weight(1f))
                MetricCard("商品销售额", Validation.formatMoney(stats?.productSalesCents ?: 0), Modifier.weight(1f))
                MetricCard("退款", Validation.formatMoney(stats?.refundCents ?: 0), Modifier.weight(1f))
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AlertMetric(
                    title = "待接单",
                    value = pendingAccept.size.toString(),
                    color = JingheColors.Harvest,
                    modifier = Modifier.weight(1f),
                    onClick = onGoOrders,
                )
                AlertMetric(
                    title = "付款核实",
                    value = paymentReminders.size.toString(),
                    color = JingheColors.Alert,
                    modifier = Modifier.weight(1f),
                    onClick = onGoOrders,
                )
                AlertMetric(
                    title = "售罄规格",
                    value = soldOut.sumOf { p -> p.skus.count { it.stock == 0 } }.toString(),
                    color = Color(0xFF8C6634),
                    modifier = Modifier.weight(1f),
                    onClick = onGoProducts,
                )
            }
        }
        if (paymentReminders.isNotEmpty()) {
            item {
                ReminderCard(
                    title = "有付款需要核实",
                    body = paymentReminders.first().let { "订单 ${it.orderNo} 已等待超过 24 小时" },
                    alert = paymentReminders.any { it.abnormal },
                    onClick = { onOrder(paymentReminders.first()) },
                )
            }
        }
        if (soldOut.isNotEmpty()) {
            item {
                ReminderCard(
                    title = "有商品售罄",
                    body = soldOut.take(3).joinToString("、") { it.name },
                    alert = false,
                    onClick = onGoProducts,
                )
            }
        }
        item {
            SectionTitle(
                title = "等待处理",
                eyebrow = "订单",
                action = "全部订单",
                onAction = onGoOrders,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
        if (pendingAccept.isEmpty()) {
            item { EmptyState("暂时没有新订单", "页面保持前台时会每 60 秒刷新。") }
        } else {
            items(pendingAccept.take(5), key = { it.id }) { order ->
                MerchantOrderCard(order, onClick = { onOrder(order) })
            }
        }
    }
}

@Composable
internal fun MerchantDashboardScreenshot() {
    val order = OrderDto(
        id = "order-preview",
        orderNo = "JH202611131530A001",
        customerName = "陈女士",
        status = OrderStatus.PENDING_ACCEPT,
        itemsSubtotalCents = 14180,
        deliveryFeeCents = 500,
        totalCents = 14680,
        recipient = "陈女士",
        phone = "138****8000",
        address = "杭州市西湖区",
        expectedDeliveryTime = "明天下午前",
        items = listOf(
            com.jinghe.rice.shared.model.OrderItemDto("东北珍珠香米", "珍珠香米", 5.0, 4990, 1, 4990),
            com.jinghe.rice.shared.model.OrderItemDto("东北珍珠香米", "珍珠香米", 10.0, 9490, 1, 9490),
        ),
        createdAt = Instant.now().toString(),
    )
    DashboardScreen(
        orders = listOf(order),
        products = emptyList(),
        stats = com.jinghe.rice.shared.model.StatisticsDto(
            from = Instant.now().toString(),
            to = Instant.now().toString(),
            completedOrderCount = 8,
            productSalesCents = 69800,
            refundCents = 1000,
        ),
        range = "TODAY",
        onRange = {},
        onOrder = {},
        onGoOrders = {},
        onGoProducts = {},
    )
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.height(96.dp),
        color = JingheColors.RicePaper,
        shape = RoundedCornerShape(17.dp),
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = JingheColors.Muted, fontSize = 11.sp, maxLines = 1)
            Text(
                value,
                color = JingheColors.DeepGreen,
                fontSize = if (value.length > 8) 15.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AlertMetric(
    title: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(13.dp)) {
            Text(value, color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(title, color = JingheColors.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ReminderCard(title: String, body: String, alert: Boolean, onClick: (() -> Unit)? = null) {
    val color = if (alert) JingheColors.Alert else JingheColors.Harvest
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp),
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.1f),
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).background(color, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = color, fontWeight = FontWeight.SemiBold)
                Text(body, color = JingheColors.Muted, fontSize = 12.sp)
            }
            if (onClick != null) Text("›", color = color, fontSize = 22.sp)
        }
    }
}

@Composable
fun MerchantOrderCard(order: OrderDto, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = JingheColors.RicePaper),
    ) {
        Column(Modifier.padding(15.dp)) {
            Row {
                Text(
                    order.orderNo,
                    modifier = Modifier.weight(1f),
                    color = JingheColors.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                StatusPill(order.status, order.abnormal)
            }
            Spacer(Modifier.height(7.dp))
            Text(
                order.items.joinToString("、") { "${it.spuName} ${Validation.formatWeight(it.weightKg)} ×${it.quantity}" },
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row {
                Text("${order.customerName} · ${order.expectedDeliveryTime}", color = JingheColors.Muted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                PriceText(order.totalCents)
            }
        }
    }
}

@Composable
private fun MerchantLoading(text: String) {
    Box(Modifier.fillMaxSize().background(JingheColors.WarmRice), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = JingheColors.RiceGreen)
            Spacer(Modifier.height(12.dp))
            Text(text, color = JingheColors.Muted)
        }
    }
}

@Composable
private fun MerchantConnectionError(
    message: String,
    serviceUrl: String,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("工作台暂时离线", style = MaterialTheme.typography.headlineMedium)
            Text(message, color = JingheColors.Muted, textAlign = TextAlign.Center)
            Text(serviceUrl, color = JingheColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRetry) { Text("重新连接") }
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedButton(onClick = onLogout) {
                Text("返回登录并修改服务地址")
            }
        }
    }
}

private fun Throwable.userMessage(): String =
    if (this is ApiException) message else "网络连接失败，请检查服务地址"

private fun playForegroundAlert(context: Context) {
    val hour = LocalTime.now(ZoneId.of("Asia/Shanghai")).hour
    if (hour >= 22 || hour < 6) return
    runCatching {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        RingtoneManager.getRingtone(context, uri)?.play()
    }
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(Vibrator::class.java)
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(220)
        }
    }
}

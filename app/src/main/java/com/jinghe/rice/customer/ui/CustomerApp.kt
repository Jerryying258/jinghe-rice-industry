@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.jinghe.rice.customer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.network.ApiClient
import com.jinghe.rice.common.network.ApiException
import com.jinghe.rice.common.ui.EmptyState
import com.jinghe.rice.common.ui.InfoRow
import com.jinghe.rice.common.ui.JingheButton
import com.jinghe.rice.common.ui.JingheColors
import com.jinghe.rice.common.ui.OnResumeEffect
import com.jinghe.rice.common.ui.PriceText
import com.jinghe.rice.common.ui.RiceFieldArtwork
import com.jinghe.rice.common.ui.rememberMutableStateOf
import com.jinghe.rice.common.ui.SectionTitle
import com.jinghe.rice.common.ui.StatusPill
import com.jinghe.rice.customer.data.CartEntry
import com.jinghe.rice.customer.data.CartStore
import com.jinghe.rice.customer.data.CustomerRepository
import com.jinghe.rice.shared.model.AddressDto
import com.jinghe.rice.shared.model.AddressUpsertRequest
import com.jinghe.rice.shared.model.CartLineRequest
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.CreateOrderRequest
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.OrderDto
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.SkuDto
import com.jinghe.rice.shared.model.StoreConfigDto
import com.jinghe.rice.shared.model.UpdateDeliveryRequest
import com.jinghe.rice.shared.model.Validation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private enum class CustomerTab(val label: String) {
    HOME("选米"),
    CART("购物车"),
    ORDERS("订单"),
    PROFILE("我的"),
}

@Composable
fun CustomerApp() {
    val context = LocalContext.current.applicationContext
    val session = remember { SessionStore(context, "jinghe_customer_session") }
    val repository = remember { CustomerRepository(session) }
    val cartStore = remember { CartStore(session) }
    val snackbar = remember { SnackbarHostState() }

    var privacyAccepted by rememberMutableStateOf(session.privacyAccepted)
    var token by rememberMutableStateOf(session.token)
    var apiBaseUrl by rememberMutableStateOf(session.apiBaseUrl)

    if (!privacyAccepted) {
        PrivacyScreen(
            onAccept = {
                session.privacyAccepted = true
                privacyAccepted = true
            },
        )
        return
    }
    if (token == null) {
        CustomerLoginScreen(
            repository = repository,
            serviceUrl = apiBaseUrl,
            onServiceUrlChanged = {
                apiBaseUrl = it
                session.apiBaseUrl = it
                repository.api.baseUrl = ApiClient.normalizeBaseUrl(it)
            },
            snackbar = snackbar,
            onLoggedIn = { auth ->
                session.save(auth)
                session.privacyAccepted = true
                token = auth.token
            },
        )
        return
    }

    ShopperShell(
        repository = repository,
        session = session,
        cartStore = cartStore,
        snackbar = snackbar,
        onLoggedOut = {
            session.clear()
            token = null
        },
    )
}

@Composable
private fun PrivacyScreen(onAccept: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice)
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(24.dp)),
            ) {
                RiceFieldArtwork(Modifier.fillMaxSize(), dark = true)
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Text(
                        "京禾米业",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text("一碗好米，连接田间与餐桌", color = Color.White.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("隐私与使用说明", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Text(
                "开始使用前，请了解我们如何收集和使用必要信息。",
                color = JingheColors.Muted,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(18.dp))
            PrivacyItem("账号与订单", "姓名、手机号、配送地址和订单记录用于完成注册、联系与线下配送。")
            PrivacyItem("最小权限", "不会申请定位、通讯录或相机权限；仅在你主动选择时读取图片。")
            PrivacyItem("保存期限", "账号保持登录，直至主动退出或注销。注销前如有未完成订单，将暂不允许删除。")
            PrivacyItem("匿名化", "注销后订单号、商品快照、金额和状态保留，姓名、电话和地址会被匿名化。")
            Spacer(Modifier.weight(1f))
            Text(
                "点击同意即表示你已阅读并接受以上说明。",
                color = JingheColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            JingheButton("同意并继续", onAccept)
        }
    }
}

@Composable
private fun PrivacyItem(title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Box(
            Modifier
                .size(7.dp)
                .background(JingheColors.Harvest, CircleShape)
                .padding(top = 8.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, color = JingheColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CustomerLoginScreen(
    repository: CustomerRepository,
    serviceUrl: String,
    onServiceUrlChanged: (String) -> Unit,
    snackbar: SnackbarHostState,
    onLoggedIn: (com.jinghe.rice.shared.model.AuthResponse) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberMutableStateOf("")
    var phone by rememberMutableStateOf("")
    var busy by rememberMutableStateOf(false)
    var message by rememberMutableStateOf<String?>(null)
    var settingsOpen by rememberMutableStateOf(false)
    var urlDraft by rememberMutableStateOf(serviceUrl)
    val snackbarHost = remember { snackbar }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    RiceFieldArtwork(Modifier.fillMaxSize(), dark = true)
                    IconButton(
                        onClick = { settingsOpen = true },
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "服务设置", tint = Color.White)
                    }
                    Column(
                        modifier = Modifier.align(Alignment.BottomStart).padding(24.dp),
                    ) {
                        Text(
                            "京禾米业",
                            color = Color.White,
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Text(
                            "新米到家，记得好好吃饭",
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 26.dp)) {
                    Text("欢迎回来", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "填写姓名和手机号即可登录，无需密码。",
                        color = JingheColors.Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(22.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            message = null
                        },
                        label = { Text("姓名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = {
                            phone = it.filter(Char::isDigit).take(11)
                            message = null
                        },
                        label = { Text("手机号") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    message?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = JingheColors.Alert, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(20.dp))
                    JingheButton(
                        text = "登录 / 注册",
                        busy = busy,
                        onClick = {
                            val nameCheck = Validation.name(name)
                            val phoneCheck = Validation.phone(phone)
                            if (!nameCheck.valid) {
                                message = nameCheck.message
                                return@JingheButton
                            }
                            if (!phoneCheck.valid) {
                                message = phoneCheck.message
                                return@JingheButton
                            }
                            scope.launch {
                                busy = true
                                runCatching { repository.login(name.trim(), phone.trim()) }
                                    .onSuccess(onLoggedIn)
                                    .onFailure {
                                        message = it.userMessage()
                                        snackbar.showSnackbar(message ?: "登录失败")
                                    }
                                busy = false
                            }
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "当前采用姓名 + 手机号登录。请勿使用他人信息。",
                        modifier = Modifier.fillMaxWidth(),
                        color = JingheColors.Muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (settingsOpen) {
        ServiceUrlDialog(
            value = urlDraft,
            onValueChange = { urlDraft = it },
            onDismiss = { settingsOpen = false },
            onSave = {
                onServiceUrlChanged(ApiClient.normalizeBaseUrl(urlDraft))
                settingsOpen = false
            },
        )
    }
}

@Composable
private fun ShopperShell(
    repository: CustomerRepository,
    session: SessionStore,
    cartStore: CartStore,
    snackbar: SnackbarHostState,
    onLoggedOut: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var selectedTab by rememberMutableStateOf(CustomerTab.HOME)
    var categories by rememberMutableStateOf<List<CategoryDto>>(emptyList())
    var products by rememberMutableStateOf<List<ProductDto>>(emptyList())
    var orders by rememberMutableStateOf<List<OrderDto>>(emptyList())
    var addresses by rememberMutableStateOf<List<AddressDto>>(emptyList())
    var storeConfig by rememberMutableStateOf<StoreConfigDto?>(null)
    var cart = remember { mutableStateListOf<CartEntry>().apply { addAll(cartStore.load()) } }
    var loading by rememberMutableStateOf(true)
    var loadError by rememberMutableStateOf<String?>(null)
    var selectedProduct by rememberMutableStateOf<ProductDto?>(null)
    var selectedOrder by rememberMutableStateOf<OrderDto?>(null)

    suspend fun refreshCatalog() {
        categories = repository.categories()
        products = repository.products()
        storeConfig = repository.storeConfig()
    }

    suspend fun refreshOrders() {
        orders = repository.orders()
    }

    suspend fun refreshAddresses() {
        addresses = repository.addresses()
    }

    suspend fun refreshAll(showLoading: Boolean = true) {
        if (showLoading) loading = true
        loadError = null
        runCatching {
            refreshCatalog()
            refreshOrders()
            refreshAddresses()
        }.onFailure {
            loadError = it.userMessage()
            if ((it as? ApiException)?.statusCode == 401) {
                onLoggedOut()
            }
        }
        loading = false
    }

    LaunchedEffect(Unit) { refreshAll() }
    OnResumeEffect {
        scope.launch { refreshAll(showLoading = false) }
    }
    LaunchedEffect(selectedTab) {
        while (true) {
            delay(60_000)
            runCatching {
                refreshOrders()
                if (selectedTab == CustomerTab.HOME) refreshCatalog()
                if (selectedTab == CustomerTab.ORDERS) {
                    storeConfig = repository.storeConfig()
                    selectedOrder?.let { current ->
                        orders.firstOrNull { it.id == current.id }?.let { selectedOrder = it }
                    }
                }
            }.onFailure {
                if ((it as? ApiException)?.statusCode == 401) {
                    onLoggedOut()
                }
            }
        }
    }

    fun updateCart(entries: List<CartEntry>) {
        cart.clear()
        cart.addAll(entries)
        cartStore.save(entries)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = JingheColors.RicePaper) {
                CustomerTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = {
                            when (tab) {
                                CustomerTab.HOME -> Icon(Icons.Default.Home, null)
                                CustomerTab.CART -> Icon(Icons.Default.ShoppingCart, null)
                                CustomerTab.ORDERS -> Icon(Icons.Default.Menu, null)
                                CustomerTab.PROFILE -> Icon(Icons.Default.Person, null)
                            }
                        },
                        label = {
                            Text(
                                if (tab == CustomerTab.CART && cart.isNotEmpty()) {
                                    "${tab.label} ${cart.sumOf { it.quantity }}"
                                } else tab.label,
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
                loading -> LoadingScreen()
                loadError != null && products.isEmpty() -> ConnectionErrorScreen(
                    message = loadError ?: "无法连接服务",
                    serviceUrl = session.apiBaseUrl,
                    onRetry = { scope.launch { refreshAll() } },
                    onLogout = onLoggedOut,
                )
                selectedTab == CustomerTab.HOME -> HomeScreen(
                    categories = categories,
                    products = products,
                    storeConfig = storeConfig,
                    onProductClick = { selectedProduct = it },
                    onRetry = { scope.launch { refreshAll() } },
                )
                selectedTab == CustomerTab.CART -> CartScreen(
                    entries = cart,
                    storeConfig = storeConfig,
                    addresses = addresses,
                    onQuantityChanged = { entry, quantity ->
                        val safeQuantity = quantity.coerceIn(0, 999)
                        updateCart(
                            cart.map {
                                if (it.skuId == entry.skuId) it.copy(quantity = safeQuantity) else it
                            }.filter { it.quantity > 0 },
                        )
                    },
                    onBrowse = { selectedTab = CustomerTab.HOME },
                    onOrderCreated = { order ->
                        updateCart(emptyList())
                        orders = listOf(order) + orders
                        selectedTab = CustomerTab.ORDERS
                        selectedOrder = order
                        scope.launch { runCatching { refreshAddresses() } }
                    },
                    createOrder = repository::createOrder,
                    clientOrderId = { session.newClientOrderId() },
                    snackbar = snackbar,
                )
                selectedTab == CustomerTab.ORDERS -> OrdersScreen(
                    orders = orders,
                    onOrderClick = { order ->
                        selectedOrder = order
                        scope.launch {
                            runCatching { repository.order(order.id) }
                                .onSuccess { refreshed ->
                                    selectedOrder = refreshed
                                    orders = orders.map { if (it.id == refreshed.id) refreshed else it }
                                }
                            runCatching { repository.storeConfig() }
                                .onSuccess { storeConfig = it }
                        }
                    },
                )
                else -> ProfileScreen(
                    displayName = session.displayName,
                    addresses = addresses,
                    serviceUrl = session.apiBaseUrl,
                    onServiceUrlChanged = {
                        session.apiBaseUrl = it
                        repository.api.baseUrl = ApiClient.normalizeBaseUrl(it)
                        scope.launch { refreshAll() }
                    },
                    onAddAddress = { request ->
                        scope.launch {
                            runCatching { repository.createAddress(request) }
                                .onSuccess {
                                    refreshAddresses()
                                    snackbar.showSnackbar("地址已保存")
                                }
                                .onFailure { snackbar.showSnackbar(it.userMessage()) }
                        }
                    },
                    onUpdateAddress = { address, request ->
                        scope.launch {
                            runCatching { repository.updateAddress(address.id, request) }
                                .onSuccess {
                                    refreshAddresses()
                                    snackbar.showSnackbar("地址已更新")
                                }
                                .onFailure { snackbar.showSnackbar(it.userMessage()) }
                        }
                    },
                    onDeleteAddress = { address ->
                        scope.launch {
                            runCatching { repository.deleteAddress(address.id) }
                                .onSuccess {
                                    refreshAddresses()
                                    snackbar.showSnackbar("地址已删除")
                                }
                                .onFailure { snackbar.showSnackbar(it.userMessage()) }
                        }
                    },
                    onLogout = {
                        scope.launch {
                            runCatching { repository.logout() }
                            onLoggedOut()
                        }
                    },
                    onDeleteAccount = {
                        scope.launch {
                            runCatching { repository.deleteAccount() }
                                .onSuccess { onLoggedOut() }
                                .onFailure { snackbar.showSnackbar(it.userMessage()) }
                        }
                    },
                )
            }
        }
    }

    selectedProduct?.let { product ->
        ProductDetailDialog(
            product = product,
            onDismiss = { selectedProduct = null },
            onAdd = { sku ->
                val existing = cart.firstOrNull { it.skuId == sku.id }
                val updated = if (existing == null) {
                    cart + CartEntry(
                        skuId = sku.id,
                        productId = product.id,
                        productName = product.name,
                        variety = sku.variety,
                        weightKg = sku.weightKg,
                        priceCents = sku.priceCents,
                        imageUrl = product.images.firstOrNull()?.url,
                        quantity = 1,
                    )
                } else {
                    cart.map { if (it.skuId == sku.id) it.copy(quantity = it.quantity + 1) else it }
                }
                updateCart(updated)
                selectedProduct = null
                scope.launch { snackbar.showSnackbar("已加入购物车") }
            },
        )
    }

    selectedOrder?.let { order ->
        OrderDetailDialog(
            order = order,
            storeConfig = storeConfig,
            onDismiss = { selectedOrder = null },
            onUpdated = { updated ->
                selectedOrder = updated
                orders = orders.map { if (it.id == updated.id) updated else it }
            },
            repository = repository,
            snackbar = snackbar,
        )
    }
}

@Composable
private fun HomeScreen(
    categories: List<CategoryDto>,
    products: List<ProductDto>,
    storeConfig: StoreConfigDto?,
    onProductClick: (ProductDto) -> Unit,
    onRetry: () -> Unit,
) {
    var categoryId by rememberMutableStateOf<String?>(null)
    val visible = products.filter { categoryId == null || it.categoryId == categoryId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Box(Modifier.fillMaxWidth().height(176.dp)) {
                RiceFieldArtwork(Modifier.fillMaxSize(), dark = true)
                Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                    Text(
                        "今日新米",
                        color = Color.White,
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text(
                        storeConfig?.let {
                            "起送 ${Validation.formatMoney(it.minimumOrderCents)} · 配送 ${Validation.formatMoney(it.deliveryFeeCents)}"
                        } ?: "每一袋，都来自认真挑选",
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = categoryId == null,
                    onClick = { categoryId = null },
                    label = { Text("全部") },
                )
                categories.forEach { category ->
                    FilterChip(
                        selected = categoryId == category.id,
                        onClick = { categoryId = category.id },
                        label = { Text(category.name) },
                    )
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                EmptyState(
                    title = "这一栏还没有商品",
                    message = "可以看看其他分类，或稍后刷新。",
                    action = "刷新",
                    onAction = onRetry,
                )
            }
        } else {
            items(visible, key = { it.id }) { product ->
                ProductCard(product = product, onClick = { onProductClick(product) })
            }
        }
    }
}

@Composable
internal fun CustomerHomeScreenshot() {
    val first = ProductDto(
        id = "spu-rice",
        name = "东北珍珠香米",
        description = "新米清香，米粒圆润，适合日常焖饭。",
        origin = "黑龙江五常",
        shelfLife = "12 个月",
        storage = "阴凉干燥处密封保存",
        categoryId = "cat-rice",
        categoryName = "稻米",
        archived = false,
        skus = listOf(
            SkuDto("sku-5", "珍珠香米", 5.0, 4990, 36, ListingState.ON_SALE),
            SkuDto("sku-10", "珍珠香米", 10.0, 9490, 22, ListingState.ON_SALE),
        ),
        lowestPriceCents = 4990,
        availableStock = 58,
    )
    val second = first.copy(
        id = "spu-grain",
        name = "五色杂粮组合",
        description = "一袋多样，煮粥焖饭都合适。",
        categoryId = "cat-grain",
        categoryName = "杂粮",
        skus = listOf(SkuDto("sku-grain", "五色杂粮", 2.5, 3590, 0, ListingState.SOLD_OUT)),
        lowestPriceCents = 3590,
        availableStock = 0,
    )
    HomeScreen(
        categories = listOf(CategoryDto("cat-rice", "稻米"), CategoryDto("cat-grain", "杂粮")),
        products = listOf(first, second),
        storeConfig = StoreConfigDto(5000, 500),
        onProductClick = {},
        onRetry = {},
    )
}

@Composable
private fun ProductCard(product: ProductDto, onClick: () -> Unit) {
    val canBuy = product.skus.any { it.listingState == ListingState.ON_SALE && it.stock > 0 }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 7.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = JingheColors.RicePaper),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProductThumbnail(product, Modifier.size(width = 112.dp, height = 126.dp))
            Spacer(Modifier.width(15.dp))
            Column(Modifier.weight(1f).height(126.dp)) {
                Row {
                    Text(
                        product.categoryName,
                        color = JingheColors.Harvest,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (!canBuy) {
                        Text("售罄", color = JingheColors.Alert, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    product.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    product.description,
                    color = JingheColors.Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom) {
                    PriceText(product.lowestPriceCents)
                    Text(" 起", color = JingheColors.Muted, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${product.skus.size} 种规格 · 库存 ${product.availableStock}",
                        color = JingheColors.Muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductThumbnail(product: ProductDto, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(JingheColors.PaleGreen),
        contentAlignment = Alignment.Center,
    ) {
        val url = product.images.firstOrNull()?.url
        if (url != null) {
            AsyncImage(
                model = absoluteMediaUrl(url),
                contentDescription = product.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("禾", fontSize = 34.sp, color = JingheColors.RiceGreen, fontWeight = FontWeight.Bold)
                Text("新米", color = JingheColors.Sprout, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ProductDetailDialog(
    product: ProductDto,
    onDismiss: () -> Unit,
    onAdd: (SkuDto) -> Unit,
) {
    val firstSku = product.skus.firstOrNull {
        it.listingState == ListingState.ON_SALE && it.stock > 0
    } ?: product.skus.firstOrNull()
    var selectedSku by rememberMutableStateOf(firstSku)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.9f),
            shape = RoundedCornerShape(26.dp),
            color = JingheColors.RicePaper,
        ) {
            LazyColumn(contentPadding = PaddingValues(bottom = 22.dp)) {
                item {
                    if (product.images.isEmpty()) {
                        Box {
                            ProductThumbnail(
                                product,
                                Modifier.fillMaxWidth().height(220.dp).clip(
                                    RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                                ),
                            )
                            CloseProductDetailButton(onDismiss)
                        }
                    } else {
                        val pagerState = rememberPagerState(pageCount = { product.images.size })
                        Box {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxWidth().height(220.dp),
                            ) { page ->
                                val image = product.images[page]
                                AsyncImage(
                                    model = absoluteMediaUrl(image.url),
                                    contentDescription = "${product.name} 图片 ${page + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Surface(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                                color = Color.Black.copy(alpha = 0.48f),
                                shape = RoundedCornerShape(100.dp),
                            ) {
                                Text(
                                    "${pagerState.currentPage + 1} / ${product.images.size}",
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    fontSize = 12.sp,
                                )
                            }
                            CloseProductDetailButton(onDismiss)
                        }
                    }
                }
                item {
                    Column(Modifier.padding(20.dp)) {
                        Text(product.categoryName, color = JingheColors.Harvest, fontSize = 12.sp)
                        Text(product.name, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(product.description, color = JingheColors.Muted)
                        Spacer(Modifier.height(16.dp))
                        InfoRow("产地", product.origin)
                        InfoRow("保质期", product.shelfLife)
                        InfoRow("储存方式", product.storage)
                        Divider(Modifier.padding(vertical = 14.dp))
                        Text("选择规格", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        product.skus.forEach { sku ->
                            val selected = selectedSku?.id == sku.id
                            val available = sku.listingState == ListingState.ON_SALE &&
                                sku.stock > 0
                            Surface(
                                onClick = { if (available) selectedSku = sku },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                shape = RoundedCornerShape(13.dp),
                                color = if (selected) JingheColors.PaleGreen else Color.Transparent,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (selected) JingheColors.Sprout else JingheColors.Line,
                                ),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(sku.variety, Modifier.weight(1f))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(Validation.formatWeight(sku.weightKg), color = JingheColors.Muted)
                                        Text(
                                            if (available) "库存 ${sku.stock}" else "售罄",
                                            color = if (available) JingheColors.RiceGreen else JingheColors.Alert,
                                            fontSize = 10.sp,
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        Validation.formatMoney(sku.priceCents),
                                        color = if (available) JingheColors.DeepGreen else JingheColors.Muted,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        JingheButton(
                            text = if (selectedSku?.let {
                                    it.listingState == ListingState.ON_SALE &&
                                        it.stock > 0
                                } == true
                            ) "加入购物车" else "暂时售罄",
                            enabled = selectedSku?.let {
                                it.listingState == ListingState.ON_SALE &&
                                    it.stock > 0
                            } == true,
                            onClick = { selectedSku?.let(onAdd) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseProductDetailButton(onDismiss: () -> Unit) {
    Surface(
        onClick = onDismiss,
        modifier = Modifier.padding(12.dp),
        color = Color.Black.copy(alpha = 0.42f),
        shape = CircleShape,
    ) {
        Icon(
            Icons.Default.ArrowBack,
            contentDescription = "关闭",
            tint = Color.White,
            modifier = Modifier.padding(8.dp),
        )
    }
}

@Composable
private fun CartScreen(
    entries: List<CartEntry>,
    storeConfig: StoreConfigDto?,
    addresses: List<AddressDto>,
    onQuantityChanged: (CartEntry, Int) -> Unit,
    onBrowse: () -> Unit,
    onOrderCreated: (OrderDto) -> Unit,
    createOrder: suspend (CreateOrderRequest) -> OrderDto,
    clientOrderId: () -> String,
    snackbar: SnackbarHostState,
) {
    var checkoutOpen by rememberMutableStateOf(false)
    val subtotal = entries.sumOf { it.priceCents * it.quantity }
    Column(Modifier.fillMaxSize()) {
        SectionTitle(
            title = "购物车",
            eyebrow = "购物袋",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        )
        if (entries.isEmpty()) {
            EmptyState(
                title = "购物车还是空的",
                message = "挑几袋合心意的新米吧。",
                action = "去选米",
                onAction = onBrowse,
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(entries, key = { it.skuId }) { entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(JingheColors.PaleGreen),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("禾", color = JingheColors.RiceGreen, fontSize = 22.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.productName, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${entry.variety} · ${Validation.formatWeight(entry.weightKg)}",
                                color = JingheColors.Muted,
                                fontSize = 12.sp,
                            )
                            PriceText(entry.priceCents)
                        }
                        QuantityControl(
                            quantity = entry.quantity,
                            onChange = { onQuantityChanged(entry, it) },
                        )
                    }
                }
            }
            Surface(
                color = JingheColors.RicePaper,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    InfoRow("商品小计", Validation.formatMoney(subtotal))
                    InfoRow("配送费", storeConfig?.let { Validation.formatMoney(it.deliveryFeeCents) } ?: "—")
                    Divider(Modifier.padding(vertical = 10.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("合计", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        PriceText(subtotal + (storeConfig?.deliveryFeeCents ?: 0), large = true)
                    }
                    Spacer(Modifier.height(12.dp))
                    JingheButton("去结算", onClick = { checkoutOpen = true })
                }
            }
        }
    }

    if (checkoutOpen) {
        CheckoutDialog(
            entries = entries,
            storeConfig = storeConfig,
            addresses = addresses,
            onDismiss = { checkoutOpen = false },
            createOrder = createOrder,
            clientOrderId = clientOrderId,
            snackbar = snackbar,
            onCreated = {
                checkoutOpen = false
                onOrderCreated(it)
            },
        )
    }
}

@Composable
private fun QuantityControl(quantity: Int, onChange: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = JingheColors.PaleGreen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(quantity - 1) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Remove, "减少", modifier = Modifier.size(16.dp))
            }
            Text(quantity.toString(), fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { onChange(quantity + 1) }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Add, "增加", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CheckoutDialog(
    entries: List<CartEntry>,
    storeConfig: StoreConfigDto?,
    addresses: List<AddressDto>,
    onDismiss: () -> Unit,
    createOrder: suspend (CreateOrderRequest) -> OrderDto,
    clientOrderId: () -> String,
    snackbar: SnackbarHostState,
    onCreated: (OrderDto) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val defaultAddress = addresses.firstOrNull { it.isDefault } ?: addresses.firstOrNull()
    var recipient by rememberMutableStateOf(defaultAddress?.recipient.orEmpty())
    var phone by rememberMutableStateOf(defaultAddress?.phone.orEmpty())
    var address by rememberMutableStateOf(defaultAddress?.detail.orEmpty())
    var expected by rememberMutableStateOf("")
    var saveAddress by rememberMutableStateOf(addresses.isEmpty())
    var busy by rememberMutableStateOf(false)
    var error by rememberMutableStateOf<String?>(null)
    val checkoutId by rememberMutableStateOf(clientOrderId())
    val subtotal = entries.sumOf { it.priceCents * it.quantity }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            Modifier.fillMaxSize(),
            color = JingheColors.WarmRice,
        ) {
            LazyColumn(contentPadding = PaddingValues(bottom = 26.dp)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.ArrowBack, "返回")
                        }
                        Text("确认配送信息", style = MaterialTheme.typography.titleLarge)
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        if (addresses.isNotEmpty()) {
                            Text("常用地址", fontWeight = FontWeight.SemiBold)
                            addresses.forEach { saved ->
                                Surface(
                                    onClick = {
                                        recipient = saved.recipient
                                        phone = saved.phone
                                        address = saved.detail
                                    },
                                    color = JingheColors.RicePaper,
                                    shape = RoundedCornerShape(13.dp),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("${saved.recipient}  ${saved.phone}", fontWeight = FontWeight.Medium)
                                        Text(saved.detail, color = JingheColors.Muted, fontSize = 12.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        OutlinedTextField(
                            value = recipient,
                            onValueChange = { recipient = it },
                            label = { Text("收货人") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.filter(Char::isDigit).take(11) },
                            label = { Text("联系电话") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("详细配送地址") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = expected,
                            onValueChange = { expected = it },
                            label = { Text("期望送达时间") },
                            placeholder = { Text("例如：明天下午 4 点前") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { saveAddress = !saveAddress },
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = saveAddress,
                                onCheckedChange = { saveAddress = it },
                            )
                            Text("保存为常用地址", color = JingheColors.Muted)
                        }
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = JingheColors.RicePaper,
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                InfoRow("商品小计", Validation.formatMoney(subtotal))
                                InfoRow(
                                    "配送费",
                                    storeConfig?.let { Validation.formatMoney(it.deliveryFeeCents) } ?: "—",
                                )
                                val minimum = storeConfig?.minimumOrderCents ?: 0
                                if (subtotal < minimum) {
                                    Text(
                                        "还差 ${Validation.formatMoney(minimum - subtotal)} 达到起送金额",
                                        color = JingheColors.Alert,
                                        fontSize = 12.sp,
                                    )
                                }
                                Divider(Modifier.padding(vertical = 8.dp))
                                Row {
                                    Text("订单总额", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    PriceText(subtotal + (storeConfig?.deliveryFeeCents ?: 0))
                                }
                            }
                        }
                        error?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = JingheColors.Alert, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(16.dp))
                        JingheButton(
                            text = "提交订单",
                            busy = busy,
                            enabled = subtotal >= (storeConfig?.minimumOrderCents ?: 0),
                            onClick = {
                                if (recipient.isBlank() || phone.isBlank() || address.isBlank() || expected.isBlank()) {
                                    error = "请完整填写收货人、电话、地址和期望送达时间"
                                    return@JingheButton
                                }
                                scope.launch {
                                    busy = true
                                    error = null
                                    runCatching {
                                        createOrder(
                                            CreateOrderRequest(
                                                clientOrderId = checkoutId,
                                                items = entries.map {
                                                    CartLineRequest(it.skuId, it.quantity)
                                                },
                                                recipient = recipient.trim(),
                                                phone = phone.trim(),
                                                address = address.trim(),
                                                expectedDeliveryTime = expected.trim(),
                                                saveAddress = saveAddress,
                                            ),
                                        )
                                    }.onSuccess(onCreated)
                                        .onFailure {
                                            error = it.userMessage()
                                            snackbar.showSnackbar(error ?: "下单失败")
                                        }
                                    busy = false
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersScreen(
    orders: List<OrderDto>,
    onOrderClick: (OrderDto) -> Unit,
) {
    var filter by rememberMutableStateOf("全部")
    val visible = when (filter) {
        "进行中" -> orders.filter { it.status != OrderStatus.COMPLETED && it.status != OrderStatus.CANCELLED }
        "已结束" -> orders.filter { it.status == OrderStatus.COMPLETED || it.status == OrderStatus.CANCELLED }
        else -> orders
    }
    Column(Modifier.fillMaxSize()) {
        SectionTitle(
            title = "我的订单",
            eyebrow = "订单记录",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
        )
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("全部", "进行中", "已结束").forEach {
                AssistChip(
                    onClick = { filter = it },
                    label = { Text(it) },
                )
            }
        }
        if (visible.isEmpty()) {
            EmptyState("没有相关订单", "新下单后可以在这里查看接单、付款和完成进度。")
        } else {
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp)) {
                items(visible, key = { it.id }) { order ->
                    OrderCard(order, onClick = { onOrderClick(order) })
                }
            }
        }
    }
}

@Composable
private fun OrderCard(order: OrderDto, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = JingheColors.RicePaper),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "订单 ${order.orderNo}",
                    modifier = Modifier.weight(1f),
                    color = JingheColors.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                StatusPill(order.status, order.abnormal)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                order.items.joinToString("、") { "${it.spuName} ${Validation.formatWeight(it.weightKg)} ×${it.quantity}" },
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatDate(order.createdAt), color = JingheColors.Muted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                PriceText(order.totalCents)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderDetailDialog(
    order: OrderDto,
    storeConfig: StoreConfigDto?,
    onDismiss: () -> Unit,
    onUpdated: (OrderDto) -> Unit,
    repository: CustomerRepository,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var cancelOpen by rememberMutableStateOf(false)
    var cancelReason by rememberMutableStateOf("")
    var busy by rememberMutableStateOf(false)
    var editDeliveryOpen by rememberMutableStateOf(false)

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
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = JingheColors.WarmRice,
                    ),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(JingheColors.WarmRice),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Row {
                                Column(Modifier.weight(1f)) {
                                    Text("当前状态", color = JingheColors.Muted, fontSize = 12.sp)
                                    Text(statusDescription(order), style = MaterialTheme.typography.titleLarge)
                                }
                                StatusPill(order.status, order.abnormal)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(order.orderNo, color = JingheColors.Muted, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("商品快照", fontWeight = FontWeight.SemiBold)
                            order.items.forEach { item ->
                                Row(Modifier.padding(vertical = 8.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.spuName, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${item.skuVariety} · ${Validation.formatWeight(item.weightKg)} ×${item.quantity}",
                                            color = JingheColors.Muted,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Text(Validation.formatMoney(item.subtotalCents))
                                }
                            }
                            Divider(Modifier.padding(vertical = 8.dp))
                            InfoRow("商品小计", Validation.formatMoney(order.itemsSubtotalCents))
                            InfoRow("配送费", Validation.formatMoney(order.deliveryFeeCents))
                            Row {
                                Text("订单总额", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                PriceText(order.totalCents)
                            }
                            order.refund?.let { refund ->
                                Spacer(Modifier.height(8.dp))
                                Surface(color = JingheColors.Alert.copy(alpha = 0.08f), shape = RoundedCornerShape(10.dp)) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text("已退款 ${Validation.formatMoney(refund.amountCents)}", color = JingheColors.Alert)
                                        Text("${refund.reason} · ${formatDate(refund.createdAt)}", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Row {
                                Text("配送信息", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (order.status == OrderStatus.PENDING_ACCEPT) {
                                    TextButton(onClick = { editDeliveryOpen = true }) { Text("修改") }
                                }
                            }
                            InfoRow("收货人", order.recipient)
                            InfoRow("电话", order.phone)
                            Text(order.address, color = JingheColors.Muted, modifier = Modifier.padding(vertical = 5.dp))
                            InfoRow("期望送达", order.expectedDeliveryTime)
                        }
                    }
                }
                if (order.status == OrderStatus.PENDING_PAYMENT) {
                    item {
                        Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("线下付款", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "请扫码付款，完成后在 App 中申报。商户核实到账后才算完成。",
                                    color = JingheColors.Muted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(12.dp))
                                val paymentQrUrl = storeConfig?.paymentQrUrl
                                if (paymentQrUrl != null) {
                                    AsyncImage(
                                        model = absoluteMediaUrl(paymentQrUrl),
                                        contentDescription = "商户收款二维码",
                                        modifier = Modifier.size(220.dp).clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Fit,
                                    )
                                } else {
                                    EmptyState("收款码待上传", "请联系商户获取付款方式。")
                                }
                                Spacer(Modifier.height(12.dp))
                                JingheButton(
                                    text = "我已完成付款",
                                    busy = busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            runCatching { repository.declarePayment(order.id) }
                                                .onSuccess {
                                                    onUpdated(it)
                                                    snackbar.showSnackbar("已申报付款，等待商户核实")
                                                }
                                                .onFailure { snackbar.showSnackbar(it.userMessage()) }
                                            busy = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (order.status == OrderStatus.PENDING_ACCEPT || order.status == OrderStatus.PENDING_PAYMENT) {
                    item {
                        OutlinedButton(
                            onClick = { cancelOpen = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            enabled = order.cancelRequest?.status?.name != "PENDING",
                        ) {
                            Text(
                                if (order.status == OrderStatus.PENDING_ACCEPT) "取消订单" else "申请取消",
                            )
                        }
                    }
                }
                item {
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("订单记录", fontWeight = FontWeight.SemiBold)
                            order.events.forEach { event ->
                                Row(Modifier.padding(top = 11.dp)) {
                                    Box(
                                        Modifier.padding(top = 5.dp).size(7.dp)
                                            .background(JingheColors.Sprout, CircleShape),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(event.description, style = MaterialTheme.typography.bodyMedium)
                                        Text(formatDate(event.createdAt), color = JingheColors.Muted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (cancelOpen) {
        AlertDialog(
            onDismissRequest = { cancelOpen = false },
            title = { Text(if (order.status == OrderStatus.PENDING_ACCEPT) "取消订单" else "申请取消") },
            text = {
                OutlinedTextField(
                    value = cancelReason,
                    onValueChange = { cancelReason = it },
                    label = {
                        Text(
                            if (order.status == OrderStatus.PENDING_ACCEPT) "取消原因（选填）"
                            else "取消原因（必填）",
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = order.status == OrderStatus.PENDING_ACCEPT || cancelReason.isNotBlank(),
                    onClick = {
                        scope.launch {
                            cancelOpen = false
                            runCatching {
                                if (order.status == OrderStatus.PENDING_ACCEPT) {
                                    repository.cancel(order.id, cancelReason.ifBlank { "客户主动取消" })
                                } else {
                                    repository.requestCancel(order.id, cancelReason)
                                }
                            }.onSuccess {
                                onUpdated(it)
                                snackbar.showSnackbar(
                                    if (order.status == OrderStatus.PENDING_ACCEPT) "订单已取消" else "取消申请已提交",
                                )
                            }.onFailure { snackbar.showSnackbar(it.userMessage()) }
                        }
                    },
                ) { Text("确认") }
            },
            dismissButton = {
                TextButton(onClick = { cancelOpen = false }) { Text("返回") }
            },
        )
    }

    if (editDeliveryOpen) {
        var recipient by rememberMutableStateOf(order.recipient)
        var phone by rememberMutableStateOf(order.phone)
        var address by rememberMutableStateOf(order.address)
        var expected by rememberMutableStateOf(order.expectedDeliveryTime)
        Dialog(onDismissRequest = { editDeliveryOpen = false }) {
            Surface(shape = RoundedCornerShape(22.dp), color = JingheColors.RicePaper) {
                Column(Modifier.padding(20.dp)) {
                    Text("修改配送信息", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(recipient, { recipient = it }, label = { Text("收货人") })
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(phone, { phone = it }, label = { Text("电话") })
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(address, { address = it }, label = { Text("地址") }, minLines = 2)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(expected, { expected = it }, label = { Text("期望送达时间") })
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editDeliveryOpen = false },
                            modifier = Modifier.weight(1f),
                        ) { Text("返回") }
                        Button(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        repository.updateDelivery(
                                            order.id,
                                            UpdateDeliveryRequest(recipient, phone, address, expected),
                                        )
                                    }.onSuccess {
                                        onUpdated(it)
                                        editDeliveryOpen = false
                                        snackbar.showSnackbar("配送信息已更新")
                                    }.onFailure { snackbar.showSnackbar(it.userMessage()) }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("保存") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    displayName: String,
    addresses: List<AddressDto>,
    serviceUrl: String,
    onServiceUrlChanged: (String) -> Unit,
    onAddAddress: (AddressUpsertRequest) -> Unit,
    onUpdateAddress: (AddressDto, AddressUpsertRequest) -> Unit,
    onDeleteAddress: (AddressDto) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    var addAddressOpen by rememberMutableStateOf(false)
    var editingAddress by rememberMutableStateOf<AddressDto?>(null)
    var urlOpen by rememberMutableStateOf(false)
    var privacyOpen by rememberMutableStateOf(false)
    var deleteOpen by rememberMutableStateOf(false)
    var urlDraft by rememberMutableStateOf(serviceUrl)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = JingheColors.DeepGreen, shape = CircleShape, modifier = Modifier.size(58.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(displayName.take(1).ifBlank { "禾" }, color = Color.White, fontSize = 24.sp)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(displayName.ifBlank { "客户" }, style = MaterialTheme.typography.titleLarge)
                    Text("京禾米业 · 客户账号", color = JingheColors.Muted, fontSize = 12.sp)
                }
            }
        }
        item {
            SectionTitle(
                title = "常用地址",
                action = "新增",
                onAction = { addAddressOpen = true },
            )
        }
        if (addresses.isEmpty()) {
            item {
                Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(16.dp)) {
                    Text(
                        "还没有常用地址，结算时可以手动填写。",
                        modifier = Modifier.padding(16.dp),
                        color = JingheColors.Muted,
                    )
                }
            }
        } else {
            items(addresses, key = { it.id }) { address ->
                Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${address.recipient}  ${address.phone}" + if (address.isDefault) "  · 默认" else "",
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(address.detail, color = JingheColors.Muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { editingAddress = address }) { Text("修改") }
                        IconButton(onClick = { onDeleteAddress(address) }) {
                            Icon(Icons.Default.DeleteOutline, "删除地址", tint = JingheColors.Muted)
                        }
                    }
                }
            }
        }
        item {
            SettingRow("服务地址", serviceUrl, onClick = { urlOpen = true })
            SettingRow("隐私与数据", "查看信息使用和匿名化规则", onClick = { privacyOpen = true })
            SettingRow("退出登录", "账号记录会保留在服务端", onLogout, Icons.Default.ExitToApp)
        }
        item {
            TextButton(
                onClick = { deleteOpen = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("注销账号并删除个人信息", color = JingheColors.Alert)
            }
            Text(
                "有未完成订单时不能注销；注销后历史交易记录会匿名保留。",
                color = JingheColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
    }
    if (addAddressOpen) {
        AddressEditorDialog(
            initial = null,
            onDismiss = { addAddressOpen = false },
            onSave = {
                onAddAddress(it)
                addAddressOpen = false
            },
        )
    }
    editingAddress?.let { address ->
        AddressEditorDialog(
            initial = address,
            onDismiss = { editingAddress = null },
            onSave = {
                onUpdateAddress(address, it)
                editingAddress = null
            },
        )
    }
    if (urlOpen) {
        ServiceUrlDialog(
            value = urlDraft,
            onValueChange = { urlDraft = it },
            onDismiss = { urlOpen = false },
            onSave = {
                onServiceUrlChanged(ApiClient.normalizeBaseUrl(urlDraft))
                urlOpen = false
            },
        )
    }
    if (privacyOpen) {
        AlertDialog(
            onDismissRequest = { privacyOpen = false },
            title = { Text("隐私与数据") },
            text = {
                Column {
                    Text("必要信息")
                    Text(
                        "姓名、手机号、配送地址与订单记录用于登录、联系、配送和交易查询。",
                        color = JingheColors.Muted,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("保存与注销")
                    Text(
                        "登录状态会保持到主动退出或注销。注销前必须没有未完成订单；注销后交易记录保留，个人信息匿名化。",
                        color = JingheColors.Muted,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { privacyOpen = false }) { Text("知道了") } },
        )
    }
    if (deleteOpen) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            title = { Text("确认注销账号？") },
            text = { Text("姓名、电话、地址会匿名化，订单号和交易金额将按法规要求保留。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteOpen = false
                        onDeleteAccount()
                    },
                ) { Text("确认注销", color = JingheColors.Alert) }
            },
            dismissButton = { TextButton(onClick = { deleteOpen = false }) { Text("返回") } },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        onClick = onClick,
        color = JingheColors.RicePaper,
        shape = RoundedCornerShape(15.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let {
                Icon(it, null, tint = JingheColors.RiceGreen)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(subtitle, color = JingheColors.Muted, fontSize = 12.sp)
            }
            Text("›", fontSize = 22.sp, color = JingheColors.Muted)
        }
    }
}

@Composable
private fun AddressEditorDialog(
    initial: AddressDto?,
    onDismiss: () -> Unit,
    onSave: (AddressUpsertRequest) -> Unit,
) {
    var recipient by rememberMutableStateOf(initial?.recipient.orEmpty())
    var phone by rememberMutableStateOf(initial?.phone.orEmpty())
    var detail by rememberMutableStateOf(initial?.detail.orEmpty())
    var isDefault by rememberMutableStateOf(initial?.isDefault ?: false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增常用地址" else "修改常用地址") },
        text = {
            Column {
                OutlinedTextField(recipient, { recipient = it }, label = { Text("收货人") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    phone,
                    { phone = it.filter(Char::isDigit).take(11) },
                    label = { Text("联系电话") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(detail, { detail = it }, label = { Text("详细地址") }, minLines = 2)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isDefault = !isDefault },
                ) {
                    androidx.compose.material3.Checkbox(isDefault, { isDefault = it })
                    Text("设为默认地址")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = recipient.isNotBlank() && phone.length == 11 && detail.isNotBlank(),
                onClick = { onSave(AddressUpsertRequest(recipient, phone, detail, isDefault)) },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } },
    )
}

@Composable
private fun ServiceUrlDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("服务地址") },
        text = {
            Column {
                Text(
                    "模拟器访问本机服务使用 10.0.2.2；真机填写电脑或服务器的局域网地址。",
                    color = JingheColors.Muted,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text("例如 http://10.0.2.2:8080") },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } },
    )
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.CircularProgressIndicator(color = JingheColors.RiceGreen)
            Spacer(Modifier.height(12.dp))
            Text("正在把新米摆上货架…", color = JingheColors.Muted)
        }
    }
}

@Composable
private fun ConnectionErrorScreen(
    message: String,
    serviceUrl: String,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("暂时连不上店铺", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(message, color = JingheColors.Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text("当前服务：$serviceUrl", color = JingheColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(18.dp))
            JingheButton("重新连接", onRetry, modifier = Modifier.fillMaxWidth(0.7f))
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onLogout) { Text("返回登录并修改服务地址") }
        }
    }
}

private fun Throwable.userMessage(): String = when (this) {
    is ApiException -> message
    else -> "网络连接失败，请检查服务地址"
}

private fun statusDescription(order: OrderDto): String = when (order.status) {
    OrderStatus.PENDING_ACCEPT -> "等待商户接单"
    OrderStatus.PENDING_PAYMENT -> "请线下付款并申报"
    OrderStatus.PENDING_CONFIRM -> if (order.abnormal) "付款核实已超 72 小时" else "等待商户核实到账"
    OrderStatus.COMPLETED -> if (order.refunded) "已完成 · 已退款" else "已完成"
    OrderStatus.CANCELLED -> order.cancelReason ?: "订单已取消"
}

private fun formatDate(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("MM-dd HH:mm")
        .withZone(ZoneId.of("Asia/Shanghai"))
        .format(Instant.parse(iso))
}.getOrDefault(iso)

@Composable
private fun absoluteMediaUrl(path: String): String {
    if (path.startsWith("http")) return path
    val context = LocalContext.current.applicationContext
    val session = remember { SessionStore(context, "jinghe_customer_session") }
    return "${session.apiBaseUrl.trimEnd('/')}/${path.trimStart('/')}"
}

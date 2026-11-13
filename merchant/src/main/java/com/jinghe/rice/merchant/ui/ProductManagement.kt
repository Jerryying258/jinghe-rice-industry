@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jinghe.rice.merchant.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.ui.EmptyState
import com.jinghe.rice.common.ui.InfoRow
import com.jinghe.rice.common.ui.JingheButton
import com.jinghe.rice.common.ui.JingheColors
import com.jinghe.rice.common.ui.PriceText
import com.jinghe.rice.common.ui.SectionTitle
import com.jinghe.rice.common.ui.rememberMutableStateOf
import com.jinghe.rice.merchant.data.MerchantRepository
import com.jinghe.rice.shared.model.CategoryDto
import com.jinghe.rice.shared.model.ListingState
import com.jinghe.rice.shared.model.ProductDto
import com.jinghe.rice.shared.model.ProductUpsertRequest
import com.jinghe.rice.shared.model.SkuUpsertRequest
import com.jinghe.rice.shared.model.Validation
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun ProductManagementScreen(
    categories: List<CategoryDto>,
    products: List<ProductDto>,
    onAdd: () -> Unit,
    onEdit: (ProductDto) -> Unit,
    onRefresh: () -> Unit,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var categoryId by rememberMutableStateOf<String?>(null)
    var selected by rememberMutableStateOf<Set<String>>(emptySet())
    var categoryDialog by rememberMutableStateOf(false)
    var offShelfProduct by rememberMutableStateOf<ProductDto?>(null)
    var offShelfReason by rememberMutableStateOf("")
    var archiveProduct by rememberMutableStateOf<ProductDto?>(null)
    val visible = products.filter { categoryId == null || it.categoryId == categoryId }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle("商品管理", "分类、库存与上下架", modifier = Modifier.weight(1f))
            IconButton(onClick = onAdd) {
                Icon(Icons.Default.Add, "新增商品", tint = JingheColors.RiceGreen)
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            FilterChip(categoryId == null, { categoryId = null }, label = { Text("全部") })
            categories.forEach {
                FilterChip(categoryId == it.id, { categoryId = it.id }, label = { Text(it.name) })
            }
            OutlinedButton(onClick = { categoryDialog = true }) {
                Text("管理分类")
            }
        }
        if (selected.isNotEmpty()) {
            Surface(
                color = JingheColors.PaleGreen,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("已选 ${selected.size} 项", Modifier.weight(1f), color = JingheColors.RiceGreen)
                    TextButton(
                        onClick = {
                            scope.launch {
                                runCatching { repository.bulkListing(selected.toList(), true, null) }
                                    .onSuccess {
                                        selected = emptySet()
                                        onRefresh()
                                        snackbar.showSnackbar("已批量上架")
                                    }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                            }
                        },
                    ) { Text("上架") }
                    TextButton(onClick = { offShelfReason = ""; offShelfProduct = visible.firstOrNull { it.id in selected } }) {
                        Text("下架")
                    }
                }
            }
        }
        if (visible.isEmpty()) {
            EmptyState(
                title = "还没有商品",
                message = "新增第一个 SPU，并为它配置至少一个 SKU。",
                action = "新增商品",
                onAction = onAdd,
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(visible, key = { it.id }) { product ->
                    ManagedProductCard(
                        product = product,
                        checked = product.id in selected,
                        onChecked = {
                            selected = if (product.id in selected) selected - product.id else selected + product.id
                        },
                        onEdit = { onEdit(product) },
                        onToggle = {
                            val hasAvailable = product.skus.any { it.listingState == ListingState.ON_SALE }
                            if (hasAvailable) {
                                offShelfReason = ""
                                offShelfProduct = product
                            } else {
                                scope.launch {
                                    runCatching { repository.setListing(product.id, true, null) }
                                        .onSuccess {
                                            onRefresh()
                                            snackbar.showSnackbar("商品已上架")
                                        }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                                }
                            }
                        },
                        onArchive = { archiveProduct = product },
                    )
                }
            }
        }
    }

    if (categoryDialog) {
        CategoryManagementDialog(
            categories = categories,
            repository = repository,
            snackbar = snackbar,
            onDismiss = { categoryDialog = false },
            onChanged = onRefresh,
        )
    }
    offShelfProduct?.let { product ->
        val bulk = selected.size > 1 && product.id in selected
        AlertDialog(
            onDismissRequest = { offShelfProduct = null },
            title = { Text(if (bulk) "批量手动下架" else "手动下架") },
            text = {
                OutlinedTextField(
                    value = offShelfReason,
                    onValueChange = { offShelfReason = it },
                    label = { Text("下架原因") },
                    placeholder = { Text("例如：缺货、主动隐藏") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = offShelfReason.isNotBlank(),
                    onClick = {
                        val ids = if (bulk) selected.toList() else listOf(product.id)
                        scope.launch {
                            runCatching { repository.bulkListing(ids, false, offShelfReason) }
                                .onSuccess {
                                    selected = emptySet()
                                    offShelfProduct = null
                                    onRefresh()
                                    snackbar.showSnackbar("商品已手动下架")
                                }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                        }
                    },
                ) { Text("确认下架") }
            },
            dismissButton = { TextButton(onClick = { offShelfProduct = null }) { Text("返回") } },
        )
    }
    archiveProduct?.let { product ->
        AlertDialog(
            onDismissRequest = { archiveProduct = null },
            title = { Text("归档商品？") },
            text = { Text("归档后客户端不再展示；历史订单中的商品快照仍会完整保留。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        archiveProduct = null
                        scope.launch {
                            runCatching { repository.archiveProduct(product.id) }
                                .onSuccess {
                                    onRefresh()
                                    snackbar.showSnackbar("商品已归档")
                                }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                        }
                    },
                ) { Text("确认归档", color = JingheColors.Alert) }
            },
            dismissButton = { TextButton(onClick = { archiveProduct = null }) { Text("返回") } },
        )
    }
}

@Composable
private fun ManagedProductCard(
    product: ProductDto,
    checked: Boolean,
    onChecked: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onArchive: () -> Unit,
) {
    val onSale = product.skus.any { it.listingState == ListingState.ON_SALE }
    val soldOut = product.skus.any { it.stock == 0 }
    Card(
        colors = CardDefaults.cardColors(containerColor = JingheColors.RicePaper),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { onChecked() })
                MerchantProductThumbnail(product, Modifier.size(58.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            product.name,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (product.archived) {
                            Text("已归档", color = JingheColors.Muted, fontSize = 11.sp)
                        } else {
                            Text(
                                if (onSale) "在售" else if (soldOut) "售罄" else "已下架",
                                color = if (onSale) JingheColors.RiceGreen else JingheColors.Alert,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    Text(
                        "${product.categoryName} · ${product.skus.size} 个规格 · 总库存 ${product.availableStock}",
                        color = JingheColors.Muted,
                        fontSize = 11.sp,
                    )
                    PriceText(product.lowestPriceCents)
                }
            }
            if (!product.archived) {
                Divider(color = JingheColors.Line.copy(alpha = 0.6f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onEdit) { Text("编辑 / 图片") }
                    TextButton(onClick = onToggle) { Text(if (onSale) "下架" else "上架") }
                    TextButton(onClick = onArchive) { Text("归档") }
                }
            }
        }
    }
}

@Composable
private fun MerchantProductThumbnail(product: ProductDto, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val session = remember { SessionStore(context, "jinghe_merchant_session") }
    Box(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(JingheColors.PaleGreen),
        contentAlignment = Alignment.Center,
    ) {
        val path = product.images.firstOrNull()?.url
        if (path == null) {
            Text("禾", color = JingheColors.RiceGreen, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        } else {
            AsyncImage(
                model = if (path.startsWith("http")) path else "${session.apiBaseUrl.trimEnd('/')}/${path.trimStart('/')}",
                contentDescription = product.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun CategoryManagementDialog(
    categories: List<CategoryDto>,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var newName by rememberMutableStateOf("")
    var editing by rememberMutableStateOf<CategoryDto?>(null)
    var editName by rememberMutableStateOf("")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("一级分类") },
        text = {
            Column {
                categories.forEach { category ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(category.name, Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                editing = category
                                editName = category.name
                            },
                        ) { Text("修改") }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    runCatching { repository.deleteCategory(category.id) }
                                        .onSuccess {
                                            onChanged()
                                            snackbar.showSnackbar("分类已删除，商品归入未分类")
                                        }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                                }
                            },
                        ) { Icon(Icons.Default.DeleteOutline, "删除", tint = JingheColors.Muted) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                editing?.let { category ->
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("修改 ${category.name}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("新分类名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = if (editing == null) newName.isNotBlank() else editName.isNotBlank(),
                onClick = {
                    scope.launch {
                        val current = editing
                        runCatching {
                            if (current == null) repository.createCategory(newName.trim())
                            else repository.updateCategory(current.id, editName.trim())
                        }
                            .onSuccess {
                                newName = ""
                                editing = null
                                onChanged()
                                snackbar.showSnackbar(if (current == null) "分类已新增" else "分类已修改")
                            }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                    }
                },
            ) { Text(if (editing == null) "新增" else "保存修改") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
fun ProductEditor(
    product: ProductDto?,
    categories: List<CategoryDto>,
    repository: MerchantRepository,
    snackbar: SnackbarHostState,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val session = remember { SessionStore(appContext, "jinghe_merchant_session") }
    var name by rememberMutableStateOf(product?.name.orEmpty())
    var description by rememberMutableStateOf(product?.description.orEmpty())
    var origin by rememberMutableStateOf(product?.origin.orEmpty())
    var shelfLife by rememberMutableStateOf(product?.shelfLife.orEmpty())
    var storage by rememberMutableStateOf(product?.storage.orEmpty())
    var categoryId by rememberMutableStateOf(product?.categoryId)
    var busy by rememberMutableStateOf(false)
    var error by rememberMutableStateOf<String?>(null)
    var images by rememberMutableStateOf(product?.images.orEmpty())
    val skuDrafts = remember {
        mutableStateListOf<SkuDraft>().apply {
            if (product == null) add(SkuDraft())
            else addAll(product.skus.map {
                SkuDraft(
                    id = it.id,
                    variety = it.variety,
                    weight = it.weightKg.toString(),
                    price = BigDecimal.valueOf(it.priceCents, 2).stripTrailingZeros().toPlainString(),
                    stock = it.stock.toString(),
                )
            })
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && product != null) {
            scope.launch {
                busy = true
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    val type = context.contentResolver.getType(uri) ?: "image/jpeg"
                    repository.uploadProductImage(product.id, "product.jpg", type, bytes)
                }.onSuccess {
                    images = images + it
                    snackbar.showSnackbar("图片已上传")
                }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                busy = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (product == null) "新增商品" else "编辑商品") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, "返回") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = JingheColors.WarmRice),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).background(JingheColors.WarmRice),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text("基本信息", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("商品名称") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(description, { description = it }, label = { Text("商品描述") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(origin, { origin = it }, label = { Text("产地") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(shelfLife, { shelfLife = it }, label = { Text("保质期说明") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(storage, { storage = it }, label = { Text("储存方式") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("一级分类", fontWeight = FontWeight.SemiBold)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        FilterChip(categoryId == null, { categoryId = null }, label = { Text("未分类") })
                        categories.forEach {
                            FilterChip(categoryId == it.id, { categoryId = it.id }, label = { Text(it.name) })
                        }
                    }
                }
                item {
                    Divider(Modifier.padding(vertical = 8.dp))
                    SectionTitle(
                        "规格与库存",
                        "每个 SKU 独立价格和库存",
                        action = "新增规格",
                        onAction = { skuDrafts.add(SkuDraft()) },
                    )
                }
                items(skuDrafts.size) { index ->
                    val draft = skuDrafts[index]
                    Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("规格 ${index + 1}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (skuDrafts.size > 1) {
                                    IconButton(onClick = { skuDrafts.removeAt(index) }) {
                                        Icon(Icons.Default.DeleteOutline, "删除规格", tint = JingheColors.Alert)
                                    }
                                }
                            }
                            OutlinedTextField(draft.variety, { skuDrafts[index] = draft.copy(variety = it) }, label = { Text("品种") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(7.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    draft.weight,
                                    { skuDrafts[index] = draft.copy(weight = it) },
                                    label = { Text("重量 kg") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    draft.stock,
                                    { skuDrafts[index] = draft.copy(stock = it.filter(Char::isDigit)) },
                                    label = { Text("库存") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            OutlinedTextField(
                                draft.price,
                                { skuDrafts[index] = draft.copy(price = it.filter { char -> char.isDigit() || char == '.' }) },
                                label = { Text("售价（元）") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                item {
                    Divider(Modifier.padding(vertical = 8.dp))
                    SectionTitle(
                        "商品图片",
                        "首图作为封面，最多 5 张",
                        action = if (product != null && images.size < 5) "上传" else null,
                        onAction = { imagePicker.launch("image/*") },
                    )
                    if (product == null) {
                        Text("首次保存后即可上传图片。", color = JingheColors.Muted, fontSize = 12.sp)
                    } else if (images.isEmpty()) {
                        Text("还没有图片。", color = JingheColors.Muted, fontSize = 12.sp)
                    } else {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            images.forEach { image ->
                                Box {
                                    AsyncImage(
                                        model = if (image.url.startsWith("http")) image.url
                                        else "${session.apiBaseUrl.trimEnd('/')}/${image.url.trimStart('/')}",
                                        contentDescription = "商品图片",
                                        modifier = Modifier.size(86.dp).clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { repository.deleteProductImage(product.id, image.id) }
                                                    .onSuccess {
                                                        images = images.filterNot { it.id == image.id }
                                                    }.onFailure { snackbar.showSnackbar(it.merchantMessage()) }
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd).size(30.dp),
                                    ) { Icon(Icons.Default.DeleteOutline, "删除图片", tint = Color.White) }
                                }
                            }
                        }
                    }
                }
                item {
                    error?.let { Text(it, color = JingheColors.Alert) }
                    Spacer(Modifier.height(8.dp))
                    JingheButton(
                        "保存商品",
                        busy = busy,
                        onClick = {
                            error = null
                            val specs = skuDrafts.map { it.toRequest() }
                            if (name.isBlank() || specs.isEmpty() || specs.any { it == null }) {
                                error = "请完整填写商品名称，以及每个规格的品种、重量、价格和库存"
                                return@JingheButton
                            }
                            scope.launch {
                                busy = true
                                val request = ProductUpsertRequest(
                                    name = name.trim(),
                                    description = description.trim(),
                                    origin = origin.trim(),
                                    shelfLife = shelfLife.trim(),
                                    storage = storage.trim(),
                                    categoryId = categoryId,
                                    skus = specs.filterNotNull(),
                                )
                                runCatching {
                                    if (product == null) repository.createProduct(request)
                                    else repository.updateProduct(product.id, request)
                                }.onSuccess { onSaved() }
                                    .onFailure { error = it.merchantMessage() }
                                busy = false
                            }
                        },
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

private data class SkuDraft(
    val id: String? = null,
    val variety: String = "",
    val weight: String = "",
    val price: String = "",
    val stock: String = "",
) {
    fun toRequest(): SkuUpsertRequest? {
        val weightValue = weight.toDoubleOrNull() ?: return null
        val priceValue = price.toBigDecimalOrNull() ?: return null
        val stockValue = stock.toIntOrNull() ?: return null
        if (variety.isBlank() || weightValue <= 0 || priceValue <= BigDecimal.ZERO || stockValue < 0) return null
        return SkuUpsertRequest(
            id = id,
            variety = variety.trim(),
            weightKg = weightValue,
            priceCents = priceValue.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong(),
            stock = stockValue,
        )
    }
}

internal fun Throwable.merchantMessage(): String = when (this) {
    is com.jinghe.rice.common.network.ApiException -> message
    else -> "网络请求失败，请稍后重试"
}

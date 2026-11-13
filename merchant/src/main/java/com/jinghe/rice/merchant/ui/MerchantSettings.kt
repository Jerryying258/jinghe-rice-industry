@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jinghe.rice.merchant.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jinghe.rice.common.data.SessionStore
import com.jinghe.rice.common.ui.EmptyState
import com.jinghe.rice.common.ui.InfoRow
import com.jinghe.rice.common.ui.JingheButton
import com.jinghe.rice.common.ui.JingheColors
import com.jinghe.rice.common.ui.SectionTitle
import com.jinghe.rice.common.ui.rememberMutableStateOf
import com.jinghe.rice.merchant.data.MerchantRepository
import com.jinghe.rice.shared.model.BackupStatusDto
import com.jinghe.rice.shared.model.StoreConfigDto
import com.jinghe.rice.shared.model.Validation
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MerchantSettingsScreen(
    storeConfig: StoreConfigDto?,
    serviceUrl: String,
    repository: MerchantRepository,
    onConfigUpdated: (StoreConfigDto) -> Unit,
    onServiceChanged: (String) -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val session = remember { SessionStore(appContext, "jinghe_merchant_session") }
    val scope = rememberCoroutineScope()
    val host = remember { androidx.compose.material3.SnackbarHostState() }
    var minimum by rememberMutableStateOf(
        BigDecimal.valueOf(storeConfig?.minimumOrderCents ?: 0, 2).stripTrailingZeros().toPlainString(),
    )
    var fee by rememberMutableStateOf(
        BigDecimal.valueOf(storeConfig?.deliveryFeeCents ?: 0, 2).stripTrailingZeros().toPlainString(),
    )
    var configBusy by rememberMutableStateOf(false)
    var serviceOpen by rememberMutableStateOf(false)
    var serviceDraft by rememberMutableStateOf(serviceUrl)
    var passwordOpen by rememberMutableStateOf(false)
    var backup by rememberMutableStateOf<BackupStatusDto?>(null)
    var backupBusy by rememberMutableStateOf(false)

    fun show(message: String) {
        scope.launch { host.showSnackbar(message) }
    }

    LaunchedEffect(Unit) {
        backup = runCatching { repository.latestBackup() }.getOrNull()
    }

    val qrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    val type = context.contentResolver.getType(uri) ?: "image/jpeg"
                    repository.uploadPaymentQr("payment-qr.jpg", type, bytes)
                }.onSuccess {
                    onConfigUpdated(it)
                    show("收款二维码已更新")
                }.onFailure { show(it.merchantMessage()) }
            }
        }
    }

    androidx.compose.material3.Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(host) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(JingheColors.WarmRice),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = JingheColors.DeepGreen, shape = RoundedCornerShape(18.dp), modifier = Modifier.size(58.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("禾", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(13.dp))
                    Column {
                        Text("京禾米业商户端", style = MaterialTheme.typography.titleLarge)
                        Text("老板账号 · boss", color = JingheColors.Muted, fontSize = 12.sp)
                    }
                }
            }
            item {
                SectionTitle("门店配置", "新配置只影响新订单")
                Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(17.dp)) {
                    Column(Modifier.padding(15.dp)) {
                        OutlinedTextField(
                            minimum,
                            { minimum = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("起送金额（元）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            fee,
                            { fee = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("每单配送费（元）") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        JingheButton(
                            "保存门店配置",
                            busy = configBusy,
                            onClick = {
                                val minCents = minimum.toYuanCents()
                                val feeCents = fee.toYuanCents()
                                if (minCents == null || feeCents == null) {
                                    show("请输入有效金额")
                                } else {
                                    scope.launch {
                                        configBusy = true
                                        runCatching { repository.updateStoreConfig(minCents, feeCents) }
                                            .onSuccess {
                                                onConfigUpdated(it)
                                                show("门店配置已保存")
                                            }.onFailure { show(it.merchantMessage()) }
                                        configBusy = false
                                    }
                                }
                            },
                        )
                    }
                }
            }
            item {
                SectionTitle(
                    "收款二维码",
                    "客户在待支付订单中查看",
                    action = "上传",
                    onAction = { qrPicker.launch("image/*") },
                )
                Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(17.dp)) {
                    Box(Modifier.fillMaxWidth().padding(15.dp), contentAlignment = Alignment.Center) {
                        val path = storeConfig?.paymentQrUrl
                        if (path == null) {
                            EmptyState("尚未上传收款码", "请上传清晰的个人收款二维码图片。")
                        } else {
                            AsyncImage(
                                model = if (path.startsWith("http")) path
                                else "${session.apiBaseUrl.trimEnd('/')}/${path.trimStart('/')}",
                                contentDescription = "当前收款二维码",
                                modifier = Modifier.size(210.dp).clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                }
            }
            item {
                SectionTitle("数据备份", "数据库、商品图片和收款码")
                Surface(color = JingheColors.RicePaper, shape = RoundedCornerShape(17.dp)) {
                    Column(Modifier.padding(15.dp)) {
                        if (backup == null) {
                            Text("尚未生成备份。服务每天 00:15 自动创建并保留 7 天。", color = JingheColors.Muted)
                        } else {
                            InfoRow("最近备份", backup?.fileName ?: "")
                            InfoRow("备份时间", formatBackupDate(backup?.createdAt.orEmpty()))
                            InfoRow("数据库", if (backup?.databaseIncluded == true) "已包含" else "未包含")
                            InfoRow("图片", if (backup?.imagesIncluded == true) "已包含" else "无")
                            InfoRow("收款码", if (backup?.paymentQrIncluded == true) "已包含" else "未上传")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    backupBusy = true
                                    runCatching { repository.createBackup() }
                                        .onSuccess {
                                            backup = it
                                            show("备份已生成：${it.fileName}")
                                        }.onFailure { show(it.merchantMessage()) }
                                    backupBusy = false
                                }
                            },
                            enabled = !backupBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (backupBusy) "正在备份…" else "立即生成备份")
                        }
                        Text(
                            "服务器外云存储需在正式部署时配置；本机备份不能替代异地副本。",
                            color = JingheColors.Muted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
            item {
                SettingCard(
                    title = "服务地址",
                    subtitle = serviceUrl,
                    onClick = { serviceOpen = true },
                ) { Icon(Icons.Default.Settings, null, tint = JingheColors.RiceGreen) }
                SettingCard(
                    title = "修改登录密码",
                    subtitle = "当前密码验证后设置新密码",
                    onClick = { passwordOpen = true },
                ) { Text("••", color = JingheColors.RiceGreen, fontWeight = FontWeight.Bold) }
                SettingCard(
                    title = "退出登录",
                    subtitle = "会话将在服务端吊销",
                    onClick = onLogout,
                ) { Icon(Icons.Default.ExitToApp, null, tint = JingheColors.Alert) }
            }
            item {
                Text(
                    "京禾米业商户端 v1.0.0\n所有金额以服务端整数分记录",
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    color = JingheColors.Muted,
                    fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }

    if (serviceOpen) {
        AlertDialog(
            onDismissRequest = { serviceOpen = false },
            title = { Text("服务地址") },
            text = {
                OutlinedTextField(
                    serviceDraft,
                    { serviceDraft = it },
                    label = { Text("http://10.0.2.2:8080") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onServiceChanged(com.jinghe.rice.common.network.ApiClient.normalizeBaseUrl(serviceDraft))
                        serviceOpen = false
                    },
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { serviceOpen = false }) { Text("返回") } },
        )
    }
    if (passwordOpen) {
        ChangePasswordDialog(
            repository = repository,
            onDismiss = { passwordOpen = false },
            onSaved = {
                passwordOpen = false
                show("密码已更新")
            },
            show = ::show,
        )
    }
}

@Composable
private fun SettingCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = JingheColors.RicePaper,
        shape = RoundedCornerShape(15.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(subtitle, color = JingheColors.Muted, fontSize = 11.sp)
            }
            Text("›", color = JingheColors.Muted, fontSize = 22.sp)
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    repository: MerchantRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    show: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by rememberMutableStateOf("")
    var new by rememberMutableStateOf("")
    var confirm by rememberMutableStateOf("")
    var busy by rememberMutableStateOf(false)
    var error by rememberMutableStateOf<String?>(null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改登录密码") },
        text = {
            Column {
                OutlinedTextField(
                    current,
                    { current = it },
                    label = { Text("当前密码") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    new,
                    { new = it },
                    label = { Text("新密码") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    confirm,
                    { confirm = it },
                    label = { Text("再次输入新密码") },
                    visualTransformation = PasswordVisualTransformation(),
                )
                error?.let {
                    Spacer(Modifier.height(7.dp))
                    Text(it, color = JingheColors.Alert, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val check = Validation.password(new)
                    if (!check.valid) error = check.message
                    else if (new != confirm) error = "两次输入的新密码不一致"
                    else {
                        scope.launch {
                            busy = true
                            runCatching { repository.changePassword(current, new) }
                                .onSuccess { onSaved() }
                                .onFailure {
                                    error = it.merchantMessage()
                                    show(error ?: "密码修改失败")
                                }
                            busy = false
                        }
                    }
                },
            ) { Text(if (busy) "保存中…" else "保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("返回") } },
    )
}

private fun String.toYuanCents(): Long? {
    val value = toBigDecimalOrNull() ?: return null
    if (value < BigDecimal.ZERO) return null
    return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
}

private fun formatBackupDate(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.of("Asia/Shanghai"))
        .format(Instant.parse(iso))
}.getOrDefault(iso)

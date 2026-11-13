package com.jinghe.rice.common.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.sp
import com.jinghe.rice.shared.model.OrderStatus
import com.jinghe.rice.shared.model.Validation

@Composable
fun <T> rememberMutableStateOf(initialValue: T): MutableState<T> =
    remember { mutableStateOf(initialValue) }

@Composable
fun OnResumeEffect(onResume: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentCallback by rememberUpdatedState(onResume)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) currentCallback()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun RiceFieldArtwork(modifier: Modifier = Modifier, dark: Boolean = false) {
    val base = if (dark) JingheColors.DeepGreen else JingheColors.PaleGreen
    val stalk = if (dark) Color(0xFF9DB989) else JingheColors.Sprout
    Canvas(modifier) {
        drawRect(base)
        val rows = 5
        repeat(rows) { row ->
            val y = size.height * (0.42f + row * 0.1f)
            repeat(11) { index ->
                val x = size.width * (index / 10f)
                val sway = if ((index + row) % 2 == 0) -10f else 10f
                drawLine(
                    color = stalk.copy(alpha = 0.35f + row * 0.06f),
                    start = Offset(x, y + 16f),
                    end = Offset(x + sway, y - size.height * 0.18f),
                    strokeWidth = 2.5f,
                )
                drawOval(
                    color = JingheColors.Harvest.copy(alpha = 0.5f),
                    topLeft = Offset(x + sway - 3f, y - size.height * 0.21f),
                    size = Size(7f, 17f),
                )
            }
        }
        val hill = Path().apply {
            moveTo(0f, size.height * 0.78f)
            quadraticBezierTo(size.width * 0.3f, size.height * 0.58f, size.width * 0.57f, size.height * 0.8f)
            quadraticBezierTo(size.width * 0.8f, size.height * 0.68f, size.width, size.height * 0.77f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(hill, JingheColors.RiceGreen.copy(alpha = if (dark) 0.55f else 0.2f))
    }
}

@Composable
fun JingheButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        enabled = enabled && !busy,
        colors = ButtonDefaults.buttonColors(
            containerColor = JingheColors.RiceGreen,
            disabledContainerColor = JingheColors.Line,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SectionTitle(
    title: String,
    eyebrow: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            eyebrow?.let {
                Text(
                    it.uppercase(),
                    color = JingheColors.Harvest,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                )
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        if (action != null && onAction != null) {
            Surface(
                onClick = onAction,
                color = Color.Transparent,
                shape = CircleShape,
            ) {
                Text(
                    action,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = JingheColors.RiceGreen,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    status: OrderStatus,
    abnormal: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val (text, color) = when {
        abnormal -> "异常" to JingheColors.Alert
        status == OrderStatus.PENDING_ACCEPT -> "待接单" to JingheColors.Harvest
        status == OrderStatus.PENDING_PAYMENT -> "待支付" to Color(0xFF8C6634)
        status == OrderStatus.PENDING_CONFIRM -> "待核款" to Color(0xFF3F6F7A)
        status == OrderStatus.COMPLETED -> "已完成" to JingheColors.RiceGreen
        else -> "已取消" to JingheColors.Muted
    }
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(100.dp),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun PriceText(cents: Long?, modifier: Modifier = Modifier, large: Boolean = false) {
    Text(
        cents?.let(Validation::formatMoney) ?: "—",
        modifier = modifier,
        color = JingheColors.DeepGreen,
        fontSize = if (large) 28.sp else 20.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
    )
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 42.dp, horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(JingheColors.PaleGreen, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(26.dp)) {
                drawCircle(JingheColors.RiceGreen, style = Stroke(width = 3f))
                drawLine(
                    JingheColors.RiceGreen,
                    Offset(size.width * 0.3f, size.height * 0.7f),
                    Offset(size.width * 0.7f, size.height * 0.3f),
                    strokeWidth = 3f,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            color = JingheColors.Muted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (action != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Surface(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                color = JingheColors.PaleGreen,
            ) {
                Text(
                    action,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    color = JingheColors.RiceGreen,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = JingheColors.Muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

package com.worknai.aibus.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import com.worknai.aibus.domain.*
import com.worknai.aibus.feature.*
import com.worknai.aibus.ui.*

val gap = 16.dp
val curves = RoundedCornerShape(18.dp)
val colors
    @Composable get() = MaterialTheme.colorScheme
val positive
    @Composable get() = if (colors.surface.red > .5f) Color(0xff126342) else Color(0xff83dfb1)

@Composable
fun AiTheme(mode: String, content: @Composable () -> Unit) {
    val dark = mode == "Dark" || mode == "System" && isSystemInDarkTheme()
    MaterialTheme(
        colorScheme =
            if (dark)
                darkColorScheme(
                    primary = Color(0xffffb3b8),
                    onPrimary = Color(0xff63001c),
                    primaryContainer = Color(0xff661933),
                    surface = Color(0xff201e23),
                    background = Color(0xff131217),
                )
            else
                lightColorScheme(
                    primary = Color(0xffb92540),
                    primaryContainer = Color(0xffffd9d6),
                    tertiaryContainer = Color(0xffd7ecff),
                    onTertiaryContainer = Color(0xff13365a),
                    onPrimaryContainer = Color(0xff701629),
                    surface = Color.White,
                    onSurface = Color(0xff172339),
                    background = Color(0xfff5f6fa),
                    outlineVariant = Color(0xffdfe3eb),
                ),
        content = content,
    )
}

@Composable
fun Title(text: String) =
    Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

@Composable
fun Note(text: String) =
    Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = curves, border = BorderStroke(1.dp, colors.outlineVariant), shadowElevation = 1.dp) {
        Column(
            Modifier.padding(if (compact) 12.dp else gap),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
            content = body,
        )
    }
}

@Composable
fun Action(text: String, enabled: Boolean = true, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp), enabled = enabled) {
        if (text == "Search buses") {
            Icon(androidx.compose.material.icons.Icons.Outlined.Search, null)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    type: KeyboardType = KeyboardType.Text,
    contentType: ContentType? = null,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().semantics {
            if (contentType != null) this.contentType = contentType
        },
        singleLine = true,
        isError = isError,
        label = { Text(label) },
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = imeAction),
        keyboardActions =
            if (onImeAction == null) KeyboardActions.Default else KeyboardActions(
                onDone = { onImeAction() },
                onNext = { onImeAction() },
                onSend = { onImeAction() },
                onSearch = { onImeAction() },
            ),
        visualTransformation =
            if (type == KeyboardType.Password || type == KeyboardType.NumberPassword) PasswordVisualTransformation()
            else VisualTransformation.None,
    )
}

@Composable
fun Loading(rows: Int = 3) {
    val transition = rememberInfiniteTransition(label = "Shimmer")
    val sweep = transition.animateFloat(
        initialValue = -.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(tween(1250, easing = LinearEasing)),
        label = "Loading sweep",
    )
    val base = colors.outlineVariant.copy(alpha = .35f)
    val highlight = colors.surfaceVariant.copy(alpha = .85f)
    Column(Modifier.semantics { contentDescription = "Loading" },
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(rows) {
            Panel {
                listOf(.82f, .52f, .68f).forEach { fraction ->
                    Box(Modifier.fillMaxWidth(fraction).height(16.dp).clip(CircleShape).drawBehind {
                        // Read animation state at draw time without recomposing the card.
                        val x = size.width * sweep.value
                        drawRect(Brush.linearGradient(
                            listOf(base, highlight, base),
                            Offset(x - size.width * .4f, 0f),
                            Offset(x + size.width * .4f, size.height),
                        ))
                    })
                }
            }
        }
    }
}

fun Double.rupees() = "₹" + toBigDecimal().stripTrailingZeros().toPlainString()

fun String.clockTime() = substringAfter('T').substringAfter(' ').take(5)

@Composable
fun Brand(size: Dp = 50.dp) {
    Image(
        androidx.compose.ui.res.painterResource(com.worknai.aibus.R.drawable.aibus),
        contentDescription = "AiBus",
        modifier = Modifier.size(size),
    )
}

@Composable
fun SheetHeading(text: String, close: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold)
        IconButton(close) {
            Icon(androidx.compose.material.icons.Icons.Outlined.Close, "Close $text")
        }
    }
}

fun String.tripTime(): String =
    runCatching {
            java.time.LocalDateTime.parse(take(16).replace(' ', 'T'))
                .format(
                    java.time.format.DateTimeFormatter.ofPattern(
                        "EEE, d MMM · HH:mm",
                        java.util.Locale.ENGLISH,
                    )
                )
        }
        .getOrDefault(this)

package com.worknai.aibus.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.worknai.aibus.R
import com.worknai.aibus.ui.theme.AiBusExtras
import com.worknai.aibus.ui.theme.AiBusTheme
import com.worknai.aibus.ui.theme.LocalAiBusExtras

val gap = 16.dp
val curves = RoundedCornerShape(16.dp)
val colors
    @Composable get() = MaterialTheme.colorScheme
val extras: AiBusExtras
    @Composable get() = LocalAiBusExtras.current
val positive
    @Composable get() = extras.success

@Composable
fun AiTheme(mode: String, content: @Composable () -> Unit) {
    val dark = mode == "Dark" || mode == "System" && androidx.compose.foundation.isSystemInDarkTheme()
    AiBusTheme(darkTheme = dark, content = content)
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
    Surface(
        modifier.fillMaxWidth(),
        shape = curves,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.8f)),
        shadowElevation = 1.dp,
    ) {
        Column(
            Modifier.padding(if (compact) 14.dp else gap),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            content = body,
        )
    }
}

@Composable
fun Action(text: String, enabled: Boolean = true, click: () -> Unit) {
    Button(
        onClick = click,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = CircleShape,
        enabled = enabled,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                disabledContainerColor = colors.outlineVariant,
                disabledContentColor = colors.onSurfaceVariant,
            ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        if (text == "Search buses") {
            Icon(Icons.Outlined.Search, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text,
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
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
    @Suppress("DEPRECATION")
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier =
            Modifier.fillMaxWidth().semantics {
                if (contentType != null) this.contentType = contentType
            },
        singleLine = true,
        isError = isError,
        label = { Text(label) },
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let { msg -> { Text(msg) } },
        shape = RoundedCornerShape(12.dp),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outlineVariant,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = imeAction),
        keyboardActions =
            if (onImeAction == null) KeyboardActions.Default
            else
                KeyboardActions(
                    onDone = { onImeAction() },
                    onNext = { onImeAction() },
                    onSend = { onImeAction() },
                    onSearch = { onImeAction() },
                ),
        visualTransformation =
            if (type == KeyboardType.Password || type == KeyboardType.NumberPassword)
                PasswordVisualTransformation()
            else VisualTransformation.None,
    )
}

@Composable
fun rememberShimmerSweep(): androidx.compose.runtime.State<Float> {
    val transition = rememberInfiniteTransition(label = "Shimmer")
    return transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "ShimmerSweep",
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    sweep: Float,
    tintBase: Color = extras.shimmerBase,
    tintHighlight: Color = extras.shimmerHighlight,
) {
    Box(
        modifier.clip(shape).drawBehind {
            val x = size.width * sweep
            drawRect(
                Brush.linearGradient(
                    colors = listOf(tintBase, tintHighlight, tintBase),
                    start = Offset(x - size.width * 0.45f, 0f),
                    end = Offset(x + size.width * 0.45f, size.height),
                )
            )
        }
    )
}

@Composable
fun Loading(rows: Int = 3) {
    val sweep = rememberShimmerSweep()
    Column(
        Modifier.semantics { contentDescription = "Loading" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(rows) {
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ShimmerBox(Modifier.fillMaxWidth(0.45f).height(18.dp), CircleShape, sweep.value)
                    ShimmerBox(Modifier.width(64.dp).height(18.dp), CircleShape, sweep.value)
                }
                ShimmerBox(Modifier.fillMaxWidth(0.7f).height(14.dp), CircleShape, sweep.value)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBox(Modifier.width(64.dp).height(24.dp), RoundedCornerShape(6.dp), sweep.value)
                    ShimmerBox(Modifier.width(72.dp).height(24.dp), RoundedCornerShape(6.dp), sweep.value)
                }
            }
        }
    }
}

@Composable
fun SearchResultsSkeleton() {
    val sweep = rememberShimmerSweep()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).semantics {
            contentDescription = "Loading"
        },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Highlight banners skeleton matching RedBus 13_results_skeleton.png
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShimmerBox(
                Modifier.weight(1f).height(88.dp),
                RoundedCornerShape(14.dp),
                sweep.value,
                tintBase = colors.primaryContainer.copy(alpha = 0.55f),
            )
            ShimmerBox(
                Modifier.weight(1f).height(88.dp),
                RoundedCornerShape(14.dp),
                sweep.value,
                tintBase = colors.secondaryContainer.copy(alpha = 0.55f),
            )
        }
        // Filter chips skeleton
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                ShimmerBox(Modifier.weight(1f).height(34.dp), RoundedCornerShape(10.dp), sweep.value)
            }
        }
        // Bus card skeletons
        repeat(4) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = curves,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ShimmerBox(Modifier.width(140.dp).height(20.dp), CircleShape, sweep.value)
                        ShimmerBox(Modifier.width(72.dp).height(20.dp), CircleShape, sweep.value)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ShimmerBox(Modifier.fillMaxWidth(0.56f).height(15.dp), CircleShape, sweep.value)
                        ShimmerBox(Modifier.size(44.dp, 36.dp), RoundedCornerShape(8.dp), sweep.value, tintBase = extras.successSoft)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) {
                            ShimmerBox(Modifier.width(72.dp).height(22.dp), RoundedCornerShape(8.dp), sweep.value)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeatMapSkeleton() {
    val sweep = rememberShimmerSweep()
    Column(
        Modifier.fillMaxWidth().padding(gap).semantics { contentDescription = "Loading" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) {
                ShimmerBox(Modifier.weight(1f).height(32.dp), RoundedCornerShape(10.dp), sweep.value)
            }
        }
        Surface(
            Modifier.fillMaxWidth(0.74f).height(360.dp),
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f)),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ShimmerBox(Modifier.width(88.dp).height(16.dp), CircleShape, sweep.value)
                    ShimmerBox(Modifier.size(30.dp), CircleShape, sweep.value)
                }
                repeat(5) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ShimmerBox(Modifier.size(44.dp, 46.dp), RoundedCornerShape(8.dp), sweep.value)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ShimmerBox(Modifier.size(44.dp, 46.dp), RoundedCornerShape(8.dp), sweep.value)
                            ShimmerBox(Modifier.size(44.dp, 46.dp), RoundedCornerShape(8.dp), sweep.value)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RatingBadge(rating: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = extras.success,
        contentColor = Color.White,
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Outlined.Star, null, Modifier.size(13.dp))
            Text(
                rating.replace("★", "").trim(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun StatusPill(text: String, container: Color, ink: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = container,
        contentColor = ink,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun LuggageCatIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier.size(210.dp, 138.dp)) {
        val w = size.width
        val h = size.height
        // Ground shadow
        drawOval(Color(0x18000000), Offset(w * 0.1f, h * 0.87f), Size(w * 0.8f, h * 0.1f))
        // Potted plant on left
        val potLeft = w * 0.13f
        val potTop = h * 0.69f
        drawRoundRect(Color(0xFFB44C4C), Offset(potLeft, potTop), Size(w * 0.1f, h * 0.21f), CornerRadius(6f))
        drawOval(Color(0xFF4F8E6F), Offset(potLeft + w * 0.01f, h * 0.51f), Size(w * 0.04f, h * 0.2f))
        drawOval(Color(0xFF69AE88), Offset(potLeft + w * 0.045f, h * 0.45f), Size(w * 0.045f, h * 0.25f))
        // Blue bottom suitcase
        drawRoundRect(Color(0xFF4F88B8), Offset(w * 0.23f, h * 0.64f), Size(w * 0.58f, h * 0.26f), CornerRadius(14f))
        drawRoundRect(Color(0xFF3A6D99), Offset(w * 0.23f, h * 0.75f), Size(w * 0.58f, h * 0.03f), CornerRadius(2f))
        drawArc(
            Color(0xFF234B6E),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.47f, h * 0.68f),
            size = Size(w * 0.1f, h * 0.11f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
        )
        // Red top suitcase
        drawRoundRect(Color(0xFFC93B4B), Offset(w * 0.28f, h * 0.44f), Size(w * 0.48f, h * 0.21f), CornerRadius(14f))
        drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(w * 0.45f, h * 0.52f), Size(w * 0.14f, h * 0.04f), CornerRadius(6f))
        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(w * 0.36f, h * 0.51f), Size(w * 0.025f, h * 0.06f), CornerRadius(3f))
        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(w * 0.65f, h * 0.51f), Size(w * 0.025f, h * 0.06f), CornerRadius(3f))
        // Sleeping orange cat curled on top suitcase
        drawOval(Color(0xFFE7952B), Offset(w * 0.4f, h * 0.26f), Size(w * 0.28f, h * 0.2f))
        // Cat tail
        drawArc(
            Color(0xFFE7952B),
            startAngle = -20f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(w * 0.61f, h * 0.12f),
            size = Size(w * 0.14f, h * 0.28f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
        )
        // Cat head & ears
        val leftEar = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.35f, h * 0.31f)
            lineTo(w * 0.37f, h * 0.22f)
            lineTo(w * 0.41f, h * 0.29f)
            close()
        }
        val rightEar = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.42f, h * 0.29f)
            lineTo(w * 0.45f, h * 0.22f)
            lineTo(w * 0.47f, h * 0.31f)
            close()
        }
        drawPath(leftEar, Color(0xFFE7952B))
        drawPath(rightEar, Color(0xFFE7952B))
        drawCircle(Color(0xFFE7952B), w * 0.07f, Offset(w * 0.41f, h * 0.35f))
        drawCircle(Color(0xFF2B241E), 2.5f, Offset(w * 0.39f, h * 0.35f))
        drawCircle(Color(0xFF2B241E), 2.5f, Offset(w * 0.43f, h * 0.35f))
        // Cat paw hanging over red suitcase
        drawRoundRect(Color(0xFFE7952B), Offset(w * 0.49f, h * 0.39f), Size(w * 0.05f, h * 0.12f), CornerRadius(8f))
    }
}

fun Double.rupees(): String {
    val rounded = toBigDecimal().stripTrailingZeros()
    val plain = rounded.toPlainString()
    return if ('.' !in plain) {
        val num = plain.toLongOrNull() ?: return "₹$plain"
        "₹" + java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("en-IN")).format(num)
    } else "₹$plain"
}

fun String.clockTime() = substringAfter('T').substringAfter(' ').take(5)

@Composable
fun Brand(size: Dp = 44.dp) {
    Image(
        painterResource(R.drawable.aibus),
        contentDescription = "AiBus",
        modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp)),
    )
}

@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun rememberExpandedSheetState(): SheetState =
    rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))

@Composable
fun SheetHeading(text: String, close: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        IconButton(close) {
            Icon(Icons.Outlined.Close, "Close $text")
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
    }.getOrDefault(this)

fun String.shortTripDate(): String =
    runCatching {
        java.time.LocalDate.parse(take(10))
            .format(
                java.time.format.DateTimeFormatter.ofPattern(
                    "EEE, d MMM",
                    java.util.Locale.ENGLISH,
                )
            )
    }.getOrDefault(take(10))

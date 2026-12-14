package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AppConfig
import com.example.data.model.Product
import com.example.ui.theme.*

@Composable
fun KoraBrandLogo(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 32.dp else 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(KoraPurplePrimary, KoraPurpleAccent)
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Storefront,
                contentDescription = "Kora brand logo",
                tint = KoraWhite,
                modifier = Modifier.size(if (compact) 18.dp else 20.dp),
            )
        }
        Column {
            Text(
                text = "Kora",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = KoraInk,
            )
            if (!compact) {
                Text(
                    text = "CREATOR COMMERCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = KoraPurpleAccent,
                )
            }
        }
    }
}

@Composable
fun KoraStatusBanner(
    message: String?,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        val bg = if (isError) KoraRedSoft else KoraEmeraldSoft
        val fg = if (isError) KoraRed else KoraEmerald
        val icon = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = bg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoraInk,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss message", tint = fg)
                }
            }
        }
    }
}

@Composable
fun ConfigNoticeCard(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = KoraPurpleSoft,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, KoraPurpleLight),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = "Configuration required",
                tint = KoraPurplePrimary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Backend & Payment Setup Required",
                    style = MaterialTheme.typography.titleMedium,
                    color = KoraPurpleDark,
                )
                Text(
                    text = "Add SUPABASE_URL, SUPABASE_ANON_KEY, and PAYSTACK_PUBLIC_KEY in AI Studio Secrets, then run supabase/schema.sql and deploy the Edge Functions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoraMutedInk,
                )
            }
        }
    }
}

@Composable
fun KoraStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color = KoraPurplePrimary,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = KoraWhite,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, KoraOutline),
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = KoraMutedInk,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = KoraInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = KoraSubtleInk,
            )
        }
    }
}

@Composable
fun KoraRevenueChart(
    points: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = KoraWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Revenue Analytics", style = MaterialTheme.typography.titleMedium, color = KoraInk)
                    Text("Verified payouts & order volume", style = MaterialTheme.typography.bodyMedium, color = KoraSubtleInk)
                }
                AssistChip(
                    onClick = {},
                    label = { Text("Live DB", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Filled.AutoGraph, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }

            if (points.isEmpty() || points.all { it.second <= 0.0 }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(KoraSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No verified transactions recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KoraSubtleInk,
                    )
                }
            } else {
                val maxVal = points.maxOf { it.second }.coerceAtLeast(1.0)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .padding(top = 8.dp, bottom = 4.dp)
                ) {
                    val count = points.size
                    val spacing = size.width / (count.coerceAtLeast(1))
                    val barWidth = (spacing * 0.45f).coerceAtMost(44f)
                    val linePath = Path()

                    points.forEachIndexed { idx, (_, value) ->
                        val ratio = (value / maxVal).toFloat().coerceIn(0.04f, 1f)
                        val barHeight = ratio * (size.height * 0.85f)
                        val left = idx * spacing + (spacing - barWidth) / 2f
                        val top = size.height - barHeight

                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(KoraPurpleAccent, KoraPurpleLight)),
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(12f, 12f),
                        )

                        val cx = left + barWidth / 2f
                        if (idx == 0) linePath.moveTo(cx, top) else linePath.lineTo(cx, top)
                    }

                    drawPath(
                        path = linePath,
                        color = KoraEmerald,
                        style = Stroke(width = 4f, cap = StrokeCap.Round),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    points.forEach { (label, _) ->
                        Text(label, style = MaterialTheme.typography.labelSmall, color = KoraSubtleInk)
                    }
                }
            }
        }
    }
}

@Composable
fun ProductMarketplaceCard(
    product: Product,
    creatorHandle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}")
            .clickable(onClick = onClick),
        color = KoraWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, KoraOutline),
        shadowElevation = 2.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .background(KoraPurpleSoft),
            ) {
                if (!product.coverImageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = product.coverImageUrl,
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_digital_bundle),
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }

                Surface(
                    modifier = Modifier
                        .padding(12.dp)
                        .align(Alignment.TopStart),
                    color = KoraWhite.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = AppConfig.productTypeLabel(product.productType),
                        style = MaterialTheme.typography.labelMedium,
                        color = KoraPurplePrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = product.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = KoraInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = product.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KoraMutedInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = AppConfig.formatCurrency(product.price, product.currency),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = KoraPurplePrimary,
                        )
                        if (!creatorHandle.isNullOrBlank()) {
                            Text(
                                text = "@$creatorHandle",
                                style = MaterialTheme.typography.labelMedium,
                                color = KoraSubtleInk,
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = KoraPurpleSoft,
                            contentColor = KoraPurplePrimary,
                        ),
                    ) {
                        Text("View", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = KoraWhite,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, KoraOutline),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_state),
                contentDescription = title,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
            Text(title, style = MaterialTheme.typography.titleLarge, color = KoraInk)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = KoraMutedInk)
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = KoraInk)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = KoraSubtleInk)
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = KoraPurplePrimary)
            }
        }
    }
}

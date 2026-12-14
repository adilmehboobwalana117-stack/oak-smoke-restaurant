package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.SpiceLevel
import com.example.data.cartItemKey
import com.example.data.formatPkr
import com.example.data.parsedVarieties
import com.example.data.resolveCategoryDisplayLabel
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import kotlinx.coroutines.isActive

/**
 * Compact, continuous video-like auto-sliding showcase banner displaying ALL available dishes.
 * Smoothly loops endlessly at 60fps, automatically pauses while the customer drags/touches,
 * and lets customers tap any dish slide to open quick variety selection or 1-tap "+ Add".
 */
@Composable
fun AutoSlidingDishReelBanner(
    dishes: List<MenuItem>,
    categories: List<MenuCategoryRecord>,
    cartQuantities: Map<String, Int>,
    onSelectDish: (MenuItem) -> Unit,
    onQuickAddDish: (MenuItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val availableDishes = remember(dishes) { dishes.filter { it.available } }
    if (availableDishes.isEmpty()) return

    val density = LocalDensity.current
    val pixelsPerSecond = remember(density) { with(density) { 46.dp.toPx() } }
    val itemCount = availableDishes.size
    val startIndex = remember(itemCount) {
        if (itemCount > 1) {
            val mid = Int.MAX_VALUE / 2
            mid - (mid % itemCount)
        } else {
            0
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    var isPaused by remember { mutableStateOf(false) }

    val liveDotTransition = rememberInfiniteTransition(label = "reel_live_dot")
    val liveDotAlpha by liveDotTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reel_live_dot_alpha"
    )

    LaunchedEffect(itemCount, isPaused) {
        if (itemCount <= 1 || isPaused) return@LaunchedEffect
        var lastFrameNs = 0L
        while (isActive) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L && !listState.isScrollInProgress) {
                    val deltaSec = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    listState.dispatchRawDelta(pixelsPerSecond * deltaSec)
                }
                lastFrameNs = frameNs
            }
        }
    }

    SmokedCard(
        borderColor = SmokedAmber.copy(alpha = 0.5f),
        modifier = modifier.testTag("auto_sliding_dish_reel_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (isPaused) 0.4f else liveDotAlpha)
                            .clip(CircleShape)
                            .background(if (isPaused) MaterialTheme.colorScheme.onSurfaceVariant else SmokedAmber)
                    )
                    Text(
                        text = "LIVE DISH REEL · ALL ${availableDishes.size} DISHES",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SmokedAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = { isPaused = !isPaused },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier.testTag("dish_reel_toggle_play_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = if (isPaused) "Resume dish reel" else "Pause dish reel",
                            tint = SmokedAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isPaused) "Play" else "Tap dish",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val totalVirtualItems = if (itemCount > 1) Int.MAX_VALUE else 1
                items(count = totalVirtualItems) { index ->
                    val dish = availableDishes[index % itemCount]
                    val varieties = remember(dish.id, dish.varietiesDetail, dish.pricePkr) {
                        dish.parsedVarieties()
                    }
                    val minPrice = varieties.minOf { it.pricePkr }
                    val qtyInCart = varieties.sumOf { v ->
                        cartQuantities[cartItemKey(dish.id, v.label)] ?: 0
                    }
                    val catLabel = remember(dish.category, categories) {
                        resolveCategoryDisplayLabel(dish.category, categories)
                    }

                    DishReelSlideCard(
                        dish = dish,
                        categoryLabel = catLabel,
                        minPricePkr = minPrice,
                        qtyInCart = qtyInCart,
                        onSelect = { onSelectDish(dish) },
                        onQuickAdd = { onQuickAddDish(dish) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DishReelSlideCard(
    dish: MenuItem,
    categoryLabel: String,
    minPricePkr: Long,
    qtyInCart: Int,
    onSelect: () -> Unit,
    onQuickAdd: () -> Unit
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (qtyInCart > 0) 1.5.dp else 1.dp,
            color = if (qtyInCart > 0) CorianderGreen else EmberBorder
        ),
        shadowElevation = 3.dp,
        modifier = Modifier
            .width(208.dp)
            .height(132.dp)
            .testTag("dish_reel_card_${dish.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DishPhotoImage(
                photoBase64 = dish.photoBase64,
                fallbackImageKey = dish.imageKey,
                contentDescription = dish.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to CharcoalDeep.copy(alpha = 0.25f),
                            0.45f to CharcoalDeep.copy(alpha = 0.45f),
                            1.0f to CharcoalDeep.copy(alpha = 0.94f)
                        )
                    )
            )

            // Top Row: Category pill & In-Cart badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CharcoalDeep.copy(alpha = 0.78f),
                    border = BorderStroke(0.75.dp, SmokedAmber.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = categoryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = SmokedAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                if (qtyInCart > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CorianderGreen
                    ) {
                        Text(
                            text = "${qtyInCart} in cart",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CharcoalDeep,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                } else if (dish.dailySpecial) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = TandoorCopper
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                            Text("HOT", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Bottom Row: Dish Name, Price & 1-Tap Add
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        text = dish.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatPkr(minPricePkr),
                        style = MonoPriceStyle,
                        color = SmokedAmber,
                        maxLines = 1
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SmokedAmber,
                    modifier = Modifier
                        .clickable { onQuickAdd() }
                        .testTag("dish_reel_add_${dish.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add ${dish.name}",
                            tint = CharcoalDeep,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CharcoalDeep
                        )
                    }
                }
            }
        }
    }
}

/**
 * Modal bottom sheet opened when a customer taps any dish inside the video-like sliding banner,
 * showing full HD photo, description, all varieties with prices, and direct cart controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DishQuickSelectSheet(
    dish: MenuItem,
    categoryLabel: String,
    cartQuantities: Map<String, Int>,
    onIncrementKey: (String) -> Unit,
    onDecrementKey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val varieties = remember(dish.id, dish.varietiesDetail, dish.pricePkr) { dish.parsedVarieties() }
    val spice = remember(dish.spiceLevel) { SpiceLevel.fromRaw(dish.spiceLevel) }
    val totalSelectedQty = varieties.sumOf { cartQuantities[cartItemKey(dish.id, it.label)] ?: 0 }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                DishPhotoImage(
                    photoBase64 = dish.photoBase64,
                    fallbackImageKey = dish.imageKey,
                    contentDescription = dish.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.5f to Color.Transparent,
                                1.0f to CharcoalDeep.copy(alpha = 0.85f)
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(label = categoryLabel, color = SmokedAmber)
                    StatusPill(label = "${spice.displayLabel} · ${dish.prepMinutes} min", color = TandoorCopper)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = dish.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (dish.description.isNotBlank()) {
                    Text(
                        text = dish.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Select Variety & Quantity",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SmokedAmber
            )

            varieties.forEach { variety ->
                val key = cartItemKey(dish.id, variety.label)
                val qty = cartQuantities[key] ?: 0
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (qty > 0) SmokedAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (qty > 0) SmokedAmber else EmberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = variety.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatPkr(variety.pricePkr),
                                style = MonoPriceStyle,
                                color = SmokedAmber
                            )
                        }
                        if (qty == 0) {
                            Button(
                                onClick = { onIncrementKey(key) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SmokedAmber,
                                    contentColor = CharcoalDeep
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("reel_sheet_add_${dish.id}_${variety.label}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { onDecrementKey(key) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity", tint = SmokedAmber)
                                }
                                Text(
                                    text = qty.toString(),
                                    style = MonoPriceStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(
                                    onClick = { onIncrementKey(key) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase quantity", tint = SmokedAmber)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (totalSelectedQty > 0) CorianderGreen else SmokedAmber,
                    contentColor = CharcoalDeep
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reel_sheet_done_btn")
            ) {
                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (totalSelectedQty > 0) "Done ($totalSelectedQty selected in Cart)" else "Close",
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

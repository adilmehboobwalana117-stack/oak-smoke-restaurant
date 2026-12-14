package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CartLine
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.OrderBillingBreakdown
import com.example.data.OrderType
import com.example.data.RestaurantConfig
import com.example.data.SpiceLevel
import com.example.data.cartItemKey
import com.example.data.computeOrderBilling
import com.example.data.evaluateDeliveryAvailability
import com.example.data.evaluateRestaurantOpenStatus
import com.example.data.formatCoordinates
import com.example.data.formatPkr
import com.example.data.parsedVarieties
import com.example.data.resolveCategoryDisplayLabel
import com.example.services.CapturedLocation
import com.example.services.EndDayWhatsAppService
import com.example.services.LocationHelper
import com.example.ui.components.AllCategoriesFrontPageGrid
import com.example.ui.components.AnimatedPrimaryButton
import com.example.ui.components.AutoSlidingDishReelBanner
import com.example.ui.components.CategoryPhotoThumb
import com.example.ui.components.DishPhotoImage
import com.example.ui.components.DishQuickSelectSheet
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FrontPageCategoryTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.SelectOrScanTableSheet
import com.example.ui.components.SmokedCard
import com.example.ui.components.StatusPill
import com.example.ui.components.resolveCategoryFallbackImageKey
import com.example.ui.components.resolveDishDrawable
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import com.example.viewmodel.RestaurantViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerMenuScreen(
    viewModel: RestaurantViewModel,
    onNavigateToOrders: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    val context = LocalContext.current
    val menuState by viewModel.menuState.collectAsStateWithLifecycle()
    val menuCategories by viewModel.menuCategories.collectAsStateWithLifecycle()
    val cartLines by viewModel.cartLines.collectAsStateWithLifecycle()
    val cartQuantities by viewModel.cartQuantities.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val activeDineInTable by viewModel.activeDineInTable.collectAsStateWithLifecycle()
    val diningTables by viewModel.diningTables.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var showTableSelectorSheet by remember { mutableStateOf(false) }
    var selectedReelDish by remember { mutableStateOf<MenuItem?>(null) }

    val allItems = (menuState as? UiState.Success)?.data ?: emptyList()
    val specials by remember(allItems) {
        derivedStateOf { allItems.filter { it.dailySpecial && it.available } }
    }
    val filteredItems by remember(allItems, selectedFilter, searchQuery) {
        derivedStateOf {
            allItems.filter { dish ->
                val matchesCat = when (selectedFilter) {
                    "ALL" -> true
                    "SPECIALS" -> dish.dailySpecial
                    else -> dish.category == selectedFilter
                }
                val matchesQuery = searchQuery.isBlank() ||
                    dish.name.contains(searchQuery, ignoreCase = true) ||
                    dish.description.contains(searchQuery, ignoreCase = true)
                matchesCat && matchesQuery
            }
        }
    }

    val cartItemCount = cartLines.sumOf { it.quantity }
    val cartSubtotal = cartLines.sumOf { it.unitPricePkr * it.quantity }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (cartItemCount > 0) 96.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Branded Editorial Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(MaterialTheme.shapes.large)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner_1795434279848),
                        contentDescription = "Oak & Smoke Restaurant Hasilpur hero banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to CharcoalDeep.copy(alpha = 0.92f),
                                    0.65f to CharcoalDeep.copy(alpha = 0.55f),
                                    1.0f to CharcoalDeep.copy(alpha = 0.2f)
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (activeDineInTable != null) "SEATED · ${activeDineInTable!!.uppercase()}" else "COD & TABLE QR · HASILPUR",
                                color = if (activeDineInTable != null) CorianderGreen else SmokedAmber
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = CharcoalDeep.copy(alpha = 0.8f),
                                border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Loyalty,
                                        contentDescription = "Loyalty points",
                                        tint = SmokedAmber,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${profile?.loyaltyPoints ?: 0} pts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SmokedAmber
                                    )
                                }
                            }
                        }

                        Column {
                            Text(
                                text = "Oak & Smoke",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Authentic Pakistani Karahi, Smoked BBQ & Platters",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SmokedAmber
                            )
                        }
                    }
                }
            }

            // Live Restaurant Hours & COD Delivery Time Window Strip
            item {
                val openStatus = evaluateRestaurantOpenStatus(config)
                val deliveryStatus = evaluateDeliveryAvailability(config)
                SmokedCard(
                    borderColor = if (deliveryStatus.allowed) CorianderGreen.copy(alpha = 0.55f) else TandoorCopper.copy(alpha = 0.7f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Restaurant Hours: ${openStatus.hoursLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(
                                label = if (openStatus.openNow) "OPEN NOW" else "CLOSED",
                                color = if (openStatus.openNow) CorianderGreen else CrimsonEmber
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "COD Delivery Time: ${deliveryStatus.windowLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (deliveryStatus.allowed) CorianderGreen else TandoorCopper
                            )
                            Text(
                                text = if (deliveryStatus.allowed) "Ordering Open" else "Delivery Closed",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (deliveryStatus.allowed) CorianderGreen else CrimsonEmber
                            )
                        }
                        val publicRestaurantPhone = config?.restaurantPhoneNumber
                            ?.ifBlank { RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER }
                            ?: RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER
                        val normalizedRestaurantWa = EndDayWhatsAppService.normalizeWhatsAppPhone(
                            publicRestaurantPhone
                        )
                        if (normalizedRestaurantWa.isNotBlank()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = EmberBorder
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Restaurant Helpline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = publicRestaurantPhone,
                                    style = MonoPriceStyle,
                                    color = SmokedAmber
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val waUrl = EndDayWhatsAppService.buildWhatsAppUrl(
                                            normalizedRestaurantWa,
                                            "Assalam-o-Alaikum Oak & Smoke Hasilpur! I have a question about the menu/order."
                                        )
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(waUrl))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        } catch (_: Exception) {
                                            viewModel.showMessage("WhatsApp could not be opened on this device.")
                                        }
                                    },
                                    border = BorderStroke(1.dp, CorianderGreen),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("customer_whatsapp_restaurant_btn")
                                ) {
                                    Icon(Icons.Filled.Chat, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp", color = CorianderGreen, style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$normalizedRestaurantWa"))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        } catch (_: Exception) {
                                            viewModel.showMessage("Phone dialer unavailable.")
                                        }
                                    },
                                    border = BorderStroke(1.dp, SmokedAmber),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("customer_call_restaurant_btn")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Call Restaurant", color = SmokedAmber, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Owner App Control: Store Closed or Notice Banner
            if (config?.storeOpen == false) {
                item {
                    SmokedCard(borderColor = CrimsonEmber) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Restaurant Currently Closed",
                                style = MaterialTheme.typography.titleSmall,
                                color = CrimsonEmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = config?.storeNoticeBanner?.ifBlank { "Online ordering is temporarily paused by management. Browse the menu anytime." }
                                    ?: "Online ordering is temporarily paused by management.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (!config?.storeNoticeBanner.isNullOrBlank()) {
                item {
                    SmokedCard(borderColor = SmokedAmber) {
                        Text(
                            text = config!!.storeNoticeBanner,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SmokedAmber,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Compact Continuous Video-Like Auto-Sliding Dish Reel (ALL available dishes)
            if (allItems.any { it.available }) {
                item(key = "customer_auto_sliding_dish_reel") {
                    AutoSlidingDishReelBanner(
                        dishes = allItems,
                        categories = menuCategories,
                        cartQuantities = cartQuantities,
                        onSelectDish = { dish -> selectedReelDish = dish },
                        onQuickAddDish = { dish ->
                            val firstVariety = dish.parsedVarieties().first()
                            viewModel.incrementCart(cartItemKey(dish.id, firstVariety.label))
                        }
                    )
                }
            }

            // Direct Table QR Check-In / Active Table Ordering Banner
            item {
                if (activeDineInTable != null) {
                    SmokedCard(borderColor = CorianderGreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TableRestaurant,
                                contentDescription = "Active table",
                                tint = CorianderGreen,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Seated at $activeDineInTable",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CorianderGreen
                                )
                                Text(
                                    text = "Direct Table QR Ordering active — sends straight to Kitchen with no delivery address needed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                TextButton(
                                    onClick = { showTableSelectorSheet = true },
                                    modifier = Modifier.testTag("change_table_btn")
                                ) {
                                    Text("Change", color = SmokedAmber)
                                }
                                TextButton(
                                    onClick = { viewModel.setActiveDineInTable(null) },
                                    modifier = Modifier.testTag("clear_table_mode_btn")
                                ) {
                                    Text("Delivery", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else {
                    SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "Table QR order",
                                tint = SmokedAmber,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dining at Oak & Smoke?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SmokedAmber
                                )
                                Text(
                                    text = "Scan your table's QR code or pick Table 1–25 to order directly to your table.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { showTableSelectorSheet = true },
                                border = BorderStroke(1.dp, SmokedAmber),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("open_table_selector_btn")
                            ) {
                                Text("Pick Table", color = SmokedAmber, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // First-launch helper banner if Owner has not initialized yet
            if (config == null || config?.ownerInitialized == false) {
                item {
                    SmokedCard(borderColor = SmokedAmber) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Setup restaurant",
                                tint = SmokedAmber,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "First-Time Restaurant Setup",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SmokedAmber
                                )
                                Text(
                                    text = "Are you the Owner? Initialize your Master Staff ID & seed the Karahi & BBQ starter menu in Profile.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = onNavigateToProfile,
                                modifier = Modifier.testTag("go_to_owner_setup_btn")
                            ) {
                                Text("Setup", color = SmokedAmber)
                            }
                        }
                    }
                }
            }

            // Daily Specials Horizontal Showcase
            if (specials.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Today's Daily Specials",
                        subtitle = "Fresh off the oak charcoal grill"
                    )
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(specials, key = { "sp_${it.id}" }) { special ->
                            val firstVariety = remember(special.id, special.varietiesDetail, special.pricePkr) {
                                special.parsedVarieties().first()
                            }
                            val defaultKey = cartItemKey(special.id, firstVariety.label)
                            val totalSpecialQty = cartLines.filter { it.item.id == special.id }.sumOf { it.quantity }
                            DailySpecialCard(
                                dish = special,
                                qty = totalSpecialQty,
                                onAdd = { viewModel.incrementCart(defaultKey) }
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search Mutton Karahi, Seekh Kebabs, Platters...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search menu") },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("clear_menu_search_btn")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("menu_search_input")
                )
            }

            // All Menu Categories shown together on one front page (No horizontal sliding)
            item {
                SectionHeader(
                    title = "All Menu Categories",
                    subtitle = "Tap any category to view dishes — all ${menuCategories.size} categories on one page"
                )
            }

            item {
                val categoryTiles = remember(allItems, menuCategories, specials.size) {
                    buildList {
                        add(
                            FrontPageCategoryTile(
                                key = "ALL",
                                label = "All Menu",
                                dishCount = allItems.size,
                                fallbackImageKey = "hero"
                            )
                        )
                        if (specials.isNotEmpty()) {
                            add(
                                FrontPageCategoryTile(
                                    key = "SPECIALS",
                                    label = "Daily Specials",
                                    dishCount = specials.size,
                                    photoBase64 = specials.firstOrNull { it.photoBase64.isNotBlank() }?.photoBase64.orEmpty(),
                                    fallbackImageKey = specials.firstOrNull()?.imageKey ?: "karahi"
                                )
                            )
                        }
                        menuCategories.forEach { cat ->
                            val catDishes = allItems.filter { it.category.equals(cat.code, ignoreCase = true) }
                            val fallbackPhoto = cat.photoBase64.ifBlank {
                                catDishes.firstOrNull { it.photoBase64.isNotBlank() }?.photoBase64.orEmpty()
                            }
                            val fallbackKey = catDishes.firstOrNull()?.imageKey
                                ?: resolveCategoryFallbackImageKey(cat.code)
                            add(
                                FrontPageCategoryTile(
                                    key = cat.code,
                                    label = cat.displayLabel,
                                    dishCount = catDishes.size,
                                    photoBase64 = fallbackPhoto,
                                    fallbackImageKey = fallbackKey
                                )
                            )
                        }
                    }
                }
                AllCategoriesFrontPageGrid(
                    tiles = categoryTiles,
                    selectedKey = selectedFilter,
                    onSelect = { selectedFilter = it }
                )
            }

            if (selectedFilter != "ALL" || searchQuery.isNotBlank()) {
                item {
                    val activeHeading = when (selectedFilter) {
                        "ALL" -> "Search Results"
                        "SPECIALS" -> "Daily Specials"
                        else -> resolveCategoryDisplayLabel(selectedFilter, menuCategories)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$activeHeading (${filteredItems.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = SmokedAmber,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                selectedFilter = "ALL"
                                searchQuery = ""
                            },
                            modifier = Modifier.testTag("reset_menu_filter_btn")
                        ) {
                            Text("Show All", color = SmokedAmber)
                        }
                    }
                }
            }

            // Menu List
            when (menuState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = SmokedAmber)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.RestaurantMenu,
                            title = "Unable to load menu",
                            subtitle = (menuState as UiState.Error).message
                        )
                    }
                }
                is UiState.Success -> {
                    if (filteredItems.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.RestaurantMenu,
                                title = "No dishes found",
                                subtitle = if (allItems.isEmpty()) {
                                    "The Oak & Smoke menu is empty. The Owner can seed or add Pakistani Karahi, BBQ, and Platters from the Owner Dashboard."
                                } else {
                                    "Try another category or clear your search filter."
                                }
                            )
                        }
                    } else {
                        items(filteredItems, key = { it.id }) { dish ->
                            MenuDishCard(
                                dish = dish,
                                categoryLabel = resolveCategoryDisplayLabel(dish.category, menuCategories),
                                cartQuantities = cartQuantities,
                                onIncrementKey = { key -> viewModel.incrementCart(key) },
                                onDecrementKey = { key -> viewModel.decrementCart(key) }
                            )
                        }
                    }
                }
            }
        }

        // Sticky Floating Cart Bar (Table Dine-In or COD Delivery)
        if (cartItemCount > 0) {
            val isTableMode = activeDineInTable != null
            val barColor = if (isTableMode) CorianderGreen else SmokedAmber
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = RoundedCornerShape(18.dp),
                color = barColor,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CharcoalDeep),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isTableMode) Icons.Filled.TableRestaurant else Icons.Filled.ShoppingBag,
                                contentDescription = "Cart items",
                                tint = barColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isTableMode) "$cartItemCount items · $activeDineInTable (Dine-In)" else "$cartItemCount items · Cash on Delivery",
                                style = MaterialTheme.typography.labelMedium,
                                color = CharcoalDeep
                            )
                            Text(
                                text = formatPkr(cartSubtotal),
                                style = MonoPriceStyle,
                                color = CharcoalDeep
                            )
                        }
                    }
                    AnimatedPrimaryButton(
                        onClick = { showCheckoutSheet = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CharcoalDeep,
                            contentColor = barColor
                        ),
                        pulse = true,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_cod_checkout_btn")
                    ) {
                        Text(if (isTableMode) "Order to Table" else "Checkout COD")
                    }
                }
            }
        }
    }

    selectedReelDish?.let { dish ->
        DishQuickSelectSheet(
            dish = dish,
            categoryLabel = resolveCategoryDisplayLabel(dish.category, menuCategories),
            cartQuantities = cartQuantities,
            onIncrementKey = { key -> viewModel.incrementCart(key) },
            onDecrementKey = { key -> viewModel.decrementCart(key) },
            onDismiss = { selectedReelDish = null }
        )
    }

    if (showCheckoutSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCheckoutSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CodCheckoutSheetContent(
                cartLines = cartLines,
                activeTableLabel = activeDineInTable,
                defaultName = profile?.displayName?.ifBlank { viewModel.userDisplayName } ?: viewModel.userDisplayName,
                defaultPhone = profile?.phone.orEmpty(),
                defaultAddress = profile?.deliveryAddress.orEmpty(),
                availablePoints = profile?.loyaltyPoints ?: 0L,
                config = config,
                isBusy = isBusy,
                onClearCart = {
                    viewModel.clearCart()
                    showCheckoutSheet = false
                },
                onOpenTablePicker = { showTableSelectorSheet = true },
                onPlaceTableOrder = { tableLabel, name, phone, redeemPts, extraDisc, discLbl, promo, billing, notes ->
                    viewModel.placeCustomerTableOrder(
                        tableLabel = tableLabel,
                        customerName = name,
                        customerPhone = phone,
                        redeemPoints = redeemPts,
                        extraDiscountPkr = extraDisc,
                        discountLabel = discLbl,
                        promoCode = promo,
                        serviceChargePercent = billing.serviceChargePercent,
                        serviceChargePkr = billing.serviceChargePkr,
                        taxLabel = billing.taxLabel,
                        taxPercent = billing.taxPercent,
                        taxPkr = billing.taxPkr,
                        notes = notes
                    ) {
                        showCheckoutSheet = false
                        onNavigateToOrders()
                    }
                },
                onPlaceOrder = { name, phone, address, loc, redeemPts, extraDisc, discLbl, promo, billing, notes ->
                    viewModel.placeCodOrder(
                        customerName = name,
                        customerPhone = phone,
                        deliveryAddress = address,
                        customerLat = loc.lat,
                        customerLng = loc.lng,
                        locationLabel = loc.label,
                        hasLocation = true,
                        redeemPoints = redeemPts,
                        extraDiscountPkr = extraDisc,
                        discountLabel = discLbl,
                        promoCode = promo,
                        deliveryFeePkr = billing.deliveryFeePkr,
                        serviceChargePercent = billing.serviceChargePercent,
                        serviceChargePkr = billing.serviceChargePkr,
                        taxLabel = billing.taxLabel,
                        taxPercent = billing.taxPercent,
                        taxPkr = billing.taxPkr,
                        notes = notes
                    ) {
                        showCheckoutSheet = false
                        onNavigateToOrders()
                    }
                }
            )
        }
    }

    if (showTableSelectorSheet) {
        SelectOrScanTableSheet(
            tables = diningTables,
            currentTableLabel = activeDineInTable,
            onDismiss = { showTableSelectorSheet = false },
            onSelectTable = { label -> viewModel.setActiveDineInTable(label) },
            onClearTable = { viewModel.setActiveDineInTable(null) }
        )
    }
}

@Composable
private fun DailySpecialCard(
    dish: MenuItem,
    qty: Int,
    onAdd: () -> Unit
) {
    SmokedCard(
        modifier = Modifier.width(245.dp),
        borderColor = SmokedAmber.copy(alpha = 0.55f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(115.dp)
        ) {
            DishPhotoImage(
                photoBase64 = dish.photoBase64,
                fallbackImageKey = dish.imageKey,
                contentDescription = dish.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(50),
                color = TandoorCopper
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Daily Special",
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "SPECIAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = dish.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatPkr(dish.pricePkr),
                    style = MonoPriceStyle,
                    color = SmokedAmber
                )
                AnimatedPrimaryButton(
                    onClick = onAdd,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                ) {
                    Text(if (qty > 0) "In Cart ($qty)" else "+ Add", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuDishCard(
    dish: MenuItem,
    categoryLabel: String,
    cartQuantities: Map<String, Int>,
    onIncrementKey: (String) -> Unit,
    onDecrementKey: (String) -> Unit
) {
    val varieties = remember(dish.id, dish.varietiesDetail, dish.pricePkr) { dish.parsedVarieties() }
    var selectedVarietyIdx by remember(dish.id, varieties.size) { mutableIntStateOf(0) }
    val activeVariety = varieties.getOrElse(selectedVarietyIdx) { varieties.first() }
    val activeKey = cartItemKey(dish.id, activeVariety.label)
    val quantity = cartQuantities[activeKey] ?: 0

    SmokedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DishPhotoImage(
                    photoBase64 = dish.photoBase64,
                    fallbackImageKey = dish.imageKey,
                    contentDescription = dish.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(14.dp))
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = categoryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = SmokedAmber
                        )
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${SpiceLevel.fromRaw(dish.spiceLevel).displayLabel} · ${dish.prepMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = dish.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dish.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatPkr(activeVariety.pricePkr),
                            style = MonoPriceStyle,
                            color = SmokedAmber
                        )

                        if (!dish.available) {
                            StatusPill(label = "Sold Out", color = MaterialTheme.colorScheme.error)
                        } else if (quantity == 0) {
                            AnimatedPrimaryButton(
                                onClick = { onIncrementKey(activeKey) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SmokedAmber,
                                    contentColor = CharcoalDeep
                                ),
                                modifier = Modifier.testTag("add_dish_${dish.id}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add ${dish.name}", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { onDecrementKey(activeKey) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease ${dish.name}", tint = SmokedAmber)
                                }
                                Text(
                                    text = "$quantity",
                                    style = MonoPriceStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(
                                    onClick = { onIncrementKey(activeKey) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase ${dish.name}", tint = SmokedAmber)
                                }
                            }
                        }
                    }
                }
            }

            if (varieties.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    varieties.forEachIndexed { idx, variety ->
                        val vQty = cartQuantities[cartItemKey(dish.id, variety.label)] ?: 0
                        FilterChip(
                            selected = selectedVarietyIdx == idx,
                            onClick = { selectedVarietyIdx = idx },
                            label = {
                                val badge = if (vQty > 0) " ($vQty)" else ""
                                Text(
                                    text = "${variety.label} · ${formatPkr(variety.pricePkr)}$badge",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SmokedAmber,
                                selectedLabelColor = CharcoalDeep
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodCheckoutSheetContent(
    cartLines: List<CartLine>,
    activeTableLabel: String?,
    defaultName: String,
    defaultPhone: String,
    defaultAddress: String,
    availablePoints: Long,
    config: RestaurantConfig?,
    isBusy: Boolean,
    onClearCart: () -> Unit = {},
    onOpenTablePicker: () -> Unit,
    onPlaceTableOrder: (tableLabel: String, name: String, phone: String, redeemPts: Long, extraDiscPkr: Long, discLabel: String, promoCode: String, billing: OrderBillingBreakdown, notes: String) -> Unit,
    onPlaceOrder: (name: String, phone: String, address: String, location: CapturedLocation, redeemPts: Long, extraDiscPkr: Long, discLabel: String, promoCode: String, billing: OrderBillingBreakdown, notes: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val storeOpen = config?.storeOpen ?: true
    val codEnabled = config?.codDeliveryEnabled ?: true
    val tableQrEnabled = config?.tableQrOrderingEnabled ?: true
    val loyaltyEnabled = config?.loyaltyEnabled ?: true
    val pointValuePkr = (config?.loyaltyPointValuePkr ?: 5L).coerceAtLeast(1L)
    val maxRedeemPct = (config?.maxLoyaltyRedeemPercent ?: 50L).coerceIn(5L, 100L)
    val minOrderPkr = (config?.minOrderPkr ?: 0L).coerceAtLeast(0L)
    val globalDiscEnabled = config?.globalDiscountEnabled ?: false
    val globalDiscPct = (config?.globalDiscountPercent ?: 0L).coerceIn(0L, 80L)
    val globalDiscLabel = config?.globalDiscountLabel?.ifBlank { "Special Offer" } ?: "Special Offer"
    val configuredPromo = config?.promoCode?.trim().orEmpty()
    val configuredPromoPct = (config?.promoDiscountPercent ?: 0L).coerceIn(0L, 80L)
    val configuredPromoMin = (config?.promoMinOrderPkr ?: 0L).coerceAtLeast(0L)

    var isTableDineIn by remember(activeTableLabel, codEnabled, tableQrEnabled) {
        mutableStateOf(
            when {
                activeTableLabel != null && tableQrEnabled -> true
                !codEnabled && tableQrEnabled -> true
                else -> false
            }
        )
    }
    var name by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf(defaultPhone) }
    var address by remember { mutableStateOf(defaultAddress) }
    var notes by remember { mutableStateOf("") }
    var promoInput by remember { mutableStateOf("") }
    var appliedPromo by remember { mutableStateOf(false) }
    var promoFeedback by remember { mutableStateOf<String?>(null) }
    var redeemSlider by remember { mutableFloatStateOf(0f) }

    var capturedLocation by remember { mutableStateOf<CapturedLocation?>(null) }
    var isFetchingLocation by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    fun triggerLocationCapture() {
        scope.launch {
            isFetchingLocation = true
            locationError = null
            LocationHelper.fetchCurrentLocation(context)
                .onSuccess { loc ->
                    capturedLocation = loc
                    if (address.isBlank() && !loc.label.startsWith("GPS:")) {
                        address = loc.label
                    }
                }
                .onFailure { err ->
                    locationError = err.message ?: "Unable to read GPS location. Turn on Location Services and try again."
                }
            isFetchingLocation = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            triggerLocationCapture()
        } else {
            locationError = "Location permission denied. Rider needs your live GPS location to deliver COD orders."
        }
    }

    val subtotal = cartLines.sumOf { it.unitPricePkr * it.quantity }
    val globalDiscountPkr = if (globalDiscEnabled && globalDiscPct > 0L) (subtotal * globalDiscPct) / 100L else 0L
    val promoDiscountPkr = if (appliedPromo && configuredPromo.isNotBlank() && configuredPromoPct > 0L && subtotal >= configuredPromoMin) {
        (subtotal * configuredPromoPct) / 100L
    } else 0L
    val extraDiscountPkr = (globalDiscountPkr + promoDiscountPkr).coerceAtMost(subtotal)
    val extraDiscountLabel = buildList {
        if (globalDiscountPkr > 0L) add("$globalDiscLabel ($globalDiscPct%)")
        if (promoDiscountPkr > 0L) add("Promo $configuredPromo ($configuredPromoPct%)")
    }.joinToString(" + ")

    val maxRedeemablePkr = ((subtotal - extraDiscountPkr).coerceAtLeast(0L) * maxRedeemPct) / 100L
    val maxRedeemable = if (loyaltyEnabled && pointValuePkr > 0L) {
        minOf(availablePoints, maxRedeemablePkr / pointValuePkr)
    } else 0L
    val redeemedPoints = redeemSlider.roundToLong().coerceIn(0L, maxRedeemable)
    val loyaltyDiscountPkr = (redeemedPoints * pointValuePkr).coerceAtMost((subtotal - extraDiscountPkr).coerceAtLeast(0L))
    val billing = computeOrderBilling(
        subtotalPkr = subtotal,
        discountPkr = extraDiscountPkr + loyaltyDiscountPkr,
        orderType = if (isTableDineIn) OrderType.DINE_IN else OrderType.COD_DELIVERY,
        config = config
    )
    val totalPkr = billing.totalPkr
    val meetsMinOrder = minOrderPkr == 0L || subtotal >= minOrderPkr

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isTableDineIn) "Direct Table Order" else "Cash on Delivery Checkout",
                style = MaterialTheme.typography.headlineSmall
            )
            StatusPill(
                label = if (isTableDineIn) (activeTableLabel ?: "TABLE QR") else "COD ONLY",
                color = CorianderGreen
            )
        }

        // Order Mode Switcher: Direct Table Dine-In vs COD Delivery
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = isTableDineIn,
                onClick = { isTableDineIn = true },
                label = { Text("Table Dine-In") },
                leadingIcon = { Icon(Icons.Filled.TableRestaurant, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CorianderGreen,
                    selectedLabelColor = CharcoalDeep,
                    selectedLeadingIconColor = CharcoalDeep
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("checkout_mode_table_chip")
            )
            FilterChip(
                selected = !isTableDineIn,
                onClick = { isTableDineIn = false },
                label = { Text("COD Delivery") },
                leadingIcon = { Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SmokedAmber,
                    selectedLabelColor = CharcoalDeep,
                    selectedLeadingIconColor = CharcoalDeep
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("checkout_mode_cod_chip")
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, EmberBorder)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                cartLines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${line.quantity}x ${line.displayNameWithVariety()}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatPkr(line.unitPricePkr * line.quantity),
                            style = MonoPriceStyle,
                            color = SmokedAmber
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onClearCart,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("checkout_clear_cart_btn")
                    ) {
                        Text("Clear Cart", color = CrimsonEmber, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (isTableDineIn) {
            Surface(
                color = if (activeTableLabel != null) CorianderGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (activeTableLabel != null) CorianderGreen else SmokedAmber)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TableRestaurant,
                            contentDescription = "Selected table",
                            tint = if (activeTableLabel != null) CorianderGreen else SmokedAmber
                        )
                        Column {
                            Text(
                                text = activeTableLabel ?: "No Table Selected Yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (activeTableLabel != null) CorianderGreen else SmokedAmber
                            )
                            Text(
                                text = if (activeTableLabel != null) "Order fires directly to Kitchen for $activeTableLabel" else "Pick your table (1–25) to order straight from your seat",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = onOpenTablePicker,
                        modifier = Modifier.testTag("checkout_pick_table_btn")
                    ) {
                        Text(if (activeTableLabel != null) "Change" else "Select", color = SmokedAmber)
                    }
                }
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Customer Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(if (isTableDineIn) "Mobile Number (optional)" else "Mobile Number (e.g., 0300-1234567)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_phone_input")
        )
        if (!isTableDineIn) {
        // Mandatory Current GPS Location Card for Rider Navigation
        Surface(
            color = if (capturedLocation != null) CorianderGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                when {
                    capturedLocation != null -> CorianderGreen
                    locationError != null -> CrimsonEmber
                    else -> SmokedAmber.copy(alpha = 0.7f)
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (capturedLocation != null) Icons.Filled.CheckCircle else Icons.Filled.MyLocation,
                            contentDescription = "Current GPS Location",
                            tint = if (capturedLocation != null) CorianderGreen else SmokedAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Delivery GPS Location",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (capturedLocation != null) CorianderGreen else SmokedAmber
                        )
                    }
                    StatusPill(
                        label = if (capturedLocation != null) "ATTACHED" else "REQUIRED",
                        color = if (capturedLocation != null) CorianderGreen else CrimsonEmber
                    )
                }

                if (capturedLocation != null) {
                    val loc = capturedLocation!!
                    Text(
                        text = loc.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "GPS Pin for Rider: ${formatCoordinates(loc.lat, loc.lng)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CorianderGreen
                    )
                } else {
                    Text(
                        text = "Attach your current GPS location so our Oak & Smoke Rider can fetch your exact pin and navigate straight to you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (locationError != null) {
                    Text(
                        text = locationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonEmber
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            triggerLocationCapture()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isFetchingLocation && !isBusy,
                    border = BorderStroke(1.dp, if (capturedLocation != null) CorianderGreen else SmokedAmber),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attach_location_btn")
                ) {
                    if (isFetchingLocation) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = SmokedAmber, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Fetching Current GPS...", color = SmokedAmber)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = null,
                            tint = if (capturedLocation != null) CorianderGreen else SmokedAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (capturedLocation != null) "Refresh Current Location" else "Attach My Current Location",
                            color = if (capturedLocation != null) CorianderGreen else SmokedAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Hasilpur Delivery Address / Landmark") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("checkout_address_input")
        )
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(if (isTableDineIn) "Kitchen Notes (spice level, serve order)" else "Kitchen / Delivery Notes (optional)") },
            modifier = Modifier.fillMaxWidth()
        )

        if (configuredPromo.isNotBlank() && configuredPromoPct > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = promoInput,
                    onValueChange = { promoInput = it.uppercase().take(20); promoFeedback = null },
                    label = { Text("Promo Code (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("checkout_promo_input")
                )
                OutlinedButton(
                    onClick = {
                        when {
                            !promoInput.trim().equals(configuredPromo, ignoreCase = true) -> {
                                appliedPromo = false
                                promoFeedback = "Invalid promo code."
                            }
                            subtotal < configuredPromoMin -> {
                                appliedPromo = false
                                promoFeedback = "Minimum order ${formatPkr(configuredPromoMin)} required for $configuredPromo."
                            }
                            else -> {
                                appliedPromo = true
                                promoFeedback = "Applied $configuredPromo ($configuredPromoPct% OFF)!"
                            }
                        }
                    },
                    border = BorderStroke(1.dp, CorianderGreen),
                    modifier = Modifier.testTag("checkout_apply_promo_btn")
                ) {
                    Text(if (appliedPromo) "Applied" else "Apply", color = CorianderGreen)
                }
            }
            if (promoFeedback != null) {
                Text(
                    text = promoFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (appliedPromo) CorianderGreen else CrimsonEmber
                )
            }
        }

        if (maxRedeemable > 0L) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Redeem Loyalty Points ($availablePoints avail., max $maxRedeemPct%)",
                            style = MaterialTheme.typography.titleSmall,
                            color = SmokedAmber
                        )
                        Text(
                            text = "-${formatPkr(loyaltyDiscountPkr)}",
                            style = MonoPriceStyle,
                            color = CorianderGreen
                        )
                    }
                    Slider(
                        value = redeemSlider,
                        onValueChange = { redeemSlider = it },
                        valueRange = 0f..maxRedeemable.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = SmokedAmber, activeTrackColor = SmokedAmber)
                    )
                    Text(
                        text = "Using $redeemedPoints pts (1 pt = ${formatPkr(pointValuePkr)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider(color = EmberBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Subtotal", style = MaterialTheme.typography.bodyMedium)
            Text(formatPkr(subtotal), style = MonoPriceStyle)
        }
        if (extraDiscountPkr > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(extraDiscountLabel.ifBlank { "Discount" }, style = MaterialTheme.typography.bodyMedium, color = CorianderGreen)
                Text("-${formatPkr(extraDiscountPkr)}", style = MonoPriceStyle, color = CorianderGreen)
            }
        }
        if (loyaltyDiscountPkr > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Loyalty Discount", style = MaterialTheme.typography.bodyMedium, color = CorianderGreen)
                Text("-${formatPkr(loyaltyDiscountPkr)}", style = MonoPriceStyle, color = CorianderGreen)
            }
        }
        if (billing.deliveryFeePkr > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Delivery Charges", style = MaterialTheme.typography.bodyMedium)
                Text("+${formatPkr(billing.deliveryFeePkr)}", style = MonoPriceStyle)
            }
        } else if (!isTableDineIn && config?.deliveryFeeEnabled == true && (config.deliveryFeePkr > 0L) && (config.freeDeliveryThresholdPkr > 0L)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Delivery Charges (Free over ${formatPkr(config.freeDeliveryThresholdPkr)})", style = MaterialTheme.typography.bodySmall, color = CorianderGreen)
                Text("FREE", style = MaterialTheme.typography.labelMedium, color = CorianderGreen, fontWeight = FontWeight.Bold)
            }
        }
        if (billing.serviceChargePkr > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Service Charges (${billing.serviceChargePercent}%)", style = MaterialTheme.typography.bodyMedium)
                Text("+${formatPkr(billing.serviceChargePkr)}", style = MonoPriceStyle)
            }
        }
        if (billing.taxPkr > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${billing.taxLabel.ifBlank { "Tax" }} (${billing.taxPercent}%)", style = MaterialTheme.typography.bodyMedium)
                Text("+${formatPkr(billing.taxPkr)}", style = MonoPriceStyle)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (isTableDineIn) Icons.Filled.TableRestaurant else Icons.Filled.Payments,
                    contentDescription = if (isTableDineIn) "Pay at Counter / Table" else "Cash on Delivery",
                    tint = if (isTableDineIn) CorianderGreen else SmokedAmber
                )
                Text(
                    text = if (isTableDineIn) "Pay at Counter / Table" else "Payable Cash on Delivery",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(formatPkr(totalPkr), style = MonoPriceStyle, color = if (isTableDineIn) CorianderGreen else SmokedAmber)
        }

        val deliveryWindow = evaluateDeliveryAvailability(config)

        if (!storeOpen) {
            Text(
                text = "Restaurant is currently closed for new orders.",
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonEmber
            )
        } else if (!isTableDineIn && !deliveryWindow.allowed) {
            Text(
                text = deliveryWindow.reason,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = CrimsonEmber
            )
        } else if (!meetsMinOrder) {
            Text(
                text = "Minimum order amount is ${formatPkr(minOrderPkr)}. Add ${formatPkr(minOrderPkr - subtotal)} more.",
                style = MaterialTheme.typography.bodySmall,
                color = CrimsonEmber
            )
        }

        if (isTableDineIn) {
            AnimatedPrimaryButton(
                onClick = {
                    val tbl = activeTableLabel
                    if (tbl.isNullOrBlank()) {
                        onOpenTablePicker()
                    } else {
                        onPlaceTableOrder(
                            tbl,
                            name,
                            phone,
                            redeemedPoints,
                            extraDiscountPkr,
                            extraDiscountLabel,
                            if (appliedPromo) configuredPromo else "",
                            billing,
                            notes
                        )
                    }
                },
                enabled = !isBusy && storeOpen && tableQrEnabled && meetsMinOrder,
                pulse = !isBusy && storeOpen && tableQrEnabled && meetsMinOrder && !activeTableLabel.isNullOrBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_table_order_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CharcoalDeep, strokeWidth = 2.dp)
                } else if (!tableQrEnabled) {
                    Text("Table QR Ordering Temporarily Paused", fontWeight = FontWeight.Bold)
                } else if (activeTableLabel.isNullOrBlank()) {
                    Text("Select Your Table (1–25) to Order", fontWeight = FontWeight.Bold)
                } else {
                    Text("Send to Kitchen ($activeTableLabel) · ${formatPkr(totalPkr)}", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            val canPlaceCod = !isBusy && storeOpen && codEnabled && deliveryWindow.allowed && meetsMinOrder && !isFetchingLocation && capturedLocation != null && phone.trim().length >= 7 && address.trim().length >= 4
            AnimatedPrimaryButton(
                onClick = {
                    capturedLocation?.let { loc ->
                        onPlaceOrder(
                            name,
                            phone,
                            address,
                            loc,
                            redeemedPoints,
                            extraDiscountPkr,
                            extraDiscountLabel,
                            if (appliedPromo) configuredPromo else "",
                            billing,
                            notes
                        )
                    }
                },
                enabled = canPlaceCod,
                pulse = canPlaceCod,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_cod_order_btn"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CharcoalDeep, strokeWidth = 2.dp)
                } else if (!codEnabled) {
                    Text("COD Delivery Temporarily Paused", fontWeight = FontWeight.Bold)
                } else if (!deliveryWindow.allowed) {
                    Text("Delivery Hours: ${deliveryWindow.windowLabel}", fontWeight = FontWeight.Bold)
                } else if (capturedLocation == null) {
                    Text("Attach Current Location to Place Order", fontWeight = FontWeight.Bold)
                } else {
                    Text("Confirm COD Order · ${formatPkr(totalPkr)}", fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

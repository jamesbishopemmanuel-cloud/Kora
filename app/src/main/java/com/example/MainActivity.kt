package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.SessionStorage
import com.example.data.remote.KoraApiClientProvider
import com.example.data.remote.SupabaseAuthClient
import com.example.data.remote.SupabaseStorageClient
import com.example.data.repository.KoraRepository
import com.example.ui.KoraViewModel
import com.example.ui.screens.*
import com.example.ui.theme.KoraTheme
import com.example.ui.theme.KoraWhite
import kotlinx.coroutines.launch

private data class NavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val primaryTabs = listOf(
    NavTabItem("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
    NavTabItem("studio", "Studio", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    NavTabItem("library", "Library", Icons.Filled.LibraryBooks, Icons.Outlined.LibraryBooks),
    NavTabItem("affiliates", "Affiliates", Icons.Filled.Campaign, Icons.Outlined.Campaign),
    NavTabItem("account", "Account", Icons.Filled.Person, Icons.Outlined.Person),
)

class MainActivity : ComponentActivity() {
    private var viewModelRef: KoraViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val sessionStorage = SessionStorage(applicationContext)
        val supabaseAuth = SupabaseAuthClient()
        val clientProvider = KoraApiClientProvider(sessionStorage, supabaseAuth)
        val supabaseStorage = SupabaseStorageClient()
        val repository = KoraRepository(clientProvider, sessionStorage, supabaseAuth, supabaseStorage)

        setContent {
            KoraTheme {
                val vm: KoraViewModel = viewModel(
                    factory = KoraViewModel.Factory(repository, sessionStorage)
                )
                LaunchedEffect(vm) {
                    viewModelRef = vm
                    intent?.data?.let { vm.handleDeepLink(it) }
                }
                KoraAppRoot(viewModel = vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { viewModelRef?.handleDeepLink(it) }
    }
}

@Composable
fun KoraAppRoot(viewModel: KoraViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.pendingNavigationTarget) {
        val target = uiState.pendingNavigationTarget ?: return@LaunchedEffect
        navController.navigate(target) { launchSingleTop = true }
        viewModel.consumePendingNavigation()
    }

    val topLevelRoutes = remember { primaryTabs.map { it.route }.toSet() }
    val showPrimaryNav = currentRoute in topLevelRoutes

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 840.dp
        val isMediumOrExpanded = maxWidth >= 600.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = showPrimaryNav && isMediumOrExpanded,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(260.dp)) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Kavora Workspace",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    primaryTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationDrawerItem(
                            selected = selected,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(tab.route) {
                                    popUpTo("explore") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        )
                    }
                }
            },
        ) {
            Scaffold(
                containerColor = KoraWhite,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (showPrimaryNav && !isMediumOrExpanded) {
                        NavigationBar(containerColor = KoraWhite) {
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo("explore") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (showPrimaryNav && isMediumOrExpanded) {
                        NavigationRail(containerColor = KoraWhite) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "Open sidebar")
                            }
                            primaryTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo("explore") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "explore",
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        composable("explore") {
                            LandingAndExploreScreen(
                                uiState = uiState,
                                isExpandedWidth = isExpandedWidth,
                                onOpenAuth = { mode -> navController.navigate("auth/${mode.name}") },
                                onOpenProduct = { product ->
                                    viewModel.openProductDetail(product.id)
                                    navController.navigate("product/${product.id}")
                                },
                                onOpenStorefront = { username ->
                                    viewModel.openStorefront(username)
                                    navController.navigate("store/$username")
                                },
                                onOpenStudio = {
                                    navController.navigate("studio") { launchSingleTop = true }
                                },
                                onRefreshMarketplace = { viewModel.refreshMarketplace() },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable("studio") {
                            CreatorDashboardScreen(
                                uiState = uiState,
                                isExpandedWidth = isExpandedWidth,
                                onCreateProduct = { navController.navigate("product_editor") },
                                onEditProduct = { prod -> navController.navigate("product_editor?productId=${prod.id}") },
                                onOpenCourseBuilder = { prod ->
                                    viewModel.openProductDetail(prod.id)
                                    navController.navigate("course_builder/${prod.id}")
                                },
                                onToggleProductStatus = { viewModel.toggleProductStatus(it) },
                                onDeleteProduct = { viewModel.deleteProduct(it) },
                                onOpenStorefront = { username ->
                                    viewModel.openStorefront(username)
                                    navController.navigate("store/$username")
                                },
                                onRequestPayout = { amt, curr, bank -> viewModel.requestPayout("creator", amt, curr, bank) },
                                onCreateCoupon = { c, t, v, curr, max -> viewModel.createCoupon(c, t, v, curr, max) },
                                onToggleCoupon = { id, act -> viewModel.toggleCoupon(id, act) },
                                onSendCartReminder = { viewModel.sendAbandonedCartReminder(it) },
                                onCreateCampaign = { t, s, b -> viewModel.createCampaign(t, s, b) },
                                onSaveProfile = { fullName, storeName, storeDesc, bank, acct, acctName, avatarUri ->
                                    viewModel.updateMyProfile(fullName, storeName, storeDesc, bank, acct, acctName, avatarUri, context.contentResolver)
                                },
                                onSwitchToCreator = { viewModel.switchRoleToCreator() },
                                onMarkNotificationRead = { viewModel.markNotificationRead(it) },
                                onRefresh = { uiState.currentProfile?.id?.let { viewModel.loadCreatorWorkspace(it) } },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable("library") {
                            LibraryAndLearningScreen(
                                uiState = uiState,
                                onOpenAuth = { navController.navigate("auth/LOGIN") },
                                onOpenCourse = { course -> viewModel.openProductDetail(course.id) },
                                onToggleLesson = { lId, done, cId -> viewModel.toggleLessonComplete(lId, done, cId) },
                                onDownloadAsset = { pId, onUrl -> viewModel.fetchProtectedDownload(pId, onUrl) },
                                onCancelSubscription = { viewModel.cancelSubscription(it) },
                                onRequestRefund = { oId, reason -> viewModel.requestRefund(oId, reason) },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable("affiliates") {
                            AffiliateScreen(
                                uiState = uiState,
                                onOpenAuth = { navController.navigate("auth/LOGIN") },
                                onRegisterAffiliate = { code, bank, acct -> viewModel.registerAsAffiliate(code, bank, acct) },
                                onRequestPayout = { amt, curr, bank -> viewModel.requestPayout("affiliate", amt, curr, bank) },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable("account") {
                            AccountAndAdminScreen(
                                uiState = uiState,
                                onOpenAuth = { navController.navigate("auth/LOGIN") },
                                onOpenStudio = { navController.navigate("studio") { launchSingleTop = true } },
                                onOpenLibrary = { navController.navigate("library") { launchSingleTop = true } },
                                onOpenAffiliates = { navController.navigate("affiliates") { launchSingleTop = true } },
                                onOpenStorefront = { username ->
                                    viewModel.openStorefront(username)
                                    navController.navigate("store/$username")
                                },
                                onSaveAccountProfile = { name, store, description ->
                                    viewModel.updateAccountProfile(name, store, description)
                                },
                                onRecoverPassword = { viewModel.recoverPassword(it) },
                                onResendVerification = { viewModel.resendVerification(it) },
                                onMarkNotificationRead = { viewModel.markNotificationRead(it) },
                                onRefreshAccount = { viewModel.bootstrap() },
                                onLogout = { viewModel.logout() },
                                onRefreshAdmin = { viewModel.loadAdminWorkspace() },
                                onToggleCreatorVerified = { viewModel.adminToggleCreatorVerified(it) },
                                onToggleUserSuspended = { viewModel.adminToggleUserSuspended(it) },
                                onModerateProduct = { prod, status -> viewModel.adminModerateProduct(prod, status) },
                                onUpdateAffiliateStatus = { id, status -> viewModel.adminUpdateAffiliateStatus(id, status) },
                                onUpdatePayoutStatus = { id, status -> viewModel.adminUpdatePayoutStatus(id, status) },
                                onUpdateRefundStatus = { id, status -> viewModel.adminUpdateRefundStatus(id, status) },
                                onSavePlatformSettings = { fee, pay, curr -> viewModel.adminSavePlatformSettings(fee, pay, curr) },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable(
                            route = "auth/{mode}",
                            arguments = listOf(navArgument("mode") { type = NavType.StringType }),
                        ) { entry ->
                            val modeName = entry.arguments?.getString("mode") ?: AuthMode.LOGIN.name
                            val mode = runCatching { AuthMode.valueOf(modeName) }.getOrDefault(AuthMode.LOGIN)
                            AuthScreen(
                                uiState = uiState,
                                initialMode = mode,
                                onBack = { navController.popBackStack() },
                                onSignIn = { email, pass ->
                                    viewModel.signIn(email, pass) {
                                        navController.popBackStack()
                                    }
                                },
                                onSignUp = { email, pass, fullName, username, role, storeName ->
                                    viewModel.signUp(email, pass, fullName, username, role, storeName) { needsVerif ->
                                        if (!needsVerif) navController.popBackStack()
                                    }
                                },
                                onRecoverPassword = { viewModel.recoverPassword(it) },
                                onResendVerification = { viewModel.resendVerification(it) },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable(
                            route = "store/{username}",
                            arguments = listOf(navArgument("username") { type = NavType.StringType }),
                        ) { entry ->
                            val username = entry.arguments?.getString("username").orEmpty()
                            LaunchedEffect(username) {
                                if (uiState.storefrontCreator?.username != username) {
                                    viewModel.openStorefront(username)
                                }
                            }
                            StorefrontScreen(
                                uiState = uiState,
                                username = username,
                                onBack = { navController.popBackStack() },
                                onSelectProduct = { prod ->
                                    viewModel.openProductDetail(prod.id)
                                    navController.navigate("product/${prod.id}")
                                },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable(
                            route = "product/{productId}",
                            arguments = listOf(navArgument("productId") { type = NavType.StringType }),
                        ) { entry ->
                            val productId = entry.arguments?.getString("productId").orEmpty()
                            LaunchedEffect(productId) {
                                if (uiState.selectedProduct?.id != productId) {
                                    viewModel.openProductDetail(productId)
                                }
                            }
                            ProductDetailScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onBuyNow = { prod ->
                                    viewModel.startCheckout(prod)
                                    navController.navigate("checkout")
                                },
                                onOpenStorefront = { username ->
                                    viewModel.openStorefront(username)
                                    navController.navigate("store/$username")
                                },
                                onSubmitReview = { id, rating, comment -> viewModel.submitReview(id, rating, comment) },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable("checkout") {
                            CheckoutScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onUpdateFields = { n, e, p, c, up -> viewModel.updateCheckoutFields(n, e, p, c, up) },
                                onApplyCoupon = { viewModel.applyCouponCode() },
                                onPayWithPaystack = { launchUrl -> viewModel.initiatePaystackCheckout(launchUrl) },
                                onVerifyPayment = { viewModel.verifyActivePayment() },
                                onAbandonCheckout = { viewModel.logAbandonedCheckoutIfApplicable() },
                                onOpenAuth = { navController.navigate("auth/LOGIN") },
                                onOpenLibrary = {
                                    navController.navigate("library") {
                                        popUpTo("explore") { saveState = true }
                                        launchSingleTop = true
                                    }
                                },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable(
                            route = "product_editor?productId={productId}",
                            arguments = listOf(
                                navArgument("productId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            ),
                        ) { entry ->
                            val pId = entry.arguments?.getString("productId")
                            val editing = pId?.let { id -> uiState.creatorProducts.firstOrNull { it.id == id } }
                            ProductEditorScreen(
                                uiState = uiState,
                                editingProduct = editing,
                                onBack = { navController.popBackStack() },
                                onSave = { eId, title, desc, tagline, pType, cat, price, cmp, curr, affEn, affPct, bill, eDate, eVenue, upsell, status, cUri, cMime, aUri, aName, aMime ->
                                    viewModel.saveProduct(
                                        eId, title, desc, tagline, pType, cat, price, cmp, curr, affEn, affPct, bill, eDate, eVenue, upsell, status,
                                        cUri, cMime, aUri, aName, aMime, context.contentResolver
                                    ) {
                                        navController.popBackStack()
                                    }
                                },
                                onDismissMessage = { viewModel.clearMessages() },
                            )
                        }

                        composable(
                            route = "course_builder/{productId}",
                            arguments = listOf(navArgument("productId") { type = NavType.StringType }),
                        ) { entry ->
                            val pId = entry.arguments?.getString("productId").orEmpty()
                            val prod = uiState.creatorProducts.firstOrNull { it.id == pId }
                            if (prod != null) {
                                CourseBuilderScreen(
                                    uiState = uiState,
                                    product = prod,
                                    onBack = { navController.popBackStack() },
                                    onAddModule = { id, title -> viewModel.addCourseModule(id, title) },
                                    onAddLesson = { id, modId, title, video, content, dur, prev ->
                                        viewModel.addCourseLesson(id, modId, title, video, content, dur, prev)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

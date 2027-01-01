package org.stuvvion.commerce.app.ui

import androidx.compose.runtime.produceState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.AppContainer
import org.stuvvion.commerce.app.auth.SessionState
import org.stuvvion.commerce.app.auth.SessionUser

enum class Section(val label: String, val icon: ImageVector, val ownerOnly: Boolean = false) {
    Overview("Resumen", AppIcons.Overview), Counter("Caja", AppIcons.Counter), Orders("Pedidos", AppIcons.Orders), Products("Productos", AppIcons.Products),
    Customers("Clientes", AppIcons.Customers), Payments("Pagos", AppIcons.Payments),
    Integrations("Integraciones", AppIcons.Integrations, ownerOnly = true),
    Shipping("Envíos", AppIcons.Shipping), Discounts("Descuentos", AppIcons.Discounts), GiftCards("Tarjetas regalo", AppIcons.GiftCards), Stores("Tiendas", AppIcons.Stores),
    Observability("Observabilidad", AppIcons.Observability, ownerOnly = true)
}

/** En móvil caben cuatro accesos directos; el resto va en "Más". */
private const val PRIMARY_SECTIONS = 4

private fun sectionsFor(user: SessionUser) = Section.entries.filter { user.canWrite || !it.ownerOnly }

/** Punto de entrada común de Android, iOS, escritorio y web. */
@Composable
fun App(container: AppContainer) = CommerceTheme {
    val state by container.session.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { container.session.restore() }
    when (val s = state) {
        SessionState.Unknown -> Box(Modifier.fillMaxSize().background(Brand.Canvas), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is SessionState.SignedIn -> Shell(container, s.user)
        else -> LoginScreen(container, (s as? SessionState.SignedOut)?.message, s == SessionState.SigningIn)
    }
}

@Composable
fun LoginScreen(container: AppContainer, message: String?, busy: Boolean) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize().background(Brand.Canvas).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        val narrow = maxWidth < 480.dp
        Panel(Modifier.then(if (narrow) Modifier.fillMaxWidth().padding(16.dp) else Modifier.width(420.dp))) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("StuvCommerce", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Inicia sesión con tu cuenta de STUVVION", color = Brand.Muted)
                OutlinedTextField(email, { email = it }, label = { Text("Correo") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(password, { password = it }, label = { Text("Contraseña") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                message?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) }
                Button(onClick = { scope.launch { container.session.signIn(email, password) } }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(46.dp)) {
                    Text(if (busy) "Entrando…" else "Entrar")
                }
            }
        }
    }
}

@Composable
fun Shell(container: AppContainer, user: SessionUser) {
    var section by remember { mutableStateOf(Section.Overview) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(user.organizationId) { container.orders.refresh(); container.stores.refresh(); container.products.refresh()
        container.customers.refresh(); container.payments.refresh(); container.categories.refresh()
        container.shipping.refresh(); container.discounts.refresh(); container.storeKeys.refresh(); container.giftCards.refresh()
        if (user.canWrite) { container.payments.loadAccount(); container.integrations.refresh() }
    }
    val stores by container.stores.state.collectAsStateWithLifecycle()
    val currency = stores.items.firstOrNull()?.defaultCurrency ?: "USD"
    val scroll = rememberScrollState()
    LaunchedEffect(section) { scroll.scrollTo(0) }
    val sections = sectionsFor(user)
    val team by produceState("STUVVION", user.organizationId) { container.api.team().getOrNull()?.organizationName?.let { value = it } }
    val moreSections = sections.drop(PRIMARY_SECTIONS)
    val snackbar = remember { SnackbarHostState() }
    Notices(container, snackbar)

    BoxWithConstraints(Modifier.fillMaxSize().background(Brand.Canvas)) {
        val wc = widthClass(maxWidth)
        val compact = wc == WidthClass.Compact
        // En un iPad vertical las tablas no caben sin cortar textos.
        val cards = maxWidth < 960.dp
        val content: @Composable (Modifier) -> Unit = { m ->
            Box(m.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(if (compact) 16.dp else 28.dp).widthIn(max = 1400.dp)) {
                    when (section) {
                        Section.Overview -> OverviewScreen(container.orders, container.stores, container.sales, user.canWrite, cards)
                        Section.Counter -> PosScreen(container.pos, compact) { container.orders.refresh() }
                        Section.GiftCards -> GiftCardsScreen(container.giftCards, currency, user.canWrite, cards)
                        Section.Orders -> OrdersScreen(container.orders, user.canWrite, cards)
                        Section.Products -> ProductsScreen(container.products, container.categories, currency, user.canWrite, cards) { scroll.scrollTo(0) }
                        Section.Customers -> CustomersScreen(container.customers, currency, user.canWrite, cards)
                        Section.Payments -> PaymentsScreen(container.payments, user.canWrite, cards)
                        Section.Integrations -> IntegrationsScreen(container.integrations, cards)
                        Section.Shipping -> ShippingScreen(container.shipping, currency, user.canWrite, cards)
                        Section.Discounts -> DiscountsScreen(container.discounts, currency, user.canWrite, cards)
                        Section.Stores -> StoresScreen(container.stores, container.storeKeys, container.mail, container.invoicing, user.canWrite, cards)
                        Section.Observability -> ObservabilityScreen(container.observability, cards)
                    }
                    Spacer(Modifier.height(24.dp))
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        }
        when (wc) {
            WidthClass.Compact -> Scaffold(
                topBar = { CompactTopBar(user) { scope.launch { container.session.signOut() } } },
                bottomBar = {
                    NavigationBar(containerColor = Color.White) {
                        sections.take(PRIMARY_SECTIONS).forEach { s -> NavigationBarItem(s == section, { section = s }, icon = { Icon(s.icon, null) }, label = { Text(s.label, maxLines = 1) }) }
                        var more by remember { mutableStateOf(false) }
                        NavigationBarItem(section in moreSections, { more = true }, label = { Text("Más") }, icon = {
                            Icon(AppIcons.More, null)
                            DropdownMenu(more, { more = false }) {
                                moreSections.forEach { s -> DropdownMenuItem({ Text(s.label) }, onClick = { section = s; more = false }) }
                            }
                        })
                    }
                },
                containerColor = Brand.Canvas,
            ) { pad -> content(Modifier.padding(pad)) }
            WidthClass.Medium -> Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                NavigationRail(containerColor = Brand.Sidebar, contentColor = Brand.SidebarText) {
                    Spacer(Modifier.height(12.dp)); Avatar(user.email ?: "S", 36.dp); Spacer(Modifier.height(12.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { sections.forEach { s ->
                        NavigationRailItem(s == section, { section = s }, icon = { Icon(s.icon, null, tint = Color.White) }, label = { Text(s.label, color = Brand.SidebarText) },
                            colors = NavigationRailItemDefaults.colors(indicatorColor = Brand.SidebarSelected))
                    } }
                    TextButton(onClick = { scope.launch { container.session.signOut() } }) { Text("Salir", color = Brand.SidebarText) }
                }
                content(Modifier.weight(1f))
            }
            WidthClass.Expanded -> Row(Modifier.fillMaxSize().safeDrawingPadding()) {
                Sidebar(sections, section, { section = it }, user, team) { scope.launch { container.session.signOut() } }
                content(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Sidebar(sections: List<Section>, current: Section, select: (Section) -> Unit, user: SessionUser, team: String, signOut: () -> Unit) {
    Column(Modifier.fillMaxHeight().width(248.dp).background(Brand.Sidebar).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TeamHeader(team, Modifier.padding(bottom = 12.dp), color = Color.White)
        sections.forEach { s ->
            val selected = s == current
            Row(
                Modifier.fillMaxWidth().background(if (selected) Brand.SidebarSelected else Color.Transparent, RoundedCornerShape(8.dp)).clickable { select(s) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(s.icon, null, Modifier.size(20.dp), tint = if (selected) Color.White else Brand.SidebarText)
                Text(s.label, color = if (selected) Color.White else Brand.SidebarText, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = Brand.SidebarSelected)
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(user.email ?: "S")
            Column(Modifier.weight(1f)) {
                Text(user.email ?: "Cuenta", color = Color.White, fontSize = 13.sp, maxLines = 1)
                Text(if (user.canWrite) "Propietario" else "Miembro (solo lectura)", color = Brand.SidebarText, fontSize = 12.sp)
            }
        }
        TextButton(onClick = signOut) { Text("Cerrar sesión", color = Brand.SidebarText) }
    }
}

@Composable
private fun CompactTopBar(user: SessionUser, signOut: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Brand.Sidebar).statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("StuvCommerce", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = signOut) { Text("Salir", color = Brand.SidebarText) }
        Avatar(user.email ?: "S", 30.dp)
    }
}

/** Mensajes de confirmación de las escrituras en un único SnackbarHost. */
@Composable
private fun Notices(container: AppContainer, host: SnackbarHostState) {
    listOf(container.stores, container.storeKeys, container.orders, container.products, container.categories, container.customers, container.payments, container.shipping, container.discounts, container.giftCards).forEach { model ->
        val state by model.state.collectAsStateWithLifecycle()
        LaunchedEffect(state.notice) { state.notice?.let { host.showSnackbar(it); model.dismissNotice() } }
    }
}

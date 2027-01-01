package org.stuvvion.commerce.app

import org.stuvvion.commerce.app.state.PosModel
import org.stuvvion.commerce.app.state.GiftCardsModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.auth.TokenStore
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.core.platformHttpClient
import org.stuvvion.commerce.app.state.SalesModel
import org.stuvvion.commerce.app.state.CategoriesModel
import org.stuvvion.commerce.app.state.CustomersModel
import org.stuvvion.commerce.app.state.DiscountsModel
import org.stuvvion.commerce.app.state.ObservabilityModel
import org.stuvvion.commerce.app.state.OrdersModel
import org.stuvvion.commerce.app.state.IntegrationsModel
import org.stuvvion.commerce.app.state.PaymentsModel
import org.stuvvion.commerce.app.state.ProductsModel
import org.stuvvion.commerce.app.state.ShippingModel
import org.stuvvion.commerce.app.state.InvoicingModel
import org.stuvvion.commerce.app.state.MailModel
import org.stuvvion.commerce.app.state.StoreKeysModel
import org.stuvvion.commerce.app.state.StoresModel

/** Ensamblado manual (sin framework de DI): una instancia por proceso de la app. */
class AppContainer(
    val config: AppConfig,
    tokenStore: TokenStore = InMemoryTokenStore(),
    http: HttpClient = platformHttpClient(),
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    val session = SessionManager(config, http, tokenStore)
    val api = CommerceApi(config, http, session)
    val stores = StoresModel(api, scope)
    val products = ProductsModel(api, scope)
    val categories = CategoriesModel(api, scope)
    val shipping = ShippingModel(api, scope)
    val discounts = DiscountsModel(api, scope)
    val storeKeys = StoreKeysModel(api, scope)
    val mail = MailModel(api)
    val invoicing = InvoicingModel(api)
    val orders = OrdersModel(api, scope)
    val sales = SalesModel(api)
    val customers = CustomersModel(api, scope)
    val payments = PaymentsModel(api, scope)
    val integrations = IntegrationsModel(api, scope)
    val observability = ObservabilityModel(api, scope)
    val giftCards = GiftCardsModel(api, scope)
    val pos = PosModel(api)
}

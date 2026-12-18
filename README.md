# StuvCommerce App

Aplicación del comerciante de **StuvCommerce** en **Kotlin Multiplatform + Compose Multiplatform**: una sola base de código y una sola interfaz para **Android, iOS, escritorio (macOS/Windows/Linux) y web (Wasm)**.

## Qué hace hoy
- Inicio de sesión con la cuenta de cliente de STUVVION (Management, `POST /api/v1/tenant/auth/login`), refresco automático del token y cierre de sesión.
- Resumen: ventas confirmadas, ticket promedio, pedidos, tiendas activas y productos publicados (calculado de los últimos 100 pedidos).
- Pedidos: listado y búsqueda.
- Productos: listado, búsqueda, alta y publicar/ocultar.
- Tiendas (multi-store): listado, alta y activar/desactivar.
- Permisos: las escrituras solo se ofrecen al rol `OWNER`; la autorización real la decide siempre el backend.

## Diseño responsive
Un único juego de breakpoints (`WidthClass`) para todas las plataformas:

| Ancho | Navegación | Listas |
|---|---|---|
| < 600 dp (móvil) | Barra inferior | Tarjetas |
| 600–1199 dp (tableta) | Riel lateral oscuro | Tabla |
| ≥ 1200 dp (escritorio/web) | Barra lateral oscura con etiquetas | Tabla |

Superficies sólidas de alto contraste (sin efecto glass), al estilo de las vistas de lista de Freshworks.

## Estructura
| Módulo | Contenido |
|---|---|
| `sharedLogic` | Configuración, sesión (`SessionManager`), cliente HTTP (Ktor), `CommerceApi` (espejo de `stuvcommerce/docs/api/openapi.json`), modelos de estado y pruebas |
| `sharedUI` | Tema, componentes y pantallas en Compose |
| `androidApp` | Actividad Android; sabores `dev` y `prod` |
| `iosApp` | Envoltorio SwiftUI; proyecto generado con XcodeGen (`iosApp/project.yml`) |
| `desktopApp` | Ventana de escritorio (JVM) |
| `webApp` | Aplicación web Wasm |

## Configuración por ambiente (solo URLs públicas; nunca secretos en el repo)
| Plataforma | Cómo |
|---|---|
| Android | `-Pstuvcommerce.prod.managementUrl=… -Pstuvcommerce.prod.commerceUrl=…` |
| iOS | `STUVCOMMERCE_MANAGEMENT_URL` / `STUVCOMMERCE_COMMERCE_URL` en `project.yml` o un `.xcconfig` |
| Escritorio | Variables de entorno con los mismos nombres |
| Web | `<meta name="stuvcommerce:management-url">` y `stuvcommerce:commerce-url` en `index.html` |

## Ejecutar
```bash
./gradlew :sharedLogic:jvmTest                      # pruebas
./gradlew :desktopApp:run                           # escritorio
./gradlew :webApp:wasmJsBrowserDevelopmentRun       # web
./gradlew :androidApp:installDevDebug               # Android (emulador)
cd iosApp && xcodegen && open iosApp.xcodeproj      # iOS
```

## Requisitos del backend
- StuvCommerce con CORS (`CORS_ALLOWED_ORIGINS`) para el origen de la web, **solo si** la web se sirve desde otro dominio. Hoy CORS en StuvCommerce está configurado solo para `/store/**`: la web necesita además CORS en `/api/v1/admin/**` o servirse detrás del mismo dominio vía Nginx.
- Management debe emitir para el comerciante el JWT con `org_id` y `role` que StuvCommerce acepta (issuer de cliente).

## Pendiente
- Almacenamiento seguro de tokens por plataforma (Keystore / Keychain / sesión del navegador). Hoy la sesión vive en memoria y se pide iniciar sesión al reabrir la app.
- Detalle de pedido y de producto, edición de stock, claves de tienda, variantes, categorías y precios por tienda (según avance el backend).
- Búsqueda y paginación en servidor (el API aún no expone filtros).

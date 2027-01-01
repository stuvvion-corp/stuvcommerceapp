# StuvCommerce App

Aplicación del comerciante de **StuvCommerce** en **Kotlin Multiplatform + Compose Multiplatform**: una sola base de código y una sola interfaz para **Android, iOS, escritorio (macOS/Windows/Linux) y web (Wasm)**.

## Qué hace hoy
- Inicio de sesión con la cuenta de cliente de STUVVION (Management, `POST /api/v1/tenant/auth/login`), refresco automático del token y cierre de sesión.
- Resumen: ventas confirmadas, ticket promedio, pedidos, pedidos por enviar y tiendas activas (calculado de los últimos 100 pedidos).
- Pedidos: listado, búsqueda, detalle con desglose y dirección, envío con transportista y guía, entrega y reembolso completo.
- Productos: buscador, filtro por estado, alta y edición completa (fotos por dirección https, hasta 3 opciones y 100 variantes, precio anterior, categorías y datos para buscadores), publicar/ocultar y existencias por variante.
- Categorías en árbol.
- Envíos: formas de envío por país y ciudad, precio, gratis desde un importe y plazo.
- Descuentos: códigos de porcentaje, importe fijo o envío gratis, con mínimo, límite de usos y fechas.
- Clientes: listado, búsqueda, ficha con direcciones y pedidos, edición y borrado de datos personales.
- Pagos: listado, resolución de cobros sin confirmar y conexión de la cuenta de Nuvei del comercio (la clave de servidor solo se escribe).
- Tiendas (multi-store): listado, alta y activar/desactivar. Claves de tienda para conectar un sitio web o StuvGraph; la clave se muestra una sola vez y queda unida a una tienda. Correos de los pedidos: a quién se avisa y con qué nombre. Factura electrónica: activarla, punto de emisión e IVA; el estado aparece en cada pedido.
- Observabilidad (solo `OWNER`): lo que necesita atención, compras completadas y fallidas con su motivo, pagos, avisos de Nuvei y registro de peticiones.
- Permisos: las escrituras solo se ofrecen al rol `OWNER`; la autorización real la decide siempre el backend.

## Diseño responsive
Un único juego de breakpoints (`WidthClass`) para todas las plataformas:

| Ancho | Navegación | Listas |
|---|---|---|
| < 600 dp (móvil) | Barra inferior | Tarjetas |
| 600–1199 dp (tableta) | Riel lateral oscuro | Tarjetas hasta 960 dp; tabla desde ahí |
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
| Android | Sabores `dev` y `prod`; se cambian con `-Pstuvcommerce.prod.managementUrl=… -Pstuvcommerce.prod.commerceUrl=…` |
| iPhone y iPad | `iosApp/project.yml`: *Debug* usa servicios locales y *Release*, producción |
| Mac y Windows | `-Pstuvcommerce.env=dev\|prod`; quedan fijadas en el instalador |
| Web | `<meta name="stuvcommerce:management-url">` y `stuvcommerce:commerce-url` en `index.html` |

## Ejecutar
```bash
./gradlew :sharedLogic:jvmTest                      # pruebas
./gradlew :desktopApp:run                           # escritorio
./gradlew :webApp:wasmJsBrowserDevelopmentRun       # web
./gradlew :androidApp:installDevDebug               # Android (emulador)
cd iosApp && xcodegen && open iosApp.xcodeproj      # iOS
```

## iPhone, iPad, Mac y Windows
- **iPhone y iPad:** pon el ID de tu equipo de Apple Developer en `DEVELOPMENT_TEAM` (`iosApp/project.yml`), genera el proyecto con `xcodegen` y ejecútalo en Xcode. En Mac con Apple silicon también se instala como app de iPad.
- **Mac:** `./gradlew :desktopApp:packageDmg -Pstuvcommerce.env=prod` (solo en macOS).
- **Windows:** `./gradlew :desktopApp:packageMsi -Pstuvcommerce.env=prod` (solo en Windows). Se instala por usuario, sin permisos de administrador.
- También se crean en GitHub: Actions, `installers`, *Run workflow*. Salen sin firmar: Windows y macOS mostrarán un aviso hasta que se agreguen los certificados.

La sesión se guarda cifrada: Keychain en iPhone y iPad, Keystore en Android, y un archivo cifrado con clave del Llavero (Mac) o del Administrador de credenciales (Windows).

## Web en producción
Se sirve en `commerce.<dominio>` con el `Dockerfile` de este repo (direcciones de producción por defecto). Una etiqueta `vX.Y.Z` la publica; ver `servidor-app/STUVCOMMERCE-WEB-DESPLIEGUE.md` en `stuvvion-infra`.

## Requisitos del backend
- StuvCommerce con CORS (`CORS_ALLOWED_ORIGINS`) para el origen de la web, **solo si** la web se sirve desde otro dominio. Cubre `/store/**` y `/api/**`.
- Management debe emitir para el comerciante el JWT con `org_id` y `role` que StuvCommerce acepta (issuer de cliente).

## Pendiente
- Web: la sesión vive en memoria y se pide de nuevo al recargar la página.
- Subir fotos desde el dispositivo (hoy se pega su dirección) y elegir la foto de cada variante. En la web, una foto solo se ve si su servidor permite CORS; si no, salen las iniciales.
- Precios y publicación por tienda, impuestos por producto y reembolsos parciales (según avance el backend).
- Pedidos: la lista y su búsqueda cubren los últimos 100.

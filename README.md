# Catálogo Loyverse — app Android

App nativa (Kotlin + Jetpack Compose) que reemplaza al Excel **ConexionLoyverseClaude.xlsm**: misma lógica de cálculo, mismas acciones con Loyverse y el diseño de la versión web (blanco, gris cálido y azul).

## Qué hace

| Excel original | En la app |
|---|---|
| Cabecera C2:G6 + I3 (número de fila), botones ▲▼ | **Ficha** con navegación ◀ N.º ▶, insertar y borrar fila |
| Macro **TODOS** (guardar, costo anterior/actual, código interno, fecha, precio validado) | **Guardar y siguiente** (misma validación; vuelve al inicio de la página) |
| COSTO + GN% y COSTO + IVA (ROUNDUP) | Igual, con el GN activo e IVA configurables |
| DEFINICIÓN, DEFINICIÓN COMPLETA, CodificarNumero, referencia M1 | Igual (se corrigió el 5 que desaparecía en CodificarNumero) |
| Buscar por código / por nombre | Búsqueda única: 4 dígitos = código interno, 5+ = código de barras, texto = nombre; con **cámara** |
| Variantes (columna AE por número de fila) | Variantes guardadas por **código interno / grupo**: insertar o borrar filas no las rompe |
| Botones VERIFICAR, AÑADIR, ACTUALIZAR, BORRAR, INVENTARIO | Mismas llamadas a la API de Loyverse v1.0 y mismos mensajes |
| ActualizarDatosWeb (consultas web) | «Actualizar estados»: marca qué productos existen en Loyverse |
| Etiqueta 25 mm doble a la Sunmi por ADB (macro CELDAM2) | Un solo botón **Imprimir etiqueta** que pregunta (o recuerda) el método: **Sunmi interna**, **USB (ESC/POS)**, **ADB / Sunmi Print Bridge** (mismo Intent `image_b64` que el Excel) o **impresión de Android**. Configuración → Impresión: papel (40–112 mm), resolución, tamaño de etiqueta, por fila, filas, separaciones, margen, avance, giro de alternas y la compensación del Excel (recorte 1,5 mm + estirar a 384 px) |
| Hoja LABELS (6 etiquetas + precio vertical + QR) | «Hoja de 6» por la impresión de Android (exige precio validado) |
| Hoja «Unidades» (listas) | **Configuración** editable: GN %, IVA, ponderaciones, categorías (dígito + UUID), tallas, disciplinas, unidades, códigos SIN |
| — | Diseñador de etiqueta (mover, redimensionar, añadir elementos, plantillas y reglas de visibilidad) |
| — | Base de datos interna (SQLite), **exportar/importar CSV**, borrado de uno o varios productos con confirmación |
| — | **Comprar / cotizar**: pestaña lateral en la ficha con nombre, modelo y cantidad |
| — | **Cotización**: logo (SVG), nombre y dirección, cliente, fecha, tabla (N.º, código, nombre + modelo, cantidad, P. unitario, subtotal, total) y leyendas de pago, validez y factura; añadir por código o con la cámara; **imprimir**, **compartir PDF** o **ticket Sunmi** |
| — | **Lista de compras**: nombre, modelo y cantidad; «Añadir todo lo que está bajo el mínimo» (lee existencias de Loyverse); copiar, compartir, imprimir, PDF o ticket Sunmi |
| — | Compras y cotización se guardan por **código interno** (si cambias o borras filas, siguen bien) |
| — | **Traer de Loyverse**: completa los campos vacíos de la ficha según el código interno |
| — | Al **guardar** un producto ya subido, queda como «Cambios sin subir» y ofrece **actualizarlo en Loyverse** |
| — | Buscador por pestaña: Ficha abre (o deja elegir), Catálogo marca, Cotización y Compras añaden |
| — | Compras «bajo el mínimo» por **categoría** (solo consulta esas existencias) con mínimo y cantidad objetivo |
| — | Modo claro/oscuro, **fuente** (Jost, Inter, Roboto, condensada, serif, monoespaciada) y **tamaño del texto**, desde el botón «Aa» o Configuración → Apariencia |

**¿Por qué Kotlin y no Rust?** Los cálculos son operaciones simples que tardan microsegundos; Rust no aceleraría nada visible y obligaría a compilar una capa nativa (NDK + JNI) más difícil de mantener. La app usa SQLite nativo sin librerías extra, `HttpURLConnection` para Loyverse, R8 para reducir el tamaño y solo 3 dependencias fuera de AndroidX.

## Compilar y firmar con GitHub (sin instalar nada)

1. Crea un repositorio **privado** en GitHub y sube todo el contenido de esta carpeta (incluida la carpeta oculta `.github`).
2. **Crea tu clave de firma** una sola vez (necesitas Java; viene con Android Studio):
   ```bash
   keytool -genkeypair -v -keystore catalogo.jks -alias catalogo -keyalg RSA -keysize 2048 -validity 10000
   ```
   Guarda el archivo `catalogo.jks` y las contraseñas en un lugar seguro: **sin ellos no podrás actualizar la app más adelante**. No lo subas al repositorio.
3. Convierte la clave a texto:
   - Linux/macOS: `base64 -w0 catalogo.jks > catalogo.txt` (en macOS: `base64 -i catalogo.jks -o catalogo.txt`)
   - Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("catalogo.jks")) | Out-File catalogo.txt`
4. En GitHub: **Settings → Secrets and variables → Actions → New repository secret** y crea:
   - `KEYSTORE_BASE64` → el contenido de `catalogo.txt`
   - `KEYSTORE_PASSWORD` → contraseña del almacén
   - `KEY_ALIAS` → `catalogo`
   - `KEY_PASSWORD` → contraseña de la clave
5. Ve a **Actions → Compilar y firmar APK → Run workflow**. Al terminar, descarga el APK desde **Artifacts** (`CatalogoLoyverse-apk`).
6. Para publicar una versión con su APK adjunto: crea una etiqueta `v1.0.0` (Releases → Draft a new release).

El flujo ejecuta primero las **pruebas de cálculo** (`app/src/test/.../CoreTest.kt`), que comparan los precios, la referencia `3SIN3539`, los códigos internos, la búsqueda y las variantes por código con los valores del Excel. Si algo no coincide, la compilación se detiene.

Sin los secretos, el APK igual se genera, firmado con la clave de depuración (sirve para probar, no para publicar).

## Primer uso

1. Abre **Configuración → Conexión Loyverse**, pega un **token nuevo** (el del Excel quedó escrito dentro del archivo: revócalo en Loyverse) y pulsa **Probar conexión**; copia el ID de tu tienda.
2. **Configuración → Listas**: «Importar unidades» (Códigos_Unidades_Medida.xlsx) e «Importar códigos SIN» (Códigos_Productos_SIN.xlsx). La app ya no trae estas listas de fábrica.
3. **Configuración → Datos y CSV → Importar CSV** carga el catálogo («CSV de prueba» muestra el formato). Si dos filas tienen el mismo SKU, la importación deja vacío el segundo para que la app genere uno nuevo al guardarlo.
4. En **Empresa** elige el logo, el nombre y la dirección (aparecen arriba al centro).

## Estructura

```
app/src/main/java/com/catalogo/loyverse/
  core/       cálculos del Excel, plantillas de etiqueta, CSV (Kotlin puro, con pruebas)
  data/       base de datos SQLite y configuración
  loyverse/   cliente de la API (réplica de las macros VBA)
  print/      etiqueta, PDF de cotización y compras, ticket Sunmi, impresión de Android
  ui/         pantallas Compose (Ficha, Catálogo, Cotización, Compras, Configuración, diseñador)
```

Requisitos: Android 7.0 (API 24) o superior. Pensada para equipos con y sin Google Play (el lector de códigos usa ZXing, no Google).


## Cambios de la versión 3

- **SKU** en lugar de «código interno» y sin números de fila. Cada categoría tiene su **rango de SKU** (por ejemplo 0000–1999 para balones), editable en Configuración → Loyverse y categorías.
- Base de datos v3 (se migra sola, sin perder datos): **historial de precios** con fecha, GN e IVA de cada cambio; **fecha de registro** y de modificación; **existencia** leída de Loyverse; unidad de venta en la cotización.
- Ficha: se cambia **deslizando** a los lados; botones **Nueva** y **Eliminar** (con confirmación); avisa si hay **cambios sin guardar**.
- Catálogo: filtros por categoría, existencia, fecha de modificación, precio, variantes, estado y validación; orden alfabético, por precio, fecha, SKU o existencia; **arrastrar** filas para el orden manual; **editar en la tabla** (✎, con confirmación); **subir por lotes** a Loyverse.
- Cotización: **GN propio (mínimo 15 %)** y **ponderación** activable, columnas **SKU** y **Unidad** (pieza, par, docena…). No cambian los precios del catálogo.
- Compras: columna **barras del fabricante**.
- Menú superior con sublistas por sección; buscador único arriba para todas las pantallas; botón «Comprar / cotizar» arriba a la derecha.

## Cambios de la versión 4

- Todos los botones miden lo mismo; las ventanas se deslizan cuando no caben (apaisado) y sus botones van lado a lado del mismo tamaño.
- Cotización: botón discreto «GN … %» con menú (GN mínimo 15 % y ponderación), filas de dos líneas en teléfono vertical, selector − + compacto, «Código» en la hoja impresa.
- Compras: casilla «Precios por mayor» (precio editable con confirmación; marca «Cambios sin subir»), subtotal y total que no se imprimen ni copian.
- Copias con fecha de cada lista de compras y cotización impresa, copiada, compartida o guardada (botón «Copias guardadas»).
- Ficha: «Enviar × QR» (escanear o generar el QR con solo los datos escritos), casilla de presentación y precio por mayor, historial al final de la segunda columna en apaisado.
- Menú superior: un toque abre la sublista, dos toques van a la sección; versión de la app y registro de acciones de depuración (solo en la sesión).
- Loyverse: varias conexiones (cuentas) con varias tiendas, cada tienda con sus categorías; categorías plegadas.
- Empresa: «Icono en azul» crea un acceso directo con el logo en azul PlayStation.
- Catálogo: barra compacta en apaisado; el asa ≡ arrastra al instante y la pulsación larga solo selecciona.

## Cambios de la versión 5

- Compras: con «Precios por mayor» se muestra solo el costo por mayor (sin GN, ponderación ni IVA) y los subtotales y el total se calculan con ese precio. «Copiar / compartir» en un solo botón; «Imprimir» siempre abajo a la derecha.
- Cotización: «Copiar / compartir» (texto) en un solo botón; «Imprimir» abajo a la derecha; la hoja, el texto copiado o compartido, el ticket y las copias guardadas dicen «CÓDIGO» (en el resto de la app sigue siendo SKU).
- Copias guardadas al final de compras y cotización, con filtro por rango de fechas (hoy, 7 días, 30 días, todo o desde/hasta).
- Configuración → Datos y CSV: «Importar Excel (formato original)» (.xlsx / .xlsm) reemplaza a «Cargar el catálogo del Excel original»; «Exportar para el SIN» genera el catálogo con el formato de plantillaCatalogo.csv sin cabecera.
- Configuración → Listas: códigos SIN y **unidades de medida SIN** importables desde «Códigos_Productos_SIN.xlsx» y «Códigos_Unidades_Medida.xlsx».
- Apariencia: **densidad de la interfaz** (muy compacta, compacta, normal y amplia).
- Menú superior: llega hasta el borde inferior de la pantalla y se desliza.

## Cambios de la versión 6

- Configuración → Listas: un solo panel **Unidades** (descripción completa y código del SIN) con «Importar unidades» y la fecha de la última actualización; se quitó «Unidades de medida SIN». **Códigos SIN** con su propio «Importar códigos SIN» y fecha de actualización. Sin listas de fábrica: las anteriores se borran si nunca se cambiaron.
- Datos y CSV: «Exportar CSV», «Importar CSV», «Vaciar catálogo» y «CSV de prueba» lado a lado; se quitaron «Importar Excel (formato original)» y el botón de importar códigos SIN.
- «Exportar CSV» (también desde el menú Catálogo) pregunta: completo o con formato SIN.
- Ficha: «Vaciar campos» pregunta si hay datos escritos; la unidad se elige de la lista de Unidades y muestra su código.

# Copiar AQ — aplicación auxiliar Android

Aplicación mínima para recibir texto mediante el enlace `aquacopy://copy?text=...`,
copiarlo al portapapeles de Android y cerrarse inmediatamente.

## Requisitos
- Android 6.0 o superior (minSdk 23).
- No requiere Internet ni permisos de almacenamiento.

## Crear el APK mediante GitHub Actions
1. Crea un repositorio nuevo en GitHub, por ejemplo `CopiarAQ`.
2. Sube el contenido completo de este proyecto a la rama `main`.
3. Abre la pestaña **Actions** del repositorio.
4. Espera a que termine **Construir APK Copiar AQ**.
5. En el resultado de la ejecución, descarga el artefacto `Copiar-AQ-debug-apk`.
6. Descomprime el ZIP descargado. Dentro estará `app-debug.apk`.
7. Instala el APK en el teléfono y acepta la instalación desde esa fuente si Android lo solicita.

## Probar manualmente
Después de instalar, abre en el teléfono este enlace:
`aquacopy://copy?text=66110874`

Debe copiar `66110874`, mostrar una confirmación breve y cerrarse.

## Configuración en AppSheet
Crea una acción:
- For a record of this table: la tabla que contiene `[Articulo]`
- Do this: **External: go to a website**
- Target:

```appsheet
CONCATENATE(
  "aquacopy://copy?text=",
  ENCODEURL([Articulo])
)
```

- Position: **Inline**
- Icono: el que prefieras (por ejemplo, copiar).

## Notas
- El identificador de la aplicación es `bo.aquarella.copiar`.
- El esquema de enlace es `aquacopy`.
- Esta es una compilación de depuración para pruebas. No está firmada como versión de distribución.
- Android puede mostrar su propio aviso de portapapeles. La aplicación no puede suprimir ese aviso del sistema.
- La apertura de esquemas personalizados desde AppSheet depende de que Android permita resolver el enlace a esta aplicación. Hay que probarlo en el dispositivo real.

- Versión con firma permanente

## Módulo Consulta de Stock (rama `consulta-stock`)

Se añadió una pantalla interna para consultar el stock desde el sitio oficial de Aquarella:

1. Desde la pantalla de Plantillas, pulsa **Consultar stock Aquarella**.
2. Inicia sesión en el formulario oficial dentro de Copiar AQ.
3. Pulsa **Ir a stock**.
4. Introduce el código del artículo y pulsa el botón **Consultar** de la página.
5. Pulsa **Leer tabla** en la barra superior de Copiar AQ para mostrar el contenido de `gvStock`.
6. Desde el diálogo puedes copiar el resultado.

La pantalla utiliza el `WebView` y las cookies persistentes de Android para mantener la sesión. No guarda el usuario ni la contraseña. La consulta sigue ejecutándose mediante el formulario oficial de Aquarella (incluido su postback ASP.NET UpdatePanel); Copiar AQ solo lee la tabla ya actualizada.

El workflow de GitHub Actions ahora también se activa con cambios en `consulta-stock`. Esta entrega es el código fuente integrado; debe compilarse desde GitHub Actions y probarse con una cuenta real antes de considerarlo terminado.


## Imágenes de artículos en Leer data

Al abrir el resultado de **Leer data**, Copiar AQ intenta cargar la imagen del artículo desde el repositorio público `aquarellasucre/AQ2026`, carpeta `JPG`, usando el código del artículo y la extensión `.jpeg`. La imagen se muestra proporcionalmente encima del selector de vistas. Si no existe o no hay conexión, permanece oculta y los resultados de stock siguen funcionando normalmente. Las imágenes se descargan en tiempo de ejecución y no se incorporan a la APK.

## Reconocimiento dinámico de tallas y cierre del resultado

La lectura de stock identifica dinámicamente las columnas de tallas sin limitar los encabezados a números o prefijos de letras específicos. Primero excluye columnas descriptivas conocidas y analiza sus valores. Cuando Aquarella proporciona una fila `TOTALES`, intenta validar cada columna candidata comparando la suma de las tiendas con el total de esa columna; si al menos una columna se valida, utiliza las columnas validadas. Si no hay fila de totales o no se valida ninguna columna, mantiene el reconocimiento dinámico por valores para evitar bloquear la lectura. El popup incluye un botón circular de cierre con acabado moderno, rojo cálido, borde sutil y efecto táctil.

## Mejoras de sesión y menú de Consulta Stock

- La pantalla principal ya no muestra los botones **Inicio** y **Consulta** por separado.
- Un menú lateral izquierdo se abre con el botón ☰ o deslizando desde el borde izquierdo.
- El menú incluye **Inicio de Aquarella**, **Consulta Stock** y **Credenciales**.
- Cuando la sesión de Aquarella expira y el WebView llega a `LoginForm.aspx`, aparece un formulario nativo con usuario y contraseña.
- Las credenciales se pueden guardar cifradas con AndroidX Security / Android Keystore; el formulario las precarga en próximos inicios.
- Desde el menú **Credenciales** se pueden actualizar o eliminar las credenciales guardadas.
- Al enviar el formulario, Copiar AQ intenta completar el formulario web de Aquarella y activar su botón de acceso. Si no identifica los campos, informa al usuario para completar el login en la página oficial.

**Pruebas recomendadas en el teléfono:** (1) abrir Consulta Stock con sesión vigente; (2) probar con sesión caducada; (3) guardar credenciales y verificar que se precarguen en la siguiente ocasión; (4) probar credenciales incorrectas y corregirlas; (5) abrir Inicio y Consulta desde el menú lateral; (6) comprobar el gesto de deslizar desde la izquierda.

La compilación de este ZIP no se ha ejecutado localmente en este entorno, por lo que se debe verificar mediante Android Studio o GitHub Actions antes de instalar.


### Ajustes de prueba posteriores
- El menú lateral ya no tiene botón visible en la pantalla principal; se abre deslizando desde el borde izquierdo.
- Tras un login exitoso, la app intenta abrir/preparar directamente el formulario Consulta Stock y evita exigir que el usuario navegue manualmente a «Consulta».


## Dos espacios independientes de Aquarella (noviembre 2026)

- **Consulta Stock** conserva su WebView especializado y su automatización de consulta/lectura de resultados.
- **Crear Pedido** abre `https://aq.coreva.com.bo/aquarella/Aquarella/Logistica/panelOrdersCustomer.aspx` en un segundo WebView.
- **Navegar en Aquarella** vuelve al segundo WebView sin recargar la página actual.
- Ambos WebView permanecen creados durante la sesión de la Activity; cambiar de módulo solo alterna su visibilidad y conserva el historial de cada uno.
- Ambos utilizan el `CookieManager` de Android WebView, por lo que comparten las cookies de sesión de Aquarella. La persistencia/validez real de la sesión depende del servidor.
- El botón de menú no aparece en la pantalla principal: se conserva el acceso lateral mediante el gesto desde el borde izquierdo.
- El botón Atrás navega por el historial del WebView que está visible.

### Pruebas recomendadas

1. Abrir Consulta Stock y realizar una consulta; cambiar a Crear Pedido y comprobar que carga el módulo de pedidos.
2. Navegar a otra sección desde el segundo WebView; volver a Consulta Stock y comprobar que la consulta sigue en su página.
3. Volver a Crear Pedido y comprobar que conserva la sección visitada.
4. Iniciar sesión desde cualquiera de los dos módulos y verificar que el otro reconoce la sesión compartida.
5. Cerrar/expirar la sesión y probar el formulario de credenciales desde ambos módulos.
6. Usar Atrás en cada módulo y comprobar que retrocede en el historial correspondiente.

**Nota de compilación:** este entorno no dispone de Gradle/Android SDK; el proyecto debe compilarse mediante el flujo Android Studio o GitHub Actions antes de instalar el APK.


## Ajuste visual adicional
- Se eliminó el encabezado fijo «Consulta Stock» de la pantalla principal para liberar espacio vertical.

## Descarga de liquidaciones PDF desde Crear Pedido

Se agregó el botón **Descargar Liquidación PDF** sobre el WebView de Crear Pedido / navegación libre. Al pulsarlo, el código busca el reporte `reportLiquidation.aspx` en el documento actual y frames, obtiene el número `NoLiq`, prepara el postback de exportación PDF del visor `crvLiquidation`, y devuelve el archivo a Android mediante una interfaz JavaScript. En Android 10+ lo guarda en `Descargas/Copiar AQ`; en versiones anteriores lo guarda en la carpeta Downloads privada de la aplicación.

Pruebas manuales pendientes: abrir una liquidación con el icono imprimir, pulsar el botón, confirmar el PDF en Descargas, y comprobar el caso en que no hay un reporte abierto (debe mostrar un aviso). La compilación no se ejecutó en este entorno.


## Módulo Registro de Pedidos (pruebas Google Sheets)

Se añadió una pantalla independiente accesible desde Plantillas de mensajes mediante **Registrar Pedido (pruebas)**. La primera versión registra solamente la cabecera en `Pedidos_OH` enviando `registrarPedido` al Apps Script de pruebas; todavía no incluye artículos ni escribe en `Pedidos_ODs`. Campos: Cliente (obligatorio), TipoVenta (Contado/Crédito/Cotización), Descripción y UsuarioRegistro (opcionales). Al guardar, la APK muestra el `PedidoID` devuelto y permite comenzar otro registro.

Para compilar desde GitHub Actions, configurar el secreto del repositorio `COPIAR_AQ_PEDIDOS_TOKEN` con el mismo token definido en el Apps Script de registro. El workflow lo inyecta como variable de entorno y Gradle lo coloca en BuildConfig. La URL del Apps Script de pruebas está definida en `RegistroPedidoActivity`.

La integración aún debe probarse en un teléfono: validar compilación, conexión, respuesta del Apps Script y aparición de la fila en `Pedidos_OH`.

## Registro de pedidos: agregar artículos (fase 2)

La pantalla Registro de Pedido ahora permite, después de crear la cabecera, abrir `Agregar artículos` y guardar cada línea en `Pedidos_ODs`. El catálogo todavía no está conectado; los artículos se ingresan manualmente para probar la estructura y los cálculos.

En esta fase, `Descuento` se interpreta como **monto total en Bs descontado de esa línea**, no porcentaje. `Subtotal = Cantidad × Precio - Descuento`. Cada línea se guarda inmediatamente en Google Sheets y Apps Script recalcula el total de la cabecera en `Pedidos_OH[Total]`.

Antes de compilar esta versión, actualizar el código del Apps Script con el archivo `RegistroPedidos.gs` que acompaña el ZIP, sustituir `API_TOKEN` por el token secreto actual y publicar una nueva versión de la implementación web. Luego compilar la APK en GitHub Actions.


## Fase 3 — Selección interactiva de stock desde pedido

- La búsqueda del catálogo y la selección del artículo conservan su funcionamiento.
- En `DetallePedidoActivity`, **Consultar stock y seleccionar** abre `ConsultaStockActivity` en modo pedido con el artículo precargado. La consulta se inicia automáticamente cuando el formulario está listo (si la sesión requiere iniciar sesión, después de autenticar).
- El resumen de **Disponibilidad** mantiene su diseño actual: ciudades en filas y tallas en columnas, con la existencia debajo de cada talla. En modo pedido, tocar una cantidad disponible agrega una unidad; mantener presionado reduce la selección. No se puede seleccionar más que la existencia de esa celda.
- **Agregar selección** devuelve las tallas y cantidades agrupadas por ciudad. La pantalla de detalle permite revisar la selección y guardarla.
- Apps Script agrega una fila individual por unidad, con Cantidad=1, POD-ID independiente y el nuevo campo **Tipo de pedido** en columna J: `Pedido Local` para Sucre, y `Pedido - Nacional - [Ciudad]` para La Paz, Cochabamba, Santa Cruz o Tarija.
- El descuento total ingresado se distribuye entre las unidades seleccionadas (con ajuste de centavos en la última unidad).

**Para probar:** sustituye el Apps Script de prueba por `RegistroPedidos_Fase3_SeleccionStock_v1.4.gs`, mantén el token correcto y actualiza la implementación Web App existente a una nueva versión. Luego compila desde GitHub Actions. La compilación Android y la prueba en el teléfono aún están pendientes; este entorno no tiene Gradle/Android SDK.


### Ajuste de formulario de selección de tallas (responsive)

- La vista de disponibilidad ya no usa desplazamiento horizontal: la tabla se adapta al ancho del diálogo.
- El ancho de las columnas de tallas se calcula en función de la cantidad de tallas detectadas y del ancho disponible.
- La columna tienda se compacta cuando el artículo tiene muchas tallas.
- Se compactaron las filas y la instrucción de selección para dar prioridad al formulario.
- La imagen del artículo tiene altura adaptable y se reduce/oculta si el espacio vertical debe priorizar la tabla.
- Los tamaños de texto de talla y stock se ajustan en columnas estrechas; se mantiene la selección por toque y quitar por pulsación larga.
- La compilación y prueba física de esta revisión están pendientes.

### Revisión previa a guardar selección (Fase 3 — v4)

- Al pulsar **Agregar selección al pedido**, ahora se muestra una revisión antes de enviar los datos a Google Sheets.
- La revisión agrupa por ciudad y talla e incluye cantidad, precio unitario, descuento asignado al grupo y subtotal.
- En la parte inferior muestra importe, descuento total y total neto de la selección.
- El descuento se reparte por unidad en centavos, con el residuo asignado a la última unidad, siguiendo el mismo criterio que el guardado.
- El usuario puede **Volver a revisar** o **Confirmar y guardar**. No se envía nada al Apps Script hasta confirmar.
- La pantalla de selección de stock y el resumen compacto de tallas no se modifican en esta mejora.

## Cambios de interfaz – v6 (21/11/2026)
- Campo de código de artículo con marco redondeado y botón integrado **Pegar**, que inserta el texto del portapapeles en el campo al tocarlo.
- Selector de tipo de venta en tres botones redondeados: Contado, Crédito y Cotización.
- Cotización queda seleccionada por defecto; solo una opción puede estar activa y la selección se restablece a Cotización al limpiar el formulario.

## Módulo Tareas — pendientes atrasadas y ajuste visual

La pantalla **Tareas de hoy** ahora muestra también las tareas sin completar de fechas anteriores. Las tareas atrasadas se distinguen con un aviso de color ámbar que indica los días de atraso y conserva visible la fecha original de programación. Las tareas futuras no aparecen en la lista diaria; las tareas completadas de días anteriores permanecen guardadas, pero no se muestran en la vista para evitar acumulación.

Editar una tarea atrasada conserva su fecha original, por lo que no se reinicia artificialmente el contador de atraso. Al marcarla como completada, se quita de la lista de pendientes atrasados.

La pantalla usa tema claro, fondo de trabajo suave, tarjetas compactas y barra de estado blanca con iconos oscuros, respetando el área segura del sistema Android.


## Módulo Imágenes PDF (offline)

Se añadió `ExtractorPdfActivity`, accesible desde Plantillas de mensajes mediante **Extraer imágenes de PDF (offline)**. Selecciona un PDF del almacenamiento usando el selector de Android; el archivo se procesa localmente con PDFBox-Android. Se buscan imágenes XObject en los recursos de páginas y formularios, se deduplican por contenido y se muestran con casilla de selección.

- **Guardar PNG**: exporta la imagen decodificada con transparencia cuando la fuente la conserva. No es una copia byte-a-byte del stream original del PDF.
- **Guardar JPG · fondo blanco**: aplana transparencia sobre blanco y exporta JPEG con calidad 100.
- Destino: `Pictures/CopiarAQ PDF` (visible en Galería/archivos).
- El PDF y los temporales permanecen en la caché local de la app. No hay transmisión ni uso de Internet en este módulo.

Limitación inicial: los PDF que dibujan productos mediante vectores, recortes de página o imágenes no incrustadas como XObject no se detectan en este MVP; el siguiente paso sería incorporar renderizado de páginas y recorte manual/inteligente.


## Motor PDF MuPDF (integración inicial)

El módulo Extractor PDF incorpora MuPDF 1.28.5 (`com.artifex.mupdf:fitz`) para renderizar páginas y extraer texto, procesado localmente en Android. La extracción de imágenes XObject continúa temporalmente con PDFBox mientras se valida la extracción nativa de bytes y máscaras en MuPDF.

**Licencia:** MuPDF se distribuye bajo AGPL-3.0 o licencia comercial de Artifex. Si se distribuye Copiar AQ bajo la licencia AGPL, deben publicarse las fuentes completas de la aplicación y cumplir sus condiciones; para una distribución propietaria se requiere licencia comercial.

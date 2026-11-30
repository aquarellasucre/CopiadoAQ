package bo.aquarella.copiar

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream

/** Extractor PDF offline: búsqueda de texto, imágenes por página y guardado personalizado. */
class ExtractorPdfActivity : Activity() {

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val PICK_PDF = 8101

    private lateinit var root: LinearLayout
    private lateinit var panelLista: LinearLayout
    private lateinit var panelContenido: LinearLayout
    private lateinit var estado: TextView
    private lateinit var progreso: ProgressBar
    private lateinit var btnTodas: CheckBox
    private lateinit var btnGuardarPng: Button
    private lateinit var btnGuardarJpg: Button
    private lateinit var inputBuscar: EditText
    private lateinit var panelResultados: LinearLayout
    private lateinit var previewPagina: ImageView
    private lateinit var previewImagen: ImageView
    private lateinit var textoPreviewPagina: TextView
    private lateinit var textoPreviewImagen: TextView

    private var bitmapPaginaPreview: Bitmap? = null
    private var registros = mutableListOf<ImagenPdf>()
    private var paginasTexto = mutableListOf<ResultadoTexto>()
    private var paginaFiltro: Int? = null
    private var nombrePdf = "documento"
    private var carpetaTrabajo: File? = null

    data class ImagenPdf(
        val archivo: File,
        val preview: File,
        val extensionFlujo: String,
        val mimeFlujo: String,
        val metadatos: String,
        val numero: Int,
        val ancho: Int,
        val alto: Int,
        val paginas: MutableSet<Int>,
        val tieneSoftMask: Boolean
    )

    data class ResultadoTexto(
        val pagina: Int,
        val fragmento: String
    )

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PDFBoxResourceLoader.init(applicationContext)
        construirVista()
    }

    private fun construirVista() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            setBackgroundColor(Color.rgb(250, 250, 250))
        }

        // Respetar las barras del sistema.
        val paddingLeft = root.paddingLeft
        val paddingTop = root.paddingTop
        val paddingRight = root.paddingRight
        val paddingBottom = root.paddingBottom

        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(
                paddingLeft + insets.systemWindowInsetLeft,
                paddingTop + insets.systemWindowInsetTop,
                paddingRight + insets.systemWindowInsetRight,
                paddingBottom + insets.systemWindowInsetBottom
            )
            insets
        }

        window.statusBarColor = Color.rgb(250, 250, 250)
        window.navigationBarColor = Color.rgb(250, 250, 250)

        if (android.os.Build.VERSION.SDK_INT >= 23) {
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        if (android.os.Build.VERSION.SDK_INT >= 26) {
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                        View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }

        root.addView(TextView(this).apply {
            text = "Buscar y extraer imágenes PDF"
            textSize = 21f
            setTextColor(Color.rgb(25, 25, 25))
            setTypeface(null, android.graphics.Typeface.BOLD)
        })

        root.addView(TextView(this).apply {
            text = "Todo se procesa localmente. Busca por código o descripción, elige la página y la imagen."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(4), 0, dp(8))
        })

        root.addView(Button(this).apply {
            text = "Seleccionar PDF del dispositivo"
            isAllCaps = false
            setOnClickListener { elegirPdf() }
        })

        val filaBusqueda = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        inputBuscar = EditText(this).apply {
            hint = "Código o descripción (ej. 66110874)"
            setSingleLine(true)
            textSize = 15f
        }

        filaBusqueda.addView(
            inputBuscar,
            LinearLayout.LayoutParams(0, dp(52), 1f)
        )

        filaBusqueda.addView(Button(this).apply {
            text = "Pegar"
            isAllCaps = false
            setOnClickListener { pegarPortapapeles() }
        }, LinearLayout.LayoutParams(dp(76), dp(48)))

        root.addView(filaBusqueda)

        root.addView(Button(this).apply {
            text = "Buscar texto en el PDF"
            isAllCaps = false
            setOnClickListener { buscarTexto() }
        })

        panelResultados = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        root.addView(panelResultados)

        estado = TextView(this).apply {
            text = "Selecciona un PDF para empezar."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(7), 0, dp(4))
        }

        root.addView(estado)

        progreso = ProgressBar(this).apply {
            visibility = View.GONE
        }

        root.addView(progreso)

        btnTodas = CheckBox(this).apply {
            text = "Seleccionar todas las imágenes mostradas"
            visibility = View.GONE

            setOnCheckedChangeListener { _, checked ->
                registrosVisibles().forEach {
                    (itemView(it) as? CheckBox)?.isChecked = checked
                }
            }
        }

        root.addView(btnTodas)

        panelLista = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        panelContenido = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }

        previewPagina = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.rgb(238, 238, 238))
            visibility = View.GONE
            contentDescription = "Vista previa de la página PDF"
        }

        textoPreviewPagina = TextView(this).apply {
            text = "Página completa · pellizca para ampliar · toca para recorrer imágenes"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(6), 0, dp(3))
            visibility = View.GONE
        }

        previewImagen = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
        }

        textoPreviewImagen = TextView(this).apply {
            text = "Vista previa de la imagen seleccionada · pellizca para ampliar"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(8), 0, dp(3))
            visibility = View.GONE
        }

        previewImagen.visibility = View.GONE

        configurarZoom(previewPagina) {
            // La página solo controla zoom.
        }

        configurarZoom(previewImagen) {
        }

        panelContenido.addView(textoPreviewPagina)

        panelContenido.addView(
            previewPagina,
            LinearLayout.LayoutParams(-1, dp(340))
        )

        panelContenido.addView(textoPreviewImagen)

        panelContenido.addView(
            previewImagen,
            LinearLayout.LayoutParams(-1, dp(300))
        )

        panelContenido.addView(TextView(this).apply {
            text = "Imágenes de esta página · selecciona una sola imagen"
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(8), 0, dp(4))
        })

        panelContenido.addView(panelLista)

        val scroll = ScrollView(this).apply {
            isFillViewport = false
        }

        scroll.addView(
            panelContenido,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        btnGuardarPng = Button(this).apply {
            text = "Guardar archivo original extraído"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { dialogoGuardar(false) }
        }

        btnGuardarJpg = Button(this).apply {
            text = "Guardar seleccionadas · JPEG fondo blanco"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { dialogoGuardar(true) }
        }

        root.addView(btnGuardarPng)
        root.addView(btnGuardarJpg)

        setContentView(root)
        root.requestApplyInsets()
    }

    private fun pegarPortapapeles() {
        val clipboard =
            getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        val clip = clipboard.primaryClip

        val text =
            if (clipboard.hasPrimaryClip() && clip != null && clip.itemCount > 0)
                clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
            else ""

        if (text.isBlank()) {
            Toast.makeText(
                this,
                "El portapapeles está vacío",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        inputBuscar.setText(text.trim())
        inputBuscar.setSelection(inputBuscar.text.length)
    }

    private fun configurarZoom(view: ImageView, onTap: () -> Unit) {
        var zoom = 1f
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var lastY = 0f
        var moved = false

        val detector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    zoom = (zoom * detector.scaleFactor).coerceIn(1f, 5f)

                    view.scaleX = zoom
                    view.scaleY = zoom

                    if (zoom == 1f) {
                        view.translationX = 0f
                        view.translationY = 0f
                    }

                    return true
                }
            }
        )

        view.setOnTouchListener { v, event ->
            detector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    lastX = event.rawX
                    lastY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!detector.isInProgress && zoom > 1f) {
                        val dx = event.rawX - lastX
                        val dy = event.rawY - lastY

                        view.translationX += dx
                        view.translationY += dy

                        if (
                            kotlin.math.abs(event.x - downX) +
                            kotlin.math.abs(event.y - downY) > dp(5)
                        ) {
                            moved = true
                        }
                    }

                    lastX = event.rawX
                    lastY = event.rawY
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved && !detector.isInProgress) {
                        v.performClick()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> true
                else -> true
            }
        }

        view.setOnClickListener { onTap() }
    }

    private fun seleccionarSiguienteImagenDesdePagina() {
        val list = registrosVisibles()
        if (list.isEmpty()) return

        val current = previewImagen.tag as? Int

        val next = if (current == null) {
            list.first()
        } else {
            list[
                list.indexOfFirst { it.numero == current }
                    .let { if (it < 0) 0 else (it + 1) % list.size }
            ]
        }

        mostrarPreviewImagen(next)

        Toast.makeText(
            this,
            "Imagen ${next.numero} seleccionada · revisa las miniaturas",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun elegirPdf() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf"))
        }

        startActivityForResult(intent, PICK_PDF)
    }

    @Deprecated("SAF callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (
            requestCode != PICK_PDF ||
            resultCode != RESULT_OK ||
            data?.data == null
        ) return

        val uri = data.data!!

        try {
            contentResolver.takePersistableUriPermission(
                uri,
                data.flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
            )
        } catch (_: Exception) {
        }

        procesarPdf(uri)
    }

    private fun procesarPdf(uri: Uri) {
        progreso.visibility = View.VISIBLE
        botones(false)

        panelLista.removeAllViews()
        panelResultados.removeAllViews()
        registros.clear()
        paginasTexto.clear()
        paginaFiltro = null

        estado.text = "Analizando PDF y extrayendo imágenes…"

        activityScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val meta = contentResolver.query(
                        uri,
                        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )

                    val display = meta?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: "documento.pdf"

                    nombrePdf = display
                        .substringBeforeLast('.', display)
                        .replace(Regex("[^A-Za-z0-9_-]"), "_")
                        .take(50)
                        .ifBlank { "PDF" }

                    val work = File(
                        cacheDir,
                        "pdf_extract_${System.currentTimeMillis()}"
                    ).apply {
                        mkdirs()
                    }

                    carpetaTrabajo = work

                    val source = File(work, "source.pdf")

                    contentResolver.openInputStream(uri)?.use { input ->
                        source.outputStream().use {
                            input.copyTo(it)
                        }
                    } ?: throw Exception("No se pudo abrir el PDF")

                    val images = mutableListOf<ImagenPdf>()
                    val seenForms = HashSet<Int>()
                    val seenHashes = HashMap<String, ImagenPdf>()

                    PDDocument.load(source).use { doc ->
                        for (p in 0 until doc.numberOfPages) {
                            val res = doc.getPage(p).resources ?: continue

                            scanResources(
                                res,
                                p + 1,
                                images,
                                work,
                                seenForms,
                                seenHashes
                            )
                        }
                    }

                    images
                } catch (e: Exception) {
                    e
                }
            }

            progreso.visibility = View.GONE

            if (result is Exception) {
                estado.text = "Error al procesar el archivo."

                AlertDialog.Builder(this@ExtractorPdfActivity)
                    .setTitle("No se pudo analizar el PDF")
                    .setMessage(
                        result.localizedMessage
                            ?: result.javaClass.simpleName
                    )
                    .setPositiveButton("OK", null)
                    .show()
            } else {
                registros = (result as List<ImagenPdf>).toMutableList()

                estado.text =
                    "${registros.size} imágenes únicas extraídas · $nombrePdf. " +
                            "Puedes buscar texto o explorar todas."

                mostrarRegistros()
                botones(registros.isNotEmpty())
            }
        }
    }

    /** Devuelve los nombres de filtros PDF sin aplicar ninguno. */
    private fun filtroPdf(xo: PDImageXObject): String {
        val filters = xo.cosObject.filters

        return when (filters) {
            is COSName -> filters.name

            is COSArray ->
                (0 until filters.size())
                    .mapNotNull {
                        (filters.getObject(it) as? COSName)?.name
                    }
                    .joinToString(", ")

            else -> "Sin filtro declarado"
        }
    }

    /**
     * Extracción de imagen XObject.
     *
     * JPEG/JPX se conservan desde el filtro comprimido.
     * Otros filtros se decodifican y reconstruyen como PNG.
     *
     * El preview se reconstruye aplicando la máscara PDF SMask.
     */
    private fun scanResources(
        resources: PDResources,
        page: Int,
        output: MutableList<ImagenPdf>,
        work: File,
        seenForms: MutableSet<Int>,
        seenHashes: MutableMap<String, ImagenPdf>
    ) {
        for (name in resources.xObjectNames) {
            try {
                val xo = resources.getXObject(name)

                when (xo) {
                    is PDImageXObject -> {
                        val suffix = (xo.suffix ?: "png").lowercase()

                        val extracted: Pair<ByteArray, Pair<String, String>> =
                            when (suffix) {
                                "jpg", "jpeg" -> {
                                    val bytes = xo.createInputStream(
                                        listOf(COSName.DCT_DECODE.name)
                                    ).use {
                                        it.readBytes()
                                    }

                                    bytes to ("jpg" to "image/jpeg")
                                }

                                "jpx" -> {
                                    val bytes = xo.createInputStream(
                                        listOf(COSName.JPX_DECODE.name)
                                    ).use {
                                        it.readBytes()
                                    }

                                    bytes to ("jpx" to "image/jp2")
                                }

                                else -> {
                                    val decoded = xo.image
                                        ?: throw Exception(
                                            "No se pudo decodificar imagen"
                                        )

                                    val buffer = ByteArrayOutputStream()

                                    if (!decoded.compress(
                                            Bitmap.CompressFormat.PNG,
                                            100,
                                            buffer
                                        )
                                    ) {
                                        throw Exception(
                                            "No se pudo reconstruir PNG"
                                        )
                                    }

                                    buffer.toByteArray() to
                                            ("png" to "image/png")
                                }
                            }

                        val imageBytes = extracted.first
                        val ext = extracted.second.first
                        val mime = extracted.second.second

                        if (imageBytes.isEmpty()) continue

                        val tempRaw = File(
                            work,
                            "extract_${System.nanoTime()}.$ext"
                        )

                        tempRaw.writeBytes(imageBytes)

                        val hash = java.security.MessageDigest
                            .getInstance("SHA-256")
                            .digest(imageBytes)
                            .joinToString("") {
                                "%02x".format(it)
                            }

                        val existing = seenHashes[hash]

                        if (existing != null) {
                            existing.paginas.add(page)
                            tempRaw.delete()
                        } else {
                            val num = output.size + 1

                            val dest = File(work, "img_${num}.$ext")

                            if (!tempRaw.renameTo(dest)) {
                                tempRaw.copyTo(dest, overwrite = true)
                                tempRaw.delete()
                            }

                            // Preview reconstruida aplicando /SMask como alfa.
                            val preview = File(
                                work,
                                "preview_${num}.png"
                            )

                            val decodedPreview =
                                reconstruirPreviewConSoftMask(xo)

                            if (decodedPreview != null) {
                                FileOutputStream(preview).use { out ->
                                    decodedPreview.compress(
                                        Bitmap.CompressFormat.PNG,
                                        100,
                                        out
                                    )
                                }

                                decodedPreview.recycle()
                            } else {
                                preview.writeBytes(byteArrayOf())
                            }

                            val meta = listOf(
                                "PDF Image XObject",
                                "Object name: $name",
                                "Extracted file: ${dest.name}",
                                "Extracted bytes: ${imageBytes.size}",
                                "PDF filters: ${filtroPdf(xo)}",
                                "Width: ${xo.width}",
                                "Height: ${xo.height}",
                                "Bits per component: ${xo.bitsPerComponent}",
                                "Color space: ${xo.colorSpace?.name ?: "unknown"}",
                                "Extraction method: ${
                                    if (ext == "jpg")
                                        "JPEG filter bytes (DCTDecode stopped)"
                                    else if (ext == "jpx")
                                        "JPX filter bytes (JPXDecode stopped)"
                                    else
                                        "Decoded pixels, lossless PNG container"
                                }",
                                "SoftMask present: ${xo.softMask != null}",
                                "Preview is a separate PNG."
                            ).joinToString("\n")

                            val rec = ImagenPdf(
                                archivo = dest,
                                preview = preview,
                                extensionFlujo = ext,
                                mimeFlujo = mime,
                                metadatos = meta,
                                numero = num,
                                ancho = xo.width,
                                alto = xo.height,
                                paginas = mutableSetOf(page),
                                tieneSoftMask = xo.softMask != null
                            )

                            output.add(rec)
                            seenHashes[hash] = rec
                        }
                    }

                    is PDFormXObject -> {
                        val id = System.identityHashCode(xo)

                        if (seenForms.add(id)) {
                            xo.resources?.let {
                                scanResources(
                                    it,
                                    page,
                                    output,
                                    work,
                                    seenForms,
                                    seenHashes
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e(
                    "CopiarAQ-PDF",
                    "Error extrayendo XObject $name página $page",
                    e
                )
            }
        }
    }

    private fun buscarTexto() {
        val q = inputBuscar.text.toString().trim()

        if (q.isBlank()) {
            Toast.makeText(
                this,
                "Escribe un código o descripción para buscar",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val workFolder = carpetaTrabajo ?: return
        val source = File(workFolder, "source.pdf")

        if (!source.exists()) {
            Toast.makeText(
                this,
                "Primero selecciona un PDF",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        progreso.visibility = View.VISIBLE
        panelResultados.removeAllViews()
        panelLista.removeAllViews()
        paginaFiltro = null

        activityScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    MuPdfEngine.searchText(source, q)
                        .map {
                            ResultadoTexto(it.first, it.second)
                        }
                } catch (e: Exception) {
                    e
                }
            }

            progreso.visibility = View.GONE

            if (result is Exception) {
                estado.text = "No se pudo buscar el texto"

                Toast.makeText(
                    this@ExtractorPdfActivity,
                    result.localizedMessage ?: "Error",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                paginasTexto =
                    (result as List<ResultadoTexto>).toMutableList()

                panelResultados.removeAllViews()

                if (paginasTexto.isEmpty()) {
                    estado.text =
                        "No se encontraron coincidencias para ‘$q’."

                    mostrarRegistros()
                } else {
                    estado.text =
                        "${paginasTexto.size} coincidencia(s). " +
                                "Toca un resultado para mostrar imágenes de esa página."

                    paginasTexto.forEach { res ->
                        panelResultados.addView(
                            Button(this@ExtractorPdfActivity).apply {
                                text =
                                    "Página ${res.pagina} · " +
                                            "${res.fragmento.ifBlank { q }}"

                                isAllCaps = false

                                setOnClickListener {
                                    paginaFiltro = res.pagina
                                    mostrarRegistros()

                                    val vinculadas = registrosVisibles()

                                    estado.text =
                                        "Página ${res.pagina}: " +
                                                "${vinculadas.size} imágenes vinculadas."

                                    previewPagina.setImageDrawable(null)
                                    previewImagen.setImageDrawable(null)

                                    textoPreviewPagina.text =
                                        "Cargando vista de página…"

                                    textoPreviewImagen.text =
                                        "Cargando imagen…"

                                    mostrarVistaPagina(res.pagina)

                                    if (vinculadas.isNotEmpty()) {
                                        seleccionarUnaImagen(vinculadas.first())
                                    } else {
                                        previewImagen.setImageDrawable(null)

                                        textoPreviewImagen.text =
                                            "Esta página no contiene imágenes extraíbles vinculadas."
                                    }

                                    panelContenido.post {
                                        panelContenido.parent?.let {
                                            (it as? ScrollView)
                                                ?.smoothScrollTo(0, 0)
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun registrosVisibles(): List<ImagenPdf> =
        paginaFiltro?.let { p ->
            registros.filter { p in it.paginas }
        } ?: registros

    private fun mostrarRegistros() {
        panelLista.removeAllViews()

        val list = registrosVisibles()

        btnTodas.visibility = View.GONE
        btnTodas.isChecked = false

        val mostrarPreview = paginaFiltro != null

        textoPreviewPagina.visibility =
            if (mostrarPreview) View.VISIBLE else View.GONE

        previewPagina.visibility =
            if (mostrarPreview) View.VISIBLE else View.GONE

        textoPreviewImagen.visibility =
            if (mostrarPreview) View.VISIBLE else View.GONE

        previewImagen.visibility =
            if (mostrarPreview) View.VISIBLE else View.GONE

        list.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(5), dp(6), dp(5))
                setBackgroundColor(Color.WHITE)
            }

            val check = CheckBox(this).apply {
                isChecked = false
                tag = item
                setOnClickListener {
                    seleccionarUnaImagen(item)
                }
            }

            val thumb = ImageView(this).apply {
                setImageBitmap(decodeThumb(item.preview))
                scaleType = ImageView.ScaleType.CENTER_CROP

                setOnClickListener {
                    seleccionarUnaImagen(item)
                }
            }

            row.addView(
                check,
                LinearLayout.LayoutParams(dp(40), dp(44))
            )

            row.addView(
                thumb,
                LinearLayout.LayoutParams(dp(68), dp(68))
            )

            val info = TextView(this).apply {
                text =
                    "Imagen ${item.numero}\n" +
                            "Páginas ${item.paginas.sorted().joinToString()} · " +
                            "${item.ancho}×${item.alto}px"

                textSize = 12.5f
                setTextColor(Color.rgb(35, 35, 35))
                setPadding(dp(8), 0, 0, 0)
            }

            row.addView(
                info,
                LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            row.setOnClickListener {
                seleccionarUnaImagen(item)
            }

            panelLista.addView(row)

            panelLista.addView(
                View(this).apply {
                    setBackgroundColor(Color.rgb(232, 232, 232))
                },
                LinearLayout.LayoutParams(-1, dp(1))
            )
        }

        btnGuardarPng.isEnabled = list.isNotEmpty()
        btnGuardarJpg.isEnabled = list.isNotEmpty()
    }

    private fun mostrarVistaPagina(pagina: Int) {
        val work = carpetaTrabajo ?: return
        val pdf = File(work, "source.pdf")

        activityScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    val rendered = File(
                        work,
                        "page_${pagina}_mupdf.png"
                    )

                    if (
                        MuPdfEngine.renderPage(
                            pdf,
                            pagina - 1,
                            rendered,
                            200f
                        )
                    ) {
                        BitmapFactory.decodeFile(
                            rendered.absolutePath
                        )
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    android.util.Log.e(
                        "CopiarAQ-MuPDF",
                        "Render página $pagina falló",
                        e
                    )
                    null
                }
            }

            if (paginaFiltro == pagina) {
                bitmapPaginaPreview = bitmap
                previewPagina.setImageBitmap(bitmap)

                previewPagina.scaleX = 1f
                previewPagina.scaleY = 1f
                previewPagina.translationX = 0f
                previewPagina.translationY = 0f

                textoPreviewPagina.text =
                    if (bitmap != null)
                        "Página $pagina · MuPDF · pellizca para zoom · toca para recorrer imágenes"
                    else
                        "No se pudo renderizar la página $pagina"
            }
        }
    }

    private fun seleccionarUnaImagen(item: ImagenPdf) {
        // Selección exclusiva.
        registrosVisibles().forEach { other ->
            (itemView(other) as? CheckBox)?.isChecked =
                (other === item)
        }

        mostrarPreviewImagen(item)
    }

    private fun mostrarPreviewImagen(item: ImagenPdf) {
        val bitmap =
            BitmapFactory.decodeFile(item.archivo.absolutePath)

        previewImagen.setImageBitmap(bitmap)
        previewImagen.tag = item.numero

        previewImagen.scaleX = 1f
        previewImagen.scaleY = 1f
        previewImagen.translationX = 0f
        previewImagen.translationY = 0f

        textoPreviewImagen.text =
            "Imagen seleccionada · ${item.ancho}×${item.alto}px · " +
                    "Páginas ${item.paginas.sorted().joinToString()}"
    }

    private fun itemView(item: ImagenPdf): View? {
        for (i in 0 until panelLista.childCount) {
            val row =
                panelLista.getChildAt(i) as? LinearLayout ?: continue

            val c = row.getChildAt(0) as? CheckBox

            if (c?.tag === item) return c
        }

        return null
    }

    private fun decodeThumb(file: File): Bitmap? =
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = 4
            }
        )

    private fun selected(): List<ImagenPdf> =
        registrosVisibles()
            .firstOrNull {
                (itemView(it) as? CheckBox)?.isChecked == true
            }
            ?.let { listOf(it) }
            ?: emptyList()

    private fun dialogoGuardar(jpg: Boolean) {
        val chosen = selected()

        if (chosen.isEmpty()) {
            Toast.makeText(
                this,
                "Marca al menos una imagen",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val codigo = inputBuscar.text.toString()
            .trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .ifBlank { "imagen" }

        val defaultName =
            if (chosen.size == 1) codigo
            else "${codigo}_imagenes"

        val nameInput = EditText(this).apply {
            setText(defaultName)
            setSelection(text.length)
            hint = "Nombre de archivo (sin extensión)"
            setSingleLine(true)
        }

        val mensaje = if (jpg) {
            "Se procesa la vista reconstruida de la imagen para crear un JPEG con fondo blanco. " +
                    "${chosen.size} imagen(es)."
        } else {
            "Se conservan los bytes originales cuando la imagen no tiene SoftMask. " +
                    "Las imágenes con SoftMask se reconstruyen aplicando su máscara y se guardan " +
                    "como PNG con transparencia para conservar las sombras suaves. " +
                    "${chosen.size} imagen(es)."
        }

        AlertDialog.Builder(this)
            .setTitle(
                if (jpg)
                    "Guardar JPEG · fondo blanco"
                else
                    "Guardar imagen extraída"
            )
            .setMessage(mensaje)
            .setView(nameInput)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                val prefix = nameInput.text.toString()
                    .trim()
                    .replace(Regex("[^A-Za-z0-9_-]"), "_")
                    .ifBlank { codigo }

                guardar(chosen, prefix, jpg)
            }
            .show()
    }

    /**
     * GUARDADO:
     *
     * Original sin SoftMask:
     *     conserva bytes originales y extensión.
     *
     * Original con SoftMask:
     *     reconstruye usando el preview con máscara y guarda PNG.
     *
     * JPEG:
     *     usa preview reconstruido y fondo blanco.
     */
    private fun guardar(
        chosen: List<ImagenPdf>,
        prefix: String,
        jpg: Boolean
    ) {
        progreso.visibility = View.VISIBLE
        botones(false)

        activityScope.launch {
            val saved = withContext(Dispatchers.IO) {
                var count = 0
                val errors = mutableListOf<String>()

                chosen.forEachIndexed { idx, item ->
                    val baseName =
                        if (chosen.size == 1)
                            prefix
                        else
                            "${prefix}_${idx + 1}"

                    try {
                        if (!jpg) {
                            if (item.tieneSoftMask) {
                                /*
                                 * IMPORTANTE:
                                 * La imagen PDF posee /SMask.
                                 * No se deben guardar los bytes del stream
                                 * porque estos no contienen el alfa aplicado.
                                 *
                                 * Usamos la preview reconstruida que ya
                                 * contiene la máscara de transparencia.
                                 * PNG conserva el canal alfa y las sombras.
                                 */
                                val bm = BitmapFactory.decodeFile(
                                    item.preview.absolutePath
                                ) ?: throw Exception(
                                    "No se pudo reconstruir la imagen con SoftMask"
                                )

                                val fileName = "$baseName.png"

                                val ok = try {
                                    guardarMedia(
                                        bm,
                                        fileName,
                                        "image/png",
                                        false
                                    )
                                } finally {
                                    bm.recycle()
                                }

                                if (ok) {
                                    count++
                                } else {
                                    errors.add(
                                        "$fileName: MediaStore rechazó el guardado"
                                    )
                                }
                            } else {
                                /*
                                 * Imagen sin máscara:
                                 * conserva bytes originales.
                                 */
                                val fileName =
                                    "$baseName.${item.extensionFlujo}"

                                if (
                                    guardarBytesMedia(
                                        item.archivo,
                                        fileName,
                                        item.mimeFlujo
                                    )
                                ) {
                                    count++

                                    if (
                                        item.extensionFlujo == "pdfraw"
                                    ) {
                                        guardarTextoMedia(
                                            "${baseName}_info.txt",
                                            item.metadatos
                                        )
                                    }
                                } else {
                                    errors.add(
                                        "$fileName: MediaStore rechazó el guardado"
                                    )
                                }
                            }
                        } else {
                            /*
                             * JPEG fondo blanco:
                             * comportamiento existente.
                             * Usa el preview con SoftMask aplicada.
                             */
                            val bm = BitmapFactory.decodeFile(
                                item.preview.absolutePath
                            ) ?: throw Exception(
                                "No se pudo abrir la vista previa reconstruida"
                            )

                            val white = try {
                                createBitmapOnWhite(bm)
                            } finally {
                                bm.recycle()
                            }

                            val ok = try {
                                guardarMedia(
                                    white,
                                    "$baseName.jpeg",
                                    "image/jpeg",
                                    true
                                )
                            } finally {
                                white.recycle()
                            }

                            if (ok) {
                                count++
                            } else {
                                errors.add(
                                    "$baseName.jpeg: MediaStore rechazó el guardado"
                                )
                            }
                        }
                    } catch (e: Exception) {
                        errors.add(
                            "$baseName: ${e.message ?: e.javaClass.simpleName}"
                        )
                    }
                }

                Pair(count, errors)
            }

            progreso.visibility = View.GONE
            botones(true)

            val count = saved.first

            val location =
                if (jpg)
                    "Pictures/CopiarAQ PDF"
                else
                    "Pictures/CopiarAQ PDF"

            val msg =
                "$count de ${chosen.size} archivo(s) guardado(s). " +
                        "Ubicación: $location" +
                        if (saved.second.isNotEmpty())
                            "\nError: ${saved.second.joinToString("; ")}"
                        else
                            ""

            Toast.makeText(
                this@ExtractorPdfActivity,
                msg,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun guardarBytesMedia(
        file: File,
        filename: String,
        mime: String
    ): Boolean {
        // Streams PDF no autónomos no son imágenes.
        val esImagen =
            mime.startsWith("image/") &&
                    filename.substringAfterLast('.', "")
                        .lowercase() != "pdfraw"

        val collection =
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                if (esImagen)
                    MediaStore.Images.Media.getContentUri(
                        MediaStore.VOLUME_EXTERNAL_PRIMARY
                    )
                else
                    MediaStore.Downloads.getContentUri(
                        MediaStore.VOLUME_EXTERNAL_PRIMARY
                    )
            } else {
                MediaStore.Files.getContentUri("external")
            }

        val relativePath =
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                if (esImagen)
                    Environment.DIRECTORY_PICTURES +
                            "/CopiarAQ PDF/"
                else
                    Environment.DIRECTORY_DOWNLOADS +
                            "/CopiarAQ PDF/"
            } else {
                null
            }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)

            if (relativePath != null) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }

            if (android.os.Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val uri = contentResolver.insert(collection, values)
            ?: return false

        return try {
            contentResolver.openOutputStream(uri, "w")?.use { output ->
                file.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: throw Exception(
                "No se pudo abrir el archivo de destino"
            )

            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val done = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }

                if (
                    contentResolver.update(uri, done, null, null) <= 0
                ) {
                    throw Exception(
                        "No se pudo finalizar el archivo"
                    )
                }
            }

            true
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun guardarTextoMedia(
        filename: String,
        content: String
    ): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "text/plain")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES +
                        "/CopiarAQ PDF"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = contentResolver.insert(
            MediaStore.Files.getContentUri("external"),
            values
        ) ?: return false

        return try {
            contentResolver.openOutputStream(uri)?.use {
                it.write(content.toByteArray(Charsets.UTF_8))
            } ?: throw Exception(
                "No se pudo guardar metadata"
            )

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)

            contentResolver.update(uri, values, null, null) > 0
        } catch (_: Exception) {
            contentResolver.delete(uri, null, null)
            false
        }
    }

    /**
     * Compone la imagen sobre blanco usando el alfa real.
     *
     * No elimina fondos por similitud de color ni realiza flood-fill:
     * así se conservan las sombras suaves.
     */
    private fun createBitmapOnWhite(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height

        val pixels = IntArray(width * height)

        source.getPixels(
            pixels,
            0,
            width,
            0,
            0,
            width,
            height
        )

        for (i in pixels.indices) {
            val p = pixels[i]

            val a = Color.alpha(p)
            val inv = 255 - a

            val r =
                (Color.red(p) * a + 255 * inv + 127) / 255

            val g =
                (Color.green(p) * a + 255 * inv + 127) / 255

            val b =
                (Color.blue(p) * a + 255 * inv + 127) / 255

            pixels[i] = Color.rgb(r, g, b)
        }

        return Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        ).apply {
            setPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            setHasAlpha(false)
        }
    }

    /**
     * Decodifica el XObject y aplica su soft mask PDF como alfa.
     *
     * Blanco en la máscara = opaco.
     * Negro en la máscara = transparente.
     * Grises = transparencia parcial.
     */
    private fun reconstruirPreviewConSoftMask(
        xo: PDImageXObject
    ): Bitmap? {
        var base: Bitmap? = null
        var mask: Bitmap? = null
        var scaledMask: Bitmap? = null

        try {
            base = xo.getOpaqueImage() ?: xo.image ?: return null

            val softMask = xo.softMask

            if (softMask == null) {
                // Sin SoftMask, mantener el alfa que ya tenga la imagen.
                return base.copy(
                    Bitmap.Config.ARGB_8888,
                    false
                ).also {
                    base.recycle()
                    base = null
                }
            }

            mask =
                softMask.getOpaqueImage()
                    ?: softMask.image
                    ?: return base.copy(
                        Bitmap.Config.ARGB_8888,
                        false
                    )

            scaledMask =
                if (
                    mask.width != base.width ||
                    mask.height != base.height
                ) {
                    Bitmap.createScaledBitmap(
                        mask,
                        base.width,
                        base.height,
                        true
                    )
                } else {
                    mask
                }

            val basePixels = IntArray(
                base.width * base.height
            )

            val maskPixels = IntArray(
                basePixels.size
            )

            base.getPixels(
                basePixels,
                0,
                base.width,
                0,
                0,
                base.width,
                base.height
            )

            scaledMask.getPixels(
                maskPixels,
                0,
                base.width,
                0,
                0,
                base.width,
                base.height
            )

            for (i in basePixels.indices) {
                val mp = maskPixels[i]

                // La máscara PDF suele ser DeviceGray.
                // Luminancia permite manejar RGB defensivamente.
                var ma = (
                        Color.red(mp) * 299 +
                                Color.green(mp) * 587 +
                                Color.blue(mp) * 114 +
                                500
                        ) / 1000

                // El PDF puede definir Decode invertido [1 0].
                val decode =
                    softMask.cosObject.getCOSArray(COSName.DECODE)

                if (decode != null && decode.size() >= 2) {
                    val d0 =
                        (decode.get(0) as? COSNumber)?.floatValue()

                    val d1 =
                        (decode.get(1) as? COSNumber)?.floatValue()

                    if (d0 != null && d1 != null && d0 > d1) {
                        ma = 255 - ma
                    }
                }

                val bp = basePixels[i]
                val oldAlpha = Color.alpha(bp)

                val alpha =
                    (oldAlpha * ma + 127) / 255

                basePixels[i] =
                    (alpha shl 24) or
                            (bp and 0x00FFFFFF)
            }

            return Bitmap.createBitmap(
                base.width,
                base.height,
                Bitmap.Config.ARGB_8888
            ).apply {
                setPixels(
                    basePixels,
                    0,
                    base.width,
                    0,
                    0,
                    base.width,
                    base.height
                )

                setHasAlpha(true)
            }
        } catch (e: Exception) {
            android.util.Log.e(
                "CopiarAQ-PDF",
                "No se pudo reconstruir SMask",
                e
            )

            return try {
                base?.copy(
                    Bitmap.Config.ARGB_8888,
                    false
                )
            } catch (_: Exception) {
                null
            }
        } finally {
            try {
                scaledMask?.recycle()
            } catch (_: Exception) {
            }

            if (mask != null && mask !== scaledMask) {
                try {
                    mask.recycle()
                } catch (_: Exception) {
                }
            }

            try {
                base?.recycle()
            } catch (_: Exception) {
            }
        }
    }

    private fun botones(enabled: Boolean) {
        btnGuardarPng.isEnabled = enabled
        btnGuardarJpg.isEnabled = enabled
    }

    private fun guardarMedia(
        bitmap: Bitmap,
        filename: String,
        mime: String,
        jpg: Boolean
    ): Boolean {
        val values = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                filename
            )

            put(
                MediaStore.Images.Media.MIME_TYPE,
                mime
            )

            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES +
                        "/CopiarAQ PDF"
            )

            put(
                MediaStore.Images.Media.IS_PENDING,
                1
            )
        }

        val uri = contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: return false

        return try {
            val stream =
                contentResolver.openOutputStream(uri)
                    ?: throw Exception(
                        "No se pudo abrir el archivo de salida"
                    )

            val compressed = stream.use {
                bitmap.compress(
                    if (jpg)
                        Bitmap.CompressFormat.JPEG
                    else
                        Bitmap.CompressFormat.PNG,
                    100,
                    it
                )
            }

            if (!compressed) {
                throw Exception(
                    "No se pudo codificar la imagen"
                )
            }

            values.clear()

            values.put(
                MediaStore.Images.Media.IS_PENDING,
                0
            )

            contentResolver.update(
                uri,
                values,
                null,
                null
            ) > 0
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            false
        }
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}

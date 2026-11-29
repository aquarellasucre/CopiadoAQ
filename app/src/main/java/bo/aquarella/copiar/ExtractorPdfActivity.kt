package bo.aquarella.copiar

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Extracción de imágenes de PDF completamente local. */
class ExtractorPdfActivity : Activity() {
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val PICK_PDF = 8101
    private lateinit var root: LinearLayout
    private lateinit var panelLista: LinearLayout
    private lateinit var estado: TextView
    private lateinit var progreso: ProgressBar
    private lateinit var btnJpg: Button
    private lateinit var btnOriginal: Button
    private lateinit var btnTodas: CheckBox
    private var registros = mutableListOf<ImagenPdf>()
    private var nombrePdf = "documento"
    private var carpetaTrabajo: File? = null

    data class ImagenPdf(val archivo: File, val pagina: Int, val numero: Int, val ancho: Int, val alto: Int)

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
            setPadding(dp(18), dp(12), dp(18), dp(16))
            setBackgroundColor(Color.rgb(250, 250, 250))
        }
        val titulo = TextView(this).apply {
            text = "Imágenes PDF"
            textSize = 23f
            setTextColor(Color.rgb(32, 32, 32))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(titulo)
        root.addView(TextView(this).apply {
            text = "Extrae imágenes incrustadas localmente. No se sube ningún archivo a Internet."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(5), 0, dp(12))
        })
        root.addView(Button(this).apply {
            text = "Seleccionar PDF del dispositivo"
            isAllCaps = false
            setOnClickListener { elegirPdf() }
        })
        estado = TextView(this).apply {
            text = "Selecciona un PDF para comenzar."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(10), 0, dp(5))
        }
        root.addView(estado)
        progreso = ProgressBar(this).apply { visibility = View.GONE }
        root.addView(progreso)
        btnTodas = CheckBox(this).apply {
            text = "Seleccionar todas"
            visibility = View.GONE
            setOnCheckedChangeListener { _, checked ->
                registros.forEach { item -> (itemView(item) as? CheckBox)?.isChecked = checked }
            }
        }
        root.addView(btnTodas)
        panelLista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this)
        scroll.addView(panelLista)
        root.addView(scroll, LinearLayout.LayoutParams(0, 0, 1f))
        btnOriginal = Button(this).apply {
            text = "Guardar originales (PNG)"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { guardarSeleccion(false) }
        }
        btnJpg = Button(this).apply {
            text = "Guardar JPG · fondo blanco"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { guardarSeleccion(true) }
        }
        root.addView(btnOriginal)
        root.addView(btnJpg)
        setContentView(root)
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
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_PDF || resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        try { contentResolver.takePersistableUriPermission(uri, data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) } catch (_: Exception) { }
        extraer(uri)
    }

    private fun extraer(uri: Uri) {
        progreso.visibility = View.VISIBLE
        btnOriginal.isEnabled = false
        btnJpg.isEnabled = false
        btnTodas.visibility = View.GONE
        panelLista.removeAllViews()
        registros.clear()
        estado.text = "Analizando PDF…"
        activityScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val meta = contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                    val displayName = meta?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "documento.pdf"
                    nombrePdf = displayName.substringBeforeLast('.', displayName).replace(Regex("[^A-Za-z0-9_-]"), "_").take(45).ifBlank { "PDF" }
                    val work = File(cacheDir, "extract_${System.currentTimeMillis()}").apply { mkdirs() }
                    carpetaTrabajo = work
                    val source = File(work, "input.pdf")
                    contentResolver.openInputStream(uri)?.use { input -> source.outputStream().use { input.copyTo(it) } }
                    val list = mutableListOf<ImagenPdf>()
                    val seenForms = HashSet<Int>()
                    val seenImages = HashSet<String>()
                    PDDocument.load(source).use { document ->
                        for (p in 0 until document.numberOfPages) {
                            val resources = document.getPage(p).resources ?: continue
                            scanResources(resources, p + 1, list, work, seenForms, seenImages)
                        }
                    }
                    list
                } catch (e: Exception) { e }
            }
            progreso.visibility = View.GONE
            if (result is Exception) {
                estado.text = "No se pudo leer el PDF."
                AlertDialog.Builder(this@ExtractorPdfActivity).setTitle("Error al analizar PDF")
                    .setMessage(result.localizedMessage ?: result.javaClass.simpleName).setPositiveButton("OK", null).show()
            } else {
                registros = (result as List<ImagenPdf>).toMutableList()
                estado.text = if (registros.isEmpty()) "No se encontraron imágenes incrustadas en este PDF." else "${registros.size} imágenes encontradas · $nombrePdf"
                btnTodas.visibility = if (registros.isEmpty()) View.GONE else View.VISIBLE
                btnOriginal.isEnabled = registros.isNotEmpty()
                btnJpg.isEnabled = registros.isNotEmpty()
                mostrarRegistros()
            }
        }
    }

    private fun scanResources(
        resources: PDResources, page: Int, output: MutableList<ImagenPdf>, work: File,
        seenForms: MutableSet<Int>, seenImages: MutableSet<String>
    ) {
        for (name in resources.xObjectNames) {
            try {
                val xobj = resources.getXObject(name)
                when (xobj) {
                    is PDImageXObject -> {
                        val bitmap = xobj.image ?: continue
                        val idx = output.size + 1
                        val file = File(work, "img_${idx}.png")
                        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        // El mismo objeto suele reutilizarse en muchas páginas: no duplicarlo.
                        val signature = file.inputStream().use { input ->
                            val digest = java.security.MessageDigest.getInstance("SHA-256")
                            val buffer = ByteArray(8192)
                            while (true) { val n = input.read(buffer); if (n <= 0) break; digest.update(buffer, 0, n) }
                            digest.digest().joinToString("") { "%02x".format(it) }
                        }
                        if (seenImages.add(signature)) output.add(ImagenPdf(file, page, idx, bitmap.width, bitmap.height))
                        else file.delete()
                        // No reciclar bitmap aquí: PDFBox puede reutilizar su caché en otra página.
                    }
                    is PDFormXObject -> {
                        val identity = xobj.cosObject.hashCode()
                        if (seenForms.add(identity)) xobj.resources?.let { scanResources(it, page, output, work, seenForms, seenImages) }
                    }
                }
            } catch (_: Exception) { /* continúa con los objetos restantes */ }
        }
    }

    private fun mostrarRegistros() {
        panelLista.removeAllViews()
        registros.forEachIndexed { i, item ->
            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(6), dp(8), dp(6))
                setBackgroundColor(Color.WHITE)
            }
            val check = CheckBox(this).apply { isChecked = true; tag = item }
            val thumb = ImageView(this).apply {
                setImageBitmap(decodeThumb(item.archivo))
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            fila.addView(check, LinearLayout.LayoutParams(dp(42), dp(42)))
            fila.addView(thumb, LinearLayout.LayoutParams(dp(64), dp(64)))
            val info = TextView(this).apply {
                text = "Imagen ${i + 1}\nPágina ${item.pagina} · ${item.ancho} × ${item.alto} px"
                textSize = 13f
                setTextColor(Color.rgb(45, 45, 45))
                setPadding(dp(10), 0, 0, 0)
            }
            fila.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            panelLista.addView(fila)
            panelLista.addView(View(this).apply { setBackgroundColor(Color.rgb(235,235,235)) }, LinearLayout.LayoutParams(-1, dp(1)))
        }
    }

    private fun itemView(item: ImagenPdf): View? {
        for (i in 0 until panelLista.childCount step 2) {
            val row = panelLista.getChildAt(i) as? LinearLayout ?: continue
            val check = row.getChildAt(0) as? CheckBox
            if (check?.tag == item) return check
        }
        return null
    }

    private fun decodeThumb(file: File): Bitmap? {
        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun seleccionadas(): List<ImagenPdf> = registros.filter { (itemView(it) as? CheckBox)?.isChecked == true }

    private fun guardarSeleccion(jpg: Boolean) {
        val selected = seleccionadas()
        if (selected.isEmpty()) { Toast.makeText(this, "Selecciona al menos una imagen.", Toast.LENGTH_SHORT).show(); return }
        progreso.visibility = View.VISIBLE
        btnJpg.isEnabled = false
        btnOriginal.isEnabled = false
        activityScope.launch {
            val saved = withContext(Dispatchers.IO) {
                var count = 0
                selected.forEach { img ->
                    try {
                        val bitmap = BitmapFactory.decodeFile(img.archivo.absolutePath) ?: return@forEach
                        if (jpg) {
                            val white = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                            Canvas(white).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }
                            guardarMedia(white, "${nombrePdf}_img${img.numero}.jpg", "image/jpeg", true)
                            white.recycle()
                        } else guardarMedia(bitmap, "${nombrePdf}_img${img.numero}.png", "image/png", false)
                        bitmap.recycle()
                        count++
                    } catch (_: Exception) { }
                }
                count
            }
            progreso.visibility = View.GONE
            btnJpg.isEnabled = true
            btnOriginal.isEnabled = true
            Toast.makeText(this@ExtractorPdfActivity, "$saved imágenes guardadas en Pictures/CopiarAQ PDF", Toast.LENGTH_LONG).show()
        }
    }

    private fun guardarMedia(bitmap: Bitmap, filename: String, mime: String, jpg: Boolean) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CopiarAQ PDF")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        contentResolver.openOutputStream(uri)?.use { out -> bitmap.compress(if (jpg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, if (jpg) 100 else 100, out) }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
        contentResolver.update(uri, values, null, null)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

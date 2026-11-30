package bo.aquarella.copiar

import com.artifex.mupdf.fitz.ColorSpace
import com.artifex.mupdf.fitz.Document
import com.artifex.mupdf.fitz.Matrix
import java.io.File

/** Motor MuPDF nativo. Los objetos se abren y destruyen dentro de la misma operación IO. */
internal object MuPdfEngine {
    fun renderPage(pdfFile: File, pageIndex: Int, outputPng: File, dpi: Float = 180f): Boolean {
        val doc = Document.openDocument(pdfFile.absolutePath)
        try {
            if (!doc.isPDF || pageIndex !in 0 until doc.countPages()) return false
            val page = doc.loadPage(pageIndex)
            try {
                val scale = dpi / 72f
                val pixmap = page.toPixmap(Matrix.Scale(scale, scale), ColorSpace.DeviceRGB, false, true)
                try {
                    pixmap.saveAsPNG(outputPng.absolutePath)
                    return outputPng.exists() && outputPng.length() > 0
                } finally { pixmap.destroy() }
            } finally { page.destroy() }
        } finally { doc.destroy() }
    }

    fun searchText(pdfFile: File, query: String): List<Pair<Int, String>> {
        val results = mutableListOf<Pair<Int, String>>()
        val doc = Document.openDocument(pdfFile.absolutePath)
        try {
            if (!doc.isPDF) throw IllegalArgumentException("El archivo no es un PDF válido")
            for (index in 0 until doc.countPages()) {
                val page = doc.loadPage(index)
                try {
                    val structured = page.toStructuredText("preserve-whitespace")
                    try {
                        val text = structured.asText()
                        if (text.contains(query, ignoreCase = true)) {
                            val snippet = text.lines().firstOrNull { it.contains(query, ignoreCase = true) }?.trim().orEmpty()
                            results += (index + 1) to snippet.take(130)
                        }
                    } finally { structured.destroy() }
                } finally { page.destroy() }
            }
        } finally { doc.destroy() }
        return results
    }
}

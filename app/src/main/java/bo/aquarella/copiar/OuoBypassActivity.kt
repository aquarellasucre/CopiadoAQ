package bo.aquarella.copiar

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.net.Uri

/**
 * Integración Android del userscript OUO Bypass — Direct & Instant v1.0.2.
 * Userscript original: Arvind Saini, licencia MIT.
 * Se conserva el aviso de licencia en el código fuente del proyecto.
 * La verificación CAPTCHA/Turnstile, cuando aparezca, debe completarse por el usuario.
 */
class OuoBypassActivity : Activity() {

    private lateinit var entrada: EditText
    private lateinit var estado: TextView
    private lateinit var direccion: TextView
    private lateinit var progreso: ProgressBar
    private lateinit var webView: WebView

    private val scriptBypass = """
        (function () {
          'use strict';
          if (window.top !== window.self) return;
          try {
            Object.defineProperty(document, 'hidden', { get: function () { return false; }, configurable: true });
            Object.defineProperty(document, 'visibilityState', { get: function () { return 'visible'; }, configurable: true });
            Object.defineProperty(document, 'webkitVisibilityState', { get: function () { return 'visible'; }, configurable: true });
            window.addEventListener('visibilitychange', function (e) { e.stopImmediatePropagation(); }, true);
            window.addEventListener('webkitvisibilitychange', function (e) { e.stopImmediatePropagation(); }, true);
          } catch (e) {}

          function createHUD() {
            if (document.getElementById('ouo-bypass-badge')) return;
            var hud = document.createElement('div');
            hud.id = 'ouo-bypass-badge';
            hud.innerHTML = '<div style="display:flex;align-items:center;gap:10px;">' +
              '<span id="ouo-dot" style="width:10px;height:10px;border-radius:50%;background:#22c55e;box-shadow:0 0 10px #22c55e;"></span>' +
              '<span id="ouo-text">Detectando paso...</span></div>';
            hud.style.cssText = 'position:fixed!important;top:16px!important;right:12px!important;' +
              'background:rgba(30,41,59,.92)!important;color:#f1f5f9!important;' +
              'font:600 14px sans-serif!important;padding:11px 15px!important;border-radius:12px!important;' +
              'border:1px solid rgba(255,255,255,.16)!important;z-index:2147483647!important;pointer-events:none!important;';
            (document.body || document.documentElement).appendChild(hud);
          }
          function updateHUD(msg, color) {
            var t = document.getElementById('ouo-text');
            var d = document.getElementById('ouo-dot');
            if (t) t.textContent = msg;
            if (d && color) { d.style.background = color; d.style.boxShadow = '0 0 10px ' + color; }
          }
          createHUD();
          var stepTriggered = false;
          var loop = null;
          function handleBypass() {
            if (stepTriggered) return;
            var formGo = document.getElementById('form-go');
            if (formGo) {
              var btnGo = formGo.querySelector('button, input[type="submit"]') || document.getElementById('btn-main');
              if (btnGo) {
                stepTriggered = true;
                if (loop) clearInterval(loop);
                updateHUD('Paso 2: redirigiendo...', '#22c55e');
                btnGo.removeAttribute('disabled');
                btnGo.click();
              }
              return;
            }
            var formCaptcha = document.getElementById('form-captcha');
            var btnMain = document.getElementById('btn-main');
            if (formCaptcha && btnMain) {
              var widget = formCaptcha.querySelector('.cf-turnstile iframe, iframe[src*="cloudflare"]');
              var turnstile = formCaptcha.querySelector('.cf-turnstile');
              if (widget || turnstile) {
                stepTriggered = true;
                if (loop) clearInterval(loop);
                updateHUD('Verificación detectada: completa el desafío si aparece', '#38bdf8');
                window.setTimeout(function () {
                  // Solo activa el control de la página; no resuelve ni falsifica el CAPTCHA.
                  if (!btnMain.disabled) btnMain.click();
                }, 250);
              } else {
                updateHUD('Esperando verificación...', '#f59e0b');
              }
            }
          }
          handleBypass();
          loop = setInterval(function () {
            if (stepTriggered) { clearInterval(loop); return; }
            handleBypass();
          }, 100);
          setTimeout(function () { if (loop) clearInterval(loop); }, 20000);
        })();
    """.trimIndent()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construirInterfaz()
    }

    private fun construirInterfaz() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(12))
            setBackgroundColor(Color.WHITE)
        }
        root.addView(TextView(this).apply {
            text = "Saltar publicidad OUO"
            textSize = 22f
            setTextColor(Color.BLACK)
            setPadding(0, 0, 0, dp(8))
        })
        root.addView(TextView(this).apply {
            text = "Pega un enlace ouo.io u ouo.press. Si aparece una verificación de Cloudflare, complétala en la página."
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, dp(10))
        })
        entrada = EditText(this).apply {
            hint = "https://ouo.press/..."
            setSingleLine(true)
            textSize = 14f
            setTextColor(Color.BLACK)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        root.addView(entrada, LinearLayout.LayoutParams(-1, dp(52)))

        val acciones = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val procesar = Button(this).apply {
            text = "PROCESAR"
            isAllCaps = false
            setOnClickListener { procesarEnlace() }
        }
        acciones.addView(procesar, LinearLayout.LayoutParams(0, dp(50), 1f))
        val pegar = Button(this).apply {
            text = "PEGAR"
            isAllCaps = false
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                entrada.setText(cm.primaryClip?.getItemAt(0)?.coerceToText(this@OuoBypassActivity)?.toString().orEmpty())
            }
        }
        acciones.addView(pegar, LinearLayout.LayoutParams(0, dp(50), 1f))
        root.addView(acciones)

        estado = TextView(this).apply {
            text = "Listo para procesar un enlace."
            textSize = 13f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(estado)
        progreso = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            visibility = ProgressBar.GONE
        }
        root.addView(progreso, LinearLayout.LayoutParams(-1, dp(4)))

        direccion = TextView(this).apply {
            text = "Dirección actual: —"
            textSize = 12f
            setTextColor(Color.BLUE)
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(direccion)

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.loadsImagesAutomatically = true
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.setSupportMultipleWindows(false)
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                progreso.visibility = ProgressBar.VISIBLE
                estado.text = "Cargando página..."
                direccion.text = "Dirección actual: ${url.orEmpty()}"
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                progreso.visibility = ProgressBar.GONE
                direccion.text = "Dirección actual: ${url.orEmpty()}"
                val host = try { Uri.parse(url.orEmpty()).host?.lowercase().orEmpty() } catch (_: Exception) { "" }
                if (host == "ouo.io" || host.endsWith(".ouo.io") || host == "ouo.press" || host.endsWith(".ouo.press")) {
                    view?.evaluateJavascript(scriptBypass, null)
                    estado.text = "OUO detectado: intentando avanzar automáticamente."
                } else {
                    estado.text = "Página de destino cargada. Puedes copiar su dirección."
                }
            }
        }
        root.addView(webView, LinearLayout.LayoutParams(-1, 0, 1f))

        val pie = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pie.addView(Button(this).apply {
            text = "COPIAR URL"
            isAllCaps = false
            setOnClickListener {
                val url = webView.url.orEmpty()
                if (url.isNotBlank()) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("URL", url))
                    Toast.makeText(this@OuoBypassActivity, "URL copiada", Toast.LENGTH_SHORT).show()
                }
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        pie.addView(Button(this).apply {
            text = "VOLVER"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(pie)
        setContentView(root)
    }

    private fun procesarEnlace() {
        val raw = entrada.text.toString().trim()
        val normalized = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        val uri = try { Uri.parse(normalized) } catch (_: Exception) { null }
        val host = uri?.host?.lowercase().orEmpty()
        val permitido = host == "ouo.io" || host.endsWith(".ouo.io") || host == "ouo.press" || host.endsWith(".ouo.press")
        if (uri == null || uri.scheme !in listOf("http", "https") || !permitido) {
            Toast.makeText(this, "Solo se permiten enlaces ouo.io y ouo.press", Toast.LENGTH_LONG).show()
            return
        }
        estado.text = "Iniciando procesamiento..."
        webView.loadUrl(uri.toString())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}

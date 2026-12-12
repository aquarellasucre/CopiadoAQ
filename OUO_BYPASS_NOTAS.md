# Integración OUO Bypass

Se añadió `OuoBypassActivity.kt`, accesible desde el menú de `PlantillasActivity` como **Saltar publicidad OUO**.

- Acepta únicamente URLs HTTP/HTTPS de `ouo.io`, `*.ouo.io`, `ouo.press` y `*.ouo.press`.
- Ejecuta en el WebView la lógica de avance de pasos del userscript OUO Bypass v1.0.2.
- Permite pegar el enlace y copiar la URL que se encuentre cargada.
- La verificación de Cloudflare/Turnstile no se resuelve ni falsifica; si el proveedor exige interacción humana, debe completarse en la página.
- La lógica original puede dejar de funcionar si OUO cambia su HTML, IDs o mecanismo de verificación.

El userscript original fue proporcionado por el usuario y se adapta bajo su licencia MIT. Ver `LICENSE-OUO-BYPASS.txt`.

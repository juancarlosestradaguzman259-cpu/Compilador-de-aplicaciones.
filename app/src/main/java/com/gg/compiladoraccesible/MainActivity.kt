package com.gg.compiladoraccesible

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.util.Base64
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Compilador accesible: sube un proyecto Android en ZIP a GitHub,
 * lo compila con GitHub Actions y descarga el APK, todo con botones
 * grandes, avisos para TalkBack y voz propia opcional.
 */
class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var estado: TextView
    private lateinit var campoToken: EditText
    private lateinit var campoUrlRepo: EditText
    private lateinit var listaRepos: LinearLayout
    private lateinit var campoNuevoRepo: EditText
    private lateinit var infoZip: TextView

    private var zipUri: Uri? = null
    private var zipNombre = ""
    private var ocupado = false
    private var vozActiva = true
    private var tts: TextToSpeech? = null
    private var ttsListo = false
    private var ultimaEjecucionId = 0L

    private val prefs by lazy { getSharedPreferences("compilador", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tts = TextToSpeech(this, this)

        val scroll = ScrollView(this)
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(40))
        }
        scroll.addView(raiz)
        setContentView(scroll)

        fun agregar(v: View) {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(6), 0, dp(6)) }
            raiz.addView(v, lp)
        }

        agregar(TextView(this).apply {
            text = "Compilador accesible"
            textSize = 28f
            isAccessibilityHeading = true
        })
        agregar(texto("Compila aplicaciones Android usando GitHub Actions, sin entrar a la página de GitHub."))

        estado = TextView(this).apply {
            text = "Bienvenido. Solo necesitas tu token de GitHub y la URL de tu repositorio. El repositorio lo creas tú en GitHub."
            textSize = 20f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(8), 0, dp(8))
        }
        agregar(estado)

        agregar(boton("Buscar actualización de esta aplicación") { buscarActualizacion(manual = true) })
        agregar(encabezado("Paso 1. Tu token y tu repositorio"))
        agregar(texto("Token de GitHub. Es lo único que necesitas de tu cuenta. Se guarda solo en este teléfono."))
        campoToken = campo("Pega aquí tu token", esClave = true)
        campoToken.setText(prefs.getString("token", ""))
        agregar(campoToken)
        agregar(texto("URL de tu repositorio. Puedes elegir uno de tu lista, pegar su URL o crear uno nuevo más abajo."))
        campoUrlRepo = campo("https://github.com/tu-usuario/tu-repositorio")
        campoUrlRepo.setText(prefs.getString("urlRepo", ""))
        agregar(campoUrlRepo)
        agregar(boton("Guardar mis datos") { guardarDatos(avisar = true) })
        agregar(boton("Cargar mis repositorios con mi token") { cargarRepos() })
        agregar(texto("Tus repositorios aparecerán aquí como botones. Toca uno para elegirlo."))
        listaRepos = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        agregar(listaRepos)
        agregar(encabezado("Crear un repositorio nuevo"))
        agregar(texto("Nombre del repositorio nuevo. Solo letras, números, guiones y puntos."))
        campoNuevoRepo = campo("Por ejemplo, MiNuevaAplicacion")
        agregar(campoNuevoRepo)
        agregar(boton("Crear repositorio público") { crearRepo(privado = false) })
        agregar(boton("Crear repositorio privado") { crearRepo(privado = true) })
        agregar(boton("Cómo crear mi token de GitHub") { instruccionesToken() })
        agregar(boton("Abrir la página para crear el token") {
            abrirUrl("https://github.com/settings/tokens/new?scopes=repo,workflow&description=CompiladorAccesible")
        })

        agregar(encabezado("Paso 2. Tu proyecto"))
        infoZip = texto("Todavía no has elegido ningún ZIP.")
        agregar(infoZip)
        agregar(boton("Elegir el ZIP del proyecto") { elegirZip() })

        agregar(encabezado("Paso 3. Compilar"))
        agregar(boton("Subir el proyecto y compilar") { subirYCompilar() })
        agregar(boton("Compilar el repositorio sin subir nada") { soloCompilar() })
        agregar(boton("Revisar la última compilación") { revisarUltima() })
        agregar(boton("Descargar el APK de la última compilación") { descargarUltimo() })

        agregar(encabezado("Voz"))
        agregar(boton("Activar o silenciar la voz de la app") {
            vozActiva = !vozActiva
            decir(if (vozActiva) "Voz activada." else "Voz silenciada. TalkBack seguirá leyendo los avisos.")
        })
        buscarActualizacion(manual = false)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val r = tts?.setLanguage(Locale("es", "MX"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("es"))
            }
            ttsListo = true
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- interfaz

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun encabezado(t: String) = TextView(this).apply {
        text = t
        textSize = 23f
        isAccessibilityHeading = true
        setPadding(0, dp(18), 0, 0)
    }

    private fun texto(t: String) = TextView(this).apply {
        text = t
        textSize = 18f
    }

    private fun campo(pista: String, esClave: Boolean = false) = EditText(this).apply {
        hint = pista
        textSize = 20f
        minHeight = dp(64)
        inputType = if (esClave)
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }

    private fun boton(t: String, accion: () -> Unit) = Button(this).apply {
        text = t
        textSize = 20f
        isAllCaps = false
        minHeight = dp(76)
        contentDescription = t
        setOnClickListener { accion() }
    }

    /** Muestra el aviso en pantalla, TalkBack lo lee y la app lo dice en voz alta. */
    private fun decir(mensaje: String) {
        runOnUiThread {
            estado.text = mensaje
            estado.announceForAccessibility(mensaje)
            if (vozActiva && ttsListo) {
                tts?.speak(mensaje, TextToSpeech.QUEUE_FLUSH, null, "estado")
            }
        }
    }

    private fun abrirUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            decir("No encontré un navegador para abrir la página.")
        }
    }

    private fun instruccionesToken() {
        decir(
            "Para crear tu token: toca el botón Abrir la página para crear el token. " +
            "Inicia sesión en GitHub. La página ya marca los permisos repo y workflow. " +
            "Baja hasta el botón Generate token y tócalo. Copia el token que aparece, " +
            "vuelve aquí y pégalo en el campo del token. Guárdalo bien, porque GitHub solo lo muestra una vez."
        )
    }

    private fun guardarDatos(avisar: Boolean): Boolean {
        val token = campoToken.text.toString().trim()
        val url = campoUrlRepo.text.toString().trim()
        if (token.isEmpty() || url.isEmpty()) {
            decir("Faltan datos. Solo necesito tu token de GitHub y la URL de tu repositorio.")
            return false
        }
        if (analizarUrlRepo(url) == null) {
            decir("Esa URL no parece de un repositorio de GitHub. Debe ser como https://github.com/tu-usuario/tu-repositorio")
            return false
        }
        prefs.edit()
            .putString("token", token)
            .putString("urlRepo", url)
            .apply()
        if (avisar) decir("Datos guardados en este teléfono. Solo tu token y la URL del repositorio.")
        return true
    }

    /** Saca el dueño y el nombre del repositorio desde su URL. */
    private fun analizarUrlRepo(url: String): Pair<String, String>? {
        val limpia = url.trim()
            .removePrefix("https://").removePrefix("http://")
            .removePrefix("www.").removePrefix("github.com/")
            .trim('/')
        val partes = limpia.split('/').filter { it.isNotEmpty() }
        if (partes.size < 2) return null
        val dueno = partes[0]
        val nombre = partes[1].removeSuffix(".git")
        if (dueno.isBlank() || nombre.isBlank()) return null
        return dueno to nombre
    }

    /** Con solo el token, trae todos los repositorios de la cuenta y los muestra como botones. */
    private fun cargarRepos() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        val token = campoToken.text.toString().trim()
        if (token.isEmpty()) {
            decir("Primero pega tu token de GitHub. Con solo el token cargo todos tus repositorios.")
            return
        }
        prefs.edit().putString("token", token).apply()
        ocupado = true
        decir("Cargando tus repositorios con tu token.")
        Thread {
            try {
                val repos = GitHub(token, "", "").listarRepos()
                runOnUiThread {
                    listaRepos.removeAllViews()
                    for ((nombreCompleto, url, visibilidad) in repos) {
                        val b = boton("Elegir repositorio $nombreCompleto, $visibilidad") {
                            campoUrlRepo.setText(url)
                            prefs.edit().putString("urlRepo", url).apply()
                            decir("Repositorio elegido: $nombreCompleto. Ya puedes elegir el ZIP y compilar.")
                        }
                        val lp = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { setMargins(0, dp(6), 0, dp(6)) }
                        listaRepos.addView(b, lp)
                    }
                }
                if (repos.isEmpty()) {
                    decir("Tu cuenta todavía no tiene repositorios. Crea uno en GitHub y vuelve a cargar la lista.")
                } else {
                    decir("Cargué ${repos.size} repositorios. Están como botones en la pantalla; toca el que quieras usar.")
                }
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    /** Crea un repositorio nuevo en la cuenta del token y lo deja elegido. */
    private fun crearRepo(privado: Boolean) {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        val token = campoToken.text.toString().trim()
        val nombre = campoNuevoRepo.text.toString().trim()
        if (token.isEmpty()) {
            decir("Primero pega tu token de GitHub. Con el puro token creo el repositorio.")
            return
        }
        if (nombre.isEmpty()) {
            decir("Escribe el nombre del repositorio nuevo.")
            return
        }
        prefs.edit().putString("token", token).apply()
        ocupado = true
        decir("Creando el repositorio $nombre.")
        Thread {
            try {
                val url = GitHub(token, "", "").crearRepo(nombre, privado)
                runOnUiThread {
                    campoUrlRepo.setText(url)
                    campoNuevoRepo.setText("")
                }
                prefs.edit().putString("urlRepo", url).apply()
                decir("Repositorio $nombre creado y ya quedó elegido. Ahora elige el ZIP de tu proyecto y compila.")
                ocupado = false
                cargarRepos()
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
                ocupado = false
            }
        }.start()
    }

    // ---------------------------------------------------------------- actualización automática

    /** Revisa si hay una versión nueva publicada y la instala con la misma firma. */
    private fun buscarActualizacion(manual: Boolean) {
        Thread {
            try {
                val url = java.net.URL(
                    "https://api.github.com/repos/juancarlosestradaguzman259-cpu/" +
                        "Compilador-de-aplicaciones./releases/latest"
                )
                val con = url.openConnection() as java.net.HttpURLConnection
                con.setRequestProperty("Accept", "application/vnd.github+json")
                con.setRequestProperty("User-Agent", "CompiladorAccesible")
                if (con.responseCode != 200) {
                    if (manual) decir("Todavía no hay ninguna versión nueva publicada.")
                    return@Thread
                }
                val datos = org.json.JSONObject(con.inputStream.readBytes().toString(Charsets.UTF_8))
                val etiqueta = datos.optString("tag_name", "").removePrefix("v")
                val actual = try {
                    packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                } catch (e: Exception) { "0" }
                if (!esVersionMayor(etiqueta, actual)) {
                    if (manual) decir("Ya tienes la versión más nueva, la $actual.")
                    return@Thread
                }
                val assets = datos.optJSONArray("assets")
                var descarga = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk")) {
                            descarga = a.optString("browser_download_url")
                        }
                    }
                }
                if (descarga.isEmpty()) {
                    if (manual) decir("Hay una versión nueva, la $etiqueta, pero no trae APK para descargar.")
                    return@Thread
                }
                decir("Hay una versión nueva de Compilador Accesible, la $etiqueta. Descargándola para actualizar.")
                val con2 = java.net.URL(descarga).openConnection() as java.net.HttpURLConnection
                con2.instanceFollowRedirects = true
                con2.setRequestProperty("User-Agent", "CompiladorAccesible")
                val bytes = con2.inputStream.readBytes()
                val uri = guardarEnDescargas("CompiladorAccesible-$etiqueta.apk", bytes)
                decir("Actualización descargada. Abriendo el instalador; toca Actualizar.")
                runOnUiThread {
                    try {
                        val i = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(i)
                    } catch (e: Exception) {
                        decir("La actualización quedó en Descargas. Ábrela desde ahí para instalarla.")
                    }
                }
            } catch (e: Exception) {
                if (manual) decir("No pude revisar actualizaciones. ${mensajeClaro(e)}")
            }
        }.start()
    }

    private fun esVersionMayor(nueva: String, actual: String): Boolean {
        val a = nueva.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val b = actual.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    // ---------------------------------------------------------------- elegir ZIP

    private fun elegirZip() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/x-zip-compressed"))
        }
        startActivityForResult(i, 1)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != 1) return
        if (resultCode != RESULT_OK || uri == null) {
            decir("No elegiste ningún archivo.")
            return
        }
        zipUri = uri
        zipNombre = nombreDe(uri)
        infoZip.text = "ZIP elegido: $zipNombre"
        decir("ZIP elegido: $zipNombre. Ahora toca Subir el proyecto y compilar.")
    }

    private fun nombreDe(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "proyecto.zip"
            }
        } catch (e: Exception) { }
        return "proyecto.zip"
    }

    // ---------------------------------------------------------------- acciones

    private fun subirYCompilar() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        if (!guardarDatos(avisar = false)) return
        val uri = zipUri
        if (uri == null) {
            decir("Primero elige el ZIP de tu proyecto con el botón Elegir el ZIP del proyecto.")
            return
        }
        ocupado = true
        Thread {
            try {
                val archivos = leerZip(uri)
                if (archivos.isEmpty()) throw Exception("El ZIP no trae archivos del proyecto.")
                decir("Leí ${archivos.size} archivos del ZIP. Subiendo el proyecto a GitHub.")
                val (dueno, nombreRepo) = analizarUrlRepo(campoUrlRepo.text.toString())!!
                val gh = GitHub(token(), dueno, nombreRepo)
                val rama = gh.asegurarRepo()
                gh.subirArchivos(rama, archivos)
                decir("Proyecto subido. Arrancando la compilación en GitHub Actions.")
                val runId = gh.compilarYEsperar(rama) { decir(it) }
                ultimaEjecucionId = runId
                descargarApk(gh, runId)
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    private fun soloCompilar() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        if (!guardarDatos(avisar = false)) return
        ocupado = true
        Thread {
            try {
                val (dueno, nombreRepo) = analizarUrlRepo(campoUrlRepo.text.toString())!!
                val gh = GitHub(token(), dueno, nombreRepo)
                decir("Arrancando la compilación del repositorio $nombreRepo.")
                val runId = gh.compilarYEsperar(gh.ramaDefecto()) { decir(it) }
                ultimaEjecucionId = runId
                descargarApk(gh, runId)
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    private fun revisarUltima() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        if (!guardarDatos(avisar = false)) return
        ocupado = true
        Thread {
            try {
                val (dueno, nombreRepo) = analizarUrlRepo(campoUrlRepo.text.toString())!!
                val gh = GitHub(token(), dueno, nombreRepo)
                val run = gh.ultimaEjecucion()
                    ?: throw Exception("Todavía no hay ninguna compilación en este repositorio.")
                ultimaEjecucionId = run.id
                decir("Última compilación: ${run.estadoEnEspanol()}.")
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    private fun descargarUltimo() {
        if (ocupado) { decir("Espera, estoy trabajando."); return }
        if (!guardarDatos(avisar = false)) return
        ocupado = true
        Thread {
            try {
                val (dueno, nombreRepo) = analizarUrlRepo(campoUrlRepo.text.toString())!!
                val gh = GitHub(token(), dueno, nombreRepo)
                var runId = ultimaEjecucionId
                if (runId == 0L) {
                    val run = gh.ultimaEjecucion()
                        ?: throw Exception("Todavía no hay ninguna compilación en este repositorio.")
                    runId = run.id
                    ultimaEjecucionId = runId
                }
                descargarApk(gh, runId)
            } catch (e: Exception) {
                decir("Algo salió mal. ${mensajeClaro(e)}")
            } finally {
                ocupado = false
            }
        }.start()
    }

    private fun token() = campoToken.text.toString().trim()

    private fun mensajeClaro(e: Exception): String {
        val m = e.message ?: "error desconocido"
        return when {
            m.contains("401") || m.contains("Bad credentials", true) ->
                "GitHub rechazó tu token. Revisa que esté bien pegado y que no haya vencido."
            m.contains("403") && m.contains("workflow", true) ->
                "Tu token no tiene permiso de workflow. Crea uno nuevo marcando repo y workflow."
            m.contains("404") ->
                "GitHub no encontró el repositorio o tu token no tiene acceso a él. Revisa el usuario y el nombre del repositorio."
            m.contains("422") ->
                "GitHub rechazó un archivo. Detalle: $m"
            else -> m
        }
    }

    // ---------------------------------------------------------------- ZIP

    /** Lee el ZIP y devuelve ruta -> bytes, quitando la carpeta raíz si viene una sola. */
    private fun leerZip(uri: Uri): Map<String, ByteArray> {
        val entrada = contentResolver.openInputStream(uri)
            ?: throw Exception("No pude abrir el ZIP.")
        val crudos = LinkedHashMap<String, ByteArray>()
        ZipInputStream(entrada).use { zip ->
            var e: ZipEntry? = zip.nextEntry
            while (e != null) {
                val nombre = e.name.replace('\\', '/')
                if (!e.isDirectory && esArchivoUtil(nombre)) {
                    val salida = ByteArrayOutputStream()
                    zip.copyTo(salida)
                    if (salida.size() > 25 * 1024 * 1024) {
                        throw Exception("El archivo $nombre es demasiado grande para subirlo así.")
                    }
                    crudos[nombre] = salida.toByteArray()
                }
                zip.closeEntry()
                e = zip.nextEntry
            }
        }
        // Si todo viene dentro de una sola carpeta, se quita ese prefijo.
        val prefijos = crudos.keys.map { it.substringBefore('/') }.toSet()
        val hayRaiz = crudos.keys.any { !it.contains('/') }
        val archivos = LinkedHashMap<String, ByteArray>()
        if (prefijos.size == 1 && !hayRaiz) {
            val prefijo = prefijos.first() + "/"
            for ((ruta, bytes) in crudos) archivos[ruta.removePrefix(prefijo)] = bytes
        } else {
            archivos.putAll(crudos)
        }
        // Si el proyecto no trae workflow, se agrega uno estándar para Android.
        // Si su workflow usa setup-android, también se cambia por el estándar:
        // ese paso suele fallar y el servidor de GitHub ya trae el Android SDK.
        val workflows = archivos.keys.filter { it.startsWith(".github/workflows/") }
        val usaSetupAndroid = workflows.any {
            String(archivos[it] ?: ByteArray(0)).contains("setup-android")
        }
        if (workflows.isEmpty() || usaSetupAndroid) {
            for (w in workflows) archivos.remove(w)
            archivos[".github/workflows/build.yml"] = WORKFLOW_ESTANDAR.toByteArray()
            if (usaSetupAndroid) {
                decir("El workflow de tu proyecto usaba un paso que suele fallar. Lo cambié por el workflow estándar que sí compila.")
            }
        }
        return archivos
    }

    private fun esArchivoUtil(ruta: String): Boolean {
        val partes = ruta.split('/')
        if (partes.any { it == ".git" || it == ".gradle" || it == "build" || it == "__MACOSX" }) return false
        if (ruta.endsWith("local.properties")) return false
        if (ruta.endsWith(".DS_Store")) return false
        return true
    }

    // ---------------------------------------------------------------- descargar APK

    private fun descargarApk(gh: GitHub, runId: Long) {
        decir("Compilación terminada bien. Descargando el APK.")
        val zipBytes = gh.descargarArtefacto(runId)
        val apkBytes = extraerApk(zipBytes)
            ?: throw Exception("La compilación no produjo ningún APK.")
        val nombre = gh.repo.trimEnd('.') + ".apk"
        val uri = guardarEnDescargas(nombre, apkBytes)
        decir("APK descargado y guardado en Descargas como $nombre. Abriendo el instalador.")
        runOnUiThread {
            try {
                val i = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(i)
            } catch (e: Exception) {
                decir("El APK quedó en Descargas. Ábrelo desde ahí para instalarlo.")
            }
        }
    }

    private fun extraerApk(zipBytes: ByteArray): ByteArray? {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var e: ZipEntry? = zip.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.endsWith(".apk", ignoreCase = true)) {
                    val salida = ByteArrayOutputStream()
                    zip.copyTo(salida)
                    return salida.toByteArray()
                }
                zip.closeEntry()
                e = zip.nextEntry
            }
        }
        return null
    }

    private fun guardarEnDescargas(nombre: String, bytes: ByteArray): Uri {
        val valores = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
        }
        val coleccion = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        else
            MediaStore.Files.getContentUri("external")
        val uri = contentResolver.insert(coleccion, valores)
            ?: throw Exception("No pude guardar el APK en Descargas.")
        contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: throw Exception("No pude guardar el APK en Descargas.")
        return uri
    }

    companion object {
        private val WORKFLOW_ESTANDAR = """
            name: Compilar APK

            on:
              push:
                branches: [ main ]
              workflow_dispatch:

            permissions:
              contents: write

            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4

                  - uses: actions/setup-java@v4
                    with:
                      distribution: temurin
                      java-version: 17

                  - uses: gradle/actions/setup-gradle@v4
                    with:
                      gradle-version: 8.7

                  - name: Compilar
                    run: gradle assembleDebug --no-daemon --stacktrace

                  - name: Ponerle su nombre al APK
                    run: |
                      NOMBRE=$(echo "${'$'}{{ github.event.repository.name }}" | sed 's/\.*${'$'}//')
                      cp app/build/outputs/apk/debug/app-debug.apk "${'$'}NOMBRE.apk"
                      echo "NOMBRE=${'$'}NOMBRE" >> "${'$'}GITHUB_ENV"

                  - name: Subir el APK
                    uses: actions/upload-artifact@v4
                    with:
                      name: ${'$'}{{ github.event.repository.name }}
                      path: "*.apk"

                  - name: Publicar el APK con su nombre, sin ZIP
                    env:
                      GH_TOKEN: ${'$'}{{ github.token }}
                    run: |
                      gh release create ultima-version "${'$'}NOMBRE.apk" --title "Última versión" --notes "APK compilado automáticamente." || gh release upload ultima-version "${'$'}NOMBRE.apk" --clobber
        """.trimIndent() + "\n"
    }
}

/** Cliente mínimo de la API de GitHub para subir código y compilar con Actions. */
class GitHub(private val token: String, private val usuario: String, val repo: String) {

    data class Ejecucion(val id: Long, val estado: String, val conclusion: String?) {
        fun estadoEnEspanol(): String = when {
            estado == "queued" -> "en cola"
            estado == "in_progress" -> "compilando todavía"
            conclusion == "success" -> "terminó bien"
            conclusion == "failure" -> "falló"
            conclusion == "cancelled" -> "fue cancelada"
            else -> "$estado ${conclusion ?: ""}".trim()
        }
    }

    private data class Respuesta(val codigo: Int, val texto: String, val bytes: ByteArray)

    /** Lee el registro del paso que falló y devuelve el error en palabras claras. */
    fun detalleError(runId: Long): String {
        val r = pedir("GET", "/repos/$usuario/$repo/actions/runs/$runId/jobs")
        if (r.codigo != 200) return ""
        val jobs = JSONObject(r.texto).optJSONArray("jobs") ?: return ""
        var jobId = 0L
        var pasoFallido = ""
        for (i in 0 until jobs.length()) {
            val job = jobs.getJSONObject(i)
            if (job.optString("conclusion") == "failure") {
                jobId = job.optLong("id")
                val pasos = job.optJSONArray("steps")
                if (pasos != null) {
                    for (j in 0 until pasos.length()) {
                        val paso = pasos.getJSONObject(j)
                        if (paso.optString("conclusion") == "failure") {
                            pasoFallido = paso.optString("name", "")
                        }
                    }
                }
            }
        }
        if (jobId == 0L) return ""
        val log = pedir("GET", "/repos/$usuario/$repo/actions/jobs/$jobId/logs")
        if (log.codigo != 200) {
            return if (pasoFallido.isNotEmpty()) "Falló el paso $pasoFallido." else ""
        }
        val claves = listOf("error:", "FAILED", "What went wrong", "Execution failed", "Could not", "Unresolved reference", "cannot find symbol")
        val lineas = log.texto.lines()
            .map { it.replace(Regex("^\\d{4}-\\d{2}-\\d{2}T[\\d:.]+Z\\s*"), "").trim() }
            .filter { linea -> claves.any { linea.contains(it, ignoreCase = true) } }
            .filter { !it.contains("deprecated", ignoreCase = true) }
            .distinct()
            .take(3)
        val base = if (pasoFallido.isNotEmpty()) "Falló el paso $pasoFallido." else "La compilación falló."
        return if (lineas.isEmpty()) base
        else base + " El error dice: " + lineas.joinToString(" ") { it.take(220) }
    }

    private fun pedir(metodo: String, ruta: String, cuerpo: JSONObject? = null): Respuesta {
        var url = URL("https://api.github.com$ruta")
        var redirecciones = 0
        while (true) {
            val con = url.openConnection() as HttpURLConnection
            con.requestMethod = metodo
            con.connectTimeout = 30000
            con.readTimeout = 120000
            con.instanceFollowRedirects = false
            // El token solo se manda a GitHub. Al descargar, GitHub redirige a
            // un enlace firmado de otro servidor que rechaza el token.
            if (url.host == "api.github.com") {
                con.setRequestProperty("Authorization", "Bearer $token")
            }
            con.setRequestProperty("Accept", "application/vnd.github+json")
            con.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            con.setRequestProperty("User-Agent", "CompiladorAccesible")
            if (cuerpo != null) {
                con.doOutput = true
                con.setRequestProperty("Content-Type", "application/json")
                con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            }
            val codigo = con.responseCode
            if (codigo in 301..308 && redirecciones < 5) {
                val destino = con.getHeaderField("Location") ?: break
                url = URL(destino)
                redirecciones++
                continue
            }
            val flujo = if (codigo in 200..299) con.inputStream else con.errorStream
            val bytes = flujo?.readBytes() ?: ByteArray(0)
            return Respuesta(codigo, String(bytes, Charsets.UTF_8), bytes)
        }
        throw Exception("GitHub redirigió demasiadas veces.")
    }

    private fun exigir(r: Respuesta, vararg codigos: Int): JSONObject {
        if (r.codigo !in codigos) {
            val detalle = try {
                JSONObject(r.texto).optString("message", r.texto)
            } catch (e: Exception) { r.texto }
            throw Exception("GitHub respondió ${r.codigo}: $detalle")
        }
        return if (r.texto.isBlank()) JSONObject() else JSONObject(r.texto)
    }

    private fun codificar(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** El repositorio lo crea el usuario en GitHub; aquí solo se comprueba y se devuelve su rama principal. */
    fun asegurarRepo(): String {
        val r = pedir("GET", "/repos/$usuario/$repo")
        if (r.codigo == 404) {
            throw Exception("Ese repositorio no existe o tu token no tiene acceso a él. Créalo con el botón Crear repositorio o revisa que la URL esté bien escrita.")
        }
        val datos = exigir(r, 200)
        val ramaDefecto = datos.optString("default_branch", "main").ifEmpty { "main" }
        // Si el repo está vacío, se inicializa con un README para poder subir el proyecto.
        val ref = pedir("GET", "/repos/$usuario/$repo/git/ref/heads/${codificar(ramaDefecto)}")
        if (ref.codigo == 404) {
            val cuerpo = JSONObject()
                .put("message", "Inicio")
                .put("content", Base64.encodeToString("# $repo\n".toByteArray(), Base64.NO_WRAP))
            exigir(pedir("PUT", "/repos/$usuario/$repo/contents/README.md", cuerpo), 200, 201)
            return "main"
        }
        return ramaDefecto
    }

    /** Todos los repositorios de la cuenta del token: nombre completo, URL y visibilidad. */
    fun listarRepos(): List<Triple<String, String, String>> {
        val resultado = mutableListOf<Triple<String, String, String>>()
        var pagina = 1
        while (pagina <= 5) {
            val r = pedir("GET", "/user/repos?per_page=100&page=$pagina&sort=updated")
            if (r.codigo != 200) exigir(r, 200)
            val lista = JSONArray(r.texto)
            if (lista.length() == 0) break
            for (i in 0 until lista.length()) {
                val repo = lista.getJSONObject(i)
                resultado.add(
                    Triple(
                        repo.optString("full_name", ""),
                        repo.optString("html_url", ""),
                        if (repo.optBoolean("private", false)) "privado" else "público"
                    )
                )
            }
            if (lista.length() < 100) break
            pagina++
        }
        return resultado
    }

    /** Crea un repositorio en la cuenta del token y devuelve su URL. */
    fun crearRepo(nombre: String, privado: Boolean): String {
        val cuerpo = JSONObject()
            .put("name", nombre)
            .put("private", privado)
            .put("auto_init", true)
            .put("description", "Repositorio creado con Compilador Accesible")
        val r = pedir("POST", "/user/repos", cuerpo)
        if (r.codigo == 422) {
            throw Exception("GitHub no creó el repositorio. Puede que ya exista uno con ese nombre; elige otro nombre o selecciónalo de tu lista.")
        }
        return exigir(r, 201).optString("html_url", "")
    }

    fun ramaDefecto(): String {
        val r = pedir("GET", "/repos/$usuario/$repo")
        if (r.codigo == 404) {
            throw Exception("Ese repositorio no existe o tu token no tiene acceso a él. Créalo con el botón Crear repositorio o revisa que la URL esté bien escrita.")
        }
        return exigir(r, 200).optString("default_branch", "main").ifEmpty { "main" }
    }

    /** Sube todos los archivos en un solo commit usando la API de Git. */
    fun subirArchivos(rama: String, archivos: Map<String, ByteArray>) {
        val ref = exigir(
            pedir("GET", "/repos/$usuario/$repo/git/ref/heads/${codificar(rama)}"), 200
        )
        val commitPadre = ref.getJSONObject("object").getString("sha")
        val commit = exigir(pedir("GET", "/repos/$usuario/$repo/git/commits/$commitPadre"), 200)
        val arbolBase = commit.getJSONObject("tree").getString("sha")

        val arbol = JSONArray()
        for ((ruta, bytes) in archivos) {
            val blob = exigir(
                pedir(
                    "POST", "/repos/$usuario/$repo/git/blobs",
                    JSONObject()
                        .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                        .put("encoding", "base64")
                ), 201
            )
            arbol.put(
                JSONObject()
                    .put("path", ruta)
                    .put("mode", "100644")
                    .put("type", "blob")
                    .put("sha", blob.getString("sha"))
            )
        }
        val nuevoArbol = exigir(
            pedir(
                "POST", "/repos/$usuario/$repo/git/trees",
                JSONObject().put("base_tree", arbolBase).put("tree", arbol)
            ), 201
        )
        val nuevoCommit = exigir(
            pedir(
                "POST", "/repos/$usuario/$repo/git/commits",
                JSONObject()
                    .put("message", "Proyecto subido con Compilador Accesible")
                    .put("tree", nuevoArbol.getString("sha"))
                    .put("parents", JSONArray().put(commitPadre))
            ), 201
        )
        exigir(
            pedir(
                "PATCH", "/repos/$usuario/$repo/git/refs/heads/${codificar(rama)}",
                JSONObject().put("sha", nuevoCommit.getString("sha")).put("force", false)
            ), 200
        )
    }

    fun ultimaEjecucion(): Ejecucion? {
        val r = pedir("GET", "/repos/$usuario/$repo/actions/runs?per_page=1")
        val datos = exigir(r, 200)
        val lista = datos.optJSONArray("workflow_runs") ?: return null
        if (lista.length() == 0) return null
        val run = lista.getJSONObject(0)
        return Ejecucion(
            run.getLong("id"),
            run.optString("status", ""),
            if (run.isNull("conclusion")) null else run.optString("conclusion")
        )
    }

    /** Arranca el workflow build.yml (o espera el que disparó la subida) y vigila hasta que termina. */
    fun compilarYEsperar(rama: String, avisar: (String) -> Unit): Long {
        // La subida ya pudo disparar una compilación; se espera un poco a que aparezca.
        var run: Ejecucion? = null
        for (intento in 1..6) {
            Thread.sleep(5000)
            run = ultimaEjecucion()
            if (run != null && run.estado != "completed") break
            if (intento == 3 && (run == null || run.estado == "completed")) {
                // No arrancó sola: se arranca a mano.
                val r = pedir(
                    "POST",
                    "/repos/$usuario/$repo/actions/workflows/build.yml/dispatches",
                    JSONObject().put("ref", rama)
                )
                if (r.codigo != 204) exigir(r, 204)
            }
        }
        if (run == null) throw Exception("La compilación no arrancó. Revisa que el repositorio tenga el archivo .github/workflows/build.yml.")
        var ultimoAviso = ""
        var minutos = 0
        while (run!!.estado != "completed") {
            val aviso = "Compilando. Estado: ${run.estadoEnEspanol()}."
            if (aviso != ultimoAviso) { avisar(aviso); ultimoAviso = aviso }
            Thread.sleep(15000)
            minutos++
            if (minutos > 80) throw Exception("La compilación lleva más de 20 minutos. Revisa el estado con el botón Revisar la última compilación.")
            run = ultimaEjecucion() ?: run
        }
        if (run.conclusion != "success") {
            val detalle = try { detalleError(run.id) } catch (e: Exception) { "" }
            throw Exception(
                "La compilación ${run.estadoEnEspanol()}." +
                    if (detalle.isNotEmpty()) " $detalle" else
                    " Entra a la pestaña Actions de tu repositorio para ver el error."
            )
        }
        return run.id
    }

    /** Descarga el primer artefacto de la ejecución (viene en ZIP). */
    fun descargarArtefacto(runId: Long): ByteArray {
        val datos = exigir(pedir("GET", "/repos/$usuario/$repo/actions/runs/$runId/artifacts"), 200)
        val lista = datos.optJSONArray("artifacts")
        if (lista == null || lista.length() == 0) {
            throw Exception("La compilación terminó pero no dejó ningún artefacto para descargar.")
        }
        val id = lista.getJSONObject(0).getLong("id")
        val r = pedir("GET", "/repos/$usuario/$repo/actions/artifacts/$id/zip")
        if (r.codigo !in 200..299) exigir(r, 200)
        return r.bytes
    }
}

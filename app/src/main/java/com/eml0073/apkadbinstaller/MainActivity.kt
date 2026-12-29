package com.eml0073.apkadbinstaller

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.FileKeyProvider
import io.github.rhythmcache.adb.io.RandomAccessSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var host: EditText
    private lateinit var pairPort: EditText
    private lateinit var code: EditText
    private lateinit var connectPort: EditText
    private lateinit var status: TextView
    private lateinit var selected: TextView
    private lateinit var deleteAfter: CheckBox
    private var apkUri: Uri? = null
    private val keyProvider by lazy { FileKeyProvider(File(filesDir, "adbkey")) }

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            apkUri = uri
            selected.text = uri.lastPathSegment ?: "APK seleccionado"
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri != null) {
            apkUri = uri
            selected.text = uri.lastPathSegment ?: "APK recibido"
        }
    }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setSingleLine(true)
        textSize = 16f
        setPadding(24, 12, 24, 12)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun heading(t: String) { content.addView(TextView(this).apply { text=t; textSize=21f; setPadding(0,20,0,8) }) }
        host = field("IP del dispositivo, por ejemplo 192.168.1.20")
        pairPort = field("Puerto de emparejamiento")
        code = field("Código de emparejamiento")
        connectPort = field("Puerto de depuración inalámbrica")
        selected = TextView(this).apply { text="Ningún APK seleccionado"; textSize=14f; setPadding(0,12,0,12) }
        status = TextView(this).apply { text="Preparado. Activa Depuración inalámbrica en Android."; textSize=14f; setPadding(0,18,0,18) }
        deleteAfter = CheckBox(this).apply { text="Eliminar el APK original después de instalarlo correctamente"; isChecked=false }
        heading("APK Installer")
        content.addView(TextView(this).apply { text="Instalación directa mediante ADB inalámbrico TLS. La aplicación puede abrirse sin conexión."; textSize=14f })
        heading("1. Emparejar ADB")
        content.addView(host); content.addView(pairPort); content.addView(code)
        content.addView(Button(this).apply { text="Emparejar"; setOnClickListener { pair() } })
        heading("2. Instalar APK")
        content.addView(connectPort)
        content.addView(Button(this).apply { text="Elegir APK"; setOnClickListener { picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) } })
        content.addView(selected); content.addView(deleteAfter)
        content.addView(Button(this).apply { text="Instalar mediante ADB"; setOnClickListener { install() } })
        heading("Estado")
        content.addView(status)
        scroll.addView(content); root.addView(scroll); setContentView(root)
    }

    private fun report(message: String) { runOnUiThread { status.text = message } }

    private fun pair() {
        val address=host.text.toString().trim()
        val port=pairPort.text.toString().toIntOrNull()
        val pin=code.text.toString().trim()
        if (address.isBlank() || port==null || pin.length!=6) { report("Comprueba la IP, el puerto y el código de seis dígitos."); return }
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                report("Emparejando…")
                val result=AdbClient.pairTls(address, port, pin, keyProvider)
                report(if (result.isSuccess) "Emparejamiento correcto. Ahora usa el puerto principal de Depuración inalámbrica." else "Error al emparejar: ${result.exceptionOrNull()?.message}")
            } catch (e: Exception) { report("Error ADB: ${e.message}") }
        }
    }

    private fun install() {
        val uri=apkUri
        val address=host.text.toString().trim()
        val port=connectPort.text.toString().toIntOrNull()
        if (uri==null) { report("Selecciona un APK primero."); return }
        if (address.isBlank() || port==null) { report("Introduce la IP y el puerto de conexión ADB."); return }
        val shouldDelete = deleteAfter.isChecked
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                report("Conectando por ADB TLS…")
                AdbClient.connectTls(address, port, keyProvider).use { client ->
                    val pfd=contentResolver.openFileDescriptor(uri, "r") ?: error("No se puede leer el archivo")
                    try {
                        val source=RandomAccessSource.of(pfd.fileDescriptor, pfd.statSize)
                        source.use { src ->
                            client.install.install(src, flags=listOf("-r")).collect { progress ->
                                report("Instalando: ${progress.percentage}% — ${progress.statusText}")
                            }
                        }
                    } finally { pfd.close() }
                }
                var deleted=false
                if (shouldDelete) {
                    deleted=try { contentResolver.delete(uri, null, null)>0 } catch (_: Exception) { false }
                }
                report(if (shouldDelete && !deleted) "Instalación terminada. Android no permitió borrar el APK original." else "Instalación terminada correctamente." + if (deleted) " APK original eliminado." else "")
                runOnUiThread {
                    apkUri=null
                    selected.text="Ningún APK seleccionado"
                }
            } catch (e: Exception) { report("Error de instalación: ${e.message}") }
        }
    }
}

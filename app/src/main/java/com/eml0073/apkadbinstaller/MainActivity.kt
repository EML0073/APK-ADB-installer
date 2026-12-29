package com.eml0073.apkadbinstaller

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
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
import java.net.NetworkInterface

class MainActivity : ComponentActivity() {
    private lateinit var host: EditText
    private lateinit var pairPort: EditText
    private lateinit var code: EditText
    private lateinit var connectPort: EditText
    private lateinit var status: TextView
    private lateinit var selected: TextView
    private lateinit var deleteAfter: CheckBox
    private var apkUri: Uri? = null
    private val discoveryListeners = mutableListOf<NsdManager.DiscoveryListener>()
    private var multicastLock: WifiManager.MulticastLock? = null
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
        restoreSavedDevice()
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setSingleLine(true)
        textSize = 15f
        setTextColor(Color.WHITE)
        setHintTextColor(Color.rgb(137, 151, 178))
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply {
            setColor(Color.rgb(31, 42, 64))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.rgb(54, 69, 98))
        }
    }

    private fun label(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(Color.rgb(172, 187, 215))
        setPadding(0, dp(12), 0, dp(6))
    }

    private fun heading(value: String, size: Float = 19f): TextView = TextView(this).apply {
        text = value
        textSize = size
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.rgb(244, 247, 255))
    }

    private fun buttonStyle(button: Button, primary: Boolean = false) {
        button.text = button.text.toString()
        button.textSize = 15f
        button.setTypeface(button.typeface, Typeface.BOLD)
        button.isAllCaps = false
        button.setTextColor(if (primary) Color.rgb(13, 19, 38) else Color.rgb(226, 233, 250))
        button.background = GradientDrawable().apply {
            setColor(if (primary) Color.rgb(145, 164, 255) else Color.rgb(39, 53, 79))
            cornerRadius = dp(14).toFloat()
            if (!primary) setStroke(dp(1), Color.rgb(65, 82, 116))
        }
        button.minimumHeight = dp(50)
        button.setPadding(dp(18), dp(10), dp(18), dp(10))
    }

    private fun buildUi() {
        host = field("Ej. 192.168.1.20")
        pairPort = field("Ej. 37123")
        code = field("Código de 6 dígitos")
        connectPort = field("Ej. 42123")
        selected = TextView(this).apply { text = "Ningún APK seleccionado" }
        deleteAfter = CheckBox(this)

        window.statusBarColor = Color.rgb(10, 15, 29)
        window.navigationBarColor = Color.rgb(10, 15, 29)
        window.decorView.systemUiVisibility = 0

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(10, 15, 29))
            isFillViewport = true
            clipToPadding = false
            setPadding(0, 0, 0, dp(20))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(28))
        }

        fun addSpace(height: Int = 14) {
            content.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
        }
        fun addCard(): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(18), dp(18), dp(18))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(21, 30, 49))
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), Color.rgb(39, 53, 78))
                }
            }
            content.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) })
            return card
        }
        fun addInput(parent: LinearLayout, caption: String, input: EditText) {
            parent.addView(label(caption))
            parent.addView(input, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
            ))
        }
        fun addAction(parent: LinearLayout, title: String, primary: Boolean = false, action: () -> Unit) {
            val button = Button(this).apply {
                text = title
                setOnClickListener { action() }
            }
            buttonStyle(button, primary)
            parent.addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { topMargin = dp(16) })
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(44, 58, 103), Color.rgb(29, 42, 72), Color.rgb(21, 30, 49))
            ).apply { cornerRadius = dp(22).toFloat() }
        }
        hero.addView(TextView(this).apply {
            text = "ADB  /  ANDROID"
            textSize = 11f
            letterSpacing = 0.14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(190, 204, 255))
        })
        hero.addView(heading("APK Installer", 28f), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) })
        hero.addView(TextView(this).apply {
            text = "Instala aplicaciones directamente mediante depuración inalámbrica."
            textSize = 14f
            setTextColor(Color.rgb(197, 208, 231))
            setPadding(0, dp(7), 0, 0)
        })
        content.addView(hero)
        addSpace(18)

        val connectionCard = addCard()
        connectionCard.addView(heading("01  ·  Conectar dispositivo"))
        connectionCard.addView(TextView(this).apply {
            text = "En este mismo móvil, ADB debe conectarse por localhost (127.0.0.1), no por la IP Wi-Fi del propio teléfono. La detección local lo configura automáticamente."
            textSize = 13f
            setTextColor(Color.rgb(160, 176, 205))
            setPadding(0, dp(7), 0, dp(5))
        })
        addAction(connectionCard, "Detectar este móvil automáticamente") { discoverLocalAdb() }
        addAction(connectionCard, "Buscar otros móviles en la red") { discoverNetworkAdb() }
        addInput(connectionCard, "Dirección IP (detección automática)", host)
        addInput(connectionCard, "Puerto de emparejamiento", pairPort)
        addInput(connectionCard, "Código de 6 dígitos", code)
        addAction(connectionCard, "Emparejar dispositivo", action = { pair() })

        val installCard = addCard()
        installCard.addView(heading("02  ·  Instalar APK"))
        installCard.addView(TextView(this).apply {
            text = "Después de emparejar, introduce el puerto principal que muestra Depuración inalámbrica."
            textSize = 13f
            setTextColor(Color.rgb(160, 176, 205))
            setPadding(0, dp(7), 0, dp(5))
        })
        addInput(installCard, "Puerto de conexión", connectPort)

        val chooseButton = Button(this).apply {
            text = "＋   Elegir archivo APK"
            setOnClickListener {
                picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
            }
        }
        buttonStyle(chooseButton)
        installCard.addView(chooseButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(16) })

        val filePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(13, 21, 37))
                cornerRadius = dp(14).toFloat()
            }
        }
        filePanel.addView(TextView(this).apply {
            text = "ARCHIVO SELECCIONADO"
            textSize = 10f
            letterSpacing = 0.08f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(133, 153, 191))
        })
        selected.setTextColor(Color.rgb(235, 240, 252))
        selected.textSize = 13f
        selected.setPadding(0, dp(6), 0, 0)
        filePanel.addView(selected)
        installCard.addView(filePanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        deleteAfter.text = "Borrar el archivo APK después de instalarlo"
        deleteAfter.textSize = 13f
        deleteAfter.setTextColor(Color.rgb(190, 202, 225))
        deleteAfter.buttonTintList = android.content.res.ColorStateList.valueOf(Color.rgb(145, 164, 255))
        deleteAfter.setPadding(0, dp(8), 0, 0)
        installCard.addView(deleteAfter)
        addAction(installCard, "Instalar aplicación", primary = true, action = { install() })

        val statusCard = addCard()
        statusCard.addView(heading("Estado"))
        status = TextView(this).apply {
            text = "Listo para empezar. Empareja tu dispositivo para continuar."
            textSize = 13f
            setTextColor(Color.rgb(185, 202, 231))
            setPadding(0, dp(8), 0, 0)
        }
        statusCard.addView(status)

        content.addView(TextView(this).apply {
            text = "APK Installer  ·  Instalación local mediante ADB"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(104, 119, 148))
            setPadding(0, dp(6), 0, dp(8))
        })
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun localIpAddresses(): Set<String> {
        val addresses = mutableSetOf<String>()
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return addresses
        while (interfaces.hasMoreElements()) {
            val networkInterface = interfaces.nextElement()
            if (!networkInterface.isUp || networkInterface.isLoopback) continue
            val inetAddresses = networkInterface.inetAddresses
            while (inetAddresses.hasMoreElements()) {
                val address = inetAddresses.nextElement()
                if (!address.isLoopbackAddress && !address.isLinkLocalAddress) {
                    addresses.add(address.hostAddress.substringBefore("%"))
                }
            }
        }
        return addresses
    }

    private fun stopLocalDiscovery() {
        val manager = getSystemService(Context.NSD_SERVICE) as NsdManager
        discoveryListeners.toList().forEach { listener ->
            try { manager.stopServiceDiscovery(listener) } catch (_: Exception) {}
        }
        discoveryListeners.clear()
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {}
        multicastLock = null
    }

    private fun discoverLocalAdb() {
        stopLocalDiscovery()
        val localAddresses = try { localIpAddresses() } catch (_: Exception) { emptySet() }
        if (localAddresses.isEmpty()) {
            report("No se ha podido detectar una dirección de red local. Activa Wi-Fi y vuelve a intentarlo.")
            return
        }

        val manager = getSystemService(Context.NSD_SERVICE) as NsdManager
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("APKInstallerAdbDiscovery").apply {
            setReferenceCounted(false)
            acquire()
        }
        val found = mutableSetOf<String>()
        report("Buscando los servicios ADB de este móvil…")

        fun discover(type: String, field: EditText, label: String) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    report("No se pudo iniciar la detección ADB (código $errorCode).")
                    try { manager.stopServiceDiscovery(this) } catch (_: Exception) {}
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    try { manager.stopServiceDiscovery(this) } catch (_: Exception) {}
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!serviceInfo.serviceType.contains(type)) return
                    try {
                        manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val address = info.host?.hostAddress?.substringBefore("%") ?: return
                                if (address !in localAddresses) return
                                synchronized(found) { found.add(label) }
                                runOnUiThread {
                                    host.setText("127.0.0.1")
                                    field.setText(info.port.toString())
                                    report("$label detectado. Usaremos localhost:127.0.0.1:${info.port} para conectar con el ADB de este mismo móvil.")
                                }
                            }
                        })
                    } catch (_: Exception) {}
                }
            }
            discoveryListeners.add(listener)
            try {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (e: Exception) {
                report("Error al buscar $label: ${e.message}")
            }
        }

        discover("_adb-tls-pairing._tcp.", pairPort, "Puerto de emparejamiento")
        discover("_adb-tls-connect._tcp.", connectPort, "Puerto ADB de conexión")

        lifecycleScope.launch {
            kotlinx.coroutines.delay(15000)
            stopLocalDiscovery()
            val result = synchronized(found) { found.toList() }
            if (result.isEmpty()) {
                report("No se encontró el servicio ADB de este móvil. Comprueba que Depuración inalámbrica está activada y que la pantalla de emparejamiento está abierta. Si el fabricante no anuncia el servicio local por mDNS, Android no permite obtener ese puerto automáticamente desde una app normal.")
            } else {
                report("Detección terminada. ${result.joinToString(" y ")}. Introduce el código que muestra Android y pulsa Emparejar si aún no lo has hecho.")
            }
        }
    }

    private fun discoverNetworkAdb() {
        stopLocalDiscovery()
        val manager = getSystemService(Context.NSD_SERVICE) as NsdManager
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("APKInstallerNetworkDiscovery").apply {
            setReferenceCounted(false)
            acquire()
        }

        // Cada dirección puede anunciar un servicio de emparejamiento y otro de conexión.
        val devices = linkedMapOf<String, MutableMap<String, Int>>()
        report("Buscando móviles Android con Depuración inalámbrica en esta red…")

        fun discover(type: String, portKey: String) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    report("No se pudo iniciar la búsqueda de dispositivos (código $errorCode).")
                    try { manager.stopServiceDiscovery(this) } catch (_: Exception) {}
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    try { manager.stopServiceDiscovery(this) } catch (_: Exception) {}
                }
                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!serviceInfo.serviceType.contains(type)) return
                    try {
                        manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val address = info.host?.hostAddress?.substringBefore("%") ?: return
                                if (address.contains(":")) return // La conexión TLS ADB de esta versión usa IPv4.
                                synchronized(devices) {
                                    val ports = devices.getOrPut(address) { linkedMapOf() }
                                    ports[portKey] = info.port
                                }
                            }
                        })
                    } catch (_: Exception) {}
                }
            }
            discoveryListeners.add(listener)
            try {
                manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (e: Exception) {
                report("Error buscando servicios ADB: ${e.message}")
            }
        }

        discover("_adb-tls-pairing._tcp.", "pair")
        discover("_adb-tls-connect._tcp.", "connect")

        lifecycleScope.launch {
            kotlinx.coroutines.delay(12000)
            stopLocalDiscovery()
            val snapshot = synchronized(devices) {
                devices.map { (address, ports) -> address to ports.toMap() }
            }
            if (snapshot.isEmpty()) {
                report("No se encontraron móviles. Comprueba que están en la misma Wi-Fi y que tienen activada Depuración inalámbrica. Algunos routers aíslan los dispositivos y pueden impedir que se detecten.")
                return@launch
            }

            val options = snapshot.map { (address, ports) ->
                buildString {
                    append(address)
                    append("  ·  ")
                    append(ports["pair"]?.let { "Emparejamiento $it" } ?: "Sin puerto de emparejamiento")
                    append("  ·  ")
                    append(ports["connect"]?.let { "ADB $it" } ?: "Sin puerto ADB")
                }
            }.toTypedArray()

            runOnUiThread {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Dispositivos encontrados (${snapshot.size})")
                    .setItems(options) { _, which ->
                        val (address, ports) = snapshot[which]
                        host.setText(address)
                        ports["pair"]?.let { pairPort.setText(it.toString()) }
                        ports["connect"]?.let { connectPort.setText(it.toString()) }
                        report("Dispositivo seleccionado: $address. Si aún no está emparejado, introduce el código que muestra ese móvil.")
                    }
                    .setNegativeButton("Cerrar", null)
                    .show()
            }
        }
    }

    private fun report(message: String) { runOnUiThread { status.text = message } }

    // Si la IP introducida pertenece a este teléfono, usa loopback. Así evitamos
    // intentar entrar al propio adbd por la interfaz Wi-Fi, que puede rechazarlo.
    private fun resolveAdbHost(address: String): String {
        val value = address.trim()
        if (value == "localhost" || value == "127.0.0.1") return "127.0.0.1"
        val ownAddresses = try { localIpAddresses() } catch (_: Exception) { emptySet() }
        return if (value in ownAddresses) "127.0.0.1" else value
    }

    // FileKeyProvider conserva la misma clave ADB entre reinicios y actualizaciones.
    // También recordamos el último dispositivo para reutilizar esa autorización.
    private fun saveDevice(address: String, port: Int?) {
        getSharedPreferences("adb_device", MODE_PRIVATE).edit().apply {
            putString("host", address)
            if (port != null) putInt("connect_port", port) else remove("connect_port")
            apply()
        }
    }

    private fun restoreSavedDevice() {
        val prefs = getSharedPreferences("adb_device", MODE_PRIVATE)
        val savedHost = prefs.getString("host", null)
        val savedPort = prefs.getInt("connect_port", -1)
        if (!savedHost.isNullOrBlank()) {
            host.setText(savedHost)
            if (savedPort in 1..65535) connectPort.setText(savedPort.toString())
            report("Dispositivo recordado: $savedHost. No necesitas volver a emparejarlo si Android conserva la autorización. Si el puerto cambia, actualízalo mediante la detección.")
        }
    }

    private fun pair() {
        val enteredAddress=host.text.toString().trim()
        val address=resolveAdbHost(enteredAddress)
        val port=pairPort.text.toString().toIntOrNull()
        val pin=code.text.toString().trim()
        if (enteredAddress.isBlank() || port==null || pin.length!=6) { report("Comprueba la IP, el puerto y el código de seis dígitos."); return }
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                report("Emparejando por ADB TLS en $address:$port…")
                val result=AdbClient.pairTls(address, port, pin, keyProvider)
                if (result.isSuccess) {
                    runOnUiThread { host.setText(address) }
                    saveDevice(address, connectPort.text.toString().toIntOrNull())
                    report("Emparejamiento correcto. Dispositivo y clave guardados. La próxima vez no necesitarás el código si Android mantiene la autorización. Ahora usa el puerto principal de Depuración inalámbrica.")
                } else {
                    report("Error al emparejar: ${result.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) { report("Error ADB: ${e.message}") }
        }
    }

    private fun install() {
        val uri=apkUri
        val enteredAddress=host.text.toString().trim()
        val address=resolveAdbHost(enteredAddress)
        val port=connectPort.text.toString().toIntOrNull()
        if (uri==null) { report("Selecciona un APK primero."); return }
        if (enteredAddress.isBlank() || port==null) { report("Introduce la IP y el puerto de conexión ADB."); return }
        val shouldDelete = deleteAfter.isChecked
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                report("Conectando por ADB TLS a $address:$port…")
                AdbClient.connectTls(address, port, keyProvider).use { client ->
                    runOnUiThread { host.setText(address) }
                    saveDevice(address, port)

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

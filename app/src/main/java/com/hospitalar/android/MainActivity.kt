package com.hospitalar.android

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import com.google.ar.core.*
import com.hospitalar.android.ar.ArScannerView
import com.hospitalar.android.data.model.ClinicalRecord
import com.hospitalar.android.data.model.LocalLogin
import com.hospitalar.android.error.UnauthorizedException
import com.hospitalar.android.security.LoginSession
import com.hospitalar.android.service.AuthService
import com.hospitalar.android.service.PatientRecordService
import com.hospitalar.android.service.QrScanService
import com.hospitalar.android.ui.CardPainter
import com.hospitalar.android.ui.PatientRecordDialog
import com.hospitalar.android.util.EndpointPolicy
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var scanner: ArScannerView
    private lateinit var login: LoginSession
    private lateinit var status: TextView
    private lateinit var message: TextView
    private lateinit var patientTitle: TextView
    private lateinit var modules: LinearLayout
    private lateinit var pages: TextView
    private lateinit var previous: Button
    private lateinit var next: Button
    private lateinit var refresh: Button
    private lateinit var fullRecord: Button
    private lateinit var historyFiles: Button
    private lateinit var account: TextView
    private lateinit var sessionButton: Button
    private var recordDialog: PatientRecordDialog?=null
    private val requests = Executors.newSingleThreadExecutor()
    private val preferences by lazy { getSharedPreferences("connection",MODE_PRIVATE) }
    private var session: Session? = null
    private var installRequested = false
    private var cameraPermissionRequested = false
    private var running = false
    private var requestId = 0
    private var currentQr: String? = null
    private var record: ClinicalRecord? = null
    private var moduleIndex = 0
    private var pageIndex = 0
    private var settingsOpen = false
    private var loginOpen = false
    private var loginAttempt = 0
    private val mint=Color.rgb(72,224,180)
    private val ink=Color.rgb(9,25,34)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (BuildConfig.DEBUG) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        login=LoginSession(this)
        createUi()
        scanner.qrSizeMeters=preferences.getFloat("qrSize",0.1f)
        if (preferences.getString("api","").isNullOrBlank()) scanner.post { settings() }
        else scanner.post { promptLogin() }
    }
    private fun createUi() {
        val root=FrameLayout(this).apply { setBackgroundColor(ink) }
        scanner=ArScannerView(this,{ qr ->
            scanner.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            Toast.makeText(this,"QR leído. Consultando la cama…",Toast.LENGTH_SHORT).show()
            load(qr)
        }) { status.text=it }
        root.addView(scanner,FrameLayout.LayoutParams(-1,-1))
        val overlay=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        // Insets apply to the overlay, leaving the AR camera's projection at its actual surface dimensions.
        overlay.setOnApplyWindowInsetsListener { view,insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            insets
        }
        root.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        val header=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(12),dp(20),dp(14)); background=background(0xE6091922.toInt(),0f) }
        val heading=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        heading.addView(label("HOSPITAL AR",21,mint,true),LinearLayout.LayoutParams(0,-2,1f))
        sessionButton=button("Ingresar") { if(login.profile==null) promptLogin() else closeSession() }
        heading.addView(sessionButton)
        heading.addView(button("Ajustes") { settings() })
        header.addView(heading)
        account=label("",13,Color.WHITE,true); header.addView(account)
        status=label("Iniciando cámara…",13,Color.WHITE)
        header.addView(status)
        overlay.addView(header)
        overlay.addView(View(this),LinearLayout.LayoutParams(-1,0,1f))
        val bottom=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(12),dp(16),dp(12))
            background=background(0xF0091922.toInt(),20f)
        }
        patientTitle=label("Escaneá una cama",20,Color.WHITE,true); bottom.addView(patientTitle)
        message=label("La ficha se consulta al servidor y se muestra sobre el QR.",13,Color.LTGRAY)
        bottom.addView(message)
        modules=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        bottom.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; addView(modules) })
        val pagination=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
        previous=button("Anterior") { pageIndex--; updateCard() }
        next=button("Siguiente") { pageIndex++; updateCard() }
        pages=label("",12,Color.LTGRAY).apply { gravity=Gravity.CENTER }
        pagination.addView(previous); pagination.addView(pages,LinearLayout.LayoutParams(0,-2,1f)); pagination.addView(next)
        bottom.addView(pagination)
        val actions=LinearLayout(this)
        fullRecord=button("Ver ficha") { showRecord() }
        refresh=button("Actualizar") { currentQr?.let(::load) }
        actions.addView(fullRecord,LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(refresh,LinearLayout.LayoutParams(0,-2,1f))
        actions.addView(button("Nuevo QR") { clear(); scanner.reset() },LinearLayout.LayoutParams(0,-2,1f))
        bottom.addView(actions)
        historyFiles=button("Historia clínica y archivos") { showHistory() }
        bottom.addView(historyFiles)
        overlay.addView(bottom)
        setContentView(root)
        showSession()
        clear()
    }
    private fun load(qr: String) {
        if(qr!=currentQr) { recordDialog?.close(); recordDialog=null }
        val id=++requestId
        currentQr=qr; record=null; scanner.setCard(null)
        patientTitle.text="Consultando cama…"; message.text="Buscando la ficha actual en el servidor."
        modules.removeAllViews(); updateCard()
        val base=preferences.getString("api","").orEmpty()
        if (base.isBlank()) { message.text="Configurá la URL de la API en Ajustes."; return }
        login.obtenerToken { token,error ->
            if (id != requestId || isDestroyed) return@obtenerToken
            if (error != null) { patientTitle.text="Sesión requerida"; message.text=error; showSession(); promptLogin(); return@obtenerToken }
            requests.execute {
                try {
                    val result=QrScanService(EndpointPolicy.validar(base,BuildConfig.DEBUG)).escanear(qr,token)
                    runOnUiThread {
                        if (id != requestId || isDestroyed) return@runOnUiThread
                        record=result; moduleIndex=0; pageIndex=0
                        patientTitle.text="${result.bed} · ${result.name}"
                        message.text=result.location.ifBlank { "Ficha recibida del servidor" }
                        result.modules.forEachIndexed { index,module ->
                            modules.addView(button(module.title) {
                                moduleIndex=index; pageIndex=0; updateCard()
                            })
                        }
                        updateCard()
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        if (id != requestId || isDestroyed) return@runOnUiThread
                        patientTitle.text="No se pudo cargar la ficha"
                        message.text=failureText(e)
                        refresh.isEnabled=true
                        if(e is UnauthorizedException) { login.cerrar(); showSession(); promptLogin() }
                    }
                }
            }
        }
    }
    private fun showSession() {
        val user=login.profile
        account.text=if(user==null) "Sin sesión iniciada" else "${user.name} · ${user.roleLabel}"
        account.setTextColor(if(user==null) Color.LTGRAY else Color.WHITE)
        sessionButton.text=if(user==null) "Ingresar" else "Salir"
        historyFiles.text=if(user?.medical==false) "Notas de enfermería y archivos" else "Historia clínica y archivos"
    }
    private fun closeSession() {
        loginAttempt++; login.cerrar(); showSession(); clear(); scanner.reset()
        Toast.makeText(this,"Sesión cerrada",Toast.LENGTH_SHORT).show()
    }
    /** Confirma el perfil con el servidor antes de habilitar la sesión. */
    private fun openSession(auth: AuthService,token: String,local: LocalLogin?,attempt: Int) {
        val user=auth.perfilActual(token)
        runOnUiThread {
            if(isDestroyed || attempt!=loginAttempt) return@runOnUiThread
            login.abrir(user,local); showSession()
            val qr=currentQr
            if(qr!=null) load(qr) else message.text="Sesión iniciada. Enfocá el QR de una cama."
        }
    }
    private fun promptLogin() {
        if(loginOpen || settingsOpen || isDestroyed || login.profile!=null) return
        val base=preferences.getString("api","").orEmpty()
        if(base.isBlank()) { settings(); return }
        val issuer=preferences.getString("issuer","").orEmpty()
        if(issuer.isNotBlank()) { startOidc(issuer,preferences.getString("client","hospital-ar-mobile").orEmpty()); return }
        loginOpen=true
        val attempt=++loginAttempt
        val body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(24),dp(8),dp(24),dp(8)) }
        val username=EditText(this).apply {
            hint="Usuario"; setSingleLine(true); setTextColor(Color.WHITE)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val password=EditText(this).apply {
            hint="Contraseña"; setSingleLine(true); setTextColor(Color.WHITE)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val errorLabel=label("",13,Color.rgb(255,158,147))
        body.addView(username); body.addView(password); body.addView(errorLabel)
        val dialog=AlertDialog.Builder(this).setTitle("Iniciar sesión")
            .setMessage("Ingresá con tu usuario de Médico o Enfermero.")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton("Ingresar",null).setNegativeButton("Cancelar",null).create()
        if(!BuildConfig.DEBUG) dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.setOnDismissListener { loginOpen=false; if(login.profile==null && attempt==loginAttempt) loginAttempt++ }
        dialog.setOnShowListener {
            val submit=dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            submit.setOnClickListener {
                val user=username.text.toString().trim(); val secret=password.text.toString()
                if(user.isBlank() || secret.isBlank()) { errorLabel.text="Ingresá usuario y contraseña."; return@setOnClickListener }
                submit.isEnabled=false; errorLabel.text=""
                requests.execute {
                    try {
                        val auth=AuthService(EndpointPolicy.validar(base,BuildConfig.DEBUG))
                        val session=auth.iniciarSesion(user,secret)
                        openSession(auth,session.token,session,attempt)
                        runOnUiThread { if(!isDestroyed && attempt==loginAttempt) dialog.dismiss() }
                    } catch(e: Exception) {
                        runOnUiThread { if(!isDestroyed && attempt==loginAttempt) {
                            submit.isEnabled=true; password.text.clear(); errorLabel.text=failureText(e)
                        } }
                    }
                }
            }
        }
        dialog.show()
    }
    private fun startOidc(issuer: String,client: String) {
        loginAttempt++
        login.iniciarOidc(issuer,client) { error -> runOnUiThread { if(!isDestroyed) message.text=error } }
    }
    private fun failureText(e: Exception)=when(e) {
        is java.io.IOException -> "Sin conexión con la API. Revisá la URL, la red Wi-Fi y que el backend esté iniciado."
        is IllegalStateException, is IllegalArgumentException -> e.message ?: "Respuesta inválida."
        else -> "El servidor devolvió una respuesta inválida."
    }
    private fun updateCard() {
        val data=record
        val available=data!=null
        previous.isEnabled=false; next.isEnabled=false
        fullRecord.isEnabled=available; refresh.isEnabled=currentQr!=null
        historyFiles.isEnabled=data?.patientId!=null
        if (data==null) { pages.text=""; return }
        val count=CardPainter.pages(data,moduleIndex).size
        pageIndex=pageIndex.coerceIn(0,count-1)
        pages.text="${pageIndex+1} / $count"
        previous.isEnabled=pageIndex>0; next.isEnabled=pageIndex<count-1
        for (i in 0 until modules.childCount)
            (modules.getChildAt(i) as Button).setTextColor(if(i==moduleIndex) mint else Color.WHITE)
        scanner.setCard(CardPainter.draw(data,moduleIndex,pageIndex))
    }
    private fun clear() {
        recordDialog?.close(); recordDialog=null
        requestId++; currentQr=null; record=null; moduleIndex=0; pageIndex=0
        patientTitle.text="Escaneá una cama"
        message.text="Enfocá el QR completo, incluido su margen blanco."
        modules.removeAllViews(); scanner.setCard(null); updateCard()
    }
    private fun showRecord() {
        val data=record ?: return
        val body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(24),dp(12),dp(24),dp(24)) }
        body.addView(label(data.demographics,16,Color.WHITE))
        body.addView(label(data.location,14,Color.LTGRAY))
        data.modules.forEach {
            body.addView(label(it.title,19,mint,true).apply { setPadding(0,dp(20),0,dp(8)) })
            body.addView(label(it.body,16,Color.WHITE))
        }
        body.addView(label("Actualizado: ${data.updated}",12,Color.LTGRAY))
        AlertDialog.Builder(this).setTitle("${data.bed} · ${data.name}")
            .setView(ScrollView(this).apply { addView(body) }).setPositiveButton("Cerrar",null).show()
    }
    private fun showHistory() {
        val data=record ?: return
        val id=data.patientId ?: return
        val base=EndpointPolicy.validar(preferences.getString("api","").orEmpty(),BuildConfig.DEBUG)
        recordDialog?.close()
        recordDialog=PatientRecordDialog(this,PatientRecordService(base),login.profile?.medical==true,login::obtenerToken).also { it.show(id,data.name) }
    }
    private fun settings() {
        if(settingsOpen || isDestroyed) return
        settingsOpen=true
        val body=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(24),dp(4),dp(24),dp(12)) }
        fun input(title:String,value:String,hintText:String):EditText {
            body.addView(label(title,14,mint,true).apply { setPadding(0,dp(16),0,0) })
            return EditText(this).apply {
                setSingleLine(true); setText(value); hint=hintText; setTextColor(Color.WHITE)
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                body.addView(this)
            }
        }
        val api=input("URL de la API",preferences.getString("api","").orEmpty(),"http://IP_DE_LA_PC:8080/api/v1")
        val size=input("Lado del QR con margen blanco (cm)","${preferences.getFloat("qrSize",0.1f)*100f}","10")
        size.inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        body.addView(label("Usá el QR descargado del administrador. El tamaño físico debe coincidir con esta medida.",13,Color.LTGRAY))
        val issuer=input("Proveedor OIDC (opcional para backend local)",preferences.getString("issuer","").orEmpty(),"https://servidor/realms/hospital-ar")
        val client=input("Cliente OIDC",preferences.getString("client","hospital-ar-mobile").orEmpty(),"hospital-ar-mobile")
        body.addView(label("Sin proveedor OIDC se ingresa con usuario y contraseña del backend local. Usalo sólo en la red privada de la demostración. La sesión se conserva mientras la app está abierta.",13,Color.LTGRAY))
        body.addView(button("Cerrar sesión") { closeSession() })
        val errorLabel=label("",13,Color.rgb(255,158,147)); body.addView(errorLabel)
        fun save():Boolean = try {
            val normalized=EndpointPolicy.validar(api.text.toString(),BuildConfig.DEBUG)
            val meters=size.text.toString().replace(',','.').toFloat()/100f
            require(meters.isFinite() && meters in 0.02f..1f) { "El lado del QR debe estar entre 2 y 100 cm." }
            val rawIssuer=issuer.text.toString().trim().trimEnd('/')
            val oidc=if(rawIssuer.isBlank()) "" else EndpointPolicy.validar(rawIssuer,false)
            require(client.text.isNotBlank()) { "Ingresá el cliente OIDC." }
            val changed=normalized!=preferences.getString("api","") || oidc!=preferences.getString("issuer","") ||
                client.text.toString().trim()!=preferences.getString("client","hospital-ar-mobile")
            preferences.edit().putString("api",normalized).putFloat("qrSize",meters)
                .putString("issuer",oidc).putString("client",client.text.toString().trim()).apply()
            if(changed) { loginAttempt++; login.cerrar(); showSession() }
            scanner.qrSizeMeters=meters
            clear(); scanner.reset(); true
        } catch(e:Exception) { errorLabel.text=e.message; false }
        val dialog=AlertDialog.Builder(this).setTitle("Conexión y cámara · ${BuildConfig.VERSION_NAME}")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton("Guardar",null).setNegativeButton("Cerrar",null)
            .setNeutralButton("Iniciar sesión",null).create()
        dialog.setOnDismissListener { settingsOpen=false }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if(save()) { settingsOpen=false; dialog.dismiss(); promptLogin() }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                if(save()) {
                    login.cerrar(); showSession(); settingsOpen=false
                    dialog.dismiss(); promptLogin()
                }
            }
        }
        dialog.show()
    }
    override fun onResume() {
        super.onResume()
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            if(!cameraPermissionRequested) {
                cameraPermissionRequested=true
                requestPermissions(arrayOf(Manifest.permission.CAMERA),11)
            }
            return
        }
        startAr()
    }
    private fun startAr() {
        try {
            if(session==null) {
                if(ArCoreApk.getInstance().requestInstall(this,!installRequested)==ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested=true; return
                }
                session=Session(this).apply {
                    configure(Config(this).apply { focusMode=Config.FocusMode.AUTO; planeFindingMode=Config.PlaneFindingMode.DISABLED })
                }
            }
            if(!running) { scanner.resumeSession(session!!); running=true }
        } catch(_:Exception) {
            status.text="Cámara AR no disponible"
            message.text="Verificá que el celular sea compatible con ARCore, tenga Google Play Services para RA actualizado y la cámara esté libre."
        }
    }
    override fun onPause() {
        if(running) { scanner.pauseSession(); running=false }
        super.onPause()
    }
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==11 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) startAr()
        else { status.text="Permiso de cámara requerido"; message.text="Habilitá Cámara en los ajustes de esta app y volvé a abrirla." }
    }
    @Deprecated("Activity result used by AppAuth")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==LoginSession.REQUEST) login.completarOidc(data) { error ->
            runOnUiThread {
                if(isDestroyed) return@runOnUiThread
                if(error!=null) { message.text=error; return@runOnUiThread }
                val attempt=loginAttempt
                val base=preferences.getString("api","").orEmpty()
                login.obtenerToken { token,failure ->
                    if(token==null) { message.text=failure ?: "No se pudo obtener la sesión."; return@obtenerToken }
                    requests.execute {
                        try { openSession(AuthService(EndpointPolicy.validar(base,BuildConfig.DEBUG)),token,null,attempt) }
                        catch(e: Exception) { runOnUiThread { if(!isDestroyed && attempt==loginAttempt) {
                            login.cerrar(); showSession(); message.text=failureText(e)
                        } } }
                    }
                }
            }
        }
    }
    override fun onDestroy() {
        recordDialog?.close(); recordDialog=null
        requestId++; requests.shutdownNow(); scanner.close(); session?.close(); login.liberar()
        super.onDestroy()
    }
    private fun label(text:String,size:Int,color:Int,bold:Boolean=false)=TextView(this).apply {
        this.text=text; textSize=size.toFloat(); setTextColor(color)
        if(bold) setTypeface(typeface,Typeface.BOLD)
        setPadding(0,dp(4),0,dp(4))
    }
    private fun button(text:String,click:()->Unit)=Button(this).apply {
        this.text=text; textSize=12f; isAllCaps=false; setTextColor(Color.WHITE)
        minWidth=0; minimumWidth=0; setPadding(dp(12),dp(4),dp(12),dp(4))
        backgroundTintList=android.content.res.ColorStateList.valueOf(Color.rgb(27,51,64))
        setOnClickListener { click() }
    }
    private fun background(color:Int,radius:Float)=GradientDrawable().apply { setColor(color); cornerRadius=dp(radius.toInt()).toFloat() }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
}

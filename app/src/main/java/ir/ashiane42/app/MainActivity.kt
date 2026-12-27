package ir.ashiane42.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val base = "http://192.168.4.1"
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var detailText: TextView
    private lateinit var lastText: TextView
    private lateinit var resultText: TextView
    private lateinit var testButton: Button
    private lateinit var openButton: Button
    private var web: WebView? = null
    private var lastSuccess = "هنوز ارتباط موفقی ثبت نشده است"
    private var lastFailure = "بدون خطا"
    private var connected = false

    private val green = Color.rgb(16, 63, 57)
    private val mint = Color.rgb(231, 245, 240)
    private val ink = Color.rgb(27, 39, 48)
    private val muted = Color.rgb(105, 119, 128)
    private val red = Color.rgb(178, 53, 53)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(value: String, size: Float, color: Int = ink, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_RTL
        }

    private fun button(label: String, primary: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(if (primary) Color.WHITE else green)
            setBackgroundColor(if (primary) green else mint)
            setOnClickListener { action() }
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        setBackgroundColor(Color.WHITE)
        elevation = dp(2).toFloat()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 0, 0, dp(12))
        }
    }

    private fun showHome() {
        web = null
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(245, 247, 248))
            setPadding(dp(16), dp(24), dp(16), dp(18))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(20))
            setBackgroundColor(green)
        }
        header.addView(text("آشیانه ۴۲", 24f, Color.WHITE, true))
        header.addView(text("اپلیکیشن اختصاصی دستگاه جوجه‌کشی", 13f, Color.rgb(210, 232, 224)))
        root.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        val connection = card()
        connection.addView(text("وضعیت اتصال به دستگاه", 17f, ink, true))
        statusText = text("بررسی نشده", 20f, muted, true)
        statusText.setPadding(0, dp(10), 0, dp(5))
        connection.addView(statusText)
        detailText = text("گوشی را به شبکه Wi-Fi با نام Incubator-42 متصل کنید.", 13f, muted)
        connection.addView(detailText)
        lastText = text(lastSuccess, 12f, muted)
        lastText.setPadding(0, dp(12), 0, dp(4))
        connection.addView(lastText)
        connection.addView(text("آخرین خطا:", 12f, muted, true))
        resultText = text(lastFailure, 12f, red)
        connection.addView(resultText)
        root.addView(connection)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        testButton = button("تست اتصال به ESP32", true) { testConnection() }
        openButton = button("باز کردن پنل دستگاه", false) { openDashboard() }
        openButton.isEnabled = connected
        actions.addView(testButton, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        actions.addView(openButton, LinearLayout.LayoutParams(-1, -2))
        root.addView(actions)

        val note = card()
        note.addView(text("راهنمای اتصال", 15f, ink, true))
        note.addView(text(
            "۱) از تنظیمات Wi-Fi گوشی به شبکه Incubator-42 وصل شوید.\n" +
            "۲) اگر اندروید پیام «این شبکه اینترنت ندارد» نشان داد، گزینه ماندن روی همین شبکه را انتخاب کنید.\n" +
            "۳) در صورت درخواست رمز، رمز اختصاصی Access Point دستگاه را وارد کنید.\n" +
            "۴) تست اتصال را اجرا کنید. برنامه پاسخ واقعی مسیر /state را بررسی می‌کند.",
            12f, muted
        ))
        note.addView(text(
            "نکته: رمز شبکه در Firmware به‌صورت تصادفی ساخته و در حافظه ESP32 ذخیره می‌شود؛ آن را از خروجی Serial هنگام راه‌اندازی برد بردارید.",
            12f, red
        ).apply { setPadding(0, dp(10), 0, 0) })
        root.addView(note)
        root.addView(text("نسخه ۱.۰ · ارتباط محلی بدون اینترنت", 11f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
    }

    private fun testConnection() {
        testButton.isEnabled = false
        statusText.text = "در حال آزمایش…"
        statusText.setTextColor(muted)
        detailText.text = "درخواست HTTP به $base/state"
        resultText.text = "در حال بررسی"
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$base/state").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 3500
                    useCaches = false
                    setRequestProperty("Cache-Control", "no-cache")
                }
                val code = conn.responseCode
                if (code != 200) throw Exception("پاسخ HTTP نامعتبر: $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (!json.has("mode") || !json.has("s") || !json.has("id")) {
                    throw Exception("پاسخ دریافت شد اما ساختار JSON با Firmware آشیانه ۴۲ مطابقت ندارد.")
                }
                val mode = json.optInt("mode", -1)
                val sim = json.optInt("sim", 1) == 1
                val sensorOk = json.optInt("ok", 0) == 1
                val controllerStatus = json.optString("s", "نامشخص")
                val temp = json.optDouble("t", Double.NaN)
                val hum = json.optDouble("h", Double.NaN)
                val stamp = SimpleDateFormat("yyyy/MM/dd  HH:mm:ss", Locale.getDefault()).format(Date())
                connected = true
                lastSuccess = "آخرین ارتباط موفق: $stamp"
                lastFailure = "بدون خطا"
                runOnUiThread {
                    statusText.text = if (sim) "شبکه متصل · حالت شبیه‌سازی" else "ارتباط با برد برقرار است"
                    statusText.setTextColor(if (sim) Color.rgb(175, 112, 22) else Color.rgb(22, 134, 107))
                    detailText.text = "پاسخ /state دریافت شد · وضعیت کنترلر: $controllerStatus · MODE=$mode"
                    lastText.text = lastSuccess
                    resultText.text = if (sensorOk) {
                        "سنسور معتبر · دما ${"%.1f".format(Locale.US, temp)}°C · رطوبت ${"%.1f".format(Locale.US, hum)}٪"
                    } else "ارتباط شبکه برقرار است، اما داده سنسور معتبر نیست."
                    resultText.setTextColor(if (sensorOk) Color.rgb(22, 134, 107) else red)
                    openButton.isEnabled = true
                    testButton.isEnabled = true
                }
            } catch (e: Exception) {
                connected = false
                lastFailure = when {
                    e is java.net.UnknownHostException -> "آدرس دستگاه پیدا نشد."
                    e is java.net.SocketTimeoutException -> "مهلت پاسخ تمام شد؛ Wi-Fi و روشن بودن برد را بررسی کنید."
                    e is java.net.ConnectException -> "اتصال رد شد؛ دستگاه یا وب‌سرور در دسترس نیست."
                    else -> e.message ?: "خطای ناشناخته"
                }
                runOnUiThread {
                    statusText.text = "اتصال برقرار نشد"
                    statusText.setTextColor(red)
                    detailText.text = "به Incubator-42 وصل شوید و دوباره تست کنید."
                    resultText.text = lastFailure
                    resultText.setTextColor(red)
                    openButton.isEnabled = false
                    testButton.isEnabled = true
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun openDashboard() {
        if (!connected) {
            Toast.makeText(this, "ابتدا تست اتصال موفق انجام دهید.", Toast.LENGTH_SHORT).show()
            return
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setBackgroundColor(green)
        }
        val back = button("بازگشت", false) { showHome() }
        val title = text("پنل زنده آشیانه ۴۲", 14f, Color.WHITE, true)
        val backup = button("پشتیبان", false) { exportPanelData() }
        bar.addView(back, LinearLayout.LayoutParams(dp(82), -2))
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        bar.addView(backup, LinearLayout.LayoutParams(dp(92), -2).apply { marginStart = dp(5) })
        layout.addView(bar)
        val view = WebView(this)
        web = view
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.loadsImagesAutomatically = true
        view.settings.allowFileAccess = false
        view.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return true
                return !(url.scheme == "http" && url.host == "192.168.4.1")
            }
            override fun onReceivedError(v: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    Toast.makeText(this@MainActivity, "بارگذاری پنل ناموفق بود؛ اتصال را دوباره بررسی کنید.", Toast.LENGTH_LONG).show()
                }
            }
        }
        view.loadUrl("$base/")
        layout.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(layout)
    }


    private fun exportPanelData() {
        val current = web
        if (current == null) {
            Toast.makeText(this, "ابتدا پنل دستگاه را باز کنید.", Toast.LENGTH_SHORT).show()
            return
        }
        current.evaluateJavascript(
            "(function(){var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);o[k]=localStorage.getItem(k);}return JSON.stringify({app:'Ashiane42',exportedAt:new Date().toISOString(),localStorage:o});})()"
        ) { encoded ->
            try {
                val payload = org.json.JSONTokener(encoded).nextValue() as? String
                    ?: throw IllegalStateException("داده پشتیبان قابل خواندن نیست.")
                val name = "Ashiane42-backup-" +
                    java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".json"
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Ashiane42")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("ساخت فایل در پوشه دانلود ممکن نشد.")
                contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(payload.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("فایل برای نوشتن باز نشد.")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    contentResolver.update(uri, done, null, null)
                }
                Toast.makeText(this, "پشتیبان در Downloads/Ashiane42 ذخیره شد.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "خطا در ذخیره پشتیبان: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        val current = web
        if (current != null && current.canGoBack()) current.goBack() else showHome()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}

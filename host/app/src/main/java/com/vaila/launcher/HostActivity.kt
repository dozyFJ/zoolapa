package com.vaila.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.IOException

/**
 * ZooLapa Host: local PHP + MariaDB host (XAMPP analog).
 * Home: start/stop the server, run a site straight from a git link.
 * Preview: shows the running site. Bottom dock switches between the two.
 */
class HostActivity : Activity() {

    private val red = Color.parseColor("#D32F2F")
    private val redDark = Color.parseColor("#B71C1C")
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var home: ScrollView
    private lateinit var preview: LinearLayout
    private lateinit var web: WebView
    private lateinit var dockHome: TextView
    private lateinit var dockPreview: TextView
    private lateinit var phpView: TextView
    private lateinit var dbView: TextView
    private lateinit var statusView: TextView
    private lateinit var logView: TextView
    private lateinit var urlBox: EditText
    private lateinit var tokenBox: EditText
    private lateinit var runBtn: Button

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun button(text: String, filled: Boolean, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setTextColor(if (filled) Color.WHITE else red)
        b.setBackgroundColor(if (filled) red else Color.parseColor("#FFEBEE"))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        return b
    }

    private fun label(text: String, size: Float, bold: Boolean, color: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("host", MODE_PRIVATE)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#FFFBFA"))

        // ---- top bar
        val top = TextView(this)
        top.text = "🐾 ЗооЛапа Хост"
        top.textSize = 20f
        top.setTypeface(top.typeface, Typeface.BOLD)
        top.setTextColor(Color.WHITE)
        top.setBackgroundColor(red)
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(16), dp(14), dp(16), dp(14))
        root.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ---- content area
        val content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- home page
        home = ScrollView(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(16), dp(16), dp(24))
        home.addView(box)
        content.addView(home, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        box.addView(label("Локальный хост: PHP + MariaDB", 16f, true, Color.parseColor("#1F1A1A")))
        phpView = label("", 15f, false, Color.GRAY)
        dbView = label("", 15f, false, Color.GRAY)
        statusView = label("", 13f, false, Color.parseColor("#534341"))
        box.addView(phpView)
        box.addView(dbView)
        box.addView(statusView)

        box.addView(button("▶ Запустить сервер", true) { ServerService.start(this, false) })
        box.addView(button("■ Остановить сервер", false) { ServerService.stop(this) })

        val gitTitle = label("Запуск из git-ссылки", 16f, true, Color.parseColor("#1F1A1A"))
        gitTitle.setPadding(0, dp(20), 0, dp(4))
        box.addView(gitTitle)
        box.addView(label("Репозиторий владелец/имя или полная ссылка. Если в нём есть папка htdocs, берётся она, иначе весь репозиторий. Для приватного нужен токен.", 12f, false, Color.GRAY))
        urlBox = EditText(this)
        urlBox.hint = "dozyFJ/zoolapa"
        urlBox.isSingleLine = true
        urlBox.setText(prefs.getString("url", ""))
        box.addView(urlBox)
        tokenBox = EditText(this)
        tokenBox.hint = "токен GitHub (если репозиторий приватный)"
        tokenBox.isSingleLine = true
        tokenBox.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        tokenBox.setText(prefs.getString("token", ""))
        box.addView(tokenBox)
        runBtn = button("⬇ Скачать и запустить", true) { runFromGit() }
        box.addView(runBtn)
        box.addView(button("🎨 Применить тему Limo Board (без токена)", false) { applyTheme() })
        logView = label("", 12f, false, Color.parseColor("#534341"))
        logView.setPadding(0, dp(8), 0, 0)
        logView.setTextIsSelectable(true)
        box.addView(logView)

        val more = label("Ещё", 16f, true, Color.parseColor("#1F1A1A"))
        more.setPadding(0, dp(20), 0, 0)
        box.addView(more)
        box.addView(button("Классический экран: установка OpenCart, ИИ, терминал, GitHub", false) {
            startActivity(Intent(this, MainActivity::class.java))
        })

        // ---- preview page
        preview = LinearLayout(this)
        preview.orientation = LinearLayout.VERTICAL
        preview.visibility = View.GONE
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(Color.parseColor("#FFEBEE"))
        bar.setPadding(dp(8), dp(4), dp(8), dp(4))
        val addr = label("http://127.0.0.1:${Stack.HTTP_PORT}/", 13f, false, Color.parseColor("#534341"))
        addr.gravity = Gravity.CENTER_VERTICAL
        bar.addView(addr, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val reload = Button(this)
        reload.text = "⟳"
        reload.setOnClickListener { loadPreview() }
        bar.addView(reload)
        val browser = Button(this)
        browser.text = "↗"
        browser.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("http://127.0.0.1:${Stack.HTTP_PORT}/")))
            } catch (e: Exception) {
                Toast.makeText(this, "Нет браузера", Toast.LENGTH_SHORT).show()
            }
        }
        bar.addView(browser)
        preview.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        preview.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        content.addView(preview, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // ---- dock
        val dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.setBackgroundColor(red)
        dockHome = dockItem("🏠\nГлавная") { showPage(false) }
        dockPreview = dockItem("👁\nПоказ") { showPage(true) }
        dock.addView(dockHome, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dock.addView(dockPreview, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(dock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(root)
        showPage(false)

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
    }

    private fun dockItem(text: String, onClick: () -> Unit): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = 12f
        t.gravity = Gravity.CENTER
        t.setTextColor(Color.WHITE)
        t.setPadding(0, dp(10), 0, dp(10))
        t.setOnClickListener { onClick() }
        return t
    }

    private fun showPage(showPreview: Boolean) {
        home.visibility = if (showPreview) View.GONE else View.VISIBLE
        preview.visibility = if (showPreview) View.VISIBLE else View.GONE
        dockHome.setBackgroundColor(if (showPreview) red else redDark)
        dockPreview.setBackgroundColor(if (showPreview) redDark else red)
        if (showPreview) loadPreview()
    }

    private fun loadPreview() {
        if (!ServerService.phpRunning()) {
            web.loadData("<html><body style='font-family:sans-serif;padding:24px'><h3>Сервер выключен</h3><p>Открой «Главная» и нажми «Запустить сервер».</p></body></html>", "text/html; charset=utf-8", "UTF-8")
        } else {
            web.loadUrl("http://127.0.0.1:${Stack.HTTP_PORT}/")
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (preview.visibility == View.VISIBLE && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun refresh() {
        val php = ServerService.phpRunning()
        val db = ServerService.dbRunning()
        phpView.text = if (php) "● PHP: порт ${Stack.HTTP_PORT}" else "○ PHP: выключен"
        dbView.text = if (db) "● MariaDB: порт ${Stack.MYSQL_PORT}" else "○ MariaDB: выключена"
        phpView.setTextColor(if (php) Color.parseColor("#2E7D32") else Color.GRAY)
        dbView.setTextColor(if (db) Color.parseColor("#2E7D32") else Color.GRAY)
        statusView.text = ServerService.status
    }

    private fun say(msg: String) {
        runOnUiThread { logView.text = msg }
    }

    private fun waitFor(seconds: Int, cond: () -> Boolean): Boolean {
        var i = 0
        while (i < seconds * 2) {
            if (cond()) return true
            Thread.sleep(500)
            i++
        }
        return cond()
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim().removeSuffix("/")
        if (t.isEmpty()) throw IOException("Введи ссылку или владелец/репозиторий")
        if (t.startsWith("http://") || t.startsWith("https://")) return if (t.endsWith(".git")) t else "$t.git"
        if (t.startsWith("github.com/")) return "https://$t.git"
        if (!Regex("^[\\w.-]+/[\\w.-]+$").matches(t)) throw IOException("Формат: владелец/репозиторий, например dozyFJ/zoolapa")
        return "https://github.com/$t.git"
    }

    private fun runFromGit() {
        val rawUrl = urlBox.text.toString()
        val token = tokenBox.text.toString().trim()
        getSharedPreferences("host", MODE_PRIVATE).edit().putString("url", rawUrl).putString("token", token).apply()
        runBtn.isEnabled = false
        Thread {
            try {
                val st = Stack(this)
                val url = normalizeUrl(rawUrl)
                val gitBin = File(st.bin, "git")
                if (!gitBin.exists()) throw IOException("В этой сборке нет git")
                say("Скачиваю репозиторий…")
                val dir = File(st.tmp, "clone")
                dir.deleteRecursively()
                st.tmp.mkdirs()
                val cmd = ArrayList<String>()
                cmd.add(gitBin.path)
                if (token.isNotEmpty()) {
                    val auth = android.util.Base64.encodeToString("x-access-token:$token".toByteArray(), android.util.Base64.NO_WRAP)
                    cmd.add("-c"); cmd.add("http.extraHeader=Authorization: Basic $auth")
                }
                cmd.add("clone"); cmd.add("--depth"); cmd.add("1"); cmd.add(url); cmd.add(dir.path)
                val pb = ProcessBuilder(cmd).directory(st.base).redirectErrorStream(true)
                pb.environment().clear()
                for (kv in st.shellEnv()) {
                    val i = kv.indexOf('=')
                    pb.environment()[kv.substring(0, i)] = kv.substring(i + 1)
                }
                val p = pb.start()
                val out = p.inputStream.bufferedReader().readText()
                val code = p.waitFor()
                if (code != 0) {
                    var clean = out
                    if (token.isNotEmpty()) clean = clean.replace(token, "***")
                    throw IOException("git clone: код $code\n" + clean.takeLast(600))
                }

                val inner = File(dir, "htdocs")
                val src = if (inner.isDirectory) inner else dir
                say("Копирую файлы сайта…")
                val prev = File(st.base, "htdocs.prev")
                prev.deleteRecursively()
                if (st.htdocs.exists()) {
                    if (!st.htdocs.renameTo(prev)) st.htdocs.deleteRecursively()
                }
                src.copyRecursively(st.htdocs, true)
                File(st.htdocs, ".git").deleteRecursively()

                if (!ServerService.phpRunning()) {
                    say("Запускаю сервер…")
                    ServerService.start(this, false)
                }
                val sql = File(dir, "db/opencart.sql")
                if (sql.exists()) {
                    say("Жду базу данных…")
                    if (!waitFor(90) { ServerService.dbRunning() }) throw IOException("MariaDB не запустилась. Смотри логи в классическом экране.")
                    Thread.sleep(2000)
                    say("Загружаю базу из репозитория…")
                    val log = File(st.logs, "host-import.log")
                    val ip = st.env(ProcessBuilder(File(st.bin, "mariadb").path, "-h", "127.0.0.1", "-P", Stack.MYSQL_PORT.toString(), "-u", "root", Stack.DB_NAME))
                        .redirectInput(sql).redirectErrorStream(true).redirectOutput(log).start()
                    if (ip.waitFor() != 0) throw IOException("База не загрузилась. Файлы сайта уже обновлены. Лог: ${log.path}")
                }
                say("Жду PHP…")
                if (!waitFor(90) { ServerService.phpRunning() }) throw IOException("PHP не запустился")
                dir.deleteRecursively()
                say("Готово: сайт запущен. Открываю «Показ».")
                runOnUiThread { showPage(true) }
            } catch (e: Exception) {
                say("Ошибка: " + (e.message ?: e.toString()))
            } finally {
                runOnUiThread { runBtn.isEnabled = true }
            }
        }.start()
    }

    /** One tap: overlay the public Limo Board theme (branch "theme") onto the installed site and apply db/seed.sql. */
    private fun applyTheme() {
        runBtn.isEnabled = false
        Thread {
            try {
                val st = Stack(this)
                val gitBin = File(st.bin, "git")
                if (!gitBin.exists()) throw IOException("В этой сборке нет git")
                if (!File(st.htdocs, "index.php").exists()) throw IOException("Сначала установи OpenCart")
                say("Скачиваю тему…")
                val dir = File(st.tmp, "theme")
                dir.deleteRecursively()
                st.tmp.mkdirs()
                val cmd = listOf(gitBin.path, "clone", "--depth", "1", "--branch", "theme", "https://github.com/dozyFJ/zoolapa.git", dir.path)
                val pb = ProcessBuilder(cmd).directory(st.base).redirectErrorStream(true)
                pb.environment().clear()
                for (kv in st.shellEnv()) {
                    val i = kv.indexOf('=')
                    pb.environment()[kv.substring(0, i)] = kv.substring(i + 1)
                }
                val p = pb.start()
                val out = p.inputStream.bufferedReader().readText()
                if (p.waitFor() != 0) throw IOException("git clone: " + out.takeLast(500))
                val src = File(dir, "htdocs")
                if (!src.isDirectory) throw IOException("В ветке theme нет папки htdocs")
                say("Накладываю тему…")
                src.copyRecursively(st.htdocs, true)
                st.clearCache()
                val sql = File(dir, "db/seed.sql")
                if (sql.exists()) {
                    if (!ServerService.dbRunning()) {
                        say("Запускаю сервер…")
                        ServerService.start(this, false)
                        if (!waitFor(90) { ServerService.dbRunning() }) throw IOException("MariaDB не запустилась")
                        Thread.sleep(2000)
                    }
                    say("Применяю рубрики и объявления…")
                    val log = File(st.logs, "host-seed.log")
                    val ip = st.env(ProcessBuilder(File(st.bin, "mariadb").path, "-h", "127.0.0.1", "-P", Stack.MYSQL_PORT.toString(), "-u", "root", Stack.DB_NAME))
                        .redirectInput(sql).redirectErrorStream(true).redirectOutput(log).start()
                    if (ip.waitFor() != 0) throw IOException("seed.sql не применился. Лог: ${log.path}")
                }
                if (!ServerService.phpRunning()) ServerService.start(this, false)
                if (!waitFor(90) { ServerService.phpRunning() }) throw IOException("PHP не запустился")
                dir.deleteRecursively()
                say("Тема применена. Открываю «Показ».")
                runOnUiThread { showPage(true) }
            } catch (e: Exception) {
                say("Ошибка: " + (e.message ?: e.toString()))
            } finally {
                runOnUiThread { runBtn.isEnabled = true }
            }
        }.start()
    }
}

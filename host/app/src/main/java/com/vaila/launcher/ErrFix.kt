package com.vaila.launcher

import java.io.File

/**
 * OpenCart 4.0.x predates PHP 8.4+: its own error handler prints deprecation
 * notices on every page. Re-applies two idempotent patches before PHP starts,
 * so it also works after a site was replaced from a git repository.
 */
object ErrFix {
    fun apply(htdocs: File) {
        try {
            val startup = File(htdocs, "system/startup.php")
            if (startup.exists()) {
                val s = startup.readText()
                if (s.contains("error_reporting(E_ALL);")) {
                    startup.writeText(s.replace("error_reporting(E_ALL);", "error_reporting(E_ALL & ~E_DEPRECATED & ~E_USER_DEPRECATED);"))
                }
            }
            val fw = File(htdocs, "system/framework.php")
            if (fw.exists()) {
                val s = fw.readText()
                if (!s.contains("error_reporting() & (int)")) {
                    val re = Regex("set_error_handler\\(function\\s*\\([^)]*\\\$code[^)]*\\)[^{]*\\{")
                    val out = re.replaceFirst(s) { m ->
                        m.value + "\n\tif (!(error_reporting() & (int)\$code)) { return false; }"
                    }
                    if (out != s) fw.writeText(out)
                }
            }
        } catch (_: Exception) {
        }
    }
}

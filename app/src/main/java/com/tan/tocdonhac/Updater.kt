package com.tan.tocdonhac

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cập nhật app từ GitHub Releases của chính repo đã build ra app.
 * (Repo được ghi vào app lúc build qua BuildConfig.UPDATE_REPO.)
 */
object Updater {

    class Release(val run: Int, val title: String, val notes: String, val apkUrl: String, val size: Long)

    class NotFound : Exception()

    val repo: String get() = BuildConfig.UPDATE_REPO
    val currentRun: Int get() = BuildConfig.BUILD_RUN

    /** Lấy bản phát hành mới nhất. Ném NotFound nếu repo riêng tư hoặc chưa có bản phát hành. */
    fun fetchLatest(): Release {
        val conn = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "TocDoNhac-App")
        try {
            val code = conn.responseCode
            if (code == 404) throw NotFound()
            if (code !in 200..299) throw Exception("HTTP $code")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val run = tag.filter { it.isDigit() }.toIntOrNull() ?: 0
            var apk = ""
            var size = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apk = a.optString("browser_download_url")
                        size = a.optLong("size")
                        break
                    }
                }
            }
            if (apk.isEmpty()) throw NotFound()
            return Release(run, json.optString("name", tag), json.optString("body", ""), apk, size)
        } finally {
            conn.disconnect()
        }
    }

    /** Tải file APK, báo tiến độ 0..100. Trả về false nếu bị hủy. */
    fun download(url: String, dest: File, onProgress: (Int) -> Unit, cancelled: () -> Boolean): Boolean {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "TocDoNhac-App")
        try {
            if (conn.responseCode !in 200..299) throw Exception("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled()) return false
                        val r = input.read(buf)
                        if (r < 0) break
                        output.write(buf, 0, r)
                        done += r
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                        }
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) throw Exception("Không lưu được file")
            return true
        } finally {
            conn.disconnect()
            if (tmp.exists() && !dest.exists()) tmp.delete()
        }
    }
}

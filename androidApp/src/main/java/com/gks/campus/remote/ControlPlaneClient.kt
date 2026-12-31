package com.gks.campus.remote

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.gks.campus.BuildConfig
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class RemoteAnnouncement(
    val id: Long = 0,
    val title: String = "",
    val body: String = "",
    val level: String = "info",
    val pinned: Boolean = false,
    val publishedAt: String = "",
    val expiresAt: String? = null,
)

data class AnnouncementResponse(val items: List<RemoteAnnouncement> = emptyList())

data class AnnouncementFetch(
    val notModified: Boolean,
    val etag: String?,
    val items: List<RemoteAnnouncement> = emptyList(),
)

data class UpdateManifest(
    val hasUpdate: Boolean = false,
    val versionCode: Int = 0,
    val versionName: String = "",
    val notes: String = "",
    val apkUrl: String = "",
    val sizeBytes: Long = 0,
    val sha256: String = "",
    val signingCertSha256: String = "",
    val publishedAt: String = "",
)

data class StatsPayload(
    val appVersionCode: Int,
    val appVersionName: String,
    val androidApi: Int,
    val day: String,
    val dailyToken: String,
    val idempotencyKey: String,
    val events: Map<String, Int>,
)

data class RemoteCheckResult(
    val announcements: List<RemoteAnnouncement>? = null,
    val announcementsEtag: String? = null,
    val update: UpdateManifest? = null,
    val reachable: Boolean = false,
    val message: String = "",
)

sealed class UpdateVerification {
    data class Verified(val file: File) : UpdateVerification()
    data class Rejected(val reason: String) : UpdateVerification()
}

class ControlPlaneClient(context: Context) {
    private val appContext = context.applicationContext
    private val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private fun allowedBase(): Boolean {
        if (baseUrl.isBlank() || baseUrl.contains("example.invalid")) return false
        return if (BuildConfig.DEBUG) baseUrl.startsWith("https://") || baseUrl.startsWith("http://10.0.2.2") || baseUrl.startsWith("http://127.0.0.1")
        else baseUrl.startsWith("https://")
    }

    fun checkUpdate(versionCode: Int = BuildConfig.VERSION_CODE): UpdateManifest? {
        if (!allowedBase()) return null
        val request = Request.Builder()
            .url("$baseUrl/api/v1/app/update?versionCode=$versionCode&channel=stable")
            .header("Accept", "application/json")
            .header("X-Gks-Client", "android")
            .get().build()
        client.newCall(request).execute().use { response ->
            if (response.code == 204) return null
            if (!response.isSuccessful) throw IllegalStateException("update HTTP ${response.code}")
            val text = response.body?.string().orEmpty()
            val obj = JsonParser.parseString(text).asJsonObject
            if (obj.get("hasUpdate")?.asBoolean != true) return null
            val m = gson.fromJson(text, UpdateManifest::class.java)
            if (m.versionCode > versionCode && isHex64(m.sha256) && m.sizeBytes > 0 && m.apkUrl.isNotBlank()) return m
            return null
        }
    }

    fun fetchAnnouncements(etag: String?): AnnouncementFetch {
        if (!allowedBase()) throw IllegalStateException("control plane is not configured")
        val b = Request.Builder()
            .url("$baseUrl/api/v1/announcements")
            .header("Accept", "application/json")
            .header("X-Gks-Client", "android")
        if (!etag.isNullOrBlank()) b.header("If-None-Match", etag)
        client.newCall(b.build()).execute().use { response ->
            if (response.code == 304) return AnnouncementFetch(notModified = true, etag = etag)
            if (!response.isSuccessful) throw IllegalStateException("announcements HTTP ${response.code}")
            val text = response.body?.string().orEmpty()
            val parsed = gson.fromJson(text, AnnouncementResponse::class.java)
            return AnnouncementFetch(notModified = false, etag = response.header("ETag"), items = parsed.items.take(30))
        }
    }

    fun checkRemote(currentVersionCode: Int, etag: String?): RemoteCheckResult {
        if (!allowedBase()) return RemoteCheckResult(reachable = false, message = "尚未配置可用的服务地址")
        var reachable = false
        var message = ""
        var announcements: List<RemoteAnnouncement>? = null
        var newEtag: String? = null
        var update: UpdateManifest? = null
        try {
            val a = fetchAnnouncements(etag)
            reachable = true
            newEtag = a.etag
            if (!a.notModified) announcements = a.items
        } catch (e: Exception) {
            message = "公告暂不可用（${e.javaClass.simpleName}）"
            Log.w("GksRemote", "announcements_failed type=${e.javaClass.simpleName}")
        }
        try {
            update = checkUpdate(currentVersionCode)
            reachable = reachable || allowedBase()
        } catch (e: Exception) {
            if (message.isEmpty()) message = "更新检查暂不可用（${e.javaClass.simpleName}）"
            Log.w("GksRemote", "update_failed type=${e.javaClass.simpleName}")
        }
        return RemoteCheckResult(announcements, newEtag, update, reachable, message)
    }

    fun sendStats(payload: StatsPayload): Boolean {
        if (!allowedBase()) return false
        val json = gson.toJson(payload)
        val request = Request.Builder()
            .url("$baseUrl/api/v1/stats/batch")
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("X-Gks-Client", "android")
            .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 202) return true
            Log.w("GksRemote", "stats_rejected http=${response.code}")
            return false
        }
    }

    /** Downloads and checks hash, size, package/version and the signing cert of the installed app. */
    fun downloadAndVerify(update: UpdateManifest): UpdateVerification {
        if (!allowedBase()) return UpdateVerification.Rejected("尚未配置可用的服务地址")
        val expectedUrl = update.apkUrl.trim()
        val scheme = Uri.parse(expectedUrl).scheme
        val debugLocal = BuildConfig.DEBUG && (expectedUrl.startsWith("http://10.0.2.2") || expectedUrl.startsWith("http://127.0.0.1"))
        if (scheme != "https" && !debugLocal) return UpdateVerification.Rejected("更新地址必须是 HTTPS")
        if (!isHex64(update.sha256) || update.sizeBytes <= 0 || update.versionCode <= BuildConfig.VERSION_CODE) {
            return UpdateVerification.Rejected("更新清单字段不合法")
        }
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val tmp = File(dir, "gks-update.apk.tmp")
        val dest = File(dir, "gks-update.apk")
        try {
            val req = Request.Builder().url(expectedUrl).header("Accept", "application/vnd.android.package-archive").get().build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return UpdateVerification.Rejected("下载失败（HTTP ${response.code}）")
                val body = response.body ?: return UpdateVerification.Rejected("下载响应为空")
                tmp.delete()
                tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            if (tmp.length() != update.sizeBytes) return UpdateVerification.Rejected("APK 大小与更新清单不一致")
            if (sha256File(tmp) != update.sha256.lowercase()) return UpdateVerification.Rejected("APK 校验失败，已拒绝安装")
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) return UpdateVerification.Rejected("无法保存已下载的 APK")
        } catch (e: Exception) {
            tmp.delete()
            Log.w("GksUpdate", "download_exception type=${e.javaClass.simpleName} msg=${e.message?.take(120)}")
            return UpdateVerification.Rejected("下载中断，未安装任何内容")
        }
        val pkgInfo = try {
            appContext.packageManager.getPackageArchiveInfo(dest.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: Exception) {
            null
        } ?: return UpdateVerification.Rejected("下载文件不是有效的 Android 安装包")
        if (pkgInfo.packageName != appContext.packageName) return UpdateVerification.Rejected("安装包不属于本应用")
        val archiveVersion = if (Build.VERSION.SDK_INT >= 28) pkgInfo.longVersionCode else pkgInfo.versionCode.toLong()
        if (archiveVersion <= BuildConfig.VERSION_CODE.toLong()) return UpdateVerification.Rejected("安装包版本不高于当前版本")
        val expectedSigner = installedSignerDigest() ?: return UpdateVerification.Rejected("无法读取当前应用签名")
        val archiveSigner = archiveSignerDigest(dest) ?: return UpdateVerification.Rejected("安装包缺少签名信息")
        if (!expectedSigner.equals(archiveSigner, ignoreCase = true)) return UpdateVerification.Rejected("安装包签名与当前应用不一致")
        if (!expectedSigner.equals(update.signingCertSha256.replace(":", ""), ignoreCase = true)) {
            return UpdateVerification.Rejected("更新清单的签名指纹与当前应用不一致")
        }
        return UpdateVerification.Verified(dest)
    }

    fun installVerified(verified: File) {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", verified)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    private fun installedSignerDigest(): String? {
        val pkg = try {
            appContext.packageManager.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: Exception) {
            return null
        }
        return signerDigest(pkg)
    }

    private fun archiveSignerDigest(file: File): String? {
        val pkg = try {
            appContext.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: Exception) {
            return null
        } ?: return null
        return signerDigest(pkg)
    }

    private fun signerDigest(pkg: android.content.pm.PackageInfo): String? {
        val signers = if (Build.VERSION.SDK_INT >= 28) {
            pkg.signingInfo?.apkContentsSigners
        } else {
            null
        } ?: return null
        if (signers.isEmpty()) return null
        return sha256Bytes(signers[0].toByteArray()).lowercase()
    }

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun sha256Bytes(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun isHex64(value: String): Boolean = value.matches(Regex("[0-9a-fA-F]{64}"))

        fun buildStatsPayload(versionCode: Int, versionName: String, androidApi: Int, installSecret: String, events: Map<String, Int>): StatsPayload? {
            val cleaned = events.filter { it.key in setOf("app_open", "announcement_view", "update_check") && it.value > 0 }
                .mapValues { it.value.coerceAtMost(100) }
            if (cleaned.isEmpty()) return null
            val day = LocalDate.now(ZoneOffset.UTC).toString()
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(installSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val token = mac.doFinal("gks-stats-v1|$day".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
            return StatsPayload(
                appVersionCode = versionCode,
                appVersionName = versionName,
                androidApi = androidApi,
                day = day,
                dailyToken = token,
                idempotencyKey = UUID.randomUUID().toString().replace("-", ""),
                events = cleaned,
            )
        }
    }
}

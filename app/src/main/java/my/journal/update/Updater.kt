package my.journal.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.journal.BuildConfig
import java.io.File

/**
 * Утилиты проверки версий, разбора журнала изменений и установки APK,
 * строго из GitHub Releases (формат репозитория задаётся в gradle.properties: journal.updateRepo).
 */
object Updater {

    val repo: String get() = BuildConfig.UPDATE_REPO.trim()

    const val APK_FILE_NAME = "Journal.apk"
    const val EXTRA_ATTEMPT = "my.journal.update.ATTEMPT"

    /** Разбирает описание релиза (markdown) в плоский список пунктов (стиль A-Browser / Kucha). */
    fun parseChanges(body: String): List<String> = body.lineSequence()
        .map { it.trim() }
        .filter {
            it.isNotEmpty() &&
                !it.startsWith("#") &&
                !it.startsWith("<!--") &&
                !it.startsWith("**Full Changelog")
        }
        .map {
            it.removePrefix("\\- ")
                .removePrefix("- ")
                .removePrefix("* ")
                .removePrefix("• ")
                .replace("**", "")
                .replace("`", "")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .take(30)
        .toList()

    /** Сравнение версий: 1.10 > 1.9, 1.2 > 1.1.5, 1.0.1 > 1.0.0. */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val l = local.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun downloadedApk(context: Context): File = File(File(context.cacheDir, "updates"), APK_FILE_NAME)

    /** Xiaomi / Redmi / POCO (MIUI, HyperOS) часто блокируют «тихие» сессии установки. */
    private val isXiaomiFamily: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            val v = it.orEmpty().lowercase()
            "xiaomi" in v || "redmi" in v || "poco" in v
        }

    private fun prefs(context: Context) = context.getSharedPreferences("journal_update", Context.MODE_PRIVATE)

    private fun silentRefused(context: Context): Boolean =
        prefs(context).getString("silent_refused_fp", null) == Build.FINGERPRINT

    fun markSilentRefused(context: Context) {
        prefs(context).edit().putString("silent_refused_fp", Build.FINGERPRINT).apply()
    }

    private fun canInstallSilently(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isXiaomiFamily && !silentRefused(context)

    /**
     * Установка APK через PackageInstaller:
     * - attempt 0: без лишнего диалога, если прошивка это разрешает;
     * - attempt 1: с системным подтверждением «Установить» (надёжный путь на Xiaomi/HyperOS).
     */
    suspend fun install(context: Context, apk: File, attempt: Int = 0) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val silent = attempt == 0 && canInstallSilently(context)
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(
                    if (silent) PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    else PackageInstaller.SessionParams.USER_ACTION_REQUIRED,
                )
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallReceiver::class.java)
                .putExtra(EXTRA_ATTEMPT, if (silent) 0 else 1)
            val pending = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pending.intentSender)
        }
    }

    /** Запасной путь: передать APK системному установщику через FileProvider. */
    fun openSystemInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }
}

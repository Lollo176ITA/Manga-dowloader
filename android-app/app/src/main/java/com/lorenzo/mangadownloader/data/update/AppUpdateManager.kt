package com.lorenzo.mangadownloader.data.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.lorenzo.mangadownloader.BuildConfig
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.model.UserFacingIOException
import com.lorenzo.mangadownloader.data.model.UserMessage
import com.lorenzo.mangadownloader.data.network.SharedHttpClient
import com.lorenzo.mangadownloader.data.sources.RemoteSourceConfig
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

enum class AppUpdateChannel {
    STABLE,
    PREVIEW,
}

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val repoOwner: String,
    val repoName: String,
    val apkAssetName: String,
    val releaseNotes: String? = null,
    val apkDownloadUrl: String? = null,
    val channel: AppUpdateChannel = AppUpdateChannel.STABLE,
    val releaseTag: String = buildReleaseTag(versionName, channel),
) {
    val apkUrl: String
        get() = apkDownloadUrl
            ?: "https://github.com/$repoOwner/$repoName/releases/download/$releaseTag/$apkAssetName"
}

open class AppUpdateRepository(
    private val context: Context,
    private val httpClient: OkHttpClient = SharedHttpClient.get(context),
) {

    /**
     * Legge il feed statico che i workflow pubblicano come asset della release fissa
     * [UPDATE_FEED_TAG]: è un download dalla CDN, non l'API GitHub, che concede 60 richieste
     * l'ora per IP e dietro il CGNAT degli operatori mobili si esaurisce presto. Se il feed
     * stabile non si legge resta `version.properties` su raw, senza note.
     */
    open suspend fun checkForUpdate(includePreview: Boolean = false): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val stableInfo = runCatching { fetchUpdateFeedInfo(AppUpdateChannel.STABLE) }.getOrNull()
            ?: fetchUpdateConfigInfo()
        val previewInfo = if (includePreview) {
            runCatching { fetchUpdateFeedInfo(AppUpdateChannel.PREVIEW) }.getOrNull()
        } else {
            null
        }
        val info = listOfNotNull(stableInfo, previewInfo).maxBy { it.versionCode }
        if (info.versionCode <= BuildConfig.VERSION_CODE) return@withContext null
        info
    }

    /** Domini aggiornati e fonti in manutenzione (`sources.json`, stesso repo degli aggiornamenti). */
    open suspend fun refreshSourceConfig(force: Boolean = false) {
        RemoteSourceConfig.refresh(httpClient, force)
    }

    private fun fetchUpdateFeedInfo(channel: AppUpdateChannel): AppUpdateInfo {
        val repoOwner = BuildConfig.UPDATE_REPO_OWNER.trim()
        val repoName = BuildConfig.UPDATE_REPO_NAME.trim()
        val assetName = BuildConfig.UPDATE_APK_ASSET_NAME.trim()
        if (repoOwner.isBlank() || repoName.isBlank() || assetName.isBlank()) {
            throw IOException("Configurazione repository update incompleta")
        }

        val request = Request.Builder()
            .url(updateFeedUrl(repoOwner, repoName, channel))
            .header("Cache-Control", "no-cache")
            .build()

        val raw = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Impossibile leggere il feed aggiornamenti: HTTP ${response.code}")
            }
            response.body.string()
        }

        return parseUpdateFeedInfo(
            raw = raw,
            repoOwner = repoOwner,
            repoName = repoName,
            apkAssetName = assetName,
            channel = channel,
        )
    }

    private fun fetchUpdateConfigInfo(): AppUpdateInfo {
        val request = Request.Builder()
            .url(BuildConfig.UPDATE_CONFIG_URL)
            .header("Cache-Control", "no-cache")
            .build()

        val raw = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Impossibile controllare gli aggiornamenti: HTTP ${response.code}")
            }
            response.body.string()
        }

        return parseUpdateConfigInfo(raw)
    }

    open suspend fun downloadUpdateApk(info: AppUpdateInfo): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "manga-downloader-${info.versionName}.apk")
        if (targetFile.isFile && targetFile.length() > 0L) {
            return@withContext targetFile
        }

        val tempFile = File(updatesDir, "${targetFile.name}.part")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        val request = Request.Builder()
            .url(info.apkUrl)
            .header("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Impossibile scaricare l'update: HTTP ${response.code}")
            }
            tempFile.outputStream().buffered().use { output ->
                response.body.byteStream().use { input -> input.copyTo(output) }
            }
        }

        if (!tempFile.renameTo(targetFile)) {
            tempFile.delete()
            throw IOException("Impossibile finalizzare l'APK scaricato")
        }
        targetFile
    }
}

internal fun parseUpdateConfigInfo(raw: String): AppUpdateInfo {
    val properties = Properties().apply { load(raw.byteInputStream()) }
    val versionName = properties.getProperty("versionName").orEmpty()
    return AppUpdateInfo(
        versionCode = properties.getProperty("versionCode")?.toIntOrNull()
            ?: stableVersionCodeFromVersionName(versionName),
        versionName = versionName,
        repoOwner = properties.getProperty("repoOwner").orEmpty(),
        repoName = properties.getProperty("repoName").orEmpty(),
        apkAssetName = properties.getProperty("apkAssetName").orEmpty(),
        channel = AppUpdateChannel.STABLE,
    )
        .also { info ->
            if (
                info.versionName.isBlank() ||
                info.repoOwner.isBlank() ||
                info.repoName.isBlank() ||
                info.apkAssetName.isBlank()
            ) {
                throw IOException("Configurazione update incompleta")
            }
        }
}

/** Release fissa che ospita i feed: i workflow ne ricaricano gli asset a ogni build. */
internal const val UPDATE_FEED_TAG = "update-feed"

internal fun updateFeedUrl(repoOwner: String, repoName: String, channel: AppUpdateChannel): String {
    val fileName = when (channel) {
        AppUpdateChannel.STABLE -> "update-stable.json"
        AppUpdateChannel.PREVIEW -> "update-preview.json"
    }
    return "https://github.com/$repoOwner/$repoName/releases/download/$UPDATE_FEED_TAG/$fileName"
}

/**
 * Feed scritto da `.github/scripts/update_feed.py`:
 * `{"versionName": "1.16.7", "apkUrl": "https://…", "notes": ["…", "…"]}`.
 * Il versionCode si ricava dal nome, come fa Gradle.
 */
internal fun parseUpdateFeedInfo(
    raw: String,
    repoOwner: String,
    repoName: String,
    apkAssetName: String,
    channel: AppUpdateChannel,
): AppUpdateInfo {
    val root = Json.parseToJsonElement(raw).jsonObject
    val versionName = root["versionName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val versionCode = when (channel) {
        AppUpdateChannel.STABLE -> {
            if (!isSupportedVersionName(versionName)) {
                throw IOException("Versione stabile nel feed non valida: $versionName")
            }
            stableVersionCodeFromVersionName(versionName)
        }
        AppUpdateChannel.PREVIEW -> {
            if (!isSupportedPreviewVersionName(versionName)) {
                throw IOException("Versione preview nel feed non valida: $versionName")
            }
            previewVersionCodeFromVersionName(versionName)
        }
    }
    val apkUrl = root["apkUrl"]?.jsonPrimitive?.contentOrNull?.trim()
        ?.takeIf { it.startsWith("https://") }
        ?: throw IOException("URL dell'APK mancante nel feed")
    val notes = root["notes"]?.jsonArray.orEmpty()
        .mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotBlank) }

    return AppUpdateInfo(
        versionCode = versionCode,
        versionName = versionName,
        repoOwner = repoOwner,
        repoName = repoName,
        apkAssetName = apkAssetName,
        releaseNotes = notes.joinToString("\n").takeIf(String::isNotBlank),
        apkDownloadUrl = apkUrl,
        channel = channel,
    )
}

private fun isSupportedVersionName(value: String): Boolean {
    return value.matches(Regex("""\d+(?:\.\d+){0,2}"""))
}

private fun isSupportedPreviewVersionName(value: String): Boolean {
    return value.matches(Regex("""\d+(?:\.\d+){0,2}-preview\.(?:[1-9]|[1-8]\d|9[0-8])"""))
}

private fun buildReleaseTag(versionName: String, channel: AppUpdateChannel): String {
    return when (channel) {
        AppUpdateChannel.STABLE -> "android-v$versionName"
        AppUpdateChannel.PREVIEW -> "android-preview-v$versionName"
    }
}

private fun stableVersionCodeFromVersionName(versionName: String): Int {
    return baseVersionCodeFromVersionName(versionName) * VERSION_CODE_CHANNEL_MULTIPLIER + STABLE_VERSION_CODE_SUFFIX
}

private fun previewVersionCodeFromVersionName(versionName: String): Int {
    val previewNumber = versionName.substringAfter("-preview.", missingDelimiterValue = "")
        .toIntOrNull()
        ?: throw IOException("Numero preview remoto non valido: $versionName")
    if (previewNumber !in 1..98) {
        throw IOException("Numero preview remoto fuori range: $versionName")
    }
    return baseVersionCodeFromVersionName(versionName.substringBefore("-preview.")) *
        VERSION_CODE_CHANNEL_MULTIPLIER +
        previewNumber
}

private fun baseVersionCodeFromVersionName(versionName: String): Int {
    val raw = versionName.trim()
    if (raw.isBlank()) {
        throw IOException("versionName remoto mancante")
    }

    val parts = raw.split('.')
    if (parts.size !in 1..3) {
        throw IOException("versionName remoto non valido: $raw")
    }

    val major = parts.getOrNull(0)?.toIntOrNull()
        ?: throw IOException("Major remoto non valido: $raw")
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0

    if (minor !in 0..999 || patch !in 0..999) {
        throw IOException("versionName remoto fuori range: $raw")
    }

    return (major * 1_000_000) + (minor * 1_000) + patch
}

private const val VERSION_CODE_CHANNEL_MULTIPLIER = 100
private const val STABLE_VERSION_CODE_SUFFIX = 99

object AppUpdateInstaller {
    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun installApk(context: Context, apkFile: File) {
        // Difesa contro un APK scaricato manomesso/sostituito: prima di passarlo
        // all'installer verifichiamo che sia firmato con lo stesso certificato
        // dell'app già installata. Fail-closed: se non riusciamo a leggere le
        // firme, l'installazione viene rifiutata.
        verifyTrustedSignature(context, apkFile)

        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        try {
            context.startActivity(intent)
        } catch (exc: ActivityNotFoundException) {
            throw UserFacingIOException(
                "Nessuna app disponibile per installare l'APK",
                UserMessage(R.string.update_error_no_installer),
                exc,
            )
        }
    }

    private fun verifyTrustedSignature(context: Context, apkFile: File) {
        val packageManager = context.packageManager
        val installed = installedSignatureHashes(packageManager, context.packageName)
        val downloaded = archiveSignatureHashes(packageManager, apkFile.absolutePath)
        if (!signaturesTrusted(installed = installed, downloaded = downloaded)) {
            throw UserFacingIOException(
                "Aggiornamento rifiutato: la firma dell'APK non corrisponde a quella dell'app installata.",
                UserMessage(R.string.update_error_signature),
            )
        }
    }

    private fun installedSignatureHashes(
        packageManager: PackageManager,
        packageName: String,
    ): Set<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            signingInfoHashes(info.signingInfo)
        } else {
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures.hashes()
        }
    }.getOrDefault(emptySet())

    private fun archiveSignatureHashes(
        packageManager: PackageManager,
        apkPath: String,
    ): Set<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = packageManager.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            signingInfoHashes(info?.signingInfo)
        } else {
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info?.signatures.hashes()
        }
    }.getOrDefault(emptySet())

    @RequiresApi(Build.VERSION_CODES.P)
    private fun signingInfoHashes(signingInfo: SigningInfo?): Set<String> {
        if (signingInfo == null) return emptySet()
        val signatures = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        return signatures.hashes()
    }

    private fun Array<Signature>?.hashes(): Set<String> {
        if (this == null) return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return this.mapNotNullTo(mutableSetOf()) { signature ->
            runCatching {
                digest.digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }
    }
}

/**
 * Firma "fidata" se app installata e APK scaricato condividono almeno un
 * certificato. Fail-closed: insiemi vuoti (firme illeggibili) ⇒ non fidato.
 * Funzione pura, isolata per essere testabile senza PackageManager.
 */
internal fun signaturesTrusted(installed: Set<String>, downloaded: Set<String>): Boolean {
    if (installed.isEmpty() || downloaded.isEmpty()) return false
    return installed.intersect(downloaded).isNotEmpty()
}

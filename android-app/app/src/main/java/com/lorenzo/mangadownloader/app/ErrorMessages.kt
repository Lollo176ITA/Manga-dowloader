package com.lorenzo.mangadownloader.app

import android.content.res.Resources
import com.lorenzo.mangadownloader.R
import com.lorenzo.mangadownloader.data.model.HasUserMessage
import com.lorenzo.mangadownloader.data.sources.SourceMaintenanceException
import com.lorenzo.mangadownloader.domain.appLocale
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Traduce le eccezioni in messaggi comprensibili da chi usa l'app, nella sua lingua: prima in
 * snackbar arrivavano testi grezzi tipo "HTTP 503 su https://…" (vedi [MangaNetworkClient]). Il
 * dettaglio tecnico resta nell'eccezione per i log; qui si decide solo cosa mostrare.
 * [fallback] copre le eccezioni che non sanno dire niente all'utente (vedi [HasUserMessage]).
 *
 * [sourceName] è il nome della fonte che ha fallito, quando il chiamante lo conosce. Con otto
 * fonti registrate, "il sito ha un problema" non dice all'utente *quale* sito né perché la
 * stessa serie si apra da un'altra parte: "VyManga ha un problema" sì. Le frasi sono scritte
 * per reggere entrambi i soggetti senza storpiature.
 */
fun userFacingErrorMessage(
    resources: Resources,
    exc: Throwable,
    fallback: String,
    sourceName: String? = null,
): String {
    val site = sourceName ?: resources.getString(R.string.error_the_site)
    val httpStatus = exc.message
        ?.let { HTTP_STATUS_REGEX.find(it) }
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
    return when {
        exc is HasUserMessage -> exc.userMessage.resolve(resources)
        exc is SourceMaintenanceException -> maintenanceLabel(exc.message, resources)
        exc is UnknownHostException -> resources.getString(R.string.error_unreachable, site)
        exc is SocketTimeoutException -> resources.getString(R.string.error_timeout, site)
        exc is SSLException -> resources.getString(R.string.error_ssl, site)
        httpStatus != null && httpStatus >= 500 -> resources.getString(R.string.error_server, site)
        httpStatus == 404 -> resources.getString(R.string.error_not_found, site)
        httpStatus == 403 || httpStatus == 429 -> resources.getString(R.string.error_blocked, site)
        httpStatus != null -> resources.getString(R.string.error_http, site, httpStatus)
        exc is IOException -> resources.getString(R.string.error_network)
        else -> fallback
    }
}

/**
 * Come [userFacingErrorMessage] per le operazioni sui file del telefono (eliminare, leggere la
 * libreria): lì un IOException non è un problema di rete e non va raccontato come tale.
 */
fun localErrorMessage(resources: Resources, exc: Throwable, fallback: String): String =
    (exc as? HasUserMessage)?.userMessage?.resolve(resources) ?: fallback

/**
 * Messaggio di manutenzione: quello di `sources.json` è scritto in italiano, quindi vale solo
 * per chi usa l'app in italiano; gli altri ne leggono uno generico.
 */
fun maintenanceLabel(remoteMessage: String?, resources: Resources): String =
    readableRemoteMessage(remoteMessage, resources) ?: resources.getString(R.string.error_maintenance)

/** Il testo di `sources.json` se chi legge usa l'app in italiano, altrimenti `null`. */
fun readableRemoteMessage(remoteMessage: String?, resources: Resources): String? =
    remoteMessage
        ?.takeIf { it.isNotBlank() && resources.appLocale().language == Locale.ITALIAN.language }

private val HTTP_STATUS_REGEX = Regex("""HTTP (\d{3})""")

package com.lorenzo.mangadownloader.data.model

import android.content.res.Resources
import androidx.annotation.StringRes
import java.io.IOException

/** Testo per l'utente come risorsa: chi lancia l'errore non ha (né deve avere) un Context. */
class UserMessage(@param:StringRes private val res: Int, private vararg val args: Any) {
    fun resolve(resources: Resources): String = resources.getString(res, *args)
}

/** Eccezione che sa cosa dire all'utente; il suo `message` resta tecnico, per log e crash. */
interface HasUserMessage {
    val userMessage: UserMessage
}

/**
 * Le due varianti conservano il tipo che avevano le eccezioni grezze: [IOException] conta come
 * guasto della fonte (`isSourceOutage`), [IllegalStateException] no.
 */
open class UserFacingIOException(
    message: String,
    override val userMessage: UserMessage,
    cause: Throwable? = null,
) : IOException(message, cause), HasUserMessage

class UserFacingStateException(
    message: String,
    override val userMessage: UserMessage,
) : IllegalStateException(message), HasUserMessage

package com.lumenchord.pianoweave.api

import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Plain words for a request that never got an answer. The system's own text ("Unable to resolve host ...:
 * No address associated with hostname") means nothing to most people, and with Wi-Fi off it even points
 * at the wrong cause.
 */
object ConnectionErrors {

    /**
     * What went wrong, or null if [e] is not a connection failure (an HTTP refusal has its own message).
     * [isOnline] is [com.lumenchord.pianoweave.util.Connectivity.isOnline]. [target] names what was
     * reached for, as in "Couldn't reach [target]" ("Google Drive"); without it the server is meant, "the server"
     * or, with [isCustomServer], "this server" with a hint to check its address.
     */
    fun message(
        e: Throwable,
        isOnline: Boolean,
        target: String? = null,
        isCustomServer: Boolean = false
    ): String? {
        val chain = generateSequence(e) { it.cause }.toList()
        if (chain.none { it is IOException }) return null
        if (!isOnline) return str(R.string.conn_err_offline)

        // One text for the official server, one for a custom one, one for a named service: sentences, not pieces
        fun pick(official: Int, custom: Int, named: Int): String = when {
            target != null -> str(named, target)
            isCustomServer -> str(custom)
            else -> str(official)
        }
        return when {
            chain.any { it is UnknownHostException } ->
                pick(R.string.conn_err_unknown_host_official, R.string.conn_err_unknown_host_custom, R.string.conn_err_unknown_host_named)
            chain.any { it is ConnectException || it is NoRouteToHostException } ->
                pick(R.string.conn_err_connect_official, R.string.conn_err_connect_custom, R.string.conn_err_connect_named)
            chain.any { it is SSLException } ->
                pick(R.string.conn_err_secure_official, R.string.conn_err_secure_custom, R.string.conn_err_secure_named)
            // SocketTimeoutException is one of these; an interrupted read is a timeout too
            chain.any { it is InterruptedIOException } ->
                pick(R.string.conn_err_timeout_official, R.string.conn_err_timeout_custom, R.string.conn_err_timeout_named)
            else -> str(R.string.conn_err_lost)
        }
    }
}

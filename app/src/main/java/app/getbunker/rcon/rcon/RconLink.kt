package app.getbunker.rcon.rcon

import app.getbunker.rcon.data.ServerProfile
import okhttp3.OkHttpClient

/**
 * What the rest of the app needs from a connection to a server: send a command, ask and wait for the reply, and be told about
 * console output. [RconClient] is the real thing (a WebSocket to a Rust server); [DemoLink] is a pretend server that lives
 * inside the app, so the app can be tried without owning one.
 */
interface RconLink {
    /** Console output and replies to commands sent with [send] (not [query]). */
    var onMessage: ((RconMessage) -> Unit)?

    /** The connection ended without [disconnect] being called. The argument says why. */
    var onClosed: ((String) -> Unit)?

    val isConnected: Boolean

    suspend fun connect(host: String, port: Int, password: String, tls: Boolean = false, timeoutMs: Long = 10_000)

    /** Sends a command; the reply arrives through [onMessage]. */
    fun send(command: String)

    /** Sends a command and returns its reply, which does not appear in the console. */
    suspend fun query(command: String, timeoutMs: Long = 6000): String

    fun disconnect()

    companion object {
        /** The demo server and the real ones are used the same way; this picks which one a saved server needs. */
        fun forProfile(profile: ServerProfile, http: OkHttpClient): RconLink =
            if (profile.isDemo) DemoLink() else RconClient(http)
    }
}

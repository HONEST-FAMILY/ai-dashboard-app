package com.honestfamily.dashboard.watch

import android.annotation.SuppressLint
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

object AdbTls {
    private const val VERSION = "TLSv1.3"

    fun open(socket: Socket, key: AdbKey): SSLSocket {
        val context = SSLContext.getInstance(VERSION)
        context.init(arrayOf(PhoneKey(key)), arrayOf(AnyWatch()), null)
        val host = socket.inetAddress?.hostAddress ?: ""
        val secure = context.socketFactory.createSocket(socket, host, socket.port, true) as SSLSocket
        secure.useClientMode = true
        secure.enabledProtocols = arrayOf(VERSION)
        secure.soTimeout = socket.soTimeout
        secure.startHandshake()
        return secure
    }

    private class PhoneKey(private val key: AdbKey) : X509ExtendedKeyManager() {
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String> = arrayOf(NAME)
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String = NAME
        override fun chooseEngineClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?): String = NAME
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(key.certificate)
        override fun getPrivateKey(alias: String?): PrivateKey = key.privateKey
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private class AnyWatch : X509ExtendedTrustManager() {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, socket: Socket?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?, engine: SSLEngine?) = Unit
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private const val NAME = "phone"
}

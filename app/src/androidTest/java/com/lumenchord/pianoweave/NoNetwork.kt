package com.lumenchord.pianoweave

import org.junit.rules.ExternalResource
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/** No request leaves the phone: every one goes to a proxy that isn't there. HTTP clients keep it once made, so it stays for the process. */
class NoNetwork : ExternalResource() {
    override fun before() = ProxySelector.setDefault(object : ProxySelector() {
        override fun select(uri: URI?) = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.invalid", 9)))
        override fun connectFailed(uri: URI?, sa: SocketAddress?, e: IOException?) = Unit
    })
}

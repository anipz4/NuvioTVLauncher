package com.nuvio.tv.islamic

import org.junit.Assert.assertTrue
import org.junit.Test

class IslamicWebServerTest {
    @Test
    fun bindReusableSocketSetsReuseAddressAndAllowsImmediateRebind() {
        val first = IslamicWebServer.bindReusableSocket(0)
        val port = first.localPort
        try {
            assertTrue("SO_REUSEADDR must be enabled before bind", first.reuseAddress)
            assertTrue("Bound port must be positive", port > 0)
        } finally {
            first.close()
        }

        val second = IslamicWebServer.bindReusableSocket(port)
        try {
            assertTrue("SO_REUSEADDR must stay enabled on rebind", second.reuseAddress)
        } finally {
            second.close()
        }
    }
}

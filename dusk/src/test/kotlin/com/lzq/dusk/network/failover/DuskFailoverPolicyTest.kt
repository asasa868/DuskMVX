/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 容灾策略与失败分类的契约测试
 */
package com.lzq.dusk.network.failover

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskFailoverPolicyTest {
    @Test
    fun defaultPolicyEnablesAllFailureTypesAndBoundedAttempts() {
        val policy = DuskFailoverPolicy(backupBaseUrls = listOf("https://backup.example.com"))

        assertEquals(DuskFailoverFailure.entries.toSet(), policy.failureTypes)
        assertEquals(60_000L, policy.cooldownMillis)
        assertEquals(30_000L, policy.probeIntervalMillis)
        assertEquals(2, policy.maxAttempts)
        assertNull(policy.idempotencyHeader)
    }

    @Test
    fun invalidPolicyIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { DuskFailoverPolicy(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("ftp://backup.example.com"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf(" https://backup.example.com"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), failureTypes = emptySet())
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), cooldownMillis = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), probeIntervalMillis = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), maxAttempts = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), idempotencyHeader = " ")
        }
    }

    @Test
    fun transportFailuresAreClassified() {
        assertEquals(DuskFailoverFailure.DNS, classifyFailoverFailure(UnknownHostException("dns")))
        assertEquals(DuskFailoverFailure.TIMEOUT, classifyFailoverFailure(SocketTimeoutException("timeout")))
        assertEquals(DuskFailoverFailure.CONNECT, classifyFailoverFailure(ConnectException("refused")))
    }

    @Test
    fun tlsAndUnknownFailuresAreNeverClassified() {
        assertNull(classifyFailoverFailure(SSLHandshakeException("certificate")))
        assertNull(classifyFailoverFailure(IOException("generic")))
    }

    @Test
    fun messageExplainsWhySingleAttemptIsRejected() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskFailoverPolicy(listOf("https://backup.example.com"), maxAttempts = 1)
        }

        assertTrue(error.message.orEmpty().contains("至少为 2"))
    }
}

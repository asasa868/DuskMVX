/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 13:58
 * @version 2.11.0
 * @description: 更新下载重定向测试用的本地自签 TLS 材料
 *
 * 内嵌一份仅供本机回环测试的 EC 自签证书（CN=127.0.0.1，SAN 含 127.0.0.1 与 localhost），
 * 让 MockWebServer 以 HTTPS 启动并让下载客户端只信任这份证书，用于验证 https→http 重定向不跟随。
 */
package com.lzq.dusk.network.http

import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.util.Base64
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** 测试用自签证书与 SSLContext 构造。 */
internal object DuskUpdateRedirectTls {
    private const val KEYSTORE_PASSWORD = "changeit"

    /** 仅用于 127.0.0.1 / localhost 回环测试的 PKCS12 密钥库（有效期 100 年，口令 changeit）。 */
    private val KEYSTORE_BASE64: String = """
        MIIEcgIBAzCCBBwGCSqGSIb3DQEHAaCCBA0EggQJMIIEBTCCATwGCSqGSIb3DQEHAaCCAS0EggEpMIIBJTCCASEGCyqGSIb3DQEM
        CgECoIG9MIG6MGYGCSqGSIb3DQEFDTBZMDgGCSqGSIb3DQEFDDArBBQZ8vEcIamayu6jtYUpZFQh0lSjXgICJxACASAwDAYIKoZI
        hvcNAgkFADAdBglghkgBZQMEASoEELrDSii4lmhcdUUEc9wxSm0EUO5ICsGm1kg5Iphe+cE4OZJh1IyUgCerWflpeXhjPWg0vKTI
        PojAXoTLvAZUNu055kdMc/HFTCwvfWl2DrI7QpXmp5+ycfqmVXd+7yS0cB57MVIwLQYJKoZIhvcNAQkUMSAeHgB1AHAAZABhAHQA
        ZQAtAGQAbwB3AG4AbABvAGEAZDAhBgkqhkiG9w0BCRUxFAQSVGltZSAxNzk4MDkwOTg4OTgwMIICwQYJKoZIhvcNAQcGoIICsjCC
        Aq4CAQAwggKnBgkqhkiG9w0BBwEwZgYJKoZIhvcNAQUNMFkwOAYJKoZIhvcNAQUMMCsEFBk4rtYNY8C3RmbWDUK2ek0yYV7oAgIn
        EAIBIDAMBggqhkiG9w0CCQUAMB0GCWCGSAFlAwQBKgQQtNyZkz4sfdmcLcengcKnZ4CCAjBp+D66O8QfgDW/GgDTVdP/W4ihGMZp
        6b5YkVsh8IudxgJpYdHpuU2+wi7sqcn0QYhqk2KTOTGllxp2rJwDjYJrAiFbM9EiW9jnzhOgaURAm7STjwmfOcp8pt/BMUd98nbT
        MLMd1SyORbDi6IiHr73hmxmrFVQPOa8ESwyYu6XslSaJQz1adPEKhazovA5CVK9Mo6CvDjj3Yv6TL38YIgrJhlEmLlOGUBdX+iTY
        cIpKPFoqIpcCwsPCzYL5DP7lDUDhCwFBTBSAUU41IdavtJXKsa+zJEQR6uOG6+geKW5B0U+EoRY09VRCwsTtLE/zr/LrgYhWU8Rv
        Y+F6Nzl5cwLwFIrsRZUJBn1H1rETTLa9u2vVwwNWGvADBSfvdpx0GjNaBPCTeasaHfjz82mn+3op/nY/ZBssrytSD0GbmQmQh9mB
        qUSEj8/gNFVrj7MuJZZ2AbZLs1W7z8L0qC1nUpmBCqjTBoDV2mjBhivsw7PNlqUFFaeV2GAdTe1NvgGoOocob+5IWsw3GinTgUa2
        0SPfehLHZ7Dtf0xuLzOyU8AECsl9tFGx4oyvdX/Nxd0EeTiWVQD6hl0Rl+fzX5LJwDxq+m8fNfTcuWe52KX1vha5zpqzdaIMhoFb
        FJsv1bD5r33wwLnpKTaDr2XfTRiz9DRVdr543o3/F8+IZCmaS+2gczl+3zjbEqLiFgU7lR5f3j1TyAt16ZimYvKLUUIPXHMzTHKA
        zC3i8VZLeVclEpi/hzBNMDEwDQYJYIZIAWUDBAIBBQAEIF1BPqJN7xdhVlxyiVQhEz6J8QPyl46pGhV5ixRnpdYNBBQEirrQHu5V
        dqRh6gv2yO3oA3r4yQICJxA=
    """.trimIndent().replace("\n", "")

    /** 服务端与客户端共用的 SSLContext：服务端用它出示证书，客户端只信任这份自签证书。 */
    fun sslContext(): SSLContext {
        val bytes = Base64.getDecoder().decode(KEYSTORE_BASE64)
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(ByteArrayInputStream(bytes), KEYSTORE_PASSWORD.toCharArray())
        }
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore, KEYSTORE_PASSWORD.toCharArray()) }
            .keyManagers
        val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore) }
            .trustManagers
        return SSLContext.getInstance("TLS").apply { init(keyManagers, trustManagers, null) }
    }

    /** 供 MockWebServer 启动 HTTPS 的套接字工厂。 */
    fun serverSocketFactory(): SSLSocketFactory = sslContext().socketFactory

    /** 只信任内嵌自签证书的客户端信任管理器，供下载客户端校验测试服务端。 */
    fun clientTrustManager(): X509TrustManager {
        val bytes = Base64.getDecoder().decode(KEYSTORE_BASE64)
        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(ByteArrayInputStream(bytes), KEYSTORE_PASSWORD.toCharArray())
        }
        val trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(keyStore) }
            .trustManagers
        return trustManagers.filterIsInstance<X509TrustManager>().first()
    }
}

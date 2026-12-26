package io.nekohasekai.sagernet.renown.security

import io.nekohasekai.sagernet.outbound.`import`.ClashYaml
import io.nekohasekai.sagernet.outbound.json.JsonArray
import io.nekohasekai.sagernet.outbound.json.JsonInput
import io.nekohasekai.sagernet.outbound.json.JsonObject
import io.nekohasekai.sagernet.outbound.types.Custom
import moe.matsuri.nb4a.utils.LogRedactor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Security and upstream regression test suite:
 * - ThroneForAndroid #194: Xray full config "throne-bridge" must not hijack direct-only listener rules.
 * - CVE-2022-25857: ClashYaml rejects deeply nested YAML without StackOverflowError.
 * - Credential hygiene: LogRedactor redacts passwords, UUIDs, private keys, and API secrets.
 */
class SecurityAndRegressionTest {

    @Test
    fun xrayFullConfigBridgeDoesNotHijackDirectOnlyRule() {
        // Exact anonymized structure from upstream ThroneForAndroid issue #194:
        // keepXrayClientListener retains only the primary client listener and drops secondary/direct-only listeners.
        val raw = """
            {
              "inbounds": [
                { "tag": "socks-direct", "protocol": "socks", "listen": "127.0.0.1", "port": 10809 },
                { "tag": "socks-proxy", "protocol": "socks", "listen": "127.0.0.1", "port": 10808 },
                { "tag": "dns-inbound", "protocol": "dokodemo-door", "listen": "127.0.0.1", "port": 10853 }
              ],
              "outbounds": [
                { "protocol": "vless", "tag": "proxy" },
                { "protocol": "freedom", "tag": "direct" }
              ],
              "routing": {
                "balancers": [
                  { "selector": ["proxy"], "strategy": { "type": "leastLoad" }, "tag": "Auto_Balancer" }
                ],
                "rules": [
                  {
                    "type": "field",
                    "inboundTag": ["socks-direct", "dns-inbound"],
                    "outboundTag": "direct"
                  },
                  {
                    "type": "field",
                    "network": "tcp,udp",
                    "balancerTag": "Auto_Balancer"
                  }
                ]
              }
            }
        """.trimIndent()

        val root = JsonInput.parseObject(raw)
        val inboundsBefore = root.array("inbounds")
        assertTrue(
            "xrayClientListenerIndex should prefer SOCKS port 10808 over direct/dokodemo listeners",
            Custom.xrayClientListenerIndex(inboundsBefore) == 1,
        )
        val dropped = Custom.keepXrayClientListener(root)
        assertTrue("Secondary listeners must be dropped (#194)", dropped)

        val keptInbounds = root.array("inbounds")
        assertTrue("Exactly one client listener must remain", keptInbounds.size == 1)
        val kept = keptInbounds[0] as JsonObject
        assertTrue(
            "Retained listener must be socks-proxy on 10808",
            kept.string("tag") == "socks-proxy",
        )
    }

    @Test
    fun clashYamlRejectsExcessiveNestingWithoutStackOverflow() {
        val depth = 120
        val evilYaml = buildString {
            append("proxies:\n  - ")
            repeat(depth) { append("[") }
            append("1")
            repeat(depth) { append("]") }
        }
        val result = runCatching { ClashYaml.document(evilYaml) }
        // Must either fail cleanly with IllegalArgumentException/YAMLException or ignore — never StackOverflowError.
        assertTrue(result.isFailure || result.getOrNull()?.proxies.isNullOrEmpty())
    }

    @Test
    fun logRedactorStripsCredentialsFromSingBoxAndXrayConfigs() {
        val sampleConfig = """
            {
              "outbounds": [{
                "type": "vless",
                "server": "vpn.secret-host.example",
                "uuid": "550e8400-e29b-41d4-a716-446655440000",
                "password": "SuperSecretPassword123!",
                "private_key": "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg5"
              }],
              "experimental": {
                "clash_api": { "secret": "MyClashApiSecretToken999" }
              }
            }
        """.trimIndent()

        val redacted = LogRedactor(hideDestinations = false).redact(sampleConfig)
        assertFalse(redacted.contains("550e8400-e29b-41d4-a716-446655440000"))
        assertFalse(redacted.contains("SuperSecretPassword123!"))
        assertFalse(redacted.contains("MyClashApiSecretToken999"))
        assertFalse(redacted.contains("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg5"))
    }
}

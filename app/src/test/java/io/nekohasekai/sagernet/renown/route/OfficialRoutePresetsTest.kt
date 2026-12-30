package io.nekohasekai.sagernet.renown.route

import io.nekohasekai.sagernet.outbound.json.JsonArray
import io.nekohasekai.sagernet.outbound.json.JsonInput
import io.nekohasekai.sagernet.outbound.json.JsonObject
import io.nekohasekai.sagernet.route.OutboundIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialRoutePresetsTest {

    @Test
    fun allOfficialPresetsAreDefined() {
        val ids = OfficialRoutePresets.ALL.map { it.id }.toSet()
        assertTrue(OfficialRoutePresets.ID_DEFAULT in ids)
        assertTrue(OfficialRoutePresets.ID_BYPASS_IRAN in ids)
        assertTrue(OfficialRoutePresets.ID_BYPASS_CHINA in ids)
        assertTrue(OfficialRoutePresets.ID_BYPASS_RUSSIA in ids)
        assertTrue(OfficialRoutePresets.ID_PROXY_CHINA_BLOCKED in ids)
        assertTrue(OfficialRoutePresets.ID_PROXY_RUSSIA_BLOCKED in ids)
        assertTrue(OfficialRoutePresets.ID_PROXY_ANTIZAPRET in ids)
        assertTrue(OfficialRoutePresets.ID_PROXY_REFILTER in ids)
    }

    @Test
    fun bypassIranPreservesExactUpstreamRulesAndPrecedence() {
        val spec = OfficialRoutePresets.byId(OfficialRoutePresets.ID_BYPASS_IRAN)
        assertNotNull(spec)
        val profile = OfficialRoutePresets.buildProfile(spec!!)

        assertEquals("Bypass Iran", profile.name)
        assertEquals(OutboundIds.PROXY, profile.default_outbound_id)
        assertTrue(profile.is_remote)
        assertTrue(profile.remote_url.endsWith("/Bypass_Iran"))
        assertEquals(4, profile.rules.size)

        // Rule 1: hijack-dns
        assertEquals("hijack-dns", profile.rules[0].action)
        assertEquals("dns", profile.rules[0].protocol)

        // Rule 2: private LAN direct (matching upstream Bypass_Iran.json)
        assertEquals("route", profile.rules[1].action)
        assertTrue(profile.rules[1].ip_is_private)
        assertTrue(profile.rules[1].domain_suffix.containsAll(listOf("lan", "local", "localhost", "home.arpa")))
        assertTrue(profile.rules[1].domain_regex.isNotEmpty())
        assertEquals(OutboundIds.DIRECT, profile.rules[1].outbound_id)

        // Rule 3: geoip-ir & geosite-ir direct (kept separate from .ir suffix rule)
        assertEquals("route", profile.rules[2].action)
        assertEquals("Bypass Iran (geoip-ir, geosite-ir)", profile.rules[2].name)
        assertEquals(OutboundIds.DIRECT, profile.rules[2].outbound_id)
        assertEquals(listOf("geoip-ir", "geosite-ir"), profile.rules[2].rule_set)
        assertTrue(profile.rules[2].domain_suffix.isEmpty())

        // Rule 4: explicit .ir domain suffix direct fallback
        assertEquals("route", profile.rules[3].action)
        assertEquals(OutboundIds.DIRECT, profile.rules[3].outbound_id)
        assertEquals(listOf("ir"), profile.rules[3].domain_suffix)

        // Verify routedSites extraction for DNS alignment
        val directSites = profile.routedSites().filter { it.direct }.flatMap { it.sites }
        assertTrue(directSites.contains("ruleset:geosite-ir"))
        assertTrue(directSites.contains("suffix:ir"))
        assertTrue(profile.rules[2].rule_set.contains("geoip-ir"))
        assertTrue(OfficialRoutePresets.isBypassIran(profile))
    }

    @Test
    fun bypassChinaPreservesAnticensorshipProxyPrecedenceBeforeDirect() {
        val spec = OfficialRoutePresets.byId(OfficialRoutePresets.ID_BYPASS_CHINA)!!
        val profile = OfficialRoutePresets.buildProfile(spec)

        assertEquals(OutboundIds.PROXY, profile.default_outbound_id)
        assertEquals(4, profile.rules.size)
        // Anticensorship proxy rule MUST come before direct China rule
        assertEquals(OutboundIds.PROXY, profile.rules[2].outbound_id)
        assertEquals(listOf("geosite-category-anticensorship"), profile.rules[2].rule_set)
        assertEquals(OutboundIds.DIRECT, profile.rules[3].outbound_id)
        assertEquals(listOf("geoip-cn", "geosite-cn", "geosite-geolocation-cn"), profile.rules[3].rule_set)
        assertFalse(OfficialRoutePresets.isBypassIran(profile))
    }

    @Test
    fun proxyBlockedPresetsDefaultToDirect() {
        for (id in listOf(
            OfficialRoutePresets.ID_PROXY_CHINA_BLOCKED,
            OfficialRoutePresets.ID_PROXY_RUSSIA_BLOCKED,
            OfficialRoutePresets.ID_PROXY_ANTIZAPRET,
            OfficialRoutePresets.ID_PROXY_REFILTER,
        )) {
            val profile = OfficialRoutePresets.buildProfile(OfficialRoutePresets.byId(id)!!)
            assertEquals(OutboundIds.DIRECT, profile.default_outbound_id)
            assertEquals("hijack-dns", profile.rules[0].action)
            assertEquals(OutboundIds.PROXY, profile.rules[1].outbound_id)
            assertTrue(profile.rules[1].rule_set.isNotEmpty())
        }
    }

    @Test
    fun rawRouteValidatorCompilesValidDesktopBypassIranJson() {
        val rawJson = """
            {
              "final": "proxy",
              "rules": [
                { "protocol": "dns", "action": "hijack-dns" },
                { "action": "route", "ip_is_private": true, "outbound": "direct" },
                { "action": "route", "rule_set": ["geoip-ir", "geosite-ir"], "outbound": "direct" }
              ]
            }
        """.trimIndent()

        val result = RawRouteValidator.validate(rawJson)
        assertTrue(result is RawRouteValidator.ValidationResult.Executable)
        val exec = result as RawRouteValidator.ValidationResult.Executable
        assertEquals("proxy", exec.finalTag)
        assertEquals(3, exec.rules.size)
        assertTrue(exec.ruleSets.containsKey("geoip-ir"))
        assertTrue(exec.ruleSets.containsKey("geosite-ir"))
        assertTrue(exec.directSites.contains("ruleset:geosite-ir"))
    }

    @Test
    fun rawRouteValidatorRejectsDesktopOnlyKeysExplicitlyWithoutSilentFallback() {
        val rawJson = """
            {
              "final": "proxy",
              "rules": [
                { "action": "route", "process_path": ["C:\\Windows\\System32\\curl.exe"], "outbound": "direct" },
                { "action": "route", "domain": ["example.com"], "outbound": "my-custom-desktop-node" }
              ]
            }
        """.trimIndent()

        val result = RawRouteValidator.validate(rawJson)
        assertTrue(result is RawRouteValidator.ValidationResult.Incompatible)
        val err = result as RawRouteValidator.ValidationResult.Incompatible
        assertTrue(err.errors.any { it.contains("process_path") })
        assertTrue(err.errors.any { it.contains("my-custom-desktop-node") })
        val summary = err.summary("Desktop Custom")
        assertTrue(summary.contains("fallback blocked"))
        assertTrue(summary.contains("Desktop Custom"))
    }

    @Test
    fun rawRouteValidatorRejectsInvalidJsonAndLocalRuleSets() {
        val badJson = RawRouteValidator.validate("{not valid json")
        assertTrue(badJson is RawRouteValidator.ValidationResult.Incompatible)

        val localSet = RawRouteValidator.validate(
            """
            {
              "rules": [{ "action": "route", "rule_set": ["custom-local"], "outbound": "direct" }],
              "rule_set": [{ "tag": "custom-local", "type": "local", "path": "C:/rules.srs" }]
            }
            """.trimIndent()
        )
        assertTrue(localSet is RawRouteValidator.ValidationResult.Incompatible)
        val errors = (localSet as RawRouteValidator.ValidationResult.Incompatible).errors
        assertTrue(errors.any { it.contains("local") })
    }
}

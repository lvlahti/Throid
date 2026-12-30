package io.nekohasekai.sagernet.renown.route

import io.nekohasekai.sagernet.outbound.BuildContext
import io.nekohasekai.sagernet.outbound.config.ConfigGenerator
import io.nekohasekai.sagernet.outbound.config.GeneratorSettings
import io.nekohasekai.sagernet.outbound.config.ProfileProvider
import io.nekohasekai.sagernet.outbound.config.RoutingInput
import io.nekohasekai.sagernet.outbound.config.Tags
import io.nekohasekai.sagernet.outbound.json.JsonArray
import io.nekohasekai.sagernet.outbound.json.JsonInput
import io.nekohasekai.sagernet.outbound.json.JsonObject
import io.nekohasekai.sagernet.outbound.types.Socks
import io.nekohasekai.sagernet.route.OutboundIds
import io.nekohasekai.sagernet.route.RouteProfile
import io.nekohasekai.sagernet.route.RuleSetCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BypassIranAndRoutingAuditTest {

    private val testCatalog = RuleSetCatalog(
        listOf(
            "geoip-ir" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geoip-ir.srs",
            "geosite-ir" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geosite-ir.srs",
            "geoip-cn" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geoip-cn.srs",
            "geosite-cn" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geosite-cn.srs",
            "geosite-geolocation-cn" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geosite-geolocation-cn.srs",
            "geosite-category-anticensorship" to "https://raw.githubusercontent.com/throneproj/routeprofiles/rule-set/geosite-category-anticensorship.srs",
        )
    )

    private val testProfiles = ProfileProvider { id ->
        if (id == 1L) {
            Socks().apply {
                name = "TestProxy"
                server = "198.51.100.10"
                serverPort = 1080
            }
        } else {
            null
        }
    }

    @Test
    fun iranianAppDetectionMatchesBankingAndExcludesBrowsersVpnsAndSelf() {
        val shouldMatch = listOf(
            "com.samanpr.blu",
            "com.sibche.aspardproject.app",
            "com.sadadpsp.eva",
            "com.dotin.wepod",
            "com.behpardakht.mobilebank",
            "com.my.digipay",
            "cab.snapp.passenger",
            "ir.bmi.bam",
            "ir.bankmellat.mobilebank",
            "ir.divar",
            "ir.eitaa.messenger",
            "com.tejaratbank.bajet",
        )
        for (pkg in shouldMatch) {
            assertTrue("Expected Iranian app match for $pkg", IranianAppPackages.isIranianApp(pkg, "io.throid.app"))
        }

        val mustNotMatch = listOf(
            "com.android.chrome",
            "org.mozilla.firefox",
            "org.telegram.messenger",
            "com.whatsapp",
            "com.instagram.android",
            "ir.fake.vpn",
            "ir.my.proxy.client",
            "ir.sample.browser",
            "io.throid.app",
        )
        for (pkg in mustNotMatch) {
            assertFalse("Must never auto-bypass $pkg", IranianAppPackages.isIranianApp(pkg, "io.throid.app"))
        }

        val installed = listOf("com.android.chrome", "com.samanpr.blu", "ir.bmi.bam", "io.throid.app", "com.samanpr.blu")
        assertEquals(
            listOf("com.samanpr.blu", "ir.bmi.bam"),
            IranianAppPackages.resolveInstalled(installed, "io.throid.app"),
        )
    }

    @Test
    fun mergePerAppRespectsModesAndDisablesBlockExcludedForAutoBypass() {
        val installed = listOf("com.samanpr.blu", "ir.bmi.bam", "com.android.chrome")

        // Default: auto-enable bypass mode with blockExcludedApps=false for safety.
        val auto = IranianAppPackages.mergePerApp(
            userEnabled = false,
            userBypass = true,
            userPackages = emptyList(),
            userBlockExcluded = true,
            autoBypassIranApps = true,
            installedPackages = installed,
            ownPackage = "io.throid.app",
        )
        assertTrue(auto.enabled)
        assertTrue(auto.bypass)
        assertFalse(auto.blockExcludedApps)
        assertEquals(listOf("com.samanpr.blu", "ir.bmi.bam"), auto.packages)

        // Manual bypass mode: unions user list + Iranian apps, preserves userBlockExcluded.
        val manualBypass = IranianAppPackages.mergePerApp(
            userEnabled = true,
            userBypass = true,
            userPackages = listOf("com.custom.app"),
            userBlockExcluded = true,
            autoBypassIranApps = true,
            installedPackages = installed,
            ownPackage = "io.throid.app",
        )
        assertTrue(manualBypass.enabled)
        assertTrue(manualBypass.bypass)
        assertTrue(manualBypass.blockExcludedApps)
        assertEquals(listOf("com.custom.app", "com.samanpr.blu", "ir.bmi.bam"), manualBypass.packages)

        // Manual include-only mode: untouched.
        val includeOnly = IranianAppPackages.mergePerApp(
            userEnabled = true,
            userBypass = false,
            userPackages = listOf("org.telegram.messenger"),
            userBlockExcluded = true,
            autoBypassIranApps = true,
            installedPackages = installed,
            ownPackage = "io.throid.app",
        )
        assertTrue(includeOnly.enabled)
        assertFalse(includeOnly.bypass)
        assertTrue(includeOnly.blockExcludedApps)
        assertEquals(listOf("org.telegram.messenger"), includeOnly.packages)

        // Auto-bypass disabled: returns user settings unchanged.
        val off = IranianAppPackages.mergePerApp(
            userEnabled = false,
            userBypass = true,
            userPackages = emptyList(),
            userBlockExcluded = true,
            autoBypassIranApps = false,
            installedPackages = installed,
            ownPackage = "io.throid.app",
        )
        assertFalse(off.enabled)
        assertTrue(off.packages.isEmpty())
    }

    @Test
    fun configGeneratorBypassIranEmitsExcludedAppsSeparateIrRuleAndBundledInitialPath() {
        val bypassIran = OfficialRoutePresets.buildProfile(OfficialRoutePresets.byId(OfficialRoutePresets.ID_BYPASS_IRAN)!!)
        val settings = GeneratorSettings(
            vpnMode = true,
            perAppEnabled = true,
            perAppBypass = true,
            perAppPackages = listOf("com.samanpr.blu", "ir.bmi.bam"),
            blockExcludedApps = false,
            fakeDns = false,
            bundledRuleSets = setOf("geoip-ir", "geosite-ir"),
        )
        val built = ConfigGenerator(
            profiles = testProfiles,
            settings = settings,
            buildContext = BuildContext.DEFAULT,
            routing = RoutingInput(bypassIran, testCatalog),
        ).build(1L)

        assertTrue("Config generation failed: ${built.error}", built.ok)
        val root = JsonInput.parseObject(built.coreConfig)

        val tun = root.array("inbounds").filterIsInstance<JsonObject>().first { it.string("tag") == Tags.TUN_IN }
        assertEquals(listOf("com.samanpr.blu", "ir.bmi.bam"), tun.array("exclude_package").strings())

        val route = root.obj("route")
        val ruleSets = route.array("rule_set").filterIsInstance<JsonObject>().associateBy { it.string("tag") }
        assertTrue(ruleSets.containsKey("geoip-ir"))
        assertTrue(ruleSets.containsKey("geosite-ir"))
        assertTrue(ruleSets.getValue("geoip-ir").string("path").isNotEmpty() || ruleSets.getValue("geoip-ir").string("initial_path").isNotEmpty())
        assertTrue(ruleSets.getValue("geosite-ir").string("path").isNotEmpty() || ruleSets.getValue("geosite-ir").string("initial_path").isNotEmpty())

        val routeRules = route.array("rules").filterIsInstance<JsonObject>()
        val geoRule = routeRules.firstOrNull { it.array("rule_set").strings().containsAll(listOf("geoip-ir", "geosite-ir")) }
        assertNotNull("Missing geoip-ir/geosite-ir route rule", geoRule)
        assertEquals(Tags.DIRECT, geoRule!!.string("outbound"))
        assertTrue("geoip-ir/geosite-ir rule must not AND domain_suffix", geoRule.array("domain_suffix").strings().isEmpty())

        val irSuffixRule = routeRules.firstOrNull { it.array("domain_suffix").strings() == listOf("ir") }
        assertNotNull("Missing explicit .ir route rule", irSuffixRule)
        assertEquals(Tags.DIRECT, irSuffixRule!!.string("outbound"))

        val dnsRules = root.obj("dns").array("rules").filterIsInstance<JsonObject>()
        assertTrue(dnsRules.any { it.array("rule_set").strings().contains("geosite-ir") && it.string("server") == Tags.DNS_DIRECT })
        assertTrue(dnsRules.any { it.array("domain_suffix").strings().contains("ir") && it.string("server") == Tags.DNS_DIRECT })
    }

    @Test
    fun fakeDnsRoutesDirectIranAndLanRulesBeforeCatchAllFakeIp() {
        val bypassIran = OfficialRoutePresets.buildProfile(OfficialRoutePresets.byId(OfficialRoutePresets.ID_BYPASS_IRAN)!!)
        val settings = GeneratorSettings(
            vpnMode = true,
            fakeDns = true,
            enableDnsRouting = true,
            bundledRuleSets = setOf("geoip-ir", "geosite-ir"),
        )
        val built = ConfigGenerator(
            profiles = testProfiles,
            settings = settings,
            buildContext = BuildContext.DEFAULT,
            routing = RoutingInput(bypassIran, testCatalog),
        ).build(1L)

        assertTrue("Config generation failed: ${built.error}", built.ok)
        val dnsRules = JsonInput.parseObject(built.coreConfig).obj("dns").array("rules").filterIsInstance<JsonObject>()

        val catchAllFakeIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_FAKE &&
                it.array("query_type").strings() == listOf("A", "AAAA") &&
                !it.contains("rule_set") &&
                !it.contains("domain_suffix") &&
                !it.contains("domain")
        }
        assertTrue("Expected catch-all dns-fake rule", catchAllFakeIdx >= 0)

        val lanDirectIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_DIRECT && it.array("domain_suffix").strings().contains("lan")
        }
        val geositeIrDirectIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_DIRECT && it.array("rule_set").strings().contains("geosite-ir")
        }
        val irSuffixDirectIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_DIRECT && it.array("domain_suffix").strings().contains("ir")
        }

        assertTrue("LAN direct DNS rule must precede catch-all dns-fake", lanDirectIdx in 0 until catchAllFakeIdx)
        assertTrue("geosite-ir direct DNS rule must precede catch-all dns-fake", geositeIrDirectIdx in 0 until catchAllFakeIdx)
        assertTrue(".ir suffix direct DNS rule must precede catch-all dns-fake", irSuffixDirectIdx in 0 until catchAllFakeIdx)
    }

    @Test
    fun bypassChinaWithFakeDnsRoutesAnticensorshipToFakeIpBeforeDirectCn() {
        val bypassChina = OfficialRoutePresets.buildProfile(OfficialRoutePresets.byId(OfficialRoutePresets.ID_BYPASS_CHINA)!!)
        val settings = GeneratorSettings(
            vpnMode = true,
            fakeDns = true,
            enableDnsRouting = true,
            bundledRuleSets = setOf("geoip-cn", "geosite-cn", "geosite-geolocation-cn", "geosite-category-anticensorship"),
        )
        val built = ConfigGenerator(
            profiles = testProfiles,
            settings = settings,
            buildContext = BuildContext.DEFAULT,
            routing = RoutingInput(bypassChina, testCatalog),
        ).build(1L)

        assertTrue("Config generation failed: ${built.error}", built.ok)
        val dnsRules = JsonInput.parseObject(built.coreConfig).obj("dns").array("rules").filterIsInstance<JsonObject>()

        val antiFakeIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_FAKE &&
                it.array("rule_set").strings().contains("geosite-category-anticensorship")
        }
        val cnDirectIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_DIRECT &&
                it.array("rule_set").strings().contains("geosite-cn")
        }
        val catchAllFakeIdx = dnsRules.indexOfFirst {
            it.string("server") == Tags.DNS_FAKE &&
                !it.contains("rule_set") &&
                !it.contains("domain_suffix")
        }

        assertTrue("Anticensorship rule must route A/AAAA to dns-fake", antiFakeIdx >= 0)
        assertTrue("geosite-cn direct rule must come after anticensorship fakeip", cnDirectIdx > antiFakeIdx)
        assertTrue("catch-all dns-fake must come after geosite-cn direct", catchAllFakeIdx > cnDirectIdx)
    }

    @Test
    fun rawRouteSectionMatchesCaptureInboundAndExcludedAppsParity() {
        val raw = RouteProfile().apply {
            name = "RawBypassIran"
            is_raw = true
            default_outbound_id = OutboundIds.PROXY
            raw_route = """
                {
                  "final": "proxy",
                  "rules": [
                    { "action": "route", "rule_set": ["geoip-ir", "geosite-ir"], "outbound": "direct" }
                  ]
                }
            """.trimIndent()
        }

        // Case 1: Root TPROXY uses tproxy-in on resolve rule.
        val tproxyBuilt = ConfigGenerator(
            profiles = testProfiles,
            settings = GeneratorSettings(
                vpnMode = true,
                rootMode = true,
                rootTproxy = true,
                resolveDomainStrategy = "prefer_ipv4",
            ),
            buildContext = BuildContext.DEFAULT,
            routing = RoutingInput(raw, testCatalog),
        ).build(1L)
        assertTrue("Raw TPROXY config failed: ${tproxyBuilt.error}", tproxyBuilt.ok)
        val tproxyRules = JsonInput.parseObject(tproxyBuilt.coreConfig).obj("route").array("rules").filterIsInstance<JsonObject>()
        val resolveRule = tproxyRules.firstOrNull { it.string("action") == "resolve" }
        assertNotNull(resolveRule)
        assertTrue("Expected tproxy-in on raw resolve rule", resolveRule!!.array("inbound").strings().contains(Tags.TPROXY_IN))
        assertFalse("Must not hardcode tun-in on raw TPROXY resolve rule", resolveRule.array("inbound").strings().contains(Tags.TUN_IN))

        // Case 2: VPN per-app with blockExcludedApps emits excludedApps reject rule.
        val vpnBuilt = ConfigGenerator(
            profiles = testProfiles,
            settings = GeneratorSettings(
                vpnMode = true,
                perAppEnabled = true,
                perAppBypass = true,
                perAppPackages = listOf("com.samanpr.blu"),
                blockExcludedApps = true,
            ),
            buildContext = BuildContext.DEFAULT,
            routing = RoutingInput(raw, testCatalog),
        ).build(1L)
        assertTrue("Raw VPN config failed: ${vpnBuilt.error}", vpnBuilt.ok)
        val vpnRules = JsonInput.parseObject(vpnBuilt.coreConfig).obj("route").array("rules").filterIsInstance<JsonObject>()
        assertTrue(
            "Expected excludedApps reject rule in raw route section",
            vpnRules.any { it.string("type") == "logical" && it.string("action") == "reject" },
        )
    }
}

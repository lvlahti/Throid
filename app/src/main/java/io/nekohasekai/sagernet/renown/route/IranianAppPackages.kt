package io.nekohasekai.sagernet.renown.route

/**
 * Pure JVM helper for detecting installed Iranian banking, payment, telecom, e-gov, and domestic apps
 * so Bypass Iran can exclude them from the Android VPN interface (`tun.exclude_package` /
 * `VpnService.Builder.addDisallowedApplication`) and prevent `TRANSPORT_VPN` detection errors.
 */
object IranianAppPackages {

    data class EffectivePerApp(
        val enabled: Boolean,
        val bypass: Boolean,
        val packages: List<String>,
        val blockExcludedApps: Boolean,
    )

    val KNOWN_IRANIAN_PACKAGES: Set<String> = setOf(
        // Banks & Neobanks
        // BluBank
        "com.samanpr.blu",
        "com.blubank.app",
        "ir.blubank.app",
        // Bank Melli / Bam
        "com.bmi.bam",
        "ir.bmi.bam",
        "com.sadadpsp.eva",
        "ir.co.bmi.mobilebank",
        "com.melli.mobilebank",
        // Bank Mellat
        "com.behpardakht.mobilebank",
        "com.mellat.mobilebank",
        "ir.bankmellat.mobilebank",
        "com.bpm.mobilebank",
        "com.mellat.pishkhan",
        "com.behpardakht.sekeh",
        // Bank Saman / MobileBank / Samanium
        "com.samanbank.mobilebank",
        "com.samanpr.mobilebank",
        "com.samanbank.samanium",
        "ir.sb24.mobilebank",
        // Bank Tejarat / BaJet
        "com.tejaratbank.mobilebank",
        "com.tejarat.mobilebank",
        "com.tejaratbank.bajet",
        "ir.tejaratbank.mobilebank",
        "ir.tejaratbank.bajet",
        "com.modern.tejarat",
        // Bank Pasargad / WePod
        "com.dotin.wepod",
        "com.pasargad.mobilebank",
        "com.bpi.mobilebank",
        "com.dotin.mobilebank.pasargad",
        "ir.bpi.mobilebank",
        // Bank Sepah / OmidBank
        "com.banksepah.mobilebank",
        "com.sepah.mobilebank",
        "com.omidbank.app",
        "ir.banksepah.mobilebank",
        "com.sepah.omid",
        // Bank Refah
        "com.refahbank.mobilebank",
        "com.refah.mobilebank",
        "ir.refahbank.mobilebank",
        "com.dotin.mobilebank.refah",
        // Bank Keshavarzi
        "com.bki.mobilebank",
        "com.keshavarzi.mobilebank",
        "ir.bki.mobilebank",
        // Bank Shahr / ShahrPlus
        "com.shahrbank.mobilebank",
        "com.shahr.shahrplus",
        "ir.shahrbank.mobilebank",
        "com.dotin.mobilebank.shahr",
        // Bank Ayandeh / Abank / Kilid
        "com.ayandehbank.mobilebank",
        "com.ayandeh.abank",
        "ir.ba24.mobilebank",
        "com.ba24.abank",
        // Bank Sina
        "com.sinabank.mobilebank",
        "ir.sinabank.mobilebank",
        // Bank Parsian
        "com.parsian.mobilebank",
        "com.pec.mobilebank",
        "com.parsianbank.mobilebank",
        "ir.parsian.mobilebank",
        // Bank Day
        "com.daybank.mobilebank",
        "ir.day24.mobilebank",
        // Bank Eghtesad Novin
        "com.enbank.mobilebank",
        "ir.enbank.mobilebank",
        // Bank Karafarin
        "com.karafarinbank.mobilebank",
        "ir.karafarinbank.mobilebank",
        // Bank Sarmayeh
        "com.sbank.mobilebank",
        "ir.sbank.mobilebank",
        // Bank Mehr Iran
        "com.qmb.mobilebank",
        "com.mehriran.mobilebank",
        "ir.qmb.mobilebank",
        // Bank Resalat / iKap
        "com.rqbank.mobilebank",
        "com.resalat.mobilebank",
        "ir.rqbank.mobilebank",
        // Post Bank
        "com.postbank.mobilebank",
        "ir.postbank.mobilebank",
        // Bank Gardeshgari / Tobank
        "com.tourismbank.mobilebank",
        "com.gardeshgari.tobank",
        "com.tobank.app",
        "ir.tourismbank.mobilebank",
        // Bank Iran Zamin / Faraz
        "com.izbank.mobilebank",
        "com.izbank.faraz",
        "ir.izbank.mobilebank",
        // Bank Saderat / Sepehr
        "com.bsi.mobilebank",
        "com.bsi.sepehr",
        "com.saderat.mobilebank",
        "ir.bsi.mobilebank",
        // Bank Maskan
        "com.bankmaskan.mobilebank",
        "com.maskan.mobilebank",
        "ir.bankmaskan.mobilebank",
        // Bank Khavarmianeh
        "com.middleeastbank.mobilebank",
        "ir.middleeastbank.mobilebank",
        // Other Banks
        "com.ttbank.mobilebank",
        "com.bim.mobilebank",
        "com.edbi.mobilebank",
        "com.melalbank.mobilebank",
        "com.noorbank.mobilebank",
        // Payment, Card-to-Card, Wallets & FinTech
        "com.sibche.aspardproject.app",
        "com.asanpardakht.android",
        "ir.asanpardakht.app",
        "com.top.app",
        "ir.top.app",
        "com.tosan.top",
        "com.sepehr.app780",
        "ir.haftadhashtad.app",
        "com.haftadhashtad.app",
        "com.ayandeh.hamrahcard",
        "com.hamrahcard.app",
        "ir.hamrahcard.app",
        "com.sekeh.app",
        "com.my.digipay",
        "ir.mydigipay.app",
        "cab.snapp.passenger",
        "cab.snapp.driver",
        "com.zoodfood.android",
        "com.snapp.pay",
        "com.tara360.app",
        "com.azkivam.app",
        "com.zarinpal.app",
        "com.setareyek.app",
        "com.ghabzino.app",
        "com.ayantech.pishkhan24",
        // Telecom, Ride-Hailing, Maps, E-Gov, Domestic Services & Messengers
        "com.mtnirancell",
        "com.irancell.myirancell",
        "com.mci.my",
        "ir.mci.ecareapp",
        "com.rightel.myrightel",
        "ir.rightel.myrightel",
        "com.shatel.myshatel",
        "com.tci.mytci",
        "taxi.tap30.passenger",
        "taxi.tap30.driver",
        "ir.balad",
        "org.rajman.neshan.traffic.tehran.navigator",
        "com.digikala",
        "ir.divar",
        "com.sheypoor.mobile",
        "ir.torob",
        "com.basalam.app",
        "com.alibaba.ir",
        "ir.alibaba",
        "com.farsitel.bazaar",
        "ir.mservices.market",
        "com.aparat",
        "com.aparat.filimo",
        "com.shatelland.namava.mobile",
        "com.telewebion",
        "ir.nasim",
        "ir.eitaa.messenger",
        "app.rbmain.a",
        "com.farsitel.gap",
        "net.igap",
        "mobi.mmdt.ottplus",
        "ir.gov.my",
        "ir.tamin.eservices",
        "ir.naji.policeman",
        "com.csdiran.sajam",
    )

    val KNOWN_IRANIAN_PREFIXES: List<String> = listOf(
        "ir.",
        "com.dotin.mobilebank.",
        "com.tosan.mobilebank.",
        "com.behpardakht.",
        "com.sadadpsp.",
        "com.samanpr.",
        "com.tejaratbank.",
        "com.bankmellat.",
        "com.banksepah.",
        "com.bankmaskan.",
        "com.shahrbank.",
        "com.ayandehbank.",
        "com.sinabank.",
        "com.parsianbank.",
        "com.enbank.",
        "com.karafarinbank.",
        "com.refahbank.",
        "com.postbank.",
        "com.tourismbank.",
        "com.izbank.",
        "com.bsi.",
    )

    private val NEVER_AUTO_BYPASS_SUBSTRINGS: List<String> = listOf(
        "vpn",
        "proxy",
        "v2ray",
        "singbox",
        "sing_box",
        "xray",
        "nekobox",
        "nekoray",
        "throne",
        "throid",
        "renown",
        "hiddify",
        "clash",
        "shadowsocks",
        "wireguard",
        "openvpn",
        "torproject",
        "orbot",
        "psiphon",
        "lantern",
        "browser",
        "chrome",
        "firefox",
        "opera",
        "brave",
        "vivaldi",
        "webview",
        "telegram",
        "whatsapp",
        "instagram",
        "youtube",
        "twitter",
        "discord",
        "spotify",
    )

    fun isIranianApp(packageName: String, ownPackage: String = ""): Boolean {
        val normalized = packageName.trim().lowercase()
        if (normalized.isEmpty()) return false
        val own = ownPackage.trim().lowercase()
        if (own.isNotEmpty() && normalized == own) return false
        if (NEVER_AUTO_BYPASS_SUBSTRINGS.any { normalized.contains(it) }) return false
        if (normalized in KNOWN_IRANIAN_PACKAGES) return true
        return KNOWN_IRANIAN_PREFIXES.any { normalized.startsWith(it) }
    }

    fun resolveInstalled(installedPackages: Collection<String>, ownPackage: String = ""): List<String> =
        installedPackages
            .map { it.trim() }
            .filter { isIranianApp(it, ownPackage) }
            .distinct()
            .sorted()

    fun mergePerApp(
        userEnabled: Boolean,
        userBypass: Boolean,
        userPackages: List<String>,
        userBlockExcluded: Boolean,
        autoBypassIranApps: Boolean,
        installedPackages: Collection<String>,
        ownPackage: String = "",
    ): EffectivePerApp {
        val cleanUser = userPackages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (!autoBypassIranApps) {
            return EffectivePerApp(userEnabled, userBypass, cleanUser, userBlockExcluded)
        }
        val autoIran = resolveInstalled(installedPackages, ownPackage)
        if (autoIran.isEmpty()) {
            return EffectivePerApp(userEnabled, userBypass, cleanUser, userBlockExcluded)
        }
        return when {
            userEnabled && !userBypass -> EffectivePerApp(true, false, cleanUser, userBlockExcluded)
            userEnabled && userBypass -> EffectivePerApp(true, true, (cleanUser + autoIran).distinct(), userBlockExcluded)
            else -> EffectivePerApp(true, true, autoIran, blockExcludedApps = false)
        }
    }
}

package com.amitdevstudio.dlora.browser

import java.util.Locale

/** One ready-made block list the ad-block screen offers, with whether it starts switched on. */
data class FilterSource(
    val name: String, val url: String, val group: Group, val on: Boolean,
    val languages: Set<String> = emptySet(), val countries: Set<String> = emptySet(),
) {
    enum class Group { ADS, PRIVACY, ANNOYANCES, SECURITY, REGIONAL }

    /** Regional lists start on only where they are useful: the phone's language or country (kept apart: "in" is India's country code but Indonesian's old language code). */
    fun onByDefault(locale: Locale): Boolean = if (languages.isEmpty() && countries.isEmpty()) on
        else locale.language.lowercase() in languages || locale.country.uppercase() in countries
}

/** The well-known public block lists (the same ones other Android download managers ship), by kind. */
object FilterSources {
    private const val UBO = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/"
    private const val ADG = "https://filters.adtidy.org/extension/ublock/filters/"
    private val A = FilterSource.Group.ADS
    private val P = FilterSource.Group.PRIVACY
    private val N = FilterSource.Group.ANNOYANCES
    private val S = FilterSource.Group.SECURITY
    private val R = FilterSource.Group.REGIONAL

    val ALL = listOf(
        FilterSource("EasyList", "https://easylist.to/easylist/easylist.txt", A, true),
        FilterSource("uBlock filters", UBO + "filters.txt", A, true),
        FilterSource("uBlock filters: quick fixes", "https://ublockorigin.github.io/uAssets/filters/quick-fixes.txt", A, true),
        FilterSource("uBlock filters: unbreak", UBO + "unbreak.txt", A, true),
        FilterSource("AdGuard Base", ADG + "2_without_easylist.txt", A, true),
        // Brave's own fixes for sites the common lists break, and its list of sites' own ads (Brave's "aggressive" mode).
        FilterSource("Brave: unbreak", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-unbreak.txt", A, true),
        FilterSource("Brave: first-party ads", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-firstparty.txt", A, false),
        FilterSource("AdGuard Mobile Ads", ADG + "11.txt", A, true),
        FilterSource("Peter Lowe's ad and tracking servers", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=1&mimetype=plaintext", A, true),
        FilterSource("OISD (big)", "https://abp.oisd.nl", A, true),
        FilterSource("HaGeZi Pro", "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/adblock/pro.txt", A, true),
        FilterSource("1Hosts Lite", "https://badmojr.github.io/1Hosts/Lite/hosts.txt", A, false),
        FilterSource("StevenBlack hosts", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", A, false),

        FilterSource("EasyPrivacy", "https://easylist.to/easylist/easyprivacy.txt", P, true),
        FilterSource("AdGuard Tracking Protection", ADG + "3.txt", P, true),
        FilterSource("AdGuard URL Tracking Protection", ADG + "17.txt", P, true),
        FilterSource("Legitimate URL Shortener", "https://raw.githubusercontent.com/DandelionSprout/adfilt/master/LegitimateURLShortener.txt", P, true),
        FilterSource("uBlock filters: privacy", UBO + "privacy.txt", P, false),

        FilterSource("AdGuard Annoyances", ADG + "14.txt", N, true),
        FilterSource("AdGuard Popups", ADG + "19.txt", N, true),
        FilterSource("Fanboy's Annoyance List", "https://secure.fanboy.co.nz/fanboy-annoyance.txt", N, true),
        FilterSource("uBlock filters: annoyances", UBO + "annoyances-others.txt", N, true),
        FilterSource("Adblock warning removal", "https://easylist-downloads.adblockplus.org/antiadblockfilters.txt", N, true),
        FilterSource("Anti-Adblock Killer (AakList)", "https://raw.githubusercontent.com/reek/anti-adblock-killer/master/anti-adblock-killer-filters.txt", N, true),
        FilterSource("FFAdblock (anti-adblock)", "https://raw.githubusercontent.com/bogachenko/fuckfuckadblock/master/fuckfuckadblock.txt", N, true),
        FilterSource("EasyList Cookie List", "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt", N, false),
        FilterSource("AdGuard Social Media", ADG + "4.txt", N, false),

        FilterSource("uBlock filters: resource abuse", UBO + "resource-abuse.txt", S, true),
        FilterSource("uBlock filters: badware risks", UBO + "badware.txt", S, false),
        FilterSource("Online malicious URL blocklist", "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-online.txt", S, false),

        FilterSource("Fanboy's Indian", "https://secure.fanboy.co.nz/fanboy-indian.txt", R, true,
            setOf("hi", "bn", "ta", "te", "mr", "gu", "kn", "ml", "pa", "or", "ur"), setOf("IN")),
        FilterSource("AdGuard Russian", "https://filters.adtidy.org/windows/filters/1.txt?id=1", R, true, setOf("ru", "be", "kk"), setOf("RU", "BY", "KZ")),
        FilterSource("AdGuard Turkish", "https://filters.adtidy.org/windows/filters/13.txt?id=13", R, true, setOf("tr"), setOf("TR")),
        FilterSource("AdGuard Spanish/Portuguese", ADG + "9.txt", R, true, setOf("es", "pt"), setOf("ES", "PT", "BR", "MX", "AR", "CO", "CL", "PE")),
        FilterSource("ABPindo (Indonesian)", "https://raw.githubusercontent.com/ABPindo/indonesianadblockrules/master/subscriptions/abpindo.txt", R, true,
            setOf("id", "in"), setOf("ID")),
        FilterSource("EasyList Germany", "https://easylist-downloads.adblockplus.org/easylistgermany.txt", R, true, setOf("de"), setOf("DE", "AT", "CH")),
    )

    fun byUrl(url: String): FilterSource? = ALL.firstOrNull { it.url == url }

    /** The lists switched on for a new user. */
    fun defaults(locale: Locale = Locale.getDefault()): List<String> = ALL.filter { it.onByDefault(locale) }.map { it.url }
}

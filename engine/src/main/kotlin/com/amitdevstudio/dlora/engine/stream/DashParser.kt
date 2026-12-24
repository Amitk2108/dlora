package com.amitdevstudio.dlora.engine.stream

import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil

/** Reads DASH manifests (.mpd): SegmentTemplate (with or without a timeline), SegmentList and single-file SegmentBase. */
object DashParser {
    data class Manifest(val variants: List<Variant>, val duration: Double, val live: Boolean)

    fun parse(xml: String, baseUrl: String): Manifest {
        val mpd = root(xml)
        val duration = parseDuration(mpd.getAttribute("mediaPresentationDuration"))
        val variants = mutableListOf<Variant>()
        forEachRepresentation(mpd, baseUrl) { set, rep, _ ->
            val kind = kindOf(set, rep) ?: return@forEachRepresentation
            variants += Variant(
                url = baseUrl,
                bandwidth = rep.getAttribute("bandwidth").toLongOrNull() ?: 0,
                width = attr(rep, set, "width")?.toIntOrNull(),
                height = attr(rep, set, "height")?.toIntOrNull(),
                codecs = attr(rep, set, "codecs"),
                id = rep.getAttribute("id"),
                kind = kind,
                language = set.getAttribute("lang").ifBlank { null },
                name = set.getAttribute("label").ifBlank { null },
            )
        }
        return Manifest(variants.sortedWith(compareBy<Variant> { it.kind }.thenByDescending { it.bandwidth }), duration,
            live = mpd.getAttribute("type") == "dynamic")
    }

    /** The segments of representation [id]. */
    fun track(xml: String, baseUrl: String, id: String): Track {
        val mpd = root(xml)
        val duration = parseDuration(mpd.getAttribute("mediaPresentationDuration"))
        var found: Track? = null
        forEachRepresentation(mpd, baseUrl) { set, rep, base ->
            if (found != null || rep.getAttribute("id") != id) return@forEachRepresentation
            val kind = kindOf(set, rep) ?: Track.VIDEO
            val mime = attr(rep, set, "mimeType") ?: ""
            val container = when {
                kind == Track.SUBTITLES && mime.contains("vtt") -> "vtt"
                mime.contains("webm") -> "webm"
                else -> "mp4"
            }
            val template = child(rep, "SegmentTemplate") ?: child(set, "SegmentTemplate")
            val list = child(rep, "SegmentList") ?: child(set, "SegmentList")
            found = when {
                template != null -> fromTemplate(template, child(set, "SegmentTemplate"), rep, base, duration, kind, container)
                list != null -> fromList(list, base, kind, container)
                else -> Track(kind, null, listOf(Segment(base, duration)), container)
            }
        }
        return found ?: error("Representation $id not found")
    }

    private fun fromTemplate(t: Element, parent: Element?, rep: Element, base: String, periodSec: Double, kind: String, container: String): Track {
        fun a(name: String) = t.getAttribute(name).ifBlank { parent?.getAttribute(name).orEmpty() }
        val timescale = a("timescale").toLongOrNull() ?: 1
        val start = a("startNumber").toLongOrNull() ?: 1
        val media = a("media")
        val id = rep.getAttribute("id")
        val bw = rep.getAttribute("bandwidth")
        val init = a("initialization").takeIf { it.isNotBlank() }?.let { Segment(resolve(base, fill(it, id, bw, null, null))) }
        val segments = mutableListOf<Segment>()
        val timeline = child(t, "SegmentTimeline") ?: parent?.let { child(it, "SegmentTimeline") }
        if (timeline != null) {
            var time = 0L
            var number = start
            children(timeline, "S").forEach { s ->
                s.getAttribute("t").toLongOrNull()?.let { time = it }
                val d = s.getAttribute("d").toLong()
                val r = s.getAttribute("r").toIntOrNull() ?: 0
                // r = -1 means "repeat until the end of the period".
                val count = if (r < 0) ceil((periodSec * timescale - time) / d).toInt().coerceAtLeast(1) else r + 1
                repeat(count) {
                    segments += Segment(resolve(base, fill(media, id, bw, number, time)), d.toDouble() / timescale, sequence = number)
                    time += d
                    number++
                }
            }
        } else {
            val d = a("duration").toLongOrNull() ?: 0
            val count = if (d > 0) ceil(periodSec * timescale / d).toInt() else 0
            for (i in 0 until count) {
                val n = start + i
                segments += Segment(resolve(base, fill(media, id, bw, n, i * d)), d.toDouble() / timescale, sequence = n)
            }
        }
        return Track(kind, init, segments, container)
    }

    private fun fromList(list: Element, base: String, kind: String, container: String): Track {
        val init = child(list, "Initialization")?.let { i ->
            val (off, len) = range(i.getAttribute("range"))
            Segment(resolve(base, i.getAttribute("sourceURL").ifBlank { base }), offset = off, length = len)
        }
        val timescale = list.getAttribute("timescale").toLongOrNull() ?: 1
        val d = list.getAttribute("duration").toDoubleOrNull()?.div(timescale) ?: 0.0
        val segments = children(list, "SegmentURL").mapIndexed { i, s ->
            val (off, len) = range(s.getAttribute("mediaRange"))
            Segment(resolve(base, s.getAttribute("media").ifBlank { base }), d, off, len, sequence = i.toLong())
        }
        return Track(kind, init, segments, container)
    }

    /** Fills $RepresentationID$, $Bandwidth$, $Number$ and $Time$ (with optional %0Nd widths). */
    fun fill(template: String, id: String, bandwidth: String, number: Long?, time: Long?): String =
        Regex("""\$(RepresentationID|Bandwidth|Number|Time|)(%0(\d+)d)?\$""").replace(template) { m ->
            val value = when (m.groupValues[1]) {
                "" -> return@replace "$"
                "RepresentationID" -> return@replace id
                "Bandwidth" -> bandwidth.toLongOrNull()
                "Number" -> number
                else -> time
            } ?: 0
            val width = m.groupValues[3].toIntOrNull()
            if (width != null) value.toString().padStart(width, '0') else value.toString()
        }

    /** ISO-8601 durations as used by MPD: PT1H2M3.5S, P1DT2H. */
    fun parseDuration(s: String?): Double {
        if (s.isNullOrBlank()) return 0.0
        val m = Regex("""P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?""").find(s) ?: return 0.0
        val (d, h, min, sec) = m.destructured
        return (d.toDoubleOrNull() ?: 0.0) * 86400 + (h.toDoubleOrNull() ?: 0.0) * 3600 + (min.toDoubleOrNull() ?: 0.0) * 60 + (sec.toDoubleOrNull() ?: 0.0)
    }

    private fun root(xml: String): Element {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = false
        // A manifest is untrusted input: no external entities.
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        return f.newDocumentBuilder().parse(xml.byteInputStream()).documentElement
    }

    private fun forEachRepresentation(mpd: Element, baseUrl: String, block: (set: Element, rep: Element, base: String) -> Unit) {
        val mpdBase = baseOf(mpd, baseUrl)
        // Only the first period: multi-period manifests are mostly ads stitched in.
        val period = children(mpd, "Period").firstOrNull() ?: return
        val periodBase = baseOf(period, mpdBase)
        children(period, "AdaptationSet").forEach { set ->
            val setBase = baseOf(set, periodBase)
            children(set, "Representation").forEach { rep -> block(set, rep, baseOf(rep, setBase)) }
        }
    }

    private fun kindOf(set: Element, rep: Element): String? {
        val type = set.getAttribute("contentType").ifBlank { attr(rep, set, "mimeType")?.substringBefore('/') ?: "" }
        return when {
            type.startsWith("video") -> Track.VIDEO
            type.startsWith("audio") -> Track.AUDIO
            type.startsWith("text") || (attr(rep, set, "mimeType")?.contains("vtt") == true) -> Track.SUBTITLES
            else -> null
        }
    }

    private fun attr(rep: Element, set: Element, name: String) = rep.getAttribute(name).ifBlank { set.getAttribute(name) }.ifBlank { null }

    private fun baseOf(e: Element, parent: String) = child(e, "BaseURL")?.textContent?.trim()?.let { resolve(parent, it) } ?: parent

    private fun resolve(base: String, ref: String) = HlsParser.resolve(base, ref)

    private fun range(s: String?): Pair<Long?, Long?> {
        if (s.isNullOrBlank()) return null to null
        val (a, b) = s.split('-').map { it.trim().toLong() }
        return a to (b - a + 1)
    }

    private fun children(e: Element, name: String): List<Element> {
        val out = mutableListOf<Element>()
        var n: Node? = e.firstChild
        while (n != null) {
            if (n is Element && (n.tagName == name || n.tagName.endsWith(":$name"))) out += n
            n = n.nextSibling
        }
        return out
    }

    private fun child(e: Element, name: String) = children(e, name).firstOrNull()
}

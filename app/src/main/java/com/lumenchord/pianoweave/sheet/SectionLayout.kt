package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest

/**
 * One section as the user keeps it: [start] to [end] (excluded) in the chart's units, the server's guess ([name],
 * [number]) kept so an unnamed section still shows it in the user's language, its [group], how often it is played in a
 * row ([times]), and the user's own [label] (blank: the guess), given at [labelAt].
 */
data class UserSection(
    val start: Int,
    val end: Int,
    val name: String,
    val number: Int,
    val group: Int,
    val times: Int,
    val label: String,
    val labelAt: Long
) {
    internal val shape get() = listOf(start, end, group, times)
}

/**
 * The sections of one song as the user made them: once there is one, it replaces the server's guessed sections, and a
 * chart made again (another server, a newer engraving) never changes it. Made from the chart's sections at the first
 * edit, in its units ([unitIsBars]: bars, else chord changes) and for its [unitCount] (bars or changes): a chart made
 * again with another count still gets this layout, cut to fit, and says so ([fitted]).
 *
 * [structureAt] is when its ranges were last changed. Two devices' layouts of the same ranges merge section by section
 * (the later label of each); of different ranges, the later layout wins whole ([merge]). Renaming is all there is to
 * edit today; the editor to come changes ranges through [withSections].
 */
class SectionLayout(
    val unitIsBars: Boolean,
    val unitCount: Int,
    val structureAt: Long,
    sections: List<UserSection>,
    /**
     * Reset to the chart's own sections at [structureAt]: kept (and synced) as this empty layout, so another device's
     * older layout gives way to it rather than coming back.
     */
    val isReset: Boolean = false
) {
    val sections: List<UserSection> = sections.sortedBy { it.start }

    /** This layout on a chart of [chart]'s units: the sections cut to it, and whether anything had to be cut. */
    fun fitted(chart: ChordChart, unitTotal: Int): Pair<List<ChartSection>, Boolean> {
        if (isReset) return chart.sections to false
        if (unitIsBars != chart.unitIsBars) return chart.sections to true
        val byStart = chart.sections.associateBy { it.start }
        var cut = unitCount != unitTotal
        val kept = ArrayList<ChartSection>()
        for (s in sections) {
            val end = minOf(s.end, unitTotal)
            if (s.start >= end) {
                cut = true
                continue
            }
            // The key the chart found for a section starting here, if it did
            kept += ChartSection(s.name, s.number, s.group, s.start, end, null, byStart[s.start]?.key, s.times, s.label.ifBlank { null })
        }
        // A repeat is written by name: the first section of its group before it
        val firstOfGroup = HashMap<Int, Int>()
        return kept.mapIndexed { i, s ->
            val first = firstOfGroup.getOrPut(s.group) { i }
            if (first != i) s.copy(repeatOf = first) else s
        } to cut
    }

    /**
     * Section [index] labelled [label] at [at] (blank: back to the guess); with [wholeGroup], every section of its
     * group, numbered in order when there are several ("Refrain 1", "Refrain 2": [numbered] words them).
     */
    fun renamed(index: Int, label: String, wholeGroup: Boolean, at: Long, numbered: (String, Int) -> String): SectionLayout {
        val section = sections.getOrNull(index) ?: return this
        val clean = clean(label)
        val members = if (wholeGroup) sections.withIndex().filter { it.value.group == section.group }.map { it.index } else listOf(index)
        return SectionLayout(unitIsBars, unitCount, structureAt, sections.mapIndexed { i, s ->
            val place = members.indexOf(i)
            when {
                place < 0 -> s
                clean.isEmpty() || members.size == 1 -> s.copy(label = clean, labelAt = at)
                else -> s.copy(label = clean(numbered(clean, place + 1)), labelAt = at)
            }
        })
    }

    /** Back to the chart's own sections, at [at]: a reset other devices take too. */
    fun reset(at: Long) = SectionLayout(unitIsBars, unitCount, at, emptyList(), isReset = true)

    /** [previous] again after a reset (its undo), at [at], so it wins over the reset wherever that went. */
    fun restored(previous: SectionLayout, at: Long) =
        SectionLayout(previous.unitIsBars, previous.unitCount, at, previous.sections.map { it.copy(labelAt = at) }, previous.isReset)

    /** The index of the section starting at [start], or -1. */
    fun indexAt(start: Int): Int = sections.indexOfFirst { it.start == start }

    /** The editor's hook: new ranges (split, merged, moved, added), made at [at]. */
    fun withSections(sections: List<UserSection>, at: Long) = SectionLayout(unitIsBars, unitCount, at, sections)

    fun merge(other: SectionLayout): SectionLayout {
        if (!isReset && !other.isReset && unitIsBars == other.unitIsBars && sections.map { it.shape } == other.sections.map { it.shape }) {
            return SectionLayout(unitIsBars, maxOf(unitCount, other.unitCount), maxOf(structureAt, other.structureAt),
                sections.zip(other.sections) { a, b -> maxOf(a, b, compareBy({ it.labelAt }, { it.label })) })
        }
        return maxOf(this, other, compareBy({ it.structureAt }, { it.version }))
    }

    fun toJson(): String {
        val array = JsonArray()
        for (s in sections) array.add(JsonObject().apply {
            addProperty("start", s.start)
            addProperty("end", s.end)
            addProperty("name", s.name)
            addProperty("number", s.number)
            addProperty("group", s.group)
            addProperty("times", s.times)
            addProperty("label", s.label)
            addProperty("label_at", s.labelAt)
        })
        return JsonObject().apply {
            addProperty("version", FORMAT)
            addProperty("unit", if (unitIsBars) "bars" else "changes")
            addProperty("unit_count", unitCount)
            addProperty("structure_at", structureAt)
            if (isReset) addProperty("reset", true)
            add("sections", array)
        }.toString()
    }

    /** Names the same layout on every device: changes with any edit, so a sync sees one from the listing. */
    val version: String
        get() = MessageDigest.getInstance("SHA-256").digest(toJson().toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it) }

    override fun equals(other: Any?) = other is SectionLayout && other.toJson() == toJson()
    override fun hashCode() = toJson().hashCode()

    companion object {
        const val FORMAT = 1
        const val MAX_SECTIONS = 3_000
        const val MAX_LABEL = 60

        /** The sections to show on [chart] ([unitTotal] units): [layout]'s, fitted, when the user made one; whether it was cut. */
        fun sectionsFor(chart: ChordChart, unitTotal: Int, layout: SectionLayout?): Pair<List<ChartSection>, Boolean> =
            layout?.fitted(chart, unitTotal) ?: (chart.sections to false)

        /** The layout to edit: [layout], or, where there is none or it was reset, the chart's sections as the user's. */
        fun editable(chart: ChordChart, unitTotal: Int, layout: SectionLayout?, at: Long): SectionLayout =
            layout?.takeIf { !it.isReset } ?: of(chart, unitTotal, at)

        /** The chart's own sections as the user's, to edit: made at the first edit. */
        fun of(chart: ChordChart, unitTotal: Int, at: Long) = SectionLayout(chart.unitIsBars, unitTotal, at, chart.sections.map {
            UserSection(it.start, it.end, it.name, it.number, it.group, it.times, it.label.orEmpty(), 0)
        })

        /** A label as kept: one line, no control characters, at most [MAX_LABEL] characters. */
        fun clean(label: String): String = label.filter { !it.isISOControl() }.trim().take(MAX_LABEL).trim()

        /** Never throws: null for anything that isn't a whole layout this version can read (see [isNewer]). */
        fun parse(json: String): SectionLayout? = try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("version").asInt != FORMAT) null
            else {
                val unitCount = root.get("unit_count").asInt
                val sections = root.getAsJsonArray("sections").map { element ->
                    val e = element.asJsonObject
                    UserSection(
                        start = e.get("start").asInt,
                        end = e.get("end").asInt,
                        name = e.get("name")?.asString?.takeIf { it in ChordChart.SECTION_NAMES } ?: "section",
                        number = e.get("number")?.asInt?.coerceIn(0, 9_999) ?: 0,
                        group = e.get("group").asInt,
                        times = e.get("times")?.asInt?.coerceIn(1, 999) ?: 1,
                        label = clean(e.get("label")?.asString.orEmpty()),
                        labelAt = e.get("label_at")?.asLong ?: 0
                    )
                }.sortedBy { it.start }
                val valid = unitCount in 1..1_000_000 && sections.size <= MAX_SECTIONS &&
                        sections.all { it.start in 0 until it.end && it.end <= unitCount && it.group >= 0 } &&
                        sections.zipWithNext().all { (a, b) -> a.end <= b.start }
                if (!valid) null
                else SectionLayout(root.get("unit").asString == "bars", unitCount, root.get("structure_at").asLong, sections,
                    isReset = root.get("reset")?.asBoolean ?: false)
            }
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }

        /** Written by a newer version (left as it is in Drive, never replaced by this one's). */
        fun isNewer(json: String): Boolean =
            runCatching { JsonParser.parseString(json).asJsonObject.get("version").asInt > FORMAT }.getOrDefault(false)
    }
}

/** The user's section layouts as a song sidecar of their own kind, `section-layout` ([UserSidecars]). */
fun sectionLayoutSidecars(store: SongFileStore) = UserSidecars(
    store = store,
    kind = "section-layout",
    parse = SectionLayout::parse,
    isNewer = SectionLayout::isNewer,
    merge = { ours, theirs -> ours.merge(theirs) },
    json = { it.toJson() },
    version = { it.version },
    updatedAt = { layout -> maxOf(layout.structureAt, layout.sections.maxOfOrNull { it.labelAt } ?: 0) }
)

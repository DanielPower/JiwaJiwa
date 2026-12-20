package ca.danielpower.jstudy.core

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.time.Instant

/**
 * The stories as they're written, in tools/stories (see its AGENTS.md), put
 * together into the app's path.json. A chapter keeps each sentence beside its
 * English; the app wants the text joined, a quote from one of the cast on a
 * line of its own, and the English in a list.
 */
object StorySource {
    fun dir(root: File) = File(root, "tools/stories")

    /** path.json as it should be for the stories in [root]'s tools/stories. */
    fun pathJson(root: File): String {
        val dir = dir(root)
        val listing = read(File(dir, "stories.json"))
        // A plain list of story ids, or that list as "stories" beside the named checkpoints ("points").
        val ids = (if (listing is JsonObject) listing.getValue("stories") else listing).jsonArray.map { it.jsonPrimitive.content }
        val all = File(dir, "series").listFiles { f -> f.isDirectory }.orEmpty()
        // A folder with no story.json holds chapters moved into another story (see story()).
        val folders = all.filter { File(it, "story.json").exists() }.map { it.name }.toSet()
        require(folders == ids.toSet()) {
            "tools/stories/stories.json and series/ disagree: listed only ${ids - folders}, folders only ${folders - ids.toSet()}"
        }
        val metas = ids.associateWith { read(File(dir, "series/$it/story.json")).jsonObject }
        // Chapters a story lists from another story's folder: a story split in two keeps its chapters' ids (#1276).
        val lent = metas.values.flatMap { m -> m["chapters"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty() }
            .filter { '/' in it && it.substringBefore('/') in folders }
            .groupBy({ it.substringBefore('/') }, { it.substringAfter('/') })
        val built = ids.map { story(File(dir, "series/$it"), lent[it].orEmpty().toSet()) }
        val shelf = Shelf(built, (listing as? JsonObject)?.get("points")?.jsonObject.orEmpty(), genres(dir))
        val stories = built.map { s -> JsonObject(s + shelf.place(s.text("id"), metas.getValue(s.text("id")))) }
        val listed = stories.flatMap { s -> s.getValue("chapters").jsonArray.map { it.jsonObject.text("id") } }
        require(listed.size == listed.toSet().size) { "a chapter is in two stories: ${listed.groupBy { it }.filter { it.value.size > 1 }.keys}" }
        val moved = all.filter { it.name !in folders }.flatMap { f ->
            f.listFiles { c -> c.name.endsWith(".json") }.orEmpty().map { "${f.name}/${it.name.removeSuffix(".json")}" }
        }
        require(listed.containsAll(moved)) { "no story lists ${moved - listed.toSet()}: list it by id in a story's chapters, or give its folder a story.json" }
        val path = buildJsonObject {
            putJsonArray("series") { for (s in stories) add(s) }
            putJsonArray("grammar") { for (t in read(File(dir, "grammar.json")).jsonArray) add(topic(t.jsonObject)) }
            // The Fish Audio voices the stories are recorded in, so the app finds each sentence's clip.
            File(dir, "voices.json").takeIf { it.exists() }?.let { put("voices", read(it)) }
            // What each name that isn't one of the cast is, for the word pane.
            File(dir, "names.json").takeIf { it.exists() }?.let { put("names", read(it)) }
            // The library's genres, in the order Read shows them.
            File(dir, "genres.json").takeIf { it.exists() }?.let { put("genres", read(it)) }
            // How much to turn each voice up or down, measured when it was first recorded.
            File(dir, "levels.json").takeIf { it.exists() }?.let { put("levels", read(it)) }
        }
        return pretty.encodeToString(JsonElement.serializer(), path) + "\n"
    }

    /**
     * A story: story.json lists its chapters' slugs in reading order, and each
     * is a file of that name. A chapter's id is the story's id and its slug
     * (share-house/trash-day), so chapters can be added or moved anywhere
     * without changing the ids saved progress uses. A chapter moved in from
     * a story of its own is listed by its id (tokyo-mountains/tokyo-mountains)
     * and stays in its old folder, which then has no story.json, so it keeps
     * that id. So does a chapter [lent] to the story split off this one
     * (share-house/summer in Summer to Snow): its file stays here, and only
     * the other story lists it.
     */
    private fun story(folder: File, lent: Set<String> = emptySet()): JsonObject {
        val id = folder.name
        require(id.matches(SLUG) && id != "grammar") { "$id: a story's id is lowercase words joined by hyphens, and not \"grammar\"" }
        val meta = read(File(folder, "story.json")).jsonObject
        val slugs = meta["chapters"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        require(slugs.isNotEmpty()) { "$id: story.json lists no \"chapters\"" }
        for (slug in slugs) require(slug.split('/').all { it.matches(SLUG) } && slug.count { it == '/' } <= 1) { "$id: chapter \"$slug\" should be lowercase words joined by hyphens" }
        require(slugs.size == slugs.toSet().size) { "$id: a chapter is listed twice: ${slugs.groupBy { it }.filter { it.value.size > 1 }.keys}" }
        val own = slugs.filter { '/' !in it }
        val files = folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().map { it.name.removeSuffix(".json") }.toSet()
        require(files == own.toSet() + lent) { "$id: story.json and the chapter files disagree: listed only ${own - files}, files only ${files - own.toSet() - lent}" }
        val series = folder.parentFile
        for (moved in slugs - own.toSet()) {
            require(File(series, "$moved.json").exists()) { "$id: no chapter $moved" }
        }
        meta["moved"]?.jsonObject?.forEach { (chapter, date) ->
            require(chapter in slugs - own.toSet()) { "$id: \"moved\" names $chapter, which isn't a chapter moved in from another story" }
            require(runCatching { Instant.parse(date.jsonPrimitive.content) }.isSuccess) { "$id: \"moved\" gives $chapter a time like 2026-12-05T02:42:04Z" }
        }
        return buildJsonObject {
            put("id", id)
            put("title", meta.text("title"))
            put("blurb", meta.text("blurb"))
            meta["premise"]?.let { put("premise", it) }
            meta["premise_short"]?.let { put("premise_short", it) }
            meta["continues"]?.let { put("continues", it) }
            meta["continues_line"]?.let { put("continues_line", it) }
            put("after", meta["after"] ?: JsonArray(emptyList()))
            val labels = speakerLabels(id, meta) ?: SpeakerLabels.SHOWN
            putJsonArray("chapters") {
                for (slug in slugs) {
                    val chapterId = if ('/' in slug) slug else "$id/$slug"
                    add(chapter(chapterId, read(File(series, "$chapterId.json")).jsonObject, labels))
                }
            }
            if (meta["prologue"]?.jsonPrimitive?.boolean == true) put("prologue", true)
            meta["narrator"]?.let { put("narrator", it) }
            meta["names"]?.let { names ->
                for (n in names.jsonArray) require(Kana.isKana(n.jsonPrimitive.content)) { "$id: \"names\" lists ${n.jsonPrimitive.content}, which isn't kana: only kana names need listing" }
                put("names", names)
            }
            meta["moved"]?.let { put("moved", it) }
        }
    }

    /**
     * A chapter: its paragraphs are lists of sentences with their English, and notes (`{"note": …}`) between them.
     * A sentence's own pins ([Line.pins]) stay in tools/stories: the story tools apply them ([linePins]).
     */
    private fun chapter(id: String, c: JsonObject, storyLabels: SpeakerLabels): JsonObject {
        require(c["plot"]?.jsonPrimitive?.content.orEmpty().isNotBlank()) { "$id: give it a one-line \"plot\"" }
        val paragraphs = ArrayList<List<Line>>()
        val scenes = ArrayList<Int>()
        val stages = ArrayList<Pair<Int, String>>()
        val notes = buildJsonArray {
            for (block in c.getValue("paragraphs").jsonArray) {
                if (block is JsonObject && "scene" in block) {
                    require(block.size == 1 && block.text("scene") == "true") { "$id: a scene marker is {\"scene\": true} and nothing else" }
                    require(paragraphs.isNotEmpty()) { "$id: a scene marker goes between paragraphs; the chapter's start is a scene already" }
                    scenes += paragraphs.size
                } else if (block is JsonObject) {
                    // Shown from a marker after the paragraph before it, so it can't open the chapter.
                    require(paragraphs.isNotEmpty()) { "$id: a note goes after the paragraph it's about, not first" }
                    addJsonObject { put("before", paragraphs.size); put("text", block.text("note")) }
                } else {
                    paragraph(id, block.jsonArray, paragraphs, stages)
                }
            }
        }
        return buildJsonObject {
            put("id", id)
            put("title", c.text("title"))
            put("plot", c.text("plot"))
            // The scene for a learner about to read it, and the brief for its thumbnail (#2169); not every chapter has them yet.
            for (key in listOf("description", "image", "image_shared")) c[key]?.let { put(key, it) }
            put("body", paragraphs.joinToString("\n\n") { p -> p.joinToString("") { it.jp } })
            putJsonArray("translations") { for (p in paragraphs) for (l in p) add(l.en) }
            if (notes.isNotEmpty()) put("notes", notes)
            if (scenes.isNotEmpty()) putJsonArray("scenes") { for (p in scenes) add(p) }
            if (stages.isNotEmpty()) putJsonArray("stages") { for ((p, text) in stages) addJsonObject { put("before", p); put("text", text) } }
            c["readings"]?.let { put("readings", it) }
            c["senses"]?.let { put("senses", it) }
            c["entries"]?.let { put("entries", it) }
            c["topic"]?.let { put("topic", it) }
            c["meets"]?.let { put("meets", it) }
            val labels = speakerLabels(id, c) ?: storyLabels
            if (labels != SpeakerLabels.SHOWN) put("speakerLabels", labels.id)
        }
    }

    /**
     * The key of a stage line (#2194, #2195): a short English line inside a paragraph's list, `{"stage": "Yuki points
     * at the ticket machine."}`, drawn on a line of its own. One constant, so the markup can change in one place.
     */
    const val STAGE = "stage"

    /** [item]'s stage line, or null where it's a [Japanese, English] line. */
    fun stageOf(page: String, item: JsonElement): String? {
        if (item !is JsonObject) return null
        require(item.keys == setOf(STAGE) && item.getValue(STAGE).let { it is JsonPrimitive && it.isString }) { "$page: a stage line is {\"$STAGE\": \"English…\"} and nothing else: $item" }
        return item.text(STAGE)
    }

    /**
     * A paragraph as written ([block]) added to [paragraphs] as the reader reads it ([lines]), each stage line in it
     * ending the read paragraph before it and kept in [stages] with the read paragraph it's drawn before.
     */
    private fun paragraph(page: String, block: JsonArray, paragraphs: MutableList<List<Line>>, stages: MutableList<Pair<Int, String>>) {
        var run = ArrayList<Line>()
        fun flush() {
            if (run.isNotEmpty()) paragraphs += lines(listOf(run)) { it.jp }
            run = ArrayList()
        }
        for (item in block) {
            val stage = stageOf(page, item)
            if (stage == null) run += line(page, item) else {
                flush()
                stages += paragraphs.size to stage
            }
        }
        flush()
    }

    /** A chapter's paragraphs as the reader reads them, stage lines left out. */
    private fun readParagraphs(page: String, blocks: List<JsonArray>): List<List<Line>> =
        ArrayList<List<Line>>().also { out -> for (b in blocks) paragraph(page, b, out, ArrayList()) }

    /** The `speakerLabels` a story.json or a chapter names, or null where it's left out. */
    private fun speakerLabels(id: String, o: JsonObject): SpeakerLabels? {
        val named = o["speakerLabels"]?.jsonPrimitive?.content ?: return null
        return requireNotNull(SpeakerLabels.parse(named)) { "$id: \"speakerLabels\" is $named, not one of ${SpeakerLabels.entries.joinToString { it.id }}" }
    }

    /**
     * Where each story sits in the library (#684): its kind, the chapter a
     * library story starts from, its genres and level. Each may be left out,
     * and is then worked out from the old fields: a prologue is a prologue, a
     * story that branches off a chapter (`after` names a chapter) is a library
     * story starting from that chapter, and the rest are the
     * foundation. A library story written with `from` has no `after`; the app
     * still reads one (until #706 and #707), so path.json's is made from `from`.
     * A library story written with `after` alone is read for one release more.
     */
    private class Shelf(stories: List<JsonObject>, points: Map<String, JsonElement>, private val genres: List<String>) {
        private val order = stories.flatMap { s -> s.getValue("chapters").jsonArray.map { it.jsonObject.text("id") } }
        private val last = stories.associate { s -> s.text("id") to s.getValue("chapters").jsonArray.last().jsonObject.text("id") }

        /** Named checkpoints, each to its chapter: a chapter id, or a story id for its last chapter. */
        val points: Map<String, String> = points.mapValues { (name, at) ->
            require(name.matches(SLUG)) { "stories.json: checkpoint \"$name\" should be lowercase words joined by hyphens" }
            chapter(at.jsonPrimitive.content) ?: throw IllegalArgumentException("stories.json: checkpoint $name names ${at.jsonPrimitive.content}, which is no story or chapter")
        }

        private fun chapter(at: String) = if ('/' in at) at.takeIf { it in order } else last[at]

        fun place(id: String, meta: JsonObject): Map<String, JsonElement> {
            // Kinds replaced it (#705): a story with nothing new to learn is worked out per learner.
            require("side" !in meta) { "$id: \"side\" is gone; run tools/stories/headers.py to write its \"kind\" and \"from\"" }
            val prologue = meta["prologue"]?.jsonPrimitive?.boolean == true
            val after = meta["after"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
            val kind = meta["kind"]?.jsonPrimitive?.content?.let { k ->
                StoryKind.parse(k) ?: throw IllegalArgumentException("$id: \"kind\" is $k, not one of ${StoryKind.entries.joinToString { it.id }}")
            } ?: when {
                prologue -> StoryKind.PROLOGUE
                after.any { '/' in it } -> StoryKind.LIBRARY
                else -> StoryKind.FOUNDATION
            }
            require(prologue == (kind == StoryKind.PROLOGUE)) { "$id: a prologue has \"prologue\": true and \"kind\": \"prologue\", or neither" }
            val from = when {
                "from" in meta -> {
                    require(kind == StoryKind.LIBRARY) { "$id: only a library story has \"from\"; a ${kind.id} story follows its \"after\"" }
                    val at = meta.text("from")
                    points[at] ?: chapter(at) ?: throw IllegalArgumentException("$id: \"from\" is $at, which is no checkpoint, story or chapter")
                }
                kind == StoryKind.LIBRARY -> {
                    // Until the headers are rewritten (#704), a library story starts from its one "after".
                    require(after.size == 1) { "$id: a library story starts from one chapter: give it \"from\"" }
                    chapter(after.single()) ?: throw IllegalArgumentException("$id: \"after\" names ${after.single()}, which is no story or chapter")
                }
                else -> null
            }
            // The app places a library story by its "after": its "from" as written, or a checkpoint's chapter.
            val follows = meta["from"]?.jsonPrimitive?.content?.takeIf { "after" !in meta }?.let { at -> points[at] ?: at }
            val setInFoundation = meta["setting"]?.jsonPrimitive?.content == "foundation"
            meta["setting"]?.jsonPrimitive?.content?.let { setting ->
                require(kind == StoryKind.LIBRARY) { "$id: only a library story has \"setting\"" }
                require(setting == "foundation") { "$id: \"setting\" is $setting; the only one is foundation" }
            }
            val named = meta["genres"]?.jsonArray?.map { it.jsonPrimitive.content }
            if (named != null) {
                require(kind == StoryKind.LIBRARY) { "$id: only a library story has \"genres\"" }
                require(named.size in 1..2 && named.toSet().size == named.size) { "$id: \"genres\" is one genre, then an optional second" }
                for (g in named) require(g in genres) { "$id: genre \"$g\" isn't in tools/stories/genres.json (${genres.joinToString()})" }
            }
            val level = meta["level"]?.jsonPrimitive?.content?.also {
                require(it in LEVELS) { "$id: \"level\" is $it, not one of ${LEVELS.joinToString()}" }
            } ?: when (kind) {
                StoryKind.CORE -> "N4"
                // From the foundation's end on, a library story is N4 reading.
                StoryKind.LIBRARY -> points["foundation-end"]?.let { end -> if (order.indexOf(from) >= order.indexOf(end)) "N4" else "N5" } ?: "N5"
                else -> "N5"
            }
            return buildMap {
                put("kind", JsonPrimitive(kind.id))
                from?.let { put("from", JsonPrimitive(it)) }
                follows?.let { put("after", JsonArray(listOf(JsonPrimitive(it)))) }
                if (!named.isNullOrEmpty()) put("genres", JsonArray(named.map(::JsonPrimitive)))
                put("level", JsonPrimitive(level))
                // StoryTools.earlyTier's meaning: from before the foundation's end, with a cast of its own.
                val end = points["foundation-end"]
                if (kind == StoryKind.LIBRARY && !setInFoundation && end != null && from != end && order.indexOf(from) in 0 until order.indexOf(end)) put("early_tier", JsonPrimitive(true))
                if (setInFoundation) put("set_in_foundation", JsonPrimitive(true))
            }
        }
    }

    /**
     * The library stories set in the foundation's scenes with its cast (`"setting": "foundation"`, #684), by id:
     * its cast speak in them without being met again.
     */
    fun foundationSet(root: File): Set<String> =
        File(dir(root), "series").listFiles { f -> File(f, "story.json").exists() }.orEmpty()
            .filter { read(File(it, "story.json")).jsonObject["setting"]?.jsonPrimitive?.content == "foundation" }.map { it.name }.toSet()

    /** The named checkpoints in stories.json as written, each to a chapter or story id ([Shelf.points] resolves and checks them). */
    fun points(root: File): Map<String, String> =
        (read(File(dir(root), "stories.json")) as? JsonObject)?.get("points")?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.content }

    /** The genre ids a story may name, in the order Read shows them. */
    private fun genres(dir: File): List<String> =
        File(dir, "genres.json").takeIf { it.exists() }?.let { f -> read(f).jsonArray.map { it.jsonObject.text("id") } }.orEmpty()

    /** The genres in genres.json, each id with its English label, in the order Read shows them. */
    fun genreLabels(root: File): List<Pair<String, String>> =
        File(dir(root), "genres.json").takeIf { it.exists() }?.let { f -> read(f).jsonArray.map { it.jsonObject.text("id") to it.jsonObject.text("label") } }.orEmpty()

    private val LEVELS = listOf("N5", "N4", "N3", "N2", "N1")

    /**
     * A paragraph's quotes marked with a speaker (ユキ|「…」), [jp] says, each go on a line of their own. A sentence
     * with a quote attributed inside it (ケンタ>「…」と…) starts one, which the narration after it carries on. So
     * does a line written wholly in 『』 (a sign, a lyric) or 「」 (a quote with no speaker): in with the
     * narration, the sentence after it would run on from its closing 』 (#912), and a quote would run on from
     * the sentence before it (#1017).
     */
    private fun <T> lines(paragraphs: List<List<T>>, jp: (T) -> String): List<List<T>> = buildList {
        for (p in paragraphs) {
            var run = ArrayList<T>()
            for (s in p) {
                if ('|' in jp(s) || written(jp(s))) {
                    if (run.isNotEmpty()) add(run).also { run = ArrayList() }
                    add(listOf(s))
                } else {
                    if (Speech.of(jp(s)).inNarration && run.isNotEmpty()) add(run).also { run = ArrayList() }
                    run += s
                }
            }
            if (run.isNotEmpty()) add(run)
        }
    }

    /**
     * Whether [jp] is written wholly in 『』 or 「」: 『外の壁。』 or 「待ってるね。」, but not 『チケット』って、書いてあった。
     * or 「帰る」と言った。
     */
    private fun written(jp: String) = jp.trim().let { (it.startsWith('『') && it.endsWith('』')) || (it.startsWith('「') && it.endsWith('」')) }

    /**
     * A grammar topic: its parts are Japanese lines with their English, and
     * notes (plain strings) between them; `more` is the same, folded under
     * "More on …" after them; `forms` is a table of forms shown after the
     * first line (see the lesson guide in tools/stories/AGENTS.md).
     */
    private fun topic(t: JsonObject): JsonObject {
        val id = t.text("id")
        val lines = ArrayList<Pair<String, String>>()
        val more = t["more"]?.jsonArray
        var moreAt: Int? = null
        return buildJsonObject {
            for (key in listOf("id", "title", "title_en", "points", "summary")) put(key, t.getValue(key))
            t["early"]?.let { put("early", it) }
            t["own_lead"]?.let { put("own_lead", it) }
            t["speaker"]?.let { put("speaker", it) }
            t["forms_en"]?.let { meanings ->
                val forms = t.text("title").split(" / ").size
                require(meanings.jsonArray.size == forms) { "grammar/$id: forms_en has a meaning for each of the $forms forms in its title" }
                put("forms_en", meanings)
            }
            val notes = buildJsonArray {
                fun parts(parts: JsonArray, folded: Boolean) {
                    for (part in parts) {
                        if (part is JsonPrimitive) {
                            addJsonObject {
                                put("before", lines.size)
                                put("text", part.content)
                                if (folded) put("more", true)
                            }
                        } else {
                            lines += pair(part)
                        }
                    }
                }
                parts(t.getValue("parts").jsonArray, folded = false)
                require(lines.isNotEmpty()) { "grammar/$id: its parts start with the chapter's line" }
                if (more != null) {
                    moreAt = lines.size
                    parts(more, folded = true)
                }
            }
            moreAt?.let { put("more_at", it) }
            put("body", lines.joinToString("\n") { it.first })
            putJsonArray("translations") { for ((_, en) in lines) add(en) }
            put("notes", notes)
            t["forms"]?.let { forms ->
                val rows = forms.jsonObject.getValue("rows").jsonArray
                val columns = forms.jsonObject.getValue("head").jsonArray.size
                require(columns in 2..4) { "grammar/$id: forms has two to four headings" }
                for (r in rows) require(r.jsonArray.size == columns + 1) { "grammar/$id: a forms row is a cell for each heading, then English: $r" }
                put("forms", forms)
            }
        }
    }

    /**
     * Each page's Japanese sentences as written beside their English, by id
     * (arrival/narita, grammar/wa), so a check can name the one sentence the
     * reader splits in two.
     */
    fun sentences(root: File): Map<String, List<String>> {
        val dir = dir(root)
        val out = LinkedHashMap<String, List<String>>()
        for (folder in File(dir, "series").listFiles { f -> f.isDirectory }.orEmpty()) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty()) {
                out["${folder.name}/${file.name.removeSuffix(".json")}"] = read(file).jsonObject.getValue("paragraphs").jsonArray
                    .filterIsInstance<JsonArray>().flatMap { p -> p.filter { stageOf(file.path, it) == null }.map { line(file.path, it).jp } }
            }
        }
        for (t in read(File(dir, "grammar.json")).jsonArray) {
            val parts = t.jsonObject.getValue("parts").jsonArray + t.jsonObject["more"]?.jsonArray.orEmpty()
            out["grammar/${t.jsonObject.text("id")}"] = parts.filterIsInstance<JsonArray>().map { pair(it).first }
        }
        return out
    }

    /** names.json: what each name that isn't one of the cast is. */
    fun names(root: File): Map<String, String> = File(dir(root), "names.json").takeIf { it.exists() }
        ?.let { f -> read(f).jsonObject.mapValues { it.value.jsonPrimitive.content } }.orEmpty()

    /**
     * British spellings and usage in the stories' English, by page (a chapter,
     * a story's story.json, grammar/<id>): the app's English is American.
     * Ids and slugs are skipped, so a chapter's old slug can stay as it is.
     */
    fun britishSpellings(root: File): Map<String, List<String>> {
        val dir = dir(root)
        val out = LinkedHashMap<String, List<String>>()
        fun add(page: String, e: JsonElement) = british(e).takeIf { it.isNotEmpty() }?.let { out[page] = it.distinct() }
        for (folder in File(dir, "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }) {
                add(if (file.name == "story.json") folder.name else "${folder.name}/${file.name.removeSuffix(".json")}", read(file))
            }
        }
        for (t in read(File(dir, "grammar.json")).jsonArray) add("grammar/${t.jsonObject.text("id")}", t)
        File(dir, "names.json").takeIf { it.exists() }?.let { add("names.json", read(it)) }
        File(dir, "pairs.json").takeIf { it.exists() }?.let { add("pairs.json", read(it)) }
        return out
    }

    /** The British words in [text]'s English. */
    fun britishIn(text: String): List<String> = BRITISH.findAll(text).map { it.value }.toList()

    private fun british(e: JsonElement): List<String> = when (e) {
        is JsonPrimitive -> if (e.isString) britishIn(e.content) else emptyList()
        is JsonArray -> e.flatMap(::british)
        is JsonObject -> e.filterKeys { it !in IDS }.values.flatMap(::british)
    }

    /** Keys holding ids, slugs or Japanese only. */
    private val IDS = setOf("id", "after", "from", "kind", "setting", "genres", "level", "chapters", "topic", "points", "readings", "entries", "senses", "run_senses", "unmet", "voice", "narrator", "leads", "split_from")

    /** A short list of the British spellings and usage that crept into glosses before; not every one there is. */
    private val BRITISH = Regex(
        "\\b(?:(?:colour|favour|honour|neighbour|flavour|behaviour|humour)\\w*|(?:centre|theatre|metre|litre)s?|practis(?:e|ed|es|ing)|" +
            "(?:real|organ|apolog|recogn|memor)is(?:e|ed|es|ing|ation)|whilst|amongst|learnt|spelt|grey|mum|travell\\w*|" +
            "at the weekend|full stop|loads of)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** A grammar page's forms cells and note runs that may use words a reader hasn't met (`unmet`), and why (`unmet_why`). */
    data class Unmet(val cells: List<String>, val why: String?)

    /**
     * Each grammar page's [Unmet], by id (grammar/counters): forms cells and
     * runs of Japanese in notes shown for their form alone (一本 for its
     * sound change, 行った as an irregular past). Lessons don't
     * make cards, so it's for the story check only, not the app.
     */
    fun unmet(root: File): Map<String, Unmet> =
        read(File(dir(root), "grammar.json")).jsonArray.associate { t ->
            val o = t.jsonObject
            "grammar/${o.text("id")}" to Unmet(o["unmet"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(), o["unmet_why"]?.jsonPrimitive?.content)
        }

    /**
     * The chapter lines each grammar topic's page leaves out of "From your stories" (`skip_lines`, as
     * written there, by topic id): a line that uses the topic the wrong way on purpose, as a slip
     * (#1168: 参ります to a friend). The story check fails one no chapter has.
     */
    fun skipLines(root: File): Map<String, List<String>> =
        read(File(dir(root), "grammar.json")).jsonArray.associate { t ->
            val o = t.jsonObject
            o.text("id") to o["skip_lines"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        }.filterValues { it.isNotEmpty() }

    /**
     * What a word means in a grammar page's tappable Japanese (`run_senses`, by topic id: the word to its
     * sense, counting from 1, and the English the pane shows there), where its card's sense would contradict
     * the page: the ます lesson's お願いする is "to ask (a favor)", not お願い's "please (casual)" (#1442). The
     * English is ours, as pairs.json's is: the dictionary glosses お願い as a noun.
     */
    fun runSenses(root: File): Map<String, Map<String, VerbPairs.Card>> =
        read(File(dir(root), "grammar.json")).jsonArray.associate { t ->
            val o = t.jsonObject
            o.text("id") to o["run_senses"]?.jsonObject?.mapValues { (_, v) ->
                VerbPairs.Card(v.jsonObject.getValue("sense").jsonPrimitive.content.toInt(), v.jsonObject.text("en"))
            }.orEmpty()
        }.filterValues { it.isNotEmpty() }

    /**
     * The lines chapters name to open a lesson with (`leads`: topic id to the
     * sentence as written), by chapter id, in place of the line the tools
     * pick ([StoryPath.leads]). For a line that gives the chapter away.
     */
    fun leads(root: File): Map<String, Map<String, String>> {
        val out = LinkedHashMap<String, Map<String, String>>()
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val leads = read(file).jsonObject["leads"]?.jsonObject ?: continue
                out["${folder.name}/${file.name.removeSuffix(".json")}"] = leads.mapValues { it.value.jsonPrimitive.content }
            }
        }
        return out
    }

    /**
     * The chapters split off another (`split_from`, #1747): each later part's id to the id of the chapter it was
     * split from, which keeps its id as the first part. A slug alone names a chapter in the part's own folder.
     * Only the story check reads it, to hold what named the whole chapter to its last part.
     */
    fun splitFrom(root: File): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val from = read(file).jsonObject["split_from"]?.jsonPrimitive?.content ?: continue
                out["${folder.name}/${file.name.removeSuffix(".json")}"] = if ('/' in from) from else "${folder.name}/$from"
            }
        }
        return out
    }

    /**
     * A chapter's sentence: `[Japanese, English]`, then optionally the sentence's own pins, `{"senses": {…}}`
     * shaped as a chapter's (#888): a word on the line to a sense's number or one of its glosses, or to a sense
     * with English of its own for the whole form as written, `{"sense": 1, "en": "came running"}` (#2118), as a
     * lesson's `run_senses` gives it. The same part may hold `"narration": true`, for a bare line whose English
     * only looks like speech ([BareSpeech]).
     */
    private class Line(val jp: String, val en: String, val pins: Map<String, JsonElement>, val narration: Boolean)

    private fun line(page: String, e: JsonElement): Line {
        val parts = e.jsonArray
        require(parts.size in 2..3) { "$page: expected [Japanese, English] or [Japanese, English, {\"senses\": …}]: $e" }
        val (jp, en) = pair(JsonArray(parts.take(2)))
        val own = parts.getOrNull(2) ?: return Line(jp, en, emptyMap(), narration = false)
        require(own is JsonObject && own.isNotEmpty() && (own.keys - setOf("senses", "narration")).isEmpty()) {
            "$page: a line's third part is {\"senses\": {word: sense}} or {\"narration\": true}: $e"
        }
        val narration = own["narration"]?.also { require(it == JsonPrimitive(true)) { "$page: a line's \"narration\" is true or left out: $e" } } != null
        if ("senses" !in own) return Line(jp, en, emptyMap(), narration)
        val senses = own.getValue("senses") as? JsonObject
        fun own(v: JsonElement) = v is JsonObject && v.keys == setOf("sense", "en") && v.getValue("sense").jsonPrimitive.content.toIntOrNull() != null
        require(senses != null && senses.isNotEmpty() && senses.values.all { (it is JsonPrimitive && (it.isString || it.content.toIntOrNull() != null)) || own(it) }) {
            "$page: a line's \"senses\" pins a word on it to a sense's number, one of its glosses or {\"sense\": n, \"en\": \"…\"}, as a chapter's do: $e"
        }
        return Line(jp, en, senses, narration)
    }

    /** A chapter's line as written, for [BareSpeech]: [quoted] if it's inside 「」 or 『』, on this line or one before in its paragraph. */
    data class Written(val chapter: String, val jp: String, val en: String, val quoted: Boolean, val narration: Boolean)

    /** A chapter's `description`, `image` and `image_shared` as written (null where left out, any type), by chapter id, and each story's cover `image` by story id (#2186). */
    class Art(val chapters: Map<String, Map<String, JsonElement?>>, val covers: Map<String, JsonElement?>)

    fun art(root: File): Art {
        val chapters = LinkedHashMap<String, Map<String, JsonElement?>>()
        val covers = LinkedHashMap<String, JsonElement?>()
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            File(folder, "story.json").takeIf { it.exists() }?.let { covers[folder.name] = read(it).jsonObject["image"] }
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val c = read(file).jsonObject
                chapters["${folder.name}/${file.name.removeSuffix(".json")}"] = listOf("description", "image", "image_shared").associateWith { c[it] }
            }
        }
        return Art(chapters, covers)
    }

    /**
     * A chapter's stage line as written ([STAGE], #2194): its [text], and the English of the [Japanese, English] lines
     * next to it in its paragraph, [before] and [after] it, where it has them.
     */
    data class Stage(val chapter: String, val text: String, val before: String?, val after: String?)

    /** Every chapter's stage lines, in reading order. */
    fun stages(root: File): List<Stage> = buildList {
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val id = "${folder.name}/${file.name.removeSuffix(".json")}"
                for (paragraph in read(file).jsonObject.getValue("paragraphs").jsonArray.filterIsInstance<JsonArray>()) {
                    paragraph.forEachIndexed { k, item ->
                        val text = stageOf(id, item) ?: return@forEachIndexed
                        fun english(at: Int) = paragraph.getOrNull(at)?.takeIf { stageOf(id, it) == null }?.let { line(id, it).en }
                        add(Stage(id, text, english(k - 1), english(k + 1)))
                    }
                }
            }
        }
    }

    /** Every chapter's lines as written, notes aside. */
    fun writtenLines(root: File): List<Written> = buildList {
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val id = "${folder.name}/${file.name.removeSuffix(".json")}"
                for (paragraph in read(file).jsonObject.getValue("paragraphs").jsonArray.filterIsInstance<JsonArray>()) {
                    // A quote can run over several sentences, the middle ones with no bracket of their own.
                    var open = 0
                    for (l in paragraph.filter { stageOf(id, it) == null }.map { line(id, it) }) {
                        val opens = l.jp.count { it in "「『" }
                        add(Written(id, l.jp, l.en, open > 0 || opens > 0, l.narration))
                        open = maxOf(0, open + opens - l.jp.count { it in "」』" })
                    }
                }
            }
        }
    }

    /**
     * A line's pin of the sense one word on it means (#888), as a chapter's `senses` pin is written: the word
     * as written or its dictionary form, to a sense's [number] (from 1) or one of its glosses, [gloss]. The
     * line is [sentence], without its speaker, [at] characters into the chapter's read paragraph [paragraph].
     * It covers every use of the word on the line, or with [use] only that one, counted from 1: written `前#1`,
     * for a line that means two senses of a word (#1629). With [en], the pane shows that English of its own for the
     * use, in sense [number] (#2118): 走ってきた, "came running".
     */
    data class LinePin(val chapter: String, val paragraph: Int, val at: Int, val sentence: String, val text: String, val number: Int?, val gloss: String?, val use: Int? = null, val en: String? = null)

    /** Every chapter's line pins, in reading order. */
    fun linePins(root: File): List<LinePin> = buildList {
        for (folder in File(dir(root), "series").listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            for (file in folder.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().sortedBy { it.name }) {
                val id = "${folder.name}/${file.name.removeSuffix(".json")}"
                val blocks = read(file).jsonObject.getValue("paragraphs").jsonArray.filterIsInstance<JsonArray>()
                readParagraphs(id, blocks).forEachIndexed { paragraph, run ->
                    var at = 0
                    // The reader reads each paragraph trimmed, and a quote without its speaker.
                    val lead = run.joinToString("") { it.jp }.let { it.length - it.trimStart().length }
                    for (l in run) {
                        val sentence = Speech.of(l.jp).text
                        for ((written, pin) in l.pins) {
                            val use = written.substringAfter('#', "").toIntOrNull()
                            val word = if (use == null) written else written.substringBefore('#')
                            val own = pin as? JsonObject
                            val plain = pin as? JsonPrimitive
                            add(
                                LinePin(
                                    id, paragraph, maxOf(0, at - lead), sentence.trim(), word,
                                    own?.getValue("sense")?.jsonPrimitive?.content?.toInt() ?: plain?.takeUnless { it.isString }?.content?.toInt(),
                                    plain?.takeIf { it.isString }?.content, use, own?.getValue("en")?.jsonPrimitive?.content,
                                ),
                            )
                        }
                        at += if (Speech.of(l.jp).inNarration) sentence.length else l.jp.length
                    }
                }
            }
        }
    }

    private fun pair(e: JsonElement): Pair<String, String> {
        val (jp, en) = e.jsonArray.map { it.jsonPrimitive.content }.also { require(it.size == 2) { "expected [Japanese, English]: $e" } }
        return jp to en
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun read(file: File): JsonElement = try {
        Json.parseToJsonElement(file.readText())
    } catch (e: Exception) {
        throw IllegalArgumentException("${file.path}: ${e.message}", e)
    }

    /** Story ids and chapter slugs: lowercase words joined by hyphens. */
    private val SLUG = Regex("[a-z0-9]+(-[a-z0-9]+)*")

    @OptIn(ExperimentalSerializationApi::class)
    private val pretty = Json { prettyPrint = true; prettyPrintIndent = " " }
}

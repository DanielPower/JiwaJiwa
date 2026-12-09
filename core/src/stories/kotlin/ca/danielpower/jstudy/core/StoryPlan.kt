package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * The zero-to-N5 plan (#1273, #1350) as tools/stories/plan.json holds it, for the check's PLAN rules: N5 topics open
 * by [n5By], no N4-or-harder topic before the story [n4From] except [n4Early], and chapter length ramps as [ramp] says.
 * [known] lists what main fails today, by rule id, each topic id or chapter id to the issue that fixes it.
 * [json] is the file as written, which changes.json carries so a pull request that changes it says so.
 */
data class StoryPlan(
    val n5By: String?,
    val n4From: String?,
    val n4Early: Set<String>,
    val ramp: Ramp?,
    val known: Map<String, Map<String, String>>,
    val json: JsonElement,
) {
    /**
     * A chapter with more than [most] times the lines of the median of the [window] chapters before it is a warning,
     * that median taken as at least [floor] lines; a story's last chapter is exempt when [skipLast] says so.
     */
    data class Ramp(val window: Int, val most: Double, val floor: Int, val skipLast: Boolean)

    companion object {
        fun file(root: File) = File(StorySource.dir(root), "plan.json")

        /** The plan in [root]'s tools/stories, or null when it has none. */
        fun read(root: File): StoryPlan? = file(root).takeIf { it.exists() }?.let { f ->
            val json = try { Json.parseToJsonElement(f.readText()) } catch (e: Exception) { throw IllegalArgumentException("${f.path}: ${e.message}", e) }
            parse(json)
        }

        fun parse(json: JsonElement): StoryPlan {
            val o = json.jsonObject
            fun text(key: String) = o[key]?.jsonPrimitive?.content
            val ramp = o["ramp"]?.jsonObject?.let { r ->
                Ramp(
                    window = r["window"]?.jsonPrimitive?.int ?: 5,
                    most = r["most"]?.jsonPrimitive?.double ?: error("plan.json: ramp needs \"most\""),
                    floor = r["floor"]?.jsonPrimitive?.int ?: 0,
                    skipLast = r["skip_last"]?.jsonPrimitive?.boolean ?: false,
                )
            }
            val known = (o["known"] as? JsonObject).orEmpty().mapValues { (_, v) -> v.jsonObject.mapValues { it.value.jsonPrimitive.content } }
            return StoryPlan(text("n5_by"), text("n4_from"), o["n4_early"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty().toSet(), ramp, known, json)
        }
    }
}

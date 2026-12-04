package com.cesoft.cesrunner.data.groq

import com.cesoft.cesrunner.domain.entity.RunDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/// JSON of the runs exchanged with the LLM.
/// Read by hand instead of with a generated serializer, because the LLM writes sloppy JSON
/// (numbers as text or with decimals, nulls, extra fields) and a run must not be lost for that
internal object GroqRunJson {
    private val json = Json { isLenient = true }

    fun encode(runs: List<RunDto>): String = JsonArray(runs.map { it.toJsonObject() }).toString()

    /// Arguments of a tool call; defaults when they can't be read
    fun decodeRun(text: String): RunDto =
        try { (json.parseToJsonElement(text) as? JsonObject)?.toRunDto() ?: RunDto() }
        catch(e: IllegalArgumentException) { RunDto() }

    /// List of runs; empty when it can't be read
    fun decodeRuns(text: String): List<RunDto> =
        try { (json.parseToJsonElement(text) as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toRunDto() } ?: listOf() }
        catch(e: IllegalArgumentException) { listOf() }

    private fun RunDto.toJsonObject() = buildJsonObject {
        put("id", id)
        put("name", name)
        put("timeIni", timeIni)
        put("timeEnd", timeEnd)
        put("distance", distance)
        put("distanceToLocation", distanceToLocation)
        put("vo2Max", vo2Max)
        put("latitude", latitude)
        put("longitude", longitude)
    }

    private fun JsonObject.toRunDto(): RunDto {
        val default = RunDto()
        return RunDto(
            id = long("id") ?: default.id,
            name = string("name") ?: default.name,
            timeIni = long("timeIni") ?: default.timeIni,
            timeEnd = long("timeEnd") ?: default.timeEnd,
            distance = long("distance")?.toInt() ?: default.distance,
            distanceToLocation = long("distanceToLocation")?.toInt() ?: default.distanceToLocation,
            vo2Max = double("vo2Max") ?: default.vo2Max,
            latitude = double("latitude") ?: default.latitude,
            longitude = double("longitude") ?: default.longitude,
        )
    }

    private fun JsonObject.primitive(key: String): JsonPrimitive? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }

    private fun JsonObject.string(key: String): String? = primitive(key)?.content

    private fun JsonObject.double(key: String): Double? = primitive(key)?.content?.toDoubleOrNull()

    // Long first, so big values (times in ms) don't lose precision through a Double
    private fun JsonObject.long(key: String): Long? =
        primitive(key)?.content?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
}

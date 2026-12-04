package com.cesoft.cesrunner.data.groq

import com.cesoft.cesrunner.domain.entity.RunDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqRunJsonTest {

    private val run = RunDto(
        id = 7,
        name = "Morning",
        timeIni = 1_796_393_409_945,
        timeEnd = 1_796_393_693_466,
        distance = 799,
        distanceToLocation = 120,
        vo2Max = 37.3,
        latitude = 40.4168,
        longitude = -3.7038,
    )

    @Test
    fun `runs sent to the llm are read back as the same runs`() {
        assertEquals(listOf(run, run.copy(id = 8)), GroqRunJson.decodeRuns(GroqRunJson.encode(listOf(run, run.copy(id = 8)))))
    }

    @Test
    fun `runs sent to the llm include every field, even the default ones`() {
        val json = GroqRunJson.encode(listOf(RunDto()))
        listOf("id", "name", "timeIni", "timeEnd", "distance", "distanceToLocation", "vo2Max", "latitude", "longitude")
            .forEach { assertTrue("$it in $json", json.contains("\"$it\":")) }
    }

    @Test
    fun `times in milliseconds keep their precision`() {
        val decoded = GroqRunJson.decodeRuns("""[{"timeIni":1796393409945,"timeEnd":"1796393693466"}]""")
        assertEquals(1_796_393_409_945, decoded[0].timeIni)
        assertEquals(1_796_393_693_466, decoded[0].timeEnd)
    }

    @Test
    fun `null fields keep their default value instead of a null in a non null field`() {
        val decoded = GroqRunJson.decodeRuns("""[{"id":1,"name":null,"distance":null}]""")
        assertEquals(RunDto(id = 1), decoded[0])
    }

    @Test
    fun `tool arguments are read`() {
        assertEquals(500, GroqRunJson.decodeRun("""{"distanceToLocation":500}""").distanceToLocation)
        assertEquals(500, GroqRunJson.decodeRun("""{"distanceToLocation":"500"}""").distanceToLocation)
    }

    @Test
    fun `tool arguments that can't be read give the defaults`() {
        assertEquals(RunDto(), GroqRunJson.decodeRun(""))
        assertEquals(RunDto(), GroqRunJson.decodeRun("{}"))
        assertEquals(RunDto(), GroqRunJson.decodeRun("not json"))
        assertEquals(RunDto(), GroqRunJson.decodeRun("[1,2]"))
    }
}

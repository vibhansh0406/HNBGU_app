package `in`.campusone.app.domain.academic

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicCatalogueTest {
    private val catalogue = AcademicCatalogue.parse(File("src/main/assets", AcademicCatalogue.ASSET_PATH).readText())

    @Test
    fun campusSelectionRetainsUnknownTeachingLocations() {
        assertEquals(setOf("CAMPUS_BIRLA", "CAMPUS_CHAURAS"), catalogue.physicalCampuses.map { it.id }.toSet())
        assertEquals(121, catalogue.programmes.size)
        assertEquals(68, catalogue.offerings.size)
        catalogue.physicalCampuses.forEach { campus ->
            assertEquals(54, catalogue.campusProgrammes(campus.id).count { it.campusId == "CAMPUS_SRINAGAR_UNSPECIFIED" })
        }
    }

    @Test
    fun evaluatesPublishedDisciplineCombinationFixtures() {
        val fixtures = requireNotNull(javaClass.getResource("/academic/VALIDATION_CASES.json")).readText()
        val cases = Json.parseToJsonElement(fixtures).jsonObject.getValue("test_cases").jsonArray
        val applicable = cases.map { it.jsonObject }.filter {
            "major_discipline_id" in it.getValue("input").jsonObject
        }
        assertEquals(5, applicable.size)
        applicable.forEach { case ->
            val input = case.getValue("input").jsonObject
            val expected = case.getValue("expected").jsonObject
            fun field(key: String) = requireNotNull(input.getValue(key).jsonPrimitive.contentOrNull)
            val actual = catalogue.validateDisciplines(
                field("programme_id"),
                field("admission_group_id"),
                field("major_discipline_id"),
                field("minor_discipline_id"),
                field("md_id_discipline_id"),
                input.getValue("class_12_subjects").jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull }.toSet()
            )
            val caseId = case.getValue("case_id").jsonPrimitive.content
            assertEquals(caseId, expected.getValue("valid").jsonPrimitive.boolean, actual.isEmpty())
            assertEquals(caseId, expected.getValue("errors").jsonArray.map { it.jsonPrimitive.content }.toSet(), actual)
        }
    }

    @Test
    fun termOfferingsRequireKnownCohortAndValidSemester() {
        val programme = "PROG_UG_BSC_FYUP"
        val cohort = "COHORT_FYUP_2026_ONWARDS"
        assertTrue(catalogue.termOfferings(programme, cohort, 1).isNotEmpty())
        assertTrue(catalogue.termOfferings(programme, "UNKNOWN", 1).isEmpty())
        assertTrue(catalogue.termOfferings(programme, cohort, 9).isEmpty())
    }
}

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import javax.xml.parsers.DocumentBuilderFactory

class CandidateCoordinateContractTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun aggregateContainsOnlySameVersionAarModules() {
        val group = "com.github.asasa868.DuskMVX"
        val coordinates = CandidateCoordinateContract.Coordinates("$group:dusk:2.5.0", "$group:ui:2.5.0")
        CandidateCoordinateContract.stageAggregate(folder.root, coordinates, "2.5.0")
        val pom = folder.root.resolve("com/github/asasa868/DuskMVX/2.5.0/DuskMVX-2.5.0.pom")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(pom).documentElement
        val deps = root.getElementsByTagName("dependency")
        val values = (0 until deps.length).map { index ->
            val node = deps.item(index) as org.w3c.dom.Element
            listOf("groupId", "artifactId", "version", "type", "scope").joinToString(":") {
                node.getElementsByTagName(it).item(0).textContent
            }
        }
        assertEquals(listOf("$group:dusk:2.5.0:aar:compile", "$group:ui:2.5.0:aar:compile"), values)
        assertThrows(IllegalArgumentException::class.java) {
            CandidateCoordinateContract.stageAggregate(folder.root, coordinates, "2.5.1")
        }
    }

    @Test
    fun acceptsMatchingCandidates() {
        val coordinates = CandidateCoordinateContract.validate(
            "坐标=com.github.asasa868.DuskMVX:dusk:2.5.0",
            "坐标=com.github.asasa868.DuskMVX:ui:2.5.0\n主库依赖=com.github.asasa868.DuskMVX:dusk:2.5.0",
            "2.5.0",
        )

        assertEquals("com.github.asasa868.DuskMVX:dusk:2.5.0", coordinates.main)
        assertEquals("com.github.asasa868.DuskMVX:ui:2.5.0", coordinates.ui)
    }

    @Test
    fun rejectsMismatchedVersions() {
        assertThrows(IllegalArgumentException::class.java) {
            CandidateCoordinateContract.validate(
                "坐标=io.github.asasa868:Dusk:2.5.0",
                "坐标=io.github.asasa868:Dusk-ui:2.5.1\n主库依赖=io.github.asasa868:Dusk:2.5.0",
                "2.5.0",
            )
        }
    }

    @Test
    fun rejectsUiPomPointingAtDifferentMainArtifact() {
        assertThrows(IllegalArgumentException::class.java) {
            CandidateCoordinateContract.validate(
                "坐标=io.github.asasa868:Dusk:2.5.0",
                "坐标=io.github.asasa868:Dusk-ui:2.5.0\n主库依赖=io.github.asasa868:Dusk:2.4.0",
                "2.5.0",
            )
        }
    }

    @Test
    fun rejectsIncompleteCandidateReports() {
        assertThrows(IllegalArgumentException::class.java) {
            CandidateCoordinateContract.validate(
                "坐标=io.github.asasa868:Dusk:2.5.0",
                "坐标=io.github.asasa868:Dusk-ui:2.5.0",
                "2.5.0",
            )
        }
    }
}

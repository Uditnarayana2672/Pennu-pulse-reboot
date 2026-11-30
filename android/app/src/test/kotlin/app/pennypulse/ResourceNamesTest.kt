package app.pennypulse

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The app merges every module's resources into one table, so two modules using one name leave only one of the two texts, with no
 * build error. Found on a phone on 29 Nov 2026: deleting one entry asked "Delete everything?", the Settings title.
 */
class ResourceNamesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    @Test fun noTwoModulesShareAResourceName() {
        val owners = mutableMapOf<String, MutableSet<String>>()
        val modules = root.walk().onEnter { it.name != "build" && it.name != "src" || File(it.parentFile, "build.gradle.kts").exists() }
            .filter { it.isDirectory && File(it, "src/main/res").isDirectory }.toList()
        for (module in modules) {
            val values = File(module, "src/main/res").listFiles().orEmpty().filter { it.name.startsWith("values") }
            for (file in values.flatMap { it.listFiles().orEmpty().toList() }.filter { it.extension == "xml" }) {
                val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement.childNodes
                (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.filter { it.hasAttribute("name") }.forEach {
                    val key = "${file.parentFile.name}/${it.tagName}/${it.getAttribute("name")}"
                    owners.getOrPut(key) { sortedSetOf() } += module.relativeTo(root).path
                }
            }
        }
        assertTrue(modules.toString(), modules.size > 5)
        assertEquals(emptyMap<String, Set<String>>(), owners.filterValues { it.size > 1 })
    }
}

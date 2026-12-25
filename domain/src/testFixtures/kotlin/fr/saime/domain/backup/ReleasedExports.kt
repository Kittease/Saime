package fr.saime.domain.backup

import java.util.zip.GZIPInputStream

/** De vrais exports écrits par les versions publiées, avec le scénario de debug `month` : ils doivent toujours s'importer. */
object ReleasedExports {
    val versions = listOf("0.1.0", "0.2.0")

    fun read(version: String): String {
        val file = checkNotNull(javaClass.getResourceAsStream("/exports/export-$version.json.gz")) { "export $version absent" }
        return GZIPInputStream(file).use { it.readBytes().decodeToString() }
    }
}

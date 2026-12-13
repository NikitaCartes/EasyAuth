import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Removes unused entries from the nested library jars of the final mod jar

// sqlite-jdbc native libraries to keep, as "<os>/<arch>" folders under org/sqlite/native
val sqliteNatives = setOf(
    "Linux/x86_64", "Linux/aarch64",
    "Linux-Musl/x86_64", "Linux-Musl/aarch64",
    "Windows/x86_64", "Windows/aarch64",
    "Mac/x86_64", "Mac/aarch64",
)

// Nested jar name prefix -> entries to remove from that jar.
val removeRules: Map<String, (String) -> Boolean> = mapOf(
    "sqlite-jdbc-" to { name ->
        val parts = name.removeSuffix("/").split('/')
        name.startsWith("org/sqlite/native/") && parts.size >= 5 && "${parts[3]}/${parts[4]}" !in sqliteNatives
    },
    // X DevAPI and X Protocol need protobuf, which the mod does not ship. The JDBC driver does not use them.
    "mysql-connector-j-" to { name ->
        name.startsWith("com/mysql/cj/x/") || name.startsWith("com/mysql/cj/xdevapi/") || name.startsWith("com/mysql/cj/protocol/x/")
    },
)

fun ruleFor(entryName: String): ((String) -> Boolean)? {
    if (!entryName.startsWith("META-INF/jars/") && !entryName.startsWith("META-INF/jarjar/")) return null
    val fileName = entryName.substringAfterLast('/')
    return removeRules.entries.firstOrNull { fileName.startsWith(it.key) && fileName.endsWith(".jar") }?.value
}

fun slimJar(bytes: ByteArray, remove: (String) -> Boolean): ByteArray {
    val out = ByteArrayOutputStream()
    ZipInputStream(bytes.inputStream()).use { input ->
        ZipOutputStream(out).use { output ->
            generateSequence { input.nextEntry }.filterNot { remove(it.name) }.forEach { entry ->
                output.putNextEntry(ZipEntry(entry.name).apply { time = entry.time })
                input.copyTo(output)
            }
        }
    }
    return out.toByteArray()
}

tasks.withType<AbstractArchiveTask>().configureEach {
    doLast {
        val jar = archiveFile.get().asFile
        val needsRewrite = ZipFile(jar).use { zip -> zip.entries().asSequence().any { ruleFor(it.name) != null } }
        if (!needsRewrite) return@doLast

        val tmp = File(jar.path + ".tmp")
        ZipFile(jar).use { zip ->
            ZipOutputStream(tmp.outputStream()).use { output ->
                val written = HashSet<String>()
                // A zip must not repeat an entry name, so a duplicate entry is written once.
                for (entry in zip.entries()) {
                    if (!written.add(entry.name)) continue
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    output.putNextEntry(ZipEntry(entry.name).apply { time = entry.time })
                    output.write(ruleFor(entry.name)?.let { slimJar(bytes, it) } ?: bytes)
                }
            }
        }
        tmp.copyTo(jar, overwrite = true)
        tmp.delete()
    }
}

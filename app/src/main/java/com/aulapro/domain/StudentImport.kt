package com.aulapro.domain

/** Índice de columna de cada campo; null = no está en el archivo. */
data class ColumnMapping(
    val name: Int? = null,
    val lastName: Int? = null,
    val id: Int? = null,
    val email: Int? = null,
    val phone: Int? = null,
)

enum class ImportKind(val label: String) {
    NEW("Nuevo"),
    EXISTING("Existente"),
    POSSIBLE_DUPLICATE("Posible duplicado"),
    ERROR("Error"),
}

enum class ImportAction(val label: String) {
    CREATE("Crear"),
    USE_EXISTING("Usar existente"),
    SKIP("Omitir"),
}

data class ImportRow(
    val line: Int,
    val data: StudentData,
    val kind: ImportKind,
    val action: ImportAction,
    val matchedId: Long? = null,
    val message: String = "",
    val canCreate: Boolean = true,
) {
    /** Acciones que el docente puede elegir sin romper la regla de ID único. */
    val choices: List<ImportAction>
        get() = when (kind) {
            ImportKind.NEW -> listOf(ImportAction.CREATE, ImportAction.SKIP)
            ImportKind.EXISTING -> listOf(ImportAction.USE_EXISTING, ImportAction.SKIP)
            ImportKind.ERROR -> listOf(ImportAction.SKIP)
            ImportKind.POSSIBLE_DUPLICATE -> buildList {
                add(ImportAction.SKIP)
                if (matchedId != null) add(ImportAction.USE_EXISTING)
                if (canCreate) add(ImportAction.CREATE)
            }
        }

    fun withAction(newAction: ImportAction): ImportRow {
        require(newAction in choices)
        return copy(action = newAction)
    }
}

object StudentImporter {
    private val nameWords = listOf("nombre completo", "nombres y apellidos", "apellidos y nombres", "nombre", "nombres", "estudiante", "full name", "name")
    private val lastNameWords = listOf("apellidos", "apellido", "last name", "surname")
    private val idWords = listOf("identificacion", "id institucional", "documento", "codigo", "cedula", "id", "student id")
    private val emailWords = listOf("correo electronico", "correo institucional", "correo", "email", "e-mail", "mail")
    private val phoneWords = listOf("telefono", "celular", "movil", "phone", "tel")

    private fun plain(s: String) =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").lowercase().trim()

    private fun find(headers: List<String>, words: List<String>, taken: Set<Int>): Int? {
        val normalized = headers.map { plain(it) }
        for (word in words) {
            val i = normalized.indices.firstOrNull { it !in taken && normalized[it] == word }
            if (i != null) return i
        }
        for (word in words.filter { it.length > 3 }) {
            val i = normalized.indices.firstOrNull { it !in taken && normalized[it].contains(word) }
            if (i != null) return i
        }
        return null
    }

    /** Primera fila que parece encabezado (las listas suelen traer títulos encima). */
    fun guessHeaderRow(table: List<List<String>>): Int {
        val index = table.take(20).indexOfFirst { row ->
            val m = guessMapping(row)
            row.count { it.isNotBlank() } >= 2 && (m.name != null || m.lastName != null)
        }
        return if (index >= 0) index else table.indexOfFirst { r -> r.any { it.isNotBlank() } }.coerceAtLeast(0)
    }

    fun guessMapping(headers: List<String>): ColumnMapping {
        val taken = mutableSetOf<Int>()
        fun claim(words: List<String>) = find(headers, words, taken)?.also { taken += it }
        val email = claim(emailWords)
        val phone = claim(phoneWords)
        // "Apellidos y nombres" es una sola columna de nombre completo.
        val full = claim(nameWords.take(3))
        val lastName = if (full == null) claim(lastNameWords) else null
        val name = full ?: claim(nameWords.drop(3))
        val id = claim(idWords)
        return ColumnMapping(name, lastName, id, email, phone)
    }

    fun analyze(
        table: List<List<String>>,
        headerRow: Int,
        mapping: ColumnMapping,
        known: List<KnownStudent>,
    ): List<ImportRow> {
        val byId = known.filter { it.institutionalId != null }.associateBy { StudentRules.normalizeId(it.institutionalId) }
        val byName = known.groupBy { StudentRules.nameKey(it.fullName) }
        val byEmail = known.filter { it.email.isNotBlank() }.groupBy { it.email.lowercase() }
        val seenIds = mutableMapOf<String, Int>()
        val seenNames = mutableMapOf<String, Int>()

        return table.drop(headerRow + 1).mapIndexedNotNull { offset, row ->
            if (row.all { it.isBlank() }) return@mapIndexedNotNull null
            val line = headerRow + offset + 2
            fun cell(i: Int?) = i?.let { row.getOrNull(it) }?.trim().orEmpty()
            val name = StudentRules.cleanName("${cell(mapping.name)} ${cell(mapping.lastName)}")
            val id = StudentRules.normalizeId(cell(mapping.id))
            val data = StudentData(name, id, cell(mapping.email), cell(mapping.phone))
            fun error(message: String) = ImportRow(line, data, ImportKind.ERROR, ImportAction.SKIP, message = message)
            fun doubt(message: String, match: Long?, canCreate: Boolean = true) =
                ImportRow(line, data, ImportKind.POSSIBLE_DUPLICATE, ImportAction.SKIP, match, message, canCreate)

            if (name.isBlank()) return@mapIndexedNotNull error("Falta el nombre")
            if (data.email.isNotBlank() && !StudentRules.isValidEmail(data.email)) {
                return@mapIndexedNotNull error("Correo no válido: ${data.email}")
            }
            val key = StudentRules.nameKey(name)
            if (id != null) {
                seenIds[id]?.let { return@mapIndexedNotNull error("ID repetido en el archivo (fila $it)") }
                seenIds[id] = line
                val match = byId[id]
                if (match != null) {
                    seenNames[key] = line
                    return@mapIndexedNotNull if (StudentRules.sameName(match.fullName, name)) {
                        ImportRow(line, data, ImportKind.EXISTING, ImportAction.USE_EXISTING, match.id)
                    } else {
                        doubt("El ID ya está registrado a nombre de ${match.fullName}", match.id, canCreate = false)
                    }
                }
            }
            val firstLine = seenNames[key]
            seenNames.putIfAbsent(key, line)
            if (firstLine != null && id == null) return@mapIndexedNotNull doubt("Mismo nombre que la fila $firstLine", null)

            val similar = byName[key].orEmpty() + byEmail[data.email.lowercase()].orEmpty()
            val candidate = similar.firstOrNull()
            if (candidate != null) {
                // Con dos ID distintos no se pueden fusionar las personas.
                val compatible = id == null || candidate.institutionalId == null
                return@mapIndexedNotNull doubt(
                    "Coincide con ${candidate.fullName} (ID ${candidate.institutionalId ?: "sin ID"})",
                    if (compatible) candidate.id else null,
                )
            }
            ImportRow(line, data, ImportKind.NEW, ImportAction.CREATE)
        }
    }
}

package com.aulapro.files

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object Csv {
    /** UTF-8 y, si no es válido, Windows-1252 (CSV típico de Excel en español). */
    fun decode(bytes: ByteArray): String {
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
        return text.removePrefix("﻿")
    }

    fun detectDelimiter(text: String): Char {
        var quoted = false
        val counts = mutableMapOf(';' to 0, ',' to 0, '\t' to 0)
        var lines = 0
        for (c in text) {
            if (c == '"') quoted = !quoted
            if (quoted) continue
            counts[c]?.let { counts[c] = it + 1 }
            if (c == '\n' && ++lines >= 10) break
        }
        // En empate gana ';' (primero en el mapa).
        return counts.entries.maxByOrNull { it.value }!!.key
    }

    fun parse(text: String, delimiter: Char = detectDelimiter(text)): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun endField() { row.add(field.toString()); field.setLength(0) }
        fun endRow() { endField(); rows.add(row); row = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (text.getOrNull(i + 1) == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(c)
            } else when {
                c == '"' && field.isEmpty() -> quoted = true
                c == delimiter -> endField()
                c == '\r' -> { if (text.getOrNull(i + 1) == '\n') i++; endRow() }
                c == '\n' -> endRow()
                else -> field.append(c)
            }
            i++
        }
        require(!quoted) { "El CSV tiene comillas sin cerrar" }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private val numberLike = Regex("^[+-][\\d\\s().-]+$")

    fun write(rows: List<List<Any?>>, delimiter: Char = ';'): ByteArray {
        val body = rows.joinToString("\r\n") { row ->
            row.joinToString(delimiter.toString()) { cell ->
                var s = cell?.toString().orEmpty()
                // Evita que Excel ejecute como fórmula un texto importado.
                if (cell is String && s.isNotEmpty() && s[0] in "=+-@" && !numberLike.matches(s)) s = "'$s"
                if (s.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
            }
        }
        return ("﻿$body\r\n").toByteArray(Charsets.UTF_8)
    }
}

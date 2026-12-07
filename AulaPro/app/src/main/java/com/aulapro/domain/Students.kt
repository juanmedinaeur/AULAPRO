package com.aulapro.domain

import java.text.Normalizer

data class StudentData(
    val fullName: String,
    val institutionalId: String?,
    val email: String = "",
    val phone: String = "",
)

data class KnownStudent(val id: Long, val fullName: String, val institutionalId: String?, val email: String)

object StudentRules {
    private val email = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("[\\s\\u00A0]+")

    fun isValidEmail(value: String) = email.matches(value)

    fun cleanName(value: String) = value.replace(spaces, " ").trim()

    /** "1.094.123 456" y "1094123456" son la misma identificación. */
    fun normalizeId(value: String?): String? =
        value?.replace(spaces, "")?.replace(".", "")?.uppercase()?.takeIf { it.isNotEmpty() }

    /** Sin tildes, mayúsculas ni orden de palabras: "PÉREZ Ana" == "Ana Perez". */
    fun nameKey(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(",", " ")
            .split(spaces)
            .filter { it.isNotEmpty() }
            .sorted()
            .joinToString(" ")

    fun sameName(a: String, b: String) = nameKey(a) == nameKey(b)
}

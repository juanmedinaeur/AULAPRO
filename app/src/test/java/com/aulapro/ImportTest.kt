package com.aulapro

import com.aulapro.domain.ColumnMapping
import com.aulapro.domain.ImportAction
import com.aulapro.domain.ImportKind
import com.aulapro.domain.KnownStudent
import com.aulapro.domain.StudentImporter
import com.aulapro.domain.StudentRules
import com.aulapro.files.Csv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ImportTest {
    private val known = listOf(
        KnownStudent(1, "Ana María Pérez", "1001", "ana@u.edu.co"),
        KnownStudent(2, "Luis Gómez", null, ""),
    )
    private val header = listOf("ID", "Nombre completo", "Correo", "Teléfono")
    private val mapping = ColumnMapping(name = 1, id = 0, email = 2, phone = 3)

    private fun analyze(vararg rows: List<String>) =
        StudentImporter.analyze(listOf(header) + rows, 0, mapping, known)

    @Test fun clasificaNuevoYExistente() {
        val r = analyze(listOf("2002", "Carlos Ruiz", "", ""), listOf("1.001", "PEREZ ANA MARIA", "", ""))
        assertEquals(ImportKind.NEW, r[0].kind)
        assertEquals(ImportKind.EXISTING, r[1].kind)
        assertEquals(1L, r[1].matchedId)
    }

    @Test fun mismoIdConOtroNombreNoPermiteCrear() {
        val r = analyze(listOf("1001", "Pedro Díaz", "", "")).single()
        assertEquals(ImportKind.POSSIBLE_DUPLICATE, r.kind)
        assertEquals(ImportAction.SKIP, r.action)
        assertFalse(ImportAction.CREATE in r.choices)
    }

    @Test fun mismoNombreSinIdQuedaParaRevisar() {
        val r = analyze(listOf("3003", "Gómez Luis", "", "")).single()
        assertEquals(ImportKind.POSSIBLE_DUPLICATE, r.kind)
        assertEquals(2L, r.matchedId)
        assertEquals(ImportAction.SKIP, r.action)
    }

    @Test fun idsDistintosNoSeFusionan() {
        val r = analyze(listOf("9999", "Ana María Pérez", "", "")).single()
        assertNull(r.matchedId)
        assertFalse(ImportAction.USE_EXISTING in r.choices)
    }

    @Test fun detectaErroresYFilasVacias() {
        val r = analyze(
            listOf("1", "", "", ""),
            listOf("", "", "", ""),
            listOf("2", "Bea Sol", "correo-malo", ""),
            listOf("3", "Uno Dos", "", ""),
            listOf("3", "Tres Cuatro", "", ""),
        )
        assertEquals(listOf(ImportKind.ERROR, ImportKind.ERROR, ImportKind.NEW, ImportKind.ERROR), r.map { it.kind })
        assertEquals(listOf(2, 4, 5, 6), r.map { it.line })
    }

    @Test fun adivinaColumnasConTitulosArriba() {
        val table = listOf(
            listOf("Lista oficial 2026"),
            emptyList(),
            listOf("N°", "Documento", "Apellidos", "Nombres", "Correo institucional", "Celular"),
        )
        assertEquals(2, StudentImporter.guessHeaderRow(table))
        assertEquals(ColumnMapping(name = 3, lastName = 2, id = 1, email = 4, phone = 5), StudentImporter.guessMapping(table[2]))
        assertEquals(0, StudentImporter.guessMapping(listOf("Apellidos y Nombres", "Código")).name)
    }

    @Test fun normalizaId() {
        assertEquals("1094123456", StudentRules.normalizeId(" 1.094.123 456 "))
        assertNull(StudentRules.normalizeId("  "))
    }

    @Test fun csvConComillasPuntoYComaYBom() {
        val bytes = "﻿ID;Nombre\r\n1;\"Pérez; Ana \"\"Ani\"\"\"\r\n".toByteArray()
        assertEquals(listOf(listOf("ID", "Nombre"), listOf("1", "Pérez; Ana \"Ani\"")), Csv.parse(Csv.decode(bytes)))
    }

    @Test fun csvWindows1252() {
        val bytes = "Nombre,ID\nMuñoz,1".toByteArray(charset("windows-1252"))
        assertEquals("Muñoz", Csv.parse(Csv.decode(bytes))[1][0])
    }

    @Test(expected = IllegalArgumentException::class)
    fun csvConComillasSinCerrarFalla() {
        Csv.parse("a;\"b")
    }
}

package com.aulapro.files

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.SAXParserFactory

data class Sheet(val name: String, val rows: List<List<Any?>>)

/** Colores de celda; [style] es su posición en cellXfs de styles.xml. */
enum class CellColor(val style: Int, val fill: String, val font: String) {
    GREEN(2, "FFC6EFCE", "FF006100"),
    YELLOW(3, "FFFFEB9C", "FF9C5700"),
    RED(4, "FFFFC7CE", "FF9C0006"),
}

data class ColoredCell(val text: String, val color: CellColor) {
    override fun toString() = text
}

data class TextSheet(val name: String, val rows: List<List<String>>)

/**
 * Lector y escritor XLSX mínimo (valores, sin estilos complejos).
 * Se usa en lugar de Apache POI, que es muy pesado y problemático en Android.
 */
object Xlsx {
    private const val MAX_BYTES = 40L * 1024 * 1024
    private const val MAX_ROWS = 20_000
    private const val MAX_COLUMNS = 200

    private fun unzip(input: InputStream): Map<String, ByteArray> {
        val entries = HashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            val buffer = ByteArray(8192)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.name.endsWith(".xml") && !entry.name.endsWith(".rels")) continue
                val out = ByteArrayOutputStream()
                while (true) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_BYTES) { "El archivo es demasiado grande" }
                    out.write(buffer, 0, n)
                }
                entries[entry.name] = out.toByteArray()
            }
        }
        return entries
    }

    private fun sax(bytes: ByteArray, handler: DefaultHandler) {
        // Se rechaza cualquier DTD para evitar entidades externas.
        require(!String(bytes, Charsets.UTF_8).contains("<!DOCTYPE")) { "XML no permitido en el archivo" }
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = false
        factory.newSAXParser().parse(InputSource(ByteArrayInputStream(bytes)), handler)
    }

    private fun local(qName: String) = qName.substringAfter(':')

    private fun sharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val list = mutableListOf<String>()
        sax(bytes, object : DefaultHandler() {
            val current = StringBuilder()
            var inText = false
            var phonetic = false
            override fun startElement(uri: String?, l: String?, q: String, a: Attributes) {
                when (local(q)) {
                    "si" -> current.setLength(0)
                    "rPh" -> phonetic = true
                    "t" -> inText = !phonetic
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText) current.append(ch, start, length)
            }
            override fun endElement(uri: String?, l: String?, q: String) {
                when (local(q)) {
                    "t" -> inText = false
                    "rPh" -> phonetic = false
                    "si" -> list.add(current.toString())
                }
            }
        })
        return list
    }

    private fun columnIndex(ref: String): Int {
        var index = 0
        for (c in ref) {
            if (c !in 'A'..'Z') break
            index = index * 26 + (c - 'A' + 1)
        }
        return index - 1
    }

    /** 1.094123456E9 -> 1094123456 ; 4.5 -> 4.5 */
    private fun plainNumber(raw: String): String =
        raw.toBigDecimalOrNull()?.let {
            if (it.compareTo(BigDecimal.ZERO) == 0) "0" else it.stripTrailingZeros().toPlainString()
        } ?: raw

    private fun sheetRows(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        sax(bytes, object : DefaultHandler() {
            var cells = sortedMapOf<Int, String>()
            var rowNumber = 0
            var column = -1
            var type = ""
            val value = StringBuilder()
            var collecting = false
            override fun startElement(uri: String?, l: String?, q: String, a: Attributes) {
                when (local(q)) {
                    "row" -> {
                        cells = sortedMapOf()
                        column = -1
                        rowNumber = a.getValue("r")?.toIntOrNull() ?: (rows.size + 1)
                        require(rowNumber <= MAX_ROWS) { "La hoja supera $MAX_ROWS filas" }
                    }
                    "c" -> {
                        column = a.getValue("r")?.let { columnIndex(it) } ?: (column + 1)
                        type = a.getValue("t").orEmpty()
                        value.setLength(0)
                    }
                    "v", "t" -> collecting = true
                }
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (collecting) value.append(ch, start, length)
            }
            override fun endElement(uri: String?, l: String?, q: String) {
                when (local(q)) {
                    "v", "t" -> collecting = false
                    "c" -> {
                        val raw = value.toString()
                        val text = when (type) {
                            "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                            "inlineStr", "str", "e" -> raw
                            "b" -> if (raw == "1") "VERDADERO" else "FALSO"
                            else -> if (raw.isEmpty()) "" else plainNumber(raw)
                        }
                        if (text.isNotEmpty() && column in 0 until MAX_COLUMNS) cells[column] = text
                    }
                    "row" -> {
                        // Conserva las filas vacías para que el número de fila coincida con Excel.
                        while (rows.size < rowNumber - 1) rows.add(emptyList())
                        val width = if (cells.isEmpty()) 0 else cells.lastKey() + 1
                        rows.add(List(width) { cells[it].orEmpty() })
                    }
                }
            }
        })
        return rows
    }

    fun read(input: InputStream): List<TextSheet> {
        val entries = unzip(input)
        val workbook = requireNotNull(entries["xl/workbook.xml"]) { "No es un archivo .xlsx válido" }
        val targets = HashMap<String, String>()
        entries["xl/_rels/workbook.xml.rels"]?.let { rels ->
            sax(rels, object : DefaultHandler() {
                override fun startElement(uri: String?, l: String?, q: String, a: Attributes) {
                    if (local(q) == "Relationship") {
                        val target = a.getValue("Target")
                        targets[a.getValue("Id")] = if (target.startsWith("/")) target.drop(1) else "xl/$target"
                    }
                }
            })
        }
        val sheets = mutableListOf<Pair<String, String>>()
        sax(workbook, object : DefaultHandler() {
            override fun startElement(uri: String?, l: String?, q: String, a: Attributes) {
                if (local(q) == "sheet") {
                    val path = targets[a.getValue("r:id")] ?: "xl/worksheets/sheet${sheets.size + 1}.xml"
                    sheets.add(a.getValue("name") to path)
                }
            }
        })
        val shared = sharedStrings(entries["xl/sharedStrings.xml"])
        return sheets.mapNotNull { (name, path) -> entries[path]?.let { TextSheet(name, sheetRows(it, shared)) } }
    }

    private fun escape(s: String): String = buildString {
        for (c in s) {
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> Unit
                else -> append(c)
            }
        }
    }

    private fun columnName(index: Int): String {
        var n = index + 1
        var name = ""
        while (n > 0) {
            name = ('A' + (n - 1) % 26) + name
            n = (n - 1) / 26
        }
        return name
    }

    private fun sheetNames(sheets: List<Sheet>): List<String> {
        val used = mutableSetOf<String>()
        return sheets.map { sheet ->
            val base = sheet.name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().ifEmpty { "Hoja" }.take(31)
            var name = base
            var n = 2
            while (!used.add(name.lowercase())) name = base.take(28) + " " + n++
            name
        }
    }

    private fun sheetXml(rows: List<List<Any?>>) = buildString {
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" state="frozen"/></sheetView></sheetViews>""")
        val columns = rows.maxOfOrNull { it.size } ?: 0
        if (columns > 0) {
            append("<cols>")
            for (i in 0 until columns) {
                val width = rows.maxOf { it.getOrNull(i)?.toString()?.length ?: 0 }.coerceIn(8, 45) + 2
                append("""<col min="${i + 1}" max="${i + 1}" width="$width" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")
        rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                val ref = columnName(c) + (r + 1)
                val style = if (r == 0) """ s="1"""" else ""
                when (cell) {
                    null -> Unit
                    is ColoredCell -> append("""<c r="$ref" t="inlineStr" s="${cell.color.style}"><is><t>${escape(cell.text)}</t></is></c>""")
                    is Int, is Long, is Double -> append("""<c r="$ref"$style><v>$cell</v></c>""")
                    else -> append("""<c r="$ref" t="inlineStr"$style><is><t xml:space="preserve">${escape(cell.toString())}</t></is></c>""")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun stylesXml(main: String): String {
        val colors = CellColor.entries
        // Fuentes: normal, negrita y una por color. Rellenos: dos obligatorios y uno por color.
        val fonts = colors.joinToString("") { """<font><b/><sz val="11"/><color rgb="${it.font}"/><name val="Calibri"/></font>""" }
        val fills = colors.joinToString("") { """<fill><patternFill patternType="solid"><fgColor rgb="${it.fill}"/><bgColor indexed="64"/></patternFill></fill>""" }
        val formats = colors.indices.joinToString("") {
            """<xf fontId="${it + 2}" fillId="${it + 2}" applyFont="1" applyFill="1" applyAlignment="1" xfId="0"><alignment horizontal="center"/></xf>"""
        }
        return """<styleSheet xmlns="$main">""" +
            """<fonts count="${colors.size + 2}"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font>$fonts</fonts>""" +
            """<fills count="${colors.size + 2}"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>$fills</fills>""" +
            """<borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs>""" +
            """<cellXfs count="${colors.size + 2}"><xf xfId="0"/><xf fontId="1" applyFont="1" xfId="0"/>$formats</cellXfs>""" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
    }

    /** La primera fila de cada hoja es el encabezado. */
    fun write(sheets: List<Sheet>): ByteArray {
        require(sheets.isNotEmpty())
        val names = sheetNames(sheets)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + xml).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
            val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
            val pkg = "http://schemas.openxmlformats.org/package/2006/relationships"
            val type = "application/vnd.openxmlformats-officedocument.spreadsheetml"
            put(
                "[Content_Types].xml",
                """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$type.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="$type.styles+xml"/>""" +
                    names.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="$type.worksheet+xml"/>""" } +
                    "</Types>",
            )
            put("_rels/.rels", """<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put(
                "xl/workbook.xml",
                """<workbook xmlns="$main" xmlns:r="$rel"><sheets>""" +
                    names.mapIndexed { i, n -> """<sheet name="${escape(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                    "</sheets></workbook>",
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<Relationships xmlns="$pkg">""" +
                    names.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$rel/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                    """<Relationship Id="rId${names.size + 1}" Type="$rel/styles" Target="styles.xml"/></Relationships>""",
            )
            put("xl/styles.xml", stylesXml(main))
            sheets.forEachIndexed { i, sheet -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(sheet.rows)) }
        }
        return out.toByteArray()
    }
}

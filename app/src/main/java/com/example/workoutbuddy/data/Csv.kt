package com.example.workoutbuddy.data

/** Reading and writing comma-separated values, with quotes around values that need them. */
object Csv {

    class Row(val line: Int, val values: List<String>) {
        /** Spreadsheets fill short rows up with empty values. */
        val isBlank: Boolean get() = values.all { it.isEmpty() }
    }

    fun line(values: List<String>): String = values.joinToString(",", postfix = "\r\n") { value ->
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || value != value.trim()) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    /** @throws IllegalArgumentException when a quote is never closed */
    fun parse(text: String): List<Row> {
        val rows = mutableListOf<Row>()
        var values = mutableListOf<String>()
        val value = StringBuilder()
        var isQuoted = false
        var line = 1
        var rowLine = 1

        fun endRow() {
            values.add(value.toString())
            value.clear()
            rows.add(Row(rowLine, values))
            values = mutableListOf()
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                isQuoted && c == '"' && text.getOrNull(i + 1) == '"' -> { value.append('"'); i++ }
                c == '"' && (isQuoted || value.isEmpty()) -> isQuoted = !isQuoted
                isQuoted -> value.append(c)
                c == ',' -> { values.add(value.toString()); value.clear() }
                c == '\n' -> endRow()
                c == '\r' && text.getOrNull(i + 1) == '\n' -> {}
                else -> value.append(c)
            }
            if (c == '\n') {
                line++
                if (!isQuoted) rowLine = line
            }
            i++
        }
        require(!isQuoted) { "A quote is never closed" }
        if (value.isNotEmpty() || values.isNotEmpty()) endRow()
        return rows
    }
}

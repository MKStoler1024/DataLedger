package com.dataledger.app.util

/**
 * 极简 JSON 解析器（纯 Kotlin，无 Android 依赖）。
 * 仅用于解析 AI 返回的标准化 JSON，便于在 JVM 单测里验证；完整
 * 功能（写入/通用读写）仍用 Android 自带 org.json。
 */
object MiniJson {

    sealed interface Value

    data class Obj(val map: Map<String, Value>) : Value
    data class Arr(val items: List<Value>) : Value
    data class Str(val value: String) : Value
    data class Num(val value: Double) : Value
    data class Bool(val value: Boolean) : Value
    data object Null : Value

    fun parse(text: String): Value? {
        val parser = Parser(text)
        val value = runCatching { parser.parseValue() }.getOrNull() ?: return null
        parser.skipWs()
        return if (parser.pos == text.length) value else null
    }

    private class Parser(val s: String) {
        var pos = 0

        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun peek(): Char {
            require(pos < s.length) { "eof" }
            return s[pos]
        }

        fun expect(lit: String) {
            require(s.startsWith(lit, pos)) { "expected $lit" }
            pos += lit.length
        }

        fun parseValue(): Value {
            skipWs()
            return when (val c = peek()) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> Str(parseString())
                't' -> {
                    expect("true"); Bool(true)
                }
                'f' -> {
                    expect("false"); Bool(false)
                }
                'n' -> {
                    expect("null"); Null
                }
                else -> {
                    require(c == '-' || c.isDigit()) { "bad char $c" }
                    parseNumber()
                }
            }
        }

        fun parseObj(): Value {
            pos++ // {
            val map = mutableMapOf<String, Value>()
            skipWs()
            if (peek() == '}') {
                pos++
                return Obj(map)
            }
            while (true) {
                skipWs()
                require(peek() == '"') { "expected key" }
                val key = parseString()
                skipWs()
                require(peek() == ':') { "expected :" }
                pos++
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return Obj(map)
                    }
                    else -> throw IllegalArgumentException("bad object")
                }
            }
        }

        fun parseArr(): Value {
            pos++ // [
            val list = mutableListOf<Value>()
            skipWs()
            if (peek() == ']') {
                pos++
                return Arr(list)
            }
            while (true) {
                list += parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return Arr(list)
                    }
                    else -> throw IllegalArgumentException("bad array")
                }
            }
        }

        fun parseString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                require(pos < s.length) { "eof in string" }
                when (val c = s[pos++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(pos < s.length) { "eof in escape" }
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = s.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> throw IllegalArgumentException("bad escape $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        fun parseNumber(): Value {
            val start = pos
            if (peek() == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] in ".eE+-")) pos++
            return Num(s.substring(start, pos).toDouble())
        }
    }
}

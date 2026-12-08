package com.fitzyracing1.toybot.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Canonical JSON used for seed signatures and lock hashes: object keys sorted, no whitespace,
 * UTF-8, integers only. Byte-for-byte the same as Python's
 * json.dumps(obj, sort_keys=True, separators=(",", ":"), ensure_ascii=False), which tools/sign_seeds.py uses.
 */
object CanonicalJson {
    class CanonicalException(msg: String) : IllegalArgumentException(msg)

    fun bytes(value: Any?): ByteArray = string(value).toByteArray(Charsets.UTF_8)

    fun string(value: Any?): String = StringBuilder().also { write(it, value) }.toString()

    private fun write(sb: StringBuilder, v: Any?) {
        when (v) {
            null, JSONObject.NULL -> sb.append("null")
            is Boolean -> sb.append(if (v) "true" else "false")
            is Int, is Long, is Short, is Byte -> sb.append(v.toString())
            is Float, is Double -> throw CanonicalException("floating-point numbers are not allowed")
            is String -> writeString(sb, v)
            is JSONObject -> {
                sb.append('{')
                val keys = v.keys().asSequence().toList().sortedWith(::compareCodePoints)
                keys.forEachIndexed { i, k ->
                    if (i > 0) sb.append(',')
                    writeString(sb, k)
                    sb.append(':')
                    write(sb, v.opt(k))
                }
                sb.append('}')
            }
            is JSONArray -> {
                sb.append('[')
                for (i in 0 until v.length()) {
                    if (i > 0) sb.append(',')
                    write(sb, v.opt(i))
                }
                sb.append(']')
            }
            else -> throw CanonicalException("unsupported JSON value type ${v::class.java.simpleName}")
        }
    }

    /** Python sorts str keys by code point; Kotlin's String.compareTo sorts by UTF-16 unit. Use code points. */
    private fun compareCodePoints(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a.codePointAt(i)
            val cb = b.codePointAt(j)
            if (ca != cb) return ca.compareTo(cb)
            i += Character.charCount(ca)
            j += Character.charCount(cb)
        }
        return (a.length - i).compareTo(b.length - j)
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c.code < 0x20) sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }
}

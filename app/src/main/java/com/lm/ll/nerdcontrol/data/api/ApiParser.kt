package com.lm.ll.nerdcontrol.data.api

import org.json.JSONObject
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

/**
 * Normalises the two response shapes the ctrl API can produce.
 *
 * The panel answers XML unless `rdtype=json` is sent, but it has also been
 * observed replying XML even when JSON was requested, so the payload itself
 * (not the request) decides how it is decoded.
 *
 * XML is read with SAX instead of a DOM factory: Android's DOM implementation
 * rejects the `disallow-doctype-decl` feature that desktop parsers accept, which
 * made every XML reply unreadable ("Unreadable XML response: ...").
 */
object ApiParser {

    /** Result of a single API call: either a flat field map or a failure. */
    sealed interface Parsed {
        data class Success(val fields: Map<String, String>) : Parsed
        data class Failure(val message: String) : Parsed
    }

    fun parse(body: String?): Parsed {
        val text = body?.trim().orEmpty()
        if (text.isEmpty()) return Parsed.Failure("Empty response from the control panel")
        return if (text.startsWith("<")) parseXml(text) else parseJson(text)
    }

    private fun parseJson(text: String): Parsed {
        val obj = try {
            JSONObject(text)
        } catch (e: Exception) {
            return Parsed.Failure("Unreadable JSON response: ${e.message ?: "parse error"}")
        }
        val fields = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            fields[key] = when (val value = obj.opt(key)) {
                null, JSONObject.NULL -> ""
                else -> value.toString()
            }
        }
        return verdict(fields)
    }

    private fun parseXml(text: String): Parsed {
        val handler = FieldHandler()
        try {
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = false
                isValidating = false
            }
            factory.newSAXParser().parse(InputSource(StringReader(text)), handler)
        } catch (e: Exception) {
            return Parsed.Failure("Unreadable XML response: ${e.message ?: "parse error"}")
        }
        if (handler.fields.isEmpty()) {
            return Parsed.Failure("The control panel returned an empty document")
        }
        return verdict(handler.fields)
    }

    private fun verdict(fields: Map<String, String>): Parsed {
        val status = fields["status"]
        val failed = status.equals("error", ignoreCase = true) ||
            status.equals("failed", ignoreCase = true)
        return if (failed) {
            Parsed.Failure(
                fields["statusmsg"].orEmpty().trim().ifBlank { "Request rejected by the control panel" },
            )
        } else {
            Parsed.Success(fields)
        }
    }

    /**
     * Collects the direct children of the root element.
     *
     * SolusVM replies are flat (`<ctrl><bw>…</bw><status>…</status></ctrl>`), so
     * only depth 2 is read and nested containers keep their text content.
     */
    private class FieldHandler : DefaultHandler() {
        val fields = LinkedHashMap<String, String>()
        private var depth = 0
        private var current: String? = null
        private val buffer = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
            depth++
            if (depth == 2) {
                current = qName
                buffer.setLength(0)
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (depth >= 2 && current != null) buffer.appendRange(ch, start, start + length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            if (depth == 2 && current != null) {
                val name = current
                if (name != null && !fields.containsKey(name)) {
                    fields[name] = buffer.toString().trim()
                }
                current = null
            }
            depth--
        }
    }
}

package dev.dd.projectdefaults.config

/**
 * Разбор и запись узкого подмножества YAML: карты, списки карт,
 * скаляры, многострочные блоки `|`, комментарии. Без внешних библиотек,
 * чтобы шаблоны можно было подменять файлами и проверять парсер тестами.
 */
object SimpleYaml {
    sealed class Node {
        data class Scalar(
            val value: String,
        ) : Node()

        data class MapNode(
            val entries: LinkedHashMap<String, Node>,
        ) : Node()

        data class ListNode(
            val items: MutableList<Node>,
        ) : Node()
    }

    fun parse(text: String): Node.MapNode {
        val lines = preprocess(text)
        val (node, _) = parseMap(lines, 0, 0)
        return node
    }

    fun emit(map: Node.MapNode): String {
        val out = StringBuilder()
        writeMap(map, 0, out)
        return out.toString()
    }

    fun asMap(node: Node?): Map<String, Node> = (node as? Node.MapNode)?.entries ?: emptyMap()

    fun asList(node: Node?): List<Node> = (node as? Node.ListNode)?.items ?: emptyList()

    fun asString(node: Node?): String? =
        when (node) {
            is Node.Scalar -> node.value
            else -> null
        }

    fun asBoolean(node: Node?): Boolean? =
        when (val raw = asString(node)?.lowercase()) {
            "true", "yes", "on" -> true
            "false", "no", "off" -> false
            else -> null
        }

    private data class Line(
        val indent: Int,
        val text: String,
    )

    private fun preprocess(text: String): List<Line> {
        val result = mutableListOf<Line>()
        val rawLines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        var i = 0
        while (i < rawLines.size) {
            val raw = rawLines[i]
            val indent = raw.takeWhile { it == ' ' }.length
            var body = raw.substring(indent)
            val hash = unquotedHash(body)
            if (hash >= 0) {
                body = body.substring(0, hash).trimEnd()
            } else {
                body = body.trimEnd()
            }
            if (body.isEmpty()) {
                i++
                continue
            }
            if (body.endsWith("|")) {
                val keyPart = body
                val blockIndent = indent + 2
                val content = StringBuilder()
                i++
                while (i < rawLines.size) {
                    val next = rawLines[i]
                    if (next.isBlank()) {
                        content.append('\n')
                        i++
                        continue
                    }
                    val nextIndent = next.takeWhile { it == ' ' }.length
                    if (nextIndent < blockIndent) {
                        break
                    }
                    content.append(next.substring(blockIndent)).append('\n')
                    i++
                }
                result.add(Line(indent, keyPart + "\n" + content.toString().trimEnd() + "\n"))
                continue
            }
            result.add(Line(indent, body))
            i++
        }
        return result
    }

    private fun unquotedHash(body: String): Int {
        var inSingle = false
        var inDouble = false
        body.forEachIndexed { index, ch ->
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '#' -> if (!inSingle && !inDouble) return index
            }
        }
        return -1
    }

    private fun parseMap(
        lines: List<Line>,
        start: Int,
        indent: Int,
    ): Pair<Node.MapNode, Int> {
        val entries = LinkedHashMap<String, Node>()
        var i = start
        while (i < lines.size) {
            val line = lines[i]
            if (line.indent < indent) {
                break
            }
            if (line.indent > indent) {
                throw IllegalArgumentException("unexpected indent at '${line.text}'")
            }
            if (line.text.startsWith("- ")) {
                break
            }
            val split = line.text.indexOf(':')
            if (split < 0) {
                throw IllegalArgumentException("expected key: value in '${line.text}'")
            }
            val key = unquote(line.text.substring(0, split).trim())
            val remainder = line.text.substring(split + 1)
            if (remainder.startsWith("\n") || remainder == "|") {
                val block = remainder.removePrefix("|").removePrefix("\n")
                entries[key] = Node.Scalar(block)
                i++
                continue
            }
            val inline = remainder.trim()
            if (inline.isNotEmpty()) {
                entries[key] = Node.Scalar(unquote(inline))
                i++
                continue
            }
            val next = lines.getOrNull(i + 1)
            if (next == null || next.indent <= indent) {
                entries[key] = Node.MapNode(LinkedHashMap())
                i++
                continue
            }
            if (next.text.startsWith("- ")) {
                val (list, ni) = parseList(lines, i + 1, next.indent)
                entries[key] = list
                i = ni
            } else {
                val (child, ni) = parseMap(lines, i + 1, next.indent)
                entries[key] = child
                i = ni
            }
        }
        return Node.MapNode(entries) to i
    }

    private fun parseList(
        lines: List<Line>,
        start: Int,
        indent: Int,
    ): Pair<Node.ListNode, Int> {
        val items = mutableListOf<Node>()
        var i = start
        while (i < lines.size) {
            val line = lines[i]
            if (line.indent < indent) {
                break
            }
            if (line.indent > indent) {
                throw IllegalArgumentException("unexpected indent in list at '${line.text}'")
            }
            if (!line.text.startsWith("- ")) {
                break
            }
            val rest = line.text.substring(2)
            if (rest.contains(':') && !rest.startsWith("{")) {
                val synthetic = ArrayList<Line>()
                synthetic.add(Line(indent + 2, rest))
                var j = i + 1
                while (j < lines.size && lines[j].indent > indent) {
                    synthetic.add(Line(lines[j].indent, lines[j].text))
                    j++
                }
                val (child, _) = parseMap(synthetic, 0, indent + 2)
                items.add(child)
                i = j
            } else if (rest.isEmpty()) {
                val next = lines.getOrNull(i + 1)
                if (next != null && next.indent > indent) {
                    if (next.text.startsWith("- ")) {
                        val (child, ni) = parseList(lines, i + 1, next.indent)
                        items.add(child)
                        i = ni
                    } else {
                        val (child, ni) = parseMap(lines, i + 1, next.indent)
                        items.add(child)
                        i = ni
                    }
                } else {
                    items.add(Node.Scalar(""))
                    i++
                }
            } else {
                items.add(Node.Scalar(unquote(rest)))
                i++
            }
        }
        return Node.ListNode(items) to i
    }

    private fun writeMap(
        map: Node.MapNode,
        indent: Int,
        out: StringBuilder,
    ) {
        val pad = " ".repeat(indent)
        for ((key, value) in map.entries) {
            when (value) {
                is Node.Scalar -> {
                    if (value.value.contains('\n')) {
                        out.append(pad).append(key).append(": |\n")
                        value.value.trimEnd().split('\n').forEach { row ->
                            out.append(" ".repeat(indent + 2)).append(row).append('\n')
                        }
                    } else {
                        out
                            .append(pad)
                            .append(key)
                            .append(": ")
                            .append(quoteIfNeeded(value.value))
                            .append('\n')
                    }
                }

                is Node.MapNode -> {
                    out.append(pad).append(key).append(":\n")
                    writeMap(value, indent + 2, out)
                }

                is Node.ListNode -> {
                    out.append(pad).append(key).append(":\n")
                    writeList(value, indent + 2, out)
                }
            }
        }
    }

    private fun writeList(
        list: Node.ListNode,
        indent: Int,
        out: StringBuilder,
    ) {
        val pad = " ".repeat(indent)
        for (item in list.items) {
            when (item) {
                is Node.Scalar -> {
                    out
                        .append(pad)
                        .append("- ")
                        .append(quoteIfNeeded(item.value))
                        .append('\n')
                }

                is Node.MapNode -> {
                    if (item.entries.isEmpty()) {
                        out.append(pad).append("- {}\n")
                    } else {
                        val iterator = item.entries.iterator()
                        val first = iterator.next()
                        out
                            .append(pad)
                            .append("- ")
                            .append(first.key)
                            .append(": ")
                        appendInlineOrBlock(first.value, indent + 4, out, firstLine = true)
                        while (iterator.hasNext()) {
                            val (k, v) = iterator.next()
                            out.append(" ".repeat(indent + 2)).append(k).append(": ")
                            appendInlineOrBlock(v, indent + 4, out, firstLine = true)
                        }
                    }
                }

                is Node.ListNode -> {
                    out.append(pad).append("-\n")
                    writeList(item, indent + 2, out)
                }
            }
        }
    }

    private fun appendInlineOrBlock(
        node: Node,
        indent: Int,
        out: StringBuilder,
        firstLine: Boolean,
    ) {
        when (node) {
            is Node.Scalar -> {
                if (node.value.contains('\n')) {
                    out.append("|\n")
                    node.value.trimEnd().split('\n').forEach { row ->
                        out.append(" ".repeat(indent)).append(row).append('\n')
                    }
                } else {
                    out.append(quoteIfNeeded(node.value)).append('\n')
                }
            }

            is Node.MapNode -> {
                out.append('\n')
                writeMap(node, indent, out)
            }

            is Node.ListNode -> {
                out.append('\n')
                writeList(node, indent, out)
            }
        }
        if (!firstLine) {
            return
        }
    }

    private fun unquote(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.length >= 2 &&
            ((trimmed.startsWith('"') && trimmed.endsWith('"')) || (trimmed.startsWith('\'') && trimmed.endsWith('\'')))
        ) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    private fun quoteIfNeeded(value: String): String =
        if (value.isEmpty() || value.contains(':') || value.contains('#') || value.contains(' ')) {
            "\"" + value.replace("\"", "\\\"") + "\""
        } else {
            value
        }
}

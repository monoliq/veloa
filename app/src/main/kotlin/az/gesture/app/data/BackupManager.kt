package az.gesture.app.data

/**
 * Pure-Kotlin portable JSON backup & restore codec for Veloa.
 *
 * Uses zero Android-framework classes so full JSON round-trips are 100% deterministic
 * across Android API levels and JVM unit tests.
 */
data class BackupStrokePoint(
    val x: Float,
    val y: Float,
    val t: Long
)

data class BackupShortcutEntry(
    val shortcut: Shortcut,
    val strokes: List<List<BackupStrokePoint>>
)

data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val settings: ButtonSettings,
    val triggerMappings: Map<ButtonTrigger, GestureAction>,
    val excludedApps: Set<String>,
    val shortcuts: List<BackupShortcutEntry>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupImportResult(
    val success: Boolean,
    val shortcutsImported: Int = 0,
    val settingsRestored: Boolean = false
)

object BackupManager {

    fun encode(payload: BackupPayload): String {
        val sb = StringBuilder(2048)
        sb.append('{')
        appendField(sb, "app", "Veloa", first = true)
        appendNumberField(sb, "schemaVersion", payload.schemaVersion)
        appendNumberField(sb, "exportedAt", payload.exportedAt)

        // Settings
        sb.append(",\"settings\":{")
        val s = payload.settings
        appendField(sb, "handlerType", s.handlerType.name, first = true)
        appendField(sb, "themeMode", s.themeMode.name)
        appendField(sb, "colorTheme", s.colorTheme.name)
        appendField(sb, "language", s.language.name)
        appendBoolField(sb, "hideOnKeyboard", s.hideOnKeyboard)
        appendNumberField(sb, "sensitivityPercent", s.sensitivityPercent)
        appendNumberField(sb, "gestureColor", s.gestureColor)
        appendBoolField(sb, "directionPriority", s.directionPriority)
        appendBoolField(sb, "multiStroke", s.multiStroke)
        appendNumberField(sb, "sizeDp", s.sizeDp)
        appendNumberField(sb, "idleOpacity", s.idleOpacity)
        appendBoolField(sb, "enableDoubleTap", s.enableDoubleTap)
        appendNumberField(sb, "colorIndex", s.colorIndex)
        appendNumberField(sb, "buttonXRatio", s.buttonXRatio)
        appendNumberField(sb, "buttonYRatio", s.buttonYRatio)
        appendNumberField(sb, "sideWidthDp", s.sideWidthDp)
        appendNumberField(sb, "sideHeightDp", s.sideHeightDp)
        appendNumberField(sb, "sideTransparency", s.sideTransparency)
        appendNumberField(sb, "sideLocation", s.sideLocation)
        appendField(sb, "edgeSide", s.edgeSide.name)
        appendNumberField(sb, "sideColor", s.sideColor)
        appendField(sb, "sideTriggerMode", s.sideTriggerMode.name)
        appendBoolField(sb, "haptics", s.haptics)
        appendBoolField(sb, "hideInLandscape", s.hideInLandscape)
        appendBoolField(sb, "showPadHints", s.showPadHints)
        sb.append('}')

        // Trigger mappings
        sb.append(",\"triggerMappings\":{")
        var firstTrigger = true
        for ((trigger, action) in payload.triggerMappings) {
            if (!firstTrigger) sb.append(',')
            firstTrigger = false
            appendJsonString(sb, trigger.key)
            sb.append(':')
            appendAction(sb, action)
        }
        sb.append('}')

        // Excluded apps
        sb.append(",\"excludedApps\":[")
        payload.excludedApps.sorted().forEachIndexed { idx, pkg ->
            if (idx > 0) sb.append(',')
            appendJsonString(sb, pkg)
        }
        sb.append(']')

        // Shortcuts + strokes
        sb.append(",\"shortcuts\":[")
        payload.shortcuts.forEachIndexed { idx, entry ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            appendField(sb, "id", entry.shortcut.id, first = true)
            appendField(sb, "name", entry.shortcut.name)
            appendNumberField(sb, "delayMs", entry.shortcut.delayMs)
            appendNumberField(sb, "useCount", entry.shortcut.useCount)
            appendNumberField(sb, "lastUsedAt", entry.shortcut.lastUsedAt)
            sb.append(",\"actions\":[")
            entry.shortcut.actions.forEachIndexed { aIdx, act ->
                if (aIdx > 0) sb.append(',')
                appendAction(sb, act)
            }
            sb.append("],\"strokes\":[")
            entry.strokes.forEachIndexed { sIdx, stroke ->
                if (sIdx > 0) sb.append(',')
                sb.append('[')
                stroke.forEachIndexed { pIdx, pt ->
                    if (pIdx > 0) sb.append(',')
                    sb.append('[')
                    sb.append(pt.x)
                    sb.append(',')
                    sb.append(pt.y)
                    sb.append(',')
                    sb.append(pt.t)
                    sb.append(']')
                }
                sb.append(']')
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    fun decode(rawJson: String): BackupPayload? {
        return try {
            val root = MiniJsonParser(rawJson).parse() as? Map<*, *> ?: return null
            val app = root["app"] as? String
            if (app != null && app != "Veloa") return null

            val schemaVersion = asInt(root["schemaVersion"], 1)
            val exportedAt = asLong(root["exportedAt"], 0L)

            val settingsMap = root["settings"] as? Map<*, *>
            val settings = if (settingsMap != null) {
                ButtonSettings(
                    handlerType = HandlerType.safeValueOf(settingsMap["handlerType"] as? String),
                    themeMode = AppThemeMode.safeValueOf(settingsMap["themeMode"] as? String),
                    colorTheme = AppColorTheme.safeValueOf(settingsMap["colorTheme"] as? String),
                    language = AppLanguage.safeValueOf(settingsMap["language"] as? String),
                    hideOnKeyboard = asBool(settingsMap["hideOnKeyboard"], true),
                    sensitivityPercent = asInt(settingsMap["sensitivityPercent"], 80).coerceIn(50, 95),
                    gestureColor = asInt(settingsMap["gestureColor"], 0xFF2DD4BF.toInt()),
                    directionPriority = asBool(settingsMap["directionPriority"], true),
                    multiStroke = asBool(settingsMap["multiStroke"], true),
                    sizeDp = asInt(settingsMap["sizeDp"], 48).coerceIn(30, 80),
                    idleOpacity = asInt(settingsMap["idleOpacity"], 80).coerceIn(10, 100),
                    enableDoubleTap = asBool(settingsMap["enableDoubleTap"], true),
                    colorIndex = asInt(settingsMap["colorIndex"], 0).coerceIn(0, BUTTON_COLOR_PRESETS.lastIndex),
                    buttonXRatio = asFloat(settingsMap["buttonXRatio"], 1f).coerceIn(0f, 1f),
                    buttonYRatio = asFloat(settingsMap["buttonYRatio"], 0.55f).coerceIn(0f, 1f),
                    sideWidthDp = asInt(settingsMap["sideWidthDp"], 16).coerceIn(8, 32),
                    sideHeightDp = asInt(settingsMap["sideHeightDp"], 110).coerceIn(50, 320),
                    sideTransparency = asFloat(settingsMap["sideTransparency"], 0.55f).coerceIn(0.1f, 1.0f),
                    sideLocation = asFloat(settingsMap["sideLocation"], 0.65f).coerceIn(0f, 1f),
                    edgeSide = EdgeSide.safeValueOf(settingsMap["edgeSide"] as? String),
                    sideColor = asInt(settingsMap["sideColor"], 0xFF2DD4BF.toInt()),
                    sideTriggerMode = SideTriggerMode.safeValueOf(settingsMap["sideTriggerMode"] as? String),
                    haptics = asBool(settingsMap["haptics"], true),
                    hideInLandscape = asBool(settingsMap["hideInLandscape"], false),
                    showPadHints = asBool(settingsMap["showPadHints"], false)
                )
            } else {
                ButtonSettings()
            }

            val triggersMap = root["triggerMappings"] as? Map<*, *>
            val triggers = buildMap {
                ButtonTrigger.entries.forEach { trigger ->
                    val rawAction = triggersMap?.get(trigger.key) as? Map<*, *>
                    put(trigger, parseAction(rawAction) ?: trigger.defaultAction)
                }
            }

            val excludedApps = (root["excludedApps"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { pkg -> pkg.isNotEmpty() } }
                ?.toSet()
                ?: emptySet()

            val rawShortcuts = root["shortcuts"] as? List<*>
                ?: return null

            val shortcuts = buildList {
                for (item in rawShortcuts) {
                    val map = item as? Map<*, *> ?: continue
                    val id = (map["id"] as? String)?.takeIf { it.isNotBlank() }
                        ?: java.util.UUID.randomUUID().toString()
                    val name = (map["name"] as? String)?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    val delayMs = asInt(map["delayMs"], 350).coerceIn(100, 3000)
                    val useCount = asInt(map["useCount"], 0).coerceAtLeast(0)
                    val lastUsedAt = asLong(map["lastUsedAt"], 0L).coerceAtLeast(0L)
                    val actions = (map["actions"] as? List<*>)
                        ?.mapNotNull { parseAction(it as? Map<*, *>) }
                        ?.filter { it.type != ActionType.NONE }
                        .orEmpty()
                    if (actions.isEmpty()) continue

                    val strokes = (map["strokes"] as? List<*>)
                        ?.mapNotNull { rawStroke ->
                            val pts = (rawStroke as? List<*>)?.mapNotNull { rawPt ->
                                val arr = rawPt as? List<*> ?: return@mapNotNull null
                                if (arr.size < 2) return@mapNotNull null
                                val x = asFloat(arr[0], Float.NaN)
                                val y = asFloat(arr[1], Float.NaN)
                                if (!x.isFinite() || !y.isFinite()) return@mapNotNull null
                                val t = if (arr.size >= 3) asLong(arr[2], 0L) else 0L
                                BackupStrokePoint(x = x, y = y, t = t)
                            }.orEmpty()
                            pts.takeIf { it.size >= 2 }
                        }.orEmpty()

                    add(
                        BackupShortcutEntry(
                            shortcut = Shortcut(
                                id = id,
                                name = name,
                                actions = actions,
                                delayMs = delayMs,
                                useCount = useCount,
                                lastUsedAt = lastUsedAt
                            ),
                            strokes = strokes
                        )
                    )
                }
            }

            BackupPayload(
                schemaVersion = schemaVersion,
                exportedAt = exportedAt,
                settings = settings,
                triggerMappings = triggers,
                excludedApps = excludedApps,
                shortcuts = shortcuts
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun appendAction(sb: StringBuilder, action: GestureAction) {
        sb.append('{')
        appendField(sb, "type", action.type.name, first = true)
        if (!action.param.isNullOrBlank()) {
            appendField(sb, "param", action.param)
        }
        sb.append('}')
    }

    private fun parseAction(map: Map<*, *>?): GestureAction? {
        if (map == null) return null
        val type = ActionType.safeValueOf(map["type"] as? String)
        val param = (map["param"] as? String)?.takeIf { it.isNotBlank() }
        return GestureAction(type, param)
    }

    private fun appendField(sb: StringBuilder, key: String, value: String, first: Boolean = false) {
        if (!first) sb.append(',')
        appendJsonString(sb, key)
        sb.append(':')
        appendJsonString(sb, value)
    }

    private fun appendNumberField(sb: StringBuilder, key: String, value: Number, first: Boolean = false) {
        if (!first) sb.append(',')
        appendJsonString(sb, key)
        sb.append(':')
        sb.append(value)
    }

    private fun appendBoolField(sb: StringBuilder, key: String, value: Boolean, first: Boolean = false) {
        if (!first) sb.append(',')
        appendJsonString(sb, key)
        sb.append(':')
        sb.append(if (value) "true" else "false")
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(java.util.Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private fun asInt(v: Any?, default: Int): Int = when (v) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }

    private fun asLong(v: Any?, default: Long): Long = when (v) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: default
        else -> default
    }

    private fun asFloat(v: Any?, default: Float): Float = when (v) {
        is Number -> v.toFloat()
        is String -> v.toFloatOrNull() ?: default
        else -> default
    }

    private fun asBool(v: Any?, default: Boolean): Boolean = when (v) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull() ?: default
        else -> default
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parse(): Any? {
            skipWhitespace()
            val value = parseValue()
            skipWhitespace()
            if (pos != src.length) throw IllegalArgumentException("Trailing JSON content")
            return value
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> consumeLiteral("true", true)
                'f' -> consumeLiteral("false", false)
                'n' -> consumeLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '${src[pos]}' at $pos")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = LinkedHashMap<String, Any?>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= src.length || src[pos] != '"') throw IllegalArgumentException("Expected string key")
                val key = parseString()
                skipWhitespace()
                if (pos >= src.length || src[pos] != ':') throw IllegalArgumentException("Expected ':'")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}'")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = ArrayList<Any?>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= src.length) throw IllegalArgumentException("Unterminated array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Bad unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Unknown escape \\$esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun consumeLiteral(literal: String, result: Any?): Any? {
            if (!src.startsWith(literal, pos)) {
                throw IllegalArgumentException("Expected $literal at $pos")
            }
            pos += literal.length
            return result
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos] in " \t\r\n") pos++
        }
    }
}

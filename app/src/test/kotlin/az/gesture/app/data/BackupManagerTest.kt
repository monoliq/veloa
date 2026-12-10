package az.gesture.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {

    @Test
    fun `full backup payload survives JSON round trip with unicode and multi-action macros`() {
        val shortcut1 = Shortcut(
            id = "sc-macro-1",
            name = "Musiqi \"Şəxsi\" — İşıq",
            actions = listOf(
                GestureAction(ActionType.LAUNCH_APP, "com.spotify.music"),
                GestureAction(ActionType.MEDIA_PLAY_PAUSE),
                GestureAction(ActionType.VOLUME_UP)
            ),
            delayMs = 450,
            useCount = 17,
            lastUsedAt = 1733875200000L
        )
        val shortcut2 = Shortcut(
            id = "sc-quick-2",
            name = "Kamera & Zəng",
            actions = listOf(
                GestureAction(ActionType.CAMERA),
                GestureAction(ActionType.TOGGLE_VIBRATE),
                GestureAction(ActionType.WEB_SEARCH),
                GestureAction(ActionType.VOLUME_DOWN),
                GestureAction(ActionType.CLOCK_ALARM)
            ),
            delayMs = 250,
            useCount = 4,
            lastUsedAt = 1733875100000L
        )

        val settings = ButtonSettings(
            handlerType = HandlerType.BOTH,
            themeMode = AppThemeMode.AMOLED,
            colorTheme = AppColorTheme.EMERALD,
            language = AppLanguage.AZ,
            hideOnKeyboard = true,
            sensitivityPercent = 85,
            gestureColor = 0xFF38BDF8.toInt(),
            directionPriority = false,
            multiStroke = true,
            sizeDp = 54,
            idleOpacity = 60,
            enableDoubleTap = false,
            colorIndex = 2,
            buttonXRatio = 0f,
            buttonYRatio = 0.42f,
            sideWidthDp = 20,
            sideHeightDp = 150,
            sideTransparency = 0.7f,
            sideLocation = 0.35f,
            edgeSide = EdgeSide.LEFT,
            sideColor = 0xFF34D399.toInt(),
            sideTriggerMode = SideTriggerMode.DIRECT_DRAW,
            haptics = false,
            hideInLandscape = true,
            showPadHints = true
        )

        val triggers = ButtonTrigger.entries.associateWith { trigger ->
            if (trigger == ButtonTrigger.DOUBLE_TAP) {
                GestureAction(ActionType.CAMERA)
            } else {
                trigger.defaultAction
            }
        }

        val payload = BackupPayload(
            exportedAt = 1733880000000L,
            settings = settings,
            triggerMappings = triggers,
            excludedApps = setOf("com.pubg.imobile", "com.bank.app"),
            shortcuts = listOf(
                BackupShortcutEntry(
                    shortcut = shortcut1,
                    strokes = listOf(
                        listOf(
                            BackupStrokePoint(10.5f, 20.25f, 0L),
                            BackupStrokePoint(110.0f, 220.5f, 35L)
                        )
                    )
                ),
                BackupShortcutEntry(
                    shortcut = shortcut2,
                    strokes = listOf(
                        listOf(
                            BackupStrokePoint(5f, 5f, 0L),
                            BackupStrokePoint(50f, 90f, 20L),
                            BackupStrokePoint(95f, 5f, 40L)
                        )
                    )
                )
            )
        )

        val encoded = BackupManager.encode(payload)
        val decoded = BackupManager.decode(encoded)

        assertNotNull(decoded)
        decoded!!
        assertEquals(payload.schemaVersion, decoded.schemaVersion)
        assertEquals(payload.exportedAt, decoded.exportedAt)
        assertEquals(settings, decoded.settings)
        assertEquals(payload.excludedApps, decoded.excludedApps)
        assertEquals(GestureAction(ActionType.CAMERA), decoded.triggerMappings[ButtonTrigger.DOUBLE_TAP])
        assertEquals(2, decoded.shortcuts.size)

        val restored1 = decoded.shortcuts[0]
        assertEquals(shortcut1, restored1.shortcut)
        assertEquals(1, restored1.strokes.size)
        assertEquals(2, restored1.strokes[0].size)
        assertEquals(10.5f, restored1.strokes[0][0].x, 0.001f)
        assertEquals(220.5f, restored1.strokes[0][1].y, 0.001f)

        val restored2 = decoded.shortcuts[1]
        assertEquals(shortcut2, restored2.shortcut)
        assertEquals(5, restored2.shortcut.actions.size)
        assertEquals(ActionType.CLOCK_ALARM, restored2.shortcut.actions.last().type)
    }

    @Test
    fun `decode rejects malformed or foreign JSON cleanly`() {
        assertNull(BackupManager.decode(""))
        assertNull(BackupManager.decode("{broken"))
        assertNull(BackupManager.decode("""{"app":"OtherApp","shortcuts":[]}"""))
        assertNull(BackupManager.decode("""{"app":"Veloa"}"""))
    }

    @Test
    fun `new action types resolve via safeValueOf and overlay pref filter ignores metadata keys`() {
        listOf(
            ActionType.CAMERA,
            ActionType.WEB_SEARCH,
            ActionType.TOGGLE_VIBRATE,
            ActionType.VOLUME_UP,
            ActionType.VOLUME_DOWN,
            ActionType.CLOCK_ALARM
        ).forEach { type ->
            assertEquals(type, ActionType.safeValueOf(type.name))
        }

        assertTrue("hide_on_keyboard" in Repo.OVERLAY_AFFECTING_PREF_KEYS)
        assertTrue("excluded_apps" in Repo.OVERLAY_AFFECTING_PREF_KEYS)
        assertFalse("known_latest_version" in Repo.OVERLAY_AFFECTING_PREF_KEYS)
        assertFalse("skipped_update_version" in Repo.OVERLAY_AFFECTING_PREF_KEYS)
        assertFalse("shortcuts_json" in Repo.OVERLAY_AFFECTING_PREF_KEYS)
    }
}

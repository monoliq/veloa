package az.gesture.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import az.gesture.app.R
import az.gesture.app.data.ActionType
import az.gesture.app.data.GestureAction
import az.gesture.app.data.LocaleHelper

class ActionExecutor(
    private val context: Context,
    private val accessibilityService: AccessibilityService? = context as? AccessibilityService,
    private val onOpenGesturePad: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var torchCameraId: String? = null
    @Volatile
    private var isTorchOn: Boolean = false
    private var torchCallbackRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId) {
                isTorchOn = enabled
            }
        }
    }

    init {
        initTorch()
    }

    private fun initTorch() {
        val cm = cameraManager ?: return
        try {
            val id = cm.cameraIdList.firstOrNull { camId ->
                val chars = cm.getCameraCharacteristics(camId)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { camId ->
                cm.getCameraCharacteristics(camId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            torchCameraId = id
            if (id != null) {
                cm.registerTorchCallback(torchCallback, handler)
                torchCallbackRegistered = true
            }
        } catch (_: Exception) {
            torchCameraId = null
        }
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        if (torchCallbackRegistered) {
            try {
                cameraManager?.unregisterTorchCallback(torchCallback)
            } catch (_: Exception) {
            }
            torchCallbackRegistered = false
        }
    }

    fun executeChain(actions: List<GestureAction>, delayMs: Int, initialDelayMs: Long = 150L) {
        if (actions.isEmpty()) return
        var offset = initialDelayMs.coerceAtLeast(0L)
        val stepDelay = delayMs.coerceIn(100, 3000).toLong()
        actions.forEach { action ->
            if (action.type != ActionType.NONE) {
                val runAt = offset
                handler.postDelayed({ execute(action) }, runAt)
                offset += if (action.type == ActionType.LAST_APP) maxOf(stepDelay, 500L) else stepDelay
            }
        }
    }

    private fun activeAccessibility(): AccessibilityService? {
        return accessibilityService ?: GestureAccessibilityService.instance
    }

    private fun performAccessibilityGlobalAction(globalAction: Int) {
        val svc = activeAccessibility()
        if (svc == null) {
            showToast(R.string.overlay_requires_accessibility)
            return
        }
        svc.performGlobalAction(globalAction)
    }

    fun execute(action: GestureAction) {
        when (action.type) {
            ActionType.NONE -> Unit
            ActionType.OPEN_GESTURE_PAD -> onOpenGesturePad()
            ActionType.BACK -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            ActionType.HOME -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            ActionType.RECENTS -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            ActionType.NOTIFICATIONS -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            ActionType.QUICK_SETTINGS -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            ActionType.POWER_DIALOG -> performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            ActionType.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                } else {
                    showToast(R.string.overlay_require_api28)
                }
            }
            ActionType.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                } else {
                    showToast(R.string.overlay_require_api28)
                }
            }
            ActionType.SPLIT_SCREEN -> {
                try {
                    @Suppress("DEPRECATION")
                    performAccessibilityGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
                } catch (_: Exception) {
                }
            }
            ActionType.LAST_APP -> {
                val svc = activeAccessibility()
                if (svc == null) {
                    showToast(R.string.overlay_requires_accessibility)
                    return
                }
                svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                handler.postDelayed(
                    { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) },
                    300L
                )
            }
            ActionType.LAUNCH_APP -> launchApp(action.param)
            ActionType.OPEN_URL -> openUrl(action.param)
            ActionType.DIAL -> dialNumber(action.param)
            ActionType.FLASHLIGHT -> toggleFlashlight()
            ActionType.VOLUME_PANEL -> {
                audioManager?.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_SAME,
                    AudioManager.FLAG_SHOW_UI
                )
            }
            ActionType.MEDIA_PLAY_PAUSE -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            ActionType.MEDIA_NEXT -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            ActionType.MEDIA_PREV -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            ActionType.OPEN_WIFI_SETTINGS -> startSystemSettings(Settings.ACTION_WIFI_SETTINGS)
            ActionType.OPEN_BT_SETTINGS -> startSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            ActionType.ROTATION_SETTINGS -> startSystemSettings(Settings.ACTION_DISPLAY_SETTINGS)
            ActionType.CAMERA -> openCamera()
            ActionType.WEB_SEARCH -> openWebSearch()
            ActionType.TOGGLE_VIBRATE -> toggleVibrateMode()
            ActionType.VOLUME_UP -> adjustMediaVolume(AudioManager.ADJUST_RAISE)
            ActionType.VOLUME_DOWN -> adjustMediaVolume(AudioManager.ADJUST_LOWER)
            ActionType.CLOCK_ALARM -> openClockAlarms()
        }
    }

    private fun launchApp(pkg: String?) {
        if (pkg.isNullOrBlank()) return
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent == null) {
                showToast(R.string.overlay_app_not_installed)
                return
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(intent)
        } catch (_: Exception) {
            showToast(R.string.overlay_app_not_installed)
        }
    }

    private fun openUrl(rawUrl: String?) {
        if (rawUrl.isNullOrBlank()) return
        val trimmed = rawUrl.trim()
        val normalized = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun dialNumber(rawNumber: String?) {
        if (rawNumber.isNullOrBlank()) return
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(rawNumber.trim())}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun toggleFlashlight() {
        val cm = cameraManager
        val id = torchCameraId
        if (cm == null || id == null) {
            showToast(R.string.overlay_flashlight_unavailable)
            return
        }
        try {
            val next = !isTorchOn
            cm.setTorchMode(id, next)
            isTorchOn = next
        } catch (_: Exception) {
            showToast(R.string.overlay_flashlight_unavailable)
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        val am = audioManager ?: return
        val now = android.os.SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun startSystemSettings(action: String) {
        try {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openCamera() {
        val candidates = listOf(
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun openWebSearch() {
        try {
            val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(searchIntent)
        } catch (_: Exception) {
            openUrl("https://www.google.com")
        }
    }

    private fun toggleVibrateMode() {
        val am = audioManager ?: return
        try {
            val nextMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_VIBRATE
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            am.ringerMode = nextMode
            val resId = if (nextMode == AudioManager.RINGER_MODE_VIBRATE) {
                R.string.overlay_mode_vibrate
            } else {
                R.string.overlay_mode_normal
            }
            showToast(resId)
        } catch (_: SecurityException) {
            am.adjustStreamVolume(
                AudioManager.STREAM_RING,
                AudioManager.ADJUST_SAME,
                AudioManager.FLAG_SHOW_UI
            )
        } catch (_: Exception) {
        }
    }

    private fun adjustMediaVolume(direction: Int) {
        try {
            audioManager?.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
        } catch (_: Exception) {
        }
    }

    private fun openClockAlarms() {
        try {
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            startSystemSettings(Settings.ACTION_DATE_SETTINGS)
        }
    }

    private fun showToast(resId: Int) {
        val localized = LocaleHelper.wrapContext(context)
        Toast.makeText(context, localized.getString(resId), Toast.LENGTH_SHORT).show()
    }
}

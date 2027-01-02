package dev.gaidi.dynamicisland.sources.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import android.util.Log
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.service.IslandStateBus
import dev.gaidi.dynamicisland.sources.notify.IslandNotificationListener

/**
 * Calls, read from the phone's own telephony state and handled with Telecom.
 *
 * Reading needs READ_PHONE_STATE; answering and hanging up need ANSWER_PHONE_CALLS, both asked for
 * in the settings screen. Nothing is guessed: while Android does not report a call, the island
 * shows none.
 */
class CallSource(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var telephony: TelephonyManager? = null
    private var startedAt: Long? = null
    private var lastState = CallState.Incoming
    private var ringing = false
    private var lastTelephonyState = TelephonyManager.CALL_STATE_IDLE

    private val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) = onTelephonyState(state)
    }

    fun start() {
        if (!granted(Manifest.permission.READ_PHONE_STATE)) {
            Log.i(TAG, "READ_PHONE_STATE not granted: calls are not watched")
            return
        }
        val manager = context.getSystemService(TelephonyManager::class.java) ?: return
        telephony = manager
        runCatching { manager.registerTelephonyCallback(context.mainExecutor, callback) }
            .onFailure { Log.i(TAG, "telephony callback refused: ${it.message}") }
    }

    fun stop() {
        telephony?.let { runCatching { it.unregisterTelephonyCallback(callback) } }
        telephony = null
        IslandStateBus.withdraw(ID)
    }

    private fun onTelephonyState(state: Int) {
        lastTelephonyState = state
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                ringing = true
                startedAt = null
                lastState = CallState.Incoming
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                if (ringing) ringing = false
                if (startedAt == null) startedAt = System.currentTimeMillis()
                lastState = CallState.Active
            }
            else -> {
                ringing = false
                startedAt = null
                // A call that is being answered flashes IDLE for a moment. Wait it out, or the island
                // vanishes exactly when the user picked up.
                handler.postDelayed(
                    {
                        if (lastTelephonyState == TelephonyManager.CALL_STATE_IDLE && !ringing) {
                            IslandStateBus.withdraw(ID)
                        }
                    },
                    SETTLE_MS,
                )
                return
            }
        }
        IslandStateBus.publish(
            CallActivity(
                id = ID,
                number = null,
                name = IslandNotificationListener.callerName,
                state = lastState,
                startedAtEpochMs = startedAt,
            ),
        )
    }

    /**
     * Answers with the phone app's own button. TelecomManager.acceptRingingCall() is reserved for the
     * default dialer, and calling it as anyone else is what ended calls instead of answering them.
     */
    fun answer(): Boolean = press(IslandNotificationListener.ANSWER) || telecomAnswer()

    private fun press(kind: String): Boolean {
        val intent = IslandNotificationListener.callActions[kind] ?: return false
        return runCatching { intent.send(); true }.getOrDefault(false)
    }

    private fun telecomAnswer(): Boolean {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
        if (allowed != PackageManager.PERMISSION_GRANTED) return false
        return runCatching {
            context.getSystemService(TelecomManager::class.java).acceptRingingCall()
            true
        }.getOrDefault(false)
    }

    fun end(): Boolean = press(IslandNotificationListener.DECLINE) || telecomEnd()

    private fun telecomEnd(): Boolean {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
        if (allowed != PackageManager.PERMISSION_GRANTED) return false
        return runCatching {
            context.getSystemService(TelecomManager::class.java).endCall()
            true
        }.getOrDefault(false)
    }

    private fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ID = "call"
        private const val SETTLE_MS = 1500L
        private const val TAG = "IslandCall"
    }
}

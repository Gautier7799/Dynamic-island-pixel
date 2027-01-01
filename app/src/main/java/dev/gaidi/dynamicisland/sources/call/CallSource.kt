package dev.gaidi.dynamicisland.sources.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import dev.gaidi.dynamicisland.model.CallActivity
import dev.gaidi.dynamicisland.model.CallState
import dev.gaidi.dynamicisland.service.IslandStateBus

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
                IslandStateBus.withdraw(ID)
                return
            }
        }
        IslandStateBus.publish(
            CallActivity(
                id = ID,
                number = null,
                name = null,
                state = lastState,
                startedAtEpochMs = startedAt,
            ),
        )
    }

    fun answer(): Boolean = runCatching {
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return false
        context.getSystemService(TelecomManager::class.java).acceptRingingCall()
        true
    }.getOrDefault(false)

    fun end(): Boolean = runCatching {
        if (!granted(Manifest.permission.ANSWER_PHONE_CALLS)) return false
        context.getSystemService(TelecomManager::class.java).endCall()
        true
    }.getOrDefault(false)

    private fun granted(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ID = "call"
        private const val TAG = "IslandCall"
    }
}

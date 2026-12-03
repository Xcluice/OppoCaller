package com.xcluice.oppocaller.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveCallUiState(
    val number: String,
    val callerName: String?,
    val state: Int,
    val connectTimeMillis: Long,
    val isMuted: Boolean = false,
    val isSpeaker: Boolean = false,
    val isOnHold: Boolean = false
)

object CallManager {
    private var currentCall: Call? = null
    internal var inCallService: CallerInCallService? = null

    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            publishState(call)
            if (state == Call.STATE_DISCONNECTED) {
                currentCall = null
                _activeCall.value = null
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            publishState(call)
        }
    }

    fun onCallAdded(call: Call) {
        currentCall?.unregisterCallback(callCallback)
        currentCall = call
        call.registerCallback(callCallback)
        publishState(call)
    }

    fun onCallRemoved(call: Call) {
        if (currentCall == call) {
            call.unregisterCallback(callCallback)
            currentCall = null
            _activeCall.value = null
        }
    }

    fun onAudioStateChanged(audioState: CallAudioState?) {
        val current = _activeCall.value ?: return
        if (audioState != null) {
            _activeCall.value = current.copy(
                isMuted = audioState.isMuted,
                isSpeaker = audioState.route == CallAudioState.ROUTE_SPEAKER
            )
        }
    }

    private fun publishState(call: Call) {
        val details = call.details
        val number = details?.handle?.schemeSpecificPart ?: "Unknown"
        val name = details?.callerDisplayName?.takeIf { it.isNotBlank() }
        val audio = inCallService?.callAudioState
        _activeCall.value = ActiveCallUiState(
            number = number,
            callerName = name,
            state = call.state,
            connectTimeMillis = details?.connectTimeMillis ?: 0L,
            isMuted = audio?.isMuted ?: false,
            isSpeaker = audio?.route == CallAudioState.ROUTE_SPEAKER,
            isOnHold = call.state == Call.STATE_HOLDING
        )
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun reject(smsMessage: String? = null) {
        if (smsMessage != null) {
            currentCall?.reject(true, smsMessage)
        } else {
            currentCall?.reject(false, null)
        }
    }

    fun disconnect() {
        currentCall?.disconnect()
    }

    fun toggleMute() {
        val service = inCallService ?: return
        val next = !(_activeCall.value?.isMuted ?: false)
        service.setMuted(next)
        _activeCall.value = _activeCall.value?.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val service = inCallService ?: return
        val nextSpeaker = !(_activeCall.value?.isSpeaker ?: false)
        service.setAudioRoute(
            if (nextSpeaker) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
        )
        _activeCall.value = _activeCall.value?.copy(isSpeaker = nextSpeaker)
    }

    fun toggleHold() {
        val call = currentCall ?: return
        if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    fun playDtmf(digit: Char) {
        currentCall?.playDtmfTone(digit)
        currentCall?.stopDtmfTone()
    }
}

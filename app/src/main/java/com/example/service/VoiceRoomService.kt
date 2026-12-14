package com.example.service

import android.content.Context
import android.util.Log
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import com.example.BuildConfig
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import io.agora.rtc2.video.VideoEncoderConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * VoiceRoomService manages real-time Agora RTC audio & 1-to-1 video sessions.
 *
 * Security & Lifecycle invariants:
 * - Never joins a channel without a server-issued expiring token.
 * - Supports full video pipeline: enableVideo, setupLocalVideo, setupRemoteVideo,
 *   enableLocalVideo, muteLocalVideoStream, switchCamera.
 * - Releases RtcEngine cleanly on leave/end/destroy.
 */
class VoiceRoomService private constructor(rawContext: Context) {

    private val appContext: Context = rawContext.applicationContext ?: rawContext
    private var rtcEngine: RtcEngine? = null
    private var isVideoModeActive: Boolean = false
    private var onTokenRefreshRequested: ((String) -> Unit)? = null

    private val _isJoined = MutableStateFlow(false)
    val isJoined: StateFlow<Boolean> = _isJoined.asStateFlow()

    private val _currentChannel = MutableStateFlow<String?>(null)
    val currentChannel: StateFlow<String?> = _currentChannel.asStateFlow()

    private val _isMuted = MutableStateFlow(true)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isLocalVideoEnabled = MutableStateFlow(false)
    val isLocalVideoEnabled: StateFlow<Boolean> = _isLocalVideoEnabled.asStateFlow()

    private val _isLocalVideoMuted = MutableStateFlow(false)
    val isLocalVideoMuted: StateFlow<Boolean> = _isLocalVideoMuted.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _isSpeakerphoneEnabled = MutableStateFlow(true)
    val isSpeakerphoneEnabled: StateFlow<Boolean> = _isSpeakerphoneEnabled.asStateFlow()

    private val _isBroadcaster = MutableStateFlow(false)
    val isBroadcaster: StateFlow<Boolean> = _isBroadcaster.asStateFlow()

    private val _remoteUsers = MutableStateFlow<Set<Int>>(emptySet())
    val remoteUsers: StateFlow<Set<Int>> = _remoteUsers.asStateFlow()

    private val _remoteVideoUid = MutableStateFlow<Int?>(null)
    val remoteVideoUid: StateFlow<Int?> = _remoteVideoUid.asStateFlow()

    private val _isRemoteVideoEnabled = MutableStateFlow(false)
    val isRemoteVideoEnabled: StateFlow<Boolean> = _isRemoteVideoEnabled.asStateFlow()

    private val _speakerVolumes = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val speakerVolumes: StateFlow<Map<Int, Int>> = _speakerVolumes.asStateFlow()

    private val _activeSpeakingUids = MutableStateFlow<Set<Int>>(emptySet())
    val activeSpeakingUids: StateFlow<Set<Int>> = _activeSpeakingUids.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val eventHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.d(TAG, "Joined channel: $channel, uid: $uid")
            _isJoined.value = true
            _currentChannel.value = channel
            _lastError.value = null
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.d(TAG, "Remote user joined: $uid")
            _remoteUsers.value = _remoteUsers.value + uid
            if (_remoteVideoUid.value == null) {
                _remoteVideoUid.value = uid
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            Log.d(TAG, "Remote user left: $uid, reason: $reason")
            _remoteUsers.value = _remoteUsers.value - uid
            _activeSpeakingUids.value = _activeSpeakingUids.value - uid
            if (_remoteVideoUid.value == uid) {
                _remoteVideoUid.value = null
                _isRemoteVideoEnabled.value = false
            }
        }

        override fun onRemoteVideoStateChanged(uid: Int, state: Int, reason: Int, elapsed: Int) {
            Log.d(TAG, "Remote video state changed uid=$uid state=$state reason=$reason")
            when (state) {
                Constants.REMOTE_VIDEO_STATE_STARTING,
                Constants.REMOTE_VIDEO_STATE_DECODING -> {
                    _remoteVideoUid.value = uid
                    _isRemoteVideoEnabled.value = true
                }
                Constants.REMOTE_VIDEO_STATE_STOPPED,
                Constants.REMOTE_VIDEO_STATE_FAILED -> {
                    if (_remoteVideoUid.value == uid) {
                        _isRemoteVideoEnabled.value = false
                    }
                }
            }
        }

        override fun onUserMuteVideo(uid: Int, muted: Boolean) {
            Log.d(TAG, "Remote user $uid video muted=$muted")
            if (_remoteVideoUid.value == uid || _remoteVideoUid.value == null) {
                _remoteVideoUid.value = uid
                _isRemoteVideoEnabled.value = !muted
            }
        }

        override fun onUserMuteAudio(uid: Int, muted: Boolean) {
            Log.d(TAG, "User $uid audio mute state: $muted")
        }

        override fun onAudioVolumeIndication(speakers: Array<out AudioVolumeInfo>?, totalVolume: Int) {
            if (speakers == null) return
            val volMap = mutableMapOf<Int, Int>()
            val speakingSet = mutableSetOf<Int>()
            for (speaker in speakers) {
                volMap[speaker.uid] = speaker.volume
                if (speaker.volume > 10) {
                    speakingSet.add(speaker.uid)
                }
            }
            _speakerVolumes.value = volMap
            _activeSpeakingUids.value = speakingSet
        }

        override fun onTokenPrivilegeWillExpire(token: String?) {
            val channel = _currentChannel.value ?: return
            Log.w(TAG, "Agora token privilege will expire for channel=$channel")
            onTokenRefreshRequested?.invoke(channel)
        }

        override fun onRequestToken() {
            val channel = _currentChannel.value ?: return
            Log.w(TAG, "Agora requested fresh token for channel=$channel")
            onTokenRefreshRequested?.invoke(channel)
        }

        override fun onError(err: Int) {
            Log.e(TAG, "Agora RTC Error code: $err")
            _lastError.value = "Agora RTC Error code: $err"
        }

        override fun onAudioRouteChanged(routing: Int) {
            _isSpeakerphoneEnabled.value = (routing == Constants.AUDIO_ROUTE_SPEAKERPHONE)
        }
    }

    fun setTokenRefreshHandler(handler: ((String) -> Unit)?) {
        onTokenRefreshRequested = handler
    }

    fun renewToken(newToken: String) {
        if (newToken.isBlank()) return
        try {
            rtcEngine?.renewToken(newToken)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to renew Agora token", e)
        }
    }

    fun initEngine(
        appId: String = BuildConfig.AGORA_APP_ID,
        channelProfile: Int = Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
    ): Boolean {
        val resolvedAppId = appId.trim()
            .takeIf { it.isNotBlank() && it != "MY_AGORA_APP_ID" }
            ?: BuildConfig.AGORA_APP_ID.trim().takeIf { it.isNotBlank() && it != "MY_AGORA_APP_ID" }
            ?: ""
        if (resolvedAppId.isBlank()) {
            _lastError.value = "معرف Agora (AGORA_APP_ID) غير مهيأ."
            Log.e(TAG, "Cannot initialize Agora RtcEngine: AGORA_APP_ID is blank")
            return false
        }
        if (rtcEngine != null) return true

        return try {
            val config = RtcEngineConfig().apply {
                mContext = appContext
                mAppId = resolvedAppId
                mEventHandler = eventHandler
                mChannelProfile = channelProfile
            }
            rtcEngine = RtcEngine.create(config).apply {
                enableAudio()
                enableAudioVolumeIndication(200, 3, true)
                setEnableSpeakerphone(true)
            }
            _isSpeakerphoneEnabled.value = true
            _lastError.value = null
            Log.i(TAG, "Agora RTC Engine initialized successfully")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to initialize Agora RTC Engine", e)
            _lastError.value = "Engine init failed: ${e.localizedMessage}"
            false
        }
    }

    fun enableVideo(appId: String = BuildConfig.AGORA_APP_ID): Boolean {
        if (rtcEngine == null && !initEngine(appId, Constants.CHANNEL_PROFILE_COMMUNICATION)) {
            return false
        }
        return try {
            rtcEngine?.setChannelProfile(Constants.CHANNEL_PROFILE_COMMUNICATION)
            rtcEngine?.enableVideo()
            rtcEngine?.setVideoEncoderConfiguration(
                VideoEncoderConfiguration(
                    VideoEncoderConfiguration.VD_640x360,
                    VideoEncoderConfiguration.FRAME_RATE.FRAME_RATE_FPS_15,
                    VideoEncoderConfiguration.STANDARD_BITRATE,
                    VideoEncoderConfiguration.ORIENTATION_MODE.ORIENTATION_MODE_ADAPTIVE
                )
            )
            isVideoModeActive = true
            _isLocalVideoEnabled.value = true
            _isLocalVideoMuted.value = false
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enable video", e)
            _lastError.value = "Failed to enable video: ${e.localizedMessage}"
            false
        }
    }

    fun setupLocalVideo(view: SurfaceView?) {
        setupLocalVideoView(view)
    }

    fun setupLocalVideo(view: TextureView?) {
        setupLocalVideoView(view)
    }

    private fun setupLocalVideoView(view: View?) {
        val engine = rtcEngine ?: return
        try {
            if (view == null) {
                engine.setupLocalVideo(VideoCanvas(null, VideoCanvas.RENDER_MODE_HIDDEN, 0))
            } else {
                engine.setupLocalVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, 0))
                if (_isLocalVideoEnabled.value) {
                    engine.startPreview()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to setup local video", e)
        }
    }

    fun setupRemoteVideo(uid: Int, view: SurfaceView?) {
        setupRemoteVideoView(uid, view)
    }

    fun setupRemoteVideo(uid: Int, view: TextureView?) {
        setupRemoteVideoView(uid, view)
    }

    private fun setupRemoteVideoView(uid: Int, view: View?) {
        val engine = rtcEngine ?: return
        if (uid <= 0) return
        try {
            val canvas = if (view == null) {
                VideoCanvas(null, VideoCanvas.RENDER_MODE_HIDDEN, uid)
            } else {
                VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, uid)
            }
            engine.setupRemoteVideo(canvas)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to setup remote video for uid=$uid", e)
        }
    }

    fun enableLocalVideo(enabled: Boolean) {
        _isLocalVideoEnabled.value = enabled
        _isLocalVideoMuted.value = !enabled
        try {
            rtcEngine?.enableLocalVideo(enabled)
            rtcEngine?.muteLocalVideoStream(!enabled)
            if (enabled) {
                rtcEngine?.startPreview()
            } else {
                rtcEngine?.stopPreview()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set enableLocalVideo($enabled)", e)
        }
    }

    fun muteLocalVideoStream(muted: Boolean) {
        _isLocalVideoMuted.value = muted
        _isLocalVideoEnabled.value = !muted
        try {
            rtcEngine?.muteLocalVideoStream(muted)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to muteLocalVideoStream($muted)", e)
        }
    }

    fun switchCamera(): Boolean {
        return try {
            val res = rtcEngine?.switchCamera() ?: -1
            if (res == 0) {
                _isFrontCamera.value = !_isFrontCamera.value
                true
            } else {
                Log.w(TAG, "switchCamera returned code=$res")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switchCamera", e)
            false
        }
    }

    /**
     * Join an Agora RTC channel. Requires a non-blank server-issued token.
     */
    fun joinChannel(
        channelId: String,
        token: String?,
        uid: Int = 0,
        isBroadcaster: Boolean = false,
        appId: String = BuildConfig.AGORA_APP_ID,
        enableVideoMode: Boolean = false
    ): Boolean {
        val cleanToken = token?.trim().orEmpty()
        if (cleanToken.isBlank()) {
            _lastError.value = "لا يمكن الانضمام للمكالمة بدون رمز تحقق آمن (Agora Token)."
            _isJoined.value = false
            Log.e(TAG, "Refused to join channel '$channelId' without a valid server token")
            return false
        }
        val cleanChannel = channelId.trim()
        if (cleanChannel.isBlank()) {
            _lastError.value = "معرف القناة غير صالح."
            return false
        }

        val targetProfile = if (enableVideoMode) {
            Constants.CHANNEL_PROFILE_COMMUNICATION
        } else {
            Constants.CHANNEL_PROFILE_LIVE_BROADCASTING
        }

        if (rtcEngine == null && !initEngine(appId, targetProfile)) {
            return false
        }

        return try {
            if (enableVideoMode) {
                if (!enableVideo(appId)) return false
            } else {
                isVideoModeActive = false
                rtcEngine?.setChannelProfile(Constants.CHANNEL_PROFILE_LIVE_BROADCASTING)
                rtcEngine?.disableVideo()
                _isLocalVideoEnabled.value = false
            }

            val options = ChannelMediaOptions().apply {
                clientRoleType = if (isBroadcaster || enableVideoMode) {
                    Constants.CLIENT_ROLE_BROADCASTER
                } else {
                    Constants.CLIENT_ROLE_AUDIENCE
                }
                channelProfile = targetProfile
                autoSubscribeAudio = true
                autoSubscribeVideo = enableVideoMode
                publishMicrophoneTrack = isBroadcaster || enableVideoMode
                publishCameraTrack = enableVideoMode
            }

            _isBroadcaster.value = isBroadcaster || enableVideoMode
            val shouldMuteMic = !(isBroadcaster || enableVideoMode)
            rtcEngine?.muteLocalAudioStream(shouldMuteMic)
            _isMuted.value = shouldMuteMic
            rtcEngine?.setEnableSpeakerphone(true)
            _isSpeakerphoneEnabled.value = true

            val res = rtcEngine?.joinChannel(cleanToken, cleanChannel, uid, options) ?: -1
            if (res == 0) {
                _currentChannel.value = cleanChannel
                _isJoined.value = true
                _lastError.value = null
                true
            } else {
                Log.e(TAG, "Join channel failed with code: $res")
                _lastError.value = "فشل الانضمام للقناة (رمز $res)"
                _isJoined.value = false
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception joining channel $cleanChannel", e)
            _lastError.value = e.localizedMessage
            _isJoined.value = false
            false
        }
    }

    fun leaveChannel(): Boolean {
        return try {
            if (isVideoModeActive) {
                rtcEngine?.stopPreview()
                rtcEngine?.setupLocalVideo(VideoCanvas(null, VideoCanvas.RENDER_MODE_HIDDEN, 0))
                _remoteVideoUid.value?.let { remoteUid ->
                    rtcEngine?.setupRemoteVideo(VideoCanvas(null, VideoCanvas.RENDER_MODE_HIDDEN, remoteUid))
                }
                rtcEngine?.disableVideo()
            }
            rtcEngine?.leaveChannel()
            resetCallStates()
            Log.i(TAG, "Left RTC channel successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Exception leaving channel", e)
            resetCallStates()
            false
        }
    }

    private fun resetCallStates() {
        isVideoModeActive = false
        _isJoined.value = false
        _currentChannel.value = null
        _remoteUsers.value = emptySet()
        _remoteVideoUid.value = null
        _isRemoteVideoEnabled.value = false
        _isLocalVideoEnabled.value = false
        _isLocalVideoMuted.value = false
        _isMuted.value = true
        _isFrontCamera.value = true
        _activeSpeakingUids.value = emptySet()
        _speakerVolumes.value = emptyMap()
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        try {
            rtcEngine?.muteLocalAudioStream(muted)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set mute: $muted", e)
        }
    }

    fun toggleMute(): Boolean {
        val nextMute = !_isMuted.value
        setMuted(nextMute)
        return nextMute
    }

    fun setEnableSpeakerphone(enabled: Boolean) {
        _isSpeakerphoneEnabled.value = enabled
        try {
            rtcEngine?.setEnableSpeakerphone(enabled)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set speakerphone: $enabled", e)
        }
    }

    fun toggleSpeakerphone(): Boolean {
        val nextSpeaker = !_isSpeakerphoneEnabled.value
        setEnableSpeakerphone(nextSpeaker)
        return nextSpeaker
    }

    fun setClientRole(isBroadcaster: Boolean) {
        _isBroadcaster.value = isBroadcaster
        try {
            val role = if (isBroadcaster) Constants.CLIENT_ROLE_BROADCASTER else Constants.CLIENT_ROLE_AUDIENCE
            rtcEngine?.setClientRole(role)
            if (!isBroadcaster) {
                setMuted(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set client role", e)
        }
    }

    fun destroy() {
        try {
            onTokenRefreshRequested = null
            leaveChannel()
            if (rtcEngine != null) {
                RtcEngine.destroy()
                rtcEngine = null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error destroying RtcEngine", e)
            rtcEngine = null
        }
    }

    companion object {
        private const val TAG = "VoiceRoomService"

        @Volatile
        private var instance: VoiceRoomService? = null

        fun getInstance(context: Context): VoiceRoomService {
            val safeContext = context.applicationContext ?: context
            return instance ?: synchronized(this) {
                instance ?: VoiceRoomService(safeContext).also { instance = it }
            }
        }
    }
}

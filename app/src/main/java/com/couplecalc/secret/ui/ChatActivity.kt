package com.couplecalc.secret.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.bumptech.glide.Glide
import com.couplecalc.secret.R
import com.couplecalc.secret.databinding.ActivityChatBinding
import com.couplecalc.secret.model.Message
import com.couplecalc.secret.prefs.Prefs
import com.couplecalc.secret.util.RoomIds
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.Timestamp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.ktx.storage
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID
import kotlin.math.max

@Suppress("DEPRECATION")
class ChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatBinding
    private var chatAdapter: ChatAdapter? = null
    private var registration: ListenerRegistration? = null
    private lateinit var roomId: String

    private var recorder: MediaRecorder? = null
    private var recordFile: File? = null
    private var recordStartedAt = 0L

    private var voicePlayer: MediaPlayer? = null
    private var playingVoiceUrl: String? = null

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) lifecycleScope.launch { sendMedia(uri, Message.TYPE_IMAGE) }
        }

    private val pickVideo =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) lifecycleScope.launch { sendMedia(uri, Message.TYPE_VIDEO) }
        }

    private val reqMic =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) Toast.makeText(this, R.string.voice_hold, Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val rawPair = Prefs.pairRaw(this)
        if (rawPair.isNullOrBlank()) {
            Toast.makeText(this, R.string.pair_title, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        roomId = RoomIds.roomIdFromKey(rawPair)

        binding.toolbar.inflateMenu(R.menu.menu_chat)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.setOnMenuItemClickListener { mi ->
            if (mi.itemId == R.id.action_profile) {
                startActivity(android.content.Intent(this, ProfileActivity::class.java))
                true
            } else {
                false
            }
        }

        val lm = LinearLayoutManager(this).apply {
            stackFromEnd = true
        }
        binding.recycler.layoutManager = lm

        binding.btnSend.setOnClickListener {
            val t = binding.etMessage.text?.toString()?.trim().orEmpty()
            if (t.isEmpty()) return@setOnClickListener
            lifecycleScope.launch { sendText(t) }
            binding.etMessage.text?.clear()
        }

        binding.btnAttach.setOnClickListener { v ->
            android.widget.PopupMenu(this, v).apply {
                menu.add(0, 1, 0, getString(R.string.attach_photo_item))
                menu.add(0, 2, 0, getString(R.string.attach_video_item))
                setOnMenuItemClickListener { mi ->
                    when (mi.itemId) {
                        1 -> pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                        2 -> pickVideo.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                        )
                        else -> return@setOnMenuItemClickListener false
                    }
                    true
                }
            }.show()
        }

        binding.btnMic.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (micGranted()) startRecording() else reqMic.launch(Manifest.permission.RECORD_AUDIO)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopRecordingAndSend()
                    true
                }
                else -> false
            }
        }

        binding.etMessage.doAfterTextChanged {
            val has = !it.isNullOrBlank()
            binding.btnSend.isEnabled = has
            binding.btnSend.alpha = if (has) 1f else 0.45f
        }

        lifecycleScope.launch {
            try {
                if (Firebase.auth.currentUser == null) {
                    Firebase.auth.signInAnonymously().await()
                }
                val uid = Firebase.auth.currentUser?.uid
                if (uid == null) {
                    toastFirebaseSetup(IllegalStateException("Нет пользователя Firebase"))
                    return@launch
                }
                chatAdapter = ChatAdapter(this@ChatActivity, uid)
                binding.recycler.adapter = chatAdapter
                listenMessages()
            } catch (e: Exception) {
                toastFirebaseSetup(e)
            }
        }
    }

    private fun toastFirebaseSetup(e: Exception) {
        Toast.makeText(
            this,
            getString(R.string.firebase_setup) + "\n" + e.message,
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun messagesCol() =
        Firebase.firestore.collection("rooms").document(roomId).collection("messages")

    private fun listenMessages() {
        registration =
            messagesCol().orderBy("ts").addSnapshotListener { snap, e ->
                if (e != null) {
                    Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                val list =
                    snap?.documents?.mapNotNull { d ->
                        val ts =
                            when (val v = d.get("ts")) {
                                is Timestamp -> v.toMillis()
                                is Long -> v
                                is Number -> v.toLong()
                                else -> 0L
                            }
                        Message(
                            id = d.id,
                            ts = ts,
                            senderId = d.getString("senderId").orEmpty(),
                            type = d.getString("type").orEmpty(),
                            text = d.getString("text"),
                            mediaUrl = d.getString("mediaUrl"),
                            durationMs = d.getLong("durationMs"),
                            edited = d.getBoolean("edited") == true,
                        )
                    }.orEmpty()
                chatAdapter?.submitList(list) {
                    chatAdapter?.let { a ->
                        val last = a.itemCount - 1
                        if (last >= 0) binding.recycler.scrollToPosition(last)
                    }
                }
            }
    }

    private suspend fun sendText(text: String) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        messagesCol().add(
            mapOf(
                "ts" to System.currentTimeMillis(),
                "senderId" to uid,
                "type" to Message.TYPE_TEXT,
                "text" to text,
                "mediaUrl" to null,
                "durationMs" to null,
                "edited" to false,
            ),
        ).await()
    }

    private suspend fun sendMedia(uri: Uri, type: String) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val mime = contentResolver.getType(uri).orEmpty()
        val ext =
            when {
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                mime.contains("video") -> "mp4"
                mime.contains("gif") -> "gif"
                else -> "jpg"
            }
        val path = "rooms/$roomId/uploads/${UUID.randomUUID()}.$ext"
        val ref = Firebase.storage.reference.child(path)
        ref.putFile(uri).await()
        val url = ref.downloadUrl.await().toString()

        messagesCol().add(
            mapOf(
                "ts" to System.currentTimeMillis(),
                "senderId" to uid,
                "type" to type,
                "text" to null,
                "mediaUrl" to url,
                "durationMs" to null,
                "edited" to false,
            ),
        ).await()
    }

    private suspend fun sendVoice(durationMs: Long, file: File) {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val path = "rooms/$roomId/uploads/${UUID.randomUUID()}.m4a"
        val ref = Firebase.storage.reference.child(path)
        ref.putFile(Uri.fromFile(file)).await()
        val url = ref.downloadUrl.await().toString()

        messagesCol().add(
            mapOf(
                "ts" to System.currentTimeMillis(),
                "senderId" to uid,
                "type" to Message.TYPE_VOICE,
                "text" to null,
                "mediaUrl" to url,
                "durationMs" to durationMs,
                "edited" to false,
            ),
        ).await()
    }

    private fun micGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startRecording() {
        if (recorder != null) return
        val f = File(cacheDir, "voice_${UUID.randomUUID()}.m4a")
        recordFile = f
        try {
            recorder =
                MediaRecorder().apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setOutputFile(f.absolutePath)
                    prepare()
                    start()
                }
            recordStartedAt = SystemClock.elapsedRealtime()
            Toast.makeText(this, getString(R.string.recording_voice), Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            recordFile = null
            Toast.makeText(this, getString(R.string.recording_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopRecordingAndSend() {
        val r = recorder ?: return
        val f = recordFile ?: return
        recorder = null
        recordFile = null
        val elapsed = SystemClock.elapsedRealtime() - recordStartedAt
        recordStartedAt = 0
        try {
            r.stop()
        } catch (_: Exception) { }
        r.release()

        lifecycleScope.launch {
            if (!f.exists() || f.length() < 200 || elapsed < 350) {
                f.delete()
                return@launch
            }
            try {
                sendVoice(max(500L, elapsed), f)
                f.delete()
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun isVoicePlaying(url: String): Boolean =
        playingVoiceUrl == url && voicePlayer?.isPlaying == true

    fun toggleVoicePlayback(url: String, @Suppress("UNUSED_PARAMETER") btn: ImageView) {
        if (url.isEmpty()) return
        if (playingVoiceUrl == url && voicePlayer?.isPlaying == true) {
            voicePlayer?.pause()
            playingVoiceUrl = null
            chatAdapter?.notifyDataSetChanged()
            return
        }

        voicePlayer?.release()
        voicePlayer =
            MediaPlayer().apply {
                setDataSource(url)
                prepareAsync()
                setOnPreparedListener { mp ->
                    mp.start()
                    playingVoiceUrl = url
                    chatAdapter?.notifyDataSetChanged()
                }
                setOnCompletionListener {
                    playingVoiceUrl = null
                    chatAdapter?.notifyDataSetChanged()
                }
            }
    }

    fun showImageFullscreen(url: String) {
        if (url.isEmpty()) return
        val iv = ImageView(this)
        iv.adjustViewBounds = true
        Glide.with(iv).load(url).into(iv)
        AlertDialog.Builder(this).setView(iv).setPositiveButton(android.R.string.ok, null).show()
    }

    fun showVideoFullscreen(url: String) {
        if (url.isEmpty()) return
        val pv = PlayerView(this)
        val player = ExoPlayer.Builder(this).build()
        pv.player = player
        player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
        player.prepare()
        player.play()
        MaterialAlertDialogBuilder(this).setView(pv).setOnDismissListener {
            player.release()
        }.show()
    }

    fun promptEditTextMessage(m: Message) {
        val input = EditText(this)
        input.setText(m.text.orEmpty())
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.edit_message)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val t = input.text?.toString()?.trim().orEmpty()
                if (t.isEmpty()) return@setPositiveButton
                lifecycleScope.launch {
                    try {
                        messagesCol().document(m.id).update(
                            mapOf(
                                "text" to t,
                                "edited" to true,
                            ),
                        ).await()
                    } catch (e: Exception) {
                        Toast.makeText(this@ChatActivity, e.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun confirmDeleteMessage(m: Message) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_message)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                lifecycleScope.launch {
                    try {
                        messagesCol().document(m.id).delete().await()
                    } catch (e: Exception) {
                        Toast.makeText(this@ChatActivity, e.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        registration?.remove()
        try {
            voicePlayer?.release()
        } catch (_: Exception) { }
        recorder?.release()
    }
}

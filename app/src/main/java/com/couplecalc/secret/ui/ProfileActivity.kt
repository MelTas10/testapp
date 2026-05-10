package com.couplecalc.secret.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.couplecalc.secret.R
import com.couplecalc.secret.databinding.ActivityProfileBinding
import com.couplecalc.secret.prefs.Prefs
import com.couplecalc.secret.util.RoomIds
import com.google.firebase.auth.ktx.auth
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import com.google.firebase.storage.ktx.storage
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding

    private val pickAvatar =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@registerForActivityResult
            Glide.with(binding.ivAvatar).load(uri).circleCrop().into(binding.ivAvatar)
            uploadAndSave(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.etName.setText(Prefs.displayName(this).orEmpty())
        loadAvatarPlaceholder()

        val raw = Prefs.pairRaw(this)
        if (!raw.isNullOrBlank()) {
            val uid = Firebase.auth.currentUser?.uid
            val roomId = RoomIds.roomIdFromKey(raw)
            if (uid != null) {
                lifecycleScope.launch {
                    try {
                        if (Firebase.auth.currentUser == null) Firebase.auth.signInAnonymously().await()
                        val doc =
                            Firebase.firestore.collection("rooms").document(roomId).collection(
                                "profiles",
                            ).document(uid).get().await()
                        val remoteName = doc.getString("name")
                        val remotePhoto = doc.getString("photoUrl")
                        if (!remoteName.isNullOrBlank()) {
                            binding.etName.setText(remoteName)
                            Prefs.setDisplayName(this@ProfileActivity, remoteName)
                        }
                        if (!remotePhoto.isNullOrBlank()) {
                            Prefs.setPhotoUrl(this@ProfileActivity, remotePhoto)
                            Glide.with(binding.ivAvatar).load(remotePhoto).circleCrop().into(binding.ivAvatar)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        binding.ivAvatar.setOnClickListener {
            pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        binding.btnSave.setOnClickListener {
            val name = binding.etName.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                binding.etName.error = getString(R.string.name)
                return@setOnClickListener
            }
            Prefs.setDisplayName(this, name)
            lifecycleScope.launch { saveFirestoreProfileOnly(name) }
        }
    }

    private fun loadAvatarPlaceholder() {
        val existing = Prefs.photoUrl(this)
        if (!existing.isNullOrBlank()) {
            Glide.with(binding.ivAvatar).load(existing).circleCrop().into(binding.ivAvatar)
        } else {
            binding.ivAvatar.setImageResource(R.drawable.filled_profile_photo)
        }
    }

    private suspend fun saveFirestoreProfileOnly(name: String) {
        val uid = Firebase.auth.currentUser?.uid
        val rawPair = Prefs.pairRaw(this@ProfileActivity)
        if (uid == null || rawPair.isNullOrBlank()) return
        try {
            if (Firebase.auth.currentUser == null) Firebase.auth.signInAnonymously().await()
            val roomId = RoomIds.roomIdFromKey(rawPair)
            val currentPhoto = Prefs.photoUrl(this@ProfileActivity).orEmpty()
            Firebase.firestore.collection("rooms").document(roomId).collection("profiles")
                .document(uid).set(mapOf("name" to name, "photoUrl" to currentPhoto)).await()
            Toast.makeText(this@ProfileActivity, R.string.save, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this@ProfileActivity, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun uploadAndSave(uri: android.net.Uri) {
        lifecycleScope.launch {
            val uid = Firebase.auth.currentUser?.uid
            val rawPair = Prefs.pairRaw(this@ProfileActivity)
            if (uid == null || rawPair.isNullOrBlank()) return@launch
            try {
                if (Firebase.auth.currentUser == null) Firebase.auth.signInAnonymously().await()
                val mime = contentResolver.getType(uri).orEmpty()
                val ext = if (mime.contains("png")) "png" else "jpg"
                val roomId = RoomIds.roomIdFromKey(rawPair)
                val path = "rooms/$roomId/avatars/${UUID.randomUUID()}.$ext"
                val ref = Firebase.storage.reference.child(path)
                ref.putFile(uri).await()
                val url = ref.downloadUrl.await().toString()
                Prefs.setPhotoUrl(this@ProfileActivity, url)

                val name = binding.etName.text?.toString()?.trim().orEmpty()
                if (name.isNotBlank()) Prefs.setDisplayName(this@ProfileActivity, name)

                Firebase.firestore.collection("rooms").document(roomId).collection("profiles")
                    .document(uid).set(
                        mapOf(
                            "name" to name.ifBlank { Prefs.displayName(this@ProfileActivity).orEmpty() },
                            "photoUrl" to url,
                        ),
                    ).await()

                Toast.makeText(this@ProfileActivity, R.string.save, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@ProfileActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
}

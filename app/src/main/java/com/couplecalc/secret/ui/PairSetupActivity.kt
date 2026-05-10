package com.couplecalc.secret.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.couplecalc.secret.databinding.ActivityPairSetupBinding
import com.couplecalc.secret.prefs.Prefs
import java.util.UUID

class PairSetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPairSetupBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPairSetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnGenerate.setOnClickListener {
            val a = UUID.randomUUID().toString().replace("-", "")
            val b = UUID.randomUUID().toString().replace("-", "")
            binding.etPairKey.setText((a + b).take(48))
        }
        binding.btnConnect.setOnClickListener {
            val key = binding.etPairKey.text?.toString()?.trim().orEmpty()
            if (key.length < 8) {
                binding.etPairKey.error = "Минимум 8 символов"
                return@setOnClickListener
            }
            Prefs.setPairRaw(this, key)
            startActivity(Intent(this, ChatActivity::class.java))
            finish()
        }
    }
}

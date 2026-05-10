package com.couplecalc.secret.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupMenu
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.couplecalc.secret.R
import com.couplecalc.secret.databinding.ItemMessageBinding
import com.couplecalc.secret.model.Message
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatAdapter(
    private val host: ChatActivity,
    private val myUid: String,
) : ListAdapter<Message, ChatAdapter.VH>(chatMessageDiff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val inf = LayoutInflater.from(parent.context)
        return VH(ItemMessageBinding.inflate(inf, parent, false))
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VH(private val binding: ItemMessageBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(m: Message) {
            val mine = m.senderId == myUid
            (binding.spacerStart.layoutParams as LinearLayout.LayoutParams).weight = if (mine) 0.22f else 0f
            (binding.spacerEnd.layoutParams as LinearLayout.LayoutParams).weight = if (mine) 0f else 0.22f
            binding.card.setCardBackgroundColor(
                ContextCompat.getColor(binding.root.context, if (mine) R.color.bubble_out else R.color.bubble_in),
            )

            binding.tvText.visibility = View.GONE
            binding.ivImage.visibility = View.GONE
            binding.videoContainer.visibility = View.GONE
            binding.voiceRow.visibility = View.GONE

            when (m.type) {
                Message.TYPE_TEXT -> {
                    binding.tvText.visibility = View.VISIBLE
                    val suffix = if (m.edited) binding.root.context.getString(R.string.edited_suffix) else ""
                    binding.tvText.text = (m.text.orEmpty()) + suffix
                }
                Message.TYPE_IMAGE -> {
                    binding.ivImage.visibility = View.VISIBLE
                    Glide.with(binding.ivImage).load(m.mediaUrl).transition(DrawableTransitionOptions.withCrossFade()).into(binding.ivImage)
                    binding.ivImage.setOnClickListener { host.showImageFullscreen(m.mediaUrl.orEmpty()) }
                }
                Message.TYPE_VIDEO -> {
                    binding.videoContainer.visibility = View.VISIBLE
                    Glide.with(binding.ivVideoThumb)
                        .load(m.mediaUrl)
                        .centerCrop()
                        .into(binding.ivVideoThumb)
                    binding.videoContainer.setOnClickListener { host.showVideoFullscreen(m.mediaUrl.orEmpty()) }
                }
                Message.TYPE_VOICE -> {
                    binding.voiceRow.visibility = View.VISIBLE
                    binding.tvVoiceDuration.text = formatDuration(m.durationMs ?: 0)
                    val url = m.mediaUrl.orEmpty()
                    val playing = host.isVoicePlaying(url)
                    binding.btnPlayVoice.setImageResource(if (playing) R.drawable.ic_action_pause else R.drawable.ic_action_play)
                    binding.btnPlayVoice.setOnClickListener {
                        host.toggleVoicePlayback(url, binding.btnPlayVoice)
                    }
                }
            }

            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            binding.tvMeta.text = fmt.format(Date(m.ts))

            binding.card.setOnLongClickListener {
                if (!mine) return@setOnLongClickListener false
                PopupMenu(it.context, it).apply {
                    if (m.type == Message.TYPE_TEXT) {
                        menu.add(0, 1, 0, R.string.edit_message)
                    }
                    menu.add(0, 2, 0, R.string.delete_message)
                    setOnMenuItemClickListener { mi ->
                        when (mi.itemId) {
                            1 -> host.promptEditTextMessage(m)
                            2 -> host.confirmDeleteMessage(m)
                            else -> return@setOnMenuItemClickListener false
                        }
                        true
                    }
                }.show()
                true
            }
        }

        private fun formatDuration(ms: Long): String {
            val s = (ms / 1000).coerceAtLeast(1)
            val mm = s / 60
            val ss = s % 60
            return String.format(Locale.getDefault(), "%d:%02d", mm, ss)
        }
    }

}

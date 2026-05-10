package com.couplecalc.secret.ui

import androidx.recyclerview.widget.DiffUtil
import com.couplecalc.secret.model.Message

val chatMessageDiff: DiffUtil.ItemCallback<Message> = object : DiffUtil.ItemCallback<Message>() {
    override fun areItemsTheSame(a: Message, b: Message) = a.id == b.id
    override fun areContentsTheSame(a: Message, b: Message) = a == b
}

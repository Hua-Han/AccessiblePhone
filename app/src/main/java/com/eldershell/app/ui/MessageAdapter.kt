package com.eldershell.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.eldershell.app.R
import com.eldershell.core.domain.MessageEntry

class MessageAdapter(
    private val onSpeak: (MessageEntry) -> Unit,
    private val onDelete: (MessageEntry) -> Unit,
) : RecyclerView.Adapter<MessageAdapter.VH>() {

    private val items = mutableListOf<MessageEntry>()

    fun submit(list: List<MessageEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val sender: TextView = view.findViewById(R.id.msg_sender)
        val text: TextView = view.findViewById(R.id.msg_text)
        val speak: Button = view.findViewById(R.id.msg_speak)
        val delete: Button = view.findViewById(R.id.msg_delete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        holder.sender.text = m.sender.ifBlank { "消息" }
        holder.text.text = if (m.hasContent) m.text ?: "" else "有一条新消息"
        holder.speak.setOnClickListener { onSpeak(m) }
        holder.delete.setOnClickListener { onDelete(m) }
    }

    override fun getItemCount(): Int = items.size
}

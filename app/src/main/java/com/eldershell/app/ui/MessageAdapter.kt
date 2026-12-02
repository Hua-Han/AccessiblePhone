package com.eldershell.app.ui

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.eldershell.app.R
import com.eldershell.core.domain.MessageEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
        val avatar: TextView = view.findViewById(R.id.msg_avatar)
        val sender: TextView = view.findViewById(R.id.msg_sender)
        val time: TextView = view.findViewById(R.id.msg_time)
        val text: TextView = view.findViewById(R.id.msg_text)
        val unreadDot: TextView = view.findViewById(R.id.msg_unread_dot)
        val speak: Button = view.findViewById(R.id.msg_speak)
        val delete: Button = view.findViewById(R.id.msg_delete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        val ctx = holder.itemView.context

        val senderName = m.sender.ifBlank { "消息" }
        holder.sender.text = senderName
        holder.avatar.text = senderName.trim().firstOrNull()?.toString() ?: "消"
        holder.avatar.backgroundTintList = ColorStateList.valueOf(avatarColor(position))
        holder.time.text = formatTime(m.ts)
        holder.text.text = if (m.hasContent) m.text ?: "" else "有一条新消息"

        val ink = ContextCompat.getColor(ctx, R.color.ink)
        val inkSoft = ContextCompat.getColor(ctx, R.color.ink_soft_v2)
        if (m.read) {
            holder.sender.setTextColor(inkSoft)
            holder.sender.setTypeface(null, Typeface.NORMAL)
            holder.text.setTextColor(inkSoft)
            holder.unreadDot.visibility = View.GONE
        } else {
            holder.sender.setTextColor(ink)
            holder.sender.setTypeface(null, Typeface.BOLD)
            holder.text.setTextColor(ink)
            holder.unreadDot.visibility = View.VISIBLE
        }

        holder.speak.setOnClickListener { onSpeak(m) }
        holder.delete.setOnClickListener { onDelete(m) }
    }

    override fun getItemCount(): Int = items.size

    private fun avatarColor(index: Int): Int {
        val palette = intArrayOf(
            0xFF2E5BFF.toInt(), // 蓝
            0xFF17B26A.toInt(), // 绿
            0xFF7A5CFF.toInt(), // 紫
            0xFFE8A23B.toInt(), // 橙
            0xFFE03C41.toInt(), // 红
            0xFF12A5A5.toInt(), // 青
        )
        return palette[index % palette.size]
    }

    private fun formatTime(ts: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = ts }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
        } else {
            SimpleDateFormat("M月d日", Locale.CHINA).format(Date(ts))
        }
    }
}

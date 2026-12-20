package com.ricedoctor.ai.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.ricedoctor.ai.R
import com.ricedoctor.ai.databinding.ItemEntryBinding
import java.io.File

data class Entry(val title: String,val subtitle: String,val detail: String,val photo: String?=null,val action: () -> Unit)
class EntryAdapter(private val entries: List<Entry>) : RecyclerView.Adapter<EntryAdapter.Holder>() {
    class Holder(val binding: ItemEntryBinding):RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Holder(ItemEntryBinding.inflate(LayoutInflater.from(parent.context),parent,false))
    override fun getItemCount()=entries.size
    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item=entries[position]
        holder.binding.apply {
            title.text=item.title; subtitle.text=item.subtitle; detail.text=item.detail
            val source= item.photo?.let { if(it.startsWith("file:///android_asset/")) it else File(it) } ?: R.drawable.ic_leaf
            photo.load(source) { crossfade(true); error(R.drawable.ic_leaf) }
            root.setOnClickListener { item.action() }
        }
    }
}

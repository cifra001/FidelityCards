package com.fidelity.cards.ui.main

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.fidelity.cards.data.model.FidelityCard
import com.fidelity.cards.databinding.ItemCardBinding
import java.io.File

class CardAdapter(
    private val onClick: (FidelityCard) -> Unit,
    private val onLongClick: (FidelityCard) -> Unit
) : ListAdapter<FidelityCard, CardAdapter.VH>(Diff()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun onBindViewHolder(holder: VH, position: Int) =
        holder.bind(getItem(position))

    inner class VH(private val b: ItemCardBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(card: FidelityCard) {
            b.tvTitle.text = card.title

            Glide.with(b.root.context)
                .load(File(card.frontImagePath))
                .placeholder(android.R.drawable.ic_menu_gallery)
                .centerCrop()
                .into(b.ivFront)

            // Show golden star if card is favorite
            b.ivFavStar.visibility = if (card.isFavorite) View.VISIBLE else View.GONE

            b.root.setOnClickListener     { onClick(card) }
            b.root.setOnLongClickListener { onLongClick(card); true }
        }
    }

    class Diff : DiffUtil.ItemCallback<FidelityCard>() {
        override fun areItemsTheSame(a: FidelityCard, b: FidelityCard) = a.id == b.id
        override fun areContentsTheSame(a: FidelityCard, b: FidelityCard) = a == b
    }
}

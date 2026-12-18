package com.fidelity.cards.ui.detail

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.fidelity.cards.databinding.ActivityCardDetailBinding
import com.fidelity.cards.ui.main.MainViewModel
import com.fidelity.cards.utils.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class CardDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCardDetailBinding
    private val vm: MainViewModel by viewModels()

    companion object {
        const val EXTRA_CARD_ID = "extra_card_id"
    }

    override fun attachBaseContext(base: android.content.Context) =
        super.attachBaseContext(LocaleHelper.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCardDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val cardId = intent.getLongExtra(EXTRA_CARD_ID, -1L)
        if (cardId == -1L) { finish(); return }

        binding.btnBack.setOnClickListener { finish() }

        vm.allCards.observe(this) { cards ->
            val card = cards.find { it.id == cardId } ?: return@observe
            binding.tvTitle.text = card.title
            Glide.with(this)
                .load(File(card.backImagePath))
                .placeholder(android.R.drawable.ic_menu_gallery)
                .fitCenter()
                .into(binding.ivBack)
        }
    }
}

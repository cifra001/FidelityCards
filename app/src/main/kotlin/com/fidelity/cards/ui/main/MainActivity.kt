package com.fidelity.cards.ui.main

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.GravityCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.fidelity.cards.R
import com.fidelity.cards.data.model.FidelityCard
import com.android.billingclient.api.ProductDetails
import com.fidelity.cards.BuildConfig
import com.fidelity.cards.billing.CoffeeBilling
import com.fidelity.cards.databinding.ActivityMainBinding
import com.fidelity.cards.ui.add.AddCardActivity
import com.fidelity.cards.ui.detail.CardDetailActivity
import com.fidelity.cards.utils.AppConstants
import com.fidelity.cards.utils.AppPreferences
import com.fidelity.cards.utils.CompanyExchangeUtils
import com.fidelity.cards.utils.CsvUtils
import com.fidelity.cards.utils.ImageUtils
import com.fidelity.cards.utils.ImportMode
import com.fidelity.cards.utils.ImportPlanner
import com.fidelity.cards.utils.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val vm: MainViewModel by viewModels()
    private lateinit var adapter: CardAdapter

    private var billing: CoffeeBilling? = null

    private var searchVisible = false
    private var currentSearchQuery = ""
    private var fullCardList: List<FidelityCard> = emptyList()

    // ── Launchers ──────────────────────────────────────────────────────────

    private val addCardLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { }

    private val exportCsvLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { doExportCsv(it) } }

    private val importCsvLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { doImportCsv(it) } }

    private val importCompaniesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { doImportCompanies(it) } }

    // ── Lifecycle ──────────────────────────────────────────────────────────

    override fun attachBaseContext(base: android.content.Context) =
        super.attachBaseContext(LocaleHelper.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupGrid()
        setupFab()
        setupDrawer()
        setupSearch()
        observeData()

        vm.importCompaniesIfNeeded(applicationContext)
        setupCoffeeBanner()
        setupBackNavigation()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val spans = if (newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) 4 else 2
        (binding.rvCards.layoutManager as? GridLayoutManager)?.spanCount = spans
    }

    // ── Toolbar ────────────────────────────────────────────────────────────

    private fun setupToolbar() {
        binding.btnMenu.setOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }
        binding.btnFavorites.setOnClickListener { toggleFavorites() }
        binding.btnSearch.setOnClickListener   { toggleSearch() }
    }

    // ── Grid ───────────────────────────────────────────────────────────────

    private fun setupGrid() {
        adapter = CardAdapter(
            onClick     = { card -> openDetail(card) },
            onLongClick = { card -> showContextMenu(card) }
        )
        val spans = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 4 else 2
        binding.rvCards.layoutManager = GridLayoutManager(this, spans)
        binding.rvCards.adapter = adapter
    }

    private fun setupFab() {
        binding.fabAdd.setOnClickListener { showAddDialog() }
    }

    // ── Drawer ─────────────────────────────────────────────────────────────

    private fun setupDrawer() {
        binding.navView.setNavigationItemSelectedListener { item ->
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            when (item.itemId) {
                R.id.nav_options          -> showOptionsDialog()
                R.id.nav_language         -> showLanguageDialog()
                R.id.nav_backup_restore   -> showBackupRestoreDialog()
                R.id.nav_import_companies -> importCompaniesLauncher.launch(arrayOf("application/json", "*/*"))
                R.id.nav_manual           -> showManualDialog()
                R.id.nav_feedback         -> openFeedbackForm()
                R.id.nav_coffee           -> showCoffeeDialog()
                R.id.nav_about            -> showAboutDialog()
            }
            true
        }
    }

    // ── Observe data ───────────────────────────────────────────────────────

    private fun observeData() {
        // Restore persisted favorites state
        val savedFav = AppPreferences.isShowFavorites(this)
        if (savedFav) vm.setShowFavorites(true)

        vm.showFavorites.observe(this) { showFav ->
            AppPreferences.setShowFavorites(this, showFav)
            vm.allCards.removeObservers(this)
            vm.favoriteCards.removeObservers(this)
            val src = if (showFav) vm.favoriteCards else vm.allCards
            src.observe(this) { list ->
                fullCardList = list
                applySearch()
            }
            binding.btnFavorites.setImageResource(
                if (showFav) R.drawable.ic_star_filled else R.drawable.ic_star_outline
            )
        }
    }

    // ── Favorites ──────────────────────────────────────────────────────────

    private fun toggleFavorites() {
        vm.toggleFavorites()
    }

    // ── Search ─────────────────────────────────────────────────────────────

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                currentSearchQuery = s.toString().trim()
                applySearch()
                updateSearchUi()
            }
        })
        binding.btnClearSearch.setOnClickListener {
            binding.etSearch.setText("")
        }
    }

    private fun toggleSearch() {
        searchVisible = !searchVisible
        if (searchVisible) {
            binding.searchInputLayout.visibility = View.VISIBLE
            binding.etSearch.requestFocus()
            showKeyboard(binding.etSearch)
        } else {
            binding.searchInputLayout.visibility = View.GONE
            binding.etSearch.setText("")
            currentSearchQuery = ""
            applySearch()
            // Reset lens icon to white, hide trash
            binding.btnSearch.setColorFilter(android.graphics.Color.WHITE)
            binding.btnClearSearch.visibility = View.GONE
            hideKeyboard()
        }
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val focus = currentFocus ?: binding.root
        imm.hideSoftInputFromWindow(focus.windowToken, 0)
    }

    private fun updateSearchUi() {
        val hasQuery = currentSearchQuery.isNotEmpty()
        val tint = if (hasQuery)
            ContextCompat.getColor(this, R.color.search_active)
        else
            android.graphics.Color.WHITE
        binding.btnSearch.setColorFilter(tint)
        binding.btnClearSearch.visibility = if (hasQuery) View.VISIBLE else View.GONE
    }

    private fun applySearch() {
        val filtered = if (currentSearchQuery.isEmpty()) fullCardList
        else fullCardList.filter { it.title.contains(currentSearchQuery, ignoreCase = true) }
        adapter.submitList(filtered)
    }

    // ── Add dialog ─────────────────────────────────────────────────────────

    private fun showAddDialog() {
        // If "show preset companies" is OFF → go straight to new card
        if (!AppPreferences.isShowPresetCompanies(this)) {
            addCardLauncher.launch(Intent(this, AddCardActivity::class.java))
            return
        }

        lifecycleScope.launch {
            val companies = withContext(Dispatchers.IO) { vm.getCompaniesSorted() }
            showCompanyPickerDialog(companies)
        }
    }

    /**
     * Unified company picker dialog — always uses the custom layout with:
     * - Search bar (visible when companies exist)
     * - ListView showing "Nuova Card" + all companies, always scrollable with visible scrollbar
     * - When > 10 items: fixed height so 9 items show (Nuova Card + 8), scrollbar always visible
     */
    private fun showCompanyPickerDialog(
        companies: List<com.fidelity.cards.data.model.PresetCompany>
    ) {
        val allLabels = mutableListOf(getString(R.string.new_card))
        allLabels.addAll(companies.map { it.title })
        var filteredLabels = allLabels.toMutableList()

        val dialogView = layoutInflater.inflate(R.layout.dialog_add_card, null)
        val lvCompanies   = dialogView.findViewById<android.widget.ListView>(R.id.lvCompanies)
        val etSearch      = dialogView.findViewById<android.widget.EditText>(R.id.etCompanySearch)
        val btnClear      = dialogView.findViewById<android.widget.ImageButton>(R.id.btnClearCompanySearch)
        val searchContainer = dialogView.findViewById<android.view.View>(R.id.searchContainer)

        // Only show search bar if there are preset companies
        searchContainer.visibility = if (companies.isNotEmpty()) android.view.View.VISIBLE
                                     else android.view.View.GONE

        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filteredLabels)
        lvCompanies.adapter = adapter

        // Height: show "Nuova Card" + first 8 companies (9 rows × ~52dp)
        val rowHeightPx = (52 * resources.displayMetrics.density).toInt()
        val visibleRows = minOf(9, allLabels.size)
        val listHeightPx = rowHeightPx * visibleRows
        lvCompanies.layoutParams = lvCompanies.layoutParams.also {
            it.height = listHeightPx
        }

        // Search filtering
        etSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val query = s.toString().trim().lowercase()
                filteredLabels.clear()
                if (query.isEmpty()) {
                    filteredLabels.addAll(allLabels)
                } else {
                    // Always keep "Nuova Card" at top, then filter companies
                    filteredLabels.add(allLabels[0])
                    filteredLabels.addAll(allLabels.drop(1).filter { it.lowercase().contains(query) })
                }
                adapter.notifyDataSetChanged()
                btnClear.visibility = if (query.isNotEmpty()) android.view.View.VISIBLE
                                      else android.view.View.GONE
            }
        })

        btnClear.setOnClickListener { etSearch.setText("") }

        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.select_company))
            .setView(dialogView)
            .setNegativeButton(R.string.cancel, null)
            .create()

        lvCompanies.setOnItemClickListener { _, _, position, _ ->
            dialog.dismiss()
            val selectedLabel = filteredLabels[position]
            // Map back to original index
            val originalIdx = allLabels.indexOf(selectedLabel)
            launchAddCard(originalIdx, companies)
        }

        dialog.show()
    }

    private fun launchAddCard(which: Int, companies: List<com.fidelity.cards.data.model.PresetCompany>) {
        val intent = Intent(this, AddCardActivity::class.java)
        if (which > 0) {
            val co = companies[which - 1]
            intent.putExtra(AddCardActivity.EXTRA_COMPANY_ID,    co.id)
            intent.putExtra(AddCardActivity.EXTRA_COMPANY_TITLE, co.title)
            intent.putExtra(AddCardActivity.EXTRA_COMPANY_FRONT, co.frontImagePath)
        }
        addCardLauncher.launch(intent)
    }

    // ── Detail ─────────────────────────────────────────────────────────────

    private fun openDetail(card: FidelityCard) {
        startActivity(Intent(this, CardDetailActivity::class.java)
            .putExtra(CardDetailActivity.EXTRA_CARD_ID, card.id))
    }

    // ── Options ────────────────────────────────────────────────────────────

    private fun showOptionsDialog() {
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }

        fun makeCheck(label: String, checked: Boolean) =
            android.widget.CheckBox(this).apply {
                text = label; isChecked = checked; textSize = 15f; setPadding(0, 8, 0, 4)
            }
        fun makeHelp(txt: String) =
            android.widget.TextView(this).apply {
                text = txt; textSize = 12f
                setTextColor(0xFF757575.toInt()); setPadding(8, 0, 8, 16)
            }

        val cbBackFull    = makeCheck(getString(R.string.opt_back_full_label),
                                      AppPreferences.isBackFullMode(this))
        val tvBackHelp    = makeHelp(getString(R.string.opt_back_full_help))

        val cbSepGallery  = makeCheck(getString(R.string.opt_separate_gallery_label),
                                      AppPreferences.isSeparateGallery(this))
        val tvSepHelp     = makeHelp(getString(R.string.opt_separate_gallery_help))

        val cbPresets     = makeCheck(getString(R.string.opt_show_presets_label),
                                      AppPreferences.isShowPresetCompanies(this))
        val tvPresetsHelp = makeHelp(getString(R.string.opt_show_presets_help))

        container.addView(cbBackFull);    container.addView(tvBackHelp)
        container.addView(cbSepGallery);  container.addView(tvSepHelp)
        container.addView(cbPresets);     container.addView(tvPresetsHelp)

        AlertDialog.Builder(this)
            .setTitle(R.string.nav_options)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                AppPreferences.setBackFullMode(this,       cbBackFull.isChecked)
                AppPreferences.setSeparateGallery(this,    cbSepGallery.isChecked)
                AppPreferences.setShowPresetCompanies(this, cbPresets.isChecked)
                Toast.makeText(this, R.string.options_saved, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ── Backup & Restore ───────────────────────────────────────────────────

    private fun showBackupRestoreDialog() {
        val items = arrayOf(
            getString(R.string.export_csv),
            getString(R.string.import_csv)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.nav_backup_restore)
            .setItems(items) { _, i ->
                when (i) {
                    0 -> exportCsvLauncher.launch("fidelity_export.csv")
                    1 -> importCsvLauncher.launch(arrayOf("text/csv", "*/*"))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ── Manual ─────────────────────────────────────────────────────────────

    private fun showManualDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_manual, null)

        // Version label
        val ver = BuildConfig.VERSION_NAME
        dialogView.findViewById<android.widget.TextView>(R.id.tvManualVersion)
            .text = "${getString(R.string.nav_manual)} • v$ver"

        data class Section(val icon: String, val titleKey: Int, val bodyKey: Int, val viewId: Int)
        val sections = listOf(
            Section("🃏", R.string.manual_sec_add_title,      R.string.manual_sec_add_body,      R.id.secAdd),
            Section("📷", R.string.manual_sec_back_title,     R.string.manual_sec_back_body,     R.id.secBack),
            Section("⭐", R.string.manual_sec_fav_title,      R.string.manual_sec_fav_body,      R.id.secFav),
            Section("🔍", R.string.manual_sec_search_title,   R.string.manual_sec_search_body,   R.id.secSearch),
            Section("💾", R.string.manual_sec_backup_title,   R.string.manual_sec_backup_body,   R.id.secBackup),
            Section("🏢", R.string.manual_sec_company_title,  R.string.manual_sec_company_body,  R.id.secCompanies),
            Section("⚙️", R.string.manual_sec_options_title,  R.string.manual_sec_options_body,  R.id.secOptions),
            Section("☕", R.string.manual_sec_support_title,  R.string.manual_sec_support_body,  R.id.secSupport),
        )

        for (sec in sections) {
            val view = dialogView.findViewById<android.view.View>(sec.viewId)
            view.findViewById<android.widget.TextView>(R.id.tvSectionIcon).text  = sec.icon
            view.findViewById<android.widget.TextView>(R.id.tvSectionTitle).text = getString(sec.titleKey)
            view.findViewById<android.widget.TextView>(R.id.tvSectionBody).text  = getString(sec.bodyKey)
        }

        AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    // ── Coffee ─────────────────────────────────────────────────────────────

    /** Created on first use: the Google Play connection is only needed here. */
    private fun coffeeBilling(): CoffeeBilling =
        billing ?: CoffeeBilling(applicationContext, AppConstants.COFFEE_PRODUCT_IDS).also {
            it.onEvent = ::onBillingEvent
            billing = it
        }

    private fun showCoffeeDialog() {
        val loading = AlertDialog.Builder(this)
            .setTitle(R.string.nav_coffee)
            .setMessage(R.string.coffee_loading)
            .setNegativeButton(R.string.cancel, null)
            .show()

        fun unavailable() {
            if (loading.isShowing) loading.dismiss()
            Toast.makeText(this, R.string.coffee_unavailable, Toast.LENGTH_LONG).show()
        }

        val b = coffeeBilling()
        b.connect(
            onUnavailable = { unavailable() },
            onReady = {
                b.queryProducts { products ->
                    // The user may have cancelled, or left the screen, while waiting
                    if (!loading.isShowing || isFinishing || isDestroyed) return@queryProducts
                    loading.dismiss()
                    if (products.isEmpty()) unavailable() else showCoffeeChoices(products)
                }
            }
        )
    }

    private fun showCoffeeChoices(products: List<ProductDetails>) {
        @Suppress("DEPRECATION")
        val labels = products.map { p ->
            "${p.name}  ·  ${p.oneTimePurchaseOfferDetails?.formattedPrice.orEmpty()}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.coffee_choose)
            .setItems(labels) { _, which -> coffeeBilling().buy(this, products[which]) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun onBillingEvent(event: CoffeeBilling.Event) {
        val message = when (event) {
            CoffeeBilling.Event.THANK_YOU -> R.string.coffee_thanks
            CoffeeBilling.Event.PENDING   -> R.string.coffee_pending
            CoffeeBilling.Event.FAILED    -> R.string.coffee_failed
            CoffeeBilling.Event.CANCELLED -> return
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        billing?.release()
        billing = null
        super.onDestroy()
    }

    // ── Feedback ───────────────────────────────────────────────────────────

    private fun openFeedbackForm() {
        if (!AppConstants.isFeedbackConfigured()) {
            Toast.makeText(this, R.string.link_not_configured, Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConstants.FEEDBACK_URL)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.browser_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    // ── Language ───────────────────────────────────────────────────────────

    private fun showLanguageDialog() {
        val names = arrayOf("Italiano", "English", "Deutsch", "Français", "Español", "中文", "العربية")
        val codes = arrayOf("it", "en", "de", "fr", "es", "zh", "ar")
        AlertDialog.Builder(this)
            .setTitle(R.string.language)
            .setItems(names) { _, i -> LocaleHelper.setLanguage(this, codes[i]); recreate() }
            .show()
    }

    private fun showAboutDialog() {
        val ver = BuildConfig.VERSION_NAME
        AlertDialog.Builder(this)
            .setTitle(R.string.about)
            .setMessage("${getString(R.string.app_name)}\n${getString(R.string.version)}: $ver")
            .setPositiveButton(R.string.ok, null).show()
    }

    // ── Context menu ───────────────────────────────────────────────────────

    private fun showContextMenu(card: FidelityCard) {
        val items = arrayOf(
            getString(R.string.edit_title),
            getString(R.string.change_back),
            getString(R.string.share_card),
            if (card.isFavorite) getString(R.string.remove_fav) else getString(R.string.add_fav),
            getString(R.string.delete_card)
        )
        AlertDialog.Builder(this)
            .setTitle(card.title)
            .setItems(items) { _, i ->
                when (i) {
                    0 -> editTitleDialog(card)
                    1 -> changeBackImage(card)
                    2 -> shareCard(card)
                    3 -> vm.updateFavorite(card.id, !card.isFavorite)
                    4 -> confirmDelete(card)
                }
            }.show()
    }

    private fun editTitleDialog(card: FidelityCard) {
        val et = EditText(this).apply { setText(card.title); setPadding(48, 24, 48, 24) }
        AlertDialog.Builder(this)
            .setTitle(R.string.edit_title).setView(et)
            .setPositiveButton(R.string.save) { _, _ ->
                val t = et.text.toString().trim()
                if (t.isNotEmpty()) vm.updateTitle(card.id, t)
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun changeBackImage(card: FidelityCard) {
        AlertDialog.Builder(this)
            .setTitle(R.string.change_back)
            .setItems(arrayOf(getString(R.string.from_camera), getString(R.string.from_gallery))) { _, i ->
                addCardLauncher.launch(
                    Intent(this, AddCardActivity::class.java).apply {
                        putExtra(AddCardActivity.EXTRA_UPDATE_ID, card.id)
                        putExtra(AddCardActivity.EXTRA_UPDATE_SOURCE, i)
                    }
                )
            }.show()
    }

    private fun shareCard(card: FidelityCard) {
        val file = File(card.backImagePath)
        if (!file.exists()) { Toast.makeText(this, R.string.file_not_found, Toast.LENGTH_SHORT).show(); return }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        startActivity(Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, card.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, getString(R.string.share_card)
        ))
    }

    private fun confirmDelete(card: FidelityCard) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_card)
            .setMessage(getString(R.string.confirm_delete, card.title))
            .setPositiveButton(R.string.delete) { _, _ ->
                vm.deleteCard(card)
                deleteCardFiles(card)
                Toast.makeText(this, R.string.card_deleted, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    // ── CSV ────────────────────────────────────────────────────────────────

    /** Removes the image files of a deleted card, except the shared company logo. */
    private fun deleteCardFiles(card: FidelityCard) {
        if (!ImageUtils.isCompanyImage(this, card.frontImagePath)) {
            ImageUtils.delete(card.frontImagePath)
        }
        ImageUtils.delete(card.backImagePath)
    }

    private fun doExportCsv(uri: android.net.Uri) {
        lifecycleScope.launch {
            // Read from the database, not from the LiveData: the LiveData holds no
            // (or stale) data while the "favorites only" filter is active.
            val cards = vm.getAllCardsList()
            val ok = withContext(Dispatchers.IO) { CsvUtils.export(this@MainActivity, cards, uri) }
            Toast.makeText(this@MainActivity,
                if (ok) R.string.export_ok else R.string.export_err, Toast.LENGTH_SHORT).show()
        }
    }

    private fun doImportCsv(uri: android.net.Uri) {
        lifecycleScope.launch {
            val imgDir   = File(filesDir, "images")
            val incoming = withContext(Dispatchers.IO) { CsvUtils.import(this@MainActivity, uri, imgDir) }
            if (incoming.isNullOrEmpty()) {
                Toast.makeText(this@MainActivity, R.string.import_err, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val existing = vm.getAllCardsList()
            if (existing.isEmpty()) {
                // Nothing to clash with: import straight away
                finishImport(existing, incoming, ImportMode.KEEP_ALL)
            } else {
                showImportModeDialog(existing, incoming)
            }
        }
    }

    /** Asks what to do with the cards already stored when the file is imported. */
    private fun showImportModeDialog(existing: List<FidelityCard>, incoming: List<FidelityCard>) {
        val newCards = incoming.size - ImportPlanner.countDuplicates(existing, incoming)
        val labels = arrayOf(
            getString(R.string.import_mode_replace_all, existing.size),
            getString(R.string.import_mode_add_new, newCards),
            getString(R.string.import_mode_keep_all)
        )
        val modes = arrayOf(ImportMode.REPLACE_ALL, ImportMode.ADD_ONLY_NEW, ImportMode.KEEP_ALL)
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.import_mode_title, incoming.size))
            .setItems(labels) { _, which -> finishImport(existing, incoming, modes[which]) }
            .setNegativeButton(R.string.cancel) { _, _ -> discardImported(incoming) }
            .setOnCancelListener { discardImported(incoming) }
            .show()
    }

    private fun finishImport(existing: List<FidelityCard>, incoming: List<FidelityCard>, mode: ImportMode) {
        lifecycleScope.launch {
            val plan = ImportPlanner.plan(existing, incoming, mode)
            vm.applyImport(plan.toDelete, plan.toInsert)
            withContext(Dispatchers.IO) {
                plan.toDelete.forEach { deleteCardFiles(it) }
                // Imported cards that were not added: remove the files decoded from the CSV
                plan.toDiscard.forEach {
                    ImageUtils.delete(it.frontImagePath)
                    ImageUtils.delete(it.backImagePath)
                }
            }
            val message = if (plan.toInsert.isEmpty() && plan.toDelete.isEmpty())
                R.string.import_nothing_new else R.string.import_ok
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }
    }

    /** Import cancelled: remove the image files that were already decoded from the CSV. */
    private fun discardImported(incoming: List<FidelityCard>) {
        lifecycleScope.launch(Dispatchers.IO) {
            incoming.forEach {
                ImageUtils.delete(it.frontImagePath)
                ImageUtils.delete(it.backImagePath)
            }
        }
    }

    private fun doImportCompanies(uri: android.net.Uri) {
        lifecycleScope.launch {
            val imported = withContext(Dispatchers.IO) {
                CompanyExchangeUtils.parseFromUri(this@MainActivity, uri)
            }
            if (imported.isEmpty()) {
                Toast.makeText(this@MainActivity, R.string.companies_import_empty, Toast.LENGTH_LONG).show()
                return@launch
            }
            val existing = withContext(Dispatchers.IO) {
                vm.getCompaniesSorted().map { it.title.lowercase() }.toMutableSet()
            }
            var count = 0
            for (c in imported) {
                if (existing.add(c.title.lowercase())) {
                    vm.insertCompany(com.fidelity.cards.data.model.PresetCompany(
                        title = c.title, frontImagePath = c.frontImagePath, isActive = c.isActive))
                    count++
                } else {
                    // Duplicate: drop the logo file that was just written, nobody uses it
                    ImageUtils.delete(c.frontImagePath)
                }
            }
            val msg = if (count > 0)
                getString(R.string.companies_import_ok_count, count)
            else getString(R.string.companies_import_already_present)
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    // ── Coffee banner ──────────────────────────────────────────────────────

    private fun setupCoffeeBanner() {
        val tvBanner = binding.tvCoffeeBanner
        tvBanner.postDelayed({
            tvBanner.visibility = View.VISIBLE
            tvBanner.alpha = 0f
            tvBanner.animate().alpha(1f).setDuration(350).start()
        }, 600)
        tvBanner.setOnClickListener {
            dismissCoffeeBanner()
            showCoffeeDialog()
        }
    }

    private fun dismissCoffeeBanner() {
        val tv = binding.tvCoffeeBanner
        if (tv.visibility != View.VISIBLE) return
        tv.animate().alpha(0f).setDuration(200)
            .withEndAction { tv.visibility = View.GONE }.start()
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.action == android.view.MotionEvent.ACTION_DOWN) {
            if (binding.tvCoffeeBanner.visibility == View.VISIBLE) dismissCoffeeBanner()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    binding.drawerLayout.isDrawerOpen(GravityCompat.START) ->
                        binding.drawerLayout.closeDrawer(GravityCompat.START)
                    searchVisible -> toggleSearch()
                    else -> {
                        // Nothing to close: hand the event back to the system
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }
}

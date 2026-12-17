package io.github.anasdahrog0.onecleanpro

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import io.github.anasdahrog0.onecleanpro.databinding.FragmentSettingsBinding
import io.github.anasdahrog0.onecleanpro.databinding.SettingsFooterBinding
import io.github.anasdahrog0.onecleanpro.databinding.SettingsHeaderBinding
import java.text.DateFormat
import java.util.Date

/** Settings: the permission, how to keep it alive on ColorOS, dry run, and the honest notes. */
class SettingsFragment : Fragment(R.layout.fragment_settings), Refreshable {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var header: SettingsHeaderBinding
    private lateinit var footer: SettingsFooterBinding
    private var lastExpanded = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSettingsBinding.bind(view)

        header = SettingsHeaderBinding.inflate(layoutInflater, binding.settingsList, false)
        footer = SettingsFooterBinding.inflate(layoutInflater, binding.settingsList, false)
        binding.settingsList.addHeaderView(header.root, null, false)
        binding.settingsList.addFooterView(footer.root, null, false)
        binding.settingsList.adapter = EmptyAdapter()

        header.switchDry.isChecked = Prefs.dryRun(requireContext())
        header.switchDry.setOnCheckedChangeListener { _, value -> Prefs.setDryRun(requireContext(), value) }
        header.btnOpenA11y.setOnClickListener {
            AccessibilityHelper.openSettings(requireActivity())
        }
        header.langAr.setOnClickListener { chooseLanguage(Prefs.LANG_AR) }
        header.langEn.setOnClickListener { chooseLanguage(Prefs.LANG_EN) }
        header.themeSystem.setOnClickListener { chooseTheme(Prefs.THEME_SYSTEM) }
        header.themeLight.setOnClickListener { chooseTheme(Prefs.THEME_LIGHT) }
        header.themeDark.setOnClickListener { chooseTheme(Prefs.THEME_DARK) }
        header.btnCachePerm.setOnClickListener {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        footer.lastSection.setOnClickListener { setLastExpanded(!lastExpanded) }
        footer.shareRow.setOnClickListener { shareApp() }

        setLastExpanded(false)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /**
     * Shares the app itself, not a link: there is no store listing. The APK is copied into the
     * cache and handed to the share sheet through a FileProvider, read access only for the app
     * he picks there.
     */
    private fun shareApp() {
        val context = requireContext()
        try {
            val version = try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            } catch (t: Throwable) {
                null
            } ?: ""
            val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
            val apk = java.io.File(dir, "OneCleanPro-$version.apk")
            val source = java.io.File(context.applicationInfo.sourceDir)
            source.inputStream().use { input -> apk.outputStream().use { output -> input.copyTo(output) } }
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context, context.packageName + ".share", apk
            )
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, getString(R.string.share_text, version))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, getString(R.string.share_app)))
        } catch (t: Throwable) {
            android.widget.Toast
                .makeText(context, getString(R.string.share_failed), android.widget.Toast.LENGTH_LONG)
                .show()
        }
    }

    private fun chooseLanguage(tag: String) {
        val context = requireContext()
        if (Prefs.language(context) == tag) return
        Prefs.setLanguage(context, tag)
        OneCleanApp.applyLanguage(tag)
    }

    private fun chooseTheme(mode: String) {
        val context = requireContext()
        if (Prefs.theme(context) == mode) return
        Prefs.setTheme(context, mode)
        OneCleanApp.applyTheme(mode)
        requireActivity().recreate()
    }

    /** The chosen option reads in the accent colour, the rest stay quiet. */
    private fun markChoice(view: android.widget.TextView, chosen: Boolean) {
        val color = if (chosen) {
            androidx.core.content.ContextCompat.getColor(requireContext(), R.color.accent)
        } else {
            androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary)
        }
        view.setTextColor(color)
        view.setTypeface(null, if (chosen) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    }

    override fun refresh() {
        val b = _binding ?: return
        val context = requireContext()

        header.permStatus.text = if (AccessibilityHelper.isEnabled(context)) {
            getString(R.string.settings_perm_on)
        } else {
            getString(R.string.settings_perm_off)
        }
        header.cacheStatus.setText(
            if (CacheSizes.available(context)) R.string.cache_perm_on else R.string.cache_perm_off
        )
        val lang = Prefs.language(context)
        markChoice(header.langAr, lang == Prefs.LANG_AR)
        markChoice(header.langEn, lang == Prefs.LANG_EN)
        val theme = Prefs.theme(context)
        markChoice(header.themeSystem, theme == Prefs.THEME_SYSTEM)
        markChoice(header.themeLight, theme == Prefs.THEME_LIGHT)
        markChoice(header.themeDark, theme == Prefs.THEME_DARK)
        header.switchDry.isChecked = Prefs.dryRun(context)

        val version = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (t: Throwable) {
            ""
        }
        footer.versionLine.text = getString(R.string.settings_version, version)

        val last = LastRun.load(context)
        if (last == null) {
            footer.lastSection.visibility = View.VISIBLE
            footer.lastSummary.setText(R.string.last_run_empty)
            footer.lastLog.text = ""
            footer.lastToggle.visibility = View.GONE
            setLastExpanded(false)
            return
        }
        footer.lastSection.visibility = View.VISIBLE
        footer.lastToggle.visibility = View.VISIBLE
        val whenText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last.at))
        val countText = resources.getQuantityString(R.plurals.cleared_apps, last.cleared, Numbers.ltr(last.cleared))
        val kind = getString(if (last.dry) R.string.badge_dry else R.string.badge_real)
        footer.lastSummary.text = getString(R.string.last_run_summary, getString(R.string.last_run_meta, whenText, kind), countText)
        footer.lastLog.text = last.log.takeLast(20).joinToString("\n") { Numbers.ltr(it) }
    }

    private fun setLastExpanded(expanded: Boolean) {
        lastExpanded = expanded
        footer.lastLog.visibility = if (expanded) View.VISIBLE else View.GONE
        footer.lastToggle.setText(if (expanded) R.string.action_hide else R.string.action_show)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    /** The list exists only to host the header and footer views. */
    private inner class EmptyAdapter : android.widget.BaseAdapter() {
        override fun getCount(): Int = 0
        override fun getItem(position: Int): Any? = null
        override fun getItemId(position: Int): Long = 0L
        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View? = null
    }
}

package io.github.anasdahrog0.onecleanpro

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.TextView
import androidx.fragment.app.Fragment
import io.github.anasdahrog0.onecleanpro.databinding.FragmentAppsBinding

/** The app list, as its own page: choose what gets cleaned, then clean it. */
class AppsFragment : Fragment(R.layout.fragment_apps), Refreshable {

    private var _binding: FragmentAppsBinding? = null
    private val binding get() = _binding!!

    private var allApps: List<InstalledApps.App> = emptyList()
    private var apps: List<InstalledApps.App> = emptyList()
    private var query: String = ""
    private var sortMode = 0 // 0 name, 1 selected first, 2 biggest cache
    private val checked = LinkedHashSet<String>()
    private lateinit var adapter: AppAdapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAppsBinding.bind(view)

        adapter = AppAdapter()
        binding.appsList.adapter = adapter
        binding.btnSelectAll.setOnClickListener {
            checked.clear()
            checked.addAll(apps.map { it.pkg })
            persist()
        }
        binding.btnClearAll.setOnClickListener {
            checked.clear()
            persist()
        }
        binding.appsList.setOnItemClickListener { _, _, position, _ ->
            val app = apps.getOrNull(position) ?: return@setOnItemClickListener
            if (!checked.remove(app.pkg)) checked.add(app.pkg)
            persist()
        }
        binding.appsList.setOnItemLongClickListener { _, _, position, _ ->
            val app = apps.getOrNull(position) ?: return@setOnItemLongClickListener false
            toggleExcluded(app)
            true
        }
        binding.btnCleanSelected.setOnClickListener { (activity as? MainActivity)?.startRun() }
        binding.appsSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                query = s?.toString()?.trim().orEmpty()
                binding.appsSearchPlaceholder.visibility =
                    if (query.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
                rebuild()
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        })
        binding.btnSort.setOnClickListener {
            val withSizes = CacheSizes.available(requireContext())
            sortMode = if (withSizes) (sortMode + 1) % 3 else (sortMode + 1) % 2
            binding.btnSort.setText(
                when (sortMode) {
                    1 -> R.string.apps_sort_selected
                    2 -> R.string.apps_sort_size
                    else -> R.string.apps_sort_name
                }
            )
            rebuild()
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val b = _binding ?: return
        val context = requireContext()
        allApps = InstalledApps.launchable(context)
        checked.clear()
        val excluded = Prefs.excluded(context)
        checked.addAll(
            Prefs.selected(context).filter { pkg -> allApps.any { it.pkg == pkg } && !excluded.contains(pkg) }
        )
        showBanner(context)
        rebuild()
    }

    /** Search and sort are real: both act on the list he is looking at. */
    private fun rebuild() {
        val needle = query.lowercase()
        var list = allApps.filter { needle.isEmpty() || it.label.lowercase().contains(needle) }
        val context = requireContext()
        list = when (sortMode) {
            1 -> list.sortedWith(compareByDescending<InstalledApps.App> { checked.contains(it.pkg) }.thenBy { it.label })
            2 -> list.sortedByDescending { CacheSizes.bytes(context, it.pkg) ?: -1L }
            else -> list.sortedBy { it.label }
        }
        apps = list
        adapter.notifyDataSetChanged()
        showCount()
    }

    private fun showBanner(context: android.content.Context) {
        val last = LastRun.load(context)
        if (last == null || last.dry || last.cleared <= 0) {
            binding.appsBanner.visibility = View.GONE
            return
        }
        binding.appsBanner.visibility = View.VISIBLE
        binding.appsBanner.text = resources.getQuantityString(R.plurals.apps_banner, last.cleared, Numbers.ltr(last.cleared))
    }

    /** Long press marks an app as one to leave alone, and unmarks it. */
    private fun toggleExcluded(app: InstalledApps.App) {
        val context = requireContext()
        val excluded = Prefs.excluded(context).toMutableSet()
        val nowExcluded = if (!excluded.remove(app.pkg)) {
            excluded.add(app.pkg)
            checked.remove(app.pkg)
            Prefs.setSelected(context, checked)
            true
        } else {
            false
        }
        Prefs.setExcluded(context, excluded)
        rebuild()
        binding.appsBanner.visibility = if (nowExcluded) View.VISIBLE else View.GONE
        binding.appsBanner.text = if (nowExcluded) getString(R.string.apps_excluded_banner, app.label) else ""
    }

    private fun persist() {
        Prefs.setSelected(requireContext(), checked)
        rebuild()
    }

    private fun showCount() {
        binding.appsSelected.text =
            resources.getQuantityString(R.plurals.selected_apps, checked.size, Numbers.ltr(checked.size))
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    /** "اتنضف النهاردة" / "اتنضف امبارح" / "اتنضف من 4 أيام", from our own history. */
    private fun cleanedLine(context: android.content.Context, pkg: String): String? {
        val at = CleanHistory.lastAt(context, pkg) ?: return null
        val days = ((System.currentTimeMillis() - at) / (24L * 60L * 60L * 1000L)).toInt()
        return when {
            days <= 0 -> getString(R.string.app_row_cleaned_today)
            days == 1 -> getString(R.string.app_row_cleaned_yesterday)
            else -> resources.getQuantityString(R.plurals.cleaned_days_ago, days, Numbers.ltr(days))
        }
    }

    private inner class AppAdapter : BaseAdapter() {

        override fun getCount(): Int = apps.size

        override fun getItem(position: Int): InstalledApps.App = apps[position]

        override fun getItemId(position: Int): Long = apps[position].pkg.hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)
            val app = apps[position]
            view.findViewById<TextView>(R.id.app_label).text = app.label
            val sizeView = view.findViewById<TextView>(R.id.app_size)
            val context = view.context
            val excluded = Prefs.excluded(context).contains(app.pkg)
            val bytes = CacheSizes.bytes(context, app.pkg)
            val cleaned = cleanedLine(context, app.pkg)
            val line = when {
                excluded -> getString(R.string.app_row_excluded)
                bytes != null && bytes > 0 && cleaned != null ->
                    getString(R.string.app_row_size, Numbers.size(bytes, getString(R.string.unit_mb), getString(R.string.unit_gb))) + " · " + cleaned
                bytes != null && bytes > 0 -> getString(R.string.app_row_size, Numbers.size(bytes, getString(R.string.unit_mb), getString(R.string.unit_gb)))
                cleaned != null -> cleaned
                else -> null
            }
            if (line != null) {
                sizeView.visibility = View.VISIBLE
                sizeView.text = line
            } else {
                sizeView.visibility = View.GONE
            }
            val checkBox = view.findViewById<CheckBox>(R.id.app_check)
            checkBox.isChecked = checked.contains(app.pkg)
            checkBox.visibility = if (excluded) View.INVISIBLE else View.VISIBLE
            view.findViewById<TextView>(R.id.app_label).alpha = if (excluded) 0.55f else 1f
            return view
        }
    }
}

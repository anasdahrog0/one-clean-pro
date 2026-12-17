package io.github.anasdahrog0.onecleanpro

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import io.github.anasdahrog0.onecleanpro.databinding.ActivityCacheBinding

/**
 * Every app and the cache it holds, biggest first, with the total on top. Measured on a worker
 * thread and measured again every time this screen comes back, so a clean is reflected here.
 */
class CacheDetailActivity : BaseActivity() {

    private lateinit var binding: ActivityCacheBinding
    private var rows: List<Pair<String, Long>> = emptyList()
    private val adapter = CacheAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCacheBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets(binding.root)
        binding.cacheBack.setOnClickListener { finish() }
        binding.cacheAction.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (t: Throwable) {
                // No such screen on this build; the line stays as an explanation.
            }
        }
        binding.cacheList.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        measure()
    }

    private fun measure() {
        binding.cacheTotal.text = getString(R.string.cache_calculating)
        binding.cacheTotalNote.visibility = View.GONE
        binding.cacheAction.visibility = View.GONE
        // Only the apps he picked: the list is his selection, not the whole phone.
        val pkgs = Prefs.selected(this).toList()
        CacheSizes.measureEach(this, pkgs) { state, map ->
            if (isFinishing || isDestroyed) return@measureEach
            render(state, map)
        }
    }

    private fun render(state: CacheSizes.State, map: Map<String, Long>) {
        val unitGb = getString(R.string.unit_gb)
        when (state) {
            CacheSizes.State.NO_ACCESS -> {
                binding.cacheTotal.text = getString(R.string.cache_value_not_measured)
                binding.cacheTotalNote.setText(R.string.cache_needs_access)
                binding.cacheTotalNote.visibility = View.VISIBLE
                binding.cacheAction.setText(R.string.cache_grant)
                binding.cacheAction.visibility = View.VISIBLE
                rows = emptyList()
            }
            CacheSizes.State.UNSUPPORTED -> {
                binding.cacheTotal.text = getString(R.string.cache_value_unavailable)
                binding.cacheTotalNote.setText(R.string.cache_unsupported)
                binding.cacheTotalNote.visibility = View.VISIBLE
                binding.cacheAction.visibility = View.GONE
                rows = emptyList()
            }
            else -> {
                val labels = InstalledApps.launchable(this).associate { it.pkg to it.label }
                rows = map.entries
                    .sortedByDescending { it.value }
                    .map { (pkg, bytes) -> (labels[pkg] ?: pkg) to bytes }
                val total = rows.sumOf { it.second }
                binding.cacheTotal.text = Numbers.size(
                    total, getString(R.string.unit_mb), unitGb
                )
                binding.cacheTotalNote.text = getString(
                    R.string.cache_detail_note, Numbers.ltr(rows.size.toString())
                )
                binding.cacheTotalNote.visibility = View.VISIBLE
                binding.cacheAction.visibility = View.GONE
                if (Prefs.selected(this).isEmpty()) {
                    binding.cacheTotalNote.setText(R.string.cache_none_selected)
                } else if (rows.isEmpty()) {
                    binding.cacheTotalNote.setText(R.string.cache_detail_empty)
                }
            }
        }
        adapter.notifyDataSetChanged()
    }

    private inner class CacheAdapter : BaseAdapter() {
        override fun getCount(): Int = rows.size

        override fun getItem(position: Int): Any = rows[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_cache, parent, false)
            val (label, bytes) = rows[position]
            view.findViewById<TextView>(R.id.cache_row_name).text = label
            view.findViewById<TextView>(R.id.cache_row_size).text = Numbers.size(
                bytes, getString(R.string.unit_mb), getString(R.string.unit_gb)
            )
            return view
        }
    }
}

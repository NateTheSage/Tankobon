package me.devsaki.hentoid.fragments.settings

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import me.devsaki.hentoid.R
import me.devsaki.hentoid.database.CollectionDAO
import me.devsaki.hentoid.database.ObjectBoxDAO
import me.devsaki.hentoid.databinding.DialogSettingsStorageBinding
import me.devsaki.hentoid.enums.Site
import me.devsaki.hentoid.enums.StorageLocation
import me.devsaki.hentoid.fragments.BaseDialogFragment
import me.devsaki.hentoid.util.Settings
import me.devsaki.hentoid.util.file.MemoryUsageFigures
import me.devsaki.hentoid.util.file.formatHumanReadableSize
import me.devsaki.hentoid.util.file.getDocumentFromTreeUriString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StorageUsageDialogFragment : BaseDialogFragment<Nothing>() {
    companion object {
        fun invoke(activity: FragmentActivity) {
            invoke(activity, StorageUsageDialogFragment())
        }
    }

    // == UI
    private var binding: DialogSettingsStorageBinding? = null

    private var rowPadding = 0


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedState: Bundle?
    ): View? {
        binding = DialogSettingsStorageBinding.inflate(inflater, container, false)
        return binding?.root
    }

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)

        rowPadding = resources.getDimension(R.dimen.mem_row_padding).toInt()

        // Tankobon : storage figures and database queries off the main thread
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val figures = withContext(Dispatchers.IO) { computeFigures(context) }
            displayFigures(figures)
        }
    }

    private class Figures(
        val deviceFreeBytes: Long,
        val deviceTotalBytes: Long,
        val primaryMemUsage: Map<Site, Pair<Int, Long>>,
        val primaryUsageBytes: Long,
        val externalUsageBytes: Long,
        val dbSizeBytes: Long
    )

    private fun computeFigures(context: Context): Figures {
        // Get free space and capacity for every location
        val stats1 = getStats(context, StorageLocation.PRIMARY_1)
        val stats2 = getStats(context, StorageLocation.PRIMARY_2)
        val statsExt = getStats(context, StorageLocation.EXTERNAL)

        // Remove duplicates by keeping capacities that are different (-> different volumes)
        val distinctVolumes = listOf(stats1, stats2, statsExt)
            .filterNot { p -> -1L == p.second }
            .distinctBy { p -> p.first.toString() + "." + p.second.toString() }

        val primaryMemUsage: Map<Site, Pair<Int, Long>>
        val externalMemUsage: Map<Site, Pair<Int, Long>>
        val dbSizeBytes: Long
        val dao: CollectionDAO = ObjectBoxDAO()
        try {
            primaryMemUsage = dao.selectPrimaryMemoryUsagePerSource()
            externalMemUsage = dao.selectExternalMemoryUsagePerSource()
            dbSizeBytes = dao.getDbSizeBytes()
        } finally {
            dao.cleanup()
        }
        return Figures(
            distinctVolumes.sumOf { p -> p.first },
            distinctVolumes.sumOf { p -> p.second },
            primaryMemUsage,
            primaryMemUsage.map { e -> e.value.second }.sum(),
            externalMemUsage.map { e -> e.value.second }.sum(),
            dbSizeBytes
        )
    }

    private fun displayFigures(f: Figures) {
        val deviceFreeBytes = f.deviceFreeBytes
        val deviceTotalBytes = f.deviceTotalBytes
        val primaryMemUsage = f.primaryMemUsage
        val primaryUsageBytes = f.primaryUsageBytes
        val externalUsageBytes = f.externalUsageBytes

        binding?.apply {
            graphDevice.progress = (100 - deviceFreeBytes * 100f / deviceTotalBytes).toInt()
            graphExternal.progress = (externalUsageBytes * 100f / deviceTotalBytes).toInt()
            graphPrimary.progress = (primaryUsageBytes * 100f / deviceTotalBytes).toInt()

            memoryTotalTxt.text = resources.getString(
                R.string.memory_total,
                formatHumanReadableSize(deviceTotalBytes, resources)
            )
            memoryFreeTxt.text = resources.getString(
                R.string.memory_free, formatHumanReadableSize(deviceFreeBytes, resources)
            )

            memoryHentoidPrimaryTxt.text = resources.getString(
                R.string.memory_hentoid_main,
                formatHumanReadableSize(primaryUsageBytes, resources)
            )

            memoryHentoidExtTxt.isVisible = externalUsageBytes > 0
            memoryHentoidExtColor.isVisible = externalUsageBytes > 0

            memoryHentoidExtTxt.text = resources.getString(
                R.string.memory_hentoid_ext,
                formatHumanReadableSize(externalUsageBytes, resources)
            )

            val table = memoryDetailsTable
            addRow(
                table,
                resources.getString(R.string.memory_details_source),
                resources.getString(R.string.memory_details_books),
                resources.getString(R.string.memory_details_size)
            )

            // Sort sources by largest size
            val sitesBySize = primaryMemUsage.toList().sortedBy { e -> -e.second.second }
            sitesBySize.forEach {
                addRow(
                    memoryDetailsTable,
                    it.first.description,
                    it.second.first.toString() + "",
                    formatHumanReadableSize(it.second.second, resources)
                )
            }

            // Make details fold/unfold
            memoryDetails.setOnClickListener {
                onDetailsClick()
            }

            val dbMaxSizeKb = Settings.maxDbSizeKb
            memoryDb.text =
                resources.getString(
                    R.string.memory_database, formatHumanReadableSize(
                        f.dbSizeBytes,
                        resources
                    ), f.dbSizeBytes * 100 / 1024f / dbMaxSizeKb
                )
        }
    }

    private fun getStats(context: Context, location: StorageLocation): Pair<Long, Long> {
        val root = Settings.getStorageUri(location)
        if (root.isNotEmpty()) {
            getDocumentFromTreeUriString(context, root)?.let { rootFolder ->
                val memUsage = MemoryUsageFigures(context, rootFolder)
                return Pair(memUsage.freeUsageBytes, memUsage.totalSpaceBytes)
            }
        }
        return Pair(-1, -1)
    }

    private fun onDetailsClick() {
        binding?.apply {
            if (View.VISIBLE == memoryDetailsTable.visibility) {
                dropBarIcon.setImageResource(R.drawable.ic_drop_down)
                memoryDetailsTable.visibility = View.GONE
            } else {
                dropBarIcon.setImageResource(R.drawable.ic_drop_up)
                memoryDetailsTable.visibility = View.VISIBLE
            }
        }
    }

    private fun addRow(table: TableLayout, vararg values: String) {
        val tableParams = TableRow.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            1.0f
        )
        val tableRow = TableRow(requireContext())
        tableRow.layoutParams = tableParams
        var column = 1
        for (value in values) {
            val textView = TextView(requireContext())
            textView.layoutParams = TableRow.LayoutParams(column++)
            textView.text = value
            textView.setPadding(rowPadding, rowPadding, rowPadding, rowPadding)
            tableRow.addView(textView)
        }
        table.addView(tableRow)
    }
}
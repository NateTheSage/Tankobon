package me.devsaki.hentoid.fragments.about

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import me.devsaki.hentoid.BuildConfig
import me.devsaki.hentoid.R
import me.devsaki.hentoid.activities.AboutActivity
import me.devsaki.hentoid.core.URL_BERG
import me.devsaki.hentoid.core.URL_TANKOBON
import me.devsaki.hentoid.core.URL_BERG_WIKI
import me.devsaki.hentoid.core.startBrowserActivity
import me.devsaki.hentoid.databinding.FragmentAboutBinding
import me.devsaki.hentoid.events.AppRepoInfoEvent
import me.devsaki.hentoid.util.file.AUTHORITY
import me.devsaki.hentoid.util.listLogs
import me.devsaki.hentoid.util.network.WebkitPackageHelper
import me.devsaki.hentoid.util.network.getChromeVersion
import me.devsaki.hentoid.util.toast
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.lang.ref.WeakReference

// TODO - invisible init while loading
class AboutFragment : Fragment(R.layout.fragment_about) {

    private var binding: FragmentAboutBinding? = null

    private lateinit var activity: WeakReference<AboutActivity>

    override fun onAttach(context: Context) {
        super.onAttach(context)
        check(requireActivity() is AboutActivity) { "Parent activity has to be a LibraryActivity" }
        activity = WeakReference(requireActivity() as AboutActivity)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EventBus.getDefault().register(this)
    }

    override fun onDestroy() {
        EventBus.getDefault().unregister(this)
        super.onDestroy()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? {
        binding = FragmentAboutBinding.inflate(inflater, container, false)
        return binding?.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding?.apply {
            appLogo.setOnClickListener { requireContext().startBrowserActivity(URL_BERG_WIKI) }
            tankobonText.setOnClickListener { requireContext().startBrowserActivity(URL_TANKOBON) }
            bergText.setOnClickListener { requireContext().startBrowserActivity(URL_BERG) }

            tvVersionName.text = getString(
                R.string.tankobon_about_app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
                BuildConfig.UPSTREAM_VERSION_NAME
            )
            // Tankobon : some WebViews' user agent has no Chrome version
            val chromeVersion =
                if (WebkitPackageHelper.getWebViewAvailable()) runCatching { getChromeVersion() }.getOrNull()
                else null
            tvChromeVersionName.text =
                if (chromeVersion != null) getString(R.string.about_chrome_version, chromeVersion)
                else getString(R.string.about_chrome_unavailable)
            tvAndroidApi.text = getString(
                R.string.about_api, Build.VERSION.SDK_INT
            )

            changelogButton.visibility = View.GONE // Tankobon : changelog was fetched online
            licensesButton.setOnClickListener { activity.get()?.showLicences() }
            achievementsButton.setOnClickListener { activity.get()?.showAchievements() }
            logsButton.setOnClickListener { shareLogs() }
        }
    }

    // Tankobon : logs are in the app's private storage; share them all at once
    private fun shareLogs() {
        val context = requireContext()
        val logs = context.listLogs()
        if (logs.isEmpty()) {
            context.toast(R.string.tankobon_no_logs)
            return
        }
        val uris = ArrayList(logs.map { FileProvider.getUriForFile(context, AUTHORITY, it) })
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.tankobon_logs_subject))
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.send_to)))
    }

    @Suppress("unused")
    @Subscribe(sticky = true, threadMode = ThreadMode.MAIN)
    fun onUpdateEvent(event: AppRepoInfoEvent) {
        if (event.hasNewVersion) binding?.changelogButton?.setText(R.string.view_changelog_flagged)
    }
}
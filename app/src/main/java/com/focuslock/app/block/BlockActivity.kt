package com.focuslock.app.block

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.domain.BlockReason
import com.focuslock.app.ui.theme.FocusLockTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Full-screen block shown over a restricted app. It lives in its own task, is excluded from Recents,
 * and Back always leads to the home screen — never back into the blocked app.
 */
@AndroidEntryPoint
class BlockActivity : ComponentActivity() {

    private val viewModel: BlockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!handleIntent(intent)) return

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            FocusLockTheme(themeMode = themeMode) {
                BlockScreen(
                    viewModel = viewModel,
                    onClose = ::goHome,
                    onOpenApp = ::openAppAndFinish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        // Don't leave a stale block screen lying around; the service relaunches it when needed.
        if (!isChangingConfigurations) finish()
    }

    private fun handleIntent(intent: Intent?): Boolean {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        if (pkg.isNullOrBlank()) {
            finish()
            return false
        }
        val reason = intent?.getStringExtra(EXTRA_REASON)
            ?.let { name -> BlockReason.entries.firstOrNull { it.name == name } }
            ?: BlockReason.DAILY_LIMIT
        viewModel.load(pkg, reason)
        return true
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(home) }
        finish()
    }

    private fun openAppAndFinish(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            runCatching { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE = "com.focuslock.app.extra.PACKAGE"
        private const val EXTRA_REASON = "com.focuslock.app.extra.REASON"

        fun launch(context: Context, packageName: String, reason: BlockReason) {
            val intent = Intent(context, BlockActivity::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_REASON, reason.name)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
            context.startActivity(intent)
        }
    }
}

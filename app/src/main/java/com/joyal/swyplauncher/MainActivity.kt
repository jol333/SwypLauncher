package com.joyal.swyplauncher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.joyal.swyplauncher.domain.repository.PreferencesRepository
import com.joyal.swyplauncher.ui.AssistActivity
import com.joyal.swyplauncher.ui.welcome.WelcomeActivity
import com.joyal.swyplauncher.ui.welcome.WelcomeGate
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * What the app icon opens: forwards to the settings screen or, when that is turned on in "Ways to
 * open", to the assistant. It has no UI and its own task, so the choice is made on every tap (even
 * with settings still in recents) and no settings window flashes behind the assistant. The very first
 * time it opens the welcome instead.
 *
 * Keep this class name: home screens store it, so renaming it would drop users' Swyp icons.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: PreferencesRepository

    @Inject
    lateinit var welcomeGate: WelcomeGate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = when {
            welcomeGate.shouldOpen(intent) -> WelcomeActivity::class.java
            preferencesRepository.isOpenFromAppIconEnabled() -> AssistActivity::class.java
            else -> SettingsActivity::class.java
        }
        startActivity(Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        // Theme.NoDisplay requires finishing before onResume
        finish()
    }
}

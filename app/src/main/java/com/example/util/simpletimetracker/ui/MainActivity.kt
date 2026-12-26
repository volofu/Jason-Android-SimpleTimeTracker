package com.example.util.simpletimetracker.ui

import android.view.LayoutInflater
import androidx.activity.viewModels
import androidx.navigation.findNavController
import com.example.util.simpletimetracker.R
import com.example.util.simpletimetracker.core.base.BaseActivity
import com.example.util.simpletimetracker.core.manager.ThemeManager
import com.example.util.simpletimetracker.core.provider.ContextProvider
import com.example.util.simpletimetracker.core.utils.SHORTCUT_NAVIGATION_KEY
import com.example.util.simpletimetracker.feature_views.extension.visible
import com.example.util.simpletimetracker.navigation.Router
import com.example.util.simpletimetracker.navigation.params.screen.PomodoroParams
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.example.util.simpletimetracker.databinding.MainActivityBinding as Binding

@AndroidEntryPoint
class MainActivity : BaseActivity<Binding>() {

    override val inflater: (LayoutInflater) -> Binding = Binding::inflate

    @Inject
    override lateinit var themeManager: ThemeManager

    @Inject
    override lateinit var contextProvider: ContextProvider

    @Inject
    lateinit var router: Router

    private val viewModel: MainActivityViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        viewModel.onStarted(
            isShortcutNavigation = intent?.hasExtra(SHORTCUT_NAVIGATION_KEY) == true,
        )
    }

    override fun onStop() {
        super.onStop()
        viewModel.onStopped(isChangingConfigurations)
    }

    override fun onResume() {
        super.onResume()
        router.bind(this)
        viewModel.onVisible()
    }

    override fun initUi() {
        router.bind(this)
        router.onCreate(this)
    }

    override fun initViewModel() = with(viewModel) {
        progressVisibility.observe { binding.mainProgress.visible = it }
        openPomodoro.observe { openPomodoro() }
    }

    private fun openPomodoro() {
        // Do not close other screens, there could be something unsaved.
        val currentScreen = findNavController(R.id.container).currentDestination?.id
        if (currentScreen == R.id.mainFragment) router.navigate(PomodoroParams)
    }
}

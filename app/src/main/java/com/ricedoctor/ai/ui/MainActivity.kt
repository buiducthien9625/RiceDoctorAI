package com.ricedoctor.ai.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.ricedoctor.ai.R
import com.ricedoctor.ai.data.SettingsRepository
import com.ricedoctor.ai.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        AppCompatDelegate.setDefaultNightMode(SettingsRepository(this).theme)
        super.onCreate(savedInstanceState)
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val dark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, binding.root).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        val nav = (supportFragmentManager.findFragmentById(R.id.content) as NavHostFragment).navController
        binding.bottomNavigation.setupWithNavController(nav)
        val main = setOf(R.id.scan, R.id.ranking, R.id.tools, R.id.history)
        binding.toolbar.menu.add("Cài đặt").apply {
            icon=AppCompatResources.getDrawable(this@MainActivity,R.drawable.ic_settings)?.mutate()?.apply {
                setTint(androidx.core.content.ContextCompat.getColor(this@MainActivity,R.color.primary))
            }
            setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        binding.toolbar.setOnMenuItemClickListener {
            if (nav.currentDestination?.id != R.id.settings) nav.navigate(R.id.settings)
            true
        }
        nav.addOnDestinationChangedListener { _, dest, _ ->
            binding.toolbar.title = if (dest.id == R.id.scan) "Rice Doctor AI" else dest.label
            binding.toolbar.logo = if(dest.id==R.id.scan) AppCompatResources.getDrawable(this,R.drawable.ic_leaf) else null
            binding.bottomNavigation.visibility = if (dest.id in main) View.VISIBLE else View.GONE
            binding.toolbar.visibility = if (dest.id == R.id.onboarding) View.GONE else View.VISIBLE
            binding.toolbar.navigationIcon = if (dest.id in main) null else AppCompatResources.getDrawable(this,R.drawable.ic_back)?.mutate()?.apply {
                setTint(androidx.core.content.ContextCompat.getColor(this@MainActivity,R.color.primary))
            }
            binding.toolbar.navigationContentDescription = "Quay lại"
            binding.toolbar.setNavigationOnClickListener { nav.navigateUp() }
        }
        if (savedInstanceState == null && !SettingsRepository(this).onboarding) nav.navigate(R.id.onboarding)
    }
}

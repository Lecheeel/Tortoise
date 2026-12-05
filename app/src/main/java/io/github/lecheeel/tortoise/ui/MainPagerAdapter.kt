package io.github.lecheeel.tortoise.ui

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import io.github.lecheeel.tortoise.ui.ai.AiResultsFragment
import io.github.lecheeel.tortoise.ui.home.HomeFragment
import io.github.lecheeel.tortoise.ui.settings.SettingsFragment

/**
 * FragmentStateAdapter for ViewPager2 in MainActivity.
 *
 * Creates and manages three fragments:
 * - HomeFragment (index 0): Status and service controls
 * - SettingsFragment (index 1): App settings
 * - AiResultsFragment (index 2): AI results and history
 */
class MainPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {

    override fun getItemCount(): Int = 3

    override fun createFragment(position: Int): Fragment = when (position) {
        0 -> HomeFragment()
        1 -> SettingsFragment()
        2 -> AiResultsFragment()
        else -> throw IllegalArgumentException("Invalid position: $position")
    }
}

/**
 * Interface for permission-related actions.
 *
 * Implemented by MainActivity to provide permission operations
 * to Fragments without exposing PermissionManager directly.
 */
interface PermissionActionHost {
    fun ensureCriticalPermissions()
    fun refreshPermissions()
    fun openAccessibilitySettings()
    fun requestBatteryOptimizationExemption()
    fun requestAllFilesAccess()
    fun autoGrantAllPermissions(onComplete: (Boolean) -> Unit = {})
}

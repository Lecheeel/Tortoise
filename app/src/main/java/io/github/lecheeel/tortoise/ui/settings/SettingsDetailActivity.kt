package io.github.lecheeel.tortoise.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.ActivitySettingsDetailBinding

class SettingsDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val category = SettingsCategory.fromKey(intent.getStringExtra(EXTRA_CATEGORY))
        binding.textSettingsDetailTitle.setText(category.titleRes)
        binding.buttonSettingsBack.setOnClickListener { finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settingsDetailContainer, createFragment(category))
                .commit()
        }
    }

    private fun createFragment(category: SettingsCategory) = when (category) {
        SettingsCategory.OUTPUT -> OutputSettingsFragment()
        SettingsCategory.VOLUME_SHORTCUTS -> VolumeShortcutSettingsFragment()
        SettingsCategory.VIBRATION -> VibrationSettingsFragment()
        SettingsCategory.AI_MODEL -> AiModelSettingsFragment()
        SettingsCategory.KNOWLEDGE_BASE -> KnowledgeBaseSettingsFragment()
        SettingsCategory.ABOUT -> AboutSettingsFragment()
    }

    companion object {
        private const val EXTRA_CATEGORY = "extra.SETTINGS_CATEGORY"

        fun createIntent(context: Context, category: SettingsCategory): Intent {
            return Intent(context, SettingsDetailActivity::class.java).apply {
                putExtra(EXTRA_CATEGORY, category.key)
            }
        }
    }
}

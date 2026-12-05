package io.github.lecheeel.tortoise.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textview.MaterialTextView
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment(R.layout.fragment_settings) {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSettingsBinding.bind(view)
        bindCategories()
    }

    private fun bindCategories() {
        binding.settingsListContainer.removeAllViews()
        SettingsCategory.entries.forEach { category ->
            binding.settingsListContainer.addView(createCategoryRow(category))
        }
    }

    private fun createCategoryRow(category: SettingsCategory): View {
        val inflater = LayoutInflater.from(requireContext())
        val card = inflater.inflate(
            R.layout.item_settings_category,
            binding.settingsListContainer,
            false
        ) as MaterialCardView

        card.findViewById<MaterialTextView>(R.id.textSettingsCategoryTitle)
            .setText(category.titleRes)
        card.findViewById<MaterialTextView>(R.id.textSettingsCategoryDesc)
            .setText(category.descriptionRes)
        card.setOnClickListener {
            startActivity(SettingsDetailActivity.createIntent(requireContext(), category))
        }
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = resources.getDimensionPixelSize(R.dimen.space_md)
        }
        return card
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

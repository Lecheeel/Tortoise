package io.github.lecheeel.tortoise.ui.ai

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.databinding.ItemAiResultBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * RecyclerView Adapter for displaying AI result history.
 *
 * Uses ListAdapter with DiffUtil for efficient updates.
 * Clicking an item invokes the onResultSelected callback (typically to copy to clipboard).
 */
class AiResultHistoryAdapter(
    private val onResultSelected: (AiResult) -> Unit
) : ListAdapter<AiResult, AiResultHistoryAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAiResultBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    /**
     * ViewHolder for AI result items.
     */
    inner class ViewHolder(
        private val binding: ItemAiResultBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

        /**
         * Binds an AI result to the view.
         *
         * @param result The result to display
         */
        fun bind(result: AiResult) {
            binding.textHistoryAnswer.text = result.answer
            binding.textHistoryMeta.text = binding.root.context.getString(
                R.string.label_ai_meta,
                dateFormat.format(Date(result.timestamp)),
                result.triggerSource,
                result.screenshotPath
            )

            binding.root.setOnClickListener {
                onResultSelected(result)
            }
        }
    }

    companion object {
        /**
         * DiffUtil callback for efficient list updates.
         */
        private val DiffCallback = object : DiffUtil.ItemCallback<AiResult>() {
            override fun areItemsTheSame(oldItem: AiResult, newItem: AiResult): Boolean {
                // Items are the same if they have the same timestamp and screenshot path
                return oldItem.timestamp == newItem.timestamp &&
                        oldItem.screenshotPath == newItem.screenshotPath
            }

            override fun areContentsTheSame(oldItem: AiResult, newItem: AiResult): Boolean {
                // Contents are the same if all fields are equal
                return oldItem == newItem
            }
        }
    }
}

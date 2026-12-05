package io.github.lecheeel.tortoise.ui.ai

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.lecheeel.tortoise.R
import io.github.lecheeel.tortoise.data.results.AiResult
import io.github.lecheeel.tortoise.databinding.FragmentAiResultsBinding
import io.github.lecheeel.tortoise.root.RootClipboardHelper
import io.github.lecheeel.tortoise.ui.MainSharedViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fragment for displaying AI analysis results.
 *
 * Shows:
 * - Latest AI result with metadata
 * - Error messages (if any)
 * - History of past results
 * - Actions: copy, clear latest, clear history
 */
class AiResultsFragment : Fragment(R.layout.fragment_ai_results) {

    /** ViewBinding for fragment layout */
    private var _binding: FragmentAiResultsBinding? = null
    private val binding get() = _binding!!

    /** Shared ViewModel with activity and other fragments */
    private val sharedViewModel: MainSharedViewModel by activityViewModels()

    /** Clipboard helper for copying results */
    private val clipboardHelper by lazy { RootClipboardHelper(requireContext()) }

    /** RecyclerView adapter for history */
    private val historyAdapter = AiResultHistoryAdapter { result ->
        handleHistoryItemClick(result)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAiResultsBinding.bind(view)

        setupRecyclerView()
        setupActions()
        observeData()
    }

    /**
     * Sets up the RecyclerView for history display.
     */
    private fun setupRecyclerView() {
        binding.historyRecyclerView.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = historyAdapter
            setHasFixedSize(false)
        }
    }

    /**
     * Sets up action button click listeners.
     */
    private fun setupActions() {
        binding.buttonCopyLatest.setOnClickListener {
            val latest = sharedViewModel.latestResult.value
            if (latest != null) {
                val copied = clipboardHelper.copyToClipboard(latest.answer)
                val message = if (copied) {
                    getString(R.string.toast_ai_copied)
                } else {
                    getString(R.string.toast_ai_copy_failed)
                }
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    requireContext(),
                    "暂无结果",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        binding.buttonClearLatest.setOnClickListener {
            sharedViewModel.clearLatestResult()
            Toast.makeText(
                requireContext(),
                "已清除最新结果",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.buttonClearHistory.setOnClickListener {
            sharedViewModel.clearHistory()
            Toast.makeText(
                requireContext(),
                getString(R.string.toast_history_cleared),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * Observes data changes from ViewModel.
     */
    private fun observeData() {
        // Observe latest result
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sharedViewModel.latestResult.collect { result ->
                    updateLatestResult(result)
                }
            }
        }

        // Observe latest error
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sharedViewModel.latestError.collect { error ->
                    updateLatestError(error)
                }
            }
        }

        // Observe history
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sharedViewModel.resultHistory.collect { history ->
                    historyAdapter.submitList(history)
                    binding.textHistoryEmpty.isVisible = history.isEmpty()
                }
            }
        }
    }

    /**
     * Updates the latest result display.
     *
     * @param result Latest AI result (null if none)
     */
    private fun updateLatestResult(result: AiResult?) {
        if (result == null) {
            binding.textLatestAnswer.text = getString(R.string.ai_results_placeholder)
            binding.textLatestMeta.text = ""
            return
        }

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val timestamp = dateFormat.format(Date(result.timestamp))

        binding.textLatestAnswer.text = result.answer
        binding.textLatestMeta.text = getString(
            R.string.label_ai_meta,
            timestamp,
            result.triggerSource,
            result.screenshotPath
        )
    }

    /**
     * Updates the latest error display.
     *
     * @param error Error message (null if none)
     */
    private fun updateLatestError(error: String?) {
        binding.textLatestError.isVisible = !error.isNullOrBlank()
        binding.textLatestError.text = error?.let {
            getString(R.string.label_ai_error, it)
        } ?: ""
    }

    /**
     * Handles history item click - copies the result to clipboard.
     *
     * @param result The clicked result
     */
    private fun handleHistoryItemClick(result: AiResult) {
        val copied = clipboardHelper.copyToClipboard(result.answer)
        val message = if (copied) {
            getString(R.string.toast_ai_copied)
        } else {
            getString(R.string.toast_ai_copy_failed)
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

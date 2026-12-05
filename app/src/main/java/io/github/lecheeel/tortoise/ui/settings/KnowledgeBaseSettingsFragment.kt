package io.github.lecheeel.tortoise.ui.settings

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.lecheeel.tortoise.databinding.FragmentKnowledgeBaseSettingsBinding
import kotlinx.coroutines.launch
import java.io.File

class KnowledgeBaseSettingsFragment : BaseSettingsFragment() {

    private var _binding: FragmentKnowledgeBaseSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels()

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            handleFileSelection(uri)
        }
    }

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: android.view.ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentKnowledgeBaseSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.buttonUploadFile.setOnClickListener {
            try {
                filePickerLauncher.launch("text/plain")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open file picker", e)
                Toast.makeText(context, "无法打开文件选择器: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        binding.buttonClearFile.setOnClickListener {
            viewModel.clearUploadedFile()
            Toast.makeText(context, "已清除上传的文件", Toast.LENGTH_SHORT).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.preferences.collect { prefs ->
                    binding.textFileStatus.text = prefs.knowledgeBase?.let {
                        "已加载知识库 (${it.length} 字符)"
                    } ?: "未加载知识库"
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uploadState.collect { state ->
                    when (state) {
                        is SettingsViewModel.UploadState.Idle -> {
                            binding.buttonUploadFile.isEnabled = true
                            binding.buttonClearFile.isEnabled = true
                        }
                        is SettingsViewModel.UploadState.Uploading -> {
                            binding.buttonUploadFile.isEnabled = false
                            binding.buttonClearFile.isEnabled = false
                            binding.textFileStatus.text = "正在读取文件..."
                        }
                        is SettingsViewModel.UploadState.Success -> {
                            binding.buttonUploadFile.isEnabled = true
                            binding.buttonClearFile.isEnabled = true
                            binding.textFileStatus.text = state.message
                            Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetUploadState()
                        }
                        is SettingsViewModel.UploadState.Error -> {
                            binding.buttonUploadFile.isEnabled = true
                            binding.buttonClearFile.isEnabled = true
                            Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetUploadState()
                        }
                    }
                }
            }
        }
    }

    private fun handleFileSelection(uri: Uri) {
        try {
            var fileName: String? = null
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    fileName = cursor.getString(nameIndex)
                }
            }

            val inputStream = requireContext().contentResolver.openInputStream(uri)
            if (inputStream == null) {
                Toast.makeText(context, "无法读取文件", Toast.LENGTH_SHORT).show()
                return
            }

            val extension = fileName?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.isNotEmpty() }
                ?: uri.toString().substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }

            if (extension != "txt" && extension != "text") {
                Toast.makeText(context, "只能上传txt文件", Toast.LENGTH_SHORT).show()
                return
            }

            val tempFile = File(requireContext().cacheDir, "upload_${System.currentTimeMillis()}.txt")
            tempFile.outputStream().use { output -> inputStream.copyTo(output) }
            viewModel.uploadFile(tempFile)

            viewLifecycleOwner.lifecycleScope.launch {
                kotlinx.coroutines.delay(5000)
                if (tempFile.exists()) tempFile.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "File selection error", e)
            Toast.makeText(context, "文件读取失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val TAG = "KnowledgeBaseSettings"
    }
}

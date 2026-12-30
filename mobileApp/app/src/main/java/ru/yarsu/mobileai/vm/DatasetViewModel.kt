package ru.yarsu.mobileai.vm

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.yarsu.mobileai.ml.Dataset
import ru.yarsu.mobileai.ml.DatasetExample
import ru.yarsu.mobileai.ml.DatasetRepository

data class DatasetUiState(
    val datasets: List<Dataset> = emptyList(),
    val selectedDatasetId: String? = null,
    val examples: List<DatasetExample> = emptyList(),
    val classInput: String = "",
    val pendingBitmap: Bitmap? = null,
    val message: String? = null,
    val error: String? = null,
)

class DatasetViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DatasetRepository(application)
    private val _state = MutableStateFlow(DatasetUiState())
    val state: StateFlow<DatasetUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        val datasets = repository.list()
        _state.update { it.copy(datasets = datasets) }
        _state.value.selectedDatasetId?.let { loadExamples(it) }
    }

    fun createDataset(name: String) {
        viewModelScope.launch {
            val dataset = withContext(Dispatchers.IO) { repository.create(name) }
            _state.update { it.copy(message = "Датасет создан", selectedDatasetId = dataset.id) }
            refresh()
            loadExamples(dataset.id)
        }
    }

    fun renameDataset(id: String, name: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.rename(id, name) }
            refresh()
        }
    }

    fun deleteDataset(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.delete(id) }
            _state.update { it.copy(selectedDatasetId = null, examples = emptyList(), message = "Датасет удалён") }
            refresh()
        }
    }

    fun selectDataset(id: String) {
        _state.update { it.copy(selectedDatasetId = id) }
        loadExamples(id)
    }

    fun setClassInput(value: String) { _state.update { it.copy(classInput = value) } }
    fun setPendingBitmap(bitmap: Bitmap?) { _state.update { it.copy(pendingBitmap = bitmap, error = null) } }

    fun addExample(onAdded: () -> Unit = {}) {
        val id = _state.value.selectedDatasetId ?: run {
            _state.update { it.copy(error = "Выберите датасет") }
            return
        }
        val bitmap = _state.value.pendingBitmap ?: run {
            _state.update { it.copy(error = "Сделайте фото или выберите из галереи") }
            return
        }
        val label = _state.value.classInput.trim()
        if (label.isEmpty()) {
            _state.update { it.copy(error = "Введите класс на русском") }
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.addExample(id, bitmap, label) }
                _state.update { it.copy(pendingBitmap = null, classInput = "", message = "Фото и класс добавлены", error = null) }
                refresh()
                loadExamples(id)
                onAdded()
            } catch (error: Exception) {
                _state.update { it.copy(error = error.message ?: error.javaClass.simpleName) }
            }
        }
    }

    fun removeExample(example: DatasetExample) {
        val id = _state.value.selectedDatasetId ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.removeExample(id, example.file.absolutePath) }
            refresh()
            loadExamples(id)
        }
    }

    fun removeClass(labelRu: String) {
        val id = _state.value.selectedDatasetId ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.removeClass(id, labelRu) }
            refresh()
            loadExamples(id)
        }
    }

    fun clearMessages() { _state.update { it.copy(message = null, error = null) } }

    private fun loadExamples(id: String) {
        viewModelScope.launch {
            val examples = withContext(Dispatchers.IO) { repository.examples(id) }
            _state.update { it.copy(examples = examples) }
        }
    }
}

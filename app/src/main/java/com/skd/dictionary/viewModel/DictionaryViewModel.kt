package com.skd.dictionary.viewModel

import androidx.lifecycle.*
import com.skd.dictionary.repository.DictionaryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class DictionaryViewModel : ViewModel() {

    private val repository = DictionaryRepository()
    private var lookup: Job? = null

    private val _wordDetails =
        MutableLiveData<List<DictionaryResponse>>()

    val wordDetails: LiveData<List<DictionaryResponse>> =
        _wordDetails

    private val _error =
        MutableLiveData<String?>()

    val error: LiveData<String?> = _error

    fun getWordDetails(word: String) {
        lookup?.cancel()
        lookup = viewModelScope.launch {
            val result = repository.fetchWordDetails(word)
            // A newer lookup, or a clear, makes this answer out of date.
            ensureActive()

            result.onSuccess {
                _wordDetails.value = it
            }.onFailure {
                _error.value = it.message
            }
        }
    }

    /** Drops the shown details and any lookup still running. */
    fun clear() {
        lookup?.cancel()
        _wordDetails.value = emptyList()
        _error.value = null
    }

    /** Stops the same error being shown again after the screen is rebuilt. */
    fun errorShown() {
        _error.value = null
    }
}

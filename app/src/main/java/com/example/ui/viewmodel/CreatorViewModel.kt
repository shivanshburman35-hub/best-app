package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.location.AreaLocationHelper
import com.example.data.location.DetectedArea
import com.example.data.model.Creator
import com.example.data.model.CreatorCategory
import com.example.data.model.CreatorDraft
import com.example.data.model.SavedCreator
import com.example.data.repository.CreatorRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class CreatorViewModel(
    private val repository: CreatorRepository,
    private val locationHelper: AreaLocationHelper,
    val currentUserId: String
) : ViewModel() {

    private val _areaQuery = MutableStateFlow("")
    val areaQuery: StateFlow<String> = _areaQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<CreatorCategory?>(null)
    val selectedCategory: StateFlow<CreatorCategory?> = _selectedCategory.asStateFlow()

    private val _isDetectingLocation = MutableStateFlow(false)
    val isDetectingLocation: StateFlow<Boolean> = _isDetectingLocation.asStateFlow()

    private val _detectedArea = MutableStateFlow<DetectedArea?>(null)
    val detectedArea: StateFlow<DetectedArea?> = _detectedArea.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val publicCreatorsState: StateFlow<UiState<List<Creator>>> = repository.observePublicCreators()
        .map<List<Creator>, UiState<List<Creator>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing public creators", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load creators right now."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val myCreatorsState: StateFlow<UiState<List<Creator>>> = repository.observeMyCreators(currentUserId)
        .map<List<Creator>, UiState<List<Creator>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user's creators", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load your listed creators."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savedCreatorsState: StateFlow<UiState<List<SavedCreator>>> = repository.observeSavedCreators(currentUserId)
        .map<List<SavedCreator>, UiState<List<SavedCreator>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing saved creators", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load saved creators."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val savedCreatorIds: StateFlow<Set<String>> = savedCreatorsState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.map { it.creatorId }.toSet()
                else -> emptySet()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val filteredCreatorsState: StateFlow<UiState<List<Creator>>> = combine(
        publicCreatorsState,
        _areaQuery,
        _selectedCategory
    ) { state, query, category ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val filtered = state.data.filter { it.matchesSearch(query, category) }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val activeAreas: StateFlow<List<String>> = publicCreatorsState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data
                    .flatMap { listOf(it.area.trim(), it.city.trim()) }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .take(10)
                else -> emptyList()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    fun updateAreaQuery(query: String) {
        _areaQuery.value = query
    }

    fun selectCategory(category: CreatorCategory?) {
        _selectedCategory.value = if (_selectedCategory.value == category) null else category
    }

    fun detectCurrentArea(applyToSearch: Boolean = true, onDetected: ((DetectedArea) -> Unit)? = null) {
        if (_isDetectingLocation.value) return
        viewModelScope.launch {
            _isDetectingLocation.value = true
            val result = locationHelper.detectCurrentArea()
            _isDetectingLocation.value = false
            result.onSuccess { detected ->
                _detectedArea.value = detected
                if (applyToSearch) {
                    _areaQuery.value = detected.displayQuery()
                }
                onDetected?.invoke(detected)
                _events.tryEmit("Detected area: ${detected.displayQuery()}")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Could not detect your area.")
            }
        }
    }

    fun createCreator(draft: CreatorDraft, onSuccess: (String) -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.createCreator(draft)
            _isSubmitting.value = false
            result.onSuccess { newId ->
                _events.tryEmit("Creator listed in ${draft.area.trim()}!")
                onSuccess(newId)
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to save creator.")
            }
        }
    }

    fun updateCreator(creatorId: String, draft: CreatorDraft, onSuccess: () -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.updateCreator(creatorId, draft)
            _isSubmitting.value = false
            result.onSuccess {
                _events.tryEmit("Creator profile updated.")
                onSuccess()
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to update creator.")
            }
        }
    }

    fun deleteCreator(creatorId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteCreator(creatorId)
            result.onSuccess {
                _events.tryEmit("Creator listing removed.")
                onSuccess()
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to remove creator.")
            }
        }
    }

    fun toggleBookmark(creator: Creator) {
        val isSaved = savedCreatorIds.value.contains(creator.id)
        viewModelScope.launch {
            val result = repository.toggleBookmark(currentUserId, creator, isSaved)
            result.onSuccess {
                _events.tryEmit(if (isSaved) "Removed from Saved" else "Saved ${creator.name}")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Could not update bookmark.")
            }
        }
    }

    fun findCreatorById(creatorId: String): Creator? {
        val fromPublic = (publicCreatorsState.value as? UiState.Success)?.data?.firstOrNull { it.id == creatorId }
        if (fromPublic != null) return fromPublic
        return (myCreatorsState.value as? UiState.Success)?.data?.firstOrNull { it.id == creatorId }
    }

    fun notifyMessage(message: String) {
        _events.tryEmit(message)
    }

    private companion object {
        const val TAG = "CreatorVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

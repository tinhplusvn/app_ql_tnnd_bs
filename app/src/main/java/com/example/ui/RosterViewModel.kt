package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChildDataSource
import com.example.data.ChildRecord
import com.example.data.EducationLevel
import com.example.data.LocalChildDao
import com.example.data.friendlyFirestoreMessage
import com.example.data.normalizeText
import com.example.data.sampleBanSamRecords
import com.example.excel.ExcelImporter
import com.example.excel.ImportMappingConfig
import com.example.excel.ImportPreview
import com.example.excel.ParsedWorkbook
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SortOption(val label: String) {
    GROUP("Theo khối & thôn"),
    NAME_ASC("Tên A → Z"),
    AGE_ASC("Tuổi tăng dần"),
    AGE_DESC("Tuổi giảm dần"),
    VILLAGE("Theo thôn bản"),
}

data class FilterState(
    val query: String = "",
    val level: EducationLevel? = null,
    val village: String? = null,
    val sort: SortOption = SortOption.GROUP,
)

class RosterViewModel(
    private val dataSource: ChildDataSource,
    private val localDao: LocalChildDao? = null,
) : ViewModel() {

    val isCloudMode: Boolean get() = dataSource.isCloud

    val localRecordCount: StateFlow<Int> = (localDao?.observeCount() ?: flowOf(0))
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0,
        )

    val rosterState: StateFlow<UiState<List<ChildRecord>>> = dataSource.observeChildren()
        .map<List<ChildRecord>, UiState<List<ChildRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing children", rootError)
            emit(UiState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState.asStateFlow()

    val filteredRecords: StateFlow<List<ChildRecord>> = combine(
        rosterState,
        _filterState,
    ) { state, filter ->
        val items = (state as? UiState.Success)?.data ?: return@combine emptyList()
        val normQuery = normalizeText(filter.query)

        val matched = items.filter { record ->
            val levelOk = filter.level == null || record.levelEnum == filter.level
            val villageOk = filter.village == null || record.oldVillage.equals(filter.village, ignoreCase = true)
            val queryOk = normQuery.isEmpty() || record.searchableText.contains(normQuery)
            levelOk && villageOk && queryOk
        }

        when (filter.sort) {
            SortOption.GROUP -> matched.sortedWith(
                compareBy<ChildRecord> { it.levelEnum.ordinal }
                    .thenBy { normalizeText(it.oldVillage) }
                    .thenBy { normalizeText(it.className) }
                    .thenBy { normalizeText(it.fullName) }
            )
            SortOption.NAME_ASC -> matched.sortedBy { normalizeText(it.fullName) }
            SortOption.AGE_ASC -> matched.sortedWith(compareBy<ChildRecord> { it.age ?: 999 }.thenBy { normalizeText(it.fullName) })
            SortOption.AGE_DESC -> matched.sortedWith(compareByDescending<ChildRecord> { it.age ?: -1 }.thenBy { normalizeText(it.fullName) })
            SortOption.VILLAGE -> matched.sortedWith(
                compareBy<ChildRecord> { normalizeText(it.oldVillage) }
                    .thenBy { it.levelEnum.ordinal }
                    .thenBy { normalizeText(it.fullName) }
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _parsedWorkbook = MutableStateFlow<ParsedWorkbook?>(null)
    val parsedWorkbook: StateFlow<ParsedWorkbook?> = _parsedWorkbook.asStateFlow()

    private val _mappingConfig = MutableStateFlow<ImportMappingConfig?>(null)
    val mappingConfig: StateFlow<ImportMappingConfig?> = _mappingConfig.asStateFlow()

    val importPreview: StateFlow<ImportPreview?> = combine(
        _parsedWorkbook,
        _mappingConfig,
    ) { workbook, config ->
        if (workbook == null || config == null) null
        else ExcelImporter.buildPreview(workbook, config)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null,
    )

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun updateQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun selectLevel(level: EducationLevel?) {
        _filterState.value = _filterState.value.copy(level = level)
    }

    fun selectVillage(village: String?) {
        _filterState.value = _filterState.value.copy(village = village)
    }

    fun selectSort(sort: SortOption) {
        _filterState.value = _filterState.value.copy(sort = sort)
    }

    fun clearFilters() {
        _filterState.value = FilterState()
    }

    fun showMessage(message: String) {
        _toastMessage.value = message
    }

    fun consumeMessage() {
        _toastMessage.value = null
    }

    fun setParsedWorkbook(workbook: ParsedWorkbook?) {
        _parsedWorkbook.value = workbook
        _mappingConfig.value = workbook?.let { ExcelImporter.suggestMappingConfig(it, 0) }
    }

    fun updateMappingConfig(config: ImportMappingConfig) {
        _mappingConfig.value = config
    }

    fun clearImportSession() {
        _parsedWorkbook.value = null
        _mappingConfig.value = null
    }

    fun saveChild(existingId: String?, record: ChildRecord, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (existingId.isNullOrBlank()) {
                dataSource.addChild(record).map { Unit }
            } else {
                dataSource.updateChild(existingId, record)
            }
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _toastMessage.value = if (existingId.isNullOrBlank()) {
                        "Đã thêm ${record.fullName} vào danh sách."
                    } else {
                        "Đã cập nhật hồ sơ ${record.fullName}."
                    }
                    onDone(true)
                },
                onFailure = { err ->
                    _toastMessage.value = friendlyFirestoreMessage(err)
                    onDone(false)
                }
            )
        }
    }

    fun deleteChild(record: ChildRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = dataSource.deleteChild(record.id)
            _isBusy.value = false
            result.fold(
                onSuccess = { _toastMessage.value = "Đã xóa ${record.fullName}." },
                onFailure = { err -> _toastMessage.value = friendlyFirestoreMessage(err) }
            )
        }
    }

    fun confirmImport(replaceExisting: Boolean) {
        val workbook = _parsedWorkbook.value ?: return
        val config = _mappingConfig.value ?: return
        val preview = ExcelImporter.buildPreview(workbook, config)
        if (preview.records.isEmpty()) {
            _toastMessage.value = preview.errorMessage ?: "Không có hồ sơ hợp lệ để nhập."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            if (replaceExisting) {
                val currentIds = (rosterState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
                if (currentIds.isNotEmpty()) {
                    val delResult = dataSource.deleteAllChildren(currentIds)
                    if (delResult.isFailure) {
                        _isBusy.value = false
                        _toastMessage.value = friendlyFirestoreMessage(
                            delResult.exceptionOrNull() ?: Exception("Lỗi xóa dữ liệu cũ")
                        )
                        return@launch
                    }
                }
            }
            val result = dataSource.addChildrenBatch(preview.records)
            _isBusy.value = false
            clearImportSession()
            result.fold(
                onSuccess = { count ->
                    _toastMessage.value = "Đã nhập thành công $count hồ sơ từ file ${preview.fileFormat}."
                },
                onFailure = { err ->
                    _toastMessage.value = friendlyFirestoreMessage(err)
                }
            )
        }
    }

    fun syncLocalRecordsToCloud() {
        val dao = localDao ?: return
        if (!dataSource.isCloud) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val localRecords = dao.getAllOnce().map { it.toChildRecord() }
                if (localRecords.isEmpty()) {
                    _toastMessage.value = "Không có hồ sơ lưu trên máy để đồng bộ."
                    _isBusy.value = false
                    return@launch
                }
                val result = dataSource.addChildrenBatch(localRecords)
                result.fold(
                    onSuccess = { count ->
                        dao.deleteAll()
                        _toastMessage.value = "Đã đồng bộ $count hồ sơ từ máy lên đám mây."
                    },
                    onFailure = { err ->
                        _toastMessage.value = friendlyFirestoreMessage(err)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.value = "Lỗi đồng bộ: ${e.localizedMessage ?: "Không xác định"}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun loadSampleData() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = dataSource.addChildrenBatch(sampleBanSamRecords())
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _toastMessage.value = "Đã thêm $count hồ sơ mẫu Bản Sấm."
                },
                onFailure = { err ->
                    _toastMessage.value = friendlyFirestoreMessage(err)
                }
            )
        }
    }

    fun clearAllRecords() {
        val currentIds = (rosterState.value as? UiState.Success)?.data?.map { it.id }.orEmpty()
        if (currentIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = dataSource.deleteAllChildren(currentIds)
            _isBusy.value = false
            result.fold(
                onSuccess = { count -> _toastMessage.value = "Đã xóa $count hồ sơ." },
                onFailure = { err -> _toastMessage.value = friendlyFirestoreMessage(err) }
            )
        }
    }

    private companion object {
        const val TAG = "RosterVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

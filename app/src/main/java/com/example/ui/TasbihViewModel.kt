package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppThemeMode
import com.example.data.local.DhikrEntity
import com.example.data.local.ListenMode
import com.example.data.local.SettingsDataStore
import com.example.data.local.TasbihDatabase
import com.example.data.local.TasbihEventEntity
import com.example.data.local.UserSettings
import com.example.data.repository.TasbihRepository
import com.example.domain.ArabicTextNormalizer
import com.example.domain.DhikrDebounceTracker
import com.example.domain.FeedbackPlayer
import com.example.domain.MicStatus
import com.example.domain.PeriodStatsSummary
import com.example.domain.StatsCalculator
import com.example.domain.StatsPeriod
import com.example.domain.VoiceRecognizerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class IncrementPulse(
    val dhikrTitle: String,
    val delta: Int,
    val seq: Long,
)

data class TasbihMainUiState(
    val dhikrList: List<DhikrEntity> = emptyList(),
    val activeDhikr: DhikrEntity? = null,
    val settings: UserSettings = UserSettings(),
    val micStatus: MicStatus = MicStatus.Stopped,
    val rmsLevel: Float = 0f,
    val lastTranscript: String = "",
    val lastIncrementPulse: IncrementPulse? = null,
    val isSpeechAvailable: Boolean = true,
    val hasMicPermission: Boolean = false,
    val isLoaded: Boolean = false,
)

class TasbihViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TasbihDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val repository = TasbihRepository(database.tasbihDao(), settingsStore)
    private val voiceManager = VoiceRecognizerManager(application)
    private val feedbackPlayer = FeedbackPlayer(application)
    private val debounceTracker = DhikrDebounceTracker()

    private val _hasMicPermission = MutableStateFlow(false)
    private val _lastPulse = MutableStateFlow<IncrementPulse?>(null)
    private var pulseSeq = 0L

    private val _statsPeriod = MutableStateFlow(StatsPeriod.WEEKLY)
    val statsPeriod: StateFlow<StatsPeriod> = _statsPeriod.asStateFlow()

    private val _statsPeriodOffset = MutableStateFlow(0)
    val statsPeriodOffset: StateFlow<Int> = _statsPeriodOffset.asStateFlow()

    private val _selectedBarIndex = MutableStateFlow<Int?>(null)
    val selectedBarIndex: StateFlow<Int?> = _selectedBarIndex.asStateFlow()

    val uiState: StateFlow<TasbihMainUiState> = combine(
        repository.allDhikr,
        repository.userSettings,
        voiceManager.micStatus,
        voiceManager.rmsLevel,
        voiceManager.lastTranscript,
        _lastPulse,
        _hasMicPermission,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val list = values[0] as List<DhikrEntity>
        val settings = values[1] as UserSettings
        val micStatus = values[2] as MicStatus
        val rms = values[3] as Float
        val transcript = values[4] as String
        val pulse = values[5] as IncrementPulse?
        val hasPerm = values[6] as Boolean

        val active = list.firstOrNull { it.id == settings.selectedDhikrId } ?: list.firstOrNull()

        TasbihMainUiState(
            dhikrList = list,
            activeDhikr = active,
            settings = settings,
            micStatus = micStatus,
            rmsLevel = rms,
            lastTranscript = transcript,
            lastIncrementPulse = pulse,
            isSpeechAvailable = voiceManager.isAvailable,
            hasMicPermission = hasPerm,
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasbihMainUiState(isSpeechAvailable = voiceManager.isAvailable),
    )

    val statsState: StateFlow<PeriodStatsSummary> = combine(
        _statsPeriod,
        _statsPeriodOffset,
        repository.allEvents,
        repository.allDhikr,
    ) { period, offset, events, dhikrList ->
        StatsCalculator.compute(
            period = period,
            periodOffset = offset,
            allEvents = events,
            allDhikr = dhikrList,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatsCalculator.compute(
            period = StatsPeriod.WEEKLY,
            periodOffset = 0,
            allEvents = emptyList(),
            allDhikr = emptyList(),
        ),
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
        }
        observeSpeechTranscripts()
    }

    private fun observeSpeechTranscripts() {
        viewModelScope.launch {
            voiceManager.transcriptEvents.collect { event ->
                processTranscriptEvent(
                    candidates = event.candidates,
                    isFinal = event.isFinal,
                )
            }
        }
    }

    fun processTranscriptEvent(
        candidates: List<String>,
        isFinal: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val state = uiState.value
        val dhikrItems = state.dhikrList
        if (dhikrItems.isEmpty()) return

        val focusId = if (state.settings.autoDetectAll) null else state.activeDhikr?.id
        // Evaluate all hypotheses returned by SpeechRecognizer and pick the first/best matching one
        val rawMatches = candidates.asSequence()
            .map { text ->
                ArabicTextNormalizer.matchUtterance(
                    rawUtterance = text,
                    candidates = dhikrItems,
                    focusModeOnlyDhikrId = focusId,
                )
            }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        val filtered = debounceTracker.filterNewMatches(
            matches = rawMatches,
            nowMs = nowMs,
            cooldownMs = state.settings.cooldownMs,
            isFinalResult = isFinal,
        )
        for (match in filtered) {
            val dhikr = dhikrItems.firstOrNull { it.id == match.dhikr.id } ?: continue
            val newCount = dhikr.currentSessionCount + match.occurrenceCount
            val hitMilestone = dhikr.currentSessionCount < dhikr.targetCount &&
                newCount >= dhikr.targetCount

            viewModelScope.launch {
                repository.recordTasbih(
                    dhikr = dhikr,
                    delta = match.occurrenceCount,
                    source = TasbihEventEntity.SOURCE_VOICE,
                )
                // In auto-detect mode, smoothly switch the focal ring to the recognized Dhikr
                if (state.settings.autoDetectAll && state.settings.selectedDhikrId != dhikr.id) {
                    repository.setSelectedDhikrId(dhikr.id)
                }
            }
            pulseSeq++
            _lastPulse.value = IncrementPulse(
                dhikrTitle = dhikr.title,
                delta = match.occurrenceCount,
                seq = pulseSeq,
            )
            feedbackPlayer.triggerFeedback(
                hapticEnabled = state.settings.hapticEnabled,
                soundEnabled = state.settings.soundEnabled,
                isGoalMilestone = hitMilestone,
            )
        }
    }

    fun updateMicPermission(granted: Boolean) {
        _hasMicPermission.value = granted
    }

    fun toggleContinuousListening() {
        val status = uiState.value.micStatus
        if (status == MicStatus.Listening || status == MicStatus.Processing) {
            voiceManager.stopListening()
        } else {
            debounceTracker.beginNewSession()
            voiceManager.startListening(continuous = true)
        }
    }

    fun startHoldListening() {
        debounceTracker.beginNewSession()
        voiceManager.startListening(continuous = false)
    }

    fun stopListening() {
        voiceManager.stopListening()
    }

    fun incrementManual() {
        val state = uiState.value
        val active = state.activeDhikr ?: return
        val hitMilestone = active.currentSessionCount < active.targetCount &&
            active.currentSessionCount + 1 >= active.targetCount

        viewModelScope.launch {
            repository.recordTasbih(
                dhikr = active,
                delta = 1,
                source = TasbihEventEntity.SOURCE_MANUAL,
            )
        }
        pulseSeq++
        _lastPulse.value = IncrementPulse(
            dhikrTitle = active.title,
            delta = 1,
            seq = pulseSeq,
        )
        feedbackPlayer.triggerFeedback(
            hapticEnabled = state.settings.hapticEnabled,
            soundEnabled = state.settings.soundEnabled,
            isGoalMilestone = hitMilestone,
        )
    }

    fun selectDhikr(dhikrId: Long) {
        viewModelScope.launch {
            repository.setSelectedDhikrId(dhikrId)
        }
    }

    fun resetActiveSession() {
        val activeId = uiState.value.activeDhikr?.id ?: return
        viewModelScope.launch {
            repository.resetSession(activeId)
        }
    }

    fun updateDhikrTarget(dhikrId: Long, target: Int) {
        viewModelScope.launch {
            repository.updateTarget(dhikrId, target)
        }
    }

    fun toggleDhikrAutoDetect(dhikrId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoDetectEnabled(dhikrId, enabled)
        }
    }

    fun addCustomDhikr(title: String, synonymsCsv: String, targetCount: Int) {
        viewModelScope.launch {
            val newId = repository.addCustomDhikr(title, synonymsCsv, targetCount)
            repository.setSelectedDhikrId(newId)
        }
    }

    fun updateCustomDhikr(item: DhikrEntity, title: String, synonymsCsv: String, targetCount: Int) {
        viewModelScope.launch {
            repository.updateCustomDhikr(item, title, synonymsCsv, targetCount)
        }
    }

    fun deleteCustomDhikr(item: DhikrEntity) {
        viewModelScope.launch {
            val state = uiState.value
            repository.deleteCustomDhikr(item)
            if (state.settings.selectedDhikrId == item.id) {
                state.dhikrList.firstOrNull { it.id != item.id }?.let { fallback ->
                    repository.setSelectedDhikrId(fallback.id)
                }
            }
        }
    }

    fun setAutoDetectAll(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoDetectAll(enabled) }
    }

    fun setListenMode(mode: ListenMode) {
        voiceManager.stopListening()
        viewModelScope.launch { repository.setListenMode(mode) }
    }

    fun setCooldownMs(cooldownMs: Long) {
        viewModelScope.launch { repository.setCooldownMs(cooldownMs) }
    }

    fun setHapticEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticEnabled(enabled) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    // Statistics controls
    fun setStatsPeriod(period: StatsPeriod) {
        if (_statsPeriod.value != period) {
            _statsPeriod.value = period
            _statsPeriodOffset.value = 0
            _selectedBarIndex.value = null
        }
    }

    fun shiftStatsPeriod(delta: Int) {
        val next = (_statsPeriodOffset.value + delta).coerceAtMost(0)
        _statsPeriodOffset.value = next
        _selectedBarIndex.value = null
    }

    fun selectChartBar(index: Int?) {
        _selectedBarIndex.value = if (_selectedBarIndex.value == index) null else index
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
        feedbackPlayer.release()
    }
}

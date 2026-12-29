package com.github.iscle.gladendsp.ui.feature.sound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.iscle.gladendsp.di.DefaultDispatcher
import com.github.iscle.gladendsp.domain.dsp.FrequencyResponse
import com.github.iscle.gladendsp.domain.model.BiQuadFilter
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.ChannelLayout
import com.github.iscle.gladendsp.domain.model.CrossoverEdge
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.EqRange
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.crossoverEdge
import com.github.iscle.gladendsp.domain.model.withCrossover
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.repository.TuningSession
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/**
 * @property pair output pair being tuned, or [ChannelLayout.INPUT_EQ_PAIR].
 * @property side the single channel being tuned, null while both move together.
 * @property sidesDiffer the two channels of the pair are tuned differently.
 * @property curve what the visible tool does to the signal, in dB.
 * @property neighbours the same for the other pairs, for judging how they meet.
 */
data class SoundUiState(
    val model: DspModel = DspModel.Mode6to8,
    val pair: Int = 0,
    val side: Int? = null,
    val sidesDiffer: Boolean = false,
    val tool: Tool = Tool.Crossover,
    val filters: List<BiQuadFilter> = emptyList(),
    val highPass: Edge = Edge(FilterType.HighPass),
    val lowPass: Edge = Edge(FilterType.LowPass),
    val bands: List<EqBand> = emptyList(),
    val selectedBand: Int = 0,
    val frequenciesHz: DoubleArray = DoubleArray(0),
    val curve: DoubleArray = DoubleArray(0),
    val neighbours: Map<Int, DoubleArray> = emptyMap(),
) {
    enum class Tool { Crossover, Equalizer }

    /** @property slopes the slopes there are enough free filters for. */
    data class Edge(
        val type: FilterType,
        val current: CrossoverEdge? = null,
        val slopes: List<CrossoverSlope> = emptyList(),
    )

    val isInput: Boolean get() = pair == ChannelLayout.INPUT_EQ_PAIR
    val band: EqBand? get() = bands.getOrNull(selectedBand)
    val hasFreeFilter: Boolean get() = filters.any { !it.enabled }
}

@HiltViewModel
class SoundViewModel @Inject constructor(
    private val tuning: TuningRepository,
    @DefaultDispatcher cpu: CoroutineDispatcher,
) : ViewModel() {

    /** @property side an explicit choice of one channel; both are tuned otherwise, as long as they are equal. */
    private data class Selection(
        val pair: Int = 0,
        val side: Int? = null,
        val tool: SoundUiState.Tool = SoundUiState.Tool.Crossover,
        val band: Int = 0,
    )

    private val selection = MutableStateFlow(Selection())
    private val axis = FrequencyResponse.logAxis(CURVE_POINTS)

    val uiState: StateFlow<SoundUiState> =
        combine(tuning.session.filterNotNull().conflate(), selection) { session, selection -> session.toUiState(selection) }
            .flowOn(cpu)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundUiState())

    fun selectPair(pair: Int) = selection.update { it.copy(pair = pair, side = null, band = 0) }

    /** @param side null for both channels, which only takes effect when they are equal: see [copySide]. */
    fun selectSide(side: Int?) = selection.update { it.copy(side = side) }

    /** Gives both channels of the pair the tuning of [from] and goes on with both. */
    fun copySide(from: Int) {
        val pair = selection.value.pair
        tuning.edit { preset ->
            preset.editFilters(pair, 0..1) { preset.filters(pair, from) }
                .editEq(pair, 0..1) { preset.eq(pair, from) }
        }
        selectSide(null)
    }

    fun selectTool(tool: SoundUiState.Tool) = selection.update { it.copy(tool = tool) }

    fun selectBand(band: Int) = selection.update { it.copy(band = band) }

    /** Turns the high-pass or low-pass into [slope], or removes it when null. */
    fun setSlope(type: FilterType, slope: CrossoverSlope?) = editFilters { filters ->
        if (slope == null) {
            filters.map { if (it.enabled && it.type == type) BiQuadFilter() else it }
        } else {
            val frequency = filters.crossoverEdge(type)?.frequencyHz ?: defaultFrequency(type)
            filters.withCrossover(type, frequency, slope) ?: filters
        }
    }

    /** Moves the whole slope; filters set to different frequencies keep their ratio. */
    fun setEdgeFrequency(type: FilterType, frequencyHz: Int) = editFilters { filters ->
        val from = filters.crossoverEdge(type)?.frequencyHz ?: return@editFilters filters
        filters.map {
            if (it.enabled && it.type == type) {
                it.copy(frequencyHz = Math.round(it.frequencyHz.toDouble() * frequencyHz / from).toInt()).coerced()
            } else {
                it
            }
        }
    }

    fun setFilter(slot: Int, filter: BiQuadFilter) =
        editFilters { filters -> filters.mapIndexed { i, old -> if (i == slot) filter.coerced() else old } }

    fun removeFilter(slot: Int) = setFilter(slot, BiQuadFilter())

    fun applyTemplate(template: CrossoverTemplate) = tuning.edit(template::applyTo)

    fun setBand(band: Int, transform: (EqBand) -> EqBand) =
        editEq { bands -> bands.mapIndexed { i, old -> if (i == band) transform(old).coerced() else old } }

    fun setAllBandsEnabled(enabled: Boolean) = editEq { bands -> bands.map { it.copy(enabled = enabled) } }

    /** Flattens the equalizer and spreads its bands over [range]. */
    fun resetBands(range: EqRange) = editEq { range.frequencies(selection.value.pair).map { EqBand(frequencyHz = it) } }

    private fun editFilters(transform: (List<BiQuadFilter>) -> List<BiQuadFilter>) {
        val selection = selection.value
        tuning.edit { it.editFilters(selection.pair, it.sidesOf(selection), transform) }
    }

    private fun editEq(transform: (List<EqBand>) -> List<EqBand>) {
        val selection = selection.value
        tuning.edit { it.editEq(selection.pair, it.sidesOf(selection), transform) }
    }

    private fun Preset.sidesOf(selection: Selection): IntRange = when {
        selection.side != null -> selection.side..selection.side
        sidesDiffer(selection.pair) -> 0..0
        else -> ChannelLayout.sides(selection.pair)
    }

    private fun Preset.sidesDiffer(pair: Int): Boolean =
        pair != ChannelLayout.INPUT_EQ_PAIR &&
            (filters(pair, 0) != filters(pair, 1) || eq(pair, 0) != eq(pair, 1))

    private fun TuningSession.toUiState(selection: Selection): SoundUiState {
        val pair = selection.pair
        val isInput = pair == ChannelLayout.INPUT_EQ_PAIR
        val tool = if (isInput) SoundUiState.Tool.Equalizer else selection.tool
        val sides = preset.sidesOf(selection)
        val filters = if (isInput) emptyList() else preset.filters(pair, sides.first)
        val bands = preset.eq(pair, sides.first)
        val response = FrequencyResponse(sampleRateHz.toDouble(), axis)
        return SoundUiState(
            model = model,
            pair = pair,
            side = sides.first.takeIf { !isInput && sides.count() == 1 },
            sidesDiffer = preset.sidesDiffer(pair),
            tool = tool,
            filters = filters,
            highPass = filters.edge(FilterType.HighPass),
            lowPass = filters.edge(FilterType.LowPass),
            bands = bands,
            selectedBand = selection.band.coerceIn(bands.indices),
            frequenciesHz = axis,
            curve = response.of(if (tool == SoundUiState.Tool.Crossover) filters else bands.map { it.toBiQuad() }),
            neighbours = if (tool == SoundUiState.Tool.Crossover) {
                (model.outputPairs - pair).associateWith { response.of(preset.filters(it, 0)) }
            } else {
                emptyMap()
            },
        )
    }

    private fun List<BiQuadFilter>.edge(type: FilterType) = SoundUiState.Edge(
        type = type,
        current = crossoverEdge(type),
        slopes = CrossoverSlope.entries.filter { withCrossover(type, defaultFrequency(type), it) != null },
    )

    private companion object {
        const val CURVE_POINTS = 240

        /** Where a new slope starts: a safe guess for a midbass. */
        fun defaultFrequency(type: FilterType): Int = if (type == FilterType.HighPass) 80 else 2_500
    }
}

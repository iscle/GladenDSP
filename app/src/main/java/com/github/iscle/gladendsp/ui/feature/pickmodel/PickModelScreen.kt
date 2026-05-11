package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold

@Composable
fun PickModelScreen(
    onBack: () -> Unit,
    onModelChosen: () -> Unit,
    viewModel: PickModelViewModel = hiltViewModel(),
) {
    FeatureScaffold(
        title = "Choose a DSP",
        subtitle = "Use the editors without a device connected",
        onBack = onBack,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    "Pick the DSP variant you want to set up offline. Edits stay on " +
                        "this phone — sync to a real DSP later by pairing it from the " +
                        "Devices screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                ModelListCard(
                    models = viewModel.models,
                    onPick = { model -> viewModel.pick(model, onModelChosen) },
                )
            }
        }
    }
}

@Composable
private fun ModelListCard(models: List<DspModel>, onPick: (DspModel) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        models.forEachIndexed { index, model ->
            ModelRow(model = model, onClick = { onPick(model) })
            if (index < models.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(start = 84.dp))
            }
        }
    }
}

@Composable
private fun ModelRow(model: DspModel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(model.imageRes()),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.size(44.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                model.displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${model.inputChannels}-in / ${model.outputChannels}-out",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Per-model thumbnail. All variants currently share a placeholder until real
 * product art lands — adding `R.drawable.dsp_xxx` for any specific [DspModel]
 * and routing its [DspModel.key] here is the swap-in point.
 */
@DrawableRes
private fun DspModel.imageRes(): Int = R.drawable.ic_dsp_module

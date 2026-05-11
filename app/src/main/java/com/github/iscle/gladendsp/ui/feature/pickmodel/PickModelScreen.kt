package com.github.iscle.gladendsp.ui.feature.pickmodel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "Pick the DSP variant you want to set up offline. Edits stay on this phone — sync to a real DSP later by pairing it from the Devices screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            items(viewModel.models, key = { it.key }) { model ->
                ModelCard(model = model, onClick = { viewModel.pick(model, onModelChosen) })
            }
        }
    }
}

@Composable
private fun ModelCard(model: DspModel, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    model.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "${model.inputChannels}-in / ${model.outputChannels}-out",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (model.capabilities.supportsMixer) {
                        AssistChip(onClick = {}, label = { Text("Mixer") }, enabled = false)
                    }
                    if (model.capabilities.isPro) {
                        AssistChip(onClick = {}, label = { Text("Pro") }, enabled = false)
                    }
                    if (model.capabilities.is8V) {
                        AssistChip(onClick = {}, label = { Text("8V") }, enabled = false)
                    }
                }
            }
        }
    }
}

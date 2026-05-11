package com.github.iscle.gladendsp.ui.feature.wizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.ui.designsystem.FeatureScaffold
import kotlinx.coroutines.launch

@Composable
fun CrossoverWizardScreen(
    onBack: () -> Unit,
    viewModel: CrossoverWizardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.toast) {
        val toast = state.toast ?: return@LaunchedEffect
        scope.launch { snackbar.showSnackbar(toast); viewModel.dismissToast() }
    }

    FeatureScaffold(
        title = "Crossover wizard",
        subtitle = "Starting points for common active setups",
        onBack = onBack,
    ) { innerPadding ->
        Column(
            Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Picking one rewrites the filter slots on the active preset; other settings " +
                    "(levels, delays, EQ, mixer) stay as you left them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!state.isConnected) {
                Text(
                    "Not connected — applying a template will save locally and sync on next connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.templates.forEach { template ->
                TemplateCard(
                    template = template,
                    busy = state.isApplying,
                    onApply = { viewModel.apply(template) },
                )
            }

            SnackbarHost(snackbar)
        }
    }
}

@Composable
private fun TemplateCard(template: CrossoverTemplate, busy: Boolean, onApply: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(template.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(template.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (busy) CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                Button(onClick = onApply, enabled = !busy) { Text("Apply") }
            }
        }
    }
}

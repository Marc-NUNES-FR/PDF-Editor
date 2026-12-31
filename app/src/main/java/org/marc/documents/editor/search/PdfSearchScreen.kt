package org.marc.documents.editor.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfSearchScreen(
    viewModel: PdfSearchViewModel,
    onNavigateBack: () -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Retour")
                    }
                },
                title = {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::updateQuery,
                        placeholder = { Text("Rechercher dans le document...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                actions = {
                    val counter = if (state.matches.isEmpty()) "0 / 0"
                    else "${state.activeMatchIndex + 1} / ${state.matches.size}"
                    Text(counter, style = MaterialTheme.typography.labelMedium)

                    IconButton(onClick = viewModel::previousMatch) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Précédent")
                    }
                    IconButton(onClick = viewModel::nextMatch) {
                        Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Suivant")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.matchCase,
                    onClick = viewModel::toggleMatchCase,
                    label = { Text("Respecter la casse") }
                )
                FilterChip(
                    selected = state.wholeWord,
                    onClick = viewModel::toggleWholeWord,
                    label = { Text("Mot entier") }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(state.matches) { index, match ->
                    val isActive = index == state.activeMatchIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (isActive) MaterialTheme.colorScheme.surfaceContainerLow
                                else Color.Transparent
                            )
                            .clickable {
                                viewModel.selectMatch(index)
                                onJumpToPage(match.pageIndex)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "Page ${match.pageIndex + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildAnnotatedString {
                                append(match.snippet.substring(0, match.matchStart))
                                withStyle(SpanStyle(background = Color(0x66EAB308))) {
                                    append(match.snippet.substring(match.matchStart, match.matchEnd))
                                }
                                append(match.snippet.substring(match.matchEnd))
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

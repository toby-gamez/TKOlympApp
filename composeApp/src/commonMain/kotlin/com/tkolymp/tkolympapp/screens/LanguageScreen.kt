package com.tkolymp.tkolympapp.screens

import com.tkolymp.tkolympapp.components.PlatformTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.ExperimentalMaterial3Api
import com.tkolymp.tkolympapp.components.Icon
import androidx.compose.material3.MaterialTheme
import com.tkolymp.tkolympapp.components.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.shared.language.AppLanguage
import com.tkolymp.shared.language.AppStrings
import com.tkolymp.shared.viewmodels.LanguageViewModel
import com.tkolymp.tkolympapp.components.ErrorBanner
import com.tkolymp.tkolympapp.components.GroupedCheckmark
import com.tkolymp.tkolympapp.components.GroupedRow
import com.tkolymp.tkolympapp.components.GroupedSection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageScreen(onBack: () -> Unit = {}) {
    val viewModel = viewModel { LanguageViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    Scaffold(
        topBar = {
            PlatformTopBar(title = AppStrings.current.otherScreen.languages, onBack = onBack)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.Top
        ) {
            state.error?.let { error ->
                ErrorBanner(error = error)
            }

            // Single-choice list: one grouped card, checkmark on the active language.
            GroupedSection(footer = AppStrings.current.languageScreen.selectLanguage) {
                AppLanguage.entries.forEach { language ->
                    val isSelected = state.selectedLanguage == language
                    item {
                        GroupedRow(
                            title = language.nativeName,
                            subtitle = if (language.isBrainrot) "no cap fr fr skibidi rizz" else null,
                            modifier = Modifier.semantics { selected = isSelected },
                            onClick = { viewModel.selectLanguage(language) },
                            leading = {
                                if (language.isBrainrot) {
                                    Icon(
                                        imageVector = Icons.Filled.Psychology,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                } else {
                                    Text(text = language.flagEmoji, fontSize = 24.sp)
                                }
                            },
                            trailing = {
                                if (isSelected) GroupedCheckmark(AppStrings.current.dialogs.selected)
                            }
                        )
                    }
                }
            }
        }
    }
}

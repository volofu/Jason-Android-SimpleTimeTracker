package com.example.util.simpletimetracker.feature_dialogs.typesSelection.viewData

data class TypesSelectionDialogViewData(
    val title: String,
    val subtitle: String,
    val isButtonsVisible: Boolean,
    // Empty - not visible.
    val showExcludedTypesButtonText: String = "",
    val selectNoneButtonText: String = "",
)
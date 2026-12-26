package com.example.util.simpletimetracker.core.interactor

import com.example.util.simpletimetracker.core.R
import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.base.CurrentTimestampProvider
import com.example.util.simpletimetracker.domain.deskMode.interactor.DeskModeInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.navigation.Router
import com.example.util.simpletimetracker.navigation.params.screen.TypesSelectionDialogParams
import javax.inject.Inject

/**
 * Turns desk mode off and starts the activity that is set for this.
 * If it was never set, asks for it first.
 */
class DeskModeOffInteractor @Inject constructor(
    private val router: Router,
    private val resourceRepo: ResourceRepo,
    private val prefsInteractor: PrefsInteractor,
    private val deskModeInteractor: DeskModeInteractor,
    private val currentTimestampProvider: CurrentTimestampProvider,
) {

    /**
     * @param owner screen that will receive the result of the selection.
     * Returns false if activity was asked for, [onDataSelected] should be called after that.
     */
    suspend fun turnOff(owner: String): Boolean {
        val timeOff = currentTimestampProvider.get()
        deskModeInteractor.disable()
        return if (prefsInteractor.getDeskModeOffTypeChosen()) {
            deskModeInteractor.startOffActivity(timeOff)
            true
        } else {
            showSelection(getTag(owner) + timeOff)
            false
        }
    }

    /**
     * Returns true if it was a selection requested by [turnOff].
     */
    suspend fun onDataSelected(owner: String, tag: String?, dataIds: List<Long>): Boolean {
        val prefix = getTag(owner)
        if (tag == null || !tag.startsWith(prefix)) return false
        val timeOff = tag.removePrefix(prefix).toLongOrNull() ?: return false
        saveActivity(dataIds)
        // Could have been turned on again in the meantime.
        if (!deskModeInteractor.isEnabled()) deskModeInteractor.startOffActivity(timeOff)
        return true
    }

    fun showSelection(tag: String) {
        TypesSelectionDialogParams(
            tag = tag,
            title = resourceRepo.getString(R.string.desk_mode_off_activity),
            subtitle = resourceRepo.getString(R.string.desk_mode_off_activity_dialog_hint),
            type = TypesSelectionDialogParams.Type.Activity,
            selectedTypeIds = emptyList(),
            selectedTagValues = emptyList(),
            selectedTagValueOnStart = emptyList(),
            isMultiSelectAvailable = false,
            idsShouldBeVisible = emptyList(),
            showHints = false,
            allowTagValueSelection = false,
            selectNoneButtonText = resourceRepo.getString(R.string.desk_mode_off_activity_none),
        ).let(router::navigate)
    }

    /**
     * Empty list - no activity should be started.
     */
    suspend fun saveActivity(dataIds: List<Long>) {
        prefsInteractor.setDeskModeOffTypeId(dataIds.firstOrNull() ?: 0L)
        prefsInteractor.setDeskModeOffTypeChosen(true)
    }

    private fun getTag(owner: String): String = "DESK_MODE_OFF_${owner}_"
}

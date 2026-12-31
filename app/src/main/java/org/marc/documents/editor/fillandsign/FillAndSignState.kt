package org.marc.documents.editor.fillandsign

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class FillSignTool(val label: String) {
    SIGNATURE("Signature"),
    TEXT("Texte"),
    FORM_TEXT("Champ texte"),
    DATE("Date"),
    CHECK("Case cochée"),
    CROSS("Croix"),
    RADIO("Bouton radio"),
    STAMP("Timbres"),
    IMAGE("Image")
}

enum class StampShape { RECTANGLE, TAG_LEFT, TAG_RIGHT }

data class StampPreset(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val backgroundColor: Color,
    val contentColor: Color,
    val shape: StampShape = StampShape.RECTANGLE,
    val includeDate: Boolean = false,
    val includeTime: Boolean = false,
    val isCustom: Boolean = false
)

data class SignatureProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String
)

data class FillAndSignUiState(
    val selectedTool: FillSignTool = FillSignTool.SIGNATURE,
    val signatures: List<SignatureProfile> = emptyList(),
    val activeSignatureId: String? = null,
    val showSignaturePopover: Boolean = false,
    val standardStamps: List<StampPreset> = defaultStandardStamps(),
    val customStamps: List<StampPreset> = emptyList(),
    val activeStamp: StampPreset? = null,
    val showStampsDialog: Boolean = false,
    val showCustomStampDialog: Boolean = false
)

fun defaultStandardStamps(): List<StampPreset> = listOf(
    StampPreset("approved", "APPROUVÉ", Color(0xFFDCEFD8), Color(0xFF2E6B24)),
    StampPreset("as_is", "TEL QUEL", Color(0xFFE3EBFF), Color(0xFF1A47D6)),
    StampPreset("completed", "TERMINÉ", Color(0xFFDCEFD8), Color(0xFF2E6B24)),
    StampPreset("confidential", "CONFIDENTIEL", Color(0xFFE3EBFF), Color(0xFF1A47D6)),
    StampPreset("draft", "BROUILLON", Color(0xFFE3EBFF), Color(0xFF1A47D6)),
    StampPreset("expired", "EXPIRÉ", Color(0xFFFFDAD6), Color(0xFF93000A)),
    StampPreset("final", "FINAL", Color(0xFFDCEFD8), Color(0xFF2E6B24)),
    StampPreset("not_approved", "NON APPROUVÉ", Color(0xFFFFDAD6), Color(0xFF93000A)),
    StampPreset("sold", "VENDU", Color(0xFFE3EBFF), Color(0xFF1A47D6)),
    StampPreset("void", "NUL", Color(0xFFFFDAD6), Color(0xFF93000A)),
    StampPreset("sign_here", "SIGNEZ ICI", Color(0xFFDC2626), Color(0xFFFFFFFF), StampShape.TAG_LEFT),
    StampPreset("witness", "TÉMOIN", Color(0xFFFEF08A), Color(0xFF111827), StampShape.TAG_LEFT)
)

class FillAndSignViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(FillAndSignUiState())
    val uiState: StateFlow<FillAndSignUiState> = _uiState.asStateFlow()

    fun selectTool(tool: FillSignTool) {
        _uiState.update { state ->
            state.copy(
                selectedTool = tool,
                showSignaturePopover = tool == FillSignTool.SIGNATURE,
                showStampsDialog = tool == FillSignTool.STAMP
            )
        }
    }

    fun selectStamp(stamp: StampPreset) {
        _uiState.update { it.copy(activeStamp = stamp, showStampsDialog = false) }
    }

    fun saveCustomStamp(
        text: String,
        bgColor: Color,
        fgColor: Color,
        shape: StampShape,
        includeDate: Boolean,
        includeTime: Boolean
    ) {
        val created = StampPreset(
            text = text,
            backgroundColor = bgColor,
            contentColor = fgColor,
            shape = shape,
            includeDate = includeDate,
            includeTime = includeTime,
            isCustom = true
        )
        _uiState.update { state ->
            state.copy(
                customStamps = state.customStamps + created,
                activeStamp = created,
                showCustomStampDialog = false
            )
        }
    }

    fun setShowSignaturePopover(show: Boolean) {
        _uiState.update { it.copy(showSignaturePopover = show) }
    }

    fun setShowStampsDialog(show: Boolean) {
        _uiState.update { it.copy(showStampsDialog = show) }
    }

    fun setShowCustomStampDialog(show: Boolean) {
        _uiState.update { it.copy(showCustomStampDialog = show, showStampsDialog = false) }
    }
}

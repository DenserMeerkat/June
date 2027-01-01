package com.denser.june.presentation.components.journal

data class ItemActions(
    val onRemoveMedia: (String) -> Unit = {},
    val onOpenItems: (() -> Unit)? = null,
    val itemsLabelRes: Int = com.denser.june.core.R.string.items,
    val itemsIconRes: Int = com.denser.june.core.R.drawable.view_carousel_24px,
    val onMediaClick: ((String) -> Unit)? = {},
    val onMediaLongClick: ((String) -> Unit)? = null,
    val onMediaInfo: ((String) -> Unit)? = null,
    val onRemoveSong: () -> Unit = {},
    val onSongSheetToggle: (Boolean) -> Unit = {},
    val onTrimSong: () -> Unit = {},
    val onEditJournalSong: () -> Unit = {},
    val onRemoveLocation: () -> Unit = {},
    val onLocationDialogToggle: (Boolean) -> Unit = {},
    val onAudioClick: (String?) -> Unit = {},
    val onRemoveAudio: ((String) -> Unit)? = null
)

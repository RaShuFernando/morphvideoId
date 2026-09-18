/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.broadcast

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.parametersMatch
import app.morphe.patcher.string

/**
 * Matches the method called with the player response model when a new track loads in YouTube Music.
 * Parameters are (playerResponseModel, videoId).
 */
internal object VideoIdFingerprint : Fingerprint(
    filters = listOf(
        string("Null initialPlayabilityStatus")
    ),
    custom = { method, _ ->
        parametersMatch(
            method.parameters,
            listOf("L", "Ljava/lang/String;")
        ) || parametersMatch(
            method.parameters,
            listOf("L", "Ljava/lang/String;", "Z")
        )
    }
)

/**
 * Matches the SubtitleController class in YouTube Music via the AUTO_TRANSLATE_CAPTIONS_OPTION constant.
 */
internal object SubtitleControllerFingerprint : Fingerprint(
    filters = listOf(
        string("AUTO_TRANSLATE_CAPTIONS_OPTION")
    )
)

/**
 * Matches the SubtitleTrack class in YouTube Music via the DISABLE_CAPTIONS_OPTION constant.
 */
internal object SubtitleTrackFingerprint : Fingerprint(
    filters = listOf(
        string("DISABLE_CAPTIONS_OPTION")
    )
)

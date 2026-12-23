/*
 * Copyright 2026 RaShuFernando.
 * https://github.com/RaShuFernando/morphvideoId
 *
 * Bundles the official Morphe Third-party lyrics patch and its provider set.
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.patches.music.lyrics

import app.morphe.patcher.patch.Patch
import app.morphe.patcher.patch.patch
import app.morphe.patches.music.broadcast.Constants.COMPATIBILITY_YOUTUBE_MUSIC

private const val OFFICIAL_LYRICS_PATCH_CLASS =
    "app.morphe.patches.music.layout.lyrics.LyricsPatchKt"

/**
 * The official Morphe Third-party lyrics patch is merged into this bundle at build time.
 * Resolve it by name so this source tree does not need the official patch sources on its
 * compile classpath.
 */
private fun officialLyricsPatch(): Patch {
    val patchClass = Class.forName(OFFICIAL_LYRICS_PATCH_CLASS)
    return patchClass.getMethod("getLyricsPatch").invoke(null) as Patch
}

@Suppress("unused")
val lyricsProvidersPatch = patch(
    name = "Third-party lyrics providers",
    description = "Adds synced lyrics from 23 providers with word-sync karaoke, translation, " +
        "romanization, ruby, fullscreen, sharing and offline dictionaries. " +
        "Bundled from official Morphe Patches v2.7.0. Enable this when using this bundle " +
        "standalone; do not enable it together with the official Third-party lyrics patch.",
    // Disabled by default so adding this bundle alongside the official Morphe Patches
    // source does not enable the lyrics patch twice.
    default = false,
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(officialLyricsPatch())
}

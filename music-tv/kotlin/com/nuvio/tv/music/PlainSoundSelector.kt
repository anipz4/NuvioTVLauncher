package com.nuvio.tv.music

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection

/**
 * Music's choice of sound. YouTube sends a song's or a video's sound up to three times: as it was made, with its loud
 * parts evened down ("251-drc"), and with voices raised ("251-vb"). They count as the same track, so the evened one
 * could play, which made a nuTube video softer once its sound went on behind a turned-off screen.
 */
@UnstableApi
internal class PlainSoundSelector(context: Context) : DefaultTrackSelector(context) {
    override fun selectAllTracks(
        mappedTrackInfo: MappedTrackInfo,
        rendererFormatSupports: Array<out Array<out IntArray>>,
        rendererMixedMimeTypeAdaptationSupports: IntArray,
        params: Parameters
    ): Array<ExoTrackSelection.Definition?> {
        for (renderer in 0 until mappedTrackInfo.rendererCount) {
            if (mappedTrackInfo.getRendererType(renderer) != C.TRACK_TYPE_AUDIO) continue
            val groups = mappedTrackInfo.getTrackGroups(renderer)
            for (at in 0 until groups.length) {
                val ids = List(groups[at].length) { groups[at].getFormat(it).id }
                changedSounds(ids).forEach { rendererFormatSupports[renderer][at][it] = RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE) }
            }
        }
        return super.selectAllTracks(mappedTrackInfo, rendererFormatSupports, rendererMixedMimeTypeAdaptationSupports, params)
    }
}

/** Which of a track's versions ([ids]) YouTube changed; none when there is nothing else to play. */
internal fun changedSounds(ids: List<String?>): List<Int> {
    val changed = ids.indices.filter { at -> ids[at]?.lowercase().orEmpty().let { it.endsWith("-drc") || it.endsWith("-vb") } }
    return changed.takeIf { it.size < ids.size }.orEmpty()
}

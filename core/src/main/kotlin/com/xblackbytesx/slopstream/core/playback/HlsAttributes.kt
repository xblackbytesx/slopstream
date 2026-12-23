package com.xblackbytesx.slopstream.core.playback

/** The attribute list of an HLS tag: `#EXT-X-TAG:KEY=value,KEY="quoted, with commas"`. */
object HlsAttributes {
    private val PAIR = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")

    fun of(line: String): Map<String, String> = PAIR.findAll(line.substringAfter(':'))
        .associate { m -> m.groupValues[1] to m.groupValues[2].removeSurrounding("\"") }
}

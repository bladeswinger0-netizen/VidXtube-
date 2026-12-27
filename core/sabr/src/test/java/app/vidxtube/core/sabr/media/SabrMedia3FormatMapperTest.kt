package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.manifest.SabrManifestFormat
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.*
import org.junit.Test

class SabrMedia3FormatMapperTest {
    @Test fun mapsAudioAndVideoMetadataIntoAndroidIndependentSpecs() {
        val video = SabrManifestFormat(SabrFormatId(137), "video/mp4; codecs=avc1.640028", "avc1.640028", 1920,1080,3000000,"hd1080","1080p",null,null,null,null,10000,0,740,741,1120,false)
        val audio = SabrManifestFormat(SabrFormatId(140), "audio/mp4", "mp4a.40.2", null,null,128000,"tiny",null,"en","en",2,44100,10000,0,630,631,850,false)

        val vf = SabrMedia3FormatMapper.toSpec(video)!!
        val af = SabrMedia3FormatMapper.toSpec(audio)!!

        assertEquals("video/mp4", vf.sampleMimeType)
        assertEquals(1920, vf.width)
        assertEquals(1080, vf.height)
        assertEquals(3000000, vf.bitrate)
        assertEquals("avc1.640028", vf.codecs)
        assertEquals("audio/mp4", af.sampleMimeType)
        assertEquals(2, af.channelCount)
        assertEquals(44100, af.sampleRate)
        assertEquals("en", af.language)
        assertNull(SabrMedia3FormatMapper.toSpec(video.copy(mimeType=null)))
        assertNull(SabrMedia3FormatMapper.toSpec(video.copy(mimeType="not-a-mime")))
    }

    @Test fun filtersAudioAndVideoCatalogWithoutMixingTracks() {
        val video = SabrManifestFormat(SabrFormatId(137), "video/mp4", "avc1", 1280,720,1000000,null,null,null,null,null,null,1000,null,null,null,null,false)
        val audio = SabrManifestFormat(SabrFormatId(140), "audio/mp4", "mp4a", null,null,128000,null,null,null,"en",2,44100,1000,null,null,null,null,false)
        val unknown = SabrManifestFormat(SabrFormatId(18), null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,null,false)

        assertTrue(video.isVideo)
        assertTrue(audio.isAudio)
        assertFalse(unknown.isVideo)
        assertFalse(unknown.isAudio)
        assertEquals(listOf(video), listOf(video,audio,unknown).filter { it.isVideo })
        assertEquals(listOf(audio), listOf(video,audio,unknown).filter { it.isAudio })
    }
}

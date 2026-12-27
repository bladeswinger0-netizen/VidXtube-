package app.vidxtube.core.sabr.media

import app.vidxtube.core.sabr.manifest.SabrManifestFormat
import app.vidxtube.core.sabr.protocol.SabrFormatId
import org.junit.Assert.*
import org.junit.Test

class SabrMedia3FormatMapperTest {
    @Test fun mapsAudioAndVideoMetadataIntoMedia3Formats() {
        val video = SabrManifestFormat(SabrFormatId(137), "video/mp4; codecs=avc1.640028", "avc1.640028", 1920,1080,3000000,"hd1080","1080p",null,null,null,null,10000,0,740,741,1120,false)
        val audio = SabrManifestFormat(SabrFormatId(140), "audio/mp4", "mp4a.40.2", null,null,128000,"tiny",null,"en","en",2,44100,10000,0,630,631,850,false)
        val vf = SabrMedia3FormatMapper.toFormat(video)!!; val af = SabrMedia3FormatMapper.toFormat(audio)!!
        assertEquals("video/mp4", vf.sampleMimeType); assertEquals(1920, vf.width)
        assertEquals("audio/mp4", af.sampleMimeType); assertEquals(2, af.channelCount)
        assertNull(SabrMedia3FormatMapper.toFormat(video.copy(mimeType=null)))
    }
}

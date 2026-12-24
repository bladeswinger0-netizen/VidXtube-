package app.vidxtube.core.extractor
import java.net.URI
import java.util.Locale
/** Accept only canonical YouTube watch, Shorts, share, and embed hosts. */
object YouTubeUrlValidator {
 private val allowedHosts=setOf("youtube.com","www.youtube.com","m.youtube.com","music.youtube.com","youtu.be","youtube-nocookie.com","www.youtube-nocookie.com")
 fun isValid(url:String):Boolean=runCatching {
  val value=url.trim()
  if(value.isEmpty()||value.length>4096)return false
  val uri=URI(value)
  val scheme=uri.scheme?.lowercase(Locale.ROOT)?:return false
  if(scheme!="https"&&scheme!="http")return false
  if(uri.rawUserInfo!=null||uri.host==null)return false
  if(uri.host.lowercase(Locale.ROOT).trimEnd('.') !in allowedHosts)return false
  val port=uri.port
  if(port!=-1&&port!=(if(scheme=="https")443 else 80))return false
  !uri.rawPath.isNullOrBlank()
 }.getOrDefault(false)
 fun requireValid(url:String){require(isValid(url)){"Enter a valid YouTube video, Shorts, or share URL."}}
}

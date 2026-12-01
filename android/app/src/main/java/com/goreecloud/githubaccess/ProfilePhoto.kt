package com.goreecloud.githubaccess

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal const val PHOTO_LIMIT=8*1024*1024
internal fun githubPhotoUrl(accountId:Long,avatarUrl:String):String? {
 if(accountId<=0)return null
 val uri=runCatching{URI(avatarUrl)}.getOrNull()?:return null
 if(uri.scheme!="https"||uri.host!="avatars.githubusercontent.com"||uri.port!=-1||uri.rawUserInfo!=null||uri.rawFragment!=null||uri.rawPath!="/u/$accountId")return null
 // Never forward arbitrary query parameters, credentials or a supplied redirect.
 return "https://avatars.githubusercontent.com/u/$accountId?v=4&s=384"
}
internal fun boundedPhotoBytes(input:InputStream):ByteArray{
 val output=ByteArrayOutputStream()
 val buffer=ByteArray(8192)
 while(true){val n=input.read(buffer);if(n<0)break;if(n==0)continue;require(output.size()+n<=PHOTO_LIMIT){"Photo exceeds 8 MiB"};output.write(buffer,0,n)}
 return output.toByteArray()
}
internal fun decodeProfilePhoto(bytes:ByteArray):Bitmap {
 require(bytes.isNotEmpty()&&bytes.size<=PHOTO_LIMIT){"Photo is empty or too large"}
 val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
 BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
 require(bounds.outMimeType in setOf("image/jpeg","image/png","image/webp")&&bounds.outWidth in 1..8192&&bounds.outHeight in 1..8192&&bounds.outWidth.toLong()*bounds.outHeight<=32_000_000){"Choose a JPEG, PNG or WebP photo within 32 megapixels"}
 var sample=1
 while(maxOf(bounds.outWidth,bounds.outHeight)/sample>768)sample*=2
 val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})?:error("Unable to decode photo")
 val ratio=minOf(1f,384f/maxOf(decoded.width,decoded.height))
 val scaled=Bitmap.createScaledBitmap(decoded,maxOf(1,(decoded.width*ratio).toInt()),maxOf(1,(decoded.height*ratio).toInt()),true)
 if(decoded!==scaled)decoded.recycle()
 return scaled
}
internal class ProfilePhotoStore(context:Context){
 private val app=context.applicationContext
 private fun file(id:Long):AtomicFile{require(id>0);return AtomicFile(File(app.filesDir,"profile-photo-$id.jpg"))}
 fun local(id:Long):Bitmap?{
  val f=file(id)
  if(!f.baseFile.exists())return null
  return f.openRead().use{decodeProfilePhoto(boundedPhotoBytes(it))}
 }
 fun choose(id:Long,uri:Uri):Bitmap{
  require(uri.scheme=="content"){"Choose a photo using the Android photo picker"}
  val bytes=app.contentResolver.openInputStream(uri)?.use(::boundedPhotoBytes)?:error("Cannot open selected photo")
  val bitmap=decodeProfilePhoto(bytes)
  val out=ByteArrayOutputStream()
  check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,out)&&out.size()<=512*1024){"Unable to save resized photo"}
  val f=file(id);val stream=f.startWrite()
  try{stream.write(out.toByteArray());f.finishWrite(stream)}catch(e:Exception){f.failWrite(stream);throw e}
  return bitmap
 }
 fun reset(id:Long){val f=file(id);f.delete();check(!f.baseFile.exists()){"Unable to remove custom photo"}}
 fun remote(id:Long,avatarUrl:String):Bitmap?{
  val address=githubPhotoUrl(id,avatarUrl)?:return null
  val c=URL(address).openConnection() as HttpURLConnection
  try{
   c.instanceFollowRedirects=false;c.connectTimeout=8000;c.readTimeout=8000;c.useCaches=false
   c.setRequestProperty("Accept","image/jpeg,image/png,image/webp")
   require(c.responseCode==200&&c.contentLengthLong<=PHOTO_LIMIT){"GitHub avatar unavailable"}
   require(c.contentType?.substringBefore(';') in setOf("image/jpeg","image/png","image/webp")){"Unsupported GitHub photo"}
   return c.inputStream.use{decodeProfilePhoto(boundedPhotoBytes(it))}
  }finally{c.disconnect()}
 }
}

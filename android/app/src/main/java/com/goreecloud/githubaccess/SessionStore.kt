package com.goreecloud.githubaccess

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** No plaintext token on disk. The non-exportable key is local to this Android installation. */
internal class SessionStore(context:Context, namespace:String="github_session_v1", private val limit:Int=4096) {
 private val prefs=context.applicationContext.getSharedPreferences(namespace,Context.MODE_PRIVATE)
 private val alias="goreecloud.githubaccess.session."+namespace
 private fun key(create:Boolean):SecretKey {
  val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (ks.getKey(alias,null) as? SecretKey)?.let{return it}
  check(create){"Session key unavailable"}
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setKeySize(256).setRandomizedEncryptionRequired(true).build())
  }.generateKey()
 }
 fun load():String {
  val packed=prefs.getString("sealed",null)?:return ""
  val parts=packed.split(":");check(parts.size==2)
  val decoder=Base64.getDecoder()
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,decoder.decode(parts[0])))
  cipher.updateAAD(alias.toByteArray(Charsets.UTF_8))
  return cipher.doFinal(decoder.decode(parts[1])).toString(Charsets.UTF_8)
 }
 fun save(token:String) {
  require(token.isNotBlank()&&token.length<=limit)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding")
  cipher.init(Cipher.ENCRYPT_MODE,key(true))
  cipher.updateAAD(alias.toByteArray(Charsets.UTF_8))
  val encoder=Base64.getEncoder()
  val packed=encoder.encodeToString(cipher.iv)+":"+encoder.encodeToString(cipher.doFinal(token.toByteArray(Charsets.UTF_8)))
  check(prefs.edit().putString("sealed",packed).commit()){"Unable to save encrypted session"}
 }
 fun clear() {
  // Remove key first so an old ciphertext cannot be decrypted even if storage removal fails.
  val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  if(ks.containsAlias(alias))ks.deleteEntry(alias)
  check(prefs.edit().remove("sealed").commit()){"Unable to remove encrypted session"}
 }
}

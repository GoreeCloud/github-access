package com.goreecloud.githubaccess

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class ProfilePhotoTest {
 @Test fun canonicalAvatarDoesNotForwardQuery(){
  assertEquals("https://avatars.githubusercontent.com/u/42?v=4&s=384",githubPhotoUrl(42,"https://avatars.githubusercontent.com/u/42?v=4&extra=ignored"))
 }
 @Test fun rejectsOtherOriginsPathsAndAccountIds(){
  for(url in listOf("http://avatars.githubusercontent.com/u/42","https://avatars.githubusercontent.com.evil.invalid/u/42","https://avatars.githubusercontent.com/u/43","https://evil@avatars.githubusercontent.com/u/42","https://avatars.githubusercontent.com:444/u/42","https://avatars.githubusercontent.com/u/42#other","https://avatars.githubusercontent.com/u/42/../42"))assertNull(url,githubPhotoUrl(42,url))
  assertNull(githubPhotoUrl(0,"https://avatars.githubusercontent.com/u/0"))
 }
 @Test fun byteLimitIsEnforced(){
  assertArrayEquals(byteArrayOf(1,2),boundedPhotoBytes(ByteArrayInputStream(byteArrayOf(1,2))))
  assertThrows(IllegalArgumentException::class.java){boundedPhotoBytes(ByteArrayInputStream(ByteArray(PHOTO_LIMIT+1)))}
 }
}

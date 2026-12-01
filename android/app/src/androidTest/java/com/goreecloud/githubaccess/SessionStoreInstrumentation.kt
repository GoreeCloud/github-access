package com.goreecloud.githubaccess

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.os.Bundle

/** Isolated synthetic credential test. Never touches the actual sign-in namespace. */
class SessionStoreInstrumentation:Instrumentation(){
 override fun onCreate(arguments:Bundle?){super.onCreate(arguments);start()}
 override fun onStart(){
  val namespace="github_session_instrumentation_fixture"
  val fixture="synthetic_fixture_only"
  val store=SessionStore(targetContext,namespace)
  val result=Bundle()
  try{
   store.clear();check(store.load().isEmpty())
   store.save(fixture)
   val encrypted=targetContext.getSharedPreferences(namespace,Context.MODE_PRIVATE).getString("sealed",null)!!
   check(!encrypted.contains(fixture));check(SessionStore(targetContext,namespace).load()==fixture)
   store.clear();check(SessionStore(targetContext,namespace).load().isEmpty())
   result.putString("stream","PASS Android Keystore encrypted save, independent restore and logout\n")
   finish(Activity.RESULT_OK,result)
  }catch(e:Exception){
   runCatching{store.clear()};result.putString("stream","FAIL Android Keystore fixture: "+e.javaClass.simpleName+"\n");finish(Activity.RESULT_CANCELED,result)
  }
 }
}

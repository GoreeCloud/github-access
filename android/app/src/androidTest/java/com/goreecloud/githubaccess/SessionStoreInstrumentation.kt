package com.goreecloud.githubaccess

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.os.Bundle

/**
 * Isolated synthetic credential test. Never touches the actual sign-in namespace.
 * With `-e person made-up`, it only puts a made-up GoreeCloud account in place on an empty emulator, so that the second step can be tried.
 */
class SessionStoreInstrumentation:Instrumentation(){
 private var person=false
 override fun onCreate(arguments:Bundle?){super.onCreate(arguments);person=arguments?.getString("person")=="made-up";start()}
 override fun onStart(){
  if(person){
   val people=IdentityStore(targetContext);val result=Bundle()
   check(people.grant==null){"Somebody is signed in"}
   val issuer="https://identity.invalid/realms/personal"
   people.grant=Grant(Identity(issuer,"$issuer/a","$issuer/t","$issuer/r","$issuer/k"),"made-up","made-up","made-up",System.currentTimeMillis()+3600_000,"made-up")
   result.putString("stream","PASS a made-up person is in place\n");finish(Activity.RESULT_OK,result);return
  }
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

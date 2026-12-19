#!/usr/bin/env python3
"""Run production Spotify playback/provider gates with counted synthetic host bindings."""
import hashlib
import subprocess
from regression_runtime import ROOT, REPORTS, java_tool

work = REPORTS / "module-hook-cache"
classes = work / "classes"
classes.mkdir(parents=True, exist_ok=True)
module = ROOT / "spotify-module/src/main/java/dev/ivlyrics/spotify"
sources = {
"android/os/Looper.java": '''package android.os;
public final class Looper { static final Looper MAIN=new Looper(); static boolean main=true;
 public static Looper getMainLooper(){return MAIN;} public static Looper myLooper(){return main?MAIN:null;} }''',
"android/os/Handler.java": '''package android.os;
import java.util.ArrayDeque;
public final class Handler { static final ArrayDeque<Runnable> TASKS=new ArrayDeque<>();
 public Handler(Looper ignored){} public boolean post(Runnable r){TASKS.add(r);return true;}
 public boolean postDelayed(Runnable r,long delay){return true;} public void removeCallbacks(Runnable r){TASKS.remove(r);}
 public static void drain(){int count=0;while(!TASKS.isEmpty()){if(++count>1000)throw new AssertionError("runaway tasks");TASKS.remove().run();}} }''',
"android/os/SystemClock.java": "package android.os; public final class SystemClock { public static long elapsedRealtime(){return 1000;} }",
"android/os/Bundle.java": '''package android.os;
public final class Bundle { final java.util.Map<String,Object> values=new java.util.HashMap<>();
 public Object get(String k){return values.get(k);} public void put(String k,Object v){values.put(k,v);} }''',
"android/util/Log.java": "package android.util; public final class Log { public static int i(String t,String m){return 0;} public static int w(String t,String m){return 0;} }",
"android/media/session/MediaSession.java": '''package android.media.session;
public final class MediaSession { final MediaController controller; public MediaSession(MediaController c){controller=c;}
 public MediaController getController(){return controller;} }''',
"android/media/session/PlaybackState.java": '''package android.media.session;
public final class PlaybackState { final android.os.Bundle extras;
 public PlaybackState(android.os.Bundle e){extras=e;} public android.os.Bundle getExtras(){return extras;} }''',
"android/media/session/MediaController.java": '''package android.media.session;
import android.os.Handler; import android.os.Bundle;
public final class MediaController { public Callback callback; public PlaybackInfo info=new PlaybackInfo(1);
 public Bundle extras; public PlaybackState state;
 public void registerCallback(Callback c,Handler h){callback=c;} public void unregisterCallback(Callback c){if(callback==c)callback=null;}
 public PlaybackInfo getPlaybackInfo(){return info;} public void route(int type){info=new PlaybackInfo(type);if(callback!=null)callback.onAudioInfoChanged(info);}
 public Bundle getExtras(){return extras;} public PlaybackState getPlaybackState(){return state;}
 public void sessionExtras(Bundle next){extras=next;if(callback!=null)callback.onExtrasChanged(next);}
 public void playbackExtras(Bundle next){state=new PlaybackState(next);if(callback!=null)callback.onPlaybackStateChanged(state);}
 public static class Callback { public void onAudioInfoChanged(PlaybackInfo i){} public void onSessionDestroyed(){}
  public void onExtrasChanged(Bundle e){} public void onPlaybackStateChanged(PlaybackState s){} }
 public static final class PlaybackInfo { public static final int PLAYBACK_TYPE_LOCAL=1,PLAYBACK_TYPE_REMOTE=2;
  final int type; public PlaybackInfo(int t){type=t;} public int getPlaybackType(){return type;} } }''',
"de/robv/android/xposed/XC_MethodHook.java": '''package de.robv.android.xposed;
public class XC_MethodHook { protected void afterHookedMethod(MethodHookParam p) throws Throwable {}
 public static final class Unhook { public void unhook(){} }
 public static final class MethodHookParam { public Object thisObject; public boolean hasThrowable(){return false;} public Object getResult(){return null;} } }''',
"de/robv/android/xposed/XposedBridge.java": '''package de.robv.android.xposed;
import java.lang.reflect.Method; import java.util.Set;
public final class XposedBridge { public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> c,XC_MethodHook h){return Set.of();}
 public static XC_MethodHook.Unhook hookMethod(Method m,XC_MethodHook h){return new XC_MethodHook.Unhook();} }''',
"p/xky0.java": "package p; public final class xky0 { public final boolean a; public xky0(boolean b){a=b;} }",
"p/pgk0.java": '''package p;
public final class pgk0 { public int presentReads,getReads; public boolean fail; public final Object value;
 public pgk0(Object v){value=v;} public boolean c(){presentReads++;if(fail)throw new IllegalStateException();return value!=null;}
 public Object b(){getReads++;return value;} public Object h(){return value;} }''',
"com/spotify/player/model/PlaybackQuality.java": '''package com.spotify.player.model;
public final class PlaybackQuality { public enum Level {LOW,HIGH,UNKNOWN} public int reads; public final Level level;
 public PlaybackQuality(Level l){level=l;} public Level bitrateLevel(){reads++;return level;} }''',
"com/spotify/player/model/AutoValue_PlayerState.java": '''package com.spotify.player.model;
public final class AutoValue_PlayerState { private final long timestamp; private final p.pgk0 playbackQuality;
 public AutoValue_PlayerState(long t,p.pgk0 q){timestamp=t;playbackQuality=q;} public p.pgk0 playbackQuality(){return playbackQuality;} }''',
"com/spotify/player/model/ContextTrack.java": '''package com.spotify.player.model;
public final class ContextTrack { private final String uri; public ContextTrack(String u){uri=u;} public String uri(){return uri;} }''',
"p/yca0.java": "package p; public final class yca0 { public final fzi0 a; public final yh c; public yca0(fzi0 pool,yh mapper){a=pool;c=mapper;} }",
"p/yh.java": "package p; public final class yh { public final int a; public Object c; public yh(int branch,Object repo){a=branch;c=repo;} }",
"p/eda0.java": "package p; public final class eda0 { public final Object d; public eda0(Object service){d=service;} }",
"p/gea0.java": "package p; public final class gea0 {}",
"p/vja0.java": "package p; public final class vja0 {}",
"p/fzi0.java": '''package p; public final class fzi0 { public int reads; public boolean ready=true; public final o131 state=new o131();
 public o131 c(){reads++;if(!ready)throw new IllegalStateException();return state;} }''',
"p/o131.java": '''package p; public final class o131 { public int reads; public final io.reactivex.rxjava3.core.Flowable source=new io.reactivex.rxjava3.core.Flowable();
 public io.reactivex.rxjava3.core.Flowable e(){reads++;return source;} }''',
"io/reactivex/rxjava3/core/Flowable.java": "package io.reactivex.rxjava3.core; public final class Flowable {}",
"dev/ivlyrics/spotify/ModuleHookCacheRegression.java": r'''package dev.ivlyrics.spotify;
import android.os.Bundle; import android.os.Handler;
import android.media.session.*;
import com.spotify.player.model.*;
import java.lang.reflect.*;
public final class ModuleHookCacheRegression {
 static int checks; static boolean allowed,known; static String reason="";
 static void check(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
 static Object get(Class<?> type,String name)throws Exception{Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
 static Object member(Object owner,String name)throws Exception{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}
 static void set(Class<?> type,String name,Object value)throws Exception{Field f=type.getDeclaredField(name);f.setAccessible(true);f.set(null,value);}
 static p.pgk0 optional(PlaybackQuality.Level level){return new p.pgk0(new PlaybackQuality(level));}
 static Bundle extras(Object value){Bundle bundle=new Bundle();bundle.put("com.spotify.music.extra.OFFLINE_MODE",value);return bundle;}

 static void sessionGate(SpotifyHostProfile profile,Method quality,Object binding)throws Exception{
  MediaController controller=new MediaController();
  SpotifyKaraokePlayback.onMediaSession(new MediaSession(controller));
  SpotifyKaraokePlayback.setListener((k,a,r)->{known=k;allowed=a;reason=r;});Handler.drain();
  p.pgk0 high=optional(PlaybackQuality.Level.HIGH);
  quality.invoke(binding,new AutoValue_PlayerState(1,high),null);Handler.drain();
  check(!known&&!allowed&&reason.equals("WAITING"),"unknown offline state fails closed");
  controller.sessionExtras(extras("false"));Handler.drain();
  check(!known&&!allowed,"unexpected extra type is unknown, not online");
  controller.playbackExtras(extras(false));Handler.drain();
  check(allowed&&known,"online PlaybackState fallback allows local high-quality track");
  controller.sessionExtras(extras(true));Handler.drain();
  check(!allowed&&reason.equals("OFFLINE"),"native session offline change blocks even if state still says online");
  controller.sessionExtras(extras(false));controller.route(2);Handler.drain();
  check(!allowed&&reason.equals("REMOTE"),"online cannot override Connect playback");
  controller.route(1);quality.invoke(binding,new AutoValue_PlayerState(2,optional(PlaybackQuality.Level.LOW)),null);Handler.drain();
  check(!allowed&&reason.equals("LOW_QUALITY"),"online local cannot override native low audio quality");
  quality.invoke(binding,new AutoValue_PlayerState(3,optional(PlaybackQuality.Level.UNKNOWN)),null);Handler.drain();
  check(!known&&!allowed&&reason.equals("WAITING"),"unknown quality cannot enable online local playback");
  quality.invoke(binding,new AutoValue_PlayerState(4,high),null);Handler.drain();
  check(allowed,"restoring local high quality is allowed");

  MediaController.Callback obsolete=controller.callback;
  MediaController next=new MediaController();next.extras=extras(true);
  SpotifyKaraokePlayback.onMediaSession(new MediaSession(next));Handler.drain();
  check(controller.callback==null&&!allowed&&reason.equals("OFFLINE"),"replacement session reads its own initial snapshot");
  obsolete.onExtrasChanged(extras(false));obsolete.onPlaybackStateChanged(new PlaybackState(extras(false)));Handler.drain();
  check(!allowed&&reason.equals("OFFLINE"),"detached session callbacks cannot unlock new playback");
  next.sessionExtras(null);next.playbackExtras(extras(false));Handler.drain();
  check(allowed,"PlaybackState source resumes after extras are cleared");
  next.playbackExtras(null);Handler.drain();
  check(!known&&!allowed&&reason.equals("WAITING"),"removing both native observations closes gate");
  next.callback.onSessionDestroyed();Handler.drain();
  check(next.callback==null&&!allowed,"session destruction closes access and releases callbacks");
  System.out.println("MODULE_PLAYBACK_GATES_PASSED version="+profile.versionName+" checks="+checks);
 }

 public static void main(String[] args)throws Exception{
  ClassLoader loader=ModuleHookCacheRegression.class.getClassLoader();
  SpotifyHostProfile profile=SpotifyHostProfile.valueOf(args[0]);
  SpotifyKaraokePlayback.install(loader,profile);
  Class<?> bindingType=Class.forName("dev.ivlyrics.spotify.SpotifyKaraokePlayback$Binding");
  Constructor<?> ctor=bindingType.getDeclaredConstructor(ClassLoader.class,boolean.class);ctor.setAccessible(true);
  boolean newer=profile!=SpotifyHostProfile.V9_1_80;Object binding=ctor.newInstance(loader,newer);
  Method quality=bindingType.getDeclaredMethod("readQuality",Object.class,Object.class);quality.setAccessible(true);
  if(newer){sessionGate(profile,quality,binding);return;}
  Method settings=bindingType.getDeclaredMethod("readSettings",Object.class);settings.setAccessible(true);
  MediaController controller=new MediaController();SpotifyKaraokePlayback.onMediaSession(new MediaSession(controller));
  SpotifyKaraokePlayback.setListener((k,a,r)->{known=k;allowed=a;reason=r;});Handler.drain();
  settings.invoke(binding,new p.xky0(false));
  p.pgk0 high=optional(PlaybackQuality.Level.HIGH);
  quality.invoke(binding,new AutoValue_PlayerState(10,high),null);Handler.drain();
  check(known&&allowed&&reason.isEmpty(),"native local online high-quality playback allowed");
  for(int i=0;i<500;i++) quality.invoke(binding,new AutoValue_PlayerState(10+i,high),high);
  Handler.drain();
  check(high.presentReads==1&&high.getReads==1&&((PlaybackQuality)high.value).reads==1,"500 repeated immutable optionals decode once");
  p.pgk0 stale=optional(PlaybackQuality.Level.LOW);
  quality.invoke(binding,new AutoValue_PlayerState(508,stale),null);Handler.drain();
  check(stale.presentReads==0&&allowed,"older snapshot rejected before optional reflection");
  p.pgk0 low=optional(PlaybackQuality.Level.LOW);
  quality.invoke(binding,new AutoValue_PlayerState(509,low),null);Handler.drain();
  check(known&&!allowed&&reason.equals("LOW_QUALITY"),"different state at equal timestamp must update quality");
  quality.invoke(binding,new AutoValue_PlayerState(509,high),null);Handler.drain();
  check(allowed,"equal timestamp can transition back using a different optional");
  settings.invoke(binding,new p.xky0(true));Handler.drain();check(!allowed&&reason.equals("OFFLINE"),"offline gate preserved");
  settings.invoke(binding,new p.xky0(false));controller.route(2);Handler.drain();check(!allowed&&reason.equals("REMOTE"),"Connect gate preserved");
  controller.route(1);Handler.drain();check(allowed,"local route resumes eligibility");
  p.pgk0 empty=new p.pgk0(null);quality.invoke(binding,new AutoValue_PlayerState(510,empty),null);Handler.drain();
  check(!known&&!allowed&&reason.equals("WAITING"),"missing quality remains closed");
  p.pgk0 bad=optional(PlaybackQuality.Level.HIGH);bad.fail=true;
  quality.invoke(binding,new AutoValue_PlayerState(511,bad),null);Handler.drain();check(!allowed,"unreadable quality remains closed");
  bad.fail=false;quality.invoke(binding,new AutoValue_PlayerState(511,bad),null);Handler.drain();check(allowed,"failed binding read can retry same optional");
  SpotifyKaraokePlayback.setListener(null);Handler.drain();check(controller.callback==null,"page close releases controller callback");

  p.fzi0 pool=new p.fzi0();p.eda0 repo=new p.eda0(new p.gea0());p.yh mapper=new p.yh(26,repo);p.yca0 provider=new p.yca0(pool,mapper);
  String uri="spotify:track:0000000000000000000001";
  ContextTrack track=new ContextTrack(uri);
  SpotifyKaraokeEligibility.onCardProvider(provider,track);
  Object dependencies=get(SpotifyKaraokeEligibility.class,"providerDependencies");
  Object bindings=get(SpotifyKaraokeEligibility.class,"providerBinding");
  for(int i=0;i<500;i++)SpotifyKaraokeEligibility.onCardProvider(provider,track);
  check(pool.reads==1&&pool.state.reads==1,"500 repeated provider events reuse native player source");
  check(get(SpotifyKaraokeEligibility.class,"providerDependencies")==dependencies,"reuse validated provider dependencies");
  check(get(SpotifyKaraokeEligibility.class,"providerBinding")==bindings,"reuse reflection bindings");
  check(SpotifyKaraokeEligibility.playerStateSource()==pool.state.source,"cached source remains native source");
  check(get(SpotifyKaraokeEligibility.class,"repository")==repo,"expected repository captured");
  p.eda0 replacement=new p.eda0(new p.vja0());mapper.c=replacement;
  SpotifyKaraokeEligibility.onCardProvider(provider,track);
  check(get(SpotifyKaraokeEligibility.class,"repository")==replacement,"mutable merged mapper repository revalidated");
  check(get(SpotifyKaraokeEligibility.class,"providerDependencies")!=dependencies,"repository replacement invalidates dependencies");
  p.fzi0 nextPool=new p.fzi0();p.eda0 nextRepo=new p.eda0(new p.gea0());
  p.yca0 next=new p.yca0(nextPool,new p.yh(26,nextRepo));
  SpotifyKaraokeEligibility.onCardProvider(next,null);
  check(SpotifyKaraokeEligibility.playerStateSource()==nextPool.state.source,"replacement provider recaptures source without a native card");
  check(get(SpotifyKaraokeEligibility.class,"repository")==nextRepo,"constructor capture has no Spotify lyrics availability gate");
  SpotifyKaraokeEligibility.onCardProvider(new p.yca0(new p.fzi0(),new p.yh(1,repo)),track);
  check(get(SpotifyKaraokeEligibility.class,"repository")==nextRepo,"other merged branch rejected");
  SpotifyKaraokeEligibility.onCardProvider(provider,new ContextTrack("spotify:episode:0000000000000000000001"));
  check(get(SpotifyKaraokeEligibility.class,"repository")==nextRepo,"non-song context does not replace current dependencies");
  p.fzi0 delayedPool=new p.fzi0();delayedPool.ready=false;p.yca0 delayed=new p.yca0(delayedPool,new p.yh(26,repo));
  SpotifyKaraokeEligibility.onCardProvider(delayed,track);
  check(get(SpotifyKaraokeEligibility.class,"repository")==repo&&SpotifyKaraokeEligibility.playerStateSource()==null,"support survives unavailable optional player source");
  delayedPool.ready=true;SpotifyKaraokeEligibility.onCardProvider(delayed,track);
  check(SpotifyKaraokeEligibility.playerStateSource()==delayedPool.state.source,"missing player source retried on next event");
  SpotifyKaraokeEligibility.stop();check(get(SpotifyKaraokeEligibility.class,"listener")==null,"page stop releases eligibility listener");
  System.out.println("MODULE_HOOK_CACHE_PASSED checks="+checks+" repeated_quality=500 decode_calls=3 repeated_provider=500 source_reads=1");
 }
}''',
}

eligibility_928 = {
"io/reactivex/rxjava3/disposables/Disposable.java": '''package io.reactivex.rxjava3.disposables;
public interface Disposable { void dispose(); }''',
"io/reactivex/rxjava3/functions/Consumer.java": '''package io.reactivex.rxjava3.functions;
public interface Consumer { void accept(Object value); }''',
"io/reactivex/rxjava3/functions/Action.java": '''package io.reactivex.rxjava3.functions;
public interface Action { void run(); }''',
"io/reactivex/rxjava3/core/Flowable.java": '''package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.functions.*; import io.reactivex.rxjava3.disposables.Disposable;
public final class Flowable {
 public Consumer observer;
 public Disposable subscribe(Consumer next,Consumer error,Action complete){observer=next;return ()->observer=null;}
 public void emit(Object state){observer.accept(state);}
}''',
"io/reactivex/rxjava3/core/Scheduler.java": '''package io.reactivex.rxjava3.core; public final class Scheduler {}''',
"io/reactivex/rxjava3/schedulers/Schedulers.java": '''package io.reactivex.rxjava3.schedulers;
import io.reactivex.rxjava3.core.Scheduler;
public final class Schedulers { public static final Scheduler c=new Scheduler(); }''',
"io/reactivex/rxjava3/core/Single.java": '''package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.functions.Consumer;
import io.reactivex.rxjava3.disposables.Disposable;
import java.util.concurrent.TimeUnit;
public final class Single {
 public Consumer observer; public boolean disposed;
 public Single subscribeOn(Scheduler scheduler){return this;}
 public Single timeout(long millis,TimeUnit units){return this;}
 public Disposable subscribe(Consumer next,Consumer error){observer=next;return ()->disposed=true;}
 public void respond(Object response){observer.accept(response);}
}''',
"com/spotify/player/model/PlayerState.java": '''package com.spotify.player.model;
public record PlayerState(p.wyu0 track,p.wyu0 playbackId) {}''',
"p/h3j0.java": '''package p;
public final class h3j0 { public final g7t0 a; public final t6d c;
 public h3j0(g7t0 pool,t6d mapper){a=pool;c=mapper;} }''',
"p/g7t0.java": "package p; public interface g7t0 { qeh1 c(); }",
"p/qeh1.java": "package p; public final class qeh1 { public final reh1 b=new reh1(); }",
"p/reh1.java": '''package p; import io.reactivex.rxjava3.core.Flowable;
public final class reh1 { public final Flowable source=new Flowable(); public Flowable a(){return source;} }''',
"p/t6d.java": '''package p;
public final class t6d { public final byte a; public Object c,d;
 public t6d(byte branch,Object repository,Object predicate){a=branch;c=repository;d=predicate;} }''',
"p/rvi0.java": '''package p; import com.spotify.player.model.ContextTrack;
public final class rvi0 { public boolean allowed; public boolean a(ContextTrack track){return allowed;} }''',
"p/u3j0.java": '''package p; import io.reactivex.rxjava3.core.Single;
public final class u3j0 {
 public final md30 c=new md30(); public final a4j0 d;
 public int calls; public String uri,id,extra; public yvi0 origin; public Single next;
 public u3j0(a4j0 service){d=service;}
 public Single d(String track,String playback,yvi0 requestOrigin,String optional){
  calls++;uri=track;id=playback;origin=requestOrigin;extra=optional;return next=new Single();
 }
}''',
"p/a4j0.java": "package p; public interface a4j0 {}",
"p/md30.java": "package p; public final class md30 { public final eri0 a=new eri0(); }",
"p/eri0.java": '''package p; public final class eri0 {
 public final java.util.Map<Object,Object> entries=new java.util.HashMap<>();
 public Object c(Object key){return entries.get(key);} }''',
"p/yvi0.java": "package p; public enum yvi0 { CARD, NPV; public static final yvi0 c=NPV; }",
"p/j8m.java": "package p; public final class j8m { public boolean removal,sing; }",
"p/yg31.java": "package p; public interface yg31 { Object get(); }",
**{f"p/{name}.java": f'''package p;
public final class {name} implements a4j0 {{ public final yg31 b;
 public {name}(j8m store){{b=()->new uw4(store);}} }}''' for name in ("b4j0", "iaj0")},
"p/uw4.java": '''package p; public final class uw4 { public final j8m b;
 public uw4(j8m store){b=store;} public boolean b(){return b.removal;} }''',
"p/b05.java": '''package p; public final class b05 { private final j8m b;
 public b05(boolean fallback,j8m store){if(fallback)throw new AssertionError("unexpected default");b=store;}
 public boolean b(){return b.sing;} }''',
"p/dei.java": "package p; public final class dei { public final psi0 a; public dei(psi0 lyrics){a=lyrics;} }",
"p/psi0.java": '''package p; public final class psi0 { public final int b,h; public final osi0 g;
 public psi0(int sync,int status,boolean removal){b=sync;h=status;g=new osi0(removal);} }''',
"p/osi0.java": "package p; public final class osi0 { public final boolean a; public osi0(boolean supported){a=supported;} }",
"dev/ivlyrics/spotify/KaraokeEligibility928Regression.java": '''package dev.ivlyrics.spotify;
import android.os.Handler;
import com.spotify.player.model.*;
import io.reactivex.rxjava3.core.Flowable;
import p.*;

public final class KaraokeEligibility928Regression {
 static final String TRACK="spotify:track:0000000000000000000001";
 static final String OTHER="spotify:track:0000000000000000000002";
 static int checks;
 static boolean loaded,supported;
 static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
 static void emit(Flowable source,String uri,String id){
  source.emit(new PlayerState(new wyu0(uri==null?null:new ContextTrack(uri)),new wyu0(id)));
  Handler.drain();
 }
 static void respond(u3j0 repo,int sync,int status,boolean removal){
  repo.next.respond(new dei(new psi0(sync,status,removal)));Handler.drain();
 }
 public static void main(String[] args){
  j8m flags=new j8m();u3j0 repo=new u3j0(new b4j0(flags));rvi0 predicate=new rvi0();
  qeh1 pool=new qeh1();Flowable source=pool.b.source;
  SpotifyKaraokeEligibility.setListener((uri,read,allowed)->{loaded=read;supported=allowed;});
  SpotifyKaraokeEligibility.onTrack(TRACK);
  SpotifyKaraokeEligibility.onCardProvider(new h3j0(()->pool,new t6d((byte)17,repo,predicate)),null);
  check(source.observer==null,"wrong merged mapper branch is rejected");
  t6d mapper=new t6d((byte)18,repo,predicate);h3j0 provider=new h3j0(()->pool,mapper);
  SpotifyKaraokeEligibility.onCardProvider(provider,null);
  check(SpotifyKaraokeEligibility.playerStateSource()==source,"constructor capture observes the native player source");
  check(repo.calls==0&&!supported,"no native track snapshot yet");
  flags.removal=true;flags.sing=true;
  emit(source,TRACK,"playback-1");check(repo.calls==0&&!supported,"native predicate vetoes eligibility");
  predicate.allowed=true;
  emit(source,OTHER,"playback-2");check(repo.calls==0&&!supported,"different native URI is rejected");
  emit(source,TRACK,null);check(repo.calls==0&&!supported,"missing playback ID is rejected");
  flags.sing=false;
  emit(source,TRACK,"playback-1");check(repo.calls==0&&!supported,"host Sing flag is required");
  flags.sing=true;flags.removal=false;
  SpotifyKaraokeEligibility.onTrack(TRACK);check(repo.calls==0&&!supported,"host vocal-removal flag is required");
  flags.removal=true;
  SpotifyKaraokeEligibility.onTrack(TRACK);
  check(repo.calls==1&&TRACK.equals(repo.uri)&&"playback-1".equals(repo.id)
      &&repo.origin==yvi0.NPV&&repo.extra==null,"request uses native NPV origin and current playback ID");
  respond(repo,3,1,false);check(loaded&&!supported,"vocal-removal result is required");
  emit(source,TRACK,"playback-2");respond(repo,3,2,true);check(loaded&&!supported,"native lyrics status is required");
  emit(source,TRACK,"playback-3");respond(repo,2,1,true);check(loaded&&!supported,"native synced lyrics status is required");
  emit(source,TRACK,"playback-4");respond(repo,3,1,true);check(loaded&&supported,"eligible native result enables support");
  emit(source,TRACK,"playback-5");
  check(repo.calls==5&&"playback-5".equals(repo.id)&&!supported,"same URI with new playback ID clears old eligibility");
  var stale=repo.next;
  emit(source,null,null);check(stale.disposed&&!loaded&&!supported,"missing native state cancels the request");
  stale.respond(new dei(new psi0(3,1,true)));Handler.drain();
  check(!loaded&&!supported,"late response after track loss cannot reopen eligibility");
  repo.c.a.entries.put(TRACK,new dei(new psi0(3,1,true)));
  emit(source,TRACK,"playback-6");check(repo.calls==5&&loaded&&supported,"host cache result uses the same checks");
  flags.sing=false;SpotifyKaraokeEligibility.onTrack(TRACK);
  check(!supported,"a cached response cannot override a revoked host flag");

  flags.sing=true;u3j0 v3=new u3j0(new iaj0(flags));mapper.c=v3;
  SpotifyKaraokeEligibility.onCardProvider(provider,null);
  emit(source,TRACK,"playback-7");
  check(v3.calls==1,"validated alternate lyrics service can request eligibility");
  flags.removal=false;respond(v3,3,1,true);
  check(!loaded&&!supported,"host flags are checked again when the request completes");
  mapper.d=new Object();SpotifyKaraokeEligibility.onCardProvider(provider,null);
  check(source.observer==null,"invalidated predicate detaches the previous source");
  SpotifyKaraokeEligibility.stop();
  System.out.println("KARAOKE_ELIGIBILITY_928_PASSED checks="+checks);
 }
}''',
}

mappings_9212 = {
    "KaraokeEligibility928Regression": "KaraokeEligibility9212Regression", "928_PASSED": "9212_PASSED",
    "h3j0": "f4k0", "t6d": "ogd", "u3j0": "t4k0", "rvi0": "qwj0", "yvi0": "xwj0",
    "wyu0": "l5w0", "b4j0": "y4k0", "iaj0": "hbk0", "a4j0": "x4k0",
    "uw4": "a15", "b05": "g45", "dei": "lsi", "psi0": "mtj0", "osi0": "ltj0",
    "g7t0": "scu0", "qeh1": "xsi1", "reh1": "ysi1", "j8m": "xqm", "yg31": "rl41",
}

def fixture_9212():
    result = {}
    for name, content in eligibility_928.items():
        for old, new in mappings_9212.items():
            name, content = name.replace(old, new), content.replace(old, new)
        result[name] = content
    test = "dev/ivlyrics/spotify/KaraokeEligibility9212Regression.java"
    result[test] = (result[test]
        .replace("new ogd((byte)17,repo,predicate)", "new ogd((byte)17,new Object(),predicate)")
        .replace("wrong merged mapper branch is rejected", "unrelated mapper dependencies are rejected")
        .replace("flags.removal=true;flags.sing=true;", """flags.removal=true;flags.sing=true;
  emit(source,TRACK,"playback-1");
  check(repo.calls==0&&!supported,"no enable before native Sing availability is captured");
  SpotifyKaraokeEligibility.onNativeAvailability(new mwf1(new t4k0(new y4k0(flags)),flags));
  predicate.allowed=true;
  emit(source,TRACK,"playback-1");check(repo.calls==0&&!supported,"unrelated Sing service rejected");
  predicate.allowed=false;
  emit(source,TRACK,"playback-1");
  SpotifyKaraokeEligibility.onNativeAvailability(new mwf1(repo,flags));""")
        .replace("mapper.c=v3;", """mapper.c=v3;
  SpotifyKaraokeEligibility.onNativeAvailability(new mwf1(v3,flags));"""))
    result["p/mwf1.java"] = """package p;
public final class mwf1 {
 public final t4k0 f; private final xqm flags;
 public mwf1(t4k0 repo,xqm flags){f=repo;this.flags=flags;}
 public boolean c(){return flags.removal&&flags.sing;}
}"""
    result["p/uhs1.java"] = """package p;
public final class uhs1 {
 public final io.reactivex.rxjava3.core.Observable playback=new io.reactivex.rxjava3.core.Observable();
 public io.reactivex.rxjava3.core.Observable d(){return playback;}
}"""
    result["io/reactivex/rxjava3/core/Observable.java"] = """package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.functions.Consumer;
import io.reactivex.rxjava3.disposables.Disposable;
public final class Observable {
 public Consumer next,error; public boolean disposed;
 public Disposable subscribe(Consumer next,Consumer error){
  this.next=next;this.error=error;return ()->disposed=true;
 }
}"""
    result["dev/ivlyrics/spotify/ModuleHookCacheRegression.java"] = (
        sources["dev/ivlyrics/spotify/ModuleHookCacheRegression.java"]
        .replace("Class<?> bindingType=Class.forName", """if(profile==SpotifyHostProfile.V9_2_12){
   MediaController controller=new MediaController();
   var host=new p.uhs1();
   SpotifyKaraokePlayback.onMediaSession(new MediaSession(controller));
   SpotifyKaraokePlayback.setListener((k,a,r)->{known=k;allowed=a;reason=r;});
   Object gate=get(SpotifyKaraokePlayback.class,"nativeGate");
   Method attach=gate.getClass().getDeclaredMethod("attach",Object.class);
   attach.setAccessible(true);attach.invoke(gate,host);Handler.drain();
   check(!allowed,"native gate starts closed");
   host.playback.next.accept(true);Handler.drain();
   check(known&&allowed,"native playback and local route allow");
   controller.route(2);Handler.drain();check(!allowed,"remote route vetoes host playback");
   controller.route(1);host.playback.next.accept(false);Handler.drain();
   check(!allowed,"native playback restriction closes the gate");
   host.playback.next.accept(true);Handler.drain();check(allowed,"native gate can recover");
   host.playback.error.accept(new RuntimeException());Handler.drain();check(!allowed,"native stream failure closes gate");
   SpotifyKaraokePlayback.setListener(null);Handler.drain();
   check(host.playback.disposed,"closing lyrics disposes native playback observer");
   System.out.println("MODULE_PLAYBACK_GATES_PASSED version="+profile.versionName+" checks="+checks);
   return;
  }
  Class<?> bindingType=Class.forName"""))
    return result

production = [module / name for name in ("SpotifyKaraokePlayback.java", "SpotifyKaraokeEligibility.java", "SpotifyHostProfile.java")]
results = []
for version, optional_type in (("V9_1_80", "pgk0"), ("V9_2_4", "qft0"), ("V9_2_6", "lvt0"), ("V9_2_8", "wyu0"), ("V9_2_12", "l5w0")):
    fixture = work / version
    files = []
    provided = {**sources, **{"V9_2_8": eligibility_928,
                              "V9_2_12": fixture_9212()}.get(version, {})}
    for name, content in provided.items():
        path = fixture / name.replace("pgk0", optional_type)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content.replace("pgk0", optional_type))
        files.append(path)
    output = classes / version
    output.mkdir(exist_ok=True)
    subprocess.run([java_tool("javac"), "-d", str(output), *map(str, production + files)], check=True)
    results.append(subprocess.run([java_tool("java"), "-cp", str(output), "dev.ivlyrics.spotify.ModuleHookCacheRegression", version],
                                  stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True))
    if version in ("V9_2_8", "V9_2_12"):
        build = version.replace("V", "").replace("_", "")
        results.append(subprocess.run([java_tool("java"), "-cp", str(output), f"dev.ivlyrics.spotify.KaraokeEligibility{build}Regression"],
                                      stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True))
report="Production Spotify hook code; counted synthetic bindings, no device timings.\n"
report += "".join(f"{p.relative_to(ROOT)} SHA256 {hashlib.sha256(p.read_bytes()).hexdigest()}\n" for p in production)
report += "".join(result.stdout for result in results)
(work / "result.txt").write_text(report)
print(report,end="")
raise SystemExit(next((result.returncode for result in results if result.returncode), 0))

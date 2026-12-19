#!/usr/bin/env python3
"""Exercise Spotify native karaoke transport against local Rx/Xposed fixtures only."""
import subprocess

from regression_runtime import REPORTS, ROOT, java_tool

work = REPORTS / "karaoke-transport"
module = ROOT / "spotify-module/src/main/java/dev/ivlyrics/spotify"
sources = {
    "android/util/Log.java": """package android.util;
public final class Log {
 public static int i(String tag,String message){return 0;}
 public static int w(String tag,String message){return 0;}
}""",
    "de/robv/android/xposed/XC_MethodHook.java": '''package de.robv.android.xposed;
public class XC_MethodHook {
 public static final class MethodHookParam {public Object thisObject; public boolean hasThrowable(){return false;}}
 public static final class Unhook { public void unhook(){} }
 protected void afterHookedMethod(MethodHookParam p) throws Throwable {}
}''',
    "de/robv/android/xposed/XposedBridge.java": '''package de.robv.android.xposed;
import java.lang.reflect.*; import java.util.*;
public final class XposedBridge {
 private static final Map<Class<?>,XC_MethodHook> captures=new HashMap<>();
 public static Set<XC_MethodHook.Unhook> hookAllConstructors(Class<?> c,XC_MethodHook h){captures.put(c,h);return Set.of(new XC_MethodHook.Unhook());}
 public static XC_MethodHook.Unhook hookMethod(Member m,XC_MethodHook h){if(m instanceof Constructor<?>)captures.put(m.getDeclaringClass(),h);return new XC_MethodHook.Unhook();}
 public static void observed(Object value) throws Throwable {
  XC_MethodHook hook=captures.get(value.getClass()); if(hook==null)throw new AssertionError("missing capture hook "+value.getClass());
  XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam();p.thisObject=value;hook.afterHookedMethod(p);
 }
}''',
    "io/reactivex/rxjava3/functions/Consumer.java": "package io.reactivex.rxjava3.functions; public interface Consumer { void accept(Object value); }",
    "io/reactivex/rxjava3/disposables/Disposable.java": "package io.reactivex.rxjava3.disposables; public interface Disposable { void dispose(); }",
    **{f"io/reactivex/rxjava3/core/{kind}.java": f'''package io.reactivex.rxjava3.core;
import io.reactivex.rxjava3.functions.Consumer; import io.reactivex.rxjava3.disposables.Disposable;
public final class {kind} {{
 final byte[] response; public {kind}(byte[] value){{response=value;}}
 public Disposable subscribe(Consumer ok,Consumer fail){{ok.accept(response);return ()->{{}};}}
}}''' for kind in ("Single", "Observable")},
    "com/spotify/esperanto/esperantocosmos/CosmosTransport.java": '''package com.spotify.esperanto.esperantocosmos;
import java.util.concurrent.LinkedBlockingQueue; import io.reactivex.rxjava3.core.*;
public final class CosmosTransport {
 public record Call(String service,String method,byte[] payload) {}
 public final LinkedBlockingQueue<Call> calls=new LinkedBlockingQueue<>();
 public byte[] event;
 public Single callSingle(String svc,String rpc,byte[] data){calls.add(new Call(svc,rpc,data));return new Single(new byte[0]);}
 public Observable callStream(String svc,String rpc,byte[] data){calls.add(new Call(svc,rpc,data));return new Observable(event);}
}''',
    "com/spotify/music/SpotifyApplication.java": "package com.spotify.music; public class SpotifyApplication {}",
    "p/lqr.java": "package p; public final class lqr {public final kqr fo=new kqr(); public lqr(com.spotify.music.SpotifyApplication app){} }",
    "p/kqr.java": "package p; public final class kqr {public Object get(){return new ky4();} }",
    "p/ky4.java": "package p; public final class ky4 {public static boolean v2; public boolean b(){return v2;} }",
    "dev/ivlyrics/spotify/KaraokeTransportRegression.java": r'''package dev.ivlyrics.spotify;
import java.io.ByteArrayOutputStream; import java.nio.charset.StandardCharsets; import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue; import java.util.concurrent.TimeUnit;
import com.spotify.esperanto.esperantocosmos.CosmosTransport; import de.robv.android.xposed.XposedBridge;
public final class KaraokeTransportRegression {
 static int checks;
 static void check(boolean pass,String message){checks++;if(!pass)throw new AssertionError(message);}
 static CosmosTransport.Call call(CosmosTransport transport,String name,byte... bytes)throws Exception{
  CosmosTransport.Call call=transport.calls.poll(4,TimeUnit.SECONDS);
  check(call!=null&&call.service().equals("spotify.karaoke_esperanto.proto.KaraokeService"),"native SingAlong service");
  check(call.method().equals(name)&&Arrays.equals(call.payload(),bytes),"native "+name+" request bytes");
  return call;
 }
 static final class Outcome implements SpotifyKaraokeTransport.Result {
  final ArrayBlockingQueue<Boolean> values=new ArrayBlockingQueue<>(1);
  public void onComplete(){values.add(true);}
  public void onError(Throwable ignore){values.add(false);}
  Boolean await()throws InterruptedException{return values.poll(4,TimeUnit.SECONDS);}
 }
 static void status(CosmosTransport transport,boolean enabled,byte... payload)throws Exception{
  var outcome=new Outcome();
  SpotifyKaraokeTransport.postStatus(enabled,outcome);
  call(transport,"PostStatus",payload);
  check(Boolean.TRUE.equals(outcome.await()),"command acknowledged by host");
 }
 public static void main(String[] args)throws Throwable{
  boolean maskField=Boolean.parseBoolean(args[0]);
  SpotifyKaraokeTransport.install(KaraokeTransportRegression.class.getClassLoader());
  CosmosTransport transport=new CosmosTransport();XposedBridge.observed(transport);
  if(maskField){
   check(!SpotifyKaraokeTransport.isReady(),"must not guess a rollout setting before host config is captured");
   var early=new Outcome();
   SpotifyKaraokeTransport.postStatus(true,early);
   check(Boolean.FALSE.equals(early.await())&&transport.calls.isEmpty(),"missing config must prevent an enable RPC");
   XposedBridge.observed(new p.lqr(new com.spotify.music.SpotifyApplication()));
  }
  check(SpotifyKaraokeTransport.isReady(),"native transport is captured");
  status(transport,true);
  if(maskField){p.ky4.v2=true;status(transport,true,(byte)16,(byte)1);}
  status(transport,false,(byte)8,(byte)1);
  var volume=new Outcome();
  SpotifyKaraokeTransport.setVolume(0.25f,volume);
  call(transport,"PostVocalVolume",(byte)13,(byte)0,(byte)0,(byte)128,(byte)62);
  check(Boolean.TRUE.equals(volume.await()),"volume acknowledged by host");
  byte[] track="spotify:track:0000000000000000000001".getBytes(StandardCharsets.US_ASCII);
  var event=new ByteArrayOutputStream();event.write(18);event.write(track.length);event.writeBytes(track);
  transport.event=event.toByteArray();
  var ready=new ArrayBlockingQueue<String>(1);
  var subscription=SpotifyKaraokeTransport.subscribeEvents(new SpotifyKaraokeTransport.Events(){
   public void onEvent(int id,String uri,String error,int code){ready.add(id==0&&code==0?uri:"unexpected event");}
   public void onError(Throwable error){ready.add("error");}
  });
  call(transport,"SubscribeToEvents");
  check(new String(track,StandardCharsets.US_ASCII).equals(ready.poll(4,TimeUnit.SECONDS)),"native MASK_READY and track URI decode");
  subscription.dispose();
  System.out.println("KARAOKE_TRANSPORT_PASSED host="+args[1]+" checks="+checks);
 }
}''',
}

for host in ("legacy", "9.2.6", "9.2.8", "9.2.12"):
    new_schema = host != "legacy"
    fixture = work / host
    request = "com/spotify/karaoke/esperanto/proto/KaraokePostStatusRequest.java"
    field = "public static final int MASK_VERSION_FIELD_NUMBER=2;" if new_schema and host != "9.2.12" else ""
    provided = {**sources, request: "package com.spotify.karaoke.esperanto.proto; "
                "public final class KaraokePostStatusRequest {" + field + "}"}
    if host == "9.2.8":
        mappings = {"lqr": "h2s", "kqr": "g2s", "ky4": "e05"}
        for old, new in mappings.items():
            provided = {name.replace(old, new): content.replace(old, new) for name, content in provided.items()}
        provided["p/h2s.java"] = provided["p/h2s.java"].replace("final g2s fo", "g2s ro")
        # The old graph name is reused for an unrelated class in 9.2.8.
        provided["p/lqr.java"] = "package p; public final class lqr {public Object get(){return null;}}"
    if host == "9.2.12":
        provided.update({
            "p/rhs1.java": "package p; public interface rhs1 {}",
            "p/o5t.java": "package p; public final class o5t { public Object get(){return new k45();} }",
            "p/k45.java": "package p; public final class k45 { public static boolean v2; public boolean e(){return v2;} }",
            "p/uhs1.java": """package p;
public final class uhs1 implements rhs1 {
 public final o5t e=new o5t();
 public uhs1(dxm a,io.reactivex.rxjava3.core.Flowable b,ecp c,mc d,o5t e){}
}""",
            "io/reactivex/rxjava3/core/Flowable.java":
                "package io.reactivex.rxjava3.core; public class Flowable {}",
            **{f"p/{name}.java": f"package p; public class {name} {{}}" for name in ("dxm", "ecp", "mc")},
        })
        test = "dev/ivlyrics/spotify/KaraokeTransportRegression.java"
        provided[test] = provided[test].replace(
            "new p.lqr(new com.spotify.music.SpotifyApplication())",
            "new p.uhs1(null,null,null,null,null)",
        ).replace("p.ky4.v2", "p.k45.v2")
    fixture.mkdir(parents=True, exist_ok=True)
    files = []
    for name, content in provided.items():
        path = fixture / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        files.append(path)
    subprocess.run([java_tool("javac"), "-d", str(fixture), str(module / "SpotifyKaraokeTransport.java"),
                    *map(str, files)], check=True)
    subprocess.run([java_tool("java"), "-cp", str(fixture), "dev.ivlyrics.spotify.KaraokeTransportRegression",
                    str(new_schema).lower(), host], check=True)

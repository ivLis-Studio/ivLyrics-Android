#!/usr/bin/env python3
"""Exercise production Xposed inline hooks against synthetic Spotify host shapes."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from regression_runtime import ROOT, java_tool

files = {
"android/content/Context.java": 'package android.content; public class Context { public String getPackageName(){return "com.spotify.music";} }',
"android/app/Activity.java": 'package android.app; public class Activity { public void finish(){} }',
"android/media/session/MediaSession.java": 'package android.media.session; public class MediaSession {}',
"android/os/Looper.java": 'package android.os; public class Looper { public static Looper getMainLooper(){return new Looper();} }',
"android/os/Handler.java": 'package android.os; public class Handler { public Handler(Looper l){} public void post(Runnable r){r.run();} }',
"android/util/Log.java": 'package android.util; public class Log { public static int d(String t,String s){return 0;} public static int i(String t,String s){return 0;} public static int e(String t,String s){return 0;} public static int e(String t,String s,Throwable e){return 0;} }',
"android/view/View.java": '''package android.view;
public class View { private boolean attached; private final android.content.Context context;
 public View(android.content.Context c){context=c;} public android.content.Context getContext(){return context;}
 public void setTag(Object t){} public void setLayoutParams(ViewGroup.LayoutParams p){} public boolean isAttachedToWindow(){return attached;}
 protected void onAttachedToWindow(){} protected void onDetachedFromWindow(){} protected void onSizeChanged(int w,int h,int ow,int oh){}
 public void attach(){attached=true;onAttachedToWindow();} public void detach(){onDetachedFromWindow();attached=false;}
}''',
"android/view/ViewGroup.java": '''package android.view; import java.util.*;
public class ViewGroup extends View { public final List<View> children=new ArrayList<>();
 public ViewGroup(android.content.Context c){super(c);} public static class LayoutParams {public static final int MATCH_PARENT=-1,WRAP_CONTENT=-2; public LayoutParams(int w,int h){}}
 public void addView(View v,LayoutParams p){children.add(v);} public void removeView(View v){children.remove(v);} public void removeAllViews(){children.clear();}
}''',
"android/widget/FrameLayout.java": 'package android.widget; public class FrameLayout extends android.view.ViewGroup { public FrameLayout(android.content.Context c){super(c);} }',
"kr/ivlis/ivlyricsandroid/IvLyricsBridge.java": '''package kr.ivlis.ivlyricsandroid;
import android.app.Activity; import android.content.Context; import android.media.session.MediaSession; import android.view.View;
public class IvLyricsBridge {
 public static int sessions; public static void initialize(Context c){} public static void onMediaSession(MediaSession s){sessions++;} public static void openLyrics(Activity a){}
 public static View createPreview(Context c){return new View(c);}
 public static View createInlinePreview(Context c){return new View(c);}
}''',
"kr/ivlis/ivlyricsandroid/SpotifyMetadataBridge.java": 'package kr.ivlis.ivlyricsandroid; public class SpotifyMetadataBridge { public static int sessions; public static void onMediaSession(android.media.session.MediaSession s){sessions++;} }',
"dev/ivlyrics/spotify/SpotifyKaraokePlayback.java": 'package dev.ivlyrics.spotify; class SpotifyKaraokePlayback { static int sessions; static void onMediaSession(android.media.session.MediaSession s){sessions++;} }',
"p/AndroidViewFixture.java": '''package p; import android.view.View;
public class AndroidViewFixture {
 public static int renders; public static Object composer; public static View view;
 public static void record(Object current, View created, String modifier, Object update, int flags, int defaults) {
  if (!(modifier.equals("empty,width,padding") || modifier.equals("square")) || update != null || flags != 0 || defaults != 4) {
   throw new AssertionError("unexpected inline AndroidView arguments");
  }
  renders++; composer=current; view=created;
 }
}''',
"de/robv/android/xposed/XC_MethodHook.java": '''package de.robv.android.xposed;
public class XC_MethodHook {
 public class Unhook { public void unhook(){} }
 public static class MethodHookParam { public Object thisObject; public Object[] args; Object result; Throwable error; boolean early;
  public Object getResult(){return result;} public void setResult(Object r){result=r;error=null;early=true;} public boolean hasThrowable(){return error!=null;} public void setThrowable(Throwable e){error=e;early=true;}
 }
 protected void beforeHookedMethod(MethodHookParam p) throws Throwable {} protected void afterHookedMethod(MethodHookParam p) throws Throwable {}
}''',
"de/robv/android/xposed/XposedBridge.java": '''package de.robv.android.xposed;
import java.lang.reflect.*; import java.util.*;
public class XposedBridge {
 private static final Map<Method,XC_MethodHook> hooks=new HashMap<>();
 public static XC_MethodHook.Unhook hookMethod(Member m,XC_MethodHook h){hooks.put((Method)m,h);return h.new Unhook();}
 public static boolean isHooked(Method m){return hooks.containsKey(m);}
 public interface Body {Object run() throws Throwable;}
 public static Object call(Method m,Object owner,Object[] args,Body body) throws Throwable {
  XC_MethodHook h=hooks.get(m); XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam(); p.thisObject=owner;p.args=args;
  if(h!=null)h.beforeHookedMethod(p);
  if(!p.early){try{p.result=body.run();}catch(Throwable t){p.error=t;}}
  if(h!=null)h.afterHookedMethod(p); if(p.error!=null)throw p.error; return p.result;
 }
}''',
"com/spotify/player/model/ContextTrack.java": '''package com.spotify.player.model; import java.util.*;
public class ContextTrack {private final String uri; private final Map<String,String> metadata;
 public ContextTrack(String u,Map<String,String> m){uri=u;metadata=m;} public String uri(){return uri;} public Map<String,String> metadata(){return metadata;}
}''',
"p/jm7.java": 'package p; public class jm7 {public int a;public boolean b,c,d;public Object invokeSuspend(Object x){return false;}}',
"p/b9p0.java": 'package p; public class b9p0 {public Object apply(Object x){return null;}}',
"p/d2w0.java": 'package p; public class d2w0 {public static boolean e(com.spotify.player.model.ContextTrack t){return false;}}',
"dev/ivlyrics/spotify/InlineHooksRegression.java": r'''package dev.ivlyrics.spotify;
import java.lang.reflect.*; import java.util.*; import de.robv.android.xposed.*; import com.spotify.player.model.ContextTrack;
public class InlineHooksRegression {
 static int checks;
 static void check(boolean actual,String label){checks++;if(!actual)throw new AssertionError(label);}
 static Method method(Class<?> type,String name,Class<?>... args)throws Exception{return type.getDeclaredMethod(name,args);}
 static Object call(Method m,Object owner,XposedBridge.Body body)throws Throwable{return XposedBridge.call(m,owner,new Object[]{null},body);}
 static Method availability,visibility,menu,trackGate;
 static Object allow(ContextTrack t)throws Throwable{return XposedBridge.call(trackGate,null,new Object[]{t},()->Boolean.parseBoolean(t.metadata().get("has_lyrics")));}
 static Object menuFor(ContextTrack t)throws Throwable{return call(menu,new p.b9p0(),()->allow(t));}
 public static void main(String[] args)throws Throwable {
  availability=method(p.jm7.class,"invokeSuspend",Object.class);
  menu=method(p.b9p0.class,"apply",Object.class);trackGate=method(p.d2w0.class,"e",ContextTrack.class);
  switch(args[0]) {
   case "version selection" -> versions();
   case "9.1.80" -> legacy();
   case "9.2.4" -> modern(SpotifyHostProfile.V9_2_4, new p.vch0(), 2, new p.urh0(), new p.lvk(), p.vel1.a, new p.ww6());
   case "9.2.8" -> modern(SpotifyHostProfile.V9_2_8, new p.hrg0(), 11, new p.z0j0(), new p.acl(), p.dkn1.a, new p.c1x());
   case "9.2.6" -> modern(SpotifyHostProfile.V9_2_6, new p.rxh0(), 1, new p.e3i0(), new p.a1l(), p.j2m1.a, new p.cy6());
   case "9.2.12" -> nativeAvailability();
   default -> throw new AssertionError("unknown test case " + args[0]);
  }
  System.out.println("INLINE_HOOKS_PASSED " + args[0] + " assertions=" + checks);
 }
 static void versions() {
  var session = new android.media.session.MediaSession();
  String music = "androidx.media3.session.id.spotify-media3-session-id-";
  for (String tag : new String[]{null, "", "video", music, music+"1-preview", "preview-"+music+"1",
          "androidx.media3.session.id.other-id-1"}) ComposeAdapter.onMediaSession(session,tag);
  ComposeAdapter.onMediaSession(null, music+"1");
  check(SpotifyKaraokePlayback.sessions==0,"unrelated sessions ignored");
  for (String tag : new String[]{"spotify-media-session", music+"1", music+"42"}) {
   ComposeAdapter.onMediaSession(session,tag);
  }
  check(SpotifyKaraokePlayback.sessions==3 && kr.ivlis.ivlyricsandroid.IvLyricsBridge.sessions==3
      && kr.ivlis.ivlyricsandroid.SpotifyMetadataBridge.sessions==3,"classic and Media3 sessions reach all bridges");
  check(SpotifyHostProfile.forVersion("9.1.42.2058", 1) == SpotifyHostProfile.V9_1_42, "legacy card-only version");
  check(SpotifyHostProfile.forVersion("9.1.80.2221", 1) == SpotifyHostProfile.V9_1_80, "legacy inline version");
  check(SpotifyHostProfile.forVersion("9.2.4.2659", 148916405) == SpotifyHostProfile.V9_2_4, "9.2.4 version");
  check(SpotifyHostProfile.forVersion("9.2.8.2987", 149442989) == SpotifyHostProfile.V9_2_8, "9.2.8 version");
  check(SpotifyHostProfile.V9_2_8.supportsSingAlong(), "9.2.8 SingAlong enabled");
  check(SpotifyHostProfile.forVersion("9.2.8.2987", 149179431) == null, "9.2.8 rejects mismatched code");
  check(SpotifyHostProfile.forVersion("9.2.6.2785", 149179431) == SpotifyHostProfile.V9_2_6, "9.2.6 version");
  check(SpotifyHostProfile.forVersion("9.2.4.2659", 149179431) == null, "9.2.4 rejects mismatched code");
  check(SpotifyHostProfile.forVersion("9.2.6.2785", 148916405) == null, "9.2.6 rejects mismatched code");
  check(SpotifyHostProfile.forVersion("9.2.6.2786", 149179431) == null, "unknown patch version rejected");
  check(SpotifyHostProfile.forVersion("9.2.12.3767", 149972737) == SpotifyHostProfile.V9_2_12, "9.2.12 version");
  check(SpotifyHostProfile.V9_2_12.supportsSingAlong(), "9.2.12 SingAlong enabled");
  check(SpotifyHostProfile.forVersion("9.2.12.3767", 149442989) == null, "9.2.12 rejects mismatched code");
  check(SpotifyHostProfile.forVersion("9.2.12.3768", 149972737) == null, "9.2.12 rejects mismatched name");
 }
 static int install(SpotifyHostProfile profile)throws Exception {
  var hooks = new ArrayList<XC_MethodHook.Unhook>();
  SpotifyInlineLyrics.install(InlineHooksRegression.class.getClassLoader(), profile, hooks);
  return hooks.size();
 }
 static void legacy()throws Throwable {
  check(install(SpotifyHostProfile.V9_1_80)==5,"all hook mappings installed");
  visibility=method(p.cp5.class,"invokeSuspend",Object.class);
  p.jm7 nativePlayback=new p.jm7();nativePlayback.a=1; p.cp5 nativeLayout=new p.cp5();nativeLayout.a=2;
  for(int bits=0;bits<128;bits++) {
   nativePlayback.b=(bits&1)!=0;nativePlayback.d=(bits&2)!=0;nativePlayback.c=(bits&4)!=0;
   boolean nativeLyrics=(bits&8)!=0, expected=(!nativePlayback.b||nativePlayback.d)&&!nativePlayback.c;
   check(call(availability,nativePlayback,()->nativeLyrics&&(!nativePlayback.b||nativePlayback.d)&&!nativePlayback.c).equals(expected),"availability input "+bits);
   nativeLayout.b=(bits&16)!=0;nativeLayout.c=(bits&32)!=0;nativeLayout.e=(bits&64)!=0;nativeLayout.d=expected;
   check(call(visibility,nativeLayout,()->!nativeLayout.b&&nativeLayout.c&&nativeLayout.d&&!nativeLayout.e).equals(!nativeLayout.b&&nativeLayout.c&&expected),"DJ/layout input "+bits);
  }
  ContextTrack noLyrics=new ContextTrack("spotify:track:0123456789012345678901",Map.of());
  ContextTrack yesLyrics=new ContextTrack("spotify:track:1123456789012345678901",Map.of("has_lyrics","true"));
  check(allow(noLyrics).equals(false),"native lyrics consumers unchanged outside menu");
  check(menuFor(noLyrics).equals(true),"menu second gate accepts ivLyrics-only song");
  check(menuFor(yesLyrics).equals(true),"existing native song option retained");
  check(menuFor(new ContextTrack("spotify:episode:0123456789012345678901",Map.of("has_lyrics","true"))).equals(false),"episodes excluded");
  check(menuFor(new ContextTrack(noLyrics.uri(),Map.of("parent_episode_uri","spotify:episode:fixture"))).equals(false),"podcast embedded track excluded");
  check(call(menu,new p.b9p0(),()->{check(menuFor(noLyrics).equals(true),"nested menu inner");return allow(noLyrics);}).equals(true),"nested menu retains outer scope");
  check(allow(noLyrics).equals(false),"menu scope cleared");
  try{call(menu,new p.b9p0(),()->{throw new IllegalStateException("fixture");});throw new AssertionError("error swallowed");}catch(IllegalStateException expected){}
  check(allow(noLyrics).equals(false),"exception clears menu scope");
  nativePlayback.a=0; check(call(availability,nativePlayback,()->false).equals(false),"other merged availability branch untouched");nativePlayback.a=1;
  nativeLayout.a=1;check(call(visibility,nativeLayout,()->false).equals(false),"other merged layout branch untouched");nativeLayout.a=2;
  nativePlayback.b=false;nativePlayback.c=false;call(availability,nativePlayback,()->false);
  nativeLayout.b=false;nativeLayout.c=true;nativeLayout.d=true;nativeLayout.e=true;call(visibility,nativeLayout,()->false);
  android.view.ViewGroup host=(android.view.ViewGroup)SpotifyInlineLyrics.createView(new android.content.Context());host.attach();
  check(host.children.size()==1,"DJ song mounts inline even native lyrics absent");
  nativeLayout.c=false;call(visibility,nativeLayout,()->false);check(host.children.isEmpty(),"saved user off hides inline");
  nativeLayout.c=true;call(visibility,nativeLayout,()->false);check(host.children.size()==1,"user on remounts inline");
  nativePlayback.c=true;call(availability,nativePlayback,()->false);check(host.children.isEmpty(),"video still hides inline");
  nativePlayback.c=false;call(availability,nativePlayback,()->false);check(host.children.size()==1,"return to audio remounts inline");
  host.detach();check(host.children.isEmpty(),"detached host releases preview");host.attach();check(host.children.size()==1,"host attachment restores preview");
  p.nba0 renderer=new p.nba0();
  Method render=method(p.nba0.class,"c1",Object.class,Object.class,Object.class,Object.class,Object.class);
  Object unit=XposedBridge.call(render,renderer,new Object[]{null,new p.lba0(),null,new p.ryz(),0},()->{throw new AssertionError("native renderer executed");});
  check(unit==p.x181.a&&p.AndroidViewFixture.renders==1,"empty native model uses ivLyrics composition");
 }
 static void nativeAvailability() throws Throwable {
  var profile = SpotifyHostProfile.V9_2_12;
  check(install(profile) == 1, "only native inline renderer hooked");
  check(!XposedBridge.isHooked(availability) && !XposedBridge.isHooked(menu)
        && !XposedBridge.isHooked(trackGate), "host gates retained");
  var render = method(p.ohg0.class, "e", Object.class, Object.class, Object.class, Object.class, Object.class);
  var model = new p.a2k0();
  var composer = new p.oul();
  Object[] args = {null, model, null, composer, 0};
  Object unchanged = new Object();
  check(XposedBridge.call(render, new p.ohg0((byte) 24), args, () -> unchanged) == unchanged,
        "unavailable lyrics placeholder uses native renderer");
  model.c = new p.y1k0();
  check(XposedBridge.call(render, new p.ohg0((byte) 23), args, () -> unchanged) == unchanged,
        "unrelated renderer branch retained");
  check(p.AndroidViewFixture.renders == 0, "unavailable and unrelated calls skip AndroidView");
  check(XposedBridge.call(render, new p.ohg0((byte) 24), args, () -> unchanged) == p.r3p1.a,
        "native inline lyrics emits ivLyrics and returns host Unit");
  check(p.AndroidViewFixture.composer == composer && p.AndroidViewFixture.renders == 1,
        "host composer forwarded exactly once");
  var inline = (android.view.ViewGroup) p.AndroidViewFixture.view;
  inline.attach();
  check(inline.children.size() == 1, "native inline slot mounts preview");
  inline.detach();
  check(inline.children.isEmpty(), "native inline disposal removes preview");

  ComposeAdapter.cardView(InlineHooksRegression.class.getClassLoader(), profile.compose).render(composer);
  check(p.AndroidViewFixture.renders == 2 && p.AndroidViewFixture.composer == composer,
        "card uses the same AndroidView ABI and square aspect ratio");

  SpotifyLyricsOrder.install(InlineHooksRegression.class.getClassLoader(), profile);
  var filter = method(p.q7u0.class, "c", p.joi1.class, Set.class);
  p.j7u0 other = new p.j7u0() {};
  var lyrics = new p.q6u0();
  var source = new ArrayList<>(List.of(other, lyrics));
  check(XposedBridge.call(filter, null, new Object[]{null, Set.of()}, () -> source).equals(List.of(lyrics, other)),
        "existing lyrics card comes first");
  check(source.equals(List.of(other, lyrics)), "native section list preserved");
  var filtered = new ArrayList<>(List.of(other));
  check(XposedBridge.call(filter, null, new Object[]{null, Set.of()}, () -> filtered) == filtered,
        "filtered lyrics card stays absent");
 }
 static void modern(SpotifyHostProfile profile, Object renderer, int renderBranch, Object model,
                    Object composer, Object unit, Object layout)throws Throwable {
  check(install(profile) == 2, "only inline visibility and renderer hooks installed");
  check(!XposedBridge.isHooked(availability), "legacy playback availability hook absent");
  check(!XposedBridge.isHooked(menu), "legacy menu hook absent");
  check(!XposedBridge.isHooked(trackGate), "legacy menu track gate hook absent");
  var legacyPlayback = new p.jm7();
  legacyPlayback.a = 1;
  check(call(availability, legacyPlayback, () -> false).equals(false), "native availability result retained");
  var noLyrics = new ContextTrack("spotify:track:0123456789012345678901", Map.of());
  check(menuFor(noLyrics).equals(false), "native menu still rejects tracks without native lyrics");

  boolean threeInputs = layout instanceof p.c1x;
  Method render = method(renderer.getClass(), threeInputs ? "b1" : "a1", Object.class, Object.class, Object.class, Object.class, Object.class);
  Field branch = renderer.getClass().getField("a");
  Object[] renderArgs = {null, model, null, composer, 0};
  Object nativeResult = new Object();
  branch.setByte(renderer, (byte)(renderBranch - 1));
  check(XposedBridge.call(render, renderer, renderArgs, () -> nativeResult) == nativeResult, "other renderer branch retained");
  branch.setByte(renderer, (byte)renderBranch);
  renderArgs[1] = new Object();
  check(XposedBridge.call(render, renderer, renderArgs, () -> nativeResult) == nativeResult, "unrelated model retained");
  renderArgs[1] = model;
  renderArgs[3] = new Object();
  check(XposedBridge.call(render, renderer, renderArgs, () -> nativeResult) == nativeResult, "unrelated composer retained");
  renderArgs[3] = composer;
  check(p.AndroidViewFixture.renders == 0, "other renderer calls skip AndroidView");
  check(XposedBridge.call(render, renderer, renderArgs, () -> nativeResult) == unit, "inline branch returns host Unit");
  check(p.AndroidViewFixture.renders == 1 && p.AndroidViewFixture.composer == composer, "inline branch uses host AndroidView");
  var host = (android.view.ViewGroup)p.AndroidViewFixture.view;
  host.attach();
  check(host.children.isEmpty(), "preview waits for layout availability");

  Method visible = method(layout.getClass(), "invokeSuspend", Object.class);
  Class<?> shape = layout.getClass();
  Field layoutBranch = shape.getField("a");
  Field canvas = shape.getField("b");
  Field enabled = shape.getField("c");
  Field available = threeInputs ? null : shape.getField("d");
  Field mixing = shape.getField(threeInputs ? "d" : "e");
  enabled.setBoolean(layout, true);
  if (!threeInputs) available.setBoolean(layout, true);
  mixing.setBoolean(layout, true);
  layoutBranch.setByte(layout, (byte)(threeInputs ? 3 : 2));
  check(call(visible, layout, () -> false).equals(false), "other layout branch retained");
  check(host.children.isEmpty(), "other layout branch leaves preview alone");
  layoutBranch.setByte(layout, (byte)(threeInputs ? 2 : 3));
  check(call(visible, layout, () -> nativeResult) == nativeResult, "non-boolean coroutine result retained");
  check(host.children.isEmpty(), "non-boolean result leaves preview alone");
  for (int bits = 0; bits < 16; bits++) {
   boolean canvasBlocked = (bits & 1) != 0;
   boolean prefEnabled = (bits & 2) != 0;
   boolean playbackAvailable = threeInputs || (bits & 4) != 0;
   boolean mixingBlocked = (bits & 8) != 0;
   canvas.setBoolean(layout, canvasBlocked);
   enabled.setBoolean(layout, prefEnabled);
   if (!threeInputs) available.setBoolean(layout, playbackAvailable);
   mixing.setBoolean(layout, mixingBlocked);
   boolean expected = !canvasBlocked && prefEnabled && playbackAvailable;
   check(call(visible, layout, () -> expected && !mixingBlocked).equals(expected), "layout flags " + bits);
   check(host.children.size() == (expected ? 1 : 0), "preview follows layout flags " + bits);
  }
  host.detach();
 }
}'''
}


def add_host_shapes(renderer, render_method, visibility, branch_type, model, unit, composer,
                    function, modifier, android_view, view_method, empty, width, padding,
                    padding_method, width_args, flags="b,c,d,e"):
    files.update({
        f"p/{renderer}.java": f"""package p; public class {renderer} {{
 public {branch_type} a;
 public Object {render_method}(Object a,Object b,Object c,Object d,Object e){{return null;}}
}}""",
        f"p/{model}.java": f"package p; public class {model} {{}}",
        f"p/{composer}.java": f"package p; public class {composer} {{}}",
        f"p/{unit}.java": f"package p; public class {unit} {{ public static final Object a=new Object(); }}",
        f"{function.replace('.', '/')}.java": (
            f"package {function.rsplit('.', 1)[0]}; public interface {function.rsplit('.', 1)[1]} {{"
            " android.view.View invoke(android.content.Context context); }"
        ),
        f"p/{modifier}.java": f"""package p; public class {modifier} {{
 private final String stages;
 public {modifier}(String stages) {{ this.stages = stages; }}
 public String stages() {{ return stages; }}
}}""",
        f"p/{empty}.java": f"package p; public class {empty} {{ public static final {modifier} a=new {modifier}(\"empty\"); }}",
        f"p/{width}.java": f"""package p; public class {width} {{
 public static {modifier} f({width_args}) {{
  if (fraction != 1f) throw new AssertionError("unexpected width");
  return new {modifier}(base.stages() + ",width");
 }}
}}""",
        f"p/{padding}.java": f"""package p; public class {padding} {{
 public static {modifier} {padding_method}(float horizontal,float vertical,int defaults,{modifier} base) {{
  if (horizontal != 8f || vertical != 0f || defaults != 2) throw new AssertionError("unexpected padding");
  return new {modifier}(base.stages() + ",padding");
 }}
}}""",
        f"p/{android_view}.java": f"""package p; public class {android_view} {{
 public static void {view_method}({function} factory,{modifier} modifier,{function} update,
                                  {composer} composer,int flags,int defaults) {{
  AndroidViewFixture.record(composer, factory.invoke(new android.content.Context()),
                            modifier.stages(), update, flags, defaults);
 }}
}}""",
    })

    if visibility is not None:
        files[f"p/{visibility}.java"] = f"""package p; public class {visibility} {{
 public {branch_type} a; public boolean {flags};
 public Object invokeSuspend(Object value){{return false;}}
}}"""


add_host_shapes("nba0", "c1", "cp5", "int", "lba0", "x181", "ryz", "kotlin.jvm.functions.Function1",
                "wmg0", "jy81", "b", "tmg0", "bo01", "tld1", "y", "float fraction,wmg0 base")
add_host_shapes("vch0", "a1", "ww6", "byte", "urh0", "vel1", "lvk", "p.bn50",
                "tzo0", "os5", "a", "qzo0", "htc1", "j6s1", "C", "tzo0 base,float fraction")
add_host_shapes("rxh0", "a1", "cy6", "byte", "e3i0", "j2m1", "a1l", "p.xy50",
                "ldp0", "ft5", "b", "idp0", "ded1", "dus1", "T", "ldp0 base,float fraction")

add_host_shapes("hrg0", "b1", "c1x", "byte", "z0j0", "dkn1", "acl", "p.ci60",
                "yfq0", "vv5", "a", "vfq0", "koe1", "xfu1", "s", "yfq0 base,float fraction", "b,c,d")

add_host_shapes("ohg0", "e", None, "byte", "a2k0", "r3p1", "oul", "p.db70",
                "xkr0", "sz5", "a", "ukr0", "j2g1", "e4w1", "z", "xkr0 base,float fraction")
files.update({
    "p/ohg0.java": """package p; public class ohg0 {
 public final byte a; public ohg0(byte branch){a=branch;}
 private Object e(Object a,Object b,Object c,Object d,Object e){return null;}
}""",
    "p/a2k0.java": "package p; public class a2k0 { public z1k0 c; }",
    "p/z1k0.java": "package p; public interface z1k0 {}",
    "p/y1k0.java": "package p; public class y1k0 implements z1k0 {}",
    "p/ukr0.java": """package p; public class ukr0 extends xkr0 {
 public static final ukr0 a=new ukr0();
 private ukr0(){super("empty");}
}""",
    "p/rn7.java": """package p; final class rn7 extends xkr0 {
 public rn7(float ratio, boolean heightFirst) {
  super("square");
  if (ratio != 1f || heightFirst) throw new AssertionError("unexpected aspect ratio");
 }
}""",
    "p/j7u0.java": "package p; public interface j7u0 {}",
    "p/q6u0.java": "package p; public class q6u0 implements j7u0 {}",
    "p/joi1.java": "package p; public interface joi1 {}",
    "p/q7u0.java": """package p; import java.util.*; public class q7u0 {
 public static ArrayList<j7u0> c(joi1 state, Set<?> filters){throw new AssertionError();}
}""",
})

source = ROOT / "spotify-module/src/main/java/dev/ivlyrics/spotify"
with TemporaryDirectory(prefix="ivlyrics-inline-hooks-") as temp:
    work = Path(temp)
    for name, content in files.items():
        path = work / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
    production = ("SpotifyHostProfile.java", "ComposeAdapter.java", "SpotifyInlineLyrics.java",
                  "SpotifyInlineLyricsMenu.java", "SpotifyLyricsOrder.java")
    subprocess.run([java_tool("javac"), "-d", str(work), *(str(work / name) for name in files),
                    *(str(source / name) for name in production)], check=True)
    print("Production hooks and Compose adapter with synthetic host/Android/Xposed fixtures.", flush=True)
    # Each host process starts with fresh hook registrations and inline gate state.
    for case in ("version selection", "9.1.80", "9.2.4", "9.2.6", "9.2.8", "9.2.12"):
        subprocess.run([java_tool("java"), "-cp", str(work), "dev.ivlyrics.spotify.InlineHooksRegression",
                        case], check=True)

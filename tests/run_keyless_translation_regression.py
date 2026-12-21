#!/usr/bin/env python3
"""Exercise the shared Bing and Google client with synthetic HTTP responses in a standalone JVM."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, classpath, java_tool, json_jar

work = REPORTS / "keyless-translation"
work.mkdir(parents=True, exist_ok=True)
deps = classpath(work, json_jar())
sources = [SHARED / "KeylessTranslationProviders.java",
           ROOT / "tests/kr/ivlis/ivlyricsandroid/KeylessTranslationRegression.java"]
subprocess.run([java_tool("javac"), "-cp", deps, "-d", str(work), *map(str, sources)], check=True)
subprocess.run([java_tool("java"), "-cp", deps, "kr.ivlis.ivlyricsandroid.KeylessTranslationRegression"],
               check=True, timeout=30)

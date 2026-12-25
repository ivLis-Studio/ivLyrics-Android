#!/usr/bin/env python3
"""Parse AI research answers with the production code and Android's reading of JSON null."""
import subprocess
from regression_runtime import ROOT, SHARED, REPORTS, android_jar, classpath, compiled_classes, java_tool, json_jar

work = REPORTS / "research-document"
work.mkdir(parents=True, exist_ok=True)
fixture = work / "ResearchDocumentRegression.java"
fixture.write_text((ROOT / "tests/ResearchDocumentRegression.java.in").read_text())
cp = classpath(work, json_jar(), compiled_classes("shared"), android_jar())
subprocess.run([java_tool("javac"), "-encoding", "UTF-8", "-cp", cp, "-d", str(work),
                str(SHARED / "ResearchDocument.java"), str(fixture)], check=True)
result = subprocess.run([java_tool("java"), "-cp", cp, "kr.ivlis.ivlyricsandroid.ResearchDocumentRegression"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=60)
(work / "result.txt").write_text(result.stdout)
print(result.stdout, end="")
raise SystemExit(result.returncode)

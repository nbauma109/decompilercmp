#!/usr/bin/env bash
set -euo pipefail

DECOMPILER="${1:?Usage: $0 <decompiler-name>}"
WORKDIR="${TMPDIR:-/tmp}/decompiler-master-build/$DECOMPILER"
rm -rf "$WORKDIR"
mkdir -p "$WORKDIR"

install_and_rebuild() {
  local module="$1"
  local group_id="$2"
  local artifact_id="$3"
  local jar_file="$4"
  local ver="999-master-SNAPSHOT"

  mvn -ntp install:install-file \
    -Dfile="$jar_file" \
    -DgroupId="$group_id" \
    -DartifactId="$artifact_id" \
    -Dversion="$ver" \
    -Dpackaging=jar \
    -q

  python3 -c "
import re, sys
p = 'decompilers/${module}/pom.xml'
s = open(p).read()
pattern = r'(<groupId>' + re.escape('${group_id}') + r'</groupId>\s*<artifactId>' + re.escape('${artifact_id}') + r'</artifactId>\s*<version>)[^<]+(</version>)'
s2, n = re.subn(pattern, r'\g<1>${ver}\2', s)
assert n == 1, f'Expected 1 match in {p}, got {n}'
open(p, 'w').write(s2)
"
  mvn -ntp -pl "decompilers/${module}" clean package -DskipTests -B -q
}

case "$DECOMPILER" in
  CFR-0.152)
    git clone --depth 1 https://github.com/leibnitz27/cfr.git "$WORKDIR/repo"
    JAVA_HOME="${JAVA_HOME_8_X64:-${TARGET_JAVA_HOME:-$JAVA_HOME}}" mvn -ntp -f "$WORKDIR/repo/pom.xml" package -DskipTests -B -q
    JAR=$(find "$WORKDIR/repo/target" -maxdepth 1 -name 'cfr-*.jar' ! -name '*-sources*' ! -name '*-javadoc*' | head -n1)
    install_and_rebuild "cfr" "org.benf" "cfr" "$JAR"
    ;;
  CFR-nbauma109)
    git clone --depth 1 https://github.com/nbauma109/cfr.git "$WORKDIR/repo"
    JAVA_HOME="${JAVA_HOME_8_X64:-${TARGET_JAVA_HOME:-$JAVA_HOME}}" mvn -ntp -f "$WORKDIR/repo/pom.xml" package -DskipTests -B -q
    JAR=$(find "$WORKDIR/repo/target" -maxdepth 1 -name 'cfr-*.jar' ! -name '*-sources*' ! -name '*-javadoc*' | head -n1)
    install_and_rebuild "cfr-nbauma109" "com.github.nbauma109" "cfr" "$JAR"
    ;;
  Procyon-0.6.0)
    git clone --depth 1 https://github.com/mstrobel/procyon.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && JAVA_HOME="${JAVA_HOME_8_X64:-${TARGET_JAVA_HOME:-$JAVA_HOME}}" ./gradlew publishToMavenLocal -x test --no-daemon -q)
    POM_PATH=$(find "$HOME/.m2/repository" -path "*/procyon-compilertools/*/*.pom" -printf "%T@ %p\n" | sort -n | tail -n1 | cut -d' ' -f2-)
    python3 -c "
import xml.etree.ElementTree as ET, re
tree = ET.parse('$POM_PATH')
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
root = tree.getroot()
g = (root.find('m:groupId', ns) or root.find('groupId')).text
v = (root.find('m:version', ns) or root.find('version')).text
p = 'decompilers/procyon/pom.xml'
s = open(p).read()
s = re.sub(r'<groupId>[^<]+</groupId>\s*<artifactId>procyon-compilertools</artifactId>\s*<version>[^<]+</version>',
           f'<groupId>{g}</groupId>\n            <artifactId>procyon-compilertools</artifactId>\n            <version>{v}</version>', s)
open(p, 'w').write(s)
"
    mvn -ntp -pl decompilers/procyon clean package -DskipTests -B -q
    ;;
  Procyon-nbauma109)
    git clone --depth 1 https://github.com/nbauma109/procyon.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && ./gradlew publishToMavenLocal -x test --no-daemon -q)
    POM_PATH=$(find "$HOME/.m2/repository" -path "*/procyon-compilertools/*/*.pom" -printf "%T@ %p\n" | sort -n | tail -n1 | cut -d' ' -f2-)
    python3 -c "
import xml.etree.ElementTree as ET, re
tree = ET.parse('$POM_PATH')
ns = {'m': 'http://maven.apache.org/POM/4.0.0'}
root = tree.getroot()
g = (root.find('m:groupId', ns) or root.find('groupId')).text
v = (root.find('m:version', ns) or root.find('version')).text
p = 'decompilers/procyon-nbauma109/pom.xml'
s = open(p).read()
s = re.sub(r'<groupId>[^<]+</groupId>\s*<artifactId>procyon-compilertools</artifactId>\s*<version>[^<]+</version>',
           f'<groupId>{g}</groupId>\n            <artifactId>procyon-compilertools</artifactId>\n            <version>{v}</version>', s)
open(p, 'w').write(s)
"
    mvn -ntp -pl decompilers/procyon-nbauma109 clean package -DskipTests -B -q
    ;;
  JADX)
    git clone --depth 1 https://github.com/skylot/jadx.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && ./gradlew :jadx-core:publishToMavenLocal :jadx-java-input:publishToMavenLocal -x test --no-daemon -q)
    VER=$(grep -m1 "version" "$WORKDIR/repo/build.gradle.kts" | sed -E "s/.*['\"]([^'\"]+)['\"].*/\1/" || true)
    if [ -n "$VER" ]; then
      sed -i.bak -E "s|<version\.jadx>[^<]+</version\.jadx>|<version.jadx>${VER}</version.jadx>|" decompilers/jadx/pom.xml
      rm -f decompilers/jadx/pom.xml.bak
      mvn -ntp -pl decompilers/jadx clean package -DskipTests -B -q
    fi
    ;;
  Fernflower)
    git clone --depth 1 https://github.com/nbauma109/fernflower-decompiler.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && ./gradlew jar --no-daemon -q)
    JAR=$(find "$WORKDIR/repo/build/libs" -maxdepth 1 -name '*.jar' ! -name '*-sources*' | head -n1)
    install_and_rebuild "fernflower" "com.jetbrains.intellij.java" "java-decompiler-engine" "$JAR"
    ;;
  Vineflower)
    git clone --depth 1 https://github.com/Vineflower/vineflower.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && ./gradlew jar --no-daemon -q)
    JAR=$(find "$WORKDIR/repo/build/libs" -maxdepth 1 -name 'vineflower-*.jar' ! -name '*-sources*' ! -name '*-slim*' | head -n1)
    install_and_rebuild "vineflower" "org.vineflower" "vineflower" "$JAR"
    ;;
  JD-Core-v0)
    git -C external/jd-core-v0 fetch origin branch-jd-core-v0
    git -C external/jd-core-v0 checkout origin/branch-jd-core-v0
    mvn -ntp -pl decompilers/jd-core-v0 clean package -DskipTests -B -q
    ;;
  JD-Core-v0-nbauma109)
    git clone --depth 1 https://github.com/nbauma109/jd-core-v0.git "$WORKDIR/repo"
    mvn -ntp -f "$WORKDIR/repo/pom.xml" package -DskipTests -B -q
    JAR=$(find "$WORKDIR/repo/target" -maxdepth 1 -name 'jd-core-v0-*.jar' ! -name '*-sources*' ! -name '*-javadoc*' | head -n1)
    install_and_rebuild "jd-core-v0-nbauma109" "io.github.nbauma109" "jd-core-v0" "$JAR"
    ;;
  JD-Core-1.1.3)
    git clone --depth 1 https://github.com/java-decompiler/jd-core.git "$WORKDIR/repo"
    (cd "$WORKDIR/repo" && JAVA_HOME="${JAVA_HOME_8_X64:-${TARGET_JAVA_HOME:-$JAVA_HOME}}" ./gradlew jar --no-daemon -q)
    JAR=$(find "$WORKDIR/repo/build/libs" -maxdepth 1 -name 'jd-core-*.jar' ! -name '*-sources*' | head -n1)
    install_and_rebuild "jd-core" "com.github.java-decompiler" "jd-core" "$JAR"
    ;;
  JD-Core-nbauma109)
    git clone --depth 1 https://github.com/nbauma109/jd-core.git "$WORKDIR/repo"
    mvn -ntp -f "$WORKDIR/repo/pom.xml" package -DskipTests -B -q
    JAR=$(find "$WORKDIR/repo/target" -maxdepth 1 -name 'jd-core-*.jar' ! -name '*-sources*' ! -name '*-javadoc*' | head -n1)
    install_and_rebuild "jd-core-nbauma109" "io.github.nbauma109" "jd-core" "$JAR"
    ;;
  Krakatau)
    git -C external/Krakatau fetch origin master
    git -C external/Krakatau checkout origin/master
    ;;
  *)
    echo "Unknown decompiler: $DECOMPILER" >&2
    exit 1
    ;;
esac

#!/usr/bin/env bash
# Builds the app and packages it for Linux (Mint, Ubuntu, Fedora...) as an application
# folder with its own Java runtime. Run with --help for the options.
set -euo pipefail

name=VideoCaptureProcessor
module=com.wheezy.apps.vidcapproc/com.wheezy.apps.vidcapproc.VideoCaptureProcessor
project=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)

usage() {
  cat <<EOF
Usage: ./package.sh [options]

Creates <destination>/$name, started with <destination>/$name/$name.sh.
The app keeps its settings, games, icons, clip marks and logs in that folder, so
running this again replaces only the program files and leaves everything else alone.

  -d, --destination DIR  where to create the application folder (default: dist in the project)
  -j, --java-home DIR    the JDK to build with, 25 or newer (default: the newest one found)
  -m, --menu-entry       also add the app to your applications menu
  -s, --skip-tests       package without running the tests
  -h, --help             show this help
EOF
}

fail() {
  echo "Error: $*" >&2
  exit 1
}

destination=$project/dist
java_home=
menu_entry=false
skip_tests=false
maven_arguments=(clean package)

while [ $# -gt 0 ]; do
  case $1 in
    -d | --destination) [ $# -ge 2 ] || fail "$1 needs a folder"; destination=$2; shift 2 ;;
    -j | --java-home) [ $# -ge 2 ] || fail "$1 needs a folder"; java_home=$2; shift 2 ;;
    -m | --menu-entry) menu_entry=true; shift ;;
    -s | --skip-tests) skip_tests=true; maven_arguments+=(-DskipTests); shift ;;
    -h | --help) usage; exit 0 ;;
    *) usage >&2; fail "unknown option $1" ;;
  esac
done

[ "$(uname -s)" = Linux ] || fail "this script is for Linux. On Windows use package.cmd."
# The tests open windows, and without a display they hang instead of failing
$skip_tests || [ -n "${DISPLAY:-}" ] ||
  fail "the tests need a graphical session. Run this from the desktop, or pass --skip-tests."

# The version of the JDK in a folder; fails if it is not a JDK 25 or newer with jpackage
jdk_version() {
  [ -x "$1/bin/jpackage" ] && [ -f "$1/release" ] || return 1
  local version
  version=$(sed -n 's/^JAVA_VERSION="\([0-9.]*\).*/\1/p' "$1/release")
  [ -n "$version" ] && [ "${version%%.*}" -ge 25 ] || return 1
  echo "$version"
}

find_jdk() {
  local candidates=() folder version on_path
  [ -n "${JAVA_HOME:-}" ] && candidates+=("$JAVA_HOME")
  if on_path=$(command -v jpackage); then
    candidates+=("$(dirname "$(dirname "$(readlink -f "$on_path")")")")
  fi
  candidates+=(/usr/lib/jvm/* /opt/* "$HOME"/.sdkman/candidates/java/*)
  for folder in "${candidates[@]}"; do
    if version=$(jdk_version "$folder"); then
      printf '%s\t%s\n' "$version" "$folder"
    fi
  done | sort -t "$(printf '\t')" -k1,1Vr | sed -n '1s/^[^\t]*\t//p'
}

# Check everything that can be checked before the slow build
if [ -z "$java_home" ]; then
  java_home=$(find_jdk)
  [ -n "$java_home" ] || fail "no JDK 25 or newer was found. Install one, or pass --java-home with its folder."
  echo "Using the JDK in $java_home"
else
  jdk_version "$java_home" >/dev/null || fail "$java_home is not a JDK 25 or newer with jpackage."
fi
java_home=$(cd "$java_home" && pwd)
command -v mvn >/dev/null || fail "Maven (mvn) was not found. Install it, for example: sudo apt install maven"
command -v objcopy >/dev/null || fail "objcopy was not found. Install it, for example: sudo apt install binutils"

mkdir -p "$destination"
destination=$(cd "$destination" && pwd)
app_folder=$destination/$name
launcher=$app_folder/$name.sh
binary=$app_folder/bin/$name

# A desktop entry cannot hold every character in a path without escaping
if $menu_entry; then
  case $app_folder in
    *[\"\`\$\\%]*) fail "--menu-entry cannot handle the characters in $app_folder. Choose another destination." ;;
  esac
fi

# Never replace files in a folder this script did not make
if [ -e "$app_folder" ] && [ ! -e "$binary" ] && [ -n "$(ls -A "$app_folder")" ]; then
  fail "$app_folder already exists and holds something other than a packaged app. Choose another destination."
fi

assert_not_running() {
  local process
  for process in /proc/[0-9]*; do
    if [ "$(readlink "$process/exe" 2>/dev/null)" = "$binary" ]; then
      fail "$binary is running. Close it and run this script again."
    fi
  done
}
assert_not_running

staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT

cd "$project"
JAVA_HOME=$java_home mvn "${maven_arguments[@]}"

jars=(target/video-capture-processor-*.jar)
[ ${#jars[@]} -eq 1 ] && [ -f "${jars[0]}" ] || fail "expected one application jar in target."

# jaxb.runtime is only found as a service, so it has to be added by name.
# The picture decoders are not full modules, so jpackage cannot build them into the
# runtime: as its input they are copied into "app" and put on the class path.
"$java_home/bin/jpackage" --type app-image --name "$name" --dest "$staging" \
  --input "$project/target/decoders" \
  --module-path "$project/${jars[0]}:$project/target/modules" \
  --module "$module" \
  --add-modules org.glassfish.jaxb.runtime \
  --icon "$project/src/main/resources/com/wheezy/apps/vidcapproc/icons/VCPAppIcon.png" \
  --java-options '--enable-native-access=javafx.graphics'

# The app may have been started while the build ran
assert_not_running
mkdir -p "$app_folder"
for item in bin lib; do
  rm -rf "${app_folder:?}/$item"
  cp -R "$staging/$name/$item" "$app_folder/$item"
done
# The licenses of what the app is built from travel with it
cp -f "$project/THIRD-PARTY-NOTICES.txt" "$app_folder/"

# The app reads and writes in the folder it is started from, so the launcher goes there first
cat >"$launcher" <<EOF
#!/bin/sh
cd "\$(dirname "\$(readlink -f "\$0")")" && exec bin/$name "\$@"
EOF
chmod +x "$launcher"

if $menu_entry; then
  applications=${XDG_DATA_HOME:-$HOME/.local/share}/applications
  mkdir -p "$applications"
  cat >"$applications/$name.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Video Capture Processor
Comment=Sort game capture recordings
Exec="$launcher"
Path=$app_folder
Icon=$app_folder/lib/$name.png
Terminal=false
Categories=AudioVideo;Utility;
EOF
  echo "Added to the applications menu: $applications/$name.desktop"
fi

echo "Packaged app: $launcher"

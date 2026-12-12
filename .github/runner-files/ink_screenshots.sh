#!/usr/bin/env bash
# Opens the debug build on the emulator under the Sumi theme and saves screenshots of the main
# screens to screenshots/. Used by .github/workflows/ink_screenshots.yml.
set -u

APK="$1"
PKG="eu.kanade.tachiyomi.debugKarasu"
ACTIVITY="$PKG/eu.kanade.tachiyomi.ui.main.MainActivity"
OUT="screenshots"
mkdir -p "$OUT"

adb install -r -g "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true

# Skip onboarding and pick the dark side of the Sumi theme (night_mode 2 = always dark).
write_prefs() {
  local night="$1"
  adb shell am force-stop "$PKG"
  adb shell "run-as $PKG mkdir -p shared_prefs"
  adb shell "run-as $PKG sh -c 'cat > shared_prefs/${PKG}_preferences.xml'" <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="__APP_STATE_onboarding_complete" value="true" />
    <int name="night_mode" value="$night" />
</map>
EOF
}

shot() {
  local name="$1" action="$2"
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACTIVITY" -a "$action" -f 0x10008000 >/dev/null
  sleep 8
  adb exec-out screencap -p > "$OUT/$name.png"
  echo "saved $name"
}

write_prefs 2
# First start lets the app set itself up; its screenshot is not kept.
adb shell am start -W -n "$ACTIVITY" >/dev/null
sleep 15

shot 01-biblioteca eu.kanade.tachiyomi.SHOW_LIBRARY
shot 02-recentes eu.kanade.tachiyomi.SHOW_RECENTLY_READ
shot 03-atualizacoes eu.kanade.tachiyomi.SHOW_RECENTLY_UPDATED
shot 04-navegar eu.kanade.tachiyomi.SHOW_BROWSE
shot 05-extensoes eu.kanade.tachiyomi.EXTENSIONS
shot 06-downloads eu.kanade.tachiyomi.SHOW_DOWNLOADS
shot 07-ajustes-leitor eu.kanade.tachiyomi.READER_SETTINGS
shot 08-calendario eu.kanade.tachiyomi.SHOW_RELEASE_CALENDAR
shot 09-fontes-quebradas eu.kanade.tachiyomi.SHOW_BROKEN_SOURCES
shot 10-erros-atualizacao eu.kanade.tachiyomi.SHOW_UPDATE_ERRORS

# The light side of the theme, for comparison.
write_prefs 1
shot 11-biblioteca-claro eu.kanade.tachiyomi.SHOW_LIBRARY
shot 12-ajustes-leitor-claro eu.kanade.tachiyomi.READER_SETTINGS

ls -la "$OUT"

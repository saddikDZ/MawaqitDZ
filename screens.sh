#!/bin/bash
P=dz.beziousoft.mawaqit; mkdir -p shots; L=shots/log.txt; : > $L
shot(){ adb exec-out screencap -p > shots/$1.png; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml /tmp/u.xml >/dev/null
  xy=$(python3 -c "
import re,sys,html
s=open('/tmp/u.xml').read()
m=[n for n in re.findall(r'<node[^>]*>',s) if html.unescape(re.search(r' text=\"([^\"]*)\"',n).group(1))==sys.argv[1]]
if m:
  a=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',m[-1]).group(1)))); print((a[0]+a[2])//2,(a[1]+a[3])//2)" "$1")
  echo "tap $1 -> $xy" >> $L; [ -n "$xy" ] && adb shell input tap $xy; sleep 2; }
clock(){ adb shell "su 0 date $1" >/dev/null; adb shell "su 0 am broadcast -a android.intent.action.TIME_SET -p $P" >/dev/null; sleep 3; }
prefs(){ adb shell am force-stop $P; echo "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>$1</map>" > /tmp/m.xml; adb shell "mkdir -p /data/data/$P/shared_prefs"; adb push /tmp/m.xml /data/data/$P/shared_prefs/mawaqit.xml >/dev/null
  U=$(adb shell stat -c %u /data/data/$P | tr -d '\r'); adb shell "chown -R $U:$U /data/data/$P/shared_prefs; restorecon -R /data/data/$P"; }
open(){ adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4; }
B='<boolean name="chosen" value="true" /><int name="wilaya" value="44" />'
adb root; sleep 3; adb wait-for-device
adb shell settings put global auto_time 0; adb shell settings put global auto_time_zone 0; adb shell setprop persist.sys.timezone Africa/Algiers
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS; adb shell appops set $P SCHEDULE_EXACT_ALARM allow; adb shell dumpsys deviceidle whitelist +$P >/dev/null
adb logcat -c; clock 122516022026.00

prefs "$B<string name=\"eidName\">عائلة بن أحمد</string><string name=\"background\">night</string>"; open; shot 1_today
adb push app/src/main/res/drawable-nodpi/bg_dawn.jpg /sdcard/Pictures/t.jpg >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/t.jpg >/dev/null; adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1; sleep 3
tap الإعدادات; tap "صورة من هاتفي"; sleep 4; shot 2_picker
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml shots/picker.xml
xy=$(python3 -c "
import re
s=open('shots/picker.xml').read()
for n in re.findall(r'<node[^>]*>',s):
  if re.search(r'content-desc=\"(Photo|Media)[^\"]*\"',n) or 'icon_thumbnail' in n:
    a=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n).group(1)))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break")
echo "picker $xy" >> $L; [ -n "$xy" ] && adb shell input tap $xy; sleep 4; shot 3_after_pick; tap المواقيت; shot 4_own_today; adb shell ls -la /data/data/$P/files >> $L; adb shell input keyevent HOME
nextms(){ adb shell dumpsys alarm | tr -d '\r' | grep -A1 "RTC_WAKEUP #.*$P" | grep -oE "origWhen [0-9]+|origWhen=[0-9-]+ [0-9:]+" | head -1; }
clock 030919302027.00; sleep 2
for k in 1 2 3 4 5; do
  ms=$(adb shell dumpsys alarm | tr -d '\r' | grep "RTC_WAKEUP #" | grep "$P" | grep -oE "origWhen [0-9]+" | cut -d' ' -f2 | sort | head -1); echo "next $(TZ=Africa/Algiers date -d @$((ms/1000)) '+%F %T')" >> $L
  adb shell "su 0 date @$((ms/1000-6))" >/dev/null; sleep 12
  adb shell dumpsys notification --noredact | tr -d '\r' | grep -E "pkg=$P|android.title=|android.text=" | grep -A2 "$P" >> $L
  adb shell dumpsys notification --noredact | grep -q "العيد غدًا" && break
done
adb shell cmd statusbar expand-notifications; sleep 2; shot 5_note; tap "العيد غدًا إن ثبت الهلال"; sleep 3; shot 6_from_note
adb shell settings put system font_scale 1.3; adb shell am force-stop $P; sleep 2; clock 122516022026.00
adb shell am start -W -n $P/.WidgetPreview >/dev/null; sleep 4; shot 7_widget_big; adb shell am force-stop $P; open; shot 8_big_today; adb shell settings put system font_scale 1.0
adb logcat -d | grep -E "FATAL|AndroidRuntime: (FATAL|java|	at)|$P.*(Exception|Error)" | head -40 >> $L
exit 0

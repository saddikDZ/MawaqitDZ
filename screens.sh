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



prefs "$B"; adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 4
tap المزيد; shot 1_more; tap "طريقة الاستعمال"; shot 2_guide; tap رجوع
adb shell am force-stop $P; prefs "$B<string name=\"lang\">fr</string>"; adb shell am start -W -n $P/.MainActivity --es page H >/dev/null; sleep 4; shot 3_guide_fr
prefs "$B<string name=\"adhan_main\">raw:andrewler</string>"; open; tap الإعدادات
for k in 1 2 3 4 5 6; do adb shell input swipe 500 1800 500 700 500; sleep 1; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "تسجيل أندرولر" && break; done; shot 4_adhans
play(){ adb shell am startservice --user 0 >/dev/null 2>&1; }
tap استماع; sleep 3; shot 5_listen; adb shell dumpsys audio | tr -d '\r' | grep -E "state:started" | head -3 >> $L
adb logcat -d | grep -E "FATAL|AndroidRuntime: (FATAL|java|	at)|$P.*(Exception|Error)" | head -40 >> $L
exit 0

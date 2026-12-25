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
prefs ""; open; shot 0_first
prefs "$B<string name=\"lang\">fr</string>"; open; shot 1_fr_today
tap Plus; shot 2_fr_more; tap "Direction de la qibla"; shot 3_fr_qibla; tap Retour; tap "Adhkar du soir"; shot 4_fr_adhkar; tap Retour
tap Réglages; shot 5_fr_settings; tap Sahara; tap Horaires; shot 6_fr_dunes
tap Ramadan; shot 7_fr_ramadan; tap "Partager le calendrier en image"; sleep 3; adb pull -q /data/data/$P/cache/shared shots/ ; adb shell input keyevent BACK; sleep 1
tap "Feuille à imprimer"; tap "Partager le PDF"; sleep 3; adb pull -q /data/data/$P/cache/shared shots/; adb shell input keyevent BACK
prefs "$B<string name=\"lang\">en</string><string name=\"background\">zellige</string>"; open; shot 8_en_today; tap Settings; adb shell input swipe 500 1800 500 700 600; sleep 1; shot 9_en_settings
prefs "$B<string name=\"eidName\">عائلة بن أحمد</string><string name=\"background\">night</string>"; clock 030912002027.00; open; shot 10_eid_banner
tap "أرسل معايدة العيد باسمك"; shot 11_eid; adb shell input swipe 500 1900 500 500 600; sleep 1; shot 12_eid2; adb shell input swipe 500 500 500 1900 400; sleep 1; tap "مشاركة المعايدة"; sleep 3; shot 13_share; adb pull -q /data/data/$P/cache/shared shots/; adb shell input keyevent BACK; adb shell input keyevent HOME
adb shell dumpsys alarm | tr -d '\r' | grep -A3 "$P" | grep -m2 origWhen >> $L
clock 030920432027.00; for i in 1 2; do adb shell dumpsys alarm | tr -d '\r' | grep "origWhen=" | grep -m1 "$(date +x)" ; done
adb shell cmd statusbar expand-notifications; sleep 2; shot 14_note; adb shell cmd statusbar collapse
adb shell settings put system font_scale 1.3; sleep 3; clock 122516022026.00
adb shell am start -W -n $P/.WidgetPreview >/dev/null; sleep 4; shot 15_widget_big; open; shot 16_big_today
adb shell settings put system font_scale 1.0
# صورة من الهاتف: ينسخها الاختبار مباشرة ثم يختارها
adb logcat -d | grep -E "FATAL|AndroidRuntime: (FATAL|java|	at)|$P.*(Exception|Error)" | head -40 >> $L
exit 0

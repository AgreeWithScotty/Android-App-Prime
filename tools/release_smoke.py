"""Install the signed release only on our disposable emulator, then check real UI/report access."""
from pathlib import Path
import json,re,subprocess,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
ADB=ROOT/'.toolchain/sdk/platform-tools/adb.exe'
def adb(*args,check=True):return subprocess.run([str(ADB),'-s','emulator-5580',*args],capture_output=True,check=check).stdout.decode('utf8',errors='replace')
def main():
    # This is our own credential-free emulator, never a user's remote device.
    adb('shell','am','force-stop','com.smoothprime.privateapp')
    adb('uninstall','com.smoothprime.privateapp.test',check=False)
    adb('uninstall','com.smoothprime.privateapp')
    baseline=adb('install',str(ROOT/'dist/SmoothPrime-Android-Private-0.1.0.apk'))
    assert 'Success' in baseline
    current=ROOT/'app/build/outputs/apk/release/output-metadata.json'
    version=json.loads(current.read_text())['elements'][0]['versionName'].removesuffix('-private')
    installed=adb('install','-r',str(ROOT/'dist'/f'SmoothPrime-Android-Private-{version}.apk'))
    assert 'Success' in installed
    launched=adb('shell','am','start','-W','-n','com.smoothprime.privateapp/.MainActivity')
    assert 'Status: ok' in launched
    adb('shell','input','keyevent','82')
    adb('shell','uiautomator','dump','/sdcard/private-release-ui.xml')
    xml=adb('exec-out','cat','/sdcard/private-release-ui.xml')
    tree=ET.fromstring(xml)
    item=next(n for n in tree.iter('node') if n.get('text')=='View diagnostic report')
    x1,y1,x2,y2=map(int,re.findall(r'\d+',item.get('bounds')))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
    adb('shell','uiautomator','dump','/sdcard/private-release-report-ui.xml')
    report=adb('exec-out','cat','/sdcard/private-release-report-ui.xml')
    assert 'Complete diagnostic report' in report
    assert 'report_status' in report and 'logging_failure' in report
    facts={'release':version,'signed_release_install':True,'upgrade_from_0_1_0_without_uninstall':True,'release_launch':'success','cold_launch_output':launched.strip().splitlines(),
           'settings_menu_opened':True,'complete_report_view_opened':True,'emulator':'Android TV API 36 x86_64',
           'account_sign_in_verified':False,'amazon_playback_verified':False,'onn_device_tested':False}
    (ROOT/'evidence/release-smoke.json').write_text(json.dumps(facts,indent=2)+'\n')
    print(json.dumps(facts,indent=2))
if __name__=='__main__':main()

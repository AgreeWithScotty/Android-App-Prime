"""Capture only our isolated test emulator; no user device or account is accessed."""
from pathlib import Path
import json,subprocess,sys
ROOT=Path(__file__).resolve().parents[1]
ADB=ROOT/'.toolchain/sdk/platform-tools/adb.exe'
def adb(*args):
    return subprocess.run([str(ADB),'-s','emulator-5580',*args],capture_output=True,check=True).stdout
def main():
    label=sys.argv[1] if len(sys.argv)>1 else 'launch'
    if not label.replace('-','').isalnum():raise ValueError('Invalid capture label')
    evidence=ROOT/'evidence'
    (evidence/(label+'.png')).write_bytes(adb('exec-out','screencap','-p'))
    # The test emulator has never received account input. Only our already-redacted report is collected.
    report=adb('exec-out','run-as','com.smoothprime.privateapp','cat','files/diagnostics.jsonl')
    (evidence/(label+'-diagnostics.jsonl')).write_bytes(report)
    crash=adb('logcat','-d','-b','crash','-v','brief').decode('utf-8',errors='replace')
    (evidence/(label+'-crash.txt')).write_text(crash,encoding='utf-8')
    print(json.dumps({'screenshot':str(evidence/(label+'.png')),'diagnostic_bytes':len(report),'crash_log_bytes':len(crash)}))
if __name__=='__main__':main()

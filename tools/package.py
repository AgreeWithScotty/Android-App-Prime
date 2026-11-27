"""Verify and package local APK/source artifacts. This module has no network/upload calls."""
from pathlib import Path
import hashlib,json,os,re,shutil,subprocess,zipfile
import xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'dist'
EVIDENCE=ROOT/'evidence'
JAVA=Path('C:/Program Files/Eclipse Adoptium/jdk-21.0.2.13-hotspot/bin/java.exe')
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def main():
    OUT.mkdir(exist_ok=True)
    apk=ROOT/'app/build/outputs/apk/release/app-release.apk'
    versions=json.loads((EVIDENCE/'versions.json').read_text())
    tools=ROOT/'.toolchain/sdk/build-tools'/versions['build_tools']
    signature=subprocess.run([str(JAVA),'-jar',str(tools/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,text=True,check=True)
    (EVIDENCE/'apk-signature.txt').write_text(signature.stdout,encoding='utf8')
    badging=subprocess.run([str(tools/'aapt2.exe'),'dump','badging',str(apk)],capture_output=True,text=True,check=True).stdout
    manifest=subprocess.run([str(tools/'aapt2.exe'),'dump','xmltree',str(apk),'--file','AndroidManifest.xml'],capture_output=True,text=True,check=True).stdout
    (EVIDENCE/'apk-badging.txt').write_text(badging,encoding='utf8');(EVIDENCE/'apk-manifest.txt').write_text(manifest,encoding='utf8')
    assert "package: name='com.smoothprime.privateapp'" in badging
    assert "versionCode='1'" in badging and "versionName='0.1.0-private'" in badging
    assert 'application-debuggable' not in badging
    assert 'android.intent.category.LEANBACK_LAUNCHER' in manifest
    with zipfile.ZipFile(apk) as archive:
        assert archive.testzip() is None
        names=archive.namelist();assert len(names)==len(set(names));assert 'classes.dex' in names
        assert not any('DeviceCheck' in n or 'private-signing' in n or n.endswith(('.jks','.keystore')) for n in names)
        for asset in (ROOT/'app/src/main/assets').rglob('*'):
            if asset.is_file():assert archive.read('assets/'+asset.relative_to(ROOT/'app/src/main/assets').as_posix())==asset.read_bytes()
    lint=[]
    for kind in ('debug','release'):
        report=ROOT/f'app/build/intermediates/lint_intermediate_text_report/{kind}/lintReport{kind.title()}/lint-results-{kind}.txt'
        text=report.read_text(encoding='utf8');summary=re.search(r'(\d+) errors?, (\d+) warnings?',text)
        assert summary and summary.group(1)=='0'
        shutil.copyfile(report,EVIDENCE/f'lint-{kind}.txt');lint.append({'variant':kind,'errors':0,'warnings':int(summary.group(2))})
    target=OUT/'SmoothPrime-Android-Private-0.1.0.apk';shutil.copyfile(apk,target)
    shutil.copyfile(ROOT/'README.md',OUT/'INSTALL-PRIVATE-TEST.md')
    source_paths=[]
    for name in ('README.md','WORKING_STATUS.md','AGENTS.md','NOTICE.md','LICENSE','.gitignore','build.gradle','settings.gradle','gradle.properties','app/build.gradle'):
        source_paths.append(ROOT/name)
    source_paths.extend(p for p in (ROOT/'app/src').rglob('*') if p.is_file())
    source_paths.extend(p for p in (ROOT/'tools').iterdir() if p.suffix in ('.py','.ps1'))
    evidence_names=('versions.json','asset-provenance.json','live-provider-device-check.json','catalog-render.png','release-smoke.json','sign-in-form-check.json','lint-debug.txt','lint-release.txt','apk-signature.txt','apk-badging.txt','apk-manifest.txt','gradle-metadata.json','agp-metadata.xml','media3-metadata.xml','sdk-metadata.xml')
    source_paths.extend(EVIDENCE/n for n in evidence_names if (EVIDENCE/n).exists())
    validation={'scope':'private local artifacts only; no uploads','apk':{'name':target.name,'bytes':target.stat().st_size,'sha256':digest(target),'signature_verified':True,'debuggable':False,'assets_exact':True,'zip_crc_valid':True},
        'lint':lint,'versions':versions,'live_device_check':json.loads((EVIDENCE/'live-provider-device-check.json').read_text()) if (EVIDENCE/'live-provider-device-check.json').exists() else None,
        'release_smoke':json.loads((EVIDENCE/'release-smoke.json').read_text()) if (EVIDENCE/'release-smoke.json').exists() else None,
        'sign_in_form_check':json.loads((EVIDENCE/'sign-in-form-check.json').read_text()) if (EVIDENCE/'sign-in-form-check.json').exists() else None,
        'account_sign_in_verified':False,'amazon_playback_verified':False,'onn_device_tested':False,'full_pixel_parity_certified':False,
        'key_policy':'Signing key remains in private-signing and is excluded from all artifacts.'}
    (EVIDENCE/'package-validation.json').write_text(json.dumps(validation,indent=2)+'\n');source_paths.append(EVIDENCE/'package-validation.json')
    source_zip=OUT/'SmoothPrime-Android-Private-0.1.0-source.zip'
    with zipfile.ZipFile(source_zip,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as archive:
        for path in sorted(set(source_paths)):
            relative=path.relative_to(ROOT).as_posix();assert not any(p in relative.split('/') for p in ('private-signing','.toolchain','.gradle','build'))
            archive.write(path,relative)
    with zipfile.ZipFile(source_zip) as archive:assert archive.testzip() is None
    sums='\n'.join(f'{digest(p)}  {p.name}' for p in (target,source_zip))+'\n';(OUT/'SHA256SUMS.txt').write_text(sums)
    print(json.dumps({'apk':validation['apk'],'source_zip_bytes':source_zip.stat().st_size,'lint':lint},indent=2))
if __name__=='__main__':main()

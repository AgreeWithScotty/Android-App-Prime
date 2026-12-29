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
    gradle_text=(ROOT/'app/build.gradle').read_text(encoding='utf8')
    app_version=re.search(r"versionName '([^']+)'",gradle_text).group(1)
    version_code=re.search(r'versionCode (\d+)',gradle_text).group(1)
    filename_version=app_version.removesuffix('-private')
    apk=ROOT/'app/build/outputs/apk/release/app-release.apk'
    versions=json.loads((EVIDENCE/'versions.json').read_text())
    tools=ROOT/'.toolchain/sdk/build-tools'/versions['build_tools']
    signature=subprocess.run([str(JAVA),'-jar',str(tools/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,text=True,check=True)
    (EVIDENCE/'apk-signature.txt').write_text(signature.stdout,encoding='utf8')
    assert 'c7cc0583c723f24542eaf2b590b636b917713b3650b684c57f3e0999ec8d01b7' in signature.stdout, 'APK signing identity changed'
    badging=subprocess.run([str(tools/'aapt2.exe'),'dump','badging',str(apk)],capture_output=True,text=True,check=True).stdout
    manifest=subprocess.run([str(tools/'aapt2.exe'),'dump','xmltree',str(apk),'--file','AndroidManifest.xml'],capture_output=True,text=True,check=True).stdout
    (EVIDENCE/'apk-badging.txt').write_text(badging,encoding='utf8');(EVIDENCE/'apk-manifest.txt').write_text(manifest,encoding='utf8')
    assert "package: name='com.smoothprime.privateapp'" in badging
    assert f"versionCode='{version_code}'" in badging and f"versionName='{app_version}'" in badging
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
    target=OUT/f'SmoothPrime-Android-Private-{filename_version}.apk';shutil.copyfile(apk,target)
    shutil.copyfile(ROOT/'README.md',OUT/'INSTALL-PRIVATE-TEST.md')
    source_paths=[]
    for name in ('README.md','WORKING_STATUS.md','ANDROID_PLAYBACK_DECISION.md','ANDROID_TV_PLAYBACK_AUDIT.md','KODI_PARITY.md','SIGNIN_RESTORATION.md','Native_SIGNIN.md','AGENTS.md','NOTICE.md','LICENSE','.gitignore','build.gradle','settings.gradle','gradle.properties','app/build.gradle'):
        source_paths.append(ROOT/name)
    source_paths.extend(p for p in (ROOT/'app/src').rglob('*') if p.is_file())
    tool_names=('bootstrap.py','build.ps1','capture_emulator.py','install_sdk.py','package.py','prepare_assets.py','release_smoke.py','setup_emulator.py','start_emulator.ps1','verify_build_versions.py')
    source_paths.extend(ROOT/'tools'/name for name in tool_names)
    evidence_names=('versions.json','asset-provenance.json','live-provider-device-check.json','catalog-render.png','release-smoke.json','sign-in-form-check.json','lint-debug.txt','lint-release.txt','apk-signature.txt','apk-badging.txt','apk-manifest.txt','gradle-metadata.json','agp-metadata.xml','media3-metadata.xml','sdk-metadata.xml','updated-version-verification.json','provider-protocol-provenance.json','public-playback-contract.json','device-regression-summary.json','report-export-verification.json','device-report-2-summary.json','device-report-3-summary.json','catalog-title-navigation.json','catalog-link-reproduction.json','tv-remote-controls.json','player-controls.png','onn-playback-user-confirmation.json')
    evidence_names+=('resume-playback-check.json','resume-report-export-check.json')
    evidence_names+=('main-menu-check.json','menu-protocol-provenance.json','menu-movies.png','menu-episodes.png','menu-extras.png','menu-search.png')
    evidence_names+=('startup-preload-check.json','onn-report-watchlist-summary.json','menu-startup-loading.png','menu-search-landing.png')
    evidence_names+=('back-exit-check.json','back-exit-prompt.png')
    evidence_names+=('profiles-check.json','profile-protocol-provenance.json')
    evidence_names+=('hero-preview-check.json','preview-protocol-provenance.json','preview-preservation-check.json','preview-artwork.png','preview-video.png','preview-artwork-restored.png')
    evidence_names+=('catalog-state-check.json','catalog-preservation-check.json','genre-artwork-check.json','genre-artwork-grid.png','watchlist-action-check.json','menu-tv-restored.png','season-artwork.png','watchlist-options.png')
    evidence_names+=('hero-branding-check.json','hero-preservation-check.json','title-logo-provenance.json','hero-title-logo.png','hero-title-text-fallback.png')
    evidence_names+=('hero-layout-check.json','hero-layout-preservation-check.json')
    evidence_names+=('feature-regression-limitation.json',)
    evidence_names+=('cloud-resume-protocol-provenance.json','cloud-resume-check.json','cloud-resume-preservation-check.json','resume-choice.png')
    evidence_names+=('cloud-progress-protocol-provenance.json','cloud-progress-check.json','cloud-progress-preservation-check.json')
    evidence_names+=('farthest-resume-check.json','farthest-resume-preservation-check.json')
    evidence_names+=('playlist-protocol-provenance.json','playlist-playback-check.json','playlist-preservation-check.json')
    evidence_names+=('watched-check.json','watched-cards.png','watched-preservation-check.json','watched-playback-check.json')
    evidence_names+=('catalog-protocol-provenance.json','catalog-paging-check.json','catalog-paging.png','catalog-search-check.json','catalog-paging-preservation-check.json','catalog-playback-check.json')
    evidence_names+=('playback-layout-documentation.json','playback-layout-check.json','layout-320x240.png','layout-384x160.png','layout-negative-control.png','playback-layout-preservation-check.json','playback-layout-feature-check.json','playback-layout-report-export-check.json')
    evidence_names+=('playback-audit-check.json','playback-audit-feature-check.json','playback-audit-preservation-check.json','playback-audit-report-export-check.json','playback-audit-controls.png','playback-audit-preview-check.json')
    evidence_names+=('kodi-parity-check.json','kodi-parity-playback-check.json','kodi-parity-feature-check.json','kodi-parity-preservation-check.json','kodi-parity-report-export-check.json','kodi-parity-preview-check.json','kodi-parity-signin-check.json','kodi-parity-controls.png','kodi-parity-catalog.png')
    evidence_names+=('signin-restore-check.json','signin-restore-preservation-check.json','signin-restore-playback-check.json','signin-restore-feature-check.json','signin-restore-report-export-check.json')
    evidence_names+=('native-signin-check.json','native-signin-preservation-check.json','native-signin-playback-check.json','native-signin-feature-check.json','native-signin-report-export-check.json','native-signin-dependencies.json','native-signin-native-save-check.json')
    evidence_names+=('email-entry-check.json','email-entry-preservation-check.json','email-entry-release-check.json')
    evidence_names+=('signin-actions-check.json','signin-actions-preservation-check.json','signin-actions-release-check.json')
    source_paths.extend(EVIDENCE/n for n in evidence_names if (EVIDENCE/n).exists())
    validation={'scope':'main/testing test artifacts only; no release or ScottyWins promotion','app_version':app_version,'version_code':int(version_code),'apk':{'name':target.name,'bytes':target.stat().st_size,'sha256':digest(target),'signature_verified':True,'same_signing_identity_as_0_1_0':True,'debuggable':False,'assets_exact':True,'zip_crc_valid':True},
        'lint':lint,'versions':versions,'live_device_check':json.loads((EVIDENCE/'live-provider-device-check.json').read_text()) if (EVIDENCE/'live-provider-device-check.json').exists() else None,
        'release_smoke':json.loads((EVIDENCE/'release-smoke.json').read_text()) if (EVIDENCE/'release-smoke.json').exists() else None,
        'sign_in_form_check':json.loads((EVIDENCE/'sign-in-form-check.json').read_text()) if (EVIDENCE/'sign-in-form-check.json').exists() else None,
        'public_playback_contract':json.loads((EVIDENCE/'public-playback-contract.json').read_text()) if (EVIDENCE/'public-playback-contract.json').exists() else None,
        'report_export_verification':json.loads((EVIDENCE/'report-export-verification.json').read_text()) if (EVIDENCE/'report-export-verification.json').exists() else None,
        'tv_remote_controls':json.loads((EVIDENCE/'tv-remote-controls.json').read_text()) if (EVIDENCE/'tv-remote-controls.json').exists() else None,
        'resume_playback_check':json.loads((EVIDENCE/'resume-playback-check.json').read_text()) if (EVIDENCE/'resume-playback-check.json').exists() else None,
        'resume_report_export_check':json.loads((EVIDENCE/'resume-report-export-check.json').read_text()) if (EVIDENCE/'resume-report-export-check.json').exists() else None,
        'cloud_resume_check':json.loads((EVIDENCE/'cloud-resume-check.json').read_text()) if (EVIDENCE/'cloud-resume-check.json').exists() else None,
        'cloud_resume_preservation_check':json.loads((EVIDENCE/'cloud-resume-preservation-check.json').read_text()) if (EVIDENCE/'cloud-resume-preservation-check.json').exists() else None,
        'cloud_progress_check':json.loads((EVIDENCE/'cloud-progress-check.json').read_text()) if (EVIDENCE/'cloud-progress-check.json').exists() else None,
        'cloud_progress_preservation_check':json.loads((EVIDENCE/'cloud-progress-preservation-check.json').read_text()) if (EVIDENCE/'cloud-progress-preservation-check.json').exists() else None,
        'farthest_resume_check':json.loads((EVIDENCE/'farthest-resume-check.json').read_text()) if (EVIDENCE/'farthest-resume-check.json').exists() else None,
        'farthest_resume_preservation_check':json.loads((EVIDENCE/'farthest-resume-preservation-check.json').read_text()) if (EVIDENCE/'farthest-resume-preservation-check.json').exists() else None,
        'playlist_playback_check':json.loads((EVIDENCE/'playlist-playback-check.json').read_text()) if (EVIDENCE/'playlist-playback-check.json').exists() else None,
        'playlist_preservation_check':json.loads((EVIDENCE/'playlist-preservation-check.json').read_text()) if (EVIDENCE/'playlist-preservation-check.json').exists() else None,
        'watched_check':json.loads((EVIDENCE/'watched-check.json').read_text()) if (EVIDENCE/'watched-check.json').exists() else None,
        'watched_preservation_check':json.loads((EVIDENCE/'watched-preservation-check.json').read_text()) if (EVIDENCE/'watched-preservation-check.json').exists() else None,
        'watched_playback_check':json.loads((EVIDENCE/'watched-playback-check.json').read_text()) if (EVIDENCE/'watched-playback-check.json').exists() else None,
        'catalog_paging_check':json.loads((EVIDENCE/'catalog-paging-check.json').read_text()) if (EVIDENCE/'catalog-paging-check.json').exists() else None,
        'catalog_search_check':json.loads((EVIDENCE/'catalog-search-check.json').read_text()) if (EVIDENCE/'catalog-search-check.json').exists() else None,
        'catalog_preservation_check':json.loads((EVIDENCE/'catalog-paging-preservation-check.json').read_text()) if (EVIDENCE/'catalog-paging-preservation-check.json').exists() else None,
        'catalog_playback_check':json.loads((EVIDENCE/'catalog-playback-check.json').read_text()) if (EVIDENCE/'catalog-playback-check.json').exists() else None,
        'playback_layout_check':json.loads((EVIDENCE/'playback-layout-check.json').read_text()) if (EVIDENCE/'playback-layout-check.json').exists() else None,
        'playback_layout_preservation':json.loads((EVIDENCE/'playback-layout-preservation-check.json').read_text()) if (EVIDENCE/'playback-layout-preservation-check.json').exists() else None,
        'playback_layout_feature_regression':json.loads((EVIDENCE/'playback-layout-feature-check.json').read_text()) if (EVIDENCE/'playback-layout-feature-check.json').exists() else None,
        'playback_layout_report_export':json.loads((EVIDENCE/'playback-layout-report-export-check.json').read_text()) if (EVIDENCE/'playback-layout-report-export-check.json').exists() else None,
        'playback_audit_check':json.loads((EVIDENCE/'playback-audit-check.json').read_text()) if (EVIDENCE/'playback-audit-check.json').exists() else None,
        'playback_audit_preservation':json.loads((EVIDENCE/'playback-audit-preservation-check.json').read_text()) if (EVIDENCE/'playback-audit-preservation-check.json').exists() else None,
        'playback_audit_feature_regression':json.loads((EVIDENCE/'playback-audit-feature-check.json').read_text()) if (EVIDENCE/'playback-audit-feature-check.json').exists() else None,
        'playback_audit_report_export':json.loads((EVIDENCE/'playback-audit-report-export-check.json').read_text()) if (EVIDENCE/'playback-audit-report-export-check.json').exists() else None,
        'playback_audit_previews':json.loads((EVIDENCE/'playback-audit-preview-check.json').read_text()) if (EVIDENCE/'playback-audit-preview-check.json').exists() else None,
        'kodi_parity':json.loads((EVIDENCE/'kodi-parity-check.json').read_text()) if (EVIDENCE/'kodi-parity-check.json').exists() else None,
        'kodi_parity_playback':json.loads((EVIDENCE/'kodi-parity-playback-check.json').read_text()) if (EVIDENCE/'kodi-parity-playback-check.json').exists() else None,
        'kodi_parity_resume':json.loads((EVIDENCE/'kodi-parity-feature-check.json').read_text()) if (EVIDENCE/'kodi-parity-feature-check.json').exists() else None,
        'kodi_parity_preservation':json.loads((EVIDENCE/'kodi-parity-preservation-check.json').read_text()) if (EVIDENCE/'kodi-parity-preservation-check.json').exists() else None,
        'kodi_parity_report_export':json.loads((EVIDENCE/'kodi-parity-report-export-check.json').read_text()) if (EVIDENCE/'kodi-parity-report-export-check.json').exists() else None,
        'kodi_parity_preview':json.loads((EVIDENCE/'kodi-parity-preview-check.json').read_text()) if (EVIDENCE/'kodi-parity-preview-check.json').exists() else None,
        'kodi_parity_signin':json.loads((EVIDENCE/'kodi-parity-signin-check.json').read_text()) if (EVIDENCE/'kodi-parity-signin-check.json').exists() else None,
        'signin_restoration':json.loads((EVIDENCE/'signin-restore-check.json').read_text()) if (EVIDENCE/'signin-restore-check.json').exists() else None,
        'signin_restoration_preservation':json.loads((EVIDENCE/'signin-restore-preservation-check.json').read_text()) if (EVIDENCE/'signin-restore-preservation-check.json').exists() else None,
        'signin_restoration_playback':json.loads((EVIDENCE/'signin-restore-playback-check.json').read_text()) if (EVIDENCE/'signin-restore-playback-check.json').exists() else None,
        'signin_restoration_resume':json.loads((EVIDENCE/'signin-restore-feature-check.json').read_text()) if (EVIDENCE/'signin-restore-feature-check.json').exists() else None,
        'signin_restoration_report_export':json.loads((EVIDENCE/'signin-restore-report-export-check.json').read_text()) if (EVIDENCE/'signin-restore-report-export-check.json').exists() else None,
        'native_signin':json.loads((EVIDENCE/'native-signin-check.json').read_text()) if (EVIDENCE/'native-signin-check.json').exists() else None,
        'native_signin_preservation':json.loads((EVIDENCE/'native-signin-preservation-check.json').read_text()) if (EVIDENCE/'native-signin-preservation-check.json').exists() else None,
        'native_signin_playback':json.loads((EVIDENCE/'native-signin-playback-check.json').read_text()) if (EVIDENCE/'native-signin-playback-check.json').exists() else None,
        'native_signin_resume':json.loads((EVIDENCE/'native-signin-feature-check.json').read_text()) if (EVIDENCE/'native-signin-feature-check.json').exists() else None,
        'native_signin_report_export':json.loads((EVIDENCE/'native-signin-report-export-check.json').read_text()) if (EVIDENCE/'native-signin-report-export-check.json').exists() else None,
        'native_signin_dependencies':json.loads((EVIDENCE/'native-signin-dependencies.json').read_text()) if (EVIDENCE/'native-signin-dependencies.json').exists() else None,
        'email_entry_current':{name:json.loads((EVIDENCE/name).read_text()) for name in ('email-entry-check.json','email-entry-preservation-check.json','email-entry-release-check.json')},
        'signin_actions_current':{name:json.loads((EVIDENCE/name).read_text()) for name in ('signin-actions-check.json','signin-actions-preservation-check.json','signin-actions-release-check.json')},
        'maintainer_release_verification':json.loads((EVIDENCE/'updated-version-verification.json').read_text()) if (EVIDENCE/'updated-version-verification.json').exists() else None,
        'main_menu_check':json.loads((EVIDENCE/'main-menu-check.json').read_text()) if (EVIDENCE/'main-menu-check.json').exists() else None,
        'startup_preload_check':json.loads((EVIDENCE/'startup-preload-check.json').read_text()) if (EVIDENCE/'startup-preload-check.json').exists() else None,
        'back_exit_check':json.loads((EVIDENCE/'back-exit-check.json').read_text()) if (EVIDENCE/'back-exit-check.json').exists() else None,
        'profiles_check':json.loads((EVIDENCE/'profiles-check.json').read_text()) if (EVIDENCE/'profiles-check.json').exists() else None,
        'hero_preview_check':json.loads((EVIDENCE/'hero-preview-check.json').read_text()) if (EVIDENCE/'hero-preview-check.json').exists() else None,
        'hero_branding_check':json.loads((EVIDENCE/'hero-branding-check.json').read_text()) if (EVIDENCE/'hero-branding-check.json').exists() else None,
        'hero_preservation_check':json.loads((EVIDENCE/'hero-preservation-check.json').read_text()) if (EVIDENCE/'hero-preservation-check.json').exists() else None,
        'hero_layout_check':json.loads((EVIDENCE/'hero-layout-check.json').read_text()) if (EVIDENCE/'hero-layout-check.json').exists() else None,
        'hero_layout_preservation_check':json.loads((EVIDENCE/'hero-layout-preservation-check.json').read_text()) if (EVIDENCE/'hero-layout-preservation-check.json').exists() else None,
        'feature_regression_limitation':json.loads((EVIDENCE/'feature-regression-limitation.json').read_text()) if (EVIDENCE/'feature-regression-limitation.json').exists() else None,
        'catalog_state_check':json.loads((EVIDENCE/'catalog-state-check.json').read_text()) if (EVIDENCE/'catalog-state-check.json').exists() else None,
        'genre_artwork_check':json.loads((EVIDENCE/'genre-artwork-check.json').read_text()) if (EVIDENCE/'genre-artwork-check.json').exists() else None,
        'watchlist_action_check':json.loads((EVIDENCE/'watchlist-action-check.json').read_text()) if (EVIDENCE/'watchlist-action-check.json').exists() else None,
        'onn_watchlist_failure_summary':json.loads((EVIDENCE/'onn-report-watchlist-summary.json').read_text()) if (EVIDENCE/'onn-report-watchlist-summary.json').exists() else None,
        'previous_0_1_5_onn_stream_playback_reported_by_user':True,
        'previous_0_1_0_account_sign_in_verified_by_device_report':True,'updated_authenticated_playback_verified':False,'updated_onn_device_tested':False,'full_pixel_parity_certified':False,
        'key_policy':'Signing key remains in private-signing and is excluded from all artifacts.'}
    (EVIDENCE/'package-validation.json').write_text(json.dumps(validation,indent=2)+'\n');source_paths.append(EVIDENCE/'package-validation.json')
    public_status=(EVIDENCE/'current-build-status.md').read_bytes()
    source_zip=OUT/f'SmoothPrime-Android-Private-{filename_version}-source.zip'
    with zipfile.ZipFile(source_zip,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as archive:
        for path in sorted(set(source_paths)):
            relative=path.relative_to(ROOT).as_posix();assert not any(p in relative.split('/') for p in ('private-signing','.toolchain','.gradle','build'))
            if relative=='WORKING_STATUS.md':archive.writestr(relative,public_status)
            else:archive.write(path,relative)
    with zipfile.ZipFile(source_zip) as archive:assert archive.testzip() is None
    artifacts=sorted(p for p in OUT.iterdir() if p.suffix in ('.apk','.zip'))
    sums='\n'.join(f'{digest(p)}  {p.name}' for p in artifacts)+'\n';(OUT/'SHA256SUMS.txt').write_text(sums)
    print(json.dumps({'apk':validation['apk'],'source_zip_bytes':source_zip.stat().st_size,'lint':lint},indent=2))
if __name__=='__main__':main()

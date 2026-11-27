"""Fetch maintainer metadata and an isolated Android build toolchain. No uploads."""
import hashlib, json, os, re, urllib.request, zipfile
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
TOOLS = ROOT / '.toolchain'
TOOLS.mkdir(exist_ok=True)
EVIDENCE = ROOT / 'evidence'
EVIDENCE.mkdir(exist_ok=True)

def get(url):
    with urllib.request.urlopen(url, timeout=90) as response:
        return response.read()

def download(url, path, digest=None, algorithm='sha256'):
    if not path.exists():
        temporary=path.with_suffix('.partial')
        with urllib.request.urlopen(url, timeout=120) as response, temporary.open('wb') as output:
            while chunk := response.read(1024*1024): output.write(chunk)
        temporary.replace(path)
    actual=hashlib.new(algorithm,path.read_bytes()).hexdigest()
    if digest and actual.lower()!=digest.lower(): raise RuntimeError('Checksum mismatch: '+path.name)
    print(json.dumps({'download':path.name,'bytes':path.stat().st_size,algorithm:actual}),flush=True)

def extract(path,target):
    target.mkdir(exist_ok=True,parents=True)
    with zipfile.ZipFile(path) as archive:
        for name in archive.namelist():
            resolved=(target/name).resolve()
            if not resolved.is_relative_to(target.resolve()): raise RuntimeError('Archive path escape')
        archive.extractall(target)

def main():
    metadata={}
    for name,url in {
        'gradle':'https://services.gradle.org/versions/current',
        'agp':'https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml',
        'media3':'https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml',
        'sdk':'https://dl.google.com/android/repository/repository2-3.xml',
    }.items():
        data=get(url);(EVIDENCE/(name+'-metadata.'+('json' if name=='gradle' else 'xml'))).write_bytes(data)
        metadata[name]=data
    gradle=json.loads(metadata['gradle'])
    def stable(data):
        versions=[v.text for v in ET.fromstring(data).findall('.//version') if re.fullmatch(r'\d+\.\d+\.\d+',v.text or '')]
        return max(versions,key=lambda v:tuple(map(int,v.split('.'))))
    repo=ET.fromstring(metadata['sdk'])
    packages=repo.findall('remotePackage')
    def revision(p):
        rev=p.find('revision')
        return tuple(int(rev.findtext(k,'0')) for k in ('major','minor','micro'))
    def latest(prefix):
        choices=[p for p in packages if p.attrib['path'].startswith(prefix) and p.find('revision/preview') is None
                 and p.findtext('channelRef','')!='channel-3']
        return max(choices,key=revision)
    command=latest('cmdline-tools;')
    platform=max([p for p in packages if re.fullmatch(r'platforms;android-\d+(?:\.\d+)?',p.attrib['path']) and p.find('revision/preview') is None],
                 key=lambda p:tuple(map(int,p.attrib['path'].split('-')[-1].split('.'))))
    build=latest('build-tools;')
    archive=next(a for a in command.findall('archives/archive') if a.findtext('host-os')=='windows')
    complete=archive.find('complete'); url='https://dl.google.com/android/repository/'+complete.findtext('url')
    checksum=complete.find('checksum')
    version={'verified_utc':__import__('datetime').datetime.now(__import__('datetime').timezone.utc).isoformat(),
             'agp':stable(metadata['agp']),'media3':stable(metadata['media3']),
             'gradle':gradle['version'],'gradle_sha256':gradle.get('checksum') or get(gradle['checksumUrl']).decode().strip(),
             'compile_sdk':int(platform.attrib['path'].split('-')[-1].split('.')[0]),
             'compile_sdk_minor':int((platform.attrib['path'].split('-')[-1].split('.')+['0'])[1]),'build_tools':build.attrib['path'].split(';')[-1],
             'command_line_tools':'.'.join(map(str,revision(command))),'sdk_packages':[platform.attrib['path'],build.attrib['path'],'platform-tools'],
             'scope':'local private build; no upload or release action'}
    (EVIDENCE/'versions.json').write_text(json.dumps(version,indent=2)+'\n')
    print(json.dumps(version),flush=True)
    gradle_zip=TOOLS/('gradle-'+version['gradle']+'-bin.zip')
    download(gradle['downloadUrl'],gradle_zip,version['gradle_sha256']);extract(gradle_zip,TOOLS)
    sdk_zip=TOOLS/'commandline-tools.zip'
    download(url,sdk_zip,checksum.text,checksum.attrib.get('type','sha1'))
    extract(sdk_zip,TOOLS/'sdk-staging')
    destination=TOOLS/'sdk/cmdline-tools/latest'
    destination.parent.mkdir(parents=True,exist_ok=True)
    if not destination.exists(): (TOOLS/'sdk-staging/cmdline-tools').rename(destination)

if __name__=='__main__': main()

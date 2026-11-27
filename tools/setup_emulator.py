"""Install a private, isolated TV emulator for real APK UI checks, never DRM certification."""
from bootstrap import *
def main():
    repo=ET.fromstring((EVIDENCE/'sdk-metadata.xml').read_bytes())
    emulator=max([p for p in repo.findall('remotePackage') if p.attrib['path']=='emulator' and p.find('revision/preview') is None],key=lambda p:int(p.findtext('revision/major')))
    url='https://dl.google.com/android/repository/sys-img/android-tv/sys-img2-3.xml'
    data=get(url);(EVIDENCE/'tv-system-images.xml').write_bytes(data)
    images=ET.fromstring(data).findall('remotePackage')
    images=[p for p in images if 'x86_64' in p.attrib['path'] and p.find('revision/preview') is None and p.attrib['path'].split(';')[1].split('-')[-1].isdigit()]
    image=max(images,key=lambda p:(int(p.attrib['path'].split(';')[1].split('-')[-1]),int(p.findtext('revision/major'))))
    records=[]
    for package,base in [(emulator,'https://dl.google.com/android/repository/'),(image,url.rsplit('/',1)[0]+'/')]:
        archive=next(a for a in package.findall('archives/archive') if a.findtext('host-os') in ('windows',None))
        complete=archive.find('complete');checksum=complete.find('checksum');download_url=base+complete.findtext('url')
        path=TOOLS/Path(complete.findtext('url')).name
        print(json.dumps({'selected':package.attrib['path'],'download_bytes':complete.findtext('size'),'url':download_url}),flush=True)
        download(download_url,path,checksum.text,checksum.attrib.get('type','sha1'))
        staging=TOOLS/('emulator-staging' if package is emulator else 'tv-image-staging');extract(path,staging)
        destination=TOOLS/'sdk'/Path(package.attrib['path'].replace(';','/'))
        if not destination.exists():
            contents=[p for p in staging.iterdir() if p.is_dir()];source=contents[0] if len(contents)==1 else staging
            destination.parent.mkdir(parents=True,exist_ok=True);source.rename(destination)
        records.append({'path':package.attrib['path'],'archive':path.name,'sha256':hashlib.sha256(path.read_bytes()).hexdigest()})
    (EVIDENCE/'emulator-versions.json').write_text(json.dumps(records,indent=2))
    api=image.attrib['path'].split(';')[1]
    avd=TOOLS/'avd/SmoothPrimeTV.avd';avd.mkdir(parents=True,exist_ok=True)
    imagepath=TOOLS/'sdk'/Path(image.attrib['path'].replace(';','/'))
    (avd/'config.ini').write_text('\n'.join([
        'AvdId=SmoothPrimeTV','avd.ini.displayname=Smooth Prime Private TV','avd.ini.encoding=UTF-8',
        'abi.type=x86_64','hw.cpu.arch=x86_64','hw.cpu.ncore=2','hw.ramSize=2048','hw.lcd.width=1920','hw.lcd.height=1080','hw.lcd.density=320',
        'hw.keyboard=yes','hw.mainKeys=yes','hw.dPad=yes','hw.audioInput=no','hw.audioOutput=no','hw.gpu.enabled=yes',
        'hw.gpu.mode=swiftshader','disk.dataPartition.size=3G','image.sysdir.1='+str(imagepath).replace('\\','/'),
        'tag.id=android-tv','tag.display=Android TV','skin.name=1920x1080','target='+api,'showDeviceFrame=no','PlayStore.enabled=false',
        'fastboot.forceColdBoot=yes','hw.device.name=tv_1080p','hw.device.manufacturer=Google'])+'\n')
    (avd.parent/'SmoothPrimeTV.ini').write_text('avd.ini.encoding=UTF-8\npath='+str(avd)+'\ntarget='+api+'\n')
if __name__=='__main__':main()

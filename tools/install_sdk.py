"""Install exact SDK archives from saved official metadata without a global install."""
from bootstrap import *
def main():
    versions=json.loads((EVIDENCE/'versions.json').read_text())
    packages=ET.fromstring((EVIDENCE/'sdk-metadata.xml').read_bytes()).findall('remotePackage')
    for name in versions['sdk_packages']:
        package=next(p for p in packages if p.attrib['path']==name)
        archive=next(a for a in package.findall('archives/archive') if a.findtext('host-os') in ('windows',None))
        complete=archive.find('complete');checksum=complete.find('checksum')
        url='https://dl.google.com/android/repository/'+complete.findtext('url')
        path=TOOLS/complete.findtext('url');download(url,path,checksum.text,checksum.attrib.get('type','sha1'))
        staging=TOOLS/('extract-'+name.replace(';','-'));extract(path,staging)
        candidates=[p for p in staging.iterdir() if p.is_dir()]
        source=candidates[0] if len(candidates)==1 else staging
        destination=TOOLS/'sdk'/Path(name.replace(';','/'))
        if not destination.exists():
            destination.parent.mkdir(parents=True,exist_ok=True);source.rename(destination)
        # The archive's source.properties is authoritative. remotePackage is not
        # a valid local package.xml document; let the Android SDK generate it.
        broken=destination/'package.xml'
        if broken.exists() and ET.fromstring(broken.read_bytes()).tag=='remotePackage': broken.unlink()
        print('Installed',name,flush=True)
if __name__=='__main__':main()

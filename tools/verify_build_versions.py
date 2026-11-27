"""Refresh published dependency metadata; fail before selecting an older release."""
from pathlib import Path
from xml.etree import ElementTree as ET
import json,re,urllib.request,datetime
ROOT=Path(__file__).resolve().parents[1]
def main():
    result={'verified_utc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'sources':{}}
    urls={'agp':'https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml',
          'media3':'https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml',
          'media3_session':'https://dl.google.com/dl/android/maven2/androidx/media3/media3-session/maven-metadata.xml',
          'gradle':'https://services.gradle.org/versions/current'}
    expected=json.loads((ROOT/'evidence/versions.json').read_text())
    for name,url in urls.items():
        with urllib.request.urlopen(url,timeout=30) as response:data=response.read()
        if name=='gradle':version=json.loads(data)['version']
        else:
            versions=[n.text for n in ET.fromstring(data).findall('.//version') if re.fullmatch(r'\d+\.\d+\.\d+',n.text or '')]
            version=max(versions,key=lambda v:tuple(map(int,v.split('.'))))
        result['sources'][name]={'url':url,'latest_stable':version}
        assert version==expected['media3' if name=='media3_session' else name], 'Build dependency needs updating: '+name
    (ROOT/'evidence/updated-version-verification.json').write_text(json.dumps(result,indent=2)+'\n')
    print(json.dumps(result,indent=2))
if __name__=='__main__':main()

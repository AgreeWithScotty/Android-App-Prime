"""Copy only non-account UI assets and measure the existing Kodi layout."""
from pathlib import Path
import hashlib,json,shutil,xml.etree.ElementTree as ET
ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT.parent/'Prime Interface/current/plugin.video.primeinterface'
ASSETS=ROOT/'app/src/main/assets'
def main():
    for group in ('media','fonts'):
        for source in (SOURCE/'resources/skins/Default'/group).rglob('*'):
            if source.is_file() and source.suffix.lower() in ('.png','.jpg','.ttf','.txt'):
                target=ASSETS/group/source.relative_to(SOURCE/'resources/skins/Default'/group)
                target.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(source,target)
    xml=SOURCE/'resources/skins/Default/1080i/PrimeSceneHome.xml'
    fonts=SOURCE/'resources/skins/Default/1080i/Font.xml'
    controls=[]
    for control in ET.parse(xml).iter('control'):
        if control.get('id') or control.findtext('label')=='S M O O T H   P R I M E':
            controls.append({'id':control.get('id'),'type':control.get('type'),**{k:control.findtext(k) for k in
                ('left','top','width','height','font','label') if control.find(k) is not None}})
    layout={'canvas':[1920,1080],'source_sha256':hashlib.sha256(xml.read_bytes()).hexdigest(),'controls':controls}
    (ASSETS/'layout-reference.json').write_text(json.dumps(layout,indent=2))
    shutil.copyfile(xml,ASSETS/'PrimeSceneHome.reference.xml');shutil.copyfile(fonts,ASSETS/'Font.reference.xml')
    for name in ('LICENSE','NOTICE.md'):
        if (SOURCE/name).exists():shutil.copyfile(SOURCE/name,ASSETS/('Kodi-'+name))
    from PIL import Image
    res=ROOT/'app/src/main/res/drawable-nodpi';res.mkdir(parents=True,exist_ok=True)
    Image.open(SOURCE/'icon.png').convert('RGBA').save(res/'app_icon.png')
    splash=Image.open(ASSETS/'media/splash.png').convert('RGB')
    splash.resize((320,180),Image.Resampling.LANCZOS).save(res/'tv_banner.png')
    import ast,base64,zlib
    lib=SOURCE/'resources/lib'
    meta=json.loads((lib/'title_glyphs.json').read_text())
    code=ast.parse((lib/'title_glyphs.py').read_text())
    glyph_data=next(ast.literal_eval(n.value) for n in code.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='GLYPHS' for t in n.targets))
    blob=zlib.decompress(base64.b64decode(''.join(glyph_data)))
    atlas=Image.new('RGBA',(2048,4096));x=y=row_h=0
    for glyph in meta['glyphs'].values():
        if not glyph['n']:continue
        if x+glyph['w']>2048:x=0;y+=row_h+1;row_h=0
        if y+glyph['h']>4096:raise RuntimeError('Glyph atlas exceeds bounds')
        image=Image.frombytes('RGBA',(glyph['w'],glyph['h']),blob[glyph['off']:glyph['off']+glyph['n']])
        atlas.paste(image,(x,y));glyph['atlas_x']=x;glyph['atlas_y']=y;x+=glyph['w']+1;row_h=max(row_h,glyph['h'])
    atlas.crop((0,0,2048,y+row_h)).save(ASSETS/'title-glyphs.png')
    (ASSETS/'title-glyphs.json').write_text(json.dumps(meta))
    records=[]
    for p in ASSETS.rglob('*'):
        if p.is_file(): records.append({'path':str(p.relative_to(ASSETS)).replace('\\','/'),'sha256':hashlib.sha256(p.read_bytes()).hexdigest(),'bytes':p.stat().st_size})
    (ROOT/'evidence/asset-provenance.json').write_text(json.dumps({'source':str(SOURCE),'files':records},indent=2))
    print('Copied',len(records),'UI/reference/license assets; no profile data.')
if __name__=='__main__':main()

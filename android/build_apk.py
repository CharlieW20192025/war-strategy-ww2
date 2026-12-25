"""Build an offline app using Android SDK build-tools 36 and JDK 17+.
Set ANDROID_HOME, JAVA_HOME, WW2_KEYSTORE (PKCS12), WW2_SIGN_PASSWORD.
Use an empty, private build folder outside the website checkout.
"""
from pathlib import Path
import os,sys,subprocess,shutil,zipfile,hashlib
root=Path(__file__).resolve().parent
web=root.parent
scratch=Path(sys.argv[1]).resolve()
output=Path(sys.argv[2]).resolve()
assert not scratch.is_relative_to(web) and not output.is_relative_to(web)
scratch.mkdir(parents=True,exist_ok=True)
output.parent.mkdir(parents=True,exist_ok=True)
sdk=Path(os.environ['ANDROID_HOME'])
bt=sdk/'build-tools'/'36.0.0'
platform=sdk/'platforms'/'android-36'/'android.jar'
jdk=Path(os.environ['JAVA_HOME'])/'bin'
def call(*args):subprocess.run([str(a)for a in args],check=True,cwd=scratch)
suffix='.exe' if os.name=='nt' else ''
java=jdk/('java'+suffix)
res=scratch/'res'/'drawable-nodpi'
res.mkdir(parents=True,exist_ok=True)
shutil.copyfile(web/'icon-512.png',res/'war_icon.png')
aapt=bt/('aapt2'+suffix)
call(aapt,'compile','--dir',res.parent,'-o','res.zip')
call(aapt,'link','-o','base.apk','-I',platform,'--manifest',root/'AndroidManifest.xml','-R','res.zip','--auto-add-overlay')
classes=scratch/'classes'
classes.mkdir(exist_ok=True)
call(jdk/('javac'+suffix),'--release','8','-encoding','UTF-8','-classpath',platform,'-d',classes,root/'CommandActivity.java')
call(java,'-cp',bt/'lib'/'d8.jar','com.android.tools.r8.D8','--release','--min-api','26','--lib',platform,'--output',scratch,*classes.rglob('*.class'))
shutil.copyfile(scratch/'base.apk',scratch/'raw.apk')
assets=[p for p in web.iterdir() if p.is_file() and p.suffix in ['.png','.webp','.ico','.json','.js','.html','.txt'] and p.name not in ['sw.js','install.html','chrome.html']]
models=list((web/'regiments').glob('*.webp'))
assert len(models)==899
with zipfile.ZipFile(scratch/'raw.apk','a') as z:
 z.write(scratch/'classes.dex','classes.dex')
 for p in sorted(assets+models):
  z.write(p,'assets/game/'+p.relative_to(web).as_posix(),compress_type=zipfile.ZIP_DEFLATED if p.suffix in ['.js','.json','.html','.txt'] else zipfile.ZIP_STORED)
call(bt/('zipalign'+suffix),'-f','4','raw.apk','aligned.apk')
sign=[java,'-jar',bt/'lib'/'apksigner.jar']
call(*sign,'sign','--ks',os.environ['WW2_KEYSTORE'],'--ks-pass','env:WW2_SIGN_PASSWORD','--key-pass','env:WW2_SIGN_PASSWORD','--out',output,'aligned.apk')
call(*sign,'verify','--verbose','--print-certs',output)
call(bt/('zipalign'+suffix),'-c','4',output)
with zipfile.ZipFile(output) as z:
 assert not z.testzip()
 for p in assets+models:
  assert z.read('assets/game/'+p.relative_to(web).as_posix())==p.read_bytes()
print('asset count',len(assets+models),'apk bytes',output.stat().st_size,hashlib.file_digest(output.open('rb'),'sha256').hexdigest())

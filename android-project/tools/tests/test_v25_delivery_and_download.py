"""Exercise upload integrity/three-way merge, plus native service wiring contracts."""
from pathlib import Path
import hashlib,importlib.util,json,shutil,subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[3]
BASE=ROOT/'android-project/app/src/main/java/io/atmos/weather'
def module(name,file):
    spec=importlib.util.spec_from_file_location(name,file);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
verify=module('v25_verify',ROOT/'delivery-tools/verify_package.py')
apply=module('v25_apply',ROOT/'delivery-tools/apply_update.py')
def digest(data):return hashlib.sha256(data).hexdigest()
def git(cwd,*args):
    return subprocess.run(['git',*args],cwd=cwd,check=True,text=True,capture_output=True).stdout.strip()
class IntegrityTests(unittest.TestCase):
    def fixture(self,root,path='source/a.txt'):
        p=root/'source/a.txt';p.parent.mkdir();p.write_bytes(b'correct')
        (root/'PACKAGE_MANIFEST.json').write_text(json.dumps({'schema':1,'files':[{'path':path,'sha256':digest(b'correct')}]}))
    def test_valid_snapshot(self):
        with tempfile.TemporaryDirectory() as d:
            r=Path(d);self.fixture(r);self.assertEqual(verify.verify(r)['schema'],1)
    def test_corruption_is_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            r=Path(d);self.fixture(r);(r/'source/a.txt').write_text('wrong')
            with self.assertRaisesRegex(ValueError,'integrity'):verify.verify(r)
    def test_parent_traversal_is_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            r=Path(d);self.fixture(r,'../a.txt')
            with self.assertRaisesRegex(ValueError,'Unsafe'):verify.verify(r)
    def test_symlinks_are_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            r=Path(d);self.fixture(r);p=r/'source/a.txt';p.unlink();p.symlink_to('/etc/hosts')
            with self.assertRaisesRegex(ValueError,'Missing'):verify.verify(r)
class DeltaPreflightTests(unittest.TestCase):
    def run_check(self,root,kind='delta',corrupt=False):
        for name in ('UPLOAD.sh','verify_package.py'):
            shutil.copy2(ROOT/'delivery-tools'/name,root/name)
        payload=root/'UPDATE.patch';payload.write_bytes(b'patch fixture')
        (root/'PACKAGE_MANIFEST.json').write_text(json.dumps({'schema':1,'snapshot_kind':kind,
            'files':[{'path':'UPDATE.patch','sha256':digest(b'patch fixture')}]}))
        if corrupt:payload.write_bytes(b'changed after packaging')
        return subprocess.run(['bash',str(root/'UPLOAD.sh'),'--check'],capture_output=True,text=True)
    def test_small_delta_checks_without_a_full_source_snapshot_or_github(self):
        with tempfile.TemporaryDirectory() as d:
            result=self.run_check(Path(d))
            self.assertEqual(result.returncode,0,result.stderr)
            self.assertIn('--check 沒有登入、推送',result.stdout)
            self.assertNotIn('回歸檢查通過',result.stdout)
    def test_corrupt_delta_stops_before_authentication(self):
        with tempfile.TemporaryDirectory() as d:
            result=self.run_check(Path(d),corrupt=True)
            self.assertNotEqual(result.returncode,0)
            self.assertIn('integrity mismatch',result.stderr)
    def test_unknown_snapshot_kind_is_rejected(self):
        with tempfile.TemporaryDirectory() as d:
            result=self.run_check(Path(d),kind='unknown')
            self.assertNotEqual(result.returncode,0)
            self.assertIn('無法辨識更新包格式',result.stderr)

class ApplyTests(unittest.TestCase):
    def fixture(self,r,conflict=False):
        upstream=r/'remote.git';git(r,'init','--bare','--initial-branch=main',str(upstream))
        work=r/'work';work.mkdir();git(work,'init','--initial-branch=main');git(work,'config','user.name','Local test');git(work,'config','user.email','test@example.invalid')
        lines=['line %02d base\n'%i for i in range(30)];(work/'app.txt').write_text(''.join(lines));git(work,'add','.');git(work,'commit','-m','base');base=git(work,'rev-parse','HEAD')
        changed=lines[:];changed[5]='line 05 package\n';(work/'app.txt').write_text(''.join(changed))
        package=r/'package';package.mkdir();(package/'UPDATE.patch').write_text(git(work,'diff','--binary','--full-index','HEAD')+'\n')
        (package/'PACKAGE_MANIFEST.json').write_text(json.dumps({'schema':1,'base_commit':base,'changes':[{'path':'app.txt','after_sha256':digest(''.join(changed).encode())}]}))
        git(work,'checkout','--','app.txt');newer=lines[:];newer[5 if conflict else 25]='upstream modification\n';(work/'app.txt').write_text(''.join(newer));git(work,'add','.');git(work,'commit','-m','independent upstream');git(work,'remote','add','origin',str(upstream));git(work,'push','origin','main')
        checkout=r/'checkout';git(r,'clone',str(upstream),str(checkout));git(checkout,'config','user.name','Local test');git(checkout,'config','user.email','test@example.invalid')
        return package,checkout,upstream
    def test_merge_preserves_newer_upstream_edits(self):
        with tempfile.TemporaryDirectory() as d:
            p,c,u=self.fixture(Path(d));apply.apply(p,c);s=(c/'app.txt').read_text();self.assertIn('line 05 package',s);self.assertIn('upstream modification',s)
    def test_reapply_is_idempotent_after_merged_commit(self):
        with tempfile.TemporaryDirectory() as d:
            p,c,u=self.fixture(Path(d));apply.apply(p,c);git(c,'commit','-m','package');before=(c/'app.txt').read_bytes();apply.apply(p,c);self.assertEqual(before,(c/'app.txt').read_bytes());self.assertEqual(git(c,'diff','--cached','--name-only'),'')
    def test_conflict_does_not_mutate_remote(self):
        with tempfile.TemporaryDirectory() as d:
            p,c,u=self.fixture(Path(d),True);before=git(u,'rev-parse','main')
            with self.assertRaises(subprocess.CalledProcessError):apply.apply(p,c)
            self.assertEqual(before,git(u,'rev-parse','main'))
class NativeDownloadContracts(unittest.TestCase):
    def read(self,p):return (BASE/p).read_text()
    def test_service_has_permission_type_cancel_and_timeout(self):
        s=self.read('update/OtaDownloadService.kt');m=(BASE.parents[4]/'debug/AndroidManifest.xml').read_text()
        for token in ['FOREGROUND_SERVICE_DATA_SYNC','android:foregroundServiceType="dataSync"','.update.OtaDownloadService']:self.assertIn(token,m)
        for token in ['ServiceCompat.startForeground','START_REDELIVER_INTENT','onTimeout','installWhenReady=false','scope.cancel()']:self.assertIn(token,s)
        self.assertNotIn('startActivity(',s)
    def test_resume_and_integrity_remain_real(self):
        s=self.read('update/AppUpdater.kt')
        for token in ['"Range"','"If-Range"','response==206','output.fd.sync()','part.renameTo(target)','verifyPackage(context,release,target)','currentCerts != updateCerts','packageInfo.longVersionCode <= installed.longVersionCode','APK SHA-256 驗證失敗']:self.assertIn(token,s)
    def test_drag_is_attached_to_thumb(self):
        s=self.read('alarm/WeatherAlarmRingActivity.kt');thumb=s.index('.size(thumbSize)');gesture=s.index('.pointerInput(maxDrag)')
        self.assertGreater(gesture,thumb);self.assertIn('dragPx >= maxDrag * .75f',s);self.assertIn('thresholdReached = true',s);self.assertIn('if(closing) return',s)
    def test_no_default_publication(self):
        w=(ROOT/'.github/workflows/build-apk.yml').read_text();u=(ROOT/'delivery-tools/UPLOAD.sh').read_text()
        self.assertIn('default: false',w);self.assertIn('verify_next_release_gate.py',w);self.assertIn('inputs.publish_release == true',w)
        self.assertIn('publish_release=false',u);self.assertNotIn('--force',u);self.assertIn('rev-parse --is-inside-work-tree',u)
if __name__=='__main__':unittest.main()

class BinaryPayloadTests(unittest.TestCase):
    def test_mixed_text_patch_deletes_a_binary_icon_once_and_can_repeat(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);remote=root/'remote.git';git(root,'init','--bare',str(remote))
            work=root/'work';work.mkdir();git(work,'init');git(work,'config','user.name','Test');git(work,'config','user.email','test@example.invalid')
            (work/'app.txt').write_bytes(b'old\n');(work/'icon.png').write_bytes(b'\0old raster icon')
            git(work,'add','.');git(work,'commit','-m','base');base=git(work,'rev-parse','HEAD')
            (work/'app.txt').write_bytes(b'new\n');(work/'icon.png').unlink()
            package=root/'package';package.mkdir()
            (package/'UPDATE.patch').write_text(git(work,'diff','--binary','--full-index','HEAD')+'\n')
            manifest={'schema':1,'base_commit':base,'binary_changes':['icon.png'],'changes':[
                {'path':'app.txt','before_sha256':digest(b'old\n'),'after_sha256':digest(b'new\n')},
                {'path':'icon.png','before_sha256':digest(b'\0old raster icon'),'after_sha256':None}]}
            (package/'PACKAGE_MANIFEST.json').write_text(json.dumps(manifest))
            git(work,'reset','--hard','HEAD');git(work,'remote','add','origin',str(remote));git(work,'push','origin','HEAD:main')
            checkout=root/'checkout';git(root,'clone','--branch','main',str(remote),str(checkout))
            apply.apply(package,checkout);apply.apply(package,checkout)
            self.assertEqual((checkout/'app.txt').read_bytes(),b'new\n')
            self.assertFalse((checkout/'icon.png').exists())
            self.assertEqual(set(git(checkout,'diff','--cached','--name-only').splitlines()),{'app.txt','icon.png'})
            self.assertEqual(git(remote,'rev-parse','main'),base)
    def fixture(self,root,current=b'old',payload=b'new'):
        package=root/'package';checkout=root/'checkout';package.mkdir();checkout.mkdir()
        (checkout/'tone.wav').write_bytes(current);(package/'source').mkdir();(package/'source/tone.wav').write_bytes(payload)
        git(checkout,'init');git(checkout,'config','user.name','Test');git(checkout,'config','user.email','test@example.invalid');git(checkout,'add','.');git(checkout,'commit','-m','base')
        manifest={'schema':1,'base_commit':'unused-for-binary-only','binary_changes':['tone.wav'],'changes':[{'path':'tone.wav','before_sha256':digest(b'old'),'after_sha256':digest(b'new')}]}
        (package/'PACKAGE_MANIFEST.json').write_text(json.dumps(manifest));return package,checkout
    def test_binary_updates_and_repeats_without_a_network_fetch(self):
        with tempfile.TemporaryDirectory() as d:
            p,c=self.fixture(Path(d));apply.apply(p,c);self.assertEqual((c/'tone.wav').read_bytes(),b'new');apply.apply(p,c)
    def test_binary_upstream_conflict_preserves_local_data(self):
        with tempfile.TemporaryDirectory() as d:
            p,c=self.fixture(Path(d),current=b'upstream');before=git(c,'rev-parse','HEAD')
            with self.assertRaisesRegex(ValueError,'Binary conflict'):apply.apply(p,c)
            self.assertEqual((c/'tone.wav').read_bytes(),b'upstream');self.assertEqual(git(c,'rev-parse','HEAD'),before)
    def test_bad_payload_fails_before_any_patch(self):
        with tempfile.TemporaryDirectory() as d:
            p,c=self.fixture(Path(d),payload=b'bad')
            with self.assertRaisesRegex(ValueError,'integrity'):apply.apply(p,c)
            self.assertEqual((c/'tone.wav').read_bytes(),b'old')
class LaterPackageTests(unittest.TestCase):
    """A package that holds an earlier one whole goes onto main with and without the earlier one (r164 and r165)."""
    def fixture(self,root):
        remote=root/'remote.git';git(root,'init','--bare','--initial-branch=main',str(remote));work=root/'work';work.mkdir();git(work,'init','--initial-branch=main');git(work,'config','user.name','Test');git(work,'config','user.email','test@example.invalid')
        lines=['line %02d base\n'%i for i in range(30)];first=lines[:];first[5]='line 05 first package\n';second=first[:];second[5]='line 05 second package\n'
        files={'app.txt':(''.join(lines),''.join(first),''.join(second)),'new.txt':(None,'made by the first\n','made by the first, finished by the second\n'),'same.txt':('old\n','new\n','new\n')}
        def put(k):
            for n,v in files.items():
                if v[k] is not None:(work/n).write_text(v[k])
            git(work,'add','.')
        put(0);git(work,'commit','-m','base');base=git(work,'rev-parse','HEAD');git(work,'remote','add','origin',str(remote));git(work,'push','origin','main')
        put(2);package=root/'package';package.mkdir();(package/'UPDATE.patch').write_text(git(work,'diff','--cached','--binary','--full-index','--no-renames')+'\n');(package/'source').mkdir()
        rows=[]
        for n,v in files.items():
            (package/'source'/n).write_text(v[2]);row={'path':n,'before_sha256':digest(v[0].encode()) if v[0] else None,'after_sha256':digest(v[2].encode())}
            if v[1]!=v[2]:row['replaces_sha256']=[digest(v[1].encode())]
            rows.append(row)
        (package/'PACKAGE_MANIFEST.json').write_text(json.dumps({'schema':1,'base_commit':base,'changes':rows}))
        git(work,'reset','--hard',base);return package,work,put,files
    def checkout(self,root,work):
        git(work,'push','origin','HEAD:main');c=root/'checkout';git(root,'clone',str(root/'remote.git'),str(c));git(c,'config','user.name','Test');git(c,'config','user.email','test@example.invalid');return c
    def finished(self,c,files):
        for n,v in files.items():self.assertEqual((c/n).read_text(),v[2],n)
    def test_without_and_with_the_earlier_package(self):
        for earlier in (False,True):
            with self.subTest(earlier=earlier),tempfile.TemporaryDirectory() as d:
                root=Path(d);p,w,put,files=self.fixture(root)
                if earlier:put(1);git(w,'commit','-m','first package')
                c=self.checkout(root,w);apply.apply(p,c);self.finished(c,files);git(c,'commit','-m','second package');apply.apply(p,c);self.assertEqual(git(c,'status','--porcelain'),'')
    def test_what_somebody_changed_after_the_earlier_package_is_never_written_over(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d);p,w,put,files=self.fixture(root);put(1);git(w,'commit','-m','first package');own=files['app.txt'][1].replace('line 05 first package','line 05 my own');(w/'app.txt').write_text(own);git(w,'commit','-am','mine');c=self.checkout(root,w)
            with self.assertRaises(subprocess.CalledProcessError):apply.apply(p,c)
            self.assertIn('line 05 my own',(c/'app.txt').read_text());self.assertEqual(git(root/'remote.git','rev-parse','main'),git(w,'rev-parse','HEAD'))

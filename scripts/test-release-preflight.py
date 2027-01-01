"""Read-only actual Bash/Python preflight on synthetic version/metadata fixtures."""
from pathlib import Path
import os
import json
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
PREVIOUS = ['--previous-version','v1.5.3','--previous-version-code','10503']  # synthetic fixture, not APK evidence
CANDIDATE='v1.5.4'


class ReleasePreflightTests(unittest.TestCase):
    def setUp(self):
        tmp=tempfile.TemporaryDirectory(prefix='fixvol-release-check-'); self.addCleanup(tmp.cleanup)
        self.tmp=Path(tmp.name);self.repo=self.tmp/'fixture-repo';self.repo.mkdir();self.cwd=self.tmp/'unrelated';self.cwd.mkdir()
        for name in ['release.sh','scripts/release-preflight.py','app/build.gradle.kts','app/src/main/AndroidManifest.xml','CHANGELOG.md','Makefile','scripts/patch-changelog.sh']:
            dest=self.repo/name; dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(ROOT/name,dest)
        self.changelog=self.repo/'CHANGELOG.md';self.original=self.changelog.read_text()
        self.changelog.write_text(self.original+'\n## [1.5.4] - 2027-01-01\n\n### Fixed\n- Fictional reviewed release-note fixture.\n')
        self.meta=self.tmp/'output-metadata.json'
        self.data={'version':3,'artifactType':{'type':'APK','kind':'Directory'},'applicationId':'com.fixvol.app','variantName':'release',
                   'elements':[{'type':'SINGLE','filters':[],'attributes':[],'versionCode':10504,'versionName':'1.5.4','outputFile':'app-release.apk'}]}
        self.meta.write_text(json.dumps(self.data))
        self.home=self.tmp/'home';self.home.mkdir()
        self.env={'PATH':os.defpath,'HOME':str(self.home),'LC_ALL':'C.UTF-8','PYTHONNOUSERSITE':'1','PYTHONDONTWRITEBYTECODE':'1'}

    def run_check(self,version=CANDIDATE,previous=PREVIOUS,metadata=True,success=True):
        args=['/bin/bash',str(self.repo/'release.sh'),'--version',version,*previous]
        if metadata:args+=['--metadata',str(self.meta)]
        before={str(p.relative_to(self.repo)):p.read_bytes() for p in self.repo.rglob('*') if p.is_file()}
        out=subprocess.run(args,cwd=self.cwd,env=self.env,capture_output=True,text=True,timeout=10)
        self.assertEqual(out.returncode,0 if success else 1,out.stdout+out.stderr)
        self.assertEqual(before,{str(p.relative_to(self.repo)):p.read_bytes() for p in self.repo.rglob('*') if p.is_file()})
        self.assertEqual(list(self.cwd.iterdir()),[])
        if success: return json.loads(out.stdout)
        self.assertIn('FixVol preflight held:',out.stderr)
        return out.stderr

    def test_actual_bash_wrapper_from_unrelated_cwd_and_pure_metadata(self):
        source=self.run_check(metadata=False)
        self.assertEqual(source['status'],'source_preflight_only')
        result=self.run_check();self.assertEqual(result['status'],'release_metadata_matches_only')
        self.assertEqual(result['version_code'],10504)
        self.assertEqual(result['application_id'],'com.fixvol.app')
        self.assertEqual(result['expected_public_asset_name'],'FixVol-v1.5.4.apk')
        for key in ['signed_apk_verified','device_upgrade_verified','published']:self.assertFalse(result[key])

    def test_reject_malformed_nonnewer_and_colliding_version_codes(self):
        for candidate in ['v1.5.3','v1.5.2','1.5.4','v01.5.4','v1.05.4','v1.5.04','v1.5.4-beta','v1.100.0','v1.4.100','v99999999999.0.0','v9999999.0.0']:
            with self.subTest(candidate=candidate):self.run_check(version=candidate,success=False)
        for code in ['10504','10505','0','-1','2100000001']:
            self.run_check(previous=['--previous-version','v1.5.3','--previous-version-code',code],success=False)

    def test_candidate_changelog_is_required_unique_and_nonempty(self):
        for body in [self.original,self.original+'\n## [1.5.4] - 2027-01-01\n',self.original+'\n## [1.5.4] - 2027-15-01\n- Note\n',self.original+'\n## [1.5.4] - 2027-01-01\n- Note\n## [1.5.4] - 2027-01-02\n- Duplicate\n',self.original+'\n## [1.5.4] - 2027-01-01\n- Note\n## [1.5.4] - malformed\n- Duplicate\n']:
            self.changelog.write_text(body);self.run_check(success=False)

    def test_reject_debug_and_inconsistent_or_multiple_output_metadata(self):
        variants=[{**self.data,'applicationId':'com.fixvol.app.debug'}, {**self.data,'variantName':'debug'},
                  {**self.data,'elements':self.data['elements']*2}, {**self.data,'artifactType':{'type':'BUNDLE','kind':'Directory'}}]
        for key,value in [('outputFile','app-debug.apk'),('outputFile','app-release-unsigned.apk'),('outputFile','../app-release.apk'),('versionCode',10503),('versionCode',True),('versionName','1.5.3'),('filters',[{'filterType':'ABI','value':'x86_64'}]),('type','SPLIT')]:
            variants.append({**self.data,'elements':[{**self.data['elements'][0],key:value}]})
        for variant in variants:
            self.meta.write_text(json.dumps(variant));self.run_check(success=False)

    def test_source_package_and_version_formula_drift_halts_preflight(self):
        gradle=self.repo/'app/build.gradle.kts';s=gradle.read_text()
        for bad in [s.replace('applicationId = "com.fixvol.app"','applicationId = "example.other"'),s.replace('major * 10_000','major * 1000'),s.replace('applicationIdSuffix = ".debug"','applicationIdSuffix = ".other"')]:
            gradle.write_text(bad);self.run_check(metadata=False,success=False)
        gradle.write_text(s)
        manifest=self.repo/'app/src/main/AndroidManifest.xml';manifest.write_text(manifest.read_text().replace('<manifest xmlns:android=','<manifest package="example.other" xmlns:android='))
        self.run_check(metadata=False,success=False)

    def test_obsolete_mutating_helpers_fail_without_running_git_or_gradle(self):
        # The old helper is now an explicit no-op failure. The Makefile recipes
        # contain only a message/exit, checked without invoking target actions.
        before=self.changelog.read_bytes()
        r=subprocess.run(['/bin/bash',str(self.repo/'scripts/patch-changelog.sh')],cwd=self.cwd,env=self.env,capture_output=True,text=True,timeout=5)
        self.assertEqual(r.returncode,1);self.assertEqual(self.changelog.read_bytes(),before)
        make=(self.repo/'Makefile').read_text()
        self.assertIn('changelog tag push:\n\t@echo',make)
        self.assertNotIn('git tag ',make);self.assertNotIn('git push ',make);self.assertNotIn('bumpVersion15',(self.repo/'release.sh').read_text())


if __name__=='__main__': unittest.main()

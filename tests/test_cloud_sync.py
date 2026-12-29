"""Nutstore cloud save sync (dev.peanuts.app.Cloud*): the decision and WebDAV rules on the JVM
(CloudDecisionJvmTest, CloudWebDavJvmTest; skipped without a JDK), and against the sources: the fixed
/dav/saves/switch/nxnative.android.peanutstation/<title ID>/ layout, the encrypted credential, the
three themed pages in the manifest, the Settings and Saves tab entries, and the three-way decision
that never settles a real conflict by timestamp."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'app/src'
JAVA = APP / 'main/java/dev/peanuts/app'
JVM = APP / 'jvmtest/java/dev/peanuts/app'


def src(p):
    return Path(p).read_text(encoding='utf-8')


class Sources(unittest.TestCase):
    def test_sync_triggers(self):
        tasks = src(JAVA / 'CloudTasks.java')
        self.assertIn('CloudTasks.opened(', src(JAVA / 'MainActivity.java'))
        self.assertIn('if (opened) return;', tasks)
        self.assertIn('CloudGameExit.notifyStop(this)', src(JAVA / 'GameActivity.java'))
        self.assertIn('android:name=".CloudGameExit" android:exported="false"', src(APP / 'main/AndroidManifest.xml'))
        self.assertIn('ExitWatch.alive(app, pid)', tasks)
        self.assertIn('CloudDecision.automatic(s.action, title != null)', tasks)
        self.assertIn('!title.equalsIgnoreCase(g.titleId)', tasks)

    def test_switch_and_rows(self):
        tasks = src(JAVA / 'CloudTasks.java')
        page = src(JAVA / 'CloudSavesActivity.java')
        self.assertIn('getBoolean("cloud_enabled", true)', src(JAVA / 'CloudConfig.java'))
        self.assertIn('if (!CloudConfig.enabled(app)) return;', tasks)
        self.assertIn('dav.guard(active)', tasks)
        self.assertIn('CloudTasks.submit(', page)
        self.assertIn('CloudDecision.automatic(s.action, false)', page)
        self.assertIn('R.string.cloud_state_push', page)
        self.assertIn('R.string.cloud_sync', page)
        self.assertNotIn('box.setChecked(true)', page)
        self.assertNotIn('kindOverride', page)

    def test_remote_layout(self):
        cfg = src(JAVA / 'CloudConfig.java')
        self.assertIn('static final String ROOT = "/saves/switch/nxnative.android.peanutstation";', cfg)
        self.assertIn('static final String ENDPOINT = CloudWebDav.NUTSTORE;', cfg)
        dav = src(JAVA / 'CloudWebDav.java')
        self.assertIn('https://dav.jianguoyun.com/dav/', dav)
        # Android's HttpURLConnection refuses PROPFIND and MKCOL before sending: raw TLS HTTP/1.1 instead
        self.assertIn('SSLSocketFactory.getDefault()', dav)
        self.assertNotIn('import java.net.HttpURLConnection', dav)
        self.assertNotIn('setRequestMethod', dav)
        self.assertIn('createSocket(host, port)', dav)
        self.assertIn('req.append("\\r\\n");   // end of headers', dav)
        self.assertIn('req.append("Content-Length: ").append(body.length())', dav)
        self.assertIn('r.code == 405 || r.code == 409', dav)   # Nutstore MKCOL returns 409 for an existing folder
        self.assertIn('if (r.code == 404 || r.code == 409) return null;', dav)   # missing file returns 404/409
        self.assertIn('"Depth: 0\\r\\nContent-Type: application/xml; charset=utf-8\\r\\n"', dav)   # Nutstore uses PROPFIND, not HEAD
        sync = src(JAVA / 'CloudSync.java')
        self.assertIn('static final String FILE = "save.dmsync";', sync)
        self.assertIn('id + "-" + safe', sync)
        self.assertIn('Older saves used <title ID> alone', sync)
        self.assertIn('save.dmsync', sync)

    def test_credential_encrypted(self):
        cfg = src(JAVA / 'CloudConfig.java')
        self.assertIn('KeyStore.getInstance("AndroidKeyStore")', cfg)
        self.assertIn('Cipher.getInstance("AES/GCM/NoPadding")', cfg)
        self.assertIn('nutstore.cred', cfg)
        self.assertIn('dav.check()', cfg)

    def test_decision_leaves_conflict_to_player(self):
        d = src(JAVA / 'CloudDecision.java')
        self.assertIn('if (b && local.equals(base)) return Action.PULL;', d)
        self.assertIn('if (b && remote.equals(base)) return Action.PUSH;', d)
        self.assertIn('return Action.CONFLICT;', d)
        self.assertNotIn('remoteSaved', d)

    def test_pages_and_theme(self):
        man = src(APP / 'main/AndroidManifest.xml')
        for name in ('CloudLoginActivity', 'CloudSavesActivity', 'CloudConflictActivity', 'CloudHelpActivity'):
            self.assertIn(f'android:name=".{name}"', man)
            self.assertIn('android:theme="@style/Theme.Peanuts"', man)
            self.assertTrue((JAVA / f'{name}.java').is_file())
        for name in ('CloudLoginActivity', 'CloudSavesActivity', 'CloudConflictActivity', 'CloudHelpActivity'):
            page = src(JAVA / f'{name}.java')
            self.assertIn('PeanutBackgroundView', page)
            self.assertIn('PUi.page(', page)
            self.assertIn('PUi.header(', page)
            self.assertIn('Theme.Peanuts', man)
        saves = src(JAVA / 'CloudSavesActivity.java')
        self.assertIn('CheckBox', saves)
        self.assertIn('PUi.progress(', saves)
        self.assertIn('CloudConflictActivity.intent(', saves)

    def test_menu_entries(self):
        main = src(JAVA / 'MainActivity.java')
        self.assertIn('new Ui.Setting(this, "☁️", "Cloud saves", v -> CloudSavesActivity.open(this))', main)
        self.assertIn('new Ui.Setting(this, "☁️", "Sync cloud save", v -> CloudSavesActivity.openForGame(this, g))', main)
        self.assertIn('r("Cloud saves", "saves")', src(APP / 'main/java/dev/peanuts/ui/SettingsSections.java'))

    def test_localized(self):
        en = src(APP / 'main/res/values/strings.xml')
        zh = src(APP / 'main/res/values-zh-rCN/strings.xml')
        for key in ('cloud_title', 'cloud_login_intro', 'cloud_conflict_intro', 'cloud_status_conflict', 'cloud_err_refused'):
            self.assertIn(f'name="{key}"', en)
            self.assertIn(f'name="{key}"', zh)
        self.assertIn('"云存档"', zh)
        self.assertIn('"登录失败"', zh)
        self.assertIn('"存档冲突"', zh)
        self.assertIn('@string/cloud_title', src(APP / 'main/res/values/legacy_ui.xml'))
        self.assertIn('AppLanguage.get(', src(JAVA / 'CloudSavesActivity.java'))
        self.assertIn('CloudTextAndroid.of(', src(JAVA / 'CloudConfig.java'))
        for name in ('CloudSavesActivity', 'CloudConflictActivity', 'CloudLoginActivity'):
            self.assertNotIn('addView(PUi.add(', src(JAVA / (name + '.java')), name)
        for key in ('cloud_state_not_synced', 'cloud_state_synced', 'cloud_state_updated', 'cloud_state_conflict', 'cloud_state_failed'):
            self.assertIn(f'name="{key}"', en)
            self.assertIn(f'name="{key}"', zh)
        self.assertIn('enum StateKind { NOT_SYNCED, SYNCED, UPDATED, CONFLICT, FAILED }', src(JAVA / 'CloudDecision.java'))
        self.assertIn('if (!hasLocal || !hasRemote) return StateKind.NOT_SYNCED;', src(JAVA / 'CloudDecision.java'))
        self.assertIn('R.string.cloud_help', src(JAVA / 'CloudSavesActivity.java'))
        self.assertIn('R.string.cloud_help', src(JAVA / 'CloudLoginActivity.java'))
        self.assertIn('"cloud_help_step2_body"', src(APP / 'main/res/values/strings.xml'))
        self.assertIn('"应用密码"', src(APP / 'main/res/values-zh-rCN/strings.xml'))
        self.assertIn('"取消全选"', src(APP / 'main/res/values-zh-rCN/strings.xml'))


@unittest.skipUnless(shutil.which('javac') and shutil.which('java'), 'no JDK')
class Jvm(unittest.TestCase):
    def test_jvm(self):
        with tempfile.TemporaryDirectory(prefix='cloudsync_') as t:
            files = [JAVA / 'CloudDecision.java', JAVA / 'CloudText.java', JAVA / 'CloudWebDav.java',
                     JVM / 'CloudDecisionJvmTest.java', JVM / 'CloudWebDavJvmTest.java']
            subprocess.run(['javac', '-encoding', 'UTF-8', '-Xlint:all,-try', '-Werror', '-d', t] + [str(f) for f in files], check=True)
            for test in ('CloudDecisionJvmTest', 'CloudWebDavJvmTest'):
                r = subprocess.run(['java', '-cp', t, 'dev.peanuts.app.' + test], capture_output=True, text=True)
                self.assertEqual(r.returncode, 0, r.stdout + r.stderr)


if __name__ == '__main__':
    unittest.main()

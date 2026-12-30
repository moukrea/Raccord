"""Simulate branch histories, including retries, without touching the actual repository."""
import os
from pathlib import Path
import tempfile
import unittest

import release


class History(unittest.TestCase):
    def setUp(self):
        path = tempfile.TemporaryDirectory()
        self.addCleanup(path.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(path.name)
        self.git = release.git
        self.git("init", "--quiet", "-b", "main")
        self.git("config", "user.email", "test@example.invalid")
        self.git("config", "user.name", "Fixture")
        self.git("config", "commit.gpgsign", "false")
        self.git("config", "tag.gpgsign", "false")
        self.commit("feat: première version")
        self.assertPlan("0.5.0", "1.2.0", 5)
        self.git("tag", "v0.5.0")

    def commit(self, title, path="companion/src/example", body=None):
        target = Path(path)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(title)
        self.git("add", "--", path)
        self.git("commit", "-qm", title, *(["-m", body] if body else []))

    def assertPlan(self, version, bundle, code):
        planned = release.plan()
        self.assertTrue(planned.publish)
        self.assertEqual((planned.version, planned.bundle, planned.code), (version, bundle, code))

    def test_semver(self):
        self.commit("fix(affichage): fréquence")
        self.assertPlan("0.5.1", "1.2.1", 6)
        self.git("tag", "v0.5.1")
        self.commit("feat(tv): menus")
        self.commit("perf: délai")
        self.assertPlan("0.6.0", "1.3.0", 7)
        self.git("tag", "v0.6.0")
        self.commit("feat!: autre format")
        self.assertPlan("1.0.0", "2.0.0", 8)
        self.git("tag", "v1.0.0")
        self.commit("fix: écran", body="Détails\n\nBREAKING CHANGE: réglages")
        self.assertPlan("2.0.0", "3.0.0", 9)

    def test_exclude_ci_and_keep_notes(self):
        self.commit("docs: guide de contribution", "CONTRIBUTING.md")
        self.commit("test: essai", "scripts/test-emulator.sh")
        self.commit("test: vérifications locales", "scripts/test.sh")
        self.commit("test: lecteur de démonstration", "scripts/fixture.sh")
        self.commit("test: gestionnaire de démonstration", "scripts/copy-fixtures.sh")
        self.commit("ci: actions", ".github/workflows/ci.yml")
        self.assertFalse(release.plan().publish)
        self.assertTrue(release.plan(force=True).publish)
        self.assertFalse(release.plan(force=True, trial=True).publish)
        self.commit("fix: assistant USB", "scripts/setup-tv.sh")
        self.assertPlan("0.5.1", "1.2.1", 6)
        self.assertIn("guide de contribution", release.plan().notes)
        self.assertIn("assistant USB", release.plan().notes)

    def test_idempotence_and_branches(self):
        self.assertFalse(release.plan(force=True).publish)
        self.git("switch", "-qc", "experiment")
        self.commit("feat: experimental")
        self.git("tag", "v8.0.0")
        self.git("switch", "-q", "main")
        self.git("tag", "v0.5.1-beta.0")
        self.commit("chore: réessayer", "Demarrer.html")
        self.assertPlan("0.5.1", "1.2.1", 6)
        self.assertFalse(release.plan(trial=True).publish)
        self.git("tag", "v0.5.1")
        self.assertFalse(release.plan().publish)

    def test_title_and_notes(self):
        for title in ("fix(ui): OK", "feat(tv/setup)!: compatibilité", "docs: ADB", "revert: guide"):
            self.assertRegex(title, release.TITLE)
        for title in ("WIP", "feat:", "fix:  ", "fix(): no", "Fix: ?"):
            self.assertIsNone(release.TITLE.fullmatch(title))
        self.commit("fix: [lien](https://example.com) @test")
        self.assertNotIn("[lien]", release.plan().notes)
        self.assertNotIn("@test", release.plan().notes)

    def test_missing_release(self):
        self.commit("fix: série incomplète")
        self.git("tag", "v0.5.2")
        with self.assertRaises(RuntimeError):
            release.plan()

    def test_stamp(self):
        inputs = {
            "companion/src/main/AndroidManifest.xml": 'android:versionCode="5" android:versionName="0.5.0"',
            "gradle.properties": "version = 1.2.0\n",
            "GUIDE.md": "# Bien démarrer avec Raccord 0.5.0",
            "Demarrer.html": "Raccord 0.5.0 · Guide local",
        }
        for file, text in inputs.items():
            path = Path(file)
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text)
        for _ in range(2):
            release.stamp("0.6.0", 6, "1.3.0")
        for file in inputs:
            self.assertIn("1.3.0" if file.endswith("properties") else "0.6.0", Path(file).read_text())
        self.assertIn('versionCode="6"', Path("companion/src/main/AndroidManifest.xml").read_text())
        for wrong in ("1.02.0", "foo", "0.5.0\nbad=1"):
            with self.assertRaises(ValueError):
                release.stamp(wrong, 6, "1.3.0")
        with self.assertRaises(ValueError):
            release.stamp("1.0.0", -1, "1.3.0")


if __name__ == "__main__":
    unittest.main()

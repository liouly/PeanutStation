"""Controller and touch sequences used by the console wake dialog."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

SRC = Path(__file__).resolve().parents[2] / "android/app/src"


class ConsoleWake(unittest.TestCase):
    @unittest.skipUnless(shutil.which("javac") and shutil.which("java"), "no JDK")
    def test_presses(self):
        with tempfile.TemporaryDirectory(prefix="console_wake_") as out:
            subprocess.run(["javac", "-Xlint:all", "-Werror", "-d", out,
                            SRC / "main/java/dev/peanuts/ui/WakePresses.java",
                            SRC / "jvmtest/java/dev/peanuts/ui/WakePressesJvmTest.java"], check=True)
            subprocess.run(["java", "-cp", out, "dev.peanuts.ui.WakePressesJvmTest"], check=True)

"""Cross-process Home/PiP and console entry wiring, alongside test_launch_lift."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

MAIN = Path(__file__).resolve().parents[1] / "app/src/main"
APP = MAIN / "java/dev/peanuts/app"
UI = MAIN / "java/dev/peanuts/ui"


class ConsoleReturn(unittest.TestCase):
    def test_menu_stop_returns_before_game_process_ends(self):
        panel = (APP / "InGamePanel.java").read_text()
        stop = panel.split("GameMenu.Item stop =", 1)[1].split("menu.items(rows, stop)", 1)[0]
        route = stop.index("returnAfterMenuStop()")
        for save in ("ExitWatch.stopped()", "PlayTime.stopped(a)", "Session.save()"):
            self.assertLess(stop.index(save), route)
        self.assertLess(route, stop.index("killProcess("))
        game = (APP / "GameActivity.java").read_text()
        method = game.split("void returnAfterMenuStop() {", 1)[1].split("\n    }", 1)[0]
        self.assertIn('getBooleanExtra("frontend", false)', method)
        self.assertLess(method.index("backToFrontend()"), method.index("return;"))
        self.assertLess(method.index("return;"), method.index("MainActivity.class"))
        self.assertIn("FLAG_ACTIVITY_NEW_TASK", method)
        self.assertNotIn("CATEGORY_LAUNCHER", method)
        self.assertNotIn("enterGamePip()", method)

    def test_home_can_only_expand_a_live_pip(self):
        game = (APP / "GameActivity.java").read_text()
        restore = game.split("void onReceive(", 1)[1].split("protected void onCreate(", 1)[0]
        for guard in ("!isInPictureInPictureMode()", "!started", "failed", "stopped", "isFinishing()",
                      "!dev.peanuts.ui.LauncherMode.active"):
            self.assertLess(restore.index(guard), restore.index("startActivity("))
        self.assertIn("InternalBroadcast.register(this, expandGame", game)
        self.assertIn("unregisterReceiver(expandGame)", game)
        self.assertLess(game.index("EXPAND_GAME.equals(getIntent().getAction())"), game.index("ExitWatch.game("))
        android = "{http://schemas.android.com/apk/res/android}"
        activity = next(a for a in ET.parse(MAIN / "AndroidManifest.xml").iter("activity")
                        if a.get(android + "name") == ".GameActivity")
        self.assertEqual(activity.get(android + "launchMode"), "singleTask")
        self.assertEqual(activity.get(android + "supportsPictureInPicture"), "true")

    def test_first_home_and_repeated_button_events_are_guarded(self):
        main = (APP / "MainActivity.java").read_text()
        self.assertIn("!homeVisible || now < homeReadyAt", main)
        self.assertIn('!i.getBooleanExtra("from_game", false)', main)
        self.assertIn('putExtra("from_game", true)', (APP / "GameActivity.java").read_text())
        self.assertIn("e.getRepeatCount() == 0) restoreGameWindow()", main)
        self.assertIn("returnFromGame || !theme.equals(lastHomeTheme)", main)

    def test_both_shelves_can_skip_or_finish_entry(self):
        for name in ("NsHome", "ConsoleHome"):
            self.assertIn("entrance.play(", (UI / (name + ".java")).read_text())
        pages = (UI / "ConsolePages.java").read_text()
        self.assertIn("MotionEvent.ACTION_DOWN) finishEntry()", pages)
        self.assertIn("KeyEvent.ACTION_DOWN) finishEntry()", pages)
        self.assertIn("entrance.end()", pages)
        entry = (UI / "HomeEntrance.java").read_text()
        self.assertIn("!Motion.on()", entry)
        self.assertIn("!ValueAnimator.areAnimatorsEnabled()", entry)
        self.assertIn("v.clearAnimation()", entry)

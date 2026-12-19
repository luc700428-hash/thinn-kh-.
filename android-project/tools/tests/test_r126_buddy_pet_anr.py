import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class BuddyPatDoesNotHoldTheBroadcast(unittest.TestCase):
 def setUp(self):
  s=(SRC/'widgets/WeatherBuddyWidget.kt').read_text()
  self.receiver=s.split('class BuddyPetReceiver',1)[1].split('    private fun feel(',1)[0]
  self.redraw=s.split('object BuddyPetRedraw',1)[1].split('class BuddyPetRedrawWorker',1)[0]
  self.worker=s.split('class BuddyPetRedrawWorker',1)[1]
 def test_nothing_slow_runs_on_the_main_thread(self):
  head=self.receiver.split('val pending=goAsync()',1)[0]
  for slow in ['BuddyMood.pet(','startReaction(','feel(','refreshAll','getSharedPreferences']:
   self.assertNotIn(slow,head)
  self.assertIn('Dispatchers.IO',self.receiver)
 def test_broadcast_never_waits_for_a_redraw_or_the_reaction(self):
  self.assertNotIn('refreshAll',self.receiver)
  self.assertNotIn('delay(',self.receiver)
  self.assertIn('withTimeoutOrNull(PAT_BUDGET_MS)',self.receiver)
  self.assertIn('finally {pending.finish()}',self.receiver)
  self.assertIn('BuddyPetRedraw.schedule(app)',self.receiver)
 def test_both_redraws_go_to_work_manager(self):
  self.assertIn('ExistingWorkPolicy.KEEP',self.redraw)
  self.assertIn('ExistingWorkPolicy.REPLACE',self.redraw)
  self.assertIn('setInitialDelay(BuddyMood.REACTION_MS+200L',self.redraw)
  self.assertIn('WidgetSync.refreshAll(applicationContext)',self.worker)

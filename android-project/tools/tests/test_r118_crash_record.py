import unittest
from pathlib import Path
SRC=Path(__file__).resolve().parents[2]/'app/src/main/java/io/atmos/weather'

class CrashRecordKeepsDetails(unittest.TestCase):
 def test_recorder_starts_first(self):
  s=(SRC/'ThinnApplication.kt').read_text()
  body=s.split('super.onCreate()',1)[1]
  self.assertLess(body.index('CrashDiagnostics.install(this)'),body.index('MemoryRelief.init(this)'))
  self.assertEqual(s.count('CrashDiagnostics.install(this)'),1)
 def test_saving_never_gives_up_silently(self):
  s=(SRC/'CrashDiagnostics.kt').read_text()
  h=s.split('setDefaultUncaughtExceptionHandler',1)[1].split('if(previous!=null)',1)[0]
  self.assertEqual(h.count('catch (_:Throwable)'),2)
  self.assertIn('error.stackTrace.take(12)',h)
  self.assertIn('執行緒：${thread.name}',h)
 def test_copy_adds_the_last_saved_error_under_androids_record(self):
  s=(SRC/'CrashDiagnostics.kt').read_text()
  last=s.split('fun last(ctx:Context):String? {',1)[1]
  self.assertNotIn('val java=',last)
  self.assertIn('較早一次 App 自己記下的錯誤',last)
if __name__=='__main__':unittest.main()

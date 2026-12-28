"""Check the merged official release manifest, not the source manifest."""
import sys
import xml.etree.ElementTree as ET

root = ET.parse(sys.argv[1]).getroot()
a = '{http://schemas.android.com/apk/res/android}'
app = root.find('application')
if app is None or app.get(a + 'allowBackup') != 'false':
    sys.exit('Backup must be explicitly disabled')
for node in root.iter():
    name = node.get(a + 'name', '')
    if node.tag.startswith('uses-permission') and name == 'android.permission.READ_PHONE_STATE':
        sys.exit('Unexpected phone permission')
    for key in ('name', 'targetActivity'):
        if node.get(a + key, '').endswith(('.CrashReportActivity', '.FeedbackActivity')):
            sys.exit('Unexpected reporting activity: ' + name)

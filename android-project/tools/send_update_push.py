#!/usr/bin/env python3
"""Tell installed copies of thinn-khì that a version was published (Firebase Cloud Messaging topic).

Usage: send_update_push.py VERSION
Needs FIREBASE_SERVICE_ACCOUNT_JSON (a service account of the Firebase project that may send
messages) and THINN_FIREBASE_PROJECT_ID; without them it says so and does nothing.
The push carries only the version number. The app shows nothing from it: it looks at Google Play
right away and keeps looking every 15 minutes until Play offers the update, then announces it.
A failure here never fails the release.
"""
import base64
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.request

TOPIC = 'thinn_updates_v1'
KIND = 'APP_UPDATE'


def message(version):
    if not re.fullmatch(r'\d{1,4}(\.\d{1,6}){1,3}', version):
        raise ValueError('not a version: %r' % version)
    return {'message': {
        'topic': TOPIC,
        'data': {'kind': KIND, 'version': version},
        'android': {'priority': 'HIGH', 'ttl': '86400s'},
    }}


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode()


def access_token(account):
    now = int(time.time())
    head = b64(json.dumps({'alg': 'RS256', 'typ': 'JWT'}).encode())
    claims = b64(json.dumps({'iss': account['client_email'], 'scope': 'https://www.googleapis.com/auth/firebase.messaging',
                             'aud': 'https://oauth2.googleapis.com/token', 'iat': now, 'exp': now + 3000}).encode())
    with tempfile.TemporaryDirectory() as d:
        key = os.path.join(d, 'key.pem')
        fd = os.open(key, os.O_WRONLY | os.O_CREAT, 0o600)
        with os.fdopen(fd, 'w') as f:
            f.write(account['private_key'])
        sig = subprocess.run(['openssl', 'dgst', '-sha256', '-sign', key], input=(head + '.' + claims).encode(),
                             capture_output=True, check=True).stdout
    body = ('grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=' + head + '.' + claims + '.' + b64(sig)).encode()
    req = urllib.request.Request('https://oauth2.googleapis.com/token', data=body,
                                 headers={'Content-Type': 'application/x-www-form-urlencoded'})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)['access_token']


def summary(text):
    print(text)
    path = os.environ.get('GITHUB_STEP_SUMMARY')
    if path:
        with open(path, 'a', encoding='utf-8') as f:
            f.write(text + '\n')


def main(argv):
    version = argv[1] if len(argv) > 1 else ''
    body = message(version)
    raw = os.environ.get('FIREBASE_SERVICE_ACCOUNT_JSON', '').strip()
    project = os.environ.get('THINN_FIREBASE_PROJECT_ID', '').strip()
    if not raw or not project:
        summary('更新推播：未設定 FIREBASE_SERVICE_ACCOUNT_JSON 或 THINN_FIREBASE_PROJECT_ID，沒有送出（App 仍會每小時和開啟時檢查）。')
        return 0
    try:
        token = access_token(json.loads(raw))
        req = urllib.request.Request('https://fcm.googleapis.com/v1/projects/%s/messages:send' % project,
                                     data=json.dumps(body).encode(),
                                     headers={'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json'})
        with urllib.request.urlopen(req, timeout=30) as r:
            json.load(r)
        summary('更新推播：已通知 %s 主題的手機，新版本 %s。' % (TOPIC, version))
    except Exception as e:  # never fail the release over the push
        print('::warning title=Update push not sent::%s' % type(e).__name__)
        summary('更新推播：送出失敗（%s），App 仍會每小時和開啟時檢查。' % type(e).__name__)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))

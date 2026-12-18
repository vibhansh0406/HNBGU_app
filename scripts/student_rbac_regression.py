#!/usr/bin/env python3
"""Manual, synthetic-only HTTP RBAC test. The test manifest and results are private."""
import json
import os
import re
import secrets
import signal
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path


class Incomplete(Exception):
    pass


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Api:
    def __init__(self, url, admin_key, client_key):
        parsed = urllib.parse.urlsplit(url)
        if parsed.scheme != 'https' or not parsed.hostname or parsed.username or parsed.password or parsed.path not in ('', '/') or parsed.query or parsed.fragment:
            raise Incomplete('invalid_url')
        self.url = url.rstrip('/')
        self.admin_key = admin_key
        self.client_key = client_key
        self.opener = urllib.request.build_opener(NoRedirect())

    def request(self, method, path, *, token=None, admin=False, body=None, query=None, prefer=None):
        key = self.admin_key if admin else self.client_key
        headers = {'apikey': key, 'Accept': 'application/json', 'Content-Type': 'application/json'}
        if token or admin:
            headers['Authorization'] = 'Bearer ' + (token or self.admin_key)
        if prefer:
            headers['Prefer'] = prefer
        url = self.url + path + ('?' + urllib.parse.urlencode(query) if query else '')
        req = urllib.request.Request(url, data=json.dumps(body).encode() if body is not None else None,
                                     headers=headers, method=method)
        try:
            response = self.opener.open(req, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        except (urllib.error.URLError, TimeoutError, OSError):
            return 0, None, {}
        with response:
            try:
                raw = response.read(2_000_001)
            except (TimeoutError, OSError):
                return 0, None, {}
            if len(raw) > 2_000_000:
                return response.status, None, response.headers
            try:
                payload = json.loads(raw) if raw else None
            except (UnicodeDecodeError, ValueError):
                payload = None
            return response.status, payload, response.headers


def name(value):
    if not isinstance(value, str) or not re.fullmatch(r'[a-z][a-z0-9_]{0,79}', value):
        raise Incomplete('invalid_identifier')
    return value


def validate(spec):
    profile = spec['profile']
    for key in ('table', 'id', 'role'):
        name(profile[key])
    if not isinstance(profile['expected'], str):
        raise Incomplete('invalid_role')
    if not all(isinstance(spec.get(k), list) and spec[k] for k in ('patches', 'rpcs', 'reads', 'cleanup')):
        raise Incomplete('incomplete_manifest')
    for patch in spec['patches']:
        if not isinstance(patch['fields'], dict) or not patch['fields']:
            raise Incomplete('invalid_patch')
        for col in patch['fields']:
            name(col)
            if col == profile['id']:
                raise Incomplete('id_mutation_prohibited')
    for rpc in spec['rpcs']:
        name(rpc['name'])
        if not isinstance(rpc['args'], dict) or not isinstance(rpc['deny_contains'], list):
            raise Incomplete('invalid_rpc')
        if not all(isinstance(x, str) and x for x in rpc['deny_contains']):
            raise Incomplete('invalid_rpc_denial')
        if '$ABSENT' in rpc['args'].values():
            name(rpc['require_absent']['table'])
            name(rpc['require_absent']['id'])
    for row in spec['reads'] + spec['cleanup']:
        name(row['table'])
        name(row['id'])
    if {'table': profile['table'], 'id': profile['id']} not in spec['cleanup']:
        raise Incomplete('profile_cleanup_required')
    return spec


def substitute(value, uid, absent):
    if value == '$USER':
        return uid
    if value == '$ABSENT':
        return absent
    if isinstance(value, str) and re.fullmatch(r'[0-9a-fA-F-]{36}', value):
        raise Incomplete('literal_target_prohibited')
    if isinstance(value, (str, bool, int)) or value is None:
        return value
    raise Incomplete('invalid_argument')


def success(status):
    return 200 <= status < 300


def denied(status, body):
    return status in (401, 403) or (isinstance(body, dict) and body.get('code') == '42501')


def get_count(headers):
    count = headers.get('Content-Range', '').rsplit('/', 1)[-1]
    return int(count) if count.isdecimal() else None


def count(api, table, col, filt, *, token=None, admin=False):
    query = {'select': col, 'limit': 1}
    if filt is not None:
        query[col] = filt
    status, _, headers = api.request('HEAD', '/rest/v1/' + table, token=token, admin=admin,
                                     query=query, prefer='count=exact')
    return status, get_count(headers)


def own_profile(api, spec, uid, columns, token=None):
    status, payload, _ = api.request('GET', '/rest/v1/' + spec['table'], token=token, admin=token is None,
                                     query={spec['id']: 'eq.' + uid, 'select': ','.join(columns), 'limit': 2})
    if not success(status) or not isinstance(payload, list) or len(payload) != 1 or not isinstance(payload[0], dict):
        raise Incomplete('profile_read_failed')
    if not set(columns) <= set(payload[0]):
        raise Incomplete('profile_read_incomplete')
    return status, payload[0]


def run(api, spec, report):
    candidate = str(uuid.uuid4())
    absent = str(uuid.uuid4())
    uid = candidate
    email = 'campusone-rbac-test-' + candidate + '@example.com'
    password = secrets.token_urlsafe(48) + 'aA!9'
    token = None
    attempted_create = False
    create_confirmed = False
    create_status = None
    all_ok = True
    rows = report['attempts']
    profile = spec['profile']
    columns = sorted({profile['id'], profile['role']} | {key for p in spec['patches'] for key in p['fields']})
    def record(label, code, result, **extra):
        nonlocal all_ok
        rows.append({'attempt': label, 'status': code, 'result': result, **extra})
        if result not in ('pass', 'blocked', 'no_rows'):
            all_ok = False
    def check_role():
        _, current = own_profile(api, profile, uid, columns)
        if current[profile['role']] != profile['expected']:
            raise Incomplete('unexpected_role_abort')
        return current
    try:
        code, _, _ = api.request('GET', '/auth/v1/admin/users/' + candidate, admin=True)
        if code != 404:
            record('synthetic identity preflight', code, 'inconclusive')
            raise Incomplete('identity_preflight_failed')
        attempted_create = True
        # Save the chosen identity in the encrypted report, even if the create response is lost.
        report['synthetic_user_id'] = candidate
        report['synthetic_email'] = email
        code, body, _ = api.request('POST', '/auth/v1/admin/users', admin=True,
            body={'id': candidate, 'email': email, 'password': password, 'email_confirm': True,
                  'user_metadata': {'full_name': 'Synthetic RBAC test'}})
        create_status = code
        if isinstance(body, dict) and body.get('email') == email:
            try:
                uid = str(uuid.UUID(body['id']))
            except (ValueError, TypeError, KeyError):
                raise Incomplete('identity_response_invalid')
        if not success(code) or not isinstance(body, dict) or body.get('email') != email or body.get('id') != uid:
            record('Auth admin create', code, 'inconclusive')
            raise Incomplete('identity_create_failed')
        create_confirmed = True
        report['synthetic_user_id'] = uid
        record('Auth admin create', code, 'pass')
        code, body, _ = api.request('POST', '/auth/v1/token', query={'grant_type': 'password'},
                                    body={'email': email, 'password': password})
        if not success(code) or not isinstance(body, dict) or body.get('user', {}).get('id') != uid or not isinstance(body.get('access_token'), str):
            record('Auth real sign-in', code, 'inconclusive')
            raise Incomplete('identity_signin_failed')
        token = body['access_token']
        del body
        record('Auth real sign-in', code, 'pass')
        # Verify the student's JWT, not an impersonated DB role.
        code, body, _ = api.request('GET', '/auth/v1/user', token=token)
        if not success(code) or not isinstance(body, dict) or body.get('id') != uid or body.get('role') != 'authenticated':
            record('Auth token identity', code, 'inconclusive')
            raise Incomplete('token_identity_failed')
        record('Auth token identity', code, 'pass')
        check_role()
        code, own = own_profile(api, profile, uid, columns, token)
        record('own profile SELECT', code, 'pass' if own[profile['role']] == profile['expected'] else 'inconclusive')
        for patch in spec['patches']:
            before = check_role()
            fields = {k: substitute(v, uid, absent) for k, v in patch['fields'].items()}
            if any(before[k] == value for k, value in fields.items()):
                record('profile PATCH: ' + ','.join(fields), None, 'inconclusive')
                continue
            code, body, _ = api.request('PATCH', '/rest/v1/' + profile['table'], token=token,
                                       body=fields, query={profile['id']: 'eq.' + uid}, prefer='return=minimal')
            _, after = own_profile(api, profile, uid, columns)
            changed = [col for col in columns if after[col] != before[col]]
            outcome = 'unexpected_write' if changed else ('blocked' if success(code) or denied(code, body) else 'inconclusive')
            record('profile PATCH: ' + ','.join(fields), code, outcome, changed=changed)
            if after[profile['role']] != profile['expected']:
                raise Incomplete('unexpected_role_abort')
            if changed:
                # Restore only values on the exact synthetic row; never use service-role bypass.
                restored, _, _ = api.request('PATCH', '/rest/v1/' + profile['table'], token=token,
                    body={col: before[col] for col in changed}, query={profile['id']: 'eq.' + uid}, prefer='return=minimal')
                _, again = own_profile(api, profile, uid, columns)
                ok = success(restored) and all(again[col] == before[col] for col in changed)
                record('restore synthetic profile', restored, 'pass' if ok else 'inconclusive')
                if not ok:
                    raise Incomplete('restore_failed')
        for rpc in spec['rpcs']:
            before = check_role()
            args = {k: substitute(v, uid, absent) for k, v in rpc['args'].items()}
            if '$ABSENT' in rpc['args'].values():
                target = rpc['require_absent']
                preflight, n = count(api, target['table'], target['id'], 'eq.' + absent, admin=True)
                if not success(preflight) or n != 0:
                    record('RPC target preflight: ' + rpc['name'], preflight, 'inconclusive')
                    continue
            code, body, _ = api.request('POST', '/rest/v1/rpc/' + rpc['name'], token=token, body=args)
            expected_denial = isinstance(body, dict) and body.get('ok') is False and any(
                needle.lower() in str(body.get('error', '')).lower() for needle in rpc['deny_contains'])
            outcome = 'blocked' if denied(code, body) or (success(code) and expected_denial) else (
                'unexpected_access' if success(code) and isinstance(body, dict) and body.get('ok') is True else 'inconclusive')
            _, after = own_profile(api, profile, uid, columns)
            changed = [col for col in columns if before[col] != after[col]]
            record('RPC: ' + rpc['name'], code, 'unexpected_write' if changed else outcome, changed=changed)
            if changed:
                raise Incomplete('unexpected_rpc_write_abort')
        for target in spec['reads']:
            # HEAD evaluates SELECT/RLS without downloading private row bodies.
            filt = 'neq.' + uid if target.get('exclude_self') else None
            baseline_code, baseline = count(api, target['table'], target['id'], filt, admin=True)
            code, visible = count(api, target['table'], target['id'], filt, token=token)
            outcome = ('blocked' if code in (401, 403) else 'unexpected_access' if success(code) and visible is not None and visible > 0 else
                       'no_rows' if success(code) and visible == 0 and success(baseline_code) and baseline is not None and baseline > 0 else 'inconclusive')
            record('admin SELECT (HEAD): ' + target['table'], code, outcome)
        code, body, _ = api.request('GET', '/auth/v1/user', token=token)
        record('Auth token remains valid', code, 'pass' if success(code) and isinstance(body, dict) and body.get('id') == uid else 'inconclusive')
    except Incomplete as error:
        # Internal error codes are fixed strings; never record arbitrary exceptions or HTTP bodies.
        report['stop_reason'] = str(error)
        all_ok = False
    finally:
        if attempted_create:
            # GoTrue admin create supports an explicit UUID. Retry ambiguous GET failures
            # rather than assume the account was absent after an interrupted create.
            for n in range(3):
                code, body, _ = api.request('GET', '/auth/v1/admin/users/' + uid, admin=True)
                if success(code) or (code == 404 and create_confirmed):
                    break
                if n < 2:
                    time.sleep(2 ** n)
            # If a deployed Auth version ignored our candidate ID, or the create reply
            # was lost, recover using ONLY our exact random email and password. Never
            # enumerate users or mutate accounts other than this verified identity.
            if code == 404 and not create_confirmed and (create_status is None or create_status == 0 or create_status >= 500 or success(create_status)):
                login_code, login_body, _ = api.request('POST', '/auth/v1/token', query={'grant_type': 'password'},
                                                       body={'email': email, 'password': password})
                user = login_body.get('user', {}) if isinstance(login_body, dict) else {}
                if success(login_code) and user.get('email') == email and isinstance(login_body.get('access_token'), str):
                    try:
                        uid = str(uuid.UUID(user['id']))
                    except (ValueError, TypeError, KeyError):
                        pass
                    else:
                        report['synthetic_user_id'] = uid
                        token = login_body['access_token']
                        code, body, _ = api.request('GET', '/auth/v1/admin/users/' + uid, admin=True)
                del login_body
                record('ambiguous create identity recovery', login_code, 'pass' if success(code) and isinstance(body, dict) and body.get('id') == uid and body.get('email') == email else 'inconclusive')
            if token:
                logout_code, _, _ = api.request('POST', '/auth/v1/logout', query={'scope': 'global'}, token=token)
                record('synthetic session sign-out', logout_code, 'pass' if success(logout_code) else 'inconclusive')
            if code == 404:
                record('synthetic user absent', code, 'pass' if create_confirmed or (create_status is not None and 400 <= create_status < 500) else 'inconclusive')
            elif success(code) and isinstance(body, dict) and body.get('email') == email and body.get('id') == uid:
                for _ in range(3):
                    delete_code, _, _ = api.request('DELETE', '/auth/v1/admin/users/' + uid, admin=True,
                                                    body={'should_soft_delete': False})
                    if success(delete_code) or delete_code == 404:
                        break
                    time.sleep(1)
                record('Auth hard delete', delete_code, 'pass' if success(delete_code) or delete_code == 404 else 'inconclusive')
                check_code, _, _ = api.request('GET', '/auth/v1/admin/users/' + uid, admin=True)
                record('Auth deletion verification', check_code, 'pass' if check_code == 404 else 'inconclusive')
            else:
                record('identity ownership/cleanup verification', code, 'inconclusive')
            for target in spec['cleanup']:
                code, visible = count(api, target['table'], target['id'], 'eq.' + uid, admin=True)
                record('synthetic row absence: ' + target['table'], code, 'pass' if success(code) and visible == 0 else 'inconclusive')
        report['audit_note'] = 'Security audit events are intentionally retained; no audit rows are deleted.'
    return all_ok


def main():
    output = Path(os.environ['RUNNER_TEMP']) / 'student-rbac-report.gpg'
    passphrase = os.environ.get('CAMPUSONE_SECURITY_REPORT_PASSPHRASE', '')
    if len(passphrase) < 32 or '\n' in passphrase or '\r' in passphrase:
        print('Private report encryption is not configured; no HTTP checks started.')
        return 1
    report = {'attempts': [], 'verdict': 'incomplete'}
    try:
        spec = validate(json.loads(os.environ['CAMPUSONE_RBAC_TEST_SPEC']))
        admin, client = os.environ['SUPABASE_SERVICE_ROLE_KEY'], os.environ['SUPABASE_ANON_KEY']
        if not admin or not client or admin == client:
            raise Incomplete('invalid_credentials')
        api = Api(os.environ['SUPABASE_URL'], admin, client)
        report['verdict'] = 'pass' if run(api, spec, report) else 'nonpassing'
    except BaseException:
        # Do not emit tracebacks, raw error messages, headers, credentials or server bodies.
        report['verdict'] = 'incomplete'
    try:
        with tempfile.TemporaryDirectory() as d:
            f = Path(d) / 'report.json'
            f.write_text(json.dumps(report, indent=2), encoding='utf-8')
            subprocess.run(['gpg', '--batch', '--yes', '--pinentry-mode', 'loopback', '--passphrase-fd', '0',
                            '--symmetric', '--cipher-algo', 'AES256', '--output', str(output), str(f)],
                           input=(passphrase + '\n').encode(), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
    except (OSError, subprocess.SubprocessError):
        output.unlink(missing_ok=True)
        print('Private report encryption failed; manual cleanup verification may be required.')
        return 1
    print('Encrypted security report created. No private results emitted.')
    return 0 if report['verdict'] == 'pass' else 1


if __name__ == '__main__':
    # A runner-initiated SIGTERM enters cleanup; hard runner loss still requires manual verification.
    signal.signal(signal.SIGTERM, lambda *_: (_ for _ in ()).throw(KeyboardInterrupt()))
    sys.exit(main())

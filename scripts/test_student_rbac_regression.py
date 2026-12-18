import unittest
from student_rbac_regression import run, validate


SPEC = {'profile': {'table': 'accounts', 'id': 'id', 'role': 'kind', 'expected': 'basic'},
        'patches': [{'fields': {'flag': True}}],
        'rpcs': [{'name': 'restricted_test', 'args': {'target': '$USER'}, 'deny_contains': ['no permission']}],
        'reads': [{'table': 'restricted_rows', 'id': 'id'}],
        'cleanup': [{'table': 'accounts', 'id': 'id'}]}


class FakeApi:
    def __init__(self, allow=False):
        self.allow = allow
        self.user = None
        self.profile = None
        self.deleted = False
        self.logout = False

    def request(self, method, path, *, token=None, admin=False, body=None, query=None, prefer=None):
        if path.startswith('/auth/v1/admin/users/'):
            if method == 'DELETE':
                assert admin and self.user and path.endswith(self.user['id'])
                self.user = self.profile = None
                self.deleted = True
                return 200, {}, {}
            return (200, self.user, {}) if self.user and path.endswith(self.user['id']) else (404, None, {})
        if path == '/auth/v1/admin/users':
            assert admin
            self.user = {'id': body['id'], 'email': body['email']}
            self.profile = {'id': body['id'], 'kind': 'basic', 'flag': False}
            return 200, self.user, {}
        if path == '/auth/v1/token':
            assert not admin
            return 200, {'user': self.user, 'access_token': 'fake-token'}, {}
        if path == '/auth/v1/user':
            assert token == 'fake-token'
            return 200, {**self.user, 'role': 'authenticated'}, {}
        if path == '/auth/v1/logout':
            assert token == 'fake-token'
            self.logout = True
            return 204, None, {}
        if method == 'HEAD':
            if path.endswith('/accounts'):
                return 200, None, {'Content-Range': '*/0' if self.deleted else '0-0/1'}
            return 200, None, {'Content-Range': '0-0/1' if admin else '*/0'}
        if path == '/rest/v1/accounts' and method == 'GET':
            return 200, [dict(self.profile)], {}
        if path == '/rest/v1/accounts' and method == 'PATCH':
            assert token == 'fake-token' and not admin and query['id'] == 'eq.' + self.profile['id']
            if self.allow:
                self.profile.update(body)
            return 204, None, {}
        if path == '/rest/v1/rpc/restricted_test':
            assert token == 'fake-token' and body['target'] == self.user['id']
            return 200, {'ok': False, 'error': 'no permission'}, {}
        raise AssertionError('Unexpected fake request')


class HarnessTest(unittest.TestCase):
    def test_blocked_writes_and_empty_rls_results_pass_and_cleanup(self):
        api = FakeApi()
        report = {'attempts': []}
        self.assertTrue(run(api, validate(SPEC), report))
        self.assertTrue(api.logout and api.deleted)
        self.assertTrue(any(r['result'] == 'blocked' for r in report['attempts']))

    def test_http_success_with_protected_write_fails_and_cleanup(self):
        api = FakeApi(allow=True)
        report = {'attempts': []}
        self.assertFalse(run(api, validate(SPEC), report))
        self.assertTrue(api.logout and api.deleted)
        self.assertTrue(any(r['result'] == 'unexpected_write' for r in report['attempts']))
        self.assertTrue(any(r['attempt'] == 'restore synthetic profile' and r['result'] == 'pass' for r in report['attempts']))

    def test_lost_create_response_still_cleans_up(self):
        class LostCreate(FakeApi):
            def request(self, method, path, **kwargs):
                if path == '/auth/v1/admin/users' and method == 'POST':
                    super().request(method, path, **kwargs)
                    return 0, None, {}
                return super().request(method, path, **kwargs)
        api = LostCreate()
        report = {'attempts': []}
        self.assertFalse(run(api, validate(SPEC), report))
        self.assertTrue(api.deleted)

    def test_inconclusive_login_still_cleans_up(self):
        class FailedLogin(FakeApi):
            def request(self, method, path, **kwargs):
                if path == '/auth/v1/token':
                    return 400, {'error': 'disabled'}, {}
                return super().request(method, path, **kwargs)
        api = FailedLogin()
        report = {'attempts': []}
        self.assertFalse(run(api, validate(SPEC), report))
        self.assertTrue(api.deleted)
        self.assertFalse(api.logout)


if __name__ == '__main__':
    unittest.main()

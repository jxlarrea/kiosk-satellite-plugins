"""Check the Community Plugins submission checks and index without the network."""
import hashlib
import io
import json
import struct
import tempfile
import unittest
from pathlib import Path
import zipfile

import community_plugins as cp

cp.RELEASE_LIST_RETRY_SECONDS = 0

REPO = 'alice/kiosk-weather'
TAG = 'v1.2.0'
SHA = 'a' * 40


def manifest(**overrides):
    data = {
        'schemaVersion': 1, 'apiVersion': 1, 'id': 'weather', 'name': 'Weather', 'version': '1.2.0',
        'entryClass': 'me.alice.weather.WeatherPlugin', 'minAndroidSdk': 26, 'capabilities': ['overlay'],
        'description': 'Shows the weather.', 'author': 'Alice', 'license': 'MIT', 'settings': [],
        'minAppVersion': '2026.10.40',
    }
    data.update(overrides)
    # None leaves the field out.
    return {k: v for k, v in data.items() if v is not None}


def jar(files=None):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w') as archive:
        for name, body in (files or {'classes.dex': b'dex\n035\0'}).items():
            archive.writestr(name, body)
    return buffer.getvalue()


def package(data=None, extra=None, code=True):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, 'w') as archive:
        archive.writestr('kiosk-satellite-plugin.json', json.dumps(data or manifest()))
        if code:
            archive.writestr('plugin.jar', jar())
        archive.writestr('LICENSE', 'MIT')
        for name, body in (extra or {}).items():
            archive.writestr(name, body)
    return buffer.getvalue()


def png(width=256, height=256):
    return b'\x89PNG\r\n\x1a\n' + b'\0\0\0\rIHDR' + struct.pack('>II', width, height) + b'\x08\x06\0\0\0' + b'\0' * 20


def asset(name, size, digest=None, uploader=cp.GITHUB_ACTIONS_BOT, downloads=0):
    return {
        'name': name, 'state': 'uploaded', 'size': size, 'digest': digest, 'download_count': downloads,
        'uploader': {'id': uploader[0], 'login': uploader[1], 'type': uploader[2]},
        'browser_download_url': f'https://github.com/{REPO}/releases/download/{TAG}/{name}',
    }


class FakeGitHub:
    def __init__(self, data=None, zip_bytes=None, owner='alice', owner_type='User', members=()):
        self.manifest = data or manifest()
        self.zip = zip_bytes or package(self.manifest)
        self.members = set(members)
        self.tag_revision = SHA
        self.downloaded = []
        # How many release list requests answer with an empty page first, as GitHub sometimes does.
        self.empty_release_lists = 0
        digest = hashlib.sha256(self.zip).hexdigest()
        name = f'{self.manifest["id"]}-{self.manifest["version"]}.zip'
        self.repo = {
            'full_name': 'Alice/kiosk-weather', 'private': False, 'visibility': 'public', 'archived': False,
            'license': {'spdx_id': 'MIT'}, 'stargazers_count': 9,
            'owner': {'login': owner, 'type': owner_type, 'avatar_url': 'https://avatars.example/a'},
        }
        self.release = {
            'draft': False, 'prerelease': False, 'tag_name': TAG, 'published_at': '2026-10-01T00:00:00Z',
            'assets': [
                asset('kiosk-satellite-plugin.json', 100),
                asset(name, len(self.zip), f'sha256:{digest}', downloads=30),
                asset(f'{name}.sha256', 80),
            ],
        }
        self.files = {
            f'https://github.com/{REPO}/releases/download/{TAG}/kiosk-satellite-plugin.json': json.dumps(self.manifest).encode(),
            f'https://github.com/{REPO}/releases/download/{TAG}/{name}': self.zip,
            f'https://github.com/{REPO}/releases/download/{TAG}/{name}.sha256': f'{digest}  {name}\n'.encode(),
            f'https://raw.githubusercontent.com/Alice/kiosk-weather/{SHA}/README.md': b'# Weather',
        }

    def api(self, path, limit=0, accept=None):
        if path == f'/repos/{REPO}':
            return self.repo
        if path == f'/repos/{REPO}/releases/latest':
            return self.release
        if path.startswith(f'/repos/{REPO}/releases?'):
            if self.empty_release_lists:
                self.empty_release_lists -= 1
                return []
            older = {'assets': [{'name': 'weather-1.1.0.zip', 'download_count': 12}, {'name': 'weather-1.1.0.zip.sha256', 'download_count': 99}]}
            return [self.release, older]
        if path == f'/repos/{REPO}/commits/refs/tags/{TAG}':
            return self.tag_revision.encode()
        for version in ('2026.10.40', '2026.12.20', '2026.12.28', '2027.1.1'):
            if path == f'/repos/{cp.APP_REPOSITORY}/releases/tags/{version}':
                return {'draft': False, 'prerelease': False, 'tag_name': version}
        raise LookupError(path)

    def get(self, url, limit, accept=None):
        self.downloaded.append(url)
        if url not in self.files:
            raise LookupError(url)
        return self.files[url]

    def is_public_member(self, org, user):
        return user in self.members


class RepositoryTest(unittest.TestCase):
    def test_accepts_the_urls_ks_accepts(self):
        for text in ['https://github.com/Alice/Kiosk-Weather', 'https://github.com/alice/kiosk-weather/',
                     'https://github.com/alice/kiosk-weather.git', 'alice/kiosk-weather']:
            self.assertEqual(cp.parse_repository(text), REPO)

    def test_rejects_paths_queries_and_other_hosts(self):
        for text in ['https://gitlab.com/alice/x', 'http://github.com/alice/x', 'https://github.com/alice/x/tree/main',
                     'https://github.com/alice/x?tab=readme', 'https://github.com/alice', 'https://github.com/alice/..', '']:
            with self.subTest(text=text), self.assertRaises(ValueError):
                cp.parse_repository(text)


class ManifestTest(unittest.TestCase):
    def test_valid_manifest(self):
        cp.validate_manifest(manifest())
        cp.validate_manifest(manifest(capabilities=['camera', 'barcode', 'microphone', 'ma', 'player']))
        cp.validate_manifest(manifest(capabilities=['screensaver', 'screensaver.mode']))
        cp.validate_manifest(manifest(capabilities=['host.read', 'vision.match', 'voice.match']))
        cp.validate_manifest(manifest(capabilities=['entities', 'device.owner']))
        cp.validate_manifest(manifest(settings=[{'key': 'tap', 'title': 'Tap', 'type': 'action', 'default': {}}]))

    def test_rules_from_the_app(self):
        for change in [
            {'schemaVersion': True}, {'apiVersion': 2}, {'id': 'Weather'}, {'version': '1.2'}, {'entryClass': 'Plugin'},
            {'minAndroidSdk': 23}, {'capabilities': ['bluetooth']}, {'capabilities': ['noise']}, {'capabilities': ['vision.match']},
            {'capabilities': ['voice.match']}, {'capabilities': ['host.read', 'face.recognition']},
            {'capabilities': ['voice.skin', 'overlay']}, {'author': ' '}, {'headless': 'yes'},
            {'voiceSkinThumbnail': 'thumb.png'}, {'settings': [{'key': 'a', 'title': 'A', 'type': 'secret', 'default': 'x'}]},
            {'settings': [{'key': 'a', 'title': 'A', 'type': 'action', 'default': {'type': 'refresh'}}]},
            {'settings': [{'key': 'a', 'title': 'A', 'type': 'string'}, {'key': 'a', 'title': 'B', 'type': 'string'}]},
            {'commands': [{'id': 'Run', 'title': 'Run'}]}, {'buttons': [{'id': 'test', 'title': 'Test'}]},
            {'minAppVersion': '2026.10'}, {'minAppVersion': '2026.09.1'}, {'minAppVersion': 'v2026.10.40'},
            {'minAppVersion': '2026.10.40-beta'}, {'minAppVersion': 2026},
        ]:
            with self.subTest(change=change), self.assertRaises(ValueError):
                cp.validate_manifest(manifest(**change))


def dashboard_manifest(**overrides):
    """A plugin without code that brings a skin, a card and a dashboard template."""
    data = manifest(entryClass=None, capabilities=['dashboard.skin', 'dashboard.card', 'dashboard.template'],
                    dashboard={
                        'skins': [{'key': 'neon', 'name': 'Neon', 'skin': 'skins/neon.json', 'fonts': ['fonts/Oswald.ttf']}],
                        'cards': [{
                            'key': 'ring', 'name': 'Ring', 'description': 'A ring.', 'icon': 'mdi:fan',
                            'group': 'controls', 'template': 'cards/ring.json', 'size': {'columns': 4, 'rows': 3},
                            'settings': [
                                {'key': 'entity', 'type': 'entity', 'name': 'Entity', 'domains': ['fan', 'light']},
                                {'key': 'speed', 'type': 'number', 'name': 'Speed', 'min': 30, 'max': 720,
                                 'step': 30, 'default': 240},
                                {'key': 'look', 'type': 'select', 'name': 'Look',
                                 'options': [{'value': 'ring', 'label': 'Ring'}]},
                                {'key': 'spin', 'type': 'switch', 'name': 'Spin', 'default': True},
                            ],
                        }],
                        'templates': [{'key': 'panel', 'name': 'Panel', 'description': 'Lights and climate.',
                                       'template': 'templates/panel.json', 'preview': 'templates/panel.webp',
                                       'skin': 'neon'}],
                    })
    data.update(overrides)
    return data


def dashboard_files(skin=None):
    return {
        'assets/skins/neon.json': json.dumps(skin if skin is not None else {'cards': {'tile': 'cards/tile.json'}}),
        'assets/fonts/Oswald.ttf': b'\0\1\0\0',
        'assets/cards/tile.json': '{"type": "box"}',
        'assets/cards/ring.json': '{"type": "vector", "ops": []}',
        'assets/templates/panel.json': '{"slots": {}, "views": []}',
        'assets/templates/panel.webp': b'RIFF',
    }


class DashboardTest(unittest.TestCase):
    def test_a_plugin_without_code_brings_dashboard_files(self):
        cp.validate_manifest(dashboard_manifest())
        cp.validate_package(package(dashboard_manifest(), dashboard_files(), code=False), dashboard_manifest())
        # A plugin with code can bring them too.
        coded = dashboard_manifest(entryClass='me.alice.Dash', capabilities=['overlay', 'dashboard.skin',
                                                                             'dashboard.card', 'dashboard.template'])
        cp.validate_manifest(coded)
        cp.validate_package(package(coded, dashboard_files()), coded)

    def test_manifest_rules_from_the_app(self):
        base = dashboard_manifest()
        def changed(edit):
            data = json.loads(json.dumps(base))
            edit(data)
            return data
        cases = [
            changed(lambda d: d['capabilities'].append('overlay')),
            changed(lambda d: d.update(commands=[{'id': 'run', 'title': 'Run'}])),
            changed(lambda d: d['capabilities'].remove('dashboard.skin')),
            changed(lambda d: d['dashboard'].update(skins=[])),
            changed(lambda d: d['dashboard'].update(extra=[])),
            changed(lambda d: d['dashboard']['skins'][0].update(key='Bad Key')),
            changed(lambda d: d['dashboard']['skins'][0].update(fonts=['fonts/x.woff'])),
            changed(lambda d: d['dashboard']['cards'][0].update(template='cards/ring.js')),
            changed(lambda d: d['dashboard']['cards'][0].update(icon='fan')),
            changed(lambda d: d['dashboard']['cards'][0].update(group='plugins')),
            changed(lambda d: d['dashboard']['cards'][0].update(size={'columns': 13})),
            changed(lambda d: d['dashboard']['cards'][0].update(size={'columns': 'auto'})),
            changed(lambda d: d['dashboard']['cards'][0].update(size={'rows': 'fit'})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append(
                {'key': 'visibility', 'type': 'text', 'name': 'V'})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append(
                {'key': 'speed', 'type': 'text', 'name': 'Again'})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append({'key': 'a', 'type': 'script', 'name': 'A'})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append({'key': 'a', 'type': 'select', 'name': 'A'})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append(
                {'key': 'a', 'type': 'text', 'name': 'A', 'min': 1})),
            changed(lambda d: d['dashboard']['cards'][0]['settings'].append(
                {'key': 'a', 'type': 'switch', 'name': 'A', 'default': 'yes'})),
            changed(lambda d: d['dashboard']['templates'][0].update(skin='paper')),
            changed(lambda d: d['dashboard']['templates'][0].update(preview='templates/panel.gif')),
            changed(lambda d: d['dashboard'].update(cards=[d['dashboard']['cards'][0]] * 2)),
        ]
        for data in cases:
            with self.subTest(data=data), self.assertRaises(ValueError):
                cp.validate_manifest(data)

    def test_package_rules_from_the_app(self):
        data = dashboard_manifest()
        missing = dashboard_files()
        del missing['assets/templates/panel.webp']
        cases = [
            # No code, no plugin.jar.
            package(data, dashboard_files()),
            package(data, missing, code=False),
            package(data, {**dashboard_files(), 'assets/cards/ring.json': '[]'}, code=False),
            package(data, dashboard_files(skin={'cards': {'Tile': 'cards/tile.json'}}), code=False),
            package(data, dashboard_files(skin={'cards': {'tile': 'cards/missing.json'}}), code=False),
            package(data, {**dashboard_files(), 'assets/skins/neon.json': 'not json'}, code=False),
        ]
        for case in cases:
            with self.assertRaises(ValueError):
                cp.validate_package(case, data)


class PackageTest(unittest.TestCase):
    def test_valid_package(self):
        cp.validate_package(package(extra={'assets/icon.png': b'png'}), manifest())

    def test_rejects_what_ks_rejects(self):
        cases = [
            package(extra={'classes.dex': b'dex\n'}),
            package(extra={'assets/../x': b'x'}),
            package(extra={'native/arm64-v8a/libx.so': b'\x7fELF' + b'\0' * 16}),
            package(manifest(version='9.9.9')),
        ]
        for data in cases:
            with self.assertRaises(ValueError):
                cp.validate_package(data, manifest())
        broken = io.BytesIO()
        with zipfile.ZipFile(broken, 'w') as archive:
            archive.writestr('kiosk-satellite-plugin.json', json.dumps(manifest()))
            archive.writestr('plugin.jar', jar({'Main.class': b'cafe'}))
            archive.writestr('LICENSE', 'MIT')
        with self.assertRaises(ValueError):
            cp.validate_package(broken.getvalue(), manifest())


class IconTest(unittest.TestCase):
    def test_the_icon_is_a_256_png_in_the_package(self):
        data = manifest(icon='icon.png')
        self.assertEqual(cp.validate_package(package(data, {'assets/icon.png': png()}), data), png())
        self.assertIsNone(cp.validate_package(package(), manifest()))
        for extra in [{}, {'assets/icon.png': png(512, 512)}, {'assets/icon.png': b'GIF89a' + b'\0' * 30}]:
            with self.assertRaises(ValueError):
                cp.validate_package(package(data, extra), data)
        for bad in ['../icon.png', 'icon.webp', 7]:
            with self.assertRaises(ValueError):
                cp.validate_manifest(manifest(icon=bad))

    def test_the_index_publishes_icons_by_content(self):
        entries = [{'repository': 'alice/kiosk-weather', 'id': 'weather'}]
        data = manifest(icon='icon.png')
        with tempfile.TemporaryDirectory() as folder:
            icons = Path(folder)
            (icons / 'gone-000000000000.png').write_bytes(b'old')
            first = cp.build_index(FakeGitHub(data, package(data, {'assets/icon.png': png()})), entries, icons=icons,
                                   icon_base='https://example.test/icons/')
            url = first['plugins'][0]['icon']
            self.assertRegex(url, r'^https://example.test/icons/weather-[0-9a-f]{12}\.png$')
            self.assertEqual([f.name for f in icons.iterdir()], [url.rsplit('/', 1)[1]])
            # An unchanged release keeps its icon without downloading the package again.
            again = cp.build_index(FakeGitHub(data, package(data, {'assets/icon.png': png()})), entries, previous=first,
                                   icons=icons, icon_base='https://example.test/icons/')
            self.assertEqual(again['plugins'][0]['icon'], url)
            self.assertNotIn('iconBytes', json.dumps(again))
            self.assertIsNone(cp.build_index(FakeGitHub(), entries, icons=icons)['plugins'][0]['icon'])
            self.assertEqual(list(icons.iterdir()), [])


class SubmissionTest(unittest.TestCase):
    def test_a_good_submission_passes_every_step(self):
        results, facts = cp.check_submission(FakeGitHub(), f'https://github.com/{REPO}', 'Alice', 'jxlarrea', [])
        self.assertTrue(all(error is None for error in results.values()), results)
        self.assertEqual(facts['repository'], 'https://github.com/Alice/kiosk-weather')
        self.assertEqual(facts['readmeBaseUrl'], f'https://raw.githubusercontent.com/Alice/kiosk-weather/{SHA}/')
        self.assertIn('passed every check', cp.submission_report(results, facts))

    def test_a_sha256_repository_names_its_tag_by_64_characters(self):
        github = FakeGitHub()
        github.tag_revision = 'b' * 64
        github.files[f'https://raw.githubusercontent.com/Alice/kiosk-weather/{"b" * 64}/README.md'] = b'# Weather'
        results, facts = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertTrue(all(error is None for error in results.values()), results)
        self.assertEqual(facts['readmeBaseUrl'], f'https://raw.githubusercontent.com/Alice/kiosk-weather/{"b" * 64}/')
        for revision in ['b' * 63, 'b' * 41, 'B' * 64, 'v1.2.0']:
            github.tag_revision = revision
            self.assertIn('release tag revision', cp.check_submission(github, REPO, 'alice', 'x', [])[0]['readme'])

    def test_someone_else_cannot_submit_the_repository(self):
        results, _ = cp.check_submission(FakeGitHub(), REPO, 'mallory', 'jxlarrea', [])
        self.assertIn('does not own', results['owner'])
        results, _ = cp.check_submission(FakeGitHub(), REPO, 'jxlarrea', 'jxlarrea', [])
        self.assertIsNone(results['owner'])
        github = FakeGitHub(owner='weather-org', owner_type='Organization', members={'bob'})
        self.assertIsNone(cp.check_submission(github, REPO, 'bob', 'jxlarrea', [])[0]['owner'])

    def test_the_id_and_repository_stay_unique(self):
        listed = [{'repository': 'Alice/kiosk-weather', 'id': 'other'}]
        self.assertIn('already listed', cp.check_submission(FakeGitHub(), REPO, 'alice', 'x', listed)[0]['directory'])
        taken = [{'repository': 'bob/weather', 'id': 'weather'}]
        self.assertIn('bob/weather', cp.check_submission(FakeGitHub(), REPO, 'alice', 'x', taken)[0]['directory'])

    def test_manual_uploads_stop_the_check(self):
        github = FakeGitHub()
        github.release['assets'][0] = asset('kiosk-satellite-plugin.json', 100, uploader=(1, 'alice', 'User'))
        results, facts = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertIn('GitHub Actions', results['release'])
        self.assertEqual(results['package'], 'Not checked')
        self.assertIsNone(facts)
        self.assertIn('edit this issue', cp.submission_report(results, facts))

    def test_a_tampered_package_fails(self):
        github = FakeGitHub()
        name = 'weather-1.2.0.zip'
        github.files[f'https://github.com/{REPO}/releases/download/{TAG}/{name}'] = package(manifest(name='Other'))
        self.assertIn('checksum', cp.check_submission(github, REPO, 'alice', 'x', [])[0]['package'])

    def test_a_plugin_without_code_names_the_release_that_installs_it(self):
        data = dashboard_manifest()
        github = FakeGitHub(data, package(data, dashboard_files(), code=False))
        results, facts = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertIn(cp.DASHBOARD_APP_VERSION, results['appVersion'])
        self.assertTrue(all(error is None for step, error in results.items() if step != 'appVersion'), results)
        self.assertTrue(facts['noCode'])

    def test_a_match_capability_names_the_release_that_takes_it(self):
        # The manifest names 2026.10.40, which refuses both capabilities.
        release = cp.CAPABILITY_APP_VERSIONS['vision.match']
        for capabilities, why in ((['host.read', 'vision.match'], 'The vision.match capability needs'),
                                  (['host.read', 'voice.match'], 'The voice.match capability needs'),
                                  (['host.read', 'voice.match', 'vision.match'],
                                   'The vision.match and voice.match capabilities need')):
            data = manifest(capabilities=capabilities)
            results, facts = cp.check_submission(FakeGitHub(data, package(data)), REPO, 'alice', 'x', [])
            self.assertEqual(results['appVersion'], f'{why} Kiosk Satellite {release} or later. '
                                                    f'Set minAppVersion to {release} or a newer release')
            self.assertTrue(all(error is None for step, error in results.items() if step != 'appVersion'), results)
            self.assertEqual((facts['minAppVersion'], facts['declaredMinAppVersion']), (release, '2026.10.40'))
        # A manifest that names the release passes, and so does a plugin with neither capability.
        data = manifest(capabilities=['host.read', 'vision.match', 'voice.match'], minAppVersion=release)
        results, facts = cp.check_submission(FakeGitHub(data, package(data)), REPO, 'alice', 'x', [])
        self.assertTrue(all(error is None for error in results.values()), results)
        self.assertEqual(facts['minAppVersion'], release)
        self.assertIsNone(cp.oldest_app_version(manifest(capabilities=['overlay', 'host.read'])))
        # A card extra with a match capability names the newer of the two releases.
        both = dashboard_manifest()
        both['dashboard']['cards'][0]['size'] = {'columns': 12, 'rows': 'auto'}
        both['capabilities'] = both['capabilities'] + ['host.read', 'vision.match']
        self.assertEqual(cp.app_version_need(both), (release, 'The vision.match capability needs'))
        mic_release = cp.CAPABILITY_APP_VERSIONS['microphone']
        mic = manifest(capabilities=['microphone'])
        results, facts = cp.check_submission(FakeGitHub(mic, package(mic)), REPO, 'alice', 'x', [])
        self.assertEqual(results['appVersion'], f'The microphone capability needs Kiosk Satellite {mic_release} or later. '
                                                f'Set minAppVersion to {mic_release} or a newer release')
        self.assertEqual(facts['minAppVersion'], mic_release)
        speak_release = cp.CAPABILITY_APP_VERSIONS['voice.speak']
        speak = manifest(capabilities=['voice.speak'])
        results, facts = cp.check_submission(FakeGitHub(speak, package(speak)), REPO, 'alice', 'x', [])
        self.assertEqual(results['appVersion'], f'The voice.speak capability needs Kiosk Satellite {speak_release} or later. '
                                                f'Set minAppVersion to {speak_release} or a newer release')
        self.assertEqual(facts['minAppVersion'], speak_release)
        audio = manifest(capabilities=['playback.audio', 'visualizer'])
        results, facts = cp.check_submission(FakeGitHub(audio, package(audio)), REPO, 'alice', 'x', [])
        self.assertEqual(results['appVersion'], 'The playback.audio and visualizer capabilities need Kiosk Satellite '
                                                '2026.12.45 or later. Set minAppVersion to 2026.12.45 or a newer release')
        self.assertEqual(facts['minAppVersion'], '2026.12.45')
        system_release = cp.CAPABILITY_APP_VERSIONS['overlay.system']
        system = manifest(capabilities=['overlay', 'overlay.system'])
        results, facts = cp.check_submission(FakeGitHub(system, package(system)), REPO, 'alice', 'x', [])
        self.assertEqual(results['appVersion'], f'The overlay.system capability needs Kiosk Satellite {system_release} or later. '
                                                f'Set minAppVersion to {system_release} or a newer release')
        self.assertEqual(facts['minAppVersion'], system_release)
        # The next month's first release is newer, so a manifest that names it passes.
        system = manifest(capabilities=['overlay.system'], minAppVersion='2027.1.1')
        results, facts = cp.check_submission(FakeGitHub(system, package(system)), REPO, 'alice', 'x', [])
        self.assertTrue(all(error is None for error in results.values()), results)
        self.assertEqual((facts['capabilities'], facts['minAppVersion']), (['overlay.system'], '2027.1.1'))

    def test_a_card_sized_to_its_content_names_the_release_that_takes_it(self):
        # The manifest names 2026.10.40, which refuses the card's size.
        data = dashboard_manifest()
        data['dashboard']['cards'][0]['size'] = {'columns': 12, 'rows': 'auto'}
        cp.validate_manifest(data)
        self.assertEqual(cp.card_extra(data), 'rows set to auto')
        self.assertEqual(cp.app_version_for_index(data), cp.CARD_EXTRAS_APP_VERSION)
        github = FakeGitHub(data, package(data, dashboard_files(), code=False))
        results, _ = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertIn('rows set to auto', results['appVersion'])
        self.assertIn(cp.CARD_EXTRAS_APP_VERSION, results['appVersion'])
        # Fixed rows keep the release dashboard cards came with.
        fixed = dashboard_manifest()
        self.assertIsNone(cp.card_extra(fixed))
        self.assertEqual(cp.app_version_for_index(fixed), cp.DASHBOARD_APP_VERSION)
        self.assertNotIn('appVersionNeed', cp.build_index(github, [{'repository': REPO, 'id': 'weather', 'added': '2026-10-01'}])['plugins'][0])

    def test_a_card_groups_its_settings(self):
        def grouped(group):
            data = dashboard_manifest()
            data['dashboard']['cards'][0]['settings'][0]['group'] = group
            return data
        good = grouped('Data source')
        cp.validate_manifest(good)
        self.assertEqual(cp.app_version_for_index(good), cp.CARD_GROUPS_APP_VERSION)
        github = FakeGitHub(good, package(good, dashboard_files(), code=False))
        results, _ = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertIn('settings in groups', results['appVersion'])
        self.assertIn(cp.CARD_GROUPS_APP_VERSION, results['appVersion'])
        self.assertFalse(cp.groups_card_settings(dashboard_manifest()))
        for bad in ('', ' ', 'x' * 41, 3, None):
            with self.assertRaises(ValueError, msg=bad):
                cp.validate_manifest(grouped(bad))

    def test_a_nested_list_in_a_subtitle_needs_its_release(self):
        def cameras(subtitle):
            return manifest(settings=[{
                'key': 'cameras', 'type': 'list', 'title': 'Cameras', 'default': [],
                'row': {'title': 'name', 'subtitle': subtitle},
                'fields': [
                    {'key': 'name', 'type': 'string', 'title': 'Name'},
                    {'key': 'objects', 'type': 'list', 'title': 'Objects',
                     'fields': [{'key': 'object', 'type': 'string', 'title': 'Object'}]},
                ]}])
        for subtitle in ('objects', ['name', 'objects']):
            good = cameras(subtitle)
            cp.validate_manifest(good)
            self.assertEqual(cp.app_version_for_index(good), cp.NESTED_SUBTITLE_APP_VERSION)
            self.assertIn('nested list', cp.app_version_need(good)[1])
        self.assertFalse(cp.nested_list_subtitle(cameras('name')))
        self.assertFalse(cp.nested_list_subtitle(manifest()))

    def test_a_card_keeps_rows_and_brings_a_popup(self):
        def doors(**more):
            return {'key': 'doors', 'type': 'list', 'name': 'Doors', 'addTitle': 'Add door', 'maxItems': 24,
                    'row': {'title': 'label', 'subtitle': ['contact', 'lock']},
                    'fields': [
                        {'key': 'label', 'title': 'Name', 'type': 'string', 'required': True},
                        {'key': 'contact', 'title': 'Sensor', 'type': 'entity', 'domains': ['binary_sensor']},
                        {'key': 'lock', 'title': 'Lock', 'type': 'entity', 'domains': ['lock']},
                    ], **more}
        def with_list(setting):
            data = dashboard_manifest()
            data['dashboard']['cards'][0]['settings'] = [setting]
            return data
        good = with_list(doors())
        cp.validate_manifest(good)
        self.assertEqual(cp.card_extra(good), 'a list setting')
        self.assertEqual(cp.app_version_for_index(good), cp.CARD_EXTRAS_APP_VERSION)
        extra = {'key': 'x', 'title': 'X'}
        for bad in (doors(fields=[]), doors(default=[]), doors(maxItems=33), doors(row={'title': 'missing'}),
                    doors(fields=[{**extra, 'type': 'action'}]), doors(fields=[{**extra, 'type': 'list'}]),
                    doors(fields=[{**extra, 'type': 'string', 'choices': 'plugin'}]),
                    doors(fields=[{**extra, 'type': 'string', 'domains': ['lock']}]),
                    {'key': 'a', 'type': 'text', 'name': 'A', 'fields': []}):
            with self.assertRaises(ValueError, msg=bad):
                cp.validate_manifest(with_list(bad))
        # A popup of the card's own: a second template the package carries.
        def with_popup(popup):
            data = dashboard_manifest()
            data['dashboard']['cards'][0]['popup'] = popup
            return data
        popped = with_popup({'template': 'cards/ring-details.json', 'name': 'Ring', 'icon': 'mdi:fan'})
        cp.validate_manifest(popped)
        self.assertEqual(cp.card_extra(popped), 'a popup')
        files = dashboard_files()
        with self.assertRaises(ValueError):
            cp.validate_package(package(popped, files, code=False), popped)
        cp.validate_package(package(popped, {**files, 'assets/cards/ring-details.json': '{"type": "text"}'}, code=False),
                            popped)
        for bad in ('cards/ring-details.json', {'name': 'Ring'}, {'template': 'cards/ring.js'},
                    {'template': 'cards/ring-details.json', 'icon': 'fan'},
                    {'template': 'cards/ring-details.json', 'rows': 3}):
            with self.assertRaises(ValueError, msg=bad):
                cp.validate_manifest(with_popup(bad))

    def test_entity_settings_name_the_domains_their_picker_offers(self):
        def with_setting(**more):
            return manifest(settings=[{'key': 'door', 'title': 'Door', 'type': 'entity', 'default': '', **more}])
        cp.validate_manifest(with_setting(domains=['binary_sensor', 'lock']))
        cp.validate_manifest(manifest(settings=[{
            'key': 'doors', 'title': 'Doors', 'type': 'list', 'default': [],
            'fields': [{'key': 'lock', 'title': 'Lock', 'type': 'entity', 'domains': ['lock']}]}]))
        for bad in (with_setting(domains='lock'), with_setting(domains=[]), with_setting(domains=['Lock']),
                    with_setting(domains=['lock'] * 9), with_setting(type='string', domains=['lock']),
                    manifest(settings=[{'key': 'doors', 'title': 'Doors', 'type': 'list', 'default': [],
                                        'fields': [{'key': 'name', 'title': 'Name', 'type': 'string',
                                                    'domains': ['lock']}]}])):
            with self.assertRaises(ValueError):
                cp.validate_manifest(bad)

    def test_a_submission_names_a_published_kiosk_satellite_release(self):
        results, _ = cp.check_submission(FakeGitHub(manifest(minAppVersion=None)), REPO, 'alice', 'x', [])
        self.assertIn('Add minAppVersion', results['appVersion'])
        self.assertTrue(all(error is None for step, error in results.items() if step != 'appVersion'), results)
        results, _ = cp.check_submission(FakeGitHub(manifest(minAppVersion='2026.10.99')), REPO, 'alice', 'x', [])
        self.assertEqual(results['appVersion'], 'Kiosk Satellite 2026.10.99 is not a published release')
        github = FakeGitHub(manifest(minAppVersion='Weather'))
        results, _ = cp.check_submission(github, REPO, 'alice', 'x', [])
        self.assertIn('Invalid minAppVersion', results['manifest'])
        self.assertEqual(results['appVersion'], 'Not checked')

    def test_reads_the_issue_form(self):
        body = '### Repository\n\nhttps://github.com/alice/kiosk-weather\n\n### Anything else\n\n_No response_\n'
        self.assertEqual(cp.form_field(body, 'Repository'), 'https://github.com/alice/kiosk-weather')
        self.assertEqual(cp.form_field(body, 'Anything else'), '')


class RemovalTest(unittest.TestCase):
    def test_the_owner_can_ask_for_removal(self):
        listed = [{'repository': 'Alice/kiosk-weather', 'id': 'weather'}]
        report, repository = cp.check_removal(FakeGitHub(), REPO, 'alice', 'jxlarrea', listed)
        self.assertEqual(repository, 'Alice/kiosk-weather')
        self.assertIn('Requested by the repository owner', report)
        report, _ = cp.check_removal(FakeGitHub(), REPO, 'mallory', 'jxlarrea', listed)
        self.assertIn('A maintainer decides', report)
        self.assertIsNone(cp.check_removal(FakeGitHub(), REPO, 'alice', 'jxlarrea', [])[1])


class IndexTest(unittest.TestCase):
    entries = [{'repository': 'alice/kiosk-weather', 'id': 'weather', 'added': '2026-10-02'}]

    def test_entries_carry_stats(self):
        index = cp.build_index(FakeGitHub(), self.entries, installs={'weather': 41})
        plugin = index['plugins'][0]
        self.assertEqual((plugin['status'], plugin['stars'], plugin['downloads'], plugin['installs']), ('ok', 9, 42, 41))
        self.assertEqual(plugin['added'], '2026-10-02')

    def test_listed_plugins_may_go_without_a_minimum_app_version(self):
        self.assertEqual(cp.build_index(FakeGitHub(), self.entries)['plugins'][0]['minAppVersion'], '2026.10.40')
        plugin = cp.build_index(FakeGitHub(manifest(minAppVersion=None)), self.entries)['plugins'][0]
        self.assertEqual((plugin['status'], plugin['minAppVersion']), ('ok', None))

    def test_older_apps_are_never_offered_a_plugin_they_refuse(self):
        data = dashboard_manifest()
        github = FakeGitHub(data, package(data, dashboard_files(), code=False))
        plugin = cp.build_index(github, self.entries)['plugins'][0]
        # The manifest names 2026.10.40, which refuses plugins without code.
        self.assertEqual((plugin['status'], plugin['minAppVersion'], plugin['noCode']),
                         ('ok', cp.DASHBOARD_APP_VERSION, True))
        self.assertNotIn('declaredMinAppVersion', plugin)
        coded = cp.build_index(FakeGitHub(), self.entries)['plugins'][0]
        self.assertEqual((coded['minAppVersion'], coded['noCode']), ('2026.10.40', False))
        # A listed plugin that declares a match capability is raised the same way.
        data = manifest(capabilities=['host.read', 'voice.match'])
        matched = cp.build_index(FakeGitHub(data, package(data)), self.entries)['plugins'][0]
        self.assertEqual((matched['status'], matched['minAppVersion']), ('ok', cp.CAPABILITY_APP_VERSIONS['voice.match']))
        self.assertNotIn('appVersionNeed', matched)

    def test_small_install_counts_stay_hidden(self):
        self.assertIsNone(cp.build_index(FakeGitHub(), self.entries, installs={'weather': 4})['plugins'][0]['installs'])

    def test_an_unchanged_release_skips_the_package_download(self):
        first = cp.build_index(FakeGitHub(), self.entries)
        github = FakeGitHub()
        cp.build_index(github, self.entries, previous=first)
        self.assertFalse(any(url.endswith('.zip') for url in github.downloaded))

    def test_an_empty_release_list_is_asked_again(self):
        github = FakeGitHub()
        github.empty_release_lists = 2
        self.assertEqual(cp.build_index(github, self.entries)['plugins'][0]['downloads'], 42)

    def test_downloads_never_drop_below_the_last_refresh(self):
        first = cp.build_index(FakeGitHub(), self.entries)
        first['plugins'][0]['downloads'] = 50
        github = FakeGitHub()
        github.empty_release_lists = cp.RELEASE_LIST_ATTEMPTS
        self.assertEqual(cp.build_index(github, self.entries, previous=first)['plugins'][0]['downloads'], 50)
        # A lower count from GitHub keeps the higher one too.
        self.assertEqual(cp.build_index(FakeGitHub(), self.entries, previous=first)['plugins'][0]['downloads'], 50)

    def test_a_broken_plugin_keeps_its_last_listing(self):
        first = cp.build_index(FakeGitHub(), self.entries)
        github = FakeGitHub()
        github.repo['archived'] = True
        plugin = cp.build_index(github, self.entries, previous=first)['plugins'][0]
        self.assertEqual((plugin['status'], plugin['name']), ('broken', 'Weather'))
        self.assertIn('archived', plugin['problem'])

    def test_a_changed_id_breaks_the_entry(self):
        github = FakeGitHub(manifest(id='weather-two'))
        plugin = cp.build_index(github, self.entries)['plugins'][0]
        self.assertEqual(plugin['status'], 'broken')
        self.assertEqual(plugin['id'], 'weather')


class TokenTest(unittest.TestCase):
    def test_the_token_only_goes_to_the_api(self):
        sent = []

        class Opener:
            def open(self, request, timeout):
                sent.append((request.full_url, request.get_header('Authorization'), request.unredirected_hdrs))

                class Response(io.BytesIO):
                    def __enter__(self):
                        return self

                    def __exit__(self, *args):
                        return False
                return Response(b'{}')

        github = cp.GitHub('secret', Opener())
        github.api('/repos/a/b')
        github.get('https://raw.githubusercontent.com/a/b/c/README.md', 10)
        self.assertEqual(sent[0][2].get('Authorization'), 'Bearer secret')
        self.assertNotIn('Authorization', sent[1][2])
        with self.assertRaises(ValueError):
            github.get('https://example.com/x', 10)


class ViewManifestTest(unittest.TestCase):
    def test_coded_and_codeless_view_plugins_validate(self):
        coded = manifest(
            minAppVersion=cp.CAPABILITY_APP_VERSIONS['view'],
            capabilities=['view'],
            views=[
                {
                    'key': 'board',
                    'title': 'Board',
                    'icon': 'mdi:view-dashboard-outline',
                    'layout': 'standard',
                    'tabs': [{'id': 'main', 'label': 'Main', 'icon': 'mdi:home'}],
                    'actions': [{'id': 'add', 'label': 'Add', 'icon': 'mdi:plus', 'primary': True}],
                },
                {
                    'key': 'pulse',
                    'title': 'Pulse',
                    'layout': 'full_bleed',
                    'template': 'views/pulse.json',
                },
            ],
        )
        cp.validate_manifest(coded)
        cp.validate_package(package(coded, {'assets/views/pulse.json': '{"type": "box"}'}), coded)

        codeless = {
            'schemaVersion': 1,
            'id': 'pulse-views',
            'name': 'Pulse Views',
            'version': '1.0.0',
            'apiVersion': 1,
            'minAndroidSdk': 24,
            'minAppVersion': cp.CAPABILITY_APP_VERSIONS['view'],
            'description': 'Template-only views',
            'author': 'Alice',
            'license': 'MIT',
            'capabilities': ['view'],
            'settings': [],
            'views': [{'key': 'pulse', 'title': 'Pulse', 'template': 'views/pulse.json'}],
        }
        cp.validate_manifest(codeless)
        cp.validate_package(package(codeless, {'assets/views/pulse.json': '{"type": "box"}'}, code=False), codeless)

    def test_rejects_invalid_view_declarations(self):
        with self.assertRaisesRegex(ValueError, 'view capability'):
            cp.validate_manifest(manifest(views=[{'key': 'board', 'title': 'Board'}]))
        codeless_no_tpl = {
            'schemaVersion': 1,
            'id': 'bad-views',
            'name': 'Bad Views',
            'version': '1.0.0',
            'apiVersion': 1,
            'minAndroidSdk': 24,
            'minAppVersion': cp.CAPABILITY_APP_VERSIONS['view'],
            'description': 'Missing template on codeless view',
            'author': 'Alice',
            'license': 'MIT',
            'capabilities': ['view'],
            'settings': [],
            'views': [{'key': 'board', 'title': 'Board'}],
        }
        with self.assertRaisesRegex(ValueError, 'without code needs a template'):
            cp.validate_manifest(codeless_no_tpl)
        coded_tpl = manifest(
            minAppVersion=cp.CAPABILITY_APP_VERSIONS['view'],
            capabilities=['view'],
            views=[{'key': 'pulse', 'title': 'Pulse', 'template': 'views/pulse.json'}],
        )
        with self.assertRaisesRegex(ValueError, 'plugin view template'):
            cp.validate_package(package(coded_tpl), coded_tpl)


if __name__ == '__main__':
    unittest.main()

#!/usr/bin/env python3
"""Check Community Plugins submissions and build the directory index.

The checks follow the ones Kiosk Satellite runs when it previews and installs a
plugin from GitHub, so a listed plugin installs. KS checks every setting again
when it installs a package. Only the Python standard library is used, so the
same file runs in GitHub Actions and on the kiosksatellite.com server.

    community_plugins.py check owner/repo
    community_plugins.py submission EVENT_JSON OUTPUT_MARKDOWN
    community_plugins.py removal EVENT_JSON OUTPUT_MARKDOWN
    community_plugins.py add owner/repo ID
    community_plugins.py remove owner/repo
    community_plugins.py index --out index.json --icons DIR [--previous index.json] [--installs installs.json]
"""
import argparse
import hashlib
import io
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LIST_PATH = ROOT / 'community' / 'plugins.json'
MANIFEST_NAME = 'kiosk-satellite-plugin.json'
MAX_PACKAGE_BYTES = 4 * 1024 * 1024
GITHUB_ACTIONS_BOT = (41898282, 'github-actions[bot]', 'Bot')
# Active installs below this stay hidden, so a small plugin cannot be traced to one home.
MIN_PUBLIC_INSTALLS = 5
MAX_ICON_BYTES = 256 * 1024
ICON_BASE = 'https://kiosksatellite.com/plugins/icons/'
ALLOWED_HOSTS = {
    'github.com',
    'api.github.com',
    'raw.githubusercontent.com',
    'release-assets.githubusercontent.com',
    'objects.githubusercontent.com',
}
CAPABILITIES = {
    'overlay', 'overlay.system', 'native', 'entities', 'host.read', 'host.control', 'shizuku',
    'screensaver', 'screensaver.mode', 'noise', 'ha', 'voice.skin', 'voice.text', 'voice.speak', 'camera',
    'barcode', 'microphone', 'ma', 'player', 'vision.match', 'voice.match', 'device.owner',
    'dashboard.skin', 'dashboard.card', 'dashboard.template', 'view', 'visualizer', 'playback.audio',
}
# What a plugin without code may declare: Kiosk Satellite reads these from its files and runs nothing.
DATA_CAPABILITIES = {'dashboard.skin', 'dashboard.card', 'dashboard.template', 'view'}
VIEW_KEYS = {'key', 'title', 'icon', 'layout', 'template', 'quickControls', 'tabs', 'actions'}
VIEW_ID_PATTERN = re.compile(r'[a-z][a-z0-9_-]{0,39}')
MDI_ICON_PATTERN = re.compile(r'mdi:[a-z0-9]+(?:-[a-z0-9]+)*')
DASHBOARD_KEY = re.compile(r'[a-z][a-z0-9-]*')
CARD_SETTING_KEY = re.compile(r'[a-z][a-z0-9_]*')
CARD_KEYS = {'key', 'name', 'description', 'icon', 'group', 'template', 'size', 'settings', 'popup'}
# What only a card's list setting takes, as a plugin's own list setting does.
CARD_LIST_KEYS = {'fields', 'row', 'addTitle', 'maxItems', 'minItems', 'duplicate'}
CARD_SETTING_KEYS = {'key', 'type', 'name', 'group', 'default', 'placeholder', 'options', 'domains', 'min', 'max',
                     'step'} | CARD_LIST_KEYS
CARD_SETTING_TYPES = {'text', 'number', 'switch', 'entity', 'entities', 'select', 'color', 'icon', 'template', 'list'}
# The field types of a card's list rows: a plugin's list fields without actions and lists inside.
CARD_LIST_FIELD_TYPES = {'string', 'entity', 'icon', 'dashboard', 'cameraView', 'boolean', 'color', 'number', 'select'}
# Card fields the dashboard stores itself, which a plugin card's settings cannot take over.
CARD_RESERVED_KEYS = {
    'type', 'grid_options', 'visibility', 'tap_action', 'hold_action', 'double_tap_action',
    'view_layout', 'layout_options', 'background_color',
}
SETTING_TYPES = {
    'string', 'secret', 'entity', 'icon', 'dashboard', 'cameraView', 'boolean',
    'color', 'number', 'select', 'list', 'action',
}
ID_PATTERN = re.compile(r'[a-z][a-z0-9]*(?:-[a-z0-9]+)*')
VERSION_PATTERN = re.compile(r'[0-9]+\.[0-9]+\.[0-9]+(?:-[a-zA-Z0-9.-]+)?')
# A Kiosk Satellite release: year, month and the release within the month, without padding.
APP_VERSION_PATTERN = re.compile(r'[0-9]{4}\.(?:[1-9]|1[0-2])\.(?:0|[1-9][0-9]{0,3})')
# The first Kiosk Satellite release that installs plugins without code and the dashboard capabilities.
# Older releases refuse such a plugin, so the index never offers it to them.
DASHBOARD_APP_VERSION = '2026.12.3'
# The first release that takes a dashboard card sized to its content (`rows` of `auto`), with a list setting or
# with a popup of its own. Older ones refuse the manifest.
CARD_EXTRAS_APP_VERSION = '2026.12.10'
# The first release that takes a `group` on a dashboard card's setting. Older ones refuse the manifest.
CARD_GROUPS_APP_VERSION = '2026.12.46'
# The first release that takes a nested list in a list setting's `row.subtitle`. Older ones refuse the manifest.
NESTED_SUBTITLE_APP_VERSION = '2027.1.2'
# The first release that takes each of these capabilities. Older ones refuse a manifest that declares it.
CAPABILITY_APP_VERSIONS = {
    'vision.match': '2026.12.20',
    'voice.match': '2026.12.20',
    'microphone': '2026.12.28',
    'view': '2026.12.29',
    'voice.speak': '2026.12.41',
    'visualizer': '2026.12.45',
    'playback.audio': '2026.12.45',
    'overlay.system': '2026.12.46',
}
APP_REPOSITORY = 'jxlarrea/kiosk-satellite'
TAG_PATTERN = re.compile(r'[A-Za-z0-9][A-Za-z0-9._-]{0,150}')
REPOSITORY_PATTERN = re.compile(r'[A-Za-z0-9][A-Za-z0-9-]*/[A-Za-z0-9_.-]+')
STEPS = [
    ('repository', 'Public repository with a license'),
    ('release', 'Stable release with assets published by GitHub Actions'),
    ('manifest', 'Manifest passes the SDK 1 checks'),
    ('appVersion', 'Manifest names the oldest Kiosk Satellite release it works on'),
    ('package', 'Package matches its checksum and contains only plugin files'),
    ('readme', 'README.md at the release tag'),
    ('owner', 'Submitted by the repository owner'),
    ('directory', 'Not listed yet and the plugin ID is free'),
]


class CheckError(Exception):
    def __init__(self, step, message):
        super().__init__(message)
        self.step = step
        self.message = message


class _GitHubOnly(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        _require_github(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def _require_github(url):
    parsed = urllib.parse.urlsplit(url)
    if parsed.scheme != 'https' or parsed.username or parsed.port or parsed.hostname not in ALLOWED_HOSTS:
        raise ValueError('Download redirected outside GitHub')


class GitHub:
    """Reads GitHub with an optional token, which only ever goes to api.github.com."""

    def __init__(self, token=None, opener=None):
        self.token = token
        self.opener = opener or urllib.request.build_opener(_GitHubOnly)

    def get(self, url, limit, accept=None):
        _require_github(url)
        request = urllib.request.Request(url, headers={'User-Agent': 'Kiosk-Satellite-Community-Plugins'})
        if accept:
            request.add_header('Accept', accept)
        if self.token and urllib.parse.urlsplit(url).hostname == 'api.github.com':
            # Unredirected headers stay off the request a redirect makes.
            request.add_unredirected_header('Authorization', f'Bearer {self.token}')
        try:
            with self.opener.open(request, timeout=30) as response:
                data = response.read(limit + 1)
        except urllib.error.HTTPError as error:
            if error.code == 404:
                raise LookupError('not found') from error
            if error.code in (403, 429):
                raise RuntimeError('GitHub denied the request or its request limit was reached') from error
            raise RuntimeError(f'GitHub request failed ({error.code})') from error
        if len(data) > limit:
            raise ValueError('File exceeds the size limit')
        return data

    def api(self, path, limit=256 * 1024, accept=None):
        data = self.get(f'https://api.github.com{path}', limit, accept)
        return data if accept else json.loads(data)

    def is_public_member(self, org, user):
        try:
            self.get(f'https://api.github.com/orgs/{org}/public_members/{user}', 1024)
            return True
        except LookupError:
            return False


def parse_repository(text):
    """owner/repo from a github.com URL or an owner/repo pair, the way KS accepts it."""
    text = (text or '').strip()
    if not text.startswith('https://'):
        text = f'https://github.com/{text}'
    parsed = urllib.parse.urlsplit(text)
    if (parsed.scheme != 'https' or (parsed.hostname or '').lower() != 'github.com' or parsed.username
            or parsed.port or parsed.query or parsed.fragment):
        raise ValueError('Use a public https://github.com/owner/repository URL')
    path = re.sub(r'\.git$', '', re.sub(r'/$', '', parsed.path)).lstrip('/')
    if not REPOSITORY_PATTERN.fullmatch(path) or path.split('/')[1] in ('.', '..'):
        raise ValueError('Use the repository URL without a file or branch path')
    return path.lower()


def _text(data, key, limit, where='manifest'):
    value = data.get(key)
    if not isinstance(value, str) or not value.strip() or len(value) > limit:
        raise ValueError(f'Invalid {key} in the {where}')
    return value


def _integer(value):
    return isinstance(value, int) and not isinstance(value, bool)


def validate_manifest(manifest):
    """The SDK 1 manifest rules from PluginManifest.kt, down to each setting's key and type."""
    if not isinstance(manifest, dict):
        raise ValueError('The manifest must be a JSON object')
    if manifest.get('schemaVersion') != 1 or not _integer(manifest.get('schemaVersion')):
        raise ValueError('Unsupported manifest schema')
    if manifest.get('apiVersion') != 1 or not _integer(manifest.get('apiVersion')):
        raise ValueError('This plugin needs a different SDK version')
    if not ID_PATTERN.fullmatch(_text(manifest, 'id', 64)):
        raise ValueError('Invalid plugin ID')
    _text(manifest, 'name', 80)
    if not VERSION_PATTERN.fullmatch(_text(manifest, 'version', 40)):
        raise ValueError('Invalid version')
    # A plugin without an entry class has no code: only files Kiosk Satellite reads, such as dashboard skins.
    data_only = 'entryClass' not in manifest
    if not data_only and not re.fullmatch(
            r'[a-zA-Z_$][a-zA-Z0-9_$]*(?:\.[a-zA-Z_$][a-zA-Z0-9_$]*)+', _text(manifest, 'entryClass', 200)):
        raise ValueError('Invalid entry class')
    sdk = manifest.get('minAndroidSdk')
    if not _integer(sdk) or sdk < 24:
        raise ValueError('Minimum Android SDK must be at least 24')
    capabilities = manifest.get('capabilities')
    if not isinstance(capabilities, list) or not all(isinstance(c, str) for c in capabilities):
        raise ValueError('Capabilities must be a list of names')
    caps = set(capabilities)
    if not caps <= CAPABILITIES:
        raise ValueError(f'Unsupported plugin capability: {", ".join(sorted(caps - CAPABILITIES))}')
    if caps & {'noise', 'voice.text', 'vision.match', 'voice.match'} and 'host.read' not in caps:
        raise ValueError('noise, voice.text, vision.match and voice.match need the host.read capability')
    if 'voice.skin' in caps and not {'overlay', 'host.read'} <= caps:
        raise ValueError('voice.skin needs the overlay and host.read capabilities')
    _validate_dashboard(manifest, caps)
    _validate_views(manifest, caps)
    if data_only:
        if not caps <= DATA_CAPABILITIES:
            raise ValueError('A plugin without code cannot declare this capability')
        if any('template' not in v for v in (manifest.get('views') or [])):
            raise ValueError('A plugin without code needs a template for every view')
        if any(manifest.get(kind) for kind in ('commands', 'triggers', 'buttons')):
            raise ValueError('A plugin without code cannot declare commands, triggers or buttons')
    for key, limit in (('description', 1000), ('author', 120), ('license', 120)):
        _text(manifest, key, limit)
    headless = manifest.get('headless')
    if headless is not None and not isinstance(headless, bool):
        raise ValueError('Invalid headless')
    app_version = manifest.get('minAppVersion')
    if app_version is not None and (not isinstance(app_version, str) or not APP_VERSION_PATTERN.fullmatch(app_version)):
        raise ValueError('Invalid minAppVersion. Name a Kiosk Satellite release such as 2026.10.40')
    icon = manifest.get('icon')
    if icon is not None and (not isinstance(icon, str) or not valid_asset_path(icon) or not icon.lower().endswith('.png')):
        raise ValueError('Invalid icon. Name a PNG under assets/')
    thumbnail = manifest.get('voiceSkinThumbnail')
    if thumbnail is not None:
        if (not isinstance(thumbnail, str) or not valid_asset_path(thumbnail)
                or thumbnail.lower().rsplit('.', 1)[-1] not in ('png', 'jpg', 'jpeg', 'webp')):
            raise ValueError('Invalid voiceSkinThumbnail')
        if 'voice.skin' not in caps:
            raise ValueError('voiceSkinThumbnail needs the voice.skin capability')
    for key, limit in (('settings', 50), ('commands', 20), ('triggers', 20), ('buttons', 20), ('groups', 20)):
        value = manifest.get(key, [])
        if not isinstance(value, list) or len(value) > limit:
            raise ValueError(f'{key} must be a list of at most {limit}')
    keys = set()
    for setting in manifest.get('settings', []):
        if not isinstance(setting, dict):
            raise ValueError('Invalid setting')
        key = _text(setting, 'key', 64, 'settings')
        if not re.fullmatch(r'[a-zA-Z][a-zA-Z0-9_]*', key) or key in keys:
            raise ValueError('Invalid or duplicate setting key')
        keys.add(key)
        _text(setting, 'title', 80, 'settings')
        if setting.get('type') not in SETTING_TYPES:
            raise ValueError(f'Unsupported setting type for {key}')
        if setting.get('type') == 'secret' and setting.get('default') != '':
            raise ValueError('Secret settings must default to an empty string')
        if setting.get('type') == 'action' and setting.get('default') != {}:
            raise ValueError('Action settings must default to {}')
        _check_domains(setting)
    for kind in ('commands', 'triggers', 'buttons'):
        ids = set()
        for item in manifest.get(kind, []):
            if not isinstance(item, dict):
                raise ValueError(f'Invalid {kind} entry')
            item_id = _text(item, 'id', 64, kind)
            if not re.fullmatch(r'[a-z][a-zA-Z0-9]*', item_id) or item_id in ids:
                raise ValueError(f'Invalid or duplicate {kind} ID')
            ids.add(item_id)
            _text(item, 'title', 80, kind)
            if kind == 'buttons':
                _text(item, 'label', 40, kind)


def _dashboard_list(dashboard, key):
    value = dashboard.get(key)
    if value is not None and not isinstance(value, list):
        raise ValueError(f'Invalid dashboard {key}')
    return value


def _json_asset(path, what):
    if not valid_asset_path(path) or not path.endswith('.json'):
        raise ValueError(f'Invalid {what}')


def _validate_dashboard(manifest, caps):
    """The native dashboard rules from PluginManifest.kt: skins, cards and templates."""
    dashboard = manifest.get('dashboard')
    if dashboard is None:
        for cap, entry in (('dashboard.skin', 'skins'), ('dashboard.card', 'cards'), ('dashboard.template', 'templates')):
            if cap in caps:
                raise ValueError(f'{cap} needs dashboard.{entry}')
        return
    if not isinstance(dashboard, dict):
        raise ValueError('Invalid dashboard')
    if not set(dashboard) <= {'skins', 'cards', 'templates'}:
        raise ValueError('Unsupported dashboard entry')
    cards = dashboard.get('cards')
    if cards is not None and not (isinstance(cards, list) and cards):
        raise ValueError('Invalid dashboard cards')
    if bool(cards) != ('dashboard.card' in caps):
        raise ValueError('dashboard.cards needs the dashboard.card capability')
    for card in _limited(cards or [], 16, 'dashboard cards'):
        _validate_dashboard_card(card)
    _check_keys(cards or [], 'dashboard card')
    skins = _dashboard_list(dashboard, 'skins')
    templates = dashboard.get('templates')
    if templates is not None and not (isinstance(templates, list) and templates):
        raise ValueError('Invalid dashboard templates')
    if (templates is not None) != ('dashboard.template' in caps):
        raise ValueError('dashboard.templates needs the dashboard.template capability')
    skin_keys = {s.get('key') for s in (skins or []) if isinstance(s, dict)}
    for template in _limited(templates or [], 8, 'dashboard templates'):
        if not isinstance(template, dict) or not set(template) <= {'key', 'name', 'description', 'template', 'preview', 'skin'}:
            raise ValueError('Unsupported dashboard template entry')
        _key(template, 'dashboard template')
        _text(template, 'name', 40, 'dashboard template')
        if 'description' in template:
            _text(template, 'description', 120, 'dashboard template')
        _json_asset(_text(template, 'template', 240, 'dashboard template'), 'dashboard template file')
        if 'preview' in template:
            preview = _text(template, 'preview', 240, 'dashboard template')
            if not valid_asset_path(preview) or preview.lower().rsplit('.', 1)[-1] not in ('png', 'jpg', 'jpeg', 'webp'):
                raise ValueError('Invalid dashboard template preview')
        if 'skin' in template and _text(template, 'skin', 40, 'dashboard template') not in skin_keys:
            raise ValueError("A dashboard template's skin is one of the plugin's own skins")
    _check_keys(templates or [], 'dashboard template')
    if bool(skins) != ('dashboard.skin' in caps):
        raise ValueError('dashboard.skins needs the dashboard.skin capability')
    for skin in _limited(skins or [], 8, 'dashboard skins'):
        if not isinstance(skin, dict) or not set(skin) <= {'key', 'name', 'skin', 'fonts'}:
            raise ValueError('Unsupported dashboard skin entry')
        _key(skin, 'dashboard skin')
        _text(skin, 'name', 40, 'dashboard skin')
        _json_asset(_text(skin, 'skin', 240, 'dashboard skin'), 'dashboard skin file')
        fonts = skin.get('fonts', [])
        if not isinstance(fonts, list) or len(fonts) > 4:
            raise ValueError('Too many dashboard skin fonts')
        for font in fonts:
            if (not isinstance(font, str) or not valid_asset_path(font)
                    or font.lower().rsplit('.', 1)[-1] not in ('ttf', 'otf')):
                raise ValueError('Invalid dashboard skin font')
    _check_keys(skins or [], 'dashboard skin')


def _validate_views(manifest, caps):
    """The full-screen plugin view rules from PluginManifest.kt."""
    if 'views' not in manifest:
        if 'view' in caps:
            raise ValueError('view capability needs views')
        return
    views = manifest.get('views')
    if not isinstance(views, list) or not views:
        raise ValueError('Invalid plugin views')
    if 'view' not in caps:
        raise ValueError('views needs the view capability')
    for view in _limited(views, 4, 'plugin views'):
        if not isinstance(view, dict) or not set(view) <= VIEW_KEYS:
            raise ValueError('Unsupported plugin view entry')
        _key(view, 'plugin view')
        _text(view, 'title', 40, 'plugin view')
        if 'icon' in view and not MDI_ICON_PATTERN.fullmatch(_text(view, 'icon', 80, 'plugin view')):
            raise ValueError('Invalid plugin view icon')
        if 'layout' in view and view['layout'] not in ('standard', 'full_bleed'):
            raise ValueError('Invalid plugin view layout')
        if 'template' in view:
            _json_asset(_text(view, 'template', 240, 'plugin view'), 'plugin view template')
        if 'quickControls' in view and not isinstance(view['quickControls'], bool):
            raise ValueError('Invalid plugin view quickControls')
        if 'tabs' in view:
            tabs = view['tabs']
            if not isinstance(tabs, list) or len(tabs) > 6:
                raise ValueError('Too many plugin view tabs')
            tab_ids = set()
            for tab in tabs:
                if not isinstance(tab, dict) or not set(tab) <= {'id', 'label', 'icon'}:
                    raise ValueError('Unsupported plugin view tab entry')
                tab_id = _text(tab, 'id', 40, 'plugin view tab')
                if not VIEW_ID_PATTERN.fullmatch(tab_id) or tab_id in tab_ids:
                    raise ValueError('Invalid or duplicate plugin view tab ID')
                tab_ids.add(tab_id)
                _text(tab, 'label', 32, 'plugin view tab')
                if 'icon' in tab and not MDI_ICON_PATTERN.fullmatch(_text(tab, 'icon', 80, 'plugin view tab')):
                    raise ValueError('Invalid plugin view tab icon')
        if 'actions' in view:
            actions = view['actions']
            if not isinstance(actions, list) or len(actions) > 3:
                raise ValueError('Too many plugin view actions')
            action_ids = set()
            for action in actions:
                if not isinstance(action, dict) or not set(action) <= {'id', 'label', 'icon', 'primary'}:
                    raise ValueError('Unsupported plugin view action entry')
                action_id = _text(action, 'id', 40, 'plugin view action')
                if not VIEW_ID_PATTERN.fullmatch(action_id) or action_id in action_ids:
                    raise ValueError('Invalid or duplicate plugin view action ID')
                action_ids.add(action_id)
                _text(action, 'label', 32, 'plugin view action')
                if 'icon' in action and not MDI_ICON_PATTERN.fullmatch(_text(action, 'icon', 80, 'plugin view action')):
                    raise ValueError('Invalid plugin view action icon')
                if 'primary' in action and not isinstance(action['primary'], bool):
                    raise ValueError('Invalid plugin view action primary flag')
    _check_keys(views, 'plugin view')


def _limited(items, limit, what):
    if len(items) > limit:
        raise ValueError(f'Too many {what}')
    return items


def _key(entry, what):
    key = _text(entry, 'key', 40, what)
    if not DASHBOARD_KEY.fullmatch(key):
        raise ValueError(f'Invalid or duplicate {what} key')
    return key


def _check_keys(entries, what):
    keys = [e.get('key') for e in entries]
    if len(keys) != len(set(keys)):
        raise ValueError(f'Invalid or duplicate {what} key')


def _valid_domains(domains):
    return (isinstance(domains, list) and 1 <= len(domains) <= 8
            and all(isinstance(d, str) and re.fullmatch(r'[a-z_]{1,32}', d) for d in domains))


def _check_domains(field):
    """The entity domains an entity setting's picker offers, on a setting or a list row's field."""
    if 'domains' in field:
        if field.get('type') != 'entity':
            raise ValueError('Only entity settings take domains')
        if not _valid_domains(field['domains']):
            raise ValueError('Invalid setting domains')
    fields = field.get('fields')
    if field.get('type') == 'list' and isinstance(fields, list):
        for row_field in fields:
            if isinstance(row_field, dict):
                _check_domains(row_field)


def _validate_card_list(row):
    """A card's list setting, by the rules PluginManifest.kt holds a plugin's list setting to."""
    if any(key in row for key in ('default', 'domains', 'options')):
        raise ValueError('Invalid dashboard card list setting')
    fields = row.get('fields')
    if not isinstance(fields, list) or not 1 <= len(fields) <= 32:
        raise ValueError('Invalid list setting')
    by_key = {}
    for field in fields:
        if not isinstance(field, dict):
            raise ValueError('Invalid list setting')
        key = _text(field, 'key', 64, 'list setting')
        if not re.fullmatch(r'[a-zA-Z][a-zA-Z0-9_]*', key) or key in by_key:
            raise ValueError('Invalid or duplicate setting key')
        _text(field, 'title', 80, 'list setting')
        if field.get('type') not in CARD_LIST_FIELD_TYPES or 'choices' in field or 'group' in field:
            raise ValueError('Invalid dashboard card list setting')
        if 'required' in field and not isinstance(field['required'], bool):
            raise ValueError('Invalid list setting')
        _check_domains(field)
        by_key[key] = field
    most = row.get('maxItems', 32)
    if not _integer(most) or not 1 <= most <= 32:
        raise ValueError('Invalid list setting')
    if 'minItems' in row and (not _integer(row['minItems']) or not 0 <= row['minItems'] <= most):
        raise ValueError('Invalid list setting')
    if 'addTitle' in row:
        _text(row, 'addTitle', 40, 'list setting')
    if 'duplicate' in row and not isinstance(row['duplicate'], bool):
        raise ValueError('Invalid list setting')
    shown = row.get('row')
    if shown is None:
        return
    if not isinstance(shown, dict) or not set(shown) <= {'title', 'subtitle', 'icon'}:
        raise ValueError('Invalid list setting')
    if 'title' in shown and shown['title'] not in by_key:
        raise ValueError('Invalid list setting')
    if 'icon' in shown and (shown['icon'] not in by_key or by_key[shown['icon']].get('type') != 'icon'):
        raise ValueError('Invalid list setting')
    if 'subtitle' in shown:
        keys = shown['subtitle'] if isinstance(shown['subtitle'], list) else [shown['subtitle']]
        if not 1 <= len(keys) <= 4 or not all(isinstance(key, str) and key in by_key for key in keys):
            raise ValueError('Invalid list setting')


def _validate_dashboard_card(card):
    if not isinstance(card, dict) or not set(card) <= CARD_KEYS:
        raise ValueError('Unsupported dashboard card entry')
    _key(card, 'dashboard card')
    _text(card, 'name', 40, 'dashboard card')
    if 'description' in card:
        _text(card, 'description', 120, 'dashboard card')
    if 'icon' in card and not re.fullmatch(r'mdi:[a-z0-9-]+', _text(card, 'icon', 80, 'dashboard card')):
        raise ValueError('Invalid dashboard card icon')
    if 'group' in card and card['group'] not in ('controls', 'information', 'layout'):
        raise ValueError('Invalid dashboard card group')
    _json_asset(_text(card, 'template', 240, 'dashboard card'), 'dashboard card template')
    # The card's own popup: a second template, with a name and an icon for its header.
    if 'popup' in card:
        popup = card['popup']
        if not isinstance(popup, dict) or not set(popup) <= {'template', 'name', 'icon'}:
            raise ValueError('Invalid dashboard card popup')
        _json_asset(_text(popup, 'template', 240, 'dashboard card popup'), 'dashboard card popup')
        if 'name' in popup:
            _text(popup, 'name', 40, 'dashboard card popup')
        if 'icon' in popup and not re.fullmatch(r'mdi:[a-z0-9-]+', _text(popup, 'icon', 80, 'dashboard card popup')):
            raise ValueError('Invalid dashboard card popup')
    if 'size' in card:
        size = card['size']
        # Rows may be 'auto': the card is as tall as what its template draws.
        if (not isinstance(size, dict) or not set(size) <= {'columns', 'rows'}
                or not all((_integer(v) and 1 <= v <= 12) or (k == 'rows' and v == 'auto') for k, v in size.items())):
            raise ValueError('Invalid dashboard card size')
    settings = card.get('settings')
    if settings is None:
        return
    if not isinstance(settings, list) or len(settings) > 24:
        raise ValueError('Invalid or too many dashboard card settings')
    keys = set()
    for row in settings:
        if not isinstance(row, dict) or not set(row) <= CARD_SETTING_KEYS:
            raise ValueError('Unsupported dashboard card setting entry')
        key = _text(row, 'key', 32, 'dashboard card setting')
        if not CARD_SETTING_KEY.fullmatch(key) or key in CARD_RESERVED_KEYS or key in keys:
            raise ValueError('Invalid or duplicate dashboard card setting key')
        keys.add(key)
        kind = _text(row, 'type', 16, 'dashboard card setting')
        if kind not in CARD_SETTING_TYPES:
            raise ValueError('Unsupported dashboard card setting type')
        _text(row, 'name', 40, 'dashboard card setting')
        if 'group' in row:
            _text(row, 'group', 40, 'dashboard card setting')
        if 'placeholder' in row:
            _text(row, 'placeholder', 120, 'dashboard card setting')
        if kind == 'list':
            _validate_card_list(row)
        elif CARD_LIST_KEYS & set(row):
            raise ValueError('Only list settings take fields')
        if 'domains' in row:
            domains = row['domains']
            if kind not in ('entity', 'entities'):
                raise ValueError('Only entity settings take domains')
            if not _valid_domains(domains):
                raise ValueError('Invalid dashboard card setting domains')
        for bound in ('min', 'max', 'step'):
            if bound not in row:
                continue
            if kind != 'number':
                raise ValueError(f'Only number settings take {bound}')
            value = row[bound]
            if not _integer(value) or not -100000 <= value <= 100000 or (bound == 'step' and value < 1):
                raise ValueError(f'Invalid dashboard card setting {bound}')
        if kind == 'select':
            options = row.get('options')
            if not isinstance(options, list) or not 1 <= len(options) <= 24:
                raise ValueError('A select setting needs 1 to 24 options')
            for option in options:
                if not isinstance(option, dict) or not set(option) <= {'value', 'label'}:
                    raise ValueError('Invalid dashboard card setting option')
                _text(option, 'value', 64, 'dashboard card setting option')
                _text(option, 'label', 40, 'dashboard card setting option')
        elif 'options' in row:
            raise ValueError('Only select settings take options')
        if 'default' in row:
            default = row['default']
            ok = {
                'switch': isinstance(default, bool),
                'number': _integer(default) and -100000 <= default <= 100000,
                'entities': isinstance(default, list) and len(default) <= 24
                and all(isinstance(e, str) and len(e) <= 255 for e in default),
            }.get(kind, isinstance(default, str) and len(default) <= 2000)
            if not ok:
                raise ValueError('Invalid dashboard card setting default')


def valid_asset_path(path):
    return 1 <= len(path) <= 240 and all(
        part not in ('.', '..') and re.fullmatch(r'[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}', part) for part in path.split('/')
    )


def png_size(data):
    """A PNG's width and height from its header, or None for anything else."""
    if len(data) < 24 or data[:8] != b'\x89PNG\r\n\x1a\n' or data[12:16] != b'IHDR':
        return None
    return int.from_bytes(data[16:20], 'big'), int.from_bytes(data[20:24], 'big')


def validate_package(data, manifest):
    """The package rules from PluginPackage.kt: allowed entries, DEX only code and the reviewed manifest.

    Returns the icon's bytes, or None when the manifest names no icon.
    """
    if not 1 <= len(data) <= MAX_PACKAGE_BYTES:
        raise ValueError('Plugin ZIP must be at most 4 MB')
    data_only = 'entryClass' not in manifest
    required = {MANIFEST_NAME, 'LICENSE'} if data_only else {MANIFEST_NAME, 'plugin.jar', 'LICENSE'}
    native = re.compile(r'native/(arm64-v8a|armeabi-v7a|x86_64)/lib[a-zA-Z0-9_]+\.so')
    try:
        archive = zipfile.ZipFile(io.BytesIO(data))
    except zipfile.BadZipFile as error:
        raise ValueError('The package is not a ZIP file') from error
    seen, expanded, natives = set(), 0, []
    with archive:
        for entry in archive.infolist():
            name = entry.filename
            allowed = name in required or (name == 'plugin.jar' and not data_only) or native.fullmatch(name) or (
                name.startswith('assets/') and valid_asset_path(name[len('assets/'):]))
            if entry.is_dir() or not allowed or name in seen:
                raise ValueError(f'Unexpected or duplicate ZIP entry: {name}')
            seen.add(name)
            if len(seen) > 512:
                raise ValueError('At most 512 package files are supported')
            expanded += entry.file_size
            if expanded > MAX_PACKAGE_BYTES:
                raise ValueError('Expanded plugin exceeds 4 MB')
            if name == MANIFEST_NAME and entry.file_size > 32768:
                raise ValueError('Manifest exceeds 32 KB')
            if native.fullmatch(name):
                natives.append(name)
        if not required <= seen:
            raise ValueError('Package needs kiosk-satellite-plugin.json and LICENSE' if data_only
                             else 'Package needs kiosk-satellite-plugin.json, plugin.jar and LICENSE')
        if natives and 'native' not in manifest.get('capabilities', []):
            raise ValueError('Native libraries require the native capability')
        if len(natives) > 12:
            raise ValueError('At most 12 native libraries are supported')
        for name in natives:
            header = archive.read(name)[:20]
            abi = name.split('/')[1]
            machine = header[18] | (header[19] << 8) if len(header) == 20 else -1
            expected = {'arm64-v8a': 183, 'armeabi-v7a': 40}.get(abi, 62)
            if (len(header) != 20 or header[:4] != b'\x7fELF' or header[5] != 1 or machine != expected
                    or header[4] != (1 if abi == 'armeabi-v7a' else 2)):
                raise ValueError(f'Native library ABI does not match its directory: {name}')
        try:
            packaged = json.loads(archive.read(MANIFEST_NAME))
        except ValueError as error:
            raise ValueError('The packaged manifest is not valid JSON') from error
        if packaged != manifest:
            raise ValueError('Package manifest does not match the release manifest')
        if not data_only:
            _validate_dex(archive.read('plugin.jar'))
        _validate_dashboard_files(archive, seen, manifest)
        icon = manifest.get('icon')
        if icon is None:
            return None
        if f'assets/{icon}' not in seen:
            raise ValueError(f'The icon assets/{icon} is not in the package')
        data = archive.read(f'assets/{icon}')
        if len(data) > MAX_ICON_BYTES or png_size(data) != (256, 256):
            raise ValueError('The icon must be a 256 by 256 PNG of at most 256 KB')
        return data


def _validate_dashboard_files(archive, seen, manifest):
    """The dashboard files from PluginPackage.kt: each one named is in the package, a JSON object within its limit."""
    def read(path, limit, what):
        name = f'assets/{path}'
        if name not in seen:
            raise ValueError(f'The {what} {name} is not in the package')
        data = archive.read(name)
        if len(data) > limit:
            raise ValueError(f'The {what} {name} exceeds {limit // 1024} KB')
        return data

    def json_object(path, limit, what):
        try:
            value = json.loads(read(path, limit, what))
        except ValueError as error:
            raise ValueError(f'The {what} assets/{path} is not a JSON object') from error
        if not isinstance(value, dict):
            raise ValueError(f'The {what} assets/{path} is not a JSON object')
        return value

    dashboard = manifest.get('dashboard') or {}
    for skin in dashboard.get('skins') or []:
        body = json_object(skin['skin'], 65536, 'dashboard skin file')
        for font in skin.get('fonts', []):
            read(font, MAX_PACKAGE_BYTES, 'dashboard skin font')
        # The looks it gives built-in cards, each a template of its own.
        if 'cards' in body:
            cards = body['cards']
            if not isinstance(cards, dict) or len(cards) > 32:
                raise ValueError('Dashboard skin cards must be an object of at most 32 card types')
            for card_type, path in cards.items():
                if not re.fullmatch(r'[a-z][a-z0-9_-]{0,31}', card_type):
                    raise ValueError('Dashboard skin card type is invalid')
                if not isinstance(path, str) or not path.endswith('.json'):
                    raise ValueError('Dashboard skin card template must be a .json file')
                json_object(path, 65536, 'dashboard skin card template')
    for card in dashboard.get('cards') or []:
        json_object(card['template'], 65536, 'dashboard card template')
        if 'popup' in card:
            json_object(card['popup']['template'], 65536, 'dashboard card template')
    for template in dashboard.get('templates') or []:
        json_object(template['template'], 131072, 'dashboard template')
        if 'preview' in template:
            read(template['preview'], 524288, 'dashboard template preview')
    for view in manifest.get('views') or []:
        if 'template' in view:
            json_object(view['template'], 131072, 'plugin view template')


def _validate_dex(jar):
    try:
        archive = zipfile.ZipFile(io.BytesIO(jar))
    except zipfile.BadZipFile as error:
        raise ValueError('plugin.jar is not a JAR file') from error
    seen, expanded = set(), 0
    with archive:
        for entry in archive.infolist():
            if not re.fullmatch(r'classes(?:[2-9]|[1-9][0-9]+)?\.dex', entry.filename) or entry.filename in seen:
                raise ValueError('plugin.jar must contain only DEX files')
            seen.add(entry.filename)
            body = archive.read(entry)
            if not body:
                raise ValueError('Empty DEX file')
            if body[:4] != b'dex\n':
                raise ValueError('Invalid DEX header')
            expanded += len(body)
            if expanded > MAX_PACKAGE_BYTES:
                raise ValueError('Expanded DEX exceeds 4 MB')
    if 'classes.dex' not in seen:
        raise ValueError('plugin.jar has no classes.dex')


def _step(name, action):
    try:
        return action()
    except CheckError:
        raise
    except (ValueError, LookupError, RuntimeError, OSError) as error:
        message = str(error)
        if isinstance(error, LookupError):
            message = 'GitHub returned not found'
        raise CheckError(name, message) from error


def _version_key(version):
    return tuple(int(part) for part in version.split('.'))


def needs_dashboard_release(manifest):
    """Whether only Kiosk Satellite DASHBOARD_APP_VERSION and later can install the plugin."""
    return 'entryClass' not in manifest or bool(set(manifest.get('capabilities') or []) & DATA_CAPABILITIES)


def card_extra(manifest):
    """What one of the plugin's dashboard cards has that releases before CARD_EXTRAS_APP_VERSION refuse, in
    words, or None: rows set to auto, a list setting or a popup."""
    dashboard = manifest.get('dashboard')
    cards = dashboard.get('cards') if isinstance(dashboard, dict) else None
    for card in cards or []:
        if not isinstance(card, dict):
            continue
        if isinstance(card.get('size'), dict) and card['size'].get('rows') == 'auto':
            return 'rows set to auto'
        if any(isinstance(row, dict) and row.get('type') == 'list' for row in card.get('settings') or []):
            return 'a list setting'
        if 'popup' in card:
            return 'a popup'
    return None


def groups_card_settings(manifest):
    """Whether one of the plugin's dashboard cards names a group for a setting, which releases before
    CARD_GROUPS_APP_VERSION refuse."""
    dashboard = manifest.get('dashboard')
    cards = dashboard.get('cards') if isinstance(dashboard, dict) else None
    return any(isinstance(row, dict) and 'group' in row
               for card in cards or [] if isinstance(card, dict)
               for row in card.get('settings') or [])


def nested_list_subtitle(manifest):
    """Whether one of the plugin's list settings names a nested list in its row's subtitle, which releases before
    NESTED_SUBTITLE_APP_VERSION refuse."""
    for setting in manifest.get('settings') or []:
        if not isinstance(setting, dict) or setting.get('type') != 'list' or not isinstance(setting.get('row'), dict):
            continue
        shown = setting['row'].get('subtitle')
        keys = shown if isinstance(shown, list) else [shown]
        if any(isinstance(field, dict) and field.get('type') == 'list' and field.get('key') in keys
               for field in setting.get('fields') or []):
            return True
    return False


def app_version_need(manifest):
    """(release, why) for the oldest Kiosk Satellite release that installs the plugin whatever its minAppVersion
    says, or None. `why` starts the sentence that tells a submitter what needs that release."""
    needs = []
    if needs_dashboard_release(manifest):
        needs.append((DASHBOARD_APP_VERSION,
                      'Plugins without code and plugins with dashboard skins, cards or templates need'))
    extra = card_extra(manifest)
    if extra:
        needs.append((CARD_EXTRAS_APP_VERSION, f'A dashboard card with {extra} needs'))
    if groups_card_settings(manifest):
        needs.append((CARD_GROUPS_APP_VERSION, 'A dashboard card with settings in groups needs'))
    if nested_list_subtitle(manifest):
        needs.append((NESTED_SUBTITLE_APP_VERSION, 'A list setting with a nested list in its subtitle needs'))
    declared = manifest.get('capabilities')
    declared = set(declared) if isinstance(declared, list) else set()
    for version in set(CAPABILITY_APP_VERSIONS.values()):
        names = sorted(name for name in declared if CAPABILITY_APP_VERSIONS.get(name) == version)
        if names:
            needs.append((version, f'The {" and ".join(names)} '
                                   f'{"capability needs" if len(names) == 1 else "capabilities need"}'))
    return max(needs, key=lambda need: _version_key(need[0]), default=None)


def oldest_app_version(manifest):
    """The oldest Kiosk Satellite release that installs the plugin whatever its minAppVersion says, or None."""
    need = app_version_need(manifest)
    return need[0] if need else None


def app_version_for_index(manifest):
    """The minAppVersion the index names: the manifest's, raised to the release a plugin needs, so an
    older app says which release it needs instead of offering a plugin it refuses."""
    declared = manifest.get('minAppVersion')
    oldest = oldest_app_version(manifest)
    if oldest is None:
        return declared
    if declared is None or _version_key(declared) < _version_key(oldest):
        return oldest
    return declared


def check_plugin(github, repository, previous=None):
    """Everything KS checks before it installs, plus the repository facts the directory shows.

    A previous index entry with the same release digest skips the package download.
    """
    repository = parse_repository(repository)

    def repo_facts():
        repo = github.api(f'/repos/{repository}')
        if repo.get('private') or repo.get('visibility', 'public') != 'public':
            raise ValueError('The repository is not public')
        if repo.get('archived') or repo.get('disabled'):
            raise ValueError('The repository is archived')
        if not repo.get('license'):
            raise ValueError('The repository has no license file GitHub recognizes')
        return repo

    repo = _step('repository', repo_facts)
    full_name = repo['full_name']

    def release_facts():
        release = github.api(f'/repos/{repository}/releases/latest')
        if release.get('draft') is not False or release.get('prerelease') is not False or not isinstance(release.get('assets'), list):
            raise ValueError('GitHub did not return a published stable release')
        if not isinstance(release.get('tag_name'), str) or not TAG_PATTERN.fullmatch(release['tag_name']):
            raise ValueError('Invalid release tag')
        return release

    release = _step('release', release_facts)
    tag = release['tag_name']

    def asset(name, limit):
        matches = [a for a in release['assets'] if isinstance(a, dict) and a.get('name') == name]
        if len(matches) != 1 or matches[0].get('state') != 'uploaded':
            raise ValueError(f'The release needs exactly one uploaded {name} asset')
        found = matches[0]
        uploader = found.get('uploader') or {}
        if (uploader.get('id'), uploader.get('login'), uploader.get('type')) != GITHUB_ACTIONS_BOT:
            raise ValueError(f'{name} must be published by GitHub Actions. Manually uploaded files are not supported')
        if not _integer(found.get('size')) or not 0 < found['size'] <= limit:
            raise ValueError(f'{name} exceeds the size limit or is empty')
        url = urllib.parse.urlsplit(found.get('browser_download_url') or '')
        parts = url.path.strip('/').split('/')
        if (url.scheme != 'https' or url.hostname != 'github.com' or url.query or url.fragment or len(parts) != 6
                or '/'.join(parts[:2]).lower() != repository or '/'.join(parts[2:]) != f'releases/download/{tag}/{name}'):
            raise ValueError(f'Invalid release URL for {name}')
        return found

    manifest_asset = _step('release', lambda: asset(MANIFEST_NAME, 32 * 1024))

    def manifest_facts():
        manifest = json.loads(github.get(manifest_asset['browser_download_url'], 32 * 1024))
        validate_manifest(manifest)
        return manifest

    manifest = _step('manifest', manifest_facts)
    package_name = f'{manifest["id"]}-{manifest["version"]}.zip'
    package = _step('release', lambda: asset(package_name, MAX_PACKAGE_BYTES))
    checksum_asset = _step('release', lambda: asset(f'{package_name}.sha256', 1024))

    def package_facts():
        line = github.get(checksum_asset['browser_download_url'], 1024).decode('utf-8').strip()
        match = re.fullmatch(r'([a-f0-9]{64}) [ *](.+)', line)
        if not match or match.group(2) != package_name:
            raise ValueError('Invalid release checksum or package filename')
        digest = match.group(1)
        if package.get('digest') != f'sha256:{digest}':
            raise ValueError('The release checksum must match the GitHub asset SHA-256 digest')
        if previous and previous.get('sha256') == digest and previous.get('status') == 'ok':
            return digest, None, True
        data = github.get(package['browser_download_url'], MAX_PACKAGE_BYTES)
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError('The package does not match its checksum')
        return digest, validate_package(data, manifest), False

    digest, icon, unchanged = _step('package', package_facts)

    def readme_facts():
        ref = github.api(f'/repos/{repository}/commits/refs/tags/{urllib.parse.quote(tag)}', 128,
                         accept='application/vnd.github.sha').decode().strip()
        # 40 characters in a SHA-1 repository, 64 in a SHA-256 one.
        if not re.fullmatch(r'[a-f0-9]{40}|[a-f0-9]{64}', ref):
            raise ValueError('GitHub did not return the release tag revision')
        base = f'https://raw.githubusercontent.com/{full_name}/{ref}/'
        github.get(base + 'README.md', 128 * 1024)
        return base

    readme_base = _step('readme', readme_facts)
    owner = repo.get('owner') or {}
    return {
        'id': manifest['id'],
        'name': manifest['name'],
        'description': manifest['description'],
        'author': manifest['author'],
        'license': manifest['license'],
        'version': manifest['version'],
        'tag': tag,
        'released': release.get('published_at'),
        'minAndroidSdk': manifest['minAndroidSdk'],
        'minAppVersion': app_version_for_index(manifest),
        # What the manifest itself says, for the submission check. Left out of the index.
        'declaredMinAppVersion': manifest.get('minAppVersion'),
        # Why the index names a newer release than the manifest, for the submission check. Left out of the index.
        'appVersionNeed': (app_version_need(manifest) or (None, None))[1],
        # A plugin of files only, such as dashboard skins: it runs no code on the kiosk.
        'noCode': 'entryClass' not in manifest,
        'headless': manifest.get('headless') is True,
        'capabilities': sorted(manifest['capabilities']),
        'repository': f'https://github.com/{full_name}',
        'owner': owner.get('login'),
        'ownerType': owner.get('type'),
        'ownerAvatar': owner.get('avatar_url'),
        'stars': repo.get('stargazers_count', 0),
        'readme': readme_base + 'README.md',
        'readmeBaseUrl': readme_base,
        'sha256': digest,
        # Left out of the index: build_index publishes the icon and links it.
        'iconBytes': icon,
        'unchanged': unchanged,
    }


# GitHub sometimes answers a release list with an empty page for a repository that has releases.
RELEASE_LIST_ATTEMPTS = 4
RELEASE_LIST_RETRY_SECONDS = 2.0


def downloads(github, repository, plugin_id):
    """Package downloads across every release. Updates count, fleet followers do not download.

    None when GitHub keeps listing no releases: the caller has just read the latest release, so an
    empty first page is a bad answer, not a plugin without downloads.
    """
    total, page = 0, 1
    pattern = re.compile(re.escape(plugin_id) + r'-.+\.zip')
    while page <= 10:
        path = f'/repos/{repository}/releases?per_page=100&page={page}'
        releases = github.api(path, 4 * 1024 * 1024)
        attempt = 1
        while page == 1 and not releases and attempt < RELEASE_LIST_ATTEMPTS:
            time.sleep(RELEASE_LIST_RETRY_SECONDS)
            releases = github.api(path, 4 * 1024 * 1024)
            attempt += 1
        if page == 1 and not releases:
            return None
        for release in releases:
            for item in release.get('assets', []):
                if pattern.fullmatch(item.get('name', '')):
                    total += item.get('download_count', 0)
        if len(releases) < 100:
            break
        page += 1
    return total


def load_list(path=LIST_PATH):
    entries = json.loads(Path(path).read_text())
    if not isinstance(entries, list):
        raise ValueError('community/plugins.json must be a list')
    return entries


def save_list(entries, path=LIST_PATH):
    entries = sorted(entries, key=lambda e: e['repository'])
    Path(path).write_text(json.dumps(entries, indent=2) + '\n')


def app_version_problem(github, version):
    """Why a submission's minAppVersion does not pass, or None. Listed plugins may go without one."""
    if version is None:
        return ('Add minAppVersion to kiosk-satellite-plugin.json with the oldest Kiosk Satellite release '
                'the plugin works on, such as "2026.10.40"')
    try:
        release = github.api(f'/repos/{APP_REPOSITORY}/releases/tags/{version}')
    except LookupError:
        return f'Kiosk Satellite {version} is not a published release'
    except (RuntimeError, OSError) as error:
        return str(error)
    if release.get('draft') is not False:
        return f'Kiosk Satellite {version} is not a published release'
    return None


def check_submission(github, repository, author, maintainer, entries):
    """The checklist for one submission: (results, facts). Results map each step to None or its error."""
    results = {name: None for name, _ in STEPS}
    facts = None
    try:
        repository = _step('repository', lambda: parse_repository(repository))
        facts = check_plugin(github, repository)
    except CheckError as error:
        index = [name for name, _ in STEPS].index(error.step)
        results[error.step] = error.message
        for name, _ in STEPS[index + 1:]:
            results[name] = 'Not checked'
        return results, None
    declared = facts['declaredMinAppVersion']
    results['appVersion'] = app_version_problem(github, declared)
    needed = facts['minAppVersion']
    if not results['appVersion'] and declared != needed:
        results['appVersion'] = (f'{facts["appVersionNeed"]} Kiosk Satellite {needed} or later. Set minAppVersion to '
                                 f'{needed} or a newer release')
    owner = facts['owner'] or ''
    if author.lower() not in (owner.lower(), maintainer.lower()) and not (
            facts['ownerType'] == 'Organization' and github.is_public_member(owner, author)):
        results['owner'] = f'@{author} does not own this repository. Submit it from the {owner} account'
        if facts['ownerType'] == 'Organization':
            results['owner'] += f' or make your membership of {owner} public'
    listed = {e['repository'].lower() for e in entries}
    taken = {e['id']: e['repository'] for e in entries}
    if repository in listed:
        results['directory'] = 'This repository is already listed'
    elif facts['id'] in taken:
        results['directory'] = f'The plugin ID {facts["id"]} belongs to {taken[facts["id"]]}. Pick another ID'
    return results, facts


def submission_report(results, facts):
    lines = ['<!-- community-plugins-check -->', '## Community Plugins check', '']
    for name, title in STEPS:
        error = results[name]
        if error is None:
            lines.append(f'- ✅ {title}')
        elif error == 'Not checked':
            lines.append(f'- ⏸️ {title}: not checked')
        else:
            lines.append(f'- ❌ {title}: {error}')
    lines.append('')
    if all(error is None for error in results.values()):
        lines.append(f'**{facts["name"]}** {facts["version"]} by {facts["author"]} passed every check. '
                     'A maintainer reviews it next.')
    else:
        lines.append('Fix the items above, then edit this issue to run the check again.')
    return '\n'.join(lines) + '\n'


def form_field(body, heading):
    """A field's answer in a rendered issue form body."""
    match = re.search(rf'^###\s+{re.escape(heading)}\s*$\n+(.*?)(?=^###\s|\Z)', body or '', re.M | re.S)
    answer = match.group(1).strip() if match else ''
    return '' if answer == '_No response_' else answer


def check_removal(github, repository, author, maintainer, entries):
    """(report, repository) for a removal request. A maintainer still approves every removal."""
    lines = ['<!-- community-plugins-check -->', '## Community Plugins removal', '']
    try:
        repository = parse_repository(repository)
    except ValueError as error:
        lines.append(f'- ❌ {error}')
        return '\n'.join(lines) + '\n', None
    entry = next((e for e in entries if e['repository'].lower() == repository), None)
    if not entry:
        lines.append(f'- ❌ {repository} is not listed')
        return '\n'.join(lines) + '\n', None
    lines.append(f'- ✅ {entry["repository"]} ({entry["id"]}) is listed')
    try:
        owner = github.api(f'/repos/{repository}')['owner']
    except (LookupError, RuntimeError, OSError):
        owner = None
    if owner is None:
        lines.append('- ⚠️ The repository is gone or unreadable')
    elif author.lower() in (owner['login'].lower(), maintainer.lower()) or (
            owner.get('type') == 'Organization' and github.is_public_member(owner['login'], author)):
        lines.append('- ✅ Requested by the repository owner')
    else:
        lines.append(f'- ⚠️ @{author} does not own the repository. A maintainer decides')
    lines += ['', 'A maintainer reviews the request next.']
    return '\n'.join(lines) + '\n', entry['repository']


def build_index(github, entries, previous=None, installs=None, now=None, icons=None, icon_base=ICON_BASE):
    """The directory index. Icons are written to the icons folder named by their content, so a new
    icon gets a new address and no cache keeps showing the old one."""
    previous = {p['repository'].lower(): p for p in (previous or {}).get('plugins', [])}
    installs = installs or {}
    icons = Path(icons) if icons else None
    plugins = []
    for entry in entries:
        url = f'https://github.com/{entry["repository"]}'
        before = previous.get(url.lower())
        item = {'id': entry['id'], 'repository': url, 'added': entry.get('added')}
        try:
            facts = check_plugin(github, entry['repository'], before)
            if facts['id'] != entry['id']:
                raise CheckError('manifest', f'The plugin ID changed from {entry["id"]} to {facts["id"]}')
            icon = facts.pop('iconBytes')
            facts.pop('declaredMinAppVersion', None)
            facts.pop('appVersionNeed', None)
            unchanged = facts.pop('unchanged')
            item.update(facts, added=entry.get('added'), status='ok', icon=None)
            if icon and icons:
                name = f'{entry["id"]}-{hashlib.sha256(icon).hexdigest()[:12]}.png'
                icons.mkdir(parents=True, exist_ok=True)
                (icons / name).write_bytes(icon)
                item['icon'] = icon_base + name
            elif unchanged and before and before.get('icon') and icons and (icons / before['icon'].rsplit('/', 1)[-1]).exists():
                item['icon'] = before['icon']
            # Downloads only grow, so a lower or missing count from GitHub keeps the last one.
            counts = [c for c in (downloads(github, entry['repository'], entry['id']), (before or {}).get('downloads'))
                      if isinstance(c, int)]
            item['downloads'] = max(counts, default=0)
        except (CheckError, ValueError, RuntimeError, OSError) as error:
            # Keep what the last good run knew, so the listing still names the plugin.
            if before:
                item.update({k: v for k, v in before.items() if k not in ('status', 'problem')})
            item.update(status='broken', problem=getattr(error, 'message', str(error)))
        count = installs.get(entry['id'])
        item['installs'] = count if isinstance(count, int) and count >= MIN_PUBLIC_INSTALLS else None
        plugins.append(item)
    if icons and icons.is_dir():
        kept = {p['icon'].rsplit('/', 1)[-1] for p in plugins if p.get('icon')}
        for file in icons.glob('*.png'):
            if file.name not in kept:
                file.unlink()
    stamp = (now or datetime.now(timezone.utc)).strftime('%Y-%m-%dT%H:%M:%SZ')
    return {'schemaVersion': 1, 'generated': stamp, 'plugins': plugins}


def _github():
    return GitHub(os.environ.get('GITHUB_TOKEN') or os.environ.get('GH_TOKEN'))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest='command', required=True)
    check = commands.add_parser('check', help='check one repository like a submission')
    check.add_argument('repository')
    submission = commands.add_parser('submission', help='check the issue in a GitHub event')
    submission.add_argument('event')
    submission.add_argument('report')
    removal = commands.add_parser('removal', help='check the removal request in a GitHub event')
    removal.add_argument('event')
    removal.add_argument('report')
    add = commands.add_parser('add', help='list a repository')
    add.add_argument('repository')
    add.add_argument('id')
    remove = commands.add_parser('remove', help='unlist a repository')
    remove.add_argument('repository')
    index = commands.add_parser('index', help='build the directory index')
    index.add_argument('--list', default=str(LIST_PATH))
    index.add_argument('--out', required=True)
    index.add_argument('--previous')
    index.add_argument('--installs', help='JSON object of plugin ID to active installs')
    index.add_argument('--icons', help='folder the plugin icons are published from')
    index.add_argument('--icon-base', default=ICON_BASE, help='address of that folder')
    args = parser.parse_args(argv)

    if args.command == 'check':
        results, facts = check_submission(_github(), args.repository, '', '', load_list())
        results['owner'] = None
        print(submission_report(results, facts))
        return 0 if all(e is None for e in results.values()) else 1
    if args.command == 'submission':
        event = json.loads(Path(args.event).read_text())
        issue = event['issue']
        maintainer = event['repository']['owner']['login']
        results, facts = check_submission(_github(), form_field(issue.get('body'), 'Repository'),
                                          issue['user']['login'], maintainer, load_list())
        Path(args.report).write_text(submission_report(results, facts))
        passed = all(e is None for e in results.values())
        output = os.environ.get('GITHUB_OUTPUT')
        if output:
            with open(output, 'a') as handle:
                handle.write(f'passed={"true" if passed else "false"}\n')
                handle.write(f'repository={facts["repository"].removeprefix("https://github.com/") if facts else ""}\n')
                handle.write(f'id={facts["id"] if facts else ""}\n')
        return 0
    if args.command == 'removal':
        event = json.loads(Path(args.event).read_text())
        issue = event['issue']
        report, repository = check_removal(_github(), form_field(issue.get('body'), 'Repository'), issue['user']['login'],
                                           event['repository']['owner']['login'], load_list())
        Path(args.report).write_text(report)
        output = os.environ.get('GITHUB_OUTPUT')
        if output:
            with open(output, 'a') as handle:
                handle.write(f'passed={"true" if repository else "false"}\nrepository={repository or ""}\n')
        return 0
    if args.command == 'add':
        entries = load_list()
        repository = parse_repository(args.repository)
        if any(e['repository'].lower() == repository for e in entries) or any(e['id'] == args.id for e in entries):
            raise SystemExit('Already listed')
        entries.append({'repository': args.repository.removeprefix('https://github.com/'), 'id': args.id,
                        'added': datetime.now(timezone.utc).strftime('%Y-%m-%d')})
        save_list(entries)
        return 0
    if args.command == 'remove':
        repository = parse_repository(args.repository)
        entries = load_list()
        kept = [e for e in entries if e['repository'].lower() != repository]
        if len(kept) == len(entries):
            raise SystemExit('Not listed')
        save_list(kept)
        return 0
    previous = json.loads(Path(args.previous).read_text()) if args.previous and Path(args.previous).exists() else None
    installs = json.loads(Path(args.installs).read_text()) if args.installs else None
    result = build_index(_github(), load_list(args.list), previous, installs, icons=args.icons, icon_base=args.icon_base)
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    temporary = out.with_suffix('.tmp')
    temporary.write_text(json.dumps(result, indent=1, ensure_ascii=False) + '\n')
    temporary.replace(out)
    broken = [p['id'] for p in result['plugins'] if p['status'] != 'ok']
    print(f'{len(result["plugins"])} plugins, {len(broken)} broken{": " + ", ".join(broken) if broken else ""}')
    return 0


if __name__ == '__main__':
    sys.exit(main())

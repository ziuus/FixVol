"""Read-only FixVol release metadata preflight; does not build, sign or publish."""
import argparse
from datetime import date
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP_ID = 'com.fixvol.app'
STABLE_TAG = re.compile(r'v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)')
MAX_CODE = 2_100_000_000  # conservative release versionCode ceiling


def version(tag):
    match = STABLE_TAG.fullmatch(tag)
    if not match:
        raise ValueError('Use an explicit stable tag vX.Y.Z without leading zeros or prerelease suffixes')
    # Avoid integer conversion of arbitrary-length user input.
    if any(len(part) > 10 for part in match.groups()):
        raise ValueError('Version component exceeds the supported range')
    parts = tuple(int(part) for part in match.groups())
    if parts[1] >= 100 or parts[2] >= 100:
        raise ValueError('Minor and patch must be below 100 for the Gradle versionCode formula')
    return parts


def version_code(parts):
    major, minor, patch = parts
    code = major * 10_000 + minor * 100 + patch
    if not 1 <= code <= MAX_CODE:
        raise ValueError('Computed versionCode is outside supported release range')
    return code


def verify_source(root, candidate):
    gradle = (root/'app/build.gradle.kts').read_text(encoding='utf-8')
    ids = re.findall(r'^\s*applicationId\s*=\s*"([^"\n]+)"', gradle, re.M)
    if ids != [APP_ID]:
        raise ValueError('Unexpected or ambiguous Gradle applicationId')
    # Static check of the current reviewed tag-derived source, not a Gradle evaluation.
    if ('System.getenv("GITHUB_REF_NAME")' not in gradle or
        not re.search(r'versionCode\s*=\s*semver\?\.let\s*\{\s*\(major,\s*minor,\s*patch\)\s*->\s*major\s*\*\s*10_000\s*\+\s*minor\s*\*\s*100\s*\+\s*patch\s*\}', gradle) or
        'versionName = semver?.joinToString(".")' not in gradle or
        'applicationIdSuffix = ".debug"' not in gradle):
        raise ValueError('Reviewed tag-derived version formula or debug package suffix changed; re-review Gradle before release')
    manifest = ET.parse(root/'app/src/main/AndroidManifest.xml').getroot()
    if manifest.tag != 'manifest' or manifest.get('package') not in (None, APP_ID):
        raise ValueError('Android manifest package does not match the release application ID')
    heading = re.compile(r'^## \[' + re.escape(candidate) + r'\] - (\d{4}-\d{2}-\d{2})[ \t]*$', re.M)
    changelog = (root/'CHANGELOG.md').read_text(encoding='utf-8')
    all_version_headings = list(re.finditer(r'^## \[' + re.escape(candidate) + r'\][^\n]*$', changelog, re.M))
    matches = list(heading.finditer(changelog))
    if len(matches) != 1 or len(all_version_headings) != 1:
        raise ValueError(f'Add exactly one dated CHANGELOG heading for {candidate}; no changelog was changed')
    date.fromisoformat(matches[0].group(1))
    next_section = re.search(r'^## \[', changelog[matches[0].end():], re.M)
    end = matches[0].end() + next_section.start() if next_section else len(changelog)
    body = changelog[matches[0].end():end]
    if not any(line.strip().startswith('- ') and len(line.strip()) > 2 for line in body.splitlines()):
        raise ValueError('Candidate changelog section needs actual reviewed release notes')
    return APP_ID


def verify_metadata(path, name, code):
    if not path.is_file() or path.is_symlink() or path.stat().st_size > 1024 * 1024:
        raise ValueError('Expected one regular local release output-metadata.json file')
    data = json.loads(path.read_text(encoding='utf-8'))
    if not isinstance(data, dict) or data.get('applicationId') != APP_ID or data.get('variantName') != 'release':
        raise ValueError('Build metadata must describe the stable FixVol package and release variant, not debug')
    kind = data.get('artifactType')
    if not isinstance(kind, dict) or kind.get('type') != 'APK' or kind.get('kind') != 'Directory':
        raise ValueError('Build metadata must describe an APK output directory')
    elements = data.get('elements')
    if not isinstance(elements, list) or len(elements) != 1 or not isinstance(elements[0], dict):
        raise ValueError('Expected exactly one release APK output entry, not debug/split/multiple outputs')
    apk = elements[0]
    if (apk.get('type') != 'SINGLE' or apk.get('filters') != [] or apk.get('attributes', []) != []
        or apk.get('outputFile') != 'app-release.apk' or apk.get('versionName') != name
        or type(apk.get('versionCode')) is not int or apk.get('versionCode') != code):
        raise ValueError('Release APK metadata must match exact stable output filename, versionName and versionCode')
    return apk['outputFile']


def preflight(root, tag, previous_tag, previous_code, metadata):
    parts = version(tag)
    previous = version(previous_tag)
    if parts <= previous:
        raise ValueError('Candidate stable version must be strictly newer than the previous release')
    code = version_code(parts)
    if type(previous_code) is not int or not 1 <= previous_code <= MAX_CODE or code <= previous_code:
        raise ValueError('Candidate versionCode must exceed the actual prior stable APK versionCode')
    name = tag[1:]
    package = verify_source(root, name)
    result = {'candidate_tag': tag, 'previous_tag_supplied': previous_tag,
              'previous_version_code_supplied': previous_code, 'version_name': name, 'version_code': code,
              'application_id': package, 'expected_public_asset_name': f'FixVol-{tag}.apk',
              'status': 'source_preflight_only', 'signed_apk_verified': False,
              'device_upgrade_verified': False, 'published': False}
    if metadata is not None:
        result['metadata_output_filename'] = verify_metadata(metadata, name, code)
        result['status'] = 'release_metadata_matches_only'
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--version', required=True, help='intended stable vX.Y.Z (no tag is created)')
    parser.add_argument('--previous-version', required=True, help='verified currently published stable tag')
    parser.add_argument('--previous-version-code', required=True, type=int,
                        help='verified code from the prior signed stable APK, not a guess or debug APK')
    parser.add_argument('--metadata', type=Path,
                        help='existing release output-metadata.json, if a verified build is available')
    args = parser.parse_args()
    try:
        result = preflight(ROOT, args.version, args.previous_version, args.previous_version_code, args.metadata)
    except (ValueError, OSError, ET.ParseError) as exc:
        print(f'FixVol preflight held: {exc}', file=sys.stderr)
        return 1
    print(json.dumps(result, indent=2))
    print('Read-only result. Verify actual APK metadata/signature, previous signing certificate and native upgrade before any release.', file=sys.stderr)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())

#!/usr/bin/env python3
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time


RELEASE_FIELDS = "tagName,isDraft,isPrerelease,body,assets,url"


class ReleaseError(Exception):
    pass


def version(tag):
    match = re.fullmatch(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)", tag)
    if not match:
        raise ReleaseError(f"Expected a vMAJOR.MINOR.PATCH tag, got {tag!r}")
    return tuple(map(int, match.groups()))


def gh(*args, missing=None):
    result = subprocess.run(["gh", *args], capture_output=True, text=True)
    if result.returncode == 0:
        return result.stdout
    error = result.stderr.strip()
    if missing is not None and error.endswith(missing):
        return None
    raise ReleaseError(error or f"gh {' '.join(args[:2])} failed")


def release_for_tag(tag):
    response = gh("release", "view", tag, "--json", RELEASE_FIELDS, missing="release not found")
    return json.loads(response) if response is not None else None


def latest_release():
    response = gh("api", f"repos/{os.environ['GITHUB_REPOSITORY']}/releases/latest", missing="(HTTP 404)")
    return json.loads(response) if response is not None else None


def apk_name(tag):
    return f"x-media-saver-android-{tag}.apk"


def release_asset(release, name):
    return next((asset for asset in release["assets"] if asset["name"] == name), None)


def file_digest(path):
    with path.open("rb") as file:
        return "sha256:" + hashlib.file_digest(file, "sha256").hexdigest()


def asset_matches(asset, digest):
    return asset and asset["state"] == "uploaded" and asset["size"] > 0 and asset.get("digest") == digest


def verify_apk(apk, tag):
    verifier = Path(__file__).with_name("verify-release-apk.sh")
    subprocess.run(["bash", verifier, apk], check=True)
    aapt = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0/aapt2"
    badging = subprocess.check_output([aapt, "dump", "badging", apk], text=True)
    match = re.search(r"^package: .* versionCode='(\d+)' versionName='([^']+)'", badging, re.MULTILINE)
    if not match or f"v{match[2]}" != tag or int(match[1]) <= 0:
        raise ReleaseError(f"{apk.name} must have versionName {tag[1:]} and a positive versionCode")
    return int(match[1])


def verify_remote_tag(tag, commit):
    ref = f"refs/tags/{tag}"
    output = subprocess.check_output(
        ["git", "ls-remote", "--exit-code", "origin", ref, f"{ref}^{{}}"], text=True
    )
    refs = {name: sha for sha, name in (line.split() for line in output.splitlines())}
    resolved = refs.get(f"{ref}^{{}}") or refs.get(ref)
    if resolved != commit:
        raise ReleaseError(f"Tag {tag} points to {resolved}, expected {commit}")


def download_apk(release, tag, destination):
    name = apk_name(tag)
    asset = release_asset(release, name)
    if not asset or asset["state"] != "uploaded" or asset["size"] <= 0:
        raise ReleaseError(f"Release {tag} is missing {name}")
    gh("release", "download", tag, "--pattern", name, "--output", str(destination))


def publish(tag, commit, apk):
    release_version = version(tag)
    version_code = verify_apk(apk, tag)
    verify_remote_tag(tag, commit)
    marker = f"<!-- x-media-saver-release:{commit} -->"

    with tempfile.TemporaryDirectory(prefix="x-media-saver-release-") as temp_dir:
        temporary = Path(temp_dir)
        existing = release_for_tag(tag)
        if existing and not existing["isDraft"]:
            if existing["isPrerelease"]:
                raise ReleaseError(f"{tag} is already published as a prerelease")
            previous = temporary / "published.apk"
            download_apk(existing, tag, previous)
            if verify_apk(previous, tag) != version_code:
                raise ReleaseError(f"Published {tag} has a different versionCode")
            print(f"{tag} is already published with the APK: {existing['url']}")
            return

        if existing and (marker not in existing["body"] or existing["isPrerelease"]):
            raise ReleaseError(f"An unrelated draft already exists for {tag}")

        latest = latest_release()
        if latest:
            previous_tag = latest["tag_name"]
            if release_version <= version(previous_tag):
                raise ReleaseError(f"{tag} must be newer than the current Latest release {previous_tag}")
            previous = temporary / "latest.apk"
            download_apk(latest, previous_tag, previous)
            previous_code = verify_apk(previous, previous_tag)
            if version_code <= previous_code:
                raise ReleaseError(f"versionCode {version_code} must exceed {previous_code} from {previous_tag}")

        apk_candidate = temporary / apk_name(tag)
        shutil.copyfile(apk, apk_candidate)
        apk_digest = file_digest(apk_candidate)

        if not existing:
            notes = (
                f"{marker}\n\n"
                "Android APK for XMediaSaver (Twitter/X video, original photo, and GIF downloader with system Share Sheet integration)."
            )
            gh("release", "create", tag, "--verify-tag", "--draft",
               "--title", f"XMediaSaver {tag}", "--generate-notes", "--notes", notes)

        staged = release_for_tag(tag)
        if not staged or not staged["isDraft"] or marker not in staged["body"]:
            raise ReleaseError(f"Expected an unpublished CI draft for {tag}")
        asset = release_asset(staged, apk_candidate.name)
        if not asset_matches(asset, apk_digest):
            options = ["--clobber"] if asset else []
            gh("release", "upload", tag, str(apk_candidate), *options)

        staged = release_for_tag(tag)
        if not staged or not staged["isDraft"] or marker not in staged["body"]:
            raise ReleaseError(f"Expected an unpublished CI draft for {tag}")
        if not asset_matches(release_asset(staged, apk_candidate.name), apk_digest):
            raise ReleaseError(f"{apk_candidate.name} failed verification while still in draft")

        verify_remote_tag(tag, commit)
        gh("release", "edit", tag, "--draft=false", "--latest", "--verify-tag")

        for _ in range(5):
            latest = latest_release()
            if latest and latest["tag_name"] == tag and asset_matches(
                release_asset(latest, apk_candidate.name), apk_digest
            ):
                print(f"Published Latest {tag}: {latest['html_url']}")
                return
            time.sleep(2)
        raise ReleaseError(f"Published {tag}, but the Latest API did not return the verified APK")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Publish the XMediaSaver APK to GitHub Releases")
    parser.add_argument("tag")
    parser.add_argument("commit")
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    try:
        publish(args.tag, args.commit, args.apk)
    except (ReleaseError, OSError, subprocess.CalledProcessError) as error:
        print(error, file=sys.stderr)
        sys.exit(1)

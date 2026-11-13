#!/usr/bin/env python3
"""
TrailMesh Release Manager
--------------------------
Manages GitHub releases across both:
  - Private source repository: AshishBevinakatti/Mini-project
  - Public distribution repository: AshishBevinakatti/TrailMesh-Releases

Usage:
  python3 scripts/release_manager.py status
  python3 scripts/release_manager.py publish --tag v1.5.0 --name "TrailMesh 1.5.0" --notes "Release notes" --assets dist/trailmesh.apk dist/trailmesh.apk.sha256 dist/update.json
  python3 scripts/release_manager.py sync-to-private [--tag v1.5.0] [--all]
  python3 scripts/release_manager.py verify --tag v1.5.0
"""

import argparse
import json
import mimetypes
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from typing import Dict, List, Optional, Tuple

PRIVATE_REPO = "AshishBevinakatti/Mini-project"
PUBLIC_REPO = "AshishBevinakatti/TrailMesh-Releases"


def get_github_token() -> str:
    """Retrieve GitHub token from environment or ~/.git-credentials."""
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        return token.strip()

    git_cred_path = os.path.expanduser("~/.git-credentials")
    if os.path.exists(git_cred_path):
        with open(git_cred_path, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if "github.com" in line:
                    # format: https://user:token@github.com or https://token@github.com
                    parsed = urllib.parse.urlsplit(line)
                    if parsed.password:
                        return parsed.password
                    if parsed.username and not parsed.password:
                        # username might actually be the token if personal access token
                        return parsed.username

    print("Error: GitHub token not found in GITHUB_TOKEN, GH_TOKEN, or ~/.git-credentials", file=sys.stderr)
    sys.exit(1)


def api_request(
    endpoint: str,
    method: str = "GET",
    token: Optional[str] = None,
    data: Optional[bytes] = None,
    content_type: str = "application/json",
    headers: Optional[Dict[str, str]] = None,
) -> Tuple[int, bytes, Dict[str, str]]:
    """Execute an HTTP request to the GitHub API."""
    url = endpoint if endpoint.startswith("http") else f"https://api.github.com{endpoint}"
    req_headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "TrailMesh-Release-Manager/1.0",
    }
    if token:
        req_headers["Authorization"] = f"Bearer {token}"
    if content_type:
        req_headers["Content-Type"] = content_type
    if headers:
        req_headers.update(headers)

    req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            resp_headers = {k.lower(): v for k, v in resp.headers.items()}
            return resp.status, resp.read(), resp_headers
    except urllib.error.HTTPError as e:
        resp_headers = {k.lower(): v for k, v in e.headers.items()}
        return e.code, e.read(), resp_headers


def get_releases(repo: str, token: str) -> List[dict]:
    """Fetch all releases for a repository."""
    status, body, _ = api_request(f"/repos/{repo}/releases", token=token)
    if status == 200:
        return json.loads(body.decode("utf-8"))
    elif status == 404:
        return []
    else:
        print(f"Warning: Failed to fetch releases for {repo}: HTTP {status} {body.decode('utf-8', errors='replace')}", file=sys.stderr)
        return []


def get_release_by_tag(repo: str, tag: str, token: str) -> Optional[dict]:
    """Fetch a specific release by tag."""
    status, body, _ = api_request(f"/repos/{repo}/releases/tags/{tag}", token=token)
    if status == 200:
        return json.loads(body.decode("utf-8"))
    return None


def create_release(
    repo: str,
    tag: str,
    name: str,
    body: str,
    draft: bool = False,
    prerelease: bool = False,
    token: str = "",
) -> Optional[dict]:
    """Create a new release in the specified repository."""
    payload = json.dumps({
        "tag_name": tag,
        "name": name,
        "body": body,
        "draft": draft,
        "prerelease": prerelease,
    }).encode("utf-8")
    status, resp_body, _ = api_request(
        f"/repos/{repo}/releases",
        method="POST",
        token=token,
        data=payload,
    )
    if status in (200, 201):
        return json.loads(resp_body.decode("utf-8"))
    else:
        print(f"Error creating release in {repo}: HTTP {status} {resp_body.decode('utf-8', errors='replace')}", file=sys.stderr)
        return None


def upload_asset(
    repo: str,
    release_id: int,
    file_path: str,
    asset_name: Optional[str] = None,
    token: str = "",
) -> bool:
    """Upload an asset file to a GitHub release."""
    if not os.path.exists(file_path):
        print(f"Error: Asset file not found: {file_path}", file=sys.stderr)
        return False

    name = asset_name or os.path.basename(file_path)
    file_size = os.path.getsize(file_path)

    # Determine mime type
    content_type, _ = mimetypes.guess_type(file_path)
    if not content_type:
        if name.endswith(".apk"):
            content_type = "application/vnd.android.package-archive"
        elif name.endswith(".sha256"):
            content_type = "text/plain"
        elif name.endswith(".json"):
            content_type = "application/json"
        else:
            content_type = "application/octet-stream"

    upload_url = f"https://uploads.github.com/repos/{repo}/releases/{release_id}/assets?name={urllib.parse.quote(name)}"
    print(f"  Uploading {name} ({file_size} bytes, {content_type}) to {repo}...")

    with open(file_path, "rb") as f:
        file_bytes = f.read()

    status, resp_body, _ = api_request(
        upload_url,
        method="POST",
        token=token,
        data=file_bytes,
        content_type=content_type,
        headers={"Content-Length": str(len(file_bytes))},
    )

    if status in (200, 201):
        print(f"  ✓ Uploaded {name} successfully.")
        return True
    else:
        print(f"  ✗ Upload failed for {name}: HTTP {status} {resp_body.decode('utf-8', errors='replace')}", file=sys.stderr)
        return False


def cmd_status(args, token: str):
    """Display release status and asset parity between private and public repositories."""
    print("Fetching releases from repositories...")
    priv_releases = {r["tag_name"]: r for r in get_releases(PRIVATE_REPO, token)}
    pub_releases = {r["tag_name"]: r for r in get_releases(PUBLIC_REPO, token)}

    all_tags = sorted(set(list(priv_releases.keys()) + list(pub_releases.keys())), reverse=True)

    print("\n" + "=" * 90)
    print(f"{'Tag':<10} | {'Private (Mini-project)':<36} | {'Public (TrailMesh-Releases)':<36}")
    print("=" * 90)

    for tag in all_tags:
        priv_r = priv_releases.get(tag)
        pub_r = pub_releases.get(tag)

        if priv_r:
            priv_assets = len(priv_r.get("assets", []))
            priv_info = f"✓ {priv_r['name'][:22]} ({priv_assets} assets)"
        else:
            priv_info = "✗ Missing"

        if pub_r:
            pub_assets = len(pub_r.get("assets", []))
            pub_info = f"✓ {pub_r['name'][:22]} ({pub_assets} assets)"
        else:
            pub_info = "✗ Missing"

        print(f"{tag:<10} | {priv_info:<36} | {pub_info:<36}")

    print("=" * 90 + "\n")


def cmd_publish(args, token: str):
    """Publish a release to both repositories (or specified target)."""
    tag = args.tag
    name = args.name or f"TrailMesh {tag.lstrip('v')}"
    body = args.notes
    if args.notes_file:
        with open(args.notes_file, "r", encoding="utf-8") as f:
            body = f.read()

    targets = []
    if args.target in ("both", "private"):
        targets.append(PRIVATE_REPO)
    if args.target in ("both", "public"):
        targets.append(PUBLIC_REPO)

    print(f"Preparing to publish release {tag} ('{name}') to: {', '.join(targets)}")

    for repo in targets:
        existing = get_release_by_tag(repo, tag, token)
        if existing:
            print(f"Release {tag} already exists in {repo} (ID: {existing['id']}). Skipping creation.")
            rel = existing
        else:
            print(f"Creating release {tag} in {repo}...")
            rel = create_release(repo, tag, name, body, draft=args.draft, prerelease=args.prerelease, token=token)
            if not rel:
                print(f"Failed to create release in {repo}!", file=sys.stderr)
                continue
            print(f"Created release {tag} in {repo} (ID: {rel['id']}, URL: {rel['html_url']})")

        # Upload assets if provided
        if args.assets:
            existing_asset_names = {a["name"] for a in rel.get("assets", [])}
            for asset_path in args.assets:
                fname = os.path.basename(asset_path)
                if fname in existing_asset_names:
                    print(f"  Asset {fname} already uploaded in {repo}. Skipping.")
                    continue
                upload_asset(repo, rel["id"], asset_path, token=token)


def cmd_sync_to_private(args, token: str):
    """Sync release metadata and assets from public repo to private repo."""
    pub_releases = get_releases(PUBLIC_REPO, token)
    if args.tag:
        pub_releases = [r for r in pub_releases if r["tag_name"] == args.tag]
        if not pub_releases:
            print(f"Error: Tag {args.tag} not found in {PUBLIC_REPO}", file=sys.stderr)
            return

    for pub_rel in pub_releases:
        tag = pub_rel["tag_name"]
        print(f"\nProcessing tag {tag} ('{pub_rel['name']}')...")

        priv_rel = get_release_by_tag(PRIVATE_REPO, tag, token)
        if not priv_rel:
            print(f"Creating release {tag} in {PRIVATE_REPO}...")
            priv_rel = create_release(
                PRIVATE_REPO,
                tag=tag,
                name=pub_rel["name"],
                body=pub_rel.get("body", ""),
                draft=pub_rel.get("draft", False),
                prerelease=pub_rel.get("prerelease", False),
                token=token,
            )
            if not priv_rel:
                print(f"Failed to create release {tag} in {PRIVATE_REPO}", file=sys.stderr)
                continue

        priv_assets = {a["name"]: a for a in priv_rel.get("assets", [])}
        for pub_asset in pub_rel.get("assets", []):
            asset_name = pub_asset["name"]
            if asset_name in priv_assets:
                print(f"  Asset {asset_name} already present in private release.")
                continue

            print(f"  Downloading {asset_name} from {PUBLIC_REPO}...")
            download_url = pub_asset["browser_download_url"]
            tmp_path = f"/tmp/{asset_name}"
            req = urllib.request.Request(download_url, headers={"User-Agent": "TrailMesh-Release-Manager/1.0"})
            with urllib.request.urlopen(req, timeout=60) as resp, open(tmp_path, "wb") as f_out:
                f_out.write(resp.read())

            upload_asset(PRIVATE_REPO, priv_rel["id"], tmp_path, asset_name=asset_name, token=token)
            if os.path.exists(tmp_path):
                os.remove(tmp_path)


def cmd_verify(args, token: str):
    """Verify release and assets exist on both repositories."""
    tag = args.tag
    print(f"Verifying release {tag}...")

    priv_rel = get_release_by_tag(PRIVATE_REPO, tag, token)
    pub_rel = get_release_by_tag(PUBLIC_REPO, tag, token)

    if not priv_rel:
        print(f"✗ Private repository ({PRIVATE_REPO}) is MISSING release {tag}!")
    else:
        priv_assets = [a["name"] for a in priv_rel.get("assets", [])]
        print(f"✓ Private repository ({PRIVATE_REPO}): {priv_rel['name']} | Assets: {priv_assets}")

    if not pub_rel:
        print(f"✗ Public repository ({PUBLIC_REPO}) is MISSING release {tag}!")
    else:
        pub_assets = [a["name"] for a in pub_rel.get("assets", [])]
        print(f"✓ Public repository ({PUBLIC_REPO}): {pub_rel['name']} | Assets: {pub_assets}")


def main():
    parser = argparse.ArgumentParser(description="TrailMesh Dual-Repository Release Manager")
    subparsers = parser.add_subparsers(dest="command", required=True)

    # status
    subparsers.add_parser("status", help="Show release status across both repos")

    # publish
    publish_parser = subparsers.add_parser("publish", help="Publish a release to both repositories")
    publish_parser.add_argument("--tag", required=True, help="Release git tag (e.g. v1.5.0)")
    publish_parser.add_argument("--name", help="Release title (e.g. 'TrailMesh 1.5.0')")
    publish_parser.add_argument("--notes", default="", help="Release notes text")
    publish_parser.add_argument("--notes-file", help="Path to release notes markdown file")
    publish_parser.add_argument("--assets", nargs="*", default=[], help="Asset files to upload")
    publish_parser.add_argument("--target", choices=["both", "private", "public"], default="both", help="Target repos")
    publish_parser.add_argument("--draft", action="store_true", help="Set as draft release")
    publish_parser.add_argument("--prerelease", action="store_true", help="Set as pre-release")

    # sync-to-private
    sync_priv_parser = subparsers.add_parser("sync-to-private", help="Sync release(s) from public to private repo")
    sync_priv_parser.add_argument("--tag", help="Specific tag to sync (default: sync all)")
    sync_priv_parser.add_argument("--all", action="store_true", help="Sync all public releases")

    # verify
    verify_parser = subparsers.add_parser("verify", help="Verify release parity across both repos")
    verify_parser.add_argument("--tag", required=True, help="Release tag to verify (e.g. v1.5.0)")

    args = parser.parse_args()
    token = get_github_token()

    if args.command == "status":
        cmd_status(args, token)
    elif args.command == "publish":
        cmd_publish(args, token)
    elif args.command == "sync-to-private":
        cmd_sync_to_private(args, token)
    elif args.command == "verify":
        cmd_verify(args, token)


if __name__ == "__main__":
    main()

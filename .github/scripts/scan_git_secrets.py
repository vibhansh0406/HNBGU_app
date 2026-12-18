"""Scan all reachable Git blobs and history; print only a generic verdict."""
import base64
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

# Only signatures, never candidate values, are recorded.
JWT = re.compile(rb"eyJ[A-Za-z0-9_-]+\.([A-Za-z0-9_-]+)\.[A-Za-z0-9_-]+")
PEM = re.compile(rb"-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----\s*[A-Za-z0-9+/=\r\n ]{32,}-----END (?:[A-Z0-9]+ )*PRIVATE KEY-----")
SECRET_KEY = re.compile(rb"sb_secret_[A-Za-z0-9_-]{20,}")
KEYSTORE_SUFFIXES = (".jks", ".jceks", ".keystore", ".p12", ".pfx")
KEYSTORE_MAGIC = (bytes.fromhex("feedfeed"), bytes.fromhex("cececece"))


def git(*args):
    return subprocess.check_output(["git", *args], stderr=subprocess.DEVNULL)


def raw_candidate(data, name):
    # JKS/JCEKS binary headers; container names (including PKCS#12); PEM blocks;
    # Supabase service-role JWTs and modern server-only keys inside arbitrary bytes.
    if (data.startswith(KEYSTORE_MAGIC) or name.lower().endswith(KEYSTORE_SUFFIXES)
            or PEM.search(data) or SECRET_KEY.search(data)):
        return True
    for match in JWT.finditer(data):
        payload = match.group(1)
        try:
            claims = json.loads(base64.urlsafe_b64decode(payload + b"=" * (-len(payload) % 4)))
        except (ValueError, UnicodeError):
            continue
        if isinstance(claims, dict) and claims.get("role") == "service_role":
            return True
    return False


def scan_blobs(root):
    """Make every unique historical file object available to directory/archive scan."""
    objects = git("rev-list", "--objects", "--all").splitlines()
    names, candidates = {}, set()
    incomplete = False
    process = subprocess.Popen(["git", "cat-file", "--batch"], stdin=subprocess.PIPE,
                               stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    try:
        for entry in objects:
            oid, _, hint = entry.partition(b" ")
            process.stdin.write(oid + b"\n")
            process.stdin.flush()
            header = process.stdout.readline().split()
            if len(header) != 3 or header[0] != oid:
                raise ValueError("Unable to inspect object")
            data = process.stdout.read(int(header[2]))
            if len(data) != int(header[2]) or process.stdout.read(1) != b"\n":
                raise ValueError("Incomplete object")
            if header[1] != b"blob":
                continue
            key = oid.decode("ascii")
            name = os.fsdecode(hint)
            basename = Path(name).name
            if basename in ("", ".", ".."):
                basename = "blob"
            names[key] = name
            folder = root / key
            folder.mkdir()
            # Materializing raw blobs rather than checking out old revisions avoids
            # executing historical code and gives the scanner access to archives.
            (folder / basename).write_bytes(data)
            if raw_candidate(data, name):
                candidates.add(key)
            # Objects outside Git (LFS) require a separate authenticated retrieval.
            if data.startswith(b"version https://git-lfs.github.com/spec/v1\n"):
                incomplete = True
    finally:
        process.stdin.close()
        process.stdout.close()
        if process.wait() != 0:
            raise ValueError("Object traversal failed")
    return names, candidates, incomplete


def locations_for_blob(oid, fallback_name):
    # Find an actual commit containing the exact blob and its historical path.
    for commit in git("log", "--all", "--format=%H", "--find-object=" + oid).splitlines():
        for entry in git("ls-tree", "-r", "-z", commit.decode("ascii")).split(b"\0"):
            metadata, sep, path = entry.partition(b"\t")
            if sep and metadata.split()[-1] == oid.encode("ascii"):
                return {"file": os.fsdecode(path), "commit": commit.decode("ascii")}
    return {"file": fallback_name, "commit": "unresolved", "object": oid}


def gitleaks(mode, source, report, template):
    command = ["gitleaks", mode, "--config", str(Path(".gitleaks-full.toml").resolve()),
               "--redact=100", "--exit-code=17", "--max-decode-depth=2",
               "--max-archive-depth=3", "--report-format=template",
               "--report-template", str(template), "--report-path", str(report)]
    if mode == "git":
        command.append("--log-opts=--all")
    command.append(str(source))
    # Do not print findings or scanner error payloads to public logs.
    result = subprocess.run(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if result.returncode not in (0, 17):
        raise ValueError("Scanner error")
    findings = json.loads(report.read_text()) if report.exists() else []
    if result.returncode == 17 and not findings:
        raise ValueError("Scanner report unavailable")
    return findings


def encrypt_report(records, tmp):
    passphrase = os.environ.get("PRIVATE_REPORT_PASSPHRASE", "")
    if not records or len(passphrase) < 32 or not os.environ.get("GITHUB_OUTPUT"):
        return
    report = tmp / "locations.json"
    # Only references and object IDs; no matched lines, secrets or PII metadata.
    report.write_text(json.dumps(records, ensure_ascii=True))
    subprocess.run(["gpg", "--batch", "--yes", "--pinentry-mode", "loopback",
                    "--passphrase-fd", "0", "--symmetric", "--cipher-algo", "AES256",
                    "--output", str(Path(os.environ["RUNNER_TEMP"]) / "campusone-secret-scan-locations.gpg"), str(report)],
                   input=passphrase.encode(), stdout=subprocess.DEVNULL,
                   stderr=subprocess.DEVNULL, check=True)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        output.write("encrypted=true\n")


def run():
    os.umask(0o077)
    if git("rev-parse", "--is-shallow-repository").strip() != b"false":
        raise ValueError("Incomplete history")
    with tempfile.TemporaryDirectory(prefix="private-secret-scan-") as directory:
        tmp = Path(directory)
        template = tmp / "references.tmpl"
        template.write_text('[{{ range $i, $f := . }}{{ if $i }},{{ end }}'
                            '{"file":{{ toJson $f.File }},"commit":{{ toJson $f.Commit }}}'
                            '{{ end }}]')
        findings = gitleaks("git", Path.cwd(), tmp / "git.json", template)
        root = tmp / "objects"
        root.mkdir()
        names, candidates, incomplete = scan_blobs(root)
        for finding in gitleaks("dir", root, tmp / "blobs.json", template):
            # Directory reports use materialized paths; resolve them to Git refs.
            parts = re.split(r"[/\\!]", finding["file"])
            key = next((part for part in parts if part in names), None)
            if key is None:
                raise ValueError("Unmapped blob finding")
            candidates.add(key)
        findings.extend(locations_for_blob(key, names[key]) for key in sorted(candidates))
        encrypt_report(findings, tmp)
        if incomplete:
            print("Secret scan incomplete: external LFS objects require separate verification.")
            return 2
        if findings:
            print("Secret scan requires private review: potential credential material detected.")
            return 17
        print("Secret scan passed for reachable Git history and file objects.")
        return 0


if __name__ == "__main__":
    try:
        sys.exit(run())
    except Exception:
        print("Secret scan incomplete: scanner or repository coverage error.")
        sys.exit(2)

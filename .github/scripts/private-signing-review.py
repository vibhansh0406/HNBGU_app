"""Private supplemental review of historic Android debug signing containers."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

def git(*args):
    return subprocess.check_output(["git", *args], stderr=subprocess.DEVNULL)

def inspect():
    os.umask(0o077)
    config = Path(".github/workflows/build.yml").read_text()
    pin = re.search(r'EXPECTED_SHA256="([0-9a-fA-F]{64})"', config)
    if not pin:
        raise ValueError("Pinned certificate unavailable")
    expected = pin.group(1).lower()
    records = []
    with tempfile.TemporaryDirectory(prefix="signing-review-") as directory:
        temp = Path(directory)
        for item in git("rev-list", "--objects", "--all").splitlines():
            oid, _, name = item.partition(b" ")
            if not name.lower().endswith((b".keystore", b".jks", b".jceks", b".p12", b".pfx")):
                continue
            key = temp / "container"
            key.write_bytes(git("cat-file", "blob", oid.decode("ascii")))
            # The standard Android debug keystore alias/password are public defaults.
            result = subprocess.run(["keytool", "-exportcert", "-keystore", str(key),
                                     "-alias", "androiddebugkey", "-storepass", "android"],
                                    stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, check=False)
            verdict = "unable_to_verify"
            if result.returncode == 0 and result.stdout:
                verdict = ("matches_current_pinned_certificate" if
                           hashlib.sha256(result.stdout).hexdigest() == expected else
                           "differs_from_current_pinned_certificate")
            # Only location metadata and the equality classification; no fingerprints or key contents.
            records.append({"file": os.fsdecode(name),
                            "object": oid.decode("ascii"), "verdict": verdict})
            key.unlink()
        report = temp / "metadata.json"
        report.write_text(json.dumps(records, ensure_ascii=True))
        subprocess.run(["openssl", "cms", "-encrypt", "-aes-256-gcm", "-binary",
                        "-in", str(report), "-outform", "DER", "-out",
                        str(Path(os.environ["RUNNER_TEMP"]) / "signing-review.cms"),
                        ".github/scan-review-public.crt"], stdout=subprocess.DEVNULL,
                       stderr=subprocess.DEVNULL, check=True)
    print("Supplementary review completed; encrypted metadata only.")

if __name__ == "__main__":
    try:
        inspect()
    except Exception:
        print("Supplementary review incomplete.")
        raise SystemExit(2)

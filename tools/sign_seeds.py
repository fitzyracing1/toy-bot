#!/usr/bin/env python3
"""Sign Toy Bot seeds and rebuild the lock file and trusted-key list.

Usage:
  python3 tools/sign_seeds.py keygen PATH          # new Ed25519 key, file mode 0600, never printed
  python3 tools/sign_seeds.py sign --key PATH [--name "Key name"]
  python3 tools/sign_seeds.py check               # verify every seed against seeds.lock

Seeds live in android/app/src/main/assets/seeds/*.seed.json.

Signature = Ed25519 over  b"toy-bot-seed-v1\\0" + canonical_json(seed without "signature").
Lock pin  = sha256 of canonical_json(whole seed, signature included), plus version and signer.
Canonical JSON = keys sorted, no whitespace, UTF-8, integers only (no floats).
The Kotlin app (SeedCrypto.kt / CanonicalJson.kt) checks exactly the same bytes.

Needs: pip install cryptography
"""
import argparse
import base64
import hashlib
import json
import os
import sys
from pathlib import Path

from cryptography.hazmat.primitives import serialization as ser
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "android" / "app" / "src" / "main" / "assets"
SEEDS = ASSETS / "seeds"
LOCK = ASSETS / "seeds.lock.json"
KEYS = ASSETS / "trusted_keys.json"
DOMAIN = b"toy-bot-seed-v1\x00"


def canonical(obj) -> bytes:
    def walk(v):
        if isinstance(v, float):
            raise SystemExit("floats are not allowed in seeds")
        if isinstance(v, dict):
            for x in v.values():
                walk(x)
        elif isinstance(v, list):
            for x in v:
                walk(x)
    walk(obj)
    return json.dumps(obj, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def fingerprint(pub_raw: bytes) -> str:
    return "ed25519:" + hashlib.sha256(pub_raw).hexdigest()[:16]


def load_key(path: Path) -> Ed25519PrivateKey:
    if path.stat().st_mode & 0o077:
        raise SystemExit(f"{path} is readable by others; run chmod 600 {path}")
    key = ser.load_pem_private_key(path.read_bytes(), password=None)
    if not isinstance(key, Ed25519PrivateKey):
        raise SystemExit("not an Ed25519 key")
    return key


def cmd_keygen(a):
    p = Path(a.path)
    if p.exists():
        raise SystemExit(f"refusing to overwrite {p}")
    p.parent.mkdir(parents=True, exist_ok=True)
    os.chmod(p.parent, 0o700)
    key = Ed25519PrivateKey.generate()
    pem = key.private_bytes(ser.Encoding.PEM, ser.PrivateFormat.PKCS8, ser.NoEncryption())
    fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "wb") as fh:
        fh.write(pem)
    pub = key.public_key().public_bytes(ser.Encoding.Raw, ser.PublicFormat.Raw)
    print(f"wrote private key to {p} (mode 600). Public key fingerprint: {fingerprint(pub)}")


def cmd_sign(a):
    key = load_key(Path(a.key))
    pub = key.public_key().public_bytes(ser.Encoding.Raw, ser.PublicFormat.Raw)
    pub_b64 = base64.b64encode(pub).decode()
    fp = fingerprint(pub)
    lock = {"lock_version": 1, "seeds": {}}
    for f in sorted(SEEDS.glob("*.seed.json")):
        doc = json.loads(f.read_text(encoding="utf-8"))
        doc.pop("signature", None)
        sig = key.sign(DOMAIN + canonical(doc))
        doc["signature"] = {"algorithm": "ed25519", "public_key": pub_b64,
                            "value": base64.b64encode(sig).decode()}
        f.write_text(json.dumps(doc, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        lock["seeds"][doc["id"]] = {"version": doc["version"], "signer": fp,
                                    "sha256": hashlib.sha256(canonical(doc)).hexdigest(),
                                    "file": f.name}
        print(f"signed {doc['id']}")
    LOCK.write_text(json.dumps(lock, indent=2) + "\n", encoding="utf-8")
    KEYS.write_text(json.dumps({"keys_version": 1, "keys": [
        {"fingerprint": fp, "public_key": pub_b64, "name": a.name}]}, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {LOCK.name} and {KEYS.name} for signer {fp}")


def cmd_check(a):
    lock = json.loads(LOCK.read_text(encoding="utf-8"))["seeds"]
    bad = 0
    for f in sorted(SEEDS.glob("*.seed.json")):
        doc = json.loads(f.read_text(encoding="utf-8"))
        sig = doc.get("signature") or {}
        body = {k: v for k, v in doc.items() if k != "signature"}
        try:
            Ed25519PublicKey.from_public_bytes(base64.b64decode(sig["public_key"])).verify(
                base64.b64decode(sig["value"]), DOMAIN + canonical(body))
            ok = lock.get(doc["id"], {}).get("sha256") == hashlib.sha256(canonical(doc)).hexdigest()
        except Exception:
            ok = False
        print(("ok   " if ok else "FAIL ") + f.name)
        bad += not ok
    sys.exit(1 if bad else 0)


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    k = sub.add_parser("keygen"); k.add_argument("path"); k.set_defaults(f=cmd_keygen)
    s = sub.add_parser("sign"); s.add_argument("--key", required=True)
    s.add_argument("--name", default="Parent key"); s.set_defaults(f=cmd_sign)
    c = sub.add_parser("check"); c.set_defaults(f=cmd_check)
    a = ap.parse_args(); a.f(a)


if __name__ == "__main__":
    main()

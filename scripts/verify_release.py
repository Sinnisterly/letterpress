#!/usr/bin/env python3
"""Check the build's identity, signer and native pages before exporting release files."""

import argparse
import hashlib
import os
import re
import shutil
import struct
import subprocess
import sys
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.alkeyboard"
APK_CERT = (ROOT / "release/github-signing-cert.sha256").read_text().strip().lower()
BUNDLETOOL_SHA256 = "a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29"
ANDROID = "{http://schemas.android.com/apk/res/android}"
PAGE_SIZE = 16384


class ReleaseError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise ReleaseError(message)


def sha256(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest() if hasattr(hashlib, "file_digest") else _digest(source)


def _digest(source):
    digest = hashlib.sha256()
    for chunk in iter(lambda: source.read(1024 * 1024), b""):
        digest.update(chunk)
    return digest.hexdigest()


def read_version(path=ROOT / "version.properties"):
    data = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, sep, value = line.partition("=")
        require(sep and key not in data, "Invalid version.properties")
        data[key] = value.strip()
    name, code = data.get("versionName", ""), data.get("versionCode", "")
    require(re.fullmatch(r"\d+\.\d+\.\d+", name) is not None, "versionName must be MAJOR.MINOR.PATCH")
    require(code.isascii() and code.isdecimal() and 0 < int(code) <= 2100000000, "Invalid versionCode")
    return name, int(code)


def normalize_cert(text):
    clean = text.replace(":", "").strip().lower()
    require(re.fullmatch(r"[0-9a-f]{64}", clean) is not None, "Expected a SHA-256 certificate fingerprint")
    return clean


def run(*args):
    result = subprocess.run([str(arg) for arg in args], stdout=subprocess.PIPE,
                            stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
    require(result.returncode == 0, f"{Path(str(args[0])).name} failed:\n{result.stdout[-3000:]}")
    return result.stdout


def java_tool(name):
    suffix = ".exe" if os.name == "nt" else ""
    home = os.environ.get("JAVA_HOME")
    path = Path(home) / "bin" / (name + suffix) if home else None
    if path and path.is_file():
        return path
    found = shutil.which(name)
    require(found is not None, f"Install JDK 21 and set JAVA_HOME ({name} missing)")
    return found


def sdk_tool(name, sdk, version):
    tools = sdk / "build-tools" / version
    if name == "apksigner":
        jar = tools / "lib" / "apksigner.jar"
        require(jar.is_file(), f"Missing SDK build-tools {version}: {jar}")
        return [java_tool("java"), "-jar", jar]
    suffix = ".exe" if os.name == "nt" else ""
    path = tools / (name + suffix)
    require(path.is_file(), f"Missing SDK build-tools {version}: {path}")
    return [path]


def parse_apk_identity(output):
    package_line = next((line for line in output.splitlines() if line.startswith("package:")), "")
    fields = dict(re.findall(r"(\w+)='([^']*)'", package_line))
    target = re.search(r"^targetSdkVersion:'(\d+)'", output, re.M)
    minimum = re.search(r"^(?:minSdkVersion|sdkVersion):'(\d+)'", output, re.M)
    require(fields.get("versionCode", "").isdigit() and target and minimum, "APK manifest metadata could not be read")
    return {
        "package": fields.get("name"), "code": int(fields["versionCode"]),
        "version": fields.get("versionName"), "target": int(target.group(1)), "min": int(minimum.group(1)),
        "debuggable": "application-debuggable" in output, "test_only": "application-testOnly" in output,
    }


def check_identity(identity, version):
    name, code = version
    require(identity.get("package") == PACKAGE, "Package ID changed or a test suffix was used")
    require(identity.get("version") == name and identity.get("code") == code, "Build version does not match version.properties")
    require(identity.get("min") == 29 and identity.get("target", 0) >= 36, "Unexpected Android API levels")
    require(not identity.get("debuggable") and not identity.get("test_only"), "Debuggable/test-only builds cannot be released")


def check_elf(name, data):
    require(len(data) >= 64 and data[:6] == b"\x7fELF\x02\x01", f"{name}: expected a little-endian 64-bit ELF")
    try:
        machine = struct.unpack_from("<H", data, 18)[0]
        require(machine == 183, f"{name}: expected ARM64")
        table = struct.unpack_from("<Q", data, 32)[0]
        entry_size, count = struct.unpack_from("<HH", data, 54)
        require(entry_size >= 56 and count > 0 and table + entry_size * count <= len(data), f"{name}: invalid program headers")
        loads = 0
        for i in range(count):
            pos = table + i * entry_size
            kind, _, offset, address, _, file_size, _, alignment = struct.unpack_from("<IIQQQQQQ", data, pos)
            if kind != 1:
                continue
            loads += 1
            require(offset <= len(data) and file_size <= len(data) - offset, f"{name}: invalid load segment")
            require(alignment >= PAGE_SIZE and alignment & (alignment - 1) == 0 and offset % PAGE_SIZE == address % PAGE_SIZE,
                    f"{name}: native load segment not 16 KB aligned")
        require(loads > 0, f"{name}: missing ELF load segments")
    except struct.error as exc:
        raise ReleaseError(f"{name}: damaged ELF header") from exc


def check_native_entries(path, prefix):
    with zipfile.ZipFile(path) as archive:
        entries = archive.namelist()
        require(len(entries) == len(set(entries)), "Archive contains duplicate entry names")
        if prefix == "base/lib/":
            # A bundle may gain feature modules later. Check their runtime libraries as well.
            libs = [name for name in entries if re.fullmatch(r"[^/]+/lib/[^/]+/[^/]+[.]so", name)]
        else:
            libs = [name for name in entries if name.startswith(prefix) and name.endswith(".so")]
        require(libs, "No native libraries found")
        for name in libs:
            require(name.split("/")[-2] == "arm64-v8a", f"Unexpected ABI: {name}")
            check_elf(name, archive.read(name))
        return len(libs)


def check_apk(path, expected_cert, version, sdk, build_tools):
    signer = run(*sdk_tool("apksigner", sdk, build_tools), "verify", "--verbose", "--print-certs", path)
    digests = re.findall(r"Signer #\d+ certificate SHA-256 digest:\s*([a-fA-F0-9:]+)", signer)
    require(len(digests) == 1 and normalize_cert(digests[0]) == expected_cert, "APK certificate does not match the expected signing key")
    require("Verified using v2 scheme (APK Signature Scheme v2): true" in signer, "APK is missing v2 signature verification")
    badging = run(*sdk_tool("aapt2", sdk, build_tools), "dump", "badging", path)
    identity = parse_apk_identity(badging)
    manifest = run(*sdk_tool("aapt2", sdk, build_tools), "dump", "xmltree", "--file", "AndroidManifest.xml", path)
    identity["test_only"] = identity["test_only"] or bool(re.search(r"android:testOnly[^\n]*=(?:true|0xffffffff)", manifest))
    check_identity(identity, version)
    run(*sdk_tool("zipalign", sdk, build_tools), "-c", "-P", "16", "4", path)
    return check_native_entries(path, "lib/")


def bundletool(jar, *args):
    require(jar.is_file() and sha256(jar) == BUNDLETOOL_SHA256, "Bundletool 1.18.3 JAR is missing or has the wrong checksum")
    return run(java_tool("java"), "-jar", jar, *args)


def check_bundle(path, expected_cert, version, jar):
    report = run(java_tool("jarsigner"), "-J-Duser.language=en", "-J-Duser.country=US", "-verify", path)
    require("jar verified" in report.lower() and "unsigned entries" not in report.lower(), "AAB is unsigned or partly unsigned")
    certs = run(java_tool("keytool"), "-J-Duser.language=en", "-J-Duser.country=US", "-printcert", "-jarfile", path)
    digests = re.findall(r"SHA256:\s*([a-fA-F0-9:]+)", certs)
    require(len(digests) == 1 and normalize_cert(digests[0]) == expected_cert, "AAB certificate does not match expected upload certificate")
    bundletool(jar, "validate", "--bundle=" + str(path))
    manifest_output = bundletool(jar, "dump", "manifest", "--bundle=" + str(path), "--module=base")
    first = manifest_output.find("<manifest")
    last = manifest_output.rfind("</manifest>")
    require(first >= 0 and last >= first, "AAB manifest XML could not be read")
    manifest = ET.fromstring(manifest_output[first:last + len("</manifest>")])
    sdk = manifest.find("uses-sdk")
    app = manifest.find("application")
    require(sdk is not None and app is not None, "AAB manifest is incomplete")
    identity = {
        "package": manifest.get("package"), "code": int(manifest.get(ANDROID + "versionCode", "0")),
        "version": manifest.get(ANDROID + "versionName"), "target": int(sdk.get(ANDROID + "targetSdkVersion", "0")),
        "min": int(sdk.get(ANDROID + "minSdkVersion", "0")), "debuggable": app.get(ANDROID + "debuggable") == "true",
        "test_only": app.get(ANDROID + "testOnly") == "true",
    }
    check_identity(identity, version)
    config = bundletool(jar, "dump", "config", "--bundle=" + str(path))
    require("PAGE_ALIGNMENT_16K" in config, "AAB does not request 16 KB native library ZIP alignment")
    return check_native_entries(path, "base/lib/")


def publish_artifact(source, output, name, expected_digest=None):
    output.mkdir(parents=True, exist_ok=True)
    result = output / name
    checksum = output / (name + ".sha256")
    require(not result.exists() and not checksum.exists(), "Output already exists; choose a new empty output directory")
    # Exclusive creation prevents accidental replacement of an earlier verified release.
    created = []
    try:
        with result.open("xb") as dest:
            created.append(result)
            with source.open("rb") as src:
                shutil.copyfileobj(src, dest)
        digest = sha256(result)
        require(expected_digest is None or digest == expected_digest, "Artifact changed after verification")
        with checksum.open("x", encoding="ascii", newline="\n") as out:
            created.append(checksum)
            out.write(f"{digest}  {name}\n")
    except Exception:
        for path in created:
            path.unlink(missing_ok=True)
        raise
    return result


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("channel", choices=("github", "play", "test-apk", "test-bundle"))
    parser.add_argument("--input", required=True, type=Path, help="Built APK or AAB")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--certificate", help="Expected Play upload or disposable test certificate SHA-256")
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"))
    parser.add_argument("--build-tools", default="36.0.0")
    parser.add_argument("--bundletool", type=Path)
    parser.add_argument("--expected-version", help="Confirm intended version name")
    args = parser.parse_args(argv)
    try:
        source = args.input.resolve()
        require(source.is_file(), "Build artifact does not exist")
        version = read_version()
        require(args.expected_version is None or args.expected_version == version[0], "Requested version does not match version.properties")
        if args.channel == "github":
            require(args.certificate is None, "GitHub releases must use the certificate from v1.0.0")
            expected = normalize_cert(APK_CERT)
        else:
            require(args.certificate, "Supply the expected public certificate SHA-256")
            expected = normalize_cert(args.certificate)
        original_digest = sha256(source)
        apk = args.channel in ("github", "test-apk")
        require(source.suffix.lower() == (".apk" if apk else ".aab"), "Wrong build artifact type")
        if apk:
            require(args.sdk is not None, "Set ANDROID_HOME or pass --sdk")
            libs = check_apk(source, expected, version, args.sdk, args.build_tools)
        else:
            require(args.bundletool is not None, "Pass the pinned bundletool JAR with --bundletool")
            libs = check_bundle(source, expected, version, args.bundletool)
        label = "letterpress-test" if args.channel.startswith("test-") else "letterpress"
        name = f"{label}-v{version[0]}{source.suffix.lower()}"
        result = publish_artifact(source, args.out, name, original_digest)
        print(f"Verified {result.name}: {libs} native libraries, signer {expected}, SHA-256 {sha256(result)}")
        return 0
    except (ReleaseError, OSError, ValueError, zipfile.BadZipFile, ET.ParseError) as exc:
        print(f"Release verification failed: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())

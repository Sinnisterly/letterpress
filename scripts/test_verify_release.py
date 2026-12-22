import hashlib
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

from verify_release import (
    ReleaseError, APK_CERT, check_elf, check_native_entries, check_identity,
    read_version, parse_apk_identity, normalize_cert, publish_artifact,
)


def elf(alignment=16384, offset=0, vaddr=0):
    header = bytearray(120)
    header[:16] = b"\x7fELF\x02\x01\x01" + b"\0" * 9
    struct.pack_into("<HHIQQQIHHHHHH", header, 16, 3, 183, 1, 0, 64, 0, 0, 64, 56, 1, 0, 0, 0)
    struct.pack_into("<IIQQQQQQ", header, 64, 1, 5, offset, vaddr, 0, 0, 0, alignment)
    return bytes(header)


class ReleaseChecks(unittest.TestCase):
    def test_version_file_is_valid_and_names_are_strict(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "version.properties"
            p.write_text("versionName=1.1.0\nversionCode=2\n")
            self.assertEqual(read_version(p), ("1.1.0", 2))
            p.write_text("versionName=../secret\nversionCode=2\n")
            with self.assertRaises(ReleaseError):
                read_version(p)
            p.write_text("versionName=1.1.0\nversionCode=0\n")
            with self.assertRaises(ReleaseError):
                read_version(p)

    def test_legacy_certificate_fingerprint_is_exact(self):
        self.assertEqual(APK_CERT, "55cca8d0a7566c53df50d8c44bf17cca7303b0bb8b642a371ec95fdc8357dee3")
        self.assertEqual(normalize_cert("AA:" * 31 + "AA"), "aa" * 32)
        with self.assertRaises(ReleaseError):
            normalize_cert("not a thumbprint")

    def test_elf_alignment_and_congruence_are_checked(self):
        check_elf("good.so", elf())
        with self.assertRaises(ReleaseError):
            check_elf("old.so", elf(4096))
        with self.assertRaises(ReleaseError):
            check_elf("bad-offset.so", elf(16384, 1, 2))
        with self.assertRaises(ReleaseError):
            check_elf("broken.so", b"not ELF")

    def test_native_archive_rejects_missing_or_unaligned_libraries(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp)/"sample.apk"
            for name, blob in [
                ("lib/arm64-v8a/libok.so", elf()),
                ("lib/arm64-v8a/libbad.so", elf(4096)),
                ("assets/no-native.txt", b"empty")
            ]:
                with zipfile.ZipFile(p, "w") as z:
                    z.writestr(name, blob)
                if name.endswith("libok.so"):
                    self.assertEqual(check_native_entries(p, "lib/"), 1)
                else:
                    with self.assertRaises(ReleaseError):
                        check_native_entries(p, "lib/")

    def test_bundle_checks_native_libraries_in_feature_modules(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "sample.aab"
            with zipfile.ZipFile(p, "w") as archive:
                archive.writestr("base/lib/arm64-v8a/base.so", elf())
                archive.writestr("extra/lib/arm64-v8a/feature.so", elf(4096))
            with self.assertRaises(ReleaseError):
                check_native_entries(p, "base/lib/")

    def test_package_version_and_target_must_match(self):
        identity = parse_apk_identity("package: name='com.alkeyboard' versionCode='2' versionName='1.1.0'\nminSdkVersion:'29'\ntargetSdkVersion:'37'\n")
        check_identity(identity, ("1.1.0", 2))
        for changed in [
            identity | {"package": "com.alkeyboard.test"},
            identity | {"code": 1},
            identity | {"target": 35},
            identity | {"debuggable": True},
            identity | {"test_only": True},
        ]:
            with self.assertRaises(ReleaseError):
                check_identity(changed, ("1.1.0", 2))

    def test_published_artifact_has_digest_and_never_overwrites(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root/"source.apk"
            source.write_bytes(b"sample")
            output = root/"artifacts"
            result = publish_artifact(source, output, "letterpress-v1.1.0.apk")
            self.assertEqual(result.read_bytes(), b"sample")
            self.assertEqual(
                result.with_suffix(".apk.sha256").read_text(),
                hashlib.sha256(b"sample").hexdigest()+"  letterpress-v1.1.0.apk\n",
            )
            with self.assertRaises(ReleaseError):
                publish_artifact(source, output, result.name)

    def test_copy_rejects_changed_source_and_removes_partial_artifact(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            source = root / "source.apk"
            source.write_bytes(b"changed")
            output = root / "artifacts"
            with self.assertRaises(ReleaseError):
                publish_artifact(source, output, "letterpress-v1.1.0.apk", hashlib.sha256(b"verified").hexdigest())
            self.assertEqual(list(output.iterdir()), [])


if __name__ == "__main__":
    unittest.main()

"""Check the private-draft guard without publishing a GitHub release."""

import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from verify_focus_release import verify


class ReleaseGuardTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.args = ("v1.focus.1", "a" * 40, "42", 1)
        self.apk = self.root / "BiliPai-Focus-1.focus.1.apk"
        self.apk.write_bytes(b"test-apk")
        self.proof = self.root / "build-provenance.intoto.jsonl"
        self.proof.write_bytes(b"test-bundle")
        self.metadata = {
            "appId": "com.android.purebilibili.focus",
            "versionName": "1.focus.1",
            "versionCode": 1,
            "releaseTag": self.args[0],
            "gitRef": "refs/tags/" + self.args[0],
            "gitCommitSha": self.args[1],
            "workflowRunId": self.args[2],
            "artifacts": [{"name": self.apk.name, "sha256": self.sha(self.apk),
                           "sizeBytes": self.apk.stat().st_size}],
        }
        self.evidence = {
            "attestationId": "12",
            "attestationUrl": "https://github.com/AIALRA-0/BiliPai_Focus/attestations/12",
            "bundleFileName": self.proof.name,
            "bundleSha256": self.sha(self.proof),
            "predicateType": "https://slsa.dev/provenance/v1",
        }
        (self.root / "checksums.txt").write_text(f"{self.sha(self.apk)}  {self.apk.name}\n", encoding="utf-8")

    @staticmethod
    def sha(file):
        return hashlib.sha256(file.read_bytes()).hexdigest()

    def release(self):
        for name, payload in (("build-metadata.json", self.metadata),
                              ("verification-metadata.json", self.evidence)):
            (self.root / name).write_text(json.dumps(payload), encoding="utf-8")
        return {
            "tag_name": self.args[0],
            "prerelease": False,
            "assets": [
                {"state": "uploaded", "name": p.name, "size": p.stat().st_size, "digest": "sha256:" + self.sha(p)}
                for p in self.root.iterdir()
            ],
        }

    def test_complete_release(self):
        verify(self.root, self.release(), *self.args)

    def test_rejects_incomplete_or_different_upload(self):
        for field, value in (("state", "new"), ("digest", None), ("size", 0)):
            with self.subTest(field=field), self.assertRaises(SystemExit):
                data = self.release()
                data["assets"][0][field] = value
                verify(self.root, data, *self.args)

    def test_rejects_wrong_file_set(self):
        data = self.release()
        data["assets"].pop()
        with self.assertRaises(SystemExit):
            verify(self.root, data, *self.args)
        (self.root / "dev.apk").write_bytes(b"extra")
        with self.assertRaises(SystemExit):
            verify(self.root, self.release(), *self.args)

    def test_rejects_mismatched_source_even_if_upload_matches(self):
        for field in ("workflowRunId", "gitRef", "gitCommitSha", "versionCode", "appId", "versionName"):
            with self.subTest(field=field), self.assertRaises(SystemExit):
                old = self.metadata[field]
                self.metadata[field] = "wrong"
                data = self.release()
                self.metadata[field] = old
                verify(self.root, data, *self.args)

    def test_rejects_other_apk_or_attestation(self):
        self.apk.write_bytes(b"edited-apk")
        with self.assertRaises(SystemExit):
            verify(self.root, self.release(), *self.args)
        self.apk.write_bytes(b"test-apk")
        self.evidence["attestationId"] = "13"
        with self.assertRaises(SystemExit):
            verify(self.root, self.release(), *self.args)
        self.evidence["attestationId"] = "12"
        self.proof.write_bytes(b"edited-bundle")
        with self.assertRaises(SystemExit):
            verify(self.root, self.release(), *self.args)

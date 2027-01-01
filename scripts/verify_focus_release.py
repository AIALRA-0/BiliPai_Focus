"""Verify the complete Focus release before GitHub locks its attachments."""

import argparse
import hashlib
import json
from pathlib import Path


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def require(condition, reason):
    if not condition:
        raise SystemExit(reason)


def verify(directory, release, tag, commit, run_id, version_code):
    require(release["tag_name"] == tag and not release["prerelease"], "Wrong release tag or channel")
    version = tag.removeprefix("v")
    apk = directory / f"BiliPai-Focus-{version}.apk"
    bundle = directory / "build-provenance.intoto.jsonl"
    expected = {apk.name, bundle.name, "checksums.txt", "build-metadata.json", "verification-metadata.json"}
    require({p.name for p in directory.iterdir()} == expected, "Unexpected local release files")
    assets = release["assets"]
    require(len(assets) == len(expected) and {a["name"] for a in assets} == expected,
            "Missing, extra or duplicate GitHub release attachments")
    for asset in assets:
        path = directory / asset["name"]
        require(asset["state"] == "uploaded" and asset["size"] == path.stat().st_size > 0,
                f"Upload incomplete for {path.name}")
        require(asset.get("digest") == f"sha256:{digest(path)}", f"GitHub digest mismatch for {path.name}")

    metadata = json.loads((directory / "build-metadata.json").read_text(encoding="utf-8"))
    require(metadata["appId"] == "com.android.purebilibili.focus" and
            metadata["versionName"] == version and metadata["versionCode"] == version_code and
            metadata["releaseTag"] == tag and
            metadata["gitRef"] == f"refs/tags/{tag}" and metadata["gitCommitSha"] == commit and
            metadata["workflowRunId"] == run_id, "Build metadata does not identify this release")
    sha = digest(apk)
    require(metadata["artifacts"] == [{"name": apk.name, "sha256": sha, "sizeBytes": apk.stat().st_size}],
            "Build metadata does not identify this APK")
    require((directory / "checksums.txt").read_text(encoding="utf-8").split() == [sha, apk.name],
            "APK checksum mismatch")
    evidence = json.loads((directory / "verification-metadata.json").read_text(encoding="utf-8"))
    require(evidence["bundleFileName"] == bundle.name and evidence["bundleSha256"] == digest(bundle),
            "Provenance bundle digest mismatch")
    attestation_id = str(evidence["attestationId"])
    require(attestation_id.isdecimal() and evidence["attestationUrl"] ==
            f"https://github.com/AIALRA-0/BiliPai_Focus/attestations/{attestation_id}" and
            evidence["predicateType"] == "https://slsa.dev/provenance/v1",
            "Provenance link or predicate type does not identify a Focus build")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("release_json", type=Path)
    parser.add_argument("tag")
    parser.add_argument("commit")
    parser.add_argument("run_id")
    parser.add_argument("version_code", type=int)
    args = parser.parse_args()
    verify(args.directory, json.loads(args.release_json.read_text(encoding="utf-8")),
           args.tag, args.commit, args.run_id, args.version_code)

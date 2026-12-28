# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/28 09:30
# @version 2.11.5
# @description 使用独立可信公钥验证候选签名与中央仓库待发布制品。
"""核对候选分离签名或指定的 Central 待发布部署，不上传制品。"""

import argparse
import base64
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import quote

try:
    import release_gate as gate
    from recycle import RecycledTemporaryDirectory
except ModuleNotFoundError:
    from scripts import release_gate as gate
    from scripts.recycle import RecycledTemporaryDirectory

CENTRAL_API = "https://central.sonatype.com/api/v1/publisher"
FINGERPRINT = re.compile(r"[0-9A-F]{40}|[0-9A-F]{64}")
DEPLOYMENT_ID = re.compile(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")
UNTRUSTED_STATUS = {"BADSIG", "ERRSIG", "NO_PUBKEY", "EXPKEYSIG", "EXPSIG", "REVKEYSIG",
                    "KEYEXPIRED", "SIGEXPIRED", "KEYREVOKED", "NODATA", "FAILURE", "ERROR"}


class TrustedSigner:
    """在隔离环境中核对分离签名及签名者的主钥完整指纹。"""

    def __init__(self, keyring, fingerprint):
        if not keyring or not fingerprint:
            raise gate.GateError("缺少验签配置：需要 RELEASE_GPG_KEYRING 与 RELEASE_GPG_FINGERPRINT")
        self.keyring = Path(keyring).resolve()
        self.fingerprint = fingerprint.strip().upper()
        if not self.keyring.is_file() or not self.keyring.stat().st_size:
            raise gate.GateError("可信公钥环缺失或为空，请用 gpg --export 导出公钥环")
        if not FINGERPRINT.fullmatch(self.fingerprint):
            raise gate.GateError("可信签名者必须配置完整主钥指纹")

    def verify(self, home, artifact, signature):
        if not artifact.is_file() or not artifact.stat().st_size or not signature.is_file() or not signature.stat().st_size:
            raise gate.GateError(f"缺少待验制品或分离签名：{artifact.name}")
        try:
            result = subprocess.run(
                ["gpg", "--no-options", "--batch", "--homedir", str(home), "--no-default-keyring",
                 "--keyring", str(self.keyring), "--no-auto-key-retrieve", "--no-auto-check-trustdb",
                 "--trust-model", "always", "--weak-digest", "SHA1", "--status-fd", "1",
                 "--verify", "--", str(signature.resolve()), str(artifact.resolve())],
                capture_output=True, encoding="utf-8", errors="replace", timeout=30, check=False)
        except (OSError, subprocess.TimeoutExpired) as error:
            raise gate.GateError("无法运行 GnuPG 验签，请确认 gpg 可用") from error
        records = [line.split()[1:] for line in result.stdout.splitlines() if line.startswith("[GNUPG:] ")]
        valid = [row for row in records if row and row[0] == "VALIDSIG"]
        if (result.returncode != 0 or any(row and row[0] in UNTRUSTED_STATUS for row in records)
                or len(valid) != 1 or len(valid[0]) < 10):
            raise gate.GateError(f"制品分离签名无效：{artifact.name}")
        primary = valid[0][10] if len(valid[0]) > 10 else valid[0][1]
        if primary.upper() != self.fingerprint:
            raise gate.GateError(f"制品签名者与可信主钥指纹不一致：{artifact.name}")


def verify_local(base, suffixes, signer):
    """核对固定文件前缀下的每个制品，拒绝缺失或空签名。"""
    with RecycledTemporaryDirectory(prefix="dusk-gpg-") as directory:
        for suffix in suffixes:
            signer.verify(directory, Path(str(base) + suffix), Path(str(base) + suffix + ".asc"))


def verify_staging(paths, version, deployment, user, password, signer):
    """读取特定已验证部署，逐字节核对双库并验证其远端签名。"""
    if not DEPLOYMENT_ID.fullmatch(deployment):
        raise gate.GateError("Central 部署标识格式非法")
    if not user or not password:
        raise gate.GateError("缺少 Central 读取令牌：需要 MAVEN_USERNAME 与 MAVEN_PASSWORD")
    auth = base64.b64encode(f"{user}:{password}".encode()).decode("ascii")
    headers = {"Authorization": "Bearer " + auth}
    try:
        status = json.loads(gate.artifact_data(f"{CENTRAL_API}/status?id={deployment}", headers, method="POST"))
    except (json.JSONDecodeError, UnicodeDecodeError) as error:
        raise gate.GateError("Central 部署状态格式错误") from error
    expected_purls = {f"pkg:maven/{gate.CENTRAL_GROUP}/{artifact}@{version}" for artifact in gate.RELEASE_MODULES.values()}
    if (not isinstance(status, dict) or status.get("deploymentId") != deployment
            or status.get("deploymentState") != "VALIDATED"
            or not isinstance(status.get("purls"), list) or len(status["purls"]) != len(expected_purls)
            or set(map(str, status["purls"])) != expected_purls):
        raise gate.GateError("Central 部署必须为指定双库版本且处于 VALIDATED 状态")
    digests = {}
    with RecycledTemporaryDirectory(prefix="dusk-central-staging-") as directory:
        for (module, suffix), local in paths.items():
            relative = gate.central_relative_path(gate.RELEASE_MODULES[module], version, suffix)
            url = f"{CENTRAL_API}/deployment/{deployment}/download/{quote(relative)}"
            staged = gate.artifact_data(url, headers)
            if staged != local.read_bytes():
                raise gate.GateError(f"Central staging 制品与候选附件不一致：{relative}")
            remote = Path(directory) / local.name
            signature = remote.with_name(remote.name + ".asc")
            remote.write_bytes(staged)
            signature.write_bytes(gate.artifact_data(url + ".asc", headers))
            signer.verify(directory, remote, signature)
            digests[relative] = hashlib.sha256(staged).hexdigest()
    return {"deploymentId": deployment, "sha256": digests}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    local = commands.add_parser("local")
    local.add_argument("--base", type=Path, required=True)
    local.add_argument("--jitpack", action="store_true")
    staging = commands.add_parser("staging")
    staging.add_argument("--root", type=Path, required=True)
    staging.add_argument("--manifest", required=True)
    staging.add_argument("--commit", required=True)
    staging.add_argument("--version", required=True)
    staging.add_argument("--deployment", required=True)
    args = parser.parse_args(argv)
    try:
        signer = TrustedSigner(os.environ.get("RELEASE_GPG_KEYRING"), os.environ.get("RELEASE_GPG_FINGERPRINT"))
        if args.command == "local":
            suffixes = tuple(item for item in gate.RELEASE_SUFFIXES if not args.jitpack or item != ".module")
            verify_local(args.base, suffixes, signer)
            print("候选制品签名全部通过")
        else:
            gate.verify_candidate(args.root, args.manifest, args.commit, args.version)
            paths = gate.release_artifacts(args.root, args.version)
            result = verify_staging(paths, args.version, args.deployment, os.environ.get("MAVEN_USERNAME"),
                                    os.environ.get("MAVEN_PASSWORD"), signer)
            print(json.dumps(result, ensure_ascii=False, indent=2))
    except (gate.GateError, OSError) as error:
        print(str(error), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())

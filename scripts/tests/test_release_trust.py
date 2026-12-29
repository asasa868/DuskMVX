# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/28 09:30
# @version 2.11.5
# @description 用双库制品、原始采样及受控分离签名验证发布可信度门禁。
"""离线验证同物、性能证据、受信签名和已验证部署。"""

import hashlib
import json
import shutil
import subprocess
import unittest
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path
from unittest.mock import Mock, patch
from zipfile import ZipFile

from scripts import performance_gate as perf
from scripts import release_gate as gate
from scripts import signature_gate as signature
from scripts.tests.recycle_case import RecycledTestCase

COMMIT = "a" * 40
VERSION = "2.11.4"
DEPLOYMENT = "28570f16-da32-4c14-bd2e-c1acc0782365"
CHECKS = dict.fromkeys(gate.REQUIRED_CHECKS, "passed")


def bundle(entries):
    buffer = BytesIO()
    with ZipFile(buffer, "w") as archive:
        for name, content in entries.items():
            archive.writestr(name, content)
    return buffer.getvalue()


def dependency(group, name, packaging=""):
    return (f"<dependency><groupId>{group}</groupId><artifactId>{name}</artifactId>"
            f"<version>{VERSION}</version>{packaging}</dependency>")


def pom(module, jitpack):
    group = gate.JITPACK_MODULE_GROUP if jitpack else gate.CENTRAL_GROUP
    name = module if jitpack else gate.RELEASE_MODULES[module]
    main = dependency(group, "dusk" if jitpack else "Dusk") if module == "ui" else ""
    inception_year = "<inceptionYear>2023</inceptionYear>" if jitpack else ""
    return (f'<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>'
            f'<groupId>{group}</groupId><artifactId>{name}</artifactId><version>{VERSION}</version>'
            f'<name>{name}</name><packaging>aar</packaging>{inception_year}<description>候选</description>'
            f'<dependencies>{main}{dependency("androidx.compose", "runtime")}</dependencies></project>').encode()


class ReleaseTrustTest(RecycledTestCase):
    def setUp(self):
        self.root = self.temporary_directory("dusk-release-trust-")
        self.paths = {}
        for module, name in gate.RELEASE_MODULES.items():
            classes = {"com/lzq/dusk/" + entry + ".class": module.encode() for entry in (
                "debug/panel/DuskRuntimePanelKt", "storage/plugin/RuntimeLocalData", "telemetry/jank/DebugAlerts",
                "debug/panel/DuskDebugPanelKt")}
            for suffix, payload in {".aar": bundle({"AndroidManifest.xml": b"manifest", "classes.jar": bundle(classes)}),
                                    "-sources.jar": bundle({"entry.kt": module.encode()}),
                                    ".module": b'{"formatVersion":"1.1"}', ".pom": pom(module, False)}.items():
                path = self.root / "repository" / gate.central_relative_path(name, VERSION, suffix)
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(payload)
                self.paths[module, suffix] = path
        self.report = self.root / "reports/performance"
        self.report.mkdir(parents=True)
        self.libraries = {module: self.paths[module, ".aar"] for module in gate.RELEASE_MODULES}
        suite = ET.Element("testsuite", tests="2")
        self.data = {"benchmarks": []}
        for name in perf.CASES:
            ET.SubElement(suite, "testcase", name=name, classname=perf.BENCHMARK)
            self.data["benchmarks"].append({"name": name, "className": perf.BENCHMARK, "metrics": {
                "timeToInitialDisplayMs": {"runs": [perf.LIMITS[name]] * 5},
                "memoryRssAnonMaxKb": {"runs": [perf.LIMITS["peakRssAnonKb"]] * 5}}})
        ET.ElementTree(suite).write(self.report / "TEST-startup.xml")
        self.benchmark = self.report / "benchmarkData.json"
        self.benchmark.write_text(json.dumps(self.data), encoding="utf-8")
        (self.report / "app-release.apk").write_bytes(bundle({"assets/dexopt/baseline.prof": b"profile"}))
        (self.report / "benchmark-target.apk").write_bytes(bundle({"AndroidManifest.xml": b"manifest", "classes.dex": b"dex"}))
        self.write_performance_evidence()

    def write_performance_evidence(self, commit=COMMIT):
        payload = perf.evidence_payload(self.report, commit, self.libraries)
        (self.report / "evidence.json").write_text(json.dumps(payload), encoding="utf-8")

    def jitpack_responses(self):
        base = gate.JITPACK_REPOSITORY
        aggregate = (f"<project><groupId>{gate.SINGLE_GROUP}</groupId><artifactId>DuskMVX</artifactId>"
                     f"<version>{VERSION}</version><packaging>pom</packaging><dependencies>"
                     + "".join(dependency(gate.JITPACK_MODULE_GROUP, module, "<type>aar</type>") for module in gate.RELEASE_MODULES)
                     + "</dependencies></project>")
        result = {f"{base}/{VERSION}/DuskMVX-{VERSION}.pom": aggregate.encode()}
        for (module, suffix), path in self.paths.items():
            if suffix != ".module":
                result[f"{base}/{module}/{VERSION}/{module}-{VERSION}{suffix}"] = (
                    pom(module, True) if suffix == ".pom" else path.read_bytes())
        return result

    def test_jitpack_matches_both_archives_and_normalized_poms(self):
        with patch.object(gate, "artifact_data", side_effect=lambda url, **_: self.jitpack_responses()[url]) as fetch:
            proof = gate.verify_jitpack_artifacts(gate.release_artifacts(self.root, VERSION), VERSION)
        self.assertEqual(7, fetch.call_count)
        for module in gate.RELEASE_MODULES:
            self.assertEqual(proof[module][".aar"]["candidateSha256"], proof[module][".aar"]["jitpackSha256"])
            self.assertEqual("sha256", proof[module]["-sources.jar"]["comparison"])
            self.assertEqual("pom-fields", proof[module][".pom"]["comparison"])
            self.assertNotEqual(proof[module][".pom"]["candidateSha256"], proof[module][".pom"]["jitpackSha256"])

    def test_every_jitpack_module_file_is_read_and_compared(self):
        for (module, suffix), _ in self.paths.items():
            if suffix == ".module":
                continue
            url = f"{gate.JITPACK_REPOSITORY}/{module}/{VERSION}/{module}-{VERSION}{suffix}"
            original = self.jitpack_responses()[url]
            changed = original.replace(b"androidx.compose", b"other.group") if suffix == ".pom" else original + b"extra"
            for content in (changed, gate.GateError("渠道文件请求失败，状态码：403")):
                with self.subTest(module=module, suffix=suffix, content=type(content)):
                    responses = self.jitpack_responses()
                    responses[url] = content

                    def fetch(requested, **_):
                        value = responses[requested]
                        if isinstance(value, gate.GateError):
                            raise value
                        return value

                    with patch.object(gate, "artifact_data", side_effect=fetch), self.assertRaises(gate.GateError):
                        gate.verify_jitpack_artifacts(self.paths, VERSION)

    def test_module_pom_rejects_false_identity_or_ui_dependency_version(self):
        valid = pom("ui", True)
        for broken in (valid.replace(b"<name>ui", b"<artifactId>dusk</artifactId><name>ui"),
                       valid.replace(b"<artifactId>dusk", b"<artifactId>dusk</artifactId><version>0.0.1</version><artifactId>dusk"),
                       valid.replace(b"<packaging>aar", b"<packaging>jar")):
            with self.assertRaises(gate.GateError):
                gate.normalized_module_pom(broken, "ui", VERSION, True)

    def test_jitpack_pom_ignores_injected_inception_year(self):
        candidate = pom("dusk", False)
        jitpack = pom("dusk", True)
        self.assertIn(b"<inceptionYear>2023</inceptionYear>", jitpack)

        self.assertEqual(gate.normalized_module_pom(candidate, "dusk", VERSION, False),
                         gate.normalized_module_pom(jitpack, "dusk", VERSION, True))

    def test_central_pom_keeps_inception_year_strict(self):
        candidate = pom("dusk", False)
        with_year = candidate.replace(b"<description>",
                                      b"<inceptionYear>2023</inceptionYear><description>")

        self.assertNotEqual(gate.normalized_module_pom(candidate, "dusk", VERSION, False),
                            gate.normalized_module_pom(with_year, "dusk", VERSION, False))

    def test_jitpack_pom_rejects_other_field_or_dependency_changes(self):
        url = f"{gate.JITPACK_REPOSITORY}/dusk/{VERSION}/dusk-{VERSION}.pom"
        for original, changed in (
                ("<description>候选</description>", "<description>已重写</description>"),
                ("androidx.compose", "other.group")):
            with self.subTest(changed=changed):
                responses = self.jitpack_responses()
                responses[url] = responses[url].replace(original.encode(), changed.encode())
                with patch.object(gate, "artifact_data", side_effect=lambda requested, **_: responses[requested]):
                    with self.assertRaises(gate.GateError):
                        gate.verify_jitpack_artifacts(self.paths, VERSION)

    def test_candidate_manifest_records_and_reverifies_original_performance(self):
        manifest_path = self.root / "manifest.json"
        with (patch.object(gate, "count_module_tests", return_value={}),
              patch.object(gate, "count_consumer_tests", return_value=2),
              patch.object(gate, "consumer_evidence", return_value={}),
              patch.object(gate, "ui_consumer_evidence", return_value={}),
              patch.object(gate, "runtime_evidence", return_value={})):
            manifest = gate.record_candidate(self.root, manifest_path, COMMIT, CHECKS, VERSION)
            self.assertEqual(manifest, gate.verify_candidate(self.root, manifest_path, COMMIT, VERSION))
            self.assertEqual(hashlib.sha256(self.benchmark.read_bytes()).hexdigest(),
                             manifest["performance"]["files"]["benchmarkData.json"])
            self.benchmark.write_text(self.benchmark.read_text(encoding="utf-8") + " ", encoding="utf-8")
            # 即使外层文件摘要已被重写，性能采集摘要仍须对应原始内容。
            manifest["sha256"] = gate.file_hashes(self.root, manifest_path)
            manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
            with self.assertRaisesRegex(gate.GateError, "性能证据"):
                gate.verify_candidate(self.root, manifest_path, COMMIT, VERSION)

    def test_performance_missing_wrong_commit_wrong_aar_and_over_budget_fail(self):
        with self.assertRaisesRegex(gate.GateError, "性能证据"):
            gate.performance_evidence(self.root, "b" * 40, VERSION)
        aar = self.libraries["ui"]
        original = aar.read_bytes()
        aar.write_bytes(original + b"changed")
        with self.assertRaisesRegex(gate.GateError, "摘要"):
            gate.performance_evidence(self.root, COMMIT, VERSION)
        aar.write_bytes(original)
        self.benchmark.rename(self.report / "unused.json")
        with self.assertRaisesRegex(gate.GateError, "性能证据"):
            gate.performance_evidence(self.root, COMMIT, VERSION)
        self.data["benchmarks"][0]["metrics"]["memoryRssAnonMaxKb"]["runs"][0] += 1
        self.benchmark.write_text(json.dumps(self.data), encoding="utf-8")
        self.write_performance_evidence()
        with self.assertRaisesRegex(gate.GateError, "超出预算"):
            gate.performance_evidence(self.root, COMMIT, VERSION)

    def test_release_assets_must_be_complete_and_unique(self):
        sidecar = self.root / "repository/extra.aar"
        sidecar.write_bytes(b"unexpected")
        with self.assertRaisesRegex(gate.GateError, "正式附件"):
            gate.release_artifacts(self.root, VERSION)
        sidecar.rename(self.root / "unused.jar")
        for path in self.paths.values():
            with self.subTest(path=path.name):
                saved = path.read_bytes()
                path.rename(path.with_suffix(".unused"))
                with self.assertRaisesRegex(gate.GateError, "正式附件"):
                    gate.release_artifacts(self.root, VERSION)
                path.with_suffix(".unused").rename(path)
                self.assertEqual(saved, path.read_bytes())

    def test_staging_checks_status_bytes_and_all_signatures(self):
        signer = Mock()
        status = {"deploymentId": DEPLOYMENT, "deploymentState": "VALIDATED", "purls": [
            f"pkg:maven/{gate.CENTRAL_GROUP}/{name}@{VERSION}" for name in gate.RELEASE_MODULES.values()]}
        files = {gate.central_relative_path(gate.RELEASE_MODULES[module], VERSION, suffix): path.read_bytes()
                 for (module, suffix), path in self.paths.items()}
        received = []

        def fetch(url, headers, method="GET"):
            self.assertEqual({"Authorization": "Bearer dTpw"}, headers)
            if "/status?" in url:
                self.assertEqual("POST", method)
                return json.dumps(status).encode()
            received.append(url.split("/download/", 1)[1])
            self.assertEqual("GET", method)
            return b"detached signature" if url.endswith(".asc") else files[received[-1]]

        with patch.object(gate, "artifact_data", side_effect=fetch):
            result = signature.verify_staging(self.paths, VERSION, DEPLOYMENT, "u", "p", signer)
            self.assertEqual(8, signer.verify.call_count)
            self.assertEqual(16, len(received))
            self.assertEqual({name: hashlib.sha256(payload).hexdigest() for name, payload in files.items()}, result["sha256"])
            status["deploymentState"] = "PENDING"
            with self.assertRaisesRegex(gate.GateError, "VALIDATED"):
                signature.verify_staging(self.paths, VERSION, DEPLOYMENT, "u", "p", signer)
            status["deploymentState"] = "VALIDATED"
            status["purls"].append(status["purls"][0])
            with self.assertRaisesRegex(gate.GateError, "VALIDATED"):
                signature.verify_staging(self.paths, VERSION, DEPLOYMENT, "u", "p", signer)
            status["purls"].pop()
            files[next(iter(files))] = b"changed"
            with self.assertRaisesRegex(gate.GateError, "制品与候选附件不一致"):
                signature.verify_staging(self.paths, VERSION, DEPLOYMENT, "u", "p", signer)
            files[next(iter(files))] = next(iter(self.paths.values())).read_bytes()
            signer.verify.side_effect = gate.GateError("签名不通过")
            with self.assertRaisesRegex(gate.GateError, "签名不通过"):
                signature.verify_staging(self.paths, VERSION, DEPLOYMENT, "u", "p", signer)


class SignatureTest(RecycledTestCase):
    def test_missing_configuration_fails(self):
        with self.assertRaisesRegex(gate.GateError, "RELEASE_GPG_KEYRING"):
            signature.TrustedSigner(None, None)

    @unittest.skipUnless(shutil.which("gpg"), "当前环境未安装 GnuPG")
    def test_real_detached_signature_locks_primary_fingerprint_and_data(self):
        root = self.temporary_directory("dusk-signature-fixture-")
        # 使用独立短路径，避免 macOS 临时目录使 gpg-agent 套接字路径超长。
        with signature.RecycledTemporaryDirectory(prefix="ds-", dir="/tmp" if Path("/tmp").is_dir() else None) as home:
            command = ["gpg", "--no-options", "--batch", "--homedir", str(home)]

            def gpg(*arguments):
                result = subprocess.run(command + list(arguments), stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                        timeout=30, check=False)
                self.assertEqual(0, result.returncode, result.stderr.decode(errors="replace"))
                return result.stdout

            try:
                gpg("--pinentry-mode", "loopback", "--passphrase", "", "--quick-generate-key", "Candidate Fixture", "ed25519", "cert", "1d")
                fingerprint = next(line.split(":")[9] for line in gpg("--with-colons", "--list-keys").decode().splitlines()
                                   if line.startswith("fpr:"))
                gpg("--pinentry-mode", "loopback", "--passphrase", "", "--quick-add-key", fingerprint, "ed25519", "sign", "1d")
                ring = root / "trusted.gpg"
                ring.write_bytes(gpg("--export", fingerprint))
                base = root / "artifact"
                artifact = root / "artifact.aar"
                artifact.write_bytes(b"trusted build")
                gpg("--detach-sign", "--output", str(root / "artifact.aar.asc"), str(artifact))
                trusted = signature.TrustedSigner(ring, fingerprint)
                signature.verify_local(base, (".aar",), trusted)
                with self.assertRaisesRegex(gate.GateError, "指纹不一致"):
                    signature.verify_local(base, (".aar",), signature.TrustedSigner(ring, "0" * len(fingerprint)))
                artifact.write_bytes(b"different build")
                with self.assertRaisesRegex(gate.GateError, "分离签名无效"):
                    signature.verify_local(base, (".aar",), trusted)
                with self.assertRaisesRegex(gate.GateError, "缺少待验制品"):
                    signature.verify_local(base, (".pom",), trusted)
            finally:
                subprocess.run(["gpgconf", "--homedir", str(home), "--kill", "gpg-agent"], check=False, timeout=30)
